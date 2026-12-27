import { describe, it, expect, beforeAll } from 'vitest';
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
async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const H = (t: string) => ({ authorization: `Bearer ${t}` });
const befriend = async (a: { token: string; id: string }, b: { token: string; id: string }) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};
const list = async (t: string) => (await app.inject({ method: 'GET', url: '/v1/chats', headers: H(t) })).json().data.chats as any[];
const send = (from: { token: string }, to: { id: string }, text: string) =>
  app.inject({ method: 'POST', url: `/v1/chats/${to.id}/messages`, headers: H(from.token), payload: { text } });

describe('chat unread counts', () => {
  it('counts what the friend sent since my read position, and clears when I read', async () => {
    const a = await acct('un_a'); const b = await acct('un_b');
    await befriend(a, b);
    await send(a, b, 'واحد'); await send(a, b, 'تنين'); await send(a, b, 'تلاتة');
    let mine = (await list(b.token)).find((c) => c.with.id === a.id);
    expect(mine.unread).toBe(3);
    // My own messages never count for me.
    expect((await list(a.token)).find((c) => c.with.id === b.id)?.unread).toBe(0);
    const lastId = Number(((await db.query('SELECT MAX(id) AS m FROM chat_messages')).rows[0] as any).m);
    expect((await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/read`, headers: H(b.token), payload: { lastId } })).statusCode).toBe(200);
    mine = (await list(b.token)).find((c) => c.with.id === a.id);
    expect(mine.unread).toBe(0);
    await send(a, b, 'بعد القراءة');
    expect((await list(b.token)).find((c) => c.with.id === a.id).unread).toBe(1);
  });

  it('never moves a read position backwards and ignores ids past the conversation', async () => {
    const a = await acct('un_c'); const b = await acct('un_d');
    await befriend(a, b);
    await send(a, b, 'أول'); await send(a, b, 'تاني');
    const maxId = Number(((await db.query('SELECT MAX(id) AS m FROM chat_messages')).rows[0] as any).m);
    await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/read`, headers: H(b.token), payload: { lastId: maxId } });
    await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/read`, headers: H(b.token), payload: { lastId: 1 } });
    expect((await list(b.token)).find((c) => c.with.id === a.id).unread).toBe(0);
    // An absurd id is clamped to the newest message in this conversation, not trusted.
    const huge = await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/read`, headers: H(b.token), payload: { lastId: 99999999 } });
    expect(huge.statusCode).toBe(200);
    expect(huge.json().data.lastReadId).toBeLessThanOrEqual(maxId);
  });
});
