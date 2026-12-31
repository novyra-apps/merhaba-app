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

const H = (t: string) => ({ authorization: `Bearer ${t}` });
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(200, 7)]);
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(200, 9)]);

async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const befriend = async (a: any, b: any) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};
const post = (t: string, img = JPEG) => app.inject({ method: 'POST', url: '/v1/posts', headers: { ...H(t), 'content-type': 'application/octet-stream' }, payload: img });

describe('the tester blockers', () => {
  it('accepts a PNG post, not just a JPEG', async () => {
    const a = await acct('bf_png');
    const r = await post(a.token, PNG);
    expect(r.statusCode).toBe(200);
  });

  it('returns the new comment whole, and lets its author or the post owner delete it', async () => {
    const owner = await acct('bf_owner'); const other = await acct('bf_other');
    const id = (await post(owner.token)).json().data.id as string;
    const c = await app.inject({ method: 'POST', url: `/v1/posts/${id}/comments`, headers: H(other.token), payload: { text: 'hi' } });
    expect(c.statusCode).toBe(200);
    expect(typeof c.json().data.id).toBe('string');
    expect(typeof c.json().data.createdAt).toBe('string');

    const stranger = await acct('bf_stranger');
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}/comments/${c.json().data.id}`, headers: H(stranger.token) })).statusCode).toBe(403);
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}/comments/${c.json().data.id}`, headers: H(owner.token) })).statusCode).toBe(200);
  });

  it('lets the asked person decline a request', async () => {
    const a = await acct('bf_req'); const b = await acct('bf_asked');
    await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
    const d = await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/decline`, headers: H(b.token) });
    expect(d.statusCode).toBe(200);
    const lists = (await app.inject({ method: 'GET', url: '/v1/friends', headers: H(a.token) })).json().data;
    expect(lists.outgoing.length).toBe(0);
  });

  it('lets the sender delete their own message, and nobody else', async () => {
    const a = await acct('bf_sender'); const b = await acct('bf_recv');
    await befriend(a, b);
    const sent = (await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'hello' } })).json().data;
    expect((await app.inject({ method: 'DELETE', url: `/v1/chats/${a.id}/messages/${sent.id}`, headers: H(b.token) })).statusCode).toBe(403);
    expect((await app.inject({ method: 'DELETE', url: `/v1/chats/${b.id}/messages/${sent.id}`, headers: H(a.token) })).statusCode).toBe(200);
  });

  it('says when a block ended a friendship', async () => {
    const a = await acct('bf_block'); const b = await acct('bf_blocked');
    await befriend(a, b);
    const r = await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: H(a.token) });
    expect(r.json().data.friendshipEnded).toBe(true);
    await app.inject({ method: 'DELETE', url: `/v1/blocks/${b.id}`, headers: H(a.token) });
    const lists = (await app.inject({ method: 'GET', url: '/v1/friends', headers: H(a.token) })).json().data;
    expect(lists.friends.length).toBe(0);   // unblocking does not bring it back
  });
});
