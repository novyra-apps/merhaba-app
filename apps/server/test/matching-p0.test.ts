import { describe, it, expect, beforeAll, afterAll, afterEach } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { closeStaleSessions, healStaleSession, openSessionOf } from '../src/sessionSweeper.js';
import type { GoogleVerifier } from '../src/google.js';

/**
 * P0 regression tests: a session row left open by a dead process must never lock a user out of
 * matching, a waiting person must never be dropped from the queue by someone else's problem, and
 * a search that finds nobody must end with an answer instead of hanging forever.
 */

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  // A one second match timeout keeps the "nobody showed up" test fast.
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), MATCH_TIMEOUT_SECONDS: '1' } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

async function account(sub: string, profile: Record<string, unknown> = { country: 'TR', language: 'ar', gender: 'male' }) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  await app.inject({ method: 'PATCH', url: '/v1/me', payload: profile, headers: { authorization: `Bearer ${token}` } });
  const id = (await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;
  return { token, id: id.id as string };
}

class Client {
  ws: WebSocket; msgs: any[] = []; private waiters: Array<{ type: string; res: (m: any) => void }> = [];
  constructor() {
    this.ws = new WebSocket(`ws://127.0.0.1:${port}/ws`);
    this.ws.on('message', (d) => { const m = JSON.parse(d.toString()); this.msgs.push(m); const i = this.waiters.findIndex((w) => w.type === m.type); if (i >= 0) this.waiters.splice(i, 1)[0].res(m); });
  }
  open() { return new Promise<void>((r) => this.ws.once('open', () => r())); }
  send(o: unknown) { this.ws.send(JSON.stringify(o)); }
  next(type: string, ms = 3000): Promise<any> {
    const i = this.msgs.findIndex((m) => m.type === type);
    if (i >= 0) return Promise.resolve(this.msgs.splice(i, 1)[0]);
    return new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout waiting for ' + type + ' got ' + JSON.stringify(this.msgs))), ms); this.waiters.push({ type, res: (m) => { clearTimeout(t); this.msgs.splice(this.msgs.indexOf(m), 1); res(m); } }); });
  }
  /** Fails the test if one of [types] arrives inside [ms]. */
  async silence(types: string[], ms = 800) {
    await new Promise((r) => setTimeout(r, ms));
    const seen = this.msgs.filter((m) => types.includes(m.type)).map((m) => m.type);
    this.msgs = this.msgs.filter((m) => !types.includes(m.type));
    expect(seen).toEqual([]);
  }
  count(type: string) { return this.msgs.filter((m) => m.type === type).length; }
  async hello(token: string) { await this.open(); this.send({ type: 'hello', token }); return this.next('ready'); }
}
const clients: Client[] = [];
const connect = async (token: string) => { const c = new Client(); clients.push(c); const ready = await c.hello(token); return { c, ready }; };
afterEach(async () => { clients.splice(0).forEach((c) => c.ws.terminate()); await new Promise((r) => setTimeout(r, 120)); });

const openSession = async (a: string, b: string) =>
  ((await db.query('INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2) RETURNING id', [a, b])).rows[0] as any).id as string;
const sessionRow = async (id: string) => (await db.query('SELECT status, termination_reason FROM sessions WHERE id=$1', [id])).rows[0] as any;

describe('stale sessions (a restart must not lock a user out)', () => {
  it('closes every open session this process holds no socket for', async () => {
    const a = await account('sweepA'); const b = await account('sweepB');
    const sid = await openSession(a.id, b.id);
    expect(await openSessionOf(dbx, a.id)).toBe(sid);
    const closed = await closeStaleSessions(dbx, new Set());
    expect(closed).toBeGreaterThanOrEqual(1);
    expect(await sessionRow(sid)).toMatchObject({ status: 'failed', termination_reason: 'stale' });
    expect(await openSessionOf(dbx, a.id)).toBeNull();
  });

  it('heals a dead session instead of dropping the person who is waiting', async () => {
    const a = await account('healA'); const dead = await account('healDead'); const c = await account('healC');
    const stale = await openSession(a.id, dead.id);          // as if a redeploy killed this call
    expect(await openSessionOf(dbx, a.id)).toBe(stale);

    const { c: ca } = await connect(a.token);
    const { c: cc } = await connect(c.token);
    ca.send({ type: 'find' });
    cc.send({ type: 'find' });

    // Before the fix this pairing was impossible and cc was thrown out of the queue instead.
    const [ma, mc] = await Promise.all([ca.next('matched', 5000), cc.next('matched', 5000)]);
    expect(ma.peer.id).toBe(c.id);
    expect(mc.peer.id).toBe(a.id);
    expect(await sessionRow(stale)).toMatchObject({ status: 'failed', termination_reason: 'stale_replaced' });
  });

  it('does not touch a session this process is really holding', async () => {
    const a = await account('liveA'); const b = await account('liveB');
    const { c: ca } = await connect(a.token);
    const { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); cb.send({ type: 'find' });
    const m = await ca.next('matched', 5000);
    expect(await healStaleSession(dbx, a.id, new Set([m.session]))).toBe(false);
    expect((await sessionRow(m.session)).status).toBe('connecting');
    ca.send({ type: 'leave' });
    await new Promise((r) => setTimeout(r, 200));
    expect((await sessionRow(m.session)).status).toBe('ended');
  });
});

describe('queue', () => {
  it('answers no_match instead of leaving a search open forever', async () => {
    const a = await account('aloneA');
    const { c: ca } = await connect(a.token);
    ca.send({ type: 'find' });
    await ca.next('queued', 2000);
    const nm = await ca.next('no_match', 3000);
    expect(nm.type).toBe('no_match');
    // The search is answered, not ended: the same person can search again straight away (the cooldown
    // is cleared) and is matched normally, which is what an app that ignores no_match still relies on.
    const b = await account('aloneB');
    const { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); cb.send({ type: 'find' });
    const m = await ca.next('matched', 5000);
    expect(m.peer.id).toBe(b.id);
  });

  it('ignores a burst of find from one socket', async () => {
    const a = await account('burstA');
    const { c: ca } = await connect(a.token);
    for (let i = 0; i < 6; i++) ca.send({ type: 'find' });
    await new Promise((r) => setTimeout(r, 400));
    expect(ca.count('queued')).toBe(1);
  });

  it('tells the other side it left and does not requeue it behind its back', async () => {
    const a = await account('leaveA'); const b = await account('leaveB');
    const { c: ca } = await connect(a.token);
    const { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); cb.send({ type: 'find' });
    await ca.next('matched', 5000); await cb.next('matched', 5000);

    ca.send({ type: 'next' });
    await cb.next('peer_left', 3000);
    // b decides for itself; it is not silently pushed back into the queue (that raced with its own next).
    await cb.silence(['queued', 'matched'], 600);
    // a is searching again.
    await ca.next('queued', 3000);
  });

  it('does not pair the same two people again straight away', async () => {
    const a = await account('againA'); const b = await account('againB');
    const { c: ca } = await connect(a.token);
    const { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); cb.send({ type: 'find' });
    await ca.next('matched', 5000); await cb.next('matched', 5000);

    ca.send({ type: 'next' });
    await cb.next('peer_left', 3000);
    cb.send({ type: 'next' });          // both are queued now, and they are each other's last partner
    await ca.next('queued', 3000);
    await cb.next('queued', 3000);
    await ca.silence(['matched'], 700);
    await cb.silence(['matched'], 100);
  });
});
