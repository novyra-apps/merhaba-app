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

async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const post = (t: string) => app.inject({ method: 'POST', url: '/v1/posts', headers: { ...H(t), 'content-type': 'application/octet-stream', 'x-caption': 'x' }, payload: JPEG });
const feedFrom = async (t: string, owner: string) =>
  ((await app.inject({ method: 'GET', url: '/v1/posts', headers: H(t) })).json().data.posts as any[]).filter((p) => p.owner.id === owner);
const befriend = async (a: any, b: any) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};

describe('a post for friends only', () => {
  it('reaches an accepted friend and never a stranger', async () => {
    const owner = await acct('pv_owner'); const friend = await acct('pv_friend'); const stranger = await acct('pv_stranger');
    const id = (await post(owner.token)).json().data.id as string;
    await befriend(owner, friend);

    // Public by default: the stranger sees it.
    expect((await feedFrom(stranger.token, owner.id)).map((p) => p.id)).toContain(id);

    const patched = await app.inject({ method: 'PATCH', url: `/v1/posts/${id}`, headers: H(owner.token), payload: { visibility: 'friends' } });
    expect(patched.statusCode).toBe(200);
    expect(patched.json().data.visibility).toBe('friends');

    expect((await feedFrom(stranger.token, owner.id)).map((p) => p.id)).not.toContain(id);
    expect((await feedFrom(friend.token, owner.id)).map((p) => p.id)).toContain(id);
    expect((await feedFrom(owner.token, owner.id)).map((p) => p.id)).toContain(id);

    // The profile grid follows the same rule.
    const grid = async (t: string) => ((await app.inject({ method: 'GET', url: `/v1/users/${owner.id}/posts`, headers: H(t) })).json().data.posts as any[]).map((p) => p.id);
    expect(await grid(stranger.token)).not.toContain(id);
    expect(await grid(friend.token)).toContain(id);
  });

  it('takes no new comments once its owner closes them', async () => {
    const owner = await acct('pc_owner'); const other = await acct('pc_other');
    const id = (await post(owner.token)).json().data.id as string;
    const comment = (t: string) => app.inject({ method: 'POST', url: `/v1/posts/${id}/comments`, headers: H(t), payload: { text: 'hi' } });

    expect((await comment(other.token)).statusCode).toBe(200);
    await app.inject({ method: 'PATCH', url: `/v1/posts/${id}`, headers: H(owner.token), payload: { commentsEnabled: false } });
    const closed = await comment(other.token);
    expect(closed.statusCode).toBe(403);
    expect(closed.json().error.code).toBe('comments_closed');
  });

  it('only the owner can change or delete it', async () => {
    const owner = await acct('po_owner'); const other = await acct('po_other');
    const id = (await post(owner.token)).json().data.id as string;
    expect((await app.inject({ method: 'PATCH', url: `/v1/posts/${id}`, headers: H(other.token), payload: { visibility: 'friends' } })).statusCode).toBe(404);
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}`, headers: H(other.token) })).statusCode).toBe(404);
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}`, headers: H(owner.token) })).statusCode).toBe(200);
  });
});
