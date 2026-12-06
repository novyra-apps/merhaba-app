import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession, SessionError } from '../src/routes/sessions.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
const SECRET = 'x'.repeat(40);
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
// Fake Google: the token string "tok:<sub>:<name>" stands for a valid ID token; anything else is rejected.
const google: GoogleVerifier = async (t) => {
  const m = /^tok:(\w+):(\w+)$/.exec(t);
  return m ? { sub: m[1], email: `${m[2]}@example.com`, emailVerified: true, name: m[2], picture: 'https://example.com/p.png' } : null;
};
const post = (url: string, payload: any, token?: string) => app.inject({ method: 'POST', url, payload, headers: token ? { authorization: `Bearer ${token}` } : {} });
const call = (method: any, url: string, token?: string, payload?: any) => app.inject({ method, url, payload, headers: token ? { authorization: `Bearer ${token}` } : {} });
async function login(sub: string, name: string) {
  const r = await post('/v1/auth/google', { idToken: `tok:${sub}:${name}`, age18: true });
  return r.json().data as { accessToken: string; refreshToken: string; isNewUser: boolean };
}
const uid = async (sub: string) => (await db.query("SELECT id FROM users WHERE provider_subject=$1", [sub])).rows[0] as any;

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: SECRET } as any), { db: dbx, google });
});

describe('google auth', () => {
  it('rejects an invalid Google token', async () => {
    expect((await post('/v1/auth/google', { idToken: 'garbage-token-value', age18: true })).statusCode).toBe(401);
  });
  it('requires the 18+ declaration for a new account and creates nothing without it', async () => {
    const r = await post('/v1/auth/google', { idToken: 'tok:s0:zed' });
    expect(r.statusCode).toBe(403);
    expect(r.json().error.code).toBe('age_declaration_required');
    expect(await uid('s0')).toBeUndefined();
  });
  it('creates a new user with age_declared_18 and preferences row, then logs in again without duplicating', async () => {
    const a = await login('s1', 'ali');
    expect(a.isNewUser).toBe(true);
    const b = await post('/v1/auth/google', { idToken: 'tok:s1:ali' });
    expect(b.statusCode).toBe(200);
    expect(b.json().data.isNewUser).toBe(false);
    const n = (await db.query("SELECT count(*)::int n FROM users WHERE provider_subject='s1'")).rows[0] as any;
    expect(n.n).toBe(1);
    const u = (await db.query("SELECT age_declared_18, verification_status FROM users WHERE provider_subject='s1'")).rows[0] as any;
    expect(u.age_declared_18).toBe(true);
    expect(u.verification_status).toBe('email_verified');
  });
  it('stores only hashes of refresh tokens', async () => {
    const a = await login('s1', 'ali');
    const r = (await db.query('SELECT token_hash FROM refresh_tokens WHERE token_hash=$1', [a.refreshToken])).rows;
    expect(r.length).toBe(0);
  });
  it('blocks suspended accounts from signing in', async () => {
    await login('s2', 'sus');
    await db.query("UPDATE users SET account_status='suspended' WHERE provider_subject='s2'");
    const r = await post('/v1/auth/google', { idToken: 'tok:s2:sus' });
    expect(r.statusCode).toBe(403);
  });
});

describe('refresh tokens', () => {
  it('rotates, and reuse of an old token revokes the family', async () => {
    const a = await login('r1', 'rot');
    const r1 = await post('/v1/auth/refresh', { refreshToken: a.refreshToken });
    expect(r1.statusCode).toBe(200);
    const next = r1.json().data.refreshToken;
    expect(next).not.toBe(a.refreshToken);
    const reuse = await post('/v1/auth/refresh', { refreshToken: a.refreshToken });
    expect(reuse.statusCode).toBe(401);
    expect(reuse.json().error.code).toBe('token_reused');
    expect((await post('/v1/auth/refresh', { refreshToken: next })).statusCode).toBe(401);
  });
  it('logout revokes the token family', async () => {
    const a = await login('r2', 'out');
    await post('/v1/auth/logout', { refreshToken: a.refreshToken });
    expect((await post('/v1/auth/refresh', { refreshToken: a.refreshToken })).statusCode).toBe(401);
  });
  it('rejects expired refresh tokens', async () => {
    const a = await login('r3', 'exp');
    await db.query("UPDATE refresh_tokens SET expires_at = now() - interval '1 day' WHERE user_id=(SELECT id FROM users WHERE provider_subject='r3')");
    expect((await post('/v1/auth/refresh', { refreshToken: a.refreshToken })).json().error.code).toBe('token_expired');
  });
});

describe('profile', () => {
  it('requires a valid access token', async () => {
    expect((await call('GET', '/v1/me')).statusCode).toBe(401);
    expect((await call('GET', '/v1/me', 'not.a.jwt')).statusCode).toBe(401);
  });
  it('reads and updates own profile', async () => {
    const a = await login('p1', 'pat');
    const me = (await call('GET', '/v1/me', a.accessToken)).json().data;
    expect(me.displayName).toBe('pat');
    const r = await call('PATCH', '/v1/me', a.accessToken, { displayName: 'Pat', bio: 'hi', country: 'tr', language: 'ar', gender: 'male', birthYear: 1996 });
    expect(r.statusCode).toBe(200);
    expect(r.json().data.country).toBe('TR');
    expect(r.json().data.displayName).toBe('Pat');
  });
  it('rejects under-18 birth year, bad image url, unknown fields, empty patch', async () => {
    const a = await login('p2', 'kid');
    const y = new Date().getUTCFullYear();
    expect((await call('PATCH', '/v1/me', a.accessToken, { birthYear: y - 17 })).json().error.code).toBe('under_age');
    expect((await call('PATCH', '/v1/me', a.accessToken, { birthYear: y - 18 })).statusCode).toBe(200);
    expect((await call('PATCH', '/v1/me', a.accessToken, { profileImage: 'http://x.com/a.png' })).statusCode).toBe(400);
    expect((await call('PATCH', '/v1/me', a.accessToken, { accountStatus: 'banned' })).statusCode).toBe(400);
    expect((await call('PATCH', '/v1/me', a.accessToken, {})).statusCode).toBe(400);
  });
  it('accepts Arabic-Indic digits in birthDate (old Android locale bug)', async () => {
    const a = await login('p3', 'locale');
    const r = await call('PATCH', '/v1/me', a.accessToken, { birthDate: '١٩٩٦-٠٨-٠٥', birthYear: 1996 });
    expect(r.statusCode).toBe(200);
    expect(r.json().data.birthDate).toBe('1996-08-05');
  });
  it('updates preferences with partial semantics', async () => {
    const a = await login('p3', 'pref');
    await call('PUT', '/v1/me/preferences', a.accessToken, { preferredCountry: 'de', interests: ['music'] });
    await call('PUT', '/v1/me/preferences', a.accessToken, { preferredGender: 'female' });
    const p = (await call('GET', '/v1/me', a.accessToken)).json().data.preferences;
    expect(p).toEqual({ preferredCountry: 'DE', preferredLanguage: null, preferredGender: 'female', interests: ['music'] });
  });
  it('delete suspends the account, ends open sessions and revokes tokens', async () => {
    const a = await login('d1', 'del'); await login('d2', 'peer');
    const sid = await createSession(dbx, (await uid('d1')).id, (await uid('d2')).id);
    expect((await call('DELETE', '/v1/me', a.accessToken)).statusCode).toBe(200);
    const u = (await db.query("SELECT account_status, email, display_name, provider_subject FROM users WHERE id=$1", [(await uid('d2')).id])).rows[0] as any;
    expect(u.account_status).toBe('active');
    const d = (await db.query("SELECT account_status, email, display_name FROM users WHERE id=$1", [(await uid('d1')).id])).rows[0] as any;
    expect(d.account_status).toBe('pending_deletion'); expect(d.display_name).toBe('del'); // data kept during the grace period
    const s = (await db.query('SELECT status, termination_reason FROM sessions WHERE id=$1', [sid])).rows[0] as any;
    expect(s).toEqual({ status: 'ended', termination_reason: 'account_deleted' });
    expect((await call('GET', '/v1/me', a.accessToken)).statusCode).toBe(401);
    expect((await post('/v1/auth/refresh', { refreshToken: a.refreshToken })).statusCode).toBe(401);
  });
});

describe('sessions', () => {
  it('creates, shows current with only the public peer profile, ends and lists history', async () => {
    const a = await login('x1', 'amy'); const b = await login('x2', 'bob');
    await call('PATCH', '/v1/me', b.accessToken, { gender: 'male', birthYear: 1990, bio: 'bob bio' });
    const ia = (await uid('x1')).id, ib = (await uid('x2')).id;
    const sid = await createSession(dbx, ia, ib);
    const cur = (await call('GET', '/v1/sessions/current', a.accessToken)).json().data;
    expect(cur.id).toBe(sid);
    expect(cur.peer.displayName).toBe('bob');
    expect(cur.peer.gender).toBeNull();          // gender_visible is false
    expect(cur.peer.birthYear).toBeUndefined();   // private
    expect(cur.peer.email).toBeUndefined();
    await closeSession(dbx, sid, ia, 'active', '');
    expect((await call('GET', '/v1/sessions/current', b.accessToken)).json().data.status).toBe('active');
    expect((await call('POST', `/v1/sessions/${sid}/end`, a.accessToken)).statusCode).toBe(200);
    expect((await call('POST', `/v1/sessions/${sid}/end`, a.accessToken)).statusCode).toBe(200); // idempotent
    expect((await call('GET', '/v1/sessions/current', a.accessToken)).json().data).toBeNull();
    const h = (await call('GET', '/v1/sessions', a.accessToken)).json().data;
    expect(h[0]).toMatchObject({ id: sid, status: 'ended', reason: 'user_ended' });
  });
  it('shows gender only when the owner makes it visible', async () => {
    const a = await login('v1', 'vis'); const b = await login('v2', 'seer');
    await call('PATCH', '/v1/me', a.accessToken, { gender: 'female', genderVisible: true });
    await createSession(dbx, (await uid('v1')).id, (await uid('v2')).id);
    expect((await call('GET', '/v1/sessions/current', b.accessToken)).json().data.peer.gender).toBe('female');
  });
  it('a non-participant cannot end a session', async () => {
    await login('o1', 'o1'); await login('o2', 'o2'); const c = await login('o3', 'o3');
    const sid = await createSession(dbx, (await uid('o1')).id, (await uid('o2')).id);
    expect((await call('POST', `/v1/sessions/${sid}/end`, c.accessToken)).statusCode).toBe(404);
  });
  it('refuses blocked pairs, same user, inactive users and double sessions', async () => {
    await login('b1', 'b1'); await login('b2', 'b2'); await login('b3', 'b3');
    const [i1, i2, i3] = [(await uid('b1')).id, (await uid('b2')).id, (await uid('b3')).id];
    await db.query('INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2)', [i2, i1]);
    await expect(createSession(dbx, i1, i2)).rejects.toMatchObject({ code: 'blocked' });
    await expect(createSession(dbx, i1, i1)).rejects.toMatchObject({ code: 'same_user' });
    await db.query("UPDATE users SET account_status='banned' WHERE id=$1", [i3]);
    await expect(createSession(dbx, i1, i3)).rejects.toMatchObject({ code: 'user_inactive' });
    await db.query("UPDATE users SET account_status='active' WHERE id=$1", [i3]);
    await createSession(dbx, i1, i3);
    await login('b4', 'b4');
    await expect(createSession(dbx, (await uid('b4')).id, i3)).rejects.toBeInstanceOf(SessionError);
    await expect(createSession(dbx, (await uid('b4')).id, i3)).rejects.toMatchObject({ code: 'already_in_session' });
  });
});
