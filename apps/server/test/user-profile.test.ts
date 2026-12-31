import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

/** The other person's profile page: what it may show, and reporting a person with no call session. */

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
async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const patch = (t: string, payload: any) => app.inject({ method: 'PATCH', url: '/v1/me', headers: H(t), payload });
const view = (t: string, id: string) => app.inject({ method: 'GET', url: `/v1/users/${id}`, headers: H(t) });
const block = (t: string, id: string) => app.inject({ method: 'POST', url: `/v1/blocks/${id}`, headers: H(t) });
const report = (t: string, payload: any) => app.inject({ method: 'POST', url: '/v1/reports', headers: H(t), payload });

describe('another person\'s profile', () => {
  it('shows the public fields, the interests and the relationship, and never the private ones', async () => {
    const a = await acct('uv_a'), b = await acct('uv_b');
    await patch(b.token, { displayName: 'ليلى', bio: 'مرحبا', birthDate: '1998-02-02', birthYear: 1998, gender: 'female', genderVisible: true, country: 'DE', language: 'de' });
    await app.inject({ method: 'PUT', url: '/v1/me/preferences', headers: H(b.token), payload: { interests: ['موسيقى', 'سفر'] } });
    const r = await view(a.token, b.id);
    expect(r.statusCode).toBe(200);
    const d = r.json().data;
    expect(d.user.displayName).toBe('ليلى');
    expect(d.user.age).toBe(new Date().getUTCFullYear() - 1998);
    expect(d.user.gender).toBe('female');
    expect(d.interests).toEqual(['موسيقى', 'سفر']);
    expect(d.friendStatus).toBe('none');
    expect(d.blockedByMe).toBe(false);
    expect(d.postsCount).toBe(0);
    // Nothing private rides along.
    const raw = JSON.stringify(d);
    expect(raw).not.toContain('@example.com');
    expect(raw).not.toContain('1998-02-02');
    expect(d.user.birthYear).toBeUndefined();
  });

  it('hides the gender when its owner made it invisible', async () => {
    const a = await acct('uv_c'), b = await acct('uv_d');
    await patch(b.token, { displayName: 'سامر', birthDate: '1996-08-05', birthYear: 1996, gender: 'male', genderVisible: false });
    expect((await view(a.token, b.id)).json().data.user.gender).toBeNull();
  });

  it('follows the friendship through its steps', async () => {
    const a = await acct('uv_e'), b = await acct('uv_f');
    await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
    expect((await view(a.token, b.id)).json().data.friendStatus).toBe('requested');
    expect((await view(b.token, a.id)).json().data.friendStatus).toBe('incoming');
    await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
    expect((await view(a.token, b.id)).json().data.friendStatus).toBe('friends');
  });

  it('answers "not found" to the person who was blocked, and lets the blocker see and undo it', async () => {
    const a = await acct('uv_g'), b = await acct('uv_h');
    expect((await block(a.token, b.id)).statusCode).toBe(200);
    expect((await view(b.token, a.id)).statusCode).toBe(404);
    const mine = await view(a.token, b.id);
    expect(mine.statusCode).toBe(200);
    expect(mine.json().data.blockedByMe).toBe(true);
    const list = (await app.inject({ method: 'GET', url: '/v1/blocks', headers: H(a.token) })).json().data;
    expect(list.map((x: any) => x.id)).toEqual([b.id]);
    expect(typeof list[0].displayName).toBe('string');
  });

  it('refuses a malformed id and an unknown user', async () => {
    const a = await acct('uv_i');
    expect((await view(a.token, 'nope')).statusCode).toBe(400);
    expect((await view(a.token, '00000000-0000-4000-8000-000000000000')).statusCode).toBe(404);
  });
});

describe('reporting a person with no session', () => {
  it('records the report, dedupes a repeat, and refuses a self-report', async () => {
    const a = await acct('rp_a'), b = await acct('rp_b');
    const first = await report(a.token, { targetUserId: b.id, category: 'harassment' });
    expect(first.statusCode).toBe(200);
    expect(first.json().data.reference).toMatch(/^R-/);
    expect((await report(a.token, { targetUserId: b.id, category: 'spam' })).statusCode).toBe(409);
    expect((await report(a.token, { targetUserId: a.id, category: 'spam' })).statusCode).toBe(400);
    const row = (await db.query("SELECT scope, session_id FROM reports WHERE reported_user_id=$1", [b.id])).rows[0] as any;
    expect(row.scope).toBe('user');
    expect(row.session_id).toBeNull();
  });

  it('rejects a body that names both a session and a target, and one that names neither', async () => {
    const a = await acct('rp_c'), b = await acct('rp_d');
    expect((await report(a.token, { targetUserId: b.id, sessionId: '00000000-0000-4000-8000-000000000000', category: 'spam' })).statusCode).toBe(400);
    expect((await report(a.token, { category: 'spam' })).statusCode).toBe(400);
  });

  it('caps how many reports one account may file per hour', async () => {
    const a = await acct('rp_e');
    const targets = [];
    for (let i = 0; i < 6; i++) targets.push((await acct('rp_t' + i)).id);
    let last = 0;
    for (const t of targets) last = (await report(a.token, { targetUserId: t, category: 'spam' })).statusCode;
    expect(last).toBe(429);
  });

  it('does not let a blocked user report the blocker through the profile', async () => {
    const a = await acct('rp_f'), b = await acct('rp_g');
    await block(a.token, b.id);
    expect((await report(b.token, { targetUserId: a.id, category: 'spam' })).statusCode).toBe(404);
  });
});
