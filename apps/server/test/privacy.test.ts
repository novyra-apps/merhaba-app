import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

/** Privacy settings: who may send a friend request, whether last-seen shows, whether the country shows. */

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(400, 7)]);

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
});
afterAll(async () => { await app.close(); });

const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const getPrivacy = (t: string) => app.inject({ method: 'GET', url: '/v1/me/privacy', headers: H(t) });
const putPrivacy = (t: string, payload: any) => app.inject({ method: 'PUT', url: '/v1/me/privacy', headers: H(t), payload });
const ask = (t: string, id: string) => app.inject({ method: 'POST', url: `/v1/friends/${id}`, headers: H(t) });
const view = (t: string, id: string) => app.inject({ method: 'GET', url: `/v1/users/${id}`, headers: H(t) });

describe('privacy settings', () => {
  it('defaults to the open behaviour and saves each switch', async () => {
    const a = await acct('pv_a');
    expect((await getPrivacy(a.token)).json().data).toEqual({ friendRequestPolicy: 'everyone', lastSeenVisible: true, countryVisible: true });
    const r = await putPrivacy(a.token, { friendRequestPolicy: 'nobody', lastSeenVisible: false });
    expect(r.statusCode).toBe(200);
    expect(r.json().data).toEqual({ friendRequestPolicy: 'nobody', lastSeenVisible: false, countryVisible: true });
    expect((await putPrivacy(a.token, { countryVisible: false })).json().data.countryVisible).toBe(false);
    expect((await putPrivacy(a.token, { friendRequestPolicy: 'sometimes' })).statusCode).toBe(400);
  });

  it('refuses every request when the policy is "nobody"', async () => {
    const a = await acct('pv_b'), b = await acct('pv_c');
    await putPrivacy(b.token, { friendRequestPolicy: 'nobody' });
    const r = await ask(a.token, b.id);
    expect(r.statusCode).toBe(403);
    expect(r.json().error.code).toBe('requests_closed');
    await putPrivacy(b.token, { friendRequestPolicy: 'everyone' });
    expect((await ask(a.token, b.id)).json().data).toEqual({ status: 'requested' });
  });

  it('"friends_of_friends" accepts a request only when somebody is a friend of both', async () => {
    const a = await acct('pv_d'), b = await acct('pv_e'), c = await acct('pv_f');
    // The mutual friend is made first, while B still accepts anybody, then B closes the door.
    await ask(c.token, a.id); await app.inject({ method: 'POST', url: `/v1/friends/${c.id}/accept`, headers: H(a.token) });
    await ask(c.token, b.id); await app.inject({ method: 'POST', url: `/v1/friends/${c.id}/accept`, headers: H(b.token) });
    await putPrivacy(b.token, { friendRequestPolicy: 'friends_of_friends' });
    const d = await acct('pv_k');
    expect((await ask(d.token, b.id)).statusCode).toBe(403);   // a stranger is still refused
    const r = await ask(a.token, b.id);
    expect(r.statusCode).toBe(200);
    expect(r.json().data).toEqual({ status: 'requested' });
  });

  it('hides the country from everyone when countryVisible is off', async () => {
    const a = await acct('pv_g'), b = await acct('pv_h');
    await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(b.token), payload: { displayName: 'ليلى', country: 'DE', language: 'de', birthDate: '1998-02-02', birthYear: 1998 } });
    expect((await view(a.token, b.id)).json().data.user.country).toBe('DE');
    await putPrivacy(b.token, { countryVisible: false });
    expect((await view(a.token, b.id)).json().data.user.country).toBeNull();
  });

  it('counts on the profile page only the posts that page actually shows', async () => {
    const a = await acct('pv_i'), b = await acct('pv_j');
    const id = (await app.inject({ method: 'POST', url: '/v1/posts', headers: { ...H(b.token), 'content-type': 'application/octet-stream' }, payload: JPEG })).json().data.id as string;
    expect((await view(a.token, b.id)).json().data.postsCount).toBe(1);
    expect((await app.inject({ method: 'GET', url: `/v1/users/${b.id}/posts`, headers: H(a.token) })).json().data.posts).toHaveLength(1);
    // A hidden post is not on the grid, so it must not be in the number above it either.
    await db.query('UPDATE posts SET hidden=true WHERE id=$1', [id]);
    expect((await view(a.token, b.id)).json().data.postsCount).toBe(0);
    expect((await app.inject({ method: 'GET', url: `/v1/users/${b.id}/posts`, headers: H(a.token) })).json().data.posts).toHaveLength(0);
  });
});
