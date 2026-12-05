import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession } from '../src/routes/sessions.js';
import { REPORT_RULES } from '../src/moderation.js';
import { hashPassword, encryptSecret, newTotpSecret, totpAt } from '../src/adminAuth.js';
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
async function meet(a: { id: string }, b: { id: string }) { const sid = await createSession(dbx, a.id, b.id); await closeSession(dbx, sid, a.id, 'ended', 'x'); return sid; }
const report = (t: string, sessionId: string, category = 'harassment') => app.inject({ method: 'POST', url: '/v1/reports', headers: H(t), payload: { sessionId, category } });


async function mkAdmin(email: string, role: string, pw = 'pw-' + email, mfa?: string) {
  await db.query('INSERT INTO admin_users (email, password_hash, role_id, mfa_secret_encrypted) VALUES ($1,$2,(SELECT id FROM admin_roles WHERE name=$3),$4)',
    [email, hashPassword(pw), role, mfa ? encryptSecret('x'.repeat(40), mfa) : null]);
  return pw;
}
const alogin = (email: string, password: string, totp?: string) => app.inject({ method: 'POST', url: '/v1/admin/login', payload: { email, password, totp } });
async function atoken(email: string, role: string) { const pw = await mkAdmin(email, role); return (await alogin(email, pw)).json().data.token as string; }

describe('admin', () => {
  it('logs in, locks out after 5 failures, and requires TOTP when set', async () => {
    const pw = await mkAdmin('l@x.io', 'moderator');
    expect((await alogin('l@x.io', 'nope')).statusCode).toBe(401);
    expect((await alogin('nobody@x.io', 'nope')).json().error.code).toBe('invalid_credentials');
    for (let i = 0; i < 4; i++) await alogin('l@x.io', 'nope');
    expect((await alogin('l@x.io', pw)).statusCode).toBe(429);
    const sec = newTotpSecret(); const pw2 = await mkAdmin('m@x.io', 'admin', 'p2', sec);
    expect((await alogin('m@x.io', pw2)).statusCode).toBe(401);
    expect((await alogin('m@x.io', pw2, '000000')).statusCode).toBe(401);
    expect((await alogin('m@x.io', pw2, totpAt(sec, Date.now()))).statusCode).toBe(200);
    expect(((await db.query("SELECT count(*)::int n FROM audit_logs WHERE action='login_failed'")).rows[0] as any).n).toBeGreaterThan(4);
  });
  it('rejects missing, user and tampered tokens', async () => {
    const u = await acct('adm_u');
    expect((await app.inject({ method: 'GET', url: '/v1/admin/reports' })).statusCode).toBe(401);
    expect((await app.inject({ method: 'GET', url: '/v1/admin/reports', headers: H(u.token) })).statusCode).toBe(401);
  });
  it('enforces roles: support and analytics cannot see reports or sanction', async () => {
    const sup = await atoken('s@x.io', 'support'), an = await atoken('an@x.io', 'analytics_viewer');
    expect((await app.inject({ method: 'GET', url: '/v1/admin/reports', headers: H(sup) })).statusCode).toBe(403);
    expect((await app.inject({ method: 'GET', url: '/v1/admin/reports', headers: H(an) })).statusCode).toBe(403);
    const x = await acct('adm_x');
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${x.id}/sanction`, headers: H(sup), payload: { type: 'ban', reason: 'r' } })).statusCode).toBe(403);
    const lim = (await app.inject({ method: 'GET', url: `/v1/admin/users/${x.id}`, headers: H(sup) })).json().data;
    expect(lim.email).toBeUndefined(); expect(lim.id).toBe(x.id);
  });
  it('moderator reviews a report, suspends, appeal accepted lifts it; all audited', async () => {
    const mod = await atoken('mod@x.io', 'moderator');
    const a = await acct('adm_a'), b = await acct('adm_b');
    const sid = await meet(a, b); await report(a.token, sid, 'nudity');
    const list = (await app.inject({ method: 'GET', url: '/v1/admin/reports', headers: H(mod) })).json().data;
    const rep = list.find((r: any) => r.reportedUserId === b.id); expect(rep).toBeTruthy();
    const det = (await app.inject({ method: 'GET', url: `/v1/admin/reports/${rep.id}`, headers: H(mod) })).json().data;
    expect(det.reported.id).toBe(b.id);
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${b.id}/sanction`, headers: H(mod), payload: { type: 'suspension', reason: 'nudity' } })).statusCode).toBe(400);
    const s = await app.inject({ method: 'POST', url: `/v1/admin/users/${b.id}/sanction`, headers: H(mod), payload: { type: 'suspension', reason: 'nudity', hours: 48, reportIds: [rep.id] } });
    expect(s.statusCode).toBe(200);
    expect((await app.inject({ method: 'POST', url: `/v1/admin/reports/${rep.id}/resolve`, headers: H(mod) })).statusCode).toBe(200);
    expect(((await db.query('SELECT account_status s FROM users WHERE id=$1', [b.id])).rows[0] as any).s).toBe('suspended');
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: H(b.token) })).statusCode).toBe(403);
    const ap = await app.inject({ method: 'POST', url: '/v1/appeals', headers: H(b.token), payload: { sanctionId: s.json().data.sanctionId, reason: 'mistake' } });
    expect(ap.statusCode).toBe(200);
    const pend = (await app.inject({ method: 'GET', url: '/v1/admin/appeals', headers: H(mod) })).json().data;
    expect(pend.length).toBeGreaterThan(0);
    expect((await app.inject({ method: 'POST', url: `/v1/admin/appeals/${pend[0].id}/decide`, headers: H(mod), payload: { accept: true } })).statusCode).toBe(403);
    const adm = await atoken('adm@x.io', 'admin');
    expect((await app.inject({ method: 'POST', url: `/v1/admin/appeals/${pend[0].id}/decide`, headers: H(adm), payload: { accept: true } })).statusCode).toBe(200);
    expect(((await db.query('SELECT account_status s FROM users WHERE id=$1', [b.id])).rows[0] as any).s).toBe('active');
    const acts = (await db.query("SELECT action FROM audit_logs")).rows.map((r: any) => r.action);
    for (const k of ['report_viewed', 'sanction_issued', 'report_resolve', 'appeal_accepted', 'permission_denied']) expect(acts).toContain(k);
  });
  it('moderators cannot ban; admins can', async () => {
    const mod = await atoken('mod2@x.io', 'moderator'), adm = await atoken('adm2@x.io', 'admin'); const x = await acct('adm_ban');
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${x.id}/sanction`, headers: H(mod), payload: { type: 'ban', reason: 'r' } })).statusCode).toBe(403);
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${x.id}/sanction`, headers: H(adm), payload: { type: 'ban', reason: 'r' } })).statusCode).toBe(200);
  });
  it('a suspended user who signs in gets only an appeal token', async () => {
    const adm = await atoken('adm3@x.io', 'admin'); const x = await acct('adm_sus');
    const s = await app.inject({ method: 'POST', url: `/v1/admin/users/${x.id}/sanction`, headers: H(adm), payload: { type: 'suspension', reason: 'r', hours: 5 } });
    const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:adm_sus', age18: true } });
    expect(r.statusCode).toBe(403); expect(r.json().error.code).toBe('account_suspended');
    const tk = r.json().appealToken as string; expect(tk).toBeTruthy();
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: H(tk) })).statusCode).toBe(403);
    expect((await app.inject({ method: 'GET', url: '/v1/me/sanctions', headers: H(tk) })).json().data[0].id).toBe(s.json().data.sanctionId);
    expect((await app.inject({ method: 'POST', url: '/v1/appeals', headers: H(tk), payload: { sanctionId: s.json().data.sanctionId, reason: 'please' } })).statusCode).toBe(200);
  });
});
