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
// Smallest buffers with valid magic bytes (routes sniff these, never the declared type).
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(200, 7)]);
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(200, 9)]);
const postPhoto = (t: string, img: Buffer, caption = '') =>
  app.inject({ method: 'POST', url: '/v1/posts', headers: { ...H(t), 'content-type': 'application/octet-stream', 'x-caption': encodeURIComponent(caption) }, payload: img });
const feed = async (t: string, before?: string) =>
  (await app.inject({ method: 'GET', url: '/v1/posts' + (before ? `?before=${encodeURIComponent(before)}` : ''), headers: H(t) })).json().data.posts;
// Tests share one database: scope feed reads to the author the test cares about.
const feedFrom = async (t: string, ownerId: string, before?: string) => (await feed(t, before)).filter((p: any) => p.owner.id === ownerId);
const befriend = async (a: { token: string; id: string }, b: { token: string; id: string }) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};

describe('post photos without a bearer token (signed links)', () => {
  it('serves the feed photo through its signed URL, and refuses a bad or expired signature', async () => {
    const a = await acct('sig_a');
    const id = (await postPhoto(a.token, JPEG, 'signed')).json().data.id as string;
    const row = (await feedFrom(a.token, a.id)).find((p: any) => p.id === id);
    expect(typeof row.photoUrl).toBe('string');
    expect(row.photoUrl).toContain('sig=');
    // No Authorization header at all: the signature is the permission.
    const anon = await app.inject({ method: 'GET', url: row.photoUrl });
    expect(anon.statusCode).toBe(200);
    expect(anon.headers['content-type']).toContain('image/jpeg');
    expect(anon.rawPayload.length).toBe(JPEG.length);
    expect(anon.rawPayload[0]).toBe(0xff);
    // Tampered signature.
    const bad = await app.inject({ method: 'GET', url: row.photoUrl.replace(/sig=[0-9a-f]+/, 'sig=' + 'a'.repeat(40)) });
    expect(bad.statusCode).toBe(403);
    // Expired window.
    const exp = Number(new URL('http://x' + row.photoUrl).searchParams.get('exp'));
    const expired = await app.inject({ method: 'GET', url: row.photoUrl.replace('exp=' + exp, 'exp=' + (exp - 7200)) });
    expect(expired.statusCode).toBe(403);
    // No signature and no token is still refused.
    expect((await app.inject({ method: 'GET', url: `/v1/posts/${id}/photo` })).statusCode).toBe(401);
  });

});

describe('posts', () => {
  it('publishes a JPEG with caption, lists it in the feed with counts, and serves the photo bytes', async () => {
    const a = await acct('pp_a');
    const r = await postPhoto(a.token, JPEG, 'hello مرحبا');
    expect(r.statusCode).toBe(200);
    const id = r.json().data.id as string;
    const f = await feedFrom(a.token, a.id);
    expect(f).toHaveLength(1);
    expect(f[0].caption).toBe('hello مرحبا');
    expect(f[0].mine).toBe(true);
    expect(f[0].likes).toBe(0);
    expect(f[0].owner.id).toBe(a.id);
    const ph = await app.inject({ method: 'GET', url: `/v1/posts/${id}/photo`, headers: H(a.token) });
    expect(ph.statusCode).toBe(200);
    expect(ph.headers['content-type']).toBe('image/jpeg');
    expect(ph.rawPayload.equals(JPEG)).toBe(true);
  });

  it('puts a real age on the post owner, taken from the birth year', async () => {
    const a = await acct('age_a');
    await db.query('UPDATE users SET birth_year=$1 WHERE id=$2', [1996, a.id]);
    await postPhoto(a.token, JPEG, 'age');
    const mine = (await app.inject({ method: 'GET', url: `/v1/users/${a.id}/posts`, headers: H(a.token) })).json().data.posts;
    expect(mine[0].owner.age).toBe(new Date().getUTCFullYear() - 1996);
  });

  it('returns one person\'s own posts for the profile grid', async () => {
    const a = await acct('prof_a');
    const b = await acct('prof_b');
    const id = (await postPhoto(a.token, JPEG, 'mine')).json().data.id as string;
    const mine = (await app.inject({ method: 'GET', url: `/v1/users/${a.id}/posts`, headers: H(a.token) })).json().data.posts;
    expect(mine).toHaveLength(1);
    expect(mine[0].id).toBe(id);
    expect(mine[0].photoUrl).toContain('/photo?');
    const other = (await app.inject({ method: 'GET', url: `/v1/users/${b.id}/posts`, headers: H(a.token) })).json().data.posts;
    expect(other).toHaveLength(0);
  });

  it('rejects non-image bytes and accepts PNG', async () => {
    const a = await acct('pp_b');
    expect((await postPhoto(a.token, Buffer.alloc(500, 1))).json().error.code).toBe('unsupported_image');
    expect((await postPhoto(a.token, PNG)).statusCode).toBe(200);
  });

  it('likes, unlikes and comments update counts and notify the owner', async () => {
    const a = await acct('pp_c'), b = await acct('pp_d');
    const id = (await postPhoto(a.token, JPEG)).json().data.id as string;
    const like = await app.inject({ method: 'POST', url: `/v1/posts/${id}/like`, headers: H(b.token) });
    expect(like.json().data.likes).toBe(1);
    expect((await app.inject({ method: 'POST', url: `/v1/posts/${id}/like`, headers: H(b.token) })).json().data.likes).toBe(1); // idempotent
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}/like`, headers: H(b.token) })).json().data.likes).toBe(0);
    await app.inject({ method: 'POST', url: `/v1/posts/${id}/comments`, headers: H(b.token), payload: { text: 'nice' } });
    const cs = (await app.inject({ method: 'GET', url: `/v1/posts/${id}/comments`, headers: H(a.token) })).json().data.comments;
    expect(cs).toHaveLength(1);
    expect(cs[0].text).toBe('nice');
    expect(cs[0].author.id).toBe(b.id);
    const f = await feedFrom(a.token, a.id);
    expect(f[0].comments).toBe(1);
    const na = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.items;
    expect(na.some((x: any) => x.type === 'post_like')).toBe(true);
    expect(na.some((x: any) => x.type === 'post_comment')).toBe(true);
  });

  it('only the owner can delete a post; deleted posts leave the feed', async () => {
    const a = await acct('pp_e'), b = await acct('pp_f');
    const id = (await postPhoto(a.token, JPEG)).json().data.id as string;
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}`, headers: H(b.token) })).statusCode).toBe(404);
    expect((await app.inject({ method: 'DELETE', url: `/v1/posts/${id}`, headers: H(a.token) })).statusCode).toBe(200);
    expect(await feedFrom(a.token, a.id)).toHaveLength(0);
  });

  it('three distinct reporters in 24h hide a photo from the feed and photo endpoint', async () => {
    const a = await acct('pp_g');
    const r1 = await acct('pp_h'), r2 = await acct('pp_i'), r3 = await acct('pp_j');
    const id = (await postPhoto(a.token, JPEG)).json().data.id as string;
    for (const r of [r1, r2]) {
      const x = await app.inject({ method: 'POST', url: `/v1/posts/${id}/report`, headers: H(r.token), payload: { reason: 'user_report' } });
      expect(x.json().data.hidden).toBe(false);
    }
    const third = await app.inject({ method: 'POST', url: `/v1/posts/${id}/report`, headers: H(r3.token), payload: { reason: 'user_report' } });
    expect(third.json().data.hidden).toBe(true);
    expect(await feedFrom(r1.token, a.id)).toHaveLength(0);
    expect((await app.inject({ method: 'GET', url: `/v1/posts/${id}/photo`, headers: H(a.token) })).statusCode).toBe(404);
  });

  it('a block in either direction removes the post from the feed', async () => {
    const a = await acct('pp_k'), b = await acct('pp_l');
    await postPhoto(a.token, JPEG);
    expect(await feedFrom(b.token, a.id)).toHaveLength(1);
    await app.inject({ method: 'POST', url: `/v1/blocks/${a.id}`, headers: H(b.token) });
    expect(await feedFrom(b.token, a.id)).toHaveLength(0);
  });

  it('paginates with the before cursor', async () => {
    const a = await acct('pp_m');
    await postPhoto(a.token, JPEG, 'one');
    await new Promise((r) => setTimeout(r, 5));
    await postPhoto(a.token, JPEG, 'two');
    const f = await feedFrom(a.token, a.id);
    expect(f.map((p: any) => p.caption)).toEqual(['two', 'one']);
    const older = await feedFrom(a.token, a.id, f[0].createdAt);
    expect(older.map((p: any) => p.caption)).toEqual(['one']);
  });
});

describe('chats', () => {
  it('refuses messages between non-friends with not_friends', async () => {
    const a = await acct('cc_a'), b = await acct('cc_b');
    const r = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'hi' } });
    expect(r.statusCode).toBe(403);
    expect(r.json().error.code).toBe('not_friends');
  });

  it('friends exchange messages, read them incrementally, and see the chat summary', async () => {
    const a = await acct('cc_c'), b = await acct('cc_d');
    await befriend(a, b);
    const s = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'أهلا' } });
    expect(s.statusCode).toBe(200);
    const first = s.json().data.id as number;
    await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/messages`, headers: H(b.token), payload: { text: 'هلا والله' } });
    const thread = (await app.inject({ method: 'GET', url: `/v1/chats/${b.id}/messages`, headers: H(a.token) })).json().data.messages;
    expect(thread).toHaveLength(2);
    expect(thread[0].mine).toBe(true);
    expect(thread[0].text).toBe('أهلا');
    expect(thread[1].mine).toBe(false);
    const inc = (await app.inject({ method: 'GET', url: `/v1/chats/${b.id}/messages?after=${first}`, headers: H(a.token) })).json().data.messages;
    expect(inc).toHaveLength(1);
    expect(inc[0].text).toBe('هلا والله');
    const chats = (await app.inject({ method: 'GET', url: '/v1/chats', headers: H(a.token) })).json().data.chats;
    expect(chats).toHaveLength(1);
    expect(chats[0].with.id).toBe(b.id);
    expect(chats[0].last).toBe('هلا والله');
  });

  it('blocking ends messaging both ways', async () => {
    const a = await acct('cc_e'), b = await acct('cc_f');
    await befriend(a, b);
    await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: H(a.token) });
    const r = await app.inject({ method: 'POST', url: `/v1/chats/${a.id}/messages`, headers: H(b.token), payload: { text: 'hi' } });
    expect(r.statusCode).toBe(403);
    expect(r.json().error.code).toBe('blocked');
  });

  it('rejects empty and oversized text', async () => {
    const a = await acct('cc_g'), b = await acct('cc_h');
    await befriend(a, b);
    expect((await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: '   ' } })).statusCode).toBe(400);
    expect((await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'x'.repeat(501) } })).statusCode).toBe(400);
  });
});
