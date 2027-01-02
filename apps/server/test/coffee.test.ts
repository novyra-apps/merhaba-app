import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
});
afterAll(async () => { await app.close(); });

const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function account(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token, id };
}
const send = (from: { token: string }, to: { id: string }) => app.inject({ method: 'POST', url: `/v1/coffee/${to.id}`, headers: H(from.token), payload: {} });
const inbox = (who: { token: string }) => app.inject({ method: 'GET', url: '/v1/coffee', headers: H(who.token) });
const act = (who: { token: string }, id: string, what: 'accept' | 'decline') =>
  app.inject({ method: 'POST', url: `/v1/coffee/${id}/${what}`, headers: H(who.token), payload: {} });

describe('a coffee is a message request', () => {
  it('arrives in the other side inbox, with the sender on it', async () => {
    const a = await account('cf_a'); const b = await account('cf_b');
    const r = await send(a, b);
    expect(r.statusCode).toBe(200);
    expect(r.json().data.status).toBe('pending');
    const inb = (await inbox(b)).json().data;
    expect(inb.incoming).toHaveLength(1);
    expect(inb.incoming[0].peer.id).toBe(a.id);
    // The id on the row is the coffee's own id, not the sender's: the answer is sent to it.
    expect(inb.incoming[0].id).toBe(r.json().data.id);
    expect((await inbox(a)).json().data.outgoing).toHaveLength(1);
  });

  it('a second coffee to the same person is the same coffee, not a stack', async () => {
    const a = await account('cf_c'); const b = await account('cf_d');
    await send(a, b);
    await send(a, b);
    expect((await inbox(b)).json().data.incoming).toHaveLength(1);
    const rows = (await db.query('SELECT count(*)::int n FROM coffee_requests WHERE from_id=$1', [a.id])).rows[0] as any;
    expect(rows.n).toBe(1);
  });

  it('messaging stays closed until the coffee is accepted, and opens when it is', async () => {
    const a = await account('cf_e'); const b = await account('cf_f');
    const id = (await send(a, b)).json().data.id;
    const blocked = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'hi' } });
    expect(blocked.statusCode).toBe(403);
    expect(blocked.json().error.code).toBe('not_friends');
    expect((await act(b, id, 'accept')).statusCode).toBe(200);
    // Answered coffees leave the inbox: what waits there is only what still needs an answer.
    expect((await inbox(b)).json().data.incoming).toHaveLength(0);
    expect((await inbox(a)).json().data.outgoing[0].status).toBe('accepted');
    const sent = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'hi' } });
    expect(sent.statusCode).toBe(200);
    // And they are still not friends: a coffee opens a conversation, it does not add anyone.
    const f = (await db.query('SELECT count(*)::int n FROM friendships WHERE requester_id=$1 OR addressee_id=$1', [a.id])).rows[0] as any;
    expect(f.n).toBe(0);
  });

  it('a coffee back is a yes, without a second pending row', async () => {
    const a = await account('cf_g'); const b = await account('cf_h');
    await send(a, b);
    const back = await send(b, a);
    expect(back.json().data.status).toBe('accepted');
    const rows = (await db.query('SELECT status FROM coffee_requests WHERE from_id=$1 OR from_id=$2', [a.id, b.id])).rows as any[];
    expect(rows).toHaveLength(1);
    expect(rows[0].status).toBe('accepted');
  });

  it('a decline closes it quietly, and no conversation opens', async () => {
    const a = await account('cf_i'); const b = await account('cf_j');
    const id = (await send(a, b)).json().data.id;
    expect((await act(b, id, 'decline')).statusCode).toBe(200);
    expect((await inbox(b)).json().data.incoming).toHaveLength(0);
    const blocked = await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/messages`, headers: H(b.token), payload: { text: 'hi' } });
    expect(blocked.statusCode).toBe(403);
    // The offerer is not told: a decline is not news worth a notice.
    const n = (await db.query("SELECT count(*)::int n FROM notifications WHERE user_id=$1 AND notification_type='coffee_declined'", [a.id])).rows[0] as any;
    expect(n.n).toBe(0);
  });

  it('refuses myself, a blocked pair, and an answer to a coffee that is not pending', async () => {
    const a = await account('cf_k'); const b = await account('cf_l');
    expect((await send(a, a)).statusCode).toBe(400);
    await db.query('INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2)', [b.id, a.id]);
    expect((await send(a, b)).statusCode).toBe(403);
    const other = await account('cf_m');
    const id = (await send(a, other)).json().data.id;
    await act(other, id, 'accept');
    expect((await act(other, id, 'accept')).statusCode).toBe(409);
  });
});
