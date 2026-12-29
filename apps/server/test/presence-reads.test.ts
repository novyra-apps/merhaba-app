import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { resetPresence } from '../src/presence.js';
import type { GoogleVerifier } from '../src/google.js';

/**
 * Presence and read receipts for friend-to-friend messaging: who is in the app right now, when the
 * other side was last seen, and how far they have read (the double tick).
 */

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
  const id = (await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;
  return { token, id: id.id as string };
}
/** Two accounts that are friends in both directions. */
async function friends(a: string, b: string, ta: string, tb: string) {
  await app.inject({ method: 'POST', url: `/v1/friends/${b}`, headers: H(ta) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a}`, headers: H(tb) });
}

describe('presence and read receipts', () => {
  it('shows the other side as online, then as last seen, and reports how far they have read', async () => {
    const a = await account('pres_a'); const b = await account('pres_b');
    await friends(a.id, b.id, a.token, b.token);

    const sent = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'مرحبا' } });
    expect(sent.statusCode).toBe(200);
    const msgId = sent.json().data.id as number;

    // B has been making requests, so A sees them online; nothing is read yet.
    const before = await app.inject({ method: 'GET', url: `/v1/chats/${b.id}/messages`, headers: H(a.token) });
    expect(before.json().data.messages.length).toBe(1);
    expect(before.json().data.messages[0].mine).toBe(true);
    expect(before.json().data.peerLastReadId).toBe(0);
    expect(before.json().data.peerOnline).toBe(true);
    expect(before.json().data.peerLastSeenAt).toBeTruthy();

    // B opens the conversation and marks it read.
    const read = await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/read`, headers: H(b.token), payload: { lastId: msgId } });
    expect(read.statusCode).toBe(200);

    // Now A's poll carries the read position: the double tick.
    const after = await app.inject({ method: 'GET', url: `/v1/chats/${b.id}/messages`, headers: H(a.token) });
    expect(after.json().data.peerLastReadId).toBe(msgId);

    // The chat list carries the same presence.
    const list = await app.inject({ method: 'GET', url: '/v1/chats', headers: H(b.token) });
    const row = list.json().data.chats[0];
    expect(row.with.id).toBe(a.id);
    expect(row.online).toBe(true);
    expect(row.lastSeenAt).toBeTruthy();
  });

  it('reports offline once the activity window is gone, keeping the last seen time', async () => {
    const a = await account('off_a'); const b = await account('off_b');
    await friends(a.id, b.id, a.token, b.token);
    await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'hi' } });
    const online = await app.inject({ method: 'GET', url: '/v1/chats', headers: H(b.token) });
    expect(online.json().data.chats[0].online).toBe(true);

    resetPresence();                                    // as if everybody had been idle past the window
    const offline = await app.inject({ method: 'GET', url: '/v1/chats', headers: H(b.token) });
    expect(offline.json().data.chats[0].online).toBe(false);
    expect(offline.json().data.chats[0].lastSeenAt).toBeTruthy();   // the database column survives
  });

  it('writes last_seen_at at most once a minute per person', async () => {
    const a = await account('thr_a');
    await app.inject({ method: 'GET', url: '/v1/me', headers: H(a.token) });
    const first = ((await db.query('SELECT last_seen_at FROM users WHERE id=$1', [a.id])).rows[0] as any).last_seen_at;
    expect(first).toBeTruthy();
    await new Promise((r) => setTimeout(r, 30));
    await app.inject({ method: 'GET', url: '/v1/me', headers: H(a.token) });
    await app.inject({ method: 'GET', url: '/v1/me', headers: H(a.token) });
    const again = ((await db.query('SELECT last_seen_at FROM users WHERE id=$1', [a.id])).rows[0] as any).last_seen_at;
    expect(again).toEqual(first);                       // no second write inside the window
  });
});
