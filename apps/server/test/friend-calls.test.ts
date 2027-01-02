import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { setPushSender } from '../src/notify.js';
import { sweepCalls, MAX_RINGS_PER_DAY } from '../src/calls.js';
import type { GoogleVerifier } from '../src/google.js';

/**
 * Friend calls: a ring, one decision, and a session only when both sides really arrived.
 * The five cases the owner asked for are the five tests here.
 */

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function account(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  const id = (await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;
  return { token, id: id.id as string };
}
async function friends(a: { token: string; id: string }, b: { token: string; id: string }) {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
}
const invite = (from: { token: string }, to: { id: string }) =>
  app.inject({ method: 'POST', url: '/v1/calls/invite', headers: H(from.token), payload: { toId: to.id } });
const act = (who: { token: string }, id: string, what: 'accept' | 'decline' | 'cancel') =>
  app.inject({ method: 'POST', url: `/v1/calls/${id}/${what}`, headers: H(who.token) });
const sessionsBetween = async (x: string, y: string) => Number(((await db.query(
  'SELECT count(*)::int n FROM sessions WHERE (participant_one_id=$1 AND participant_two_id=$2) OR (participant_one_id=$2 AND participant_two_id=$1)',
  [x, y])).rows[0] as any).n);
const invitesFrom = async (x: string) => Number(((await db.query('SELECT count(*)::int n FROM call_invites WHERE caller_id=$1', [x])).rows[0] as any).n);
const noticesOf = async (x: string) => Number(((await db.query('SELECT count(*)::int n FROM notifications WHERE user_id=$1', [x])).rows[0] as any).n);

class Client {
  ws: WebSocket; msgs: any[] = []; private waiters: Array<{ type: string; res: (m: any) => void }> = [];
  constructor(token: string) {
    this.ws = new WebSocket(`ws://127.0.0.1:${port}/ws`);
    this.ws.on('message', (d) => {
      const m = JSON.parse(d.toString()); this.msgs.push(m);
      const i = this.waiters.findIndex((w) => w.type === m.type);
      if (i >= 0) this.waiters.splice(i, 1)[0].res(m);
    });
    this.ws.on('open', () => this.send({ type: 'hello', token }));
  }
  send(o: unknown) { this.ws.send(JSON.stringify(o)); }
  next(type: string, ms = 3000): Promise<any> {
    const i = this.msgs.findIndex((m) => m.type === type);
    if (i >= 0) return Promise.resolve(this.msgs.splice(i, 1)[0]);
    return new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout ' + type + ' got ' + JSON.stringify(this.msgs))), ms); this.waiters.push({ type, res: (m) => { clearTimeout(t); res(m); } }); });
  }
  close() { try { this.ws.close(); } catch { /* already gone */ } }
}

describe('friend calls', () => {
  it('a decline never opens a session, and the caller is told', async () => {
    const a = await account('fc_a'); const b = await account('fc_b');
    await friends(a, b);
    const call = await invite(a, b);
    expect(call.statusCode).toBe(200);
    const id = call.json().data.id;
    const bc = new Client(b.token); const ac = new Client(a.token);
    await ac.next('ready');
    expect((await act(b, id, 'decline')).statusCode).toBe(200);
    expect((await ac.next('call_declined')).callId).toBe(id);
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
    ac.close(); bc.close();
  });

  it('a ring nobody answers expires and opens no session', async () => {
    const a = await account('fc_c'); const b = await account('fc_d');
    await friends(a, b);
    const id = (await invite(a, b)).json().data.id;
    // The sweeper runs on a timer; moving the clock is the same state the timer would produce.
    await db.query("UPDATE call_invites SET expires_at = now() - interval '1 second' WHERE id=$1", [id]);
    const late = await act(b, id, 'accept');
    expect(late.statusCode).toBe(409);
    expect(late.json().error.code).toBe('call_expired');
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
  });

  it('a callee who is already in a call is busy, and that call is untouched', async () => {
    const a = await account('fc_e'); const b = await account('fc_f'); const other = await account('fc_g');
    await friends(a, b); await friends(other, b);
    const first = await invite(other, b);
    expect(first.statusCode).toBe(200);
    const sid = (await db.query("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2) RETURNING id", [b.id, other.id])).rows[0] as any;
    const second = await invite(a, b);
    expect(second.statusCode).toBe(409);
    expect(second.json().error.code).toBe('busy');
    const still = (await db.query('SELECT status FROM sessions WHERE id=$1', [sid.id])).rows[0] as any;
    expect(still.status).toBe('connecting');
  });

  it('an accepted call meets in its own room and opens no session at all', async () => {
    const a = await account('fc_h'); const b = await account('fc_i');
    await friends(a, b);
    const ac = new Client(a.token); const bc = new Client(b.token);
    await ac.next('ready'); await bc.next('ready');
    const id = (await invite(a, b)).json().data.id;
    expect((await bc.next('call_invite')).callId).toBe(id);
    expect((await act(b, id, 'accept')).statusCode).toBe(200);
    await ac.next('call_accepted');
    ac.send({ type: 'call_join', callId: id });
    await ac.next('call_waiting');
    bc.send({ type: 'call_join', callId: id });
    const m1 = await ac.next('call_ready');
    const m2 = await bc.next('call_ready');
    expect(m1.room).toBe('call:' + id);
    expect(m2.room).toBe('call:' + id);
    expect(m1.initiator).toBe(true);
    expect(m2.initiator).toBe(false);
    expect(m1.peer.id).toBe(b.id);
    expect(m2.peer.id).toBe(a.id);
    // The whole point: a private call is not a match, so it writes nothing the matchmaker owns.
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
    ac.close(); bc.close();
  });

  it('a caller whose socket drops while ringing cannot slip into the match queue', async () => {
    const a = await account('fc_h2'); const b = await account('fc_h3');
    await friends(a, b);
    const ac = new Client(a.token); const bc = new Client(b.token);
    await ac.next('ready'); await bc.next('ready');
    bc.send({ type: 'find' });
    await bc.next('queued');
    const id = (await invite(a, b)).json().data.id;
    expect((await bc.next('call_invite')).callId).toBe(id);
    // The ring takes the callee out of the queue instead of leaving a search running under it.
    ac.close();
    const again = new Client(a.token);
    await again.next('ready');
    again.send({ type: 'find' });
    // The old app sent exactly this on every reconnect: the private ring then turned into a random
    // match with the friend who was still ringing, and the accept answered "busy".
    const err = await again.next('error');
    expect(err.message).toBe('in_call');
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
    bc.close(); again.close();
  });

  it('a socket that comes back mid-call rejoins its room instead of starting a second call', async () => {
    const a = await account('fc_h4'); const b = await account('fc_h5');
    await friends(a, b);
    let ac = new Client(a.token); const bc = new Client(b.token);
    await ac.next('ready'); await bc.next('ready');
    const id = (await invite(a, b)).json().data.id;
    await bc.next('call_invite');
    await act(b, id, 'accept');
    await ac.next('call_accepted');
    ac.send({ type: 'call_join', callId: id });
    await ac.next('call_waiting');
    bc.send({ type: 'call_join', callId: id });
    await ac.next('call_ready'); await bc.next('call_ready');
    // The caller's phone loses its socket and comes back.
    ac.close();
    expect((await bc.next('call_peer_left')).callId).toBe(id);
    ac = new Client(a.token);
    await ac.next('ready');
    ac.send({ type: 'call_join', callId: id });
    const back = await ac.next('call_rejoined');
    expect(back.room).toBe('call:' + id);
    // The side that never left is told the other is back, and is not handed a second call.
    expect((await bc.next('call_peer_back')).callId).toBe(id);
    expect(bc.msgs.filter((m) => m.type === 'call_ready')).toHaveLength(0);
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
    ac.close(); bc.close();
  });

  it('a hangup ends the call for both sides', async () => {
    const a = await account('fc_h6'); const b = await account('fc_h7');
    await friends(a, b);
    const ac = new Client(a.token); const bc = new Client(b.token);
    await ac.next('ready'); await bc.next('ready');
    const id = (await invite(a, b)).json().data.id;
    await bc.next('call_invite');
    await act(b, id, 'accept');
    await ac.next('call_accepted');
    ac.send({ type: 'call_join', callId: id });
    await ac.next('call_waiting');
    bc.send({ type: 'call_join', callId: id });
    await ac.next('call_ready'); await bc.next('call_ready');
    ac.send({ type: 'call_connected', callId: id });
    await new Promise((r) => setTimeout(r, 150));
    const row = (await db.query('SELECT status, started_at FROM call_invites WHERE id=$1', [id])).rows[0] as any;
    expect(row.status).toBe('active');
    expect(row.started_at).not.toBeNull();
    ac.send({ type: 'call_leave', callId: id });
    expect((await bc.next('call_ended')).callId).toBe(id);
    const ended = (await db.query('SELECT status, ended_at FROM call_invites WHERE id=$1', [id])).rows[0] as any;
    expect(ended.status).toBe('ended');
    expect(ended.ended_at).not.toBeNull();
    ac.close(); bc.close();
  });

  it('an HTTP hangup also frees the sockets that were in the room', async () => {
    const a = await account('fc_h8'); const b = await account('fc_h9');
    await friends(a, b);
    const ac = new Client(a.token); const bc = new Client(b.token);
    await ac.next('ready'); await bc.next('ready');
    const id = (await invite(a, b)).json().data.id;
    await bc.next('call_invite');
    await act(b, id, 'accept');
    await ac.next('call_accepted');
    ac.send({ type: 'call_join', callId: id }); await ac.next('call_waiting');
    bc.send({ type: 'call_join', callId: id }); await ac.next('call_ready'); await bc.next('call_ready');
    const end = await app.inject({ method: 'POST', url: `/v1/calls/${id}/end`, headers: H(a.token) });
    expect(end.statusCode).toBe(200);
    expect((await bc.next('call_ended')).callId).toBe(id);
    // The sockets are free again: the search that a ringing or running call refuses now goes through.
    ac.send({ type: 'find' });
    await ac.next('queued');
    ac.close(); bc.close();
  });

  it('a cancel and an accept that cross each other have one winner, on both sides', async () => {
    const a = await account('fc_j'); const b = await account('fc_k');
    await friends(a, b);
    const id = (await invite(a, b)).json().data.id;
    const [cancelled, accepted] = await Promise.all([act(a, id, 'cancel'), act(b, id, 'accept')]);
    const codes = [cancelled.statusCode, accepted.statusCode].sort();
    expect(codes).toEqual([200, 409]);
    const row = (await db.query('SELECT status FROM call_invites WHERE id=$1', [id])).rows[0] as any;
    expect(['cancelled', 'accepted']).toContain(row.status);
    // The loser is told what the row says, not a generic failure.
    const loser = cancelled.statusCode === 409 ? cancelled : accepted;
    expect(loser.json().error.code).toBe('call_' + row.status);
    // A cancelled ring never pairs; an accepted one needs both sockets, and neither joined here.
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
  });

  it('only friends can call, and a stranger is refused before any row is written', async () => {
    const a = await account('fc_l'); const b = await account('fc_m');
    const r = await invite(a, b);
    expect(r.statusCode).toBe(403);
    expect(r.json().error.code).toBe('not_friends');
    expect(await invitesFrom(a.id)).toBe(0);
  });

  it('the push carries the call id and writes no notice row', async () => {
    const sent: any[] = [];
    setPushSender({ send: async (t, p) => { sent.push({ t, p }); return 'ok'; } });
    try {
      const a = await account('fc_n'); const b = await account('fc_o');
      await friends(a, b);
      await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(b.token), payload: { token: 'fcm-token-fc-o-0000000000000' } });
      const id = (await invite(a, b)).json().data.id;
      expect(sent).toHaveLength(1);
      expect(sent[0].p.data).toEqual({ type: 'call_invite', callId: id });
      // A friend request already wrote one notice; the ring must add none.
      const callNotices = Number(((await db.query(
        "SELECT count(*)::int n FROM notifications WHERE user_id=$1 AND notification_type='call_invite'", [b.id])).rows[0] as any).n);
      expect(callNotices).toBe(0);
    } finally { setPushSender(null); }
  });

  it('the sweeper expires a ring the process slept through, and tells the caller', async () => {
    const a = await account('fc_p'); const b = await account('fc_q');
    await friends(a, b);
    const id = (await invite(a, b)).json().data.id;
    const ac = new Client(a.token);
    await ac.next('ready');
    await db.query("UPDATE call_invites SET expires_at = now() - interval '1 second' WHERE id=$1", [id]);
    // Exactly what the one-minute janitor does, with no timer left in memory to do it.
    await sweepCalls(dbx);
    const row = (await db.query('SELECT status FROM call_invites WHERE id=$1', [id])).rows[0] as any;
    expect(row.status).toBe('expired');
    ac.close();
  });

  it('an accept nobody follows with a socket is called off by the server', async () => {
    const a = await account('fc_r'); const b = await account('fc_s');
    await friends(a, b);
    const id = (await invite(a, b)).json().data.id;
    const ac = new Client(a.token);
    await ac.next('ready');
    process.env.CALL_JOIN_TIMEOUT_MS = '1200';
    try {
      await act(b, id, 'accept');
    } finally {
      delete process.env.CALL_JOIN_TIMEOUT_MS;
    }
    // No socket from either side. The server's own timer must end the call, not the client.
    const ended = await ac.next('call_incomplete', 5000);
    expect(ended.callId).toBe(id);
    const row = (await db.query('SELECT status FROM call_invites WHERE id=$1', [id])).rows[0] as any;
    expect(row.status).toBe('expired');
    expect(await sessionsBetween(a.id, b.id)).toBe(0);
    ac.close();
  });

  it('the cooldown belongs to the pair, and a daily cap stops a ringing spree', async () => {
    const a = await account('fc_t'); const b = await account('fc_u'); const c = await account('fc_v');
    await friends(a, b); await friends(a, c);
    const first = await invite(a, b);
    expect(first.statusCode).toBe(200);
    // While it still rings, the same friend is busy rather than too soon: the ring is the answer.
    expect((await invite(a, b)).json().error?.code).toBe('busy');
    // End that ring, and the cooldown is what answers for this pair.
    await act(a, first.json().data.id, 'cancel');
    expect((await invite(a, b)).json().error?.code).toBe('too_soon');
    // A different friend is untouched: the cooldown belongs to the pair.
    expect((await invite(a, c)).statusCode).toBe(200);
    // Fill the day and the next ring is refused outright. Nothing is left ringing, so the cap is
    // what answers, not the busy check.
    await db.query("UPDATE call_invites SET status='declined', created_at = now() - interval '2 hours' WHERE caller_id=$1", [a.id]);
    for (let i = 0; i < MAX_RINGS_PER_DAY; i++) {
      await db.query("INSERT INTO call_invites (caller_id, callee_id, status, expires_at) VALUES ($1,$2,'declined', now())", [a.id, b.id]);
    }
    const over = await invite(a, c);
    expect(over.statusCode).toBe(429);
    expect(over.json().error.code).toBe('too_many_calls');
  });
});
