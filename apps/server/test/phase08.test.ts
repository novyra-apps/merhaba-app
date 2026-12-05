import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession } from '../src/routes/sessions.js';
import { REPORT_RULES } from '../src/moderation.js';
import { hashPassword } from '../src/adminAuth.js';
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



async function mk(email: string, role: string) {
  await db.query('INSERT INTO admin_users (email, password_hash, role_id) VALUES ($1,$2,(SELECT id FROM admin_roles WHERE name=$3))', [email, hashPassword('pw'), role]);
  return (await app.inject({ method: 'POST', url: '/v1/admin/login', payload: { email, password: 'pw' } })).json().data.token as string;
}
const call = (t: string, method: string, url: string, payload?: unknown) => app.inject({ method: method as any, url, headers: H(t), payload: payload as any });

describe('admin modules', () => {
  it('overview, analytics and export return real numbers from the database', async () => {
    const adm = await mk('o@x.io', 'admin');
    const a = await acct('ov_a'), b = await acct('ov_b'); const sid = await meet(a, b); await report(a.token, sid, 'threats');
    const o = (await call(adm, 'GET', '/v1/admin/overview')).json().data;
    expect(o.totalUsers).toBeGreaterThanOrEqual(2); expect(o.totalSessions).toBeGreaterThanOrEqual(1); expect(o.reportsAwaitingReview).toBeGreaterThanOrEqual(1);
    expect(o.matchingWaitSeconds).toBeNull(); expect(o.health.database).toBe('up');
    const an = (await call(adm, "GET", "/v1/admin/analytics")).json().data;
    expect(an.registrations).toHaveLength(30); expect(an.reportsByCategory.find((r: any) => r.category === 'threats').count).toBeGreaterThanOrEqual(1);
    expect(an.activeUsers.at(-1).daily).toBeGreaterThanOrEqual(2);
    expect((await call(adm, 'GET', '/v1/admin/analytics?from=2026-01-01&to=2028-01-01')).statusCode).toBe(400);
    const csv = await call(adm, 'GET', '/v1/admin/analytics/export?metric=reportsByCategory');
    expect(csv.headers['content-type']).toMatch(/text\/csv/); expect(csv.body.startsWith('category,count')).toBe(true);
    expect(csv.body).not.toMatch(/example\.com|[0-9a-f]{8}-[0-9a-f]{4}/);          // aggregates only
    expect((await call(adm, 'GET', '/v1/admin/analytics/export?metric=nope')).statusCode).toBe(400);
  });
  it('user search: id, exact email for full roles only, status filter, and a limited view for support', async () => {
    const adm = await mk('u@x.io', 'admin'), sup = await mk('us@x.io', 'support');
    const x = await acct('srch_x');
    expect((await call(adm, 'GET', `/v1/admin/users?q=${x.id}`)).json().data[0].id).toBe(x.id);
    expect((await call(adm, 'GET', '/v1/admin/users?q=srch_x@example.com')).json().data[0].id).toBe(x.id);
    expect((await call(adm, 'GET', '/v1/admin/users?q=srch_x@exam')).json().data).toHaveLength(0);        // no fuzzy email search
    expect((await call(sup, 'GET', '/v1/admin/users?q=srch_x@example.com')).json().data).toHaveLength(0);   // support cannot search by email
    const s = (await call(sup, 'GET', `/v1/admin/users?q=${x.id}`)).json().data[0];
    expect(s.id).toBe(x.id); expect(s.country).toBeUndefined();
    expect((await call(adm, 'GET', '/v1/admin/users?status=banned')).json().data.every((u: any) => u.status === 'banned')).toBe(true);
  });
  it('restore lifts every active sanction; notes are stored; reject needs a reason; reporter hidden from roles without user access', async () => {
    const adm = await mk('r@x.io', 'admin'); const mod = await mk('rm@x.io', 'moderator');
    const a = await acct('rs_a'), b = await acct('rs_b'); const sid = await meet(a, b); await report(a.token, sid, 'spam');
    await call(adm, 'POST', `/v1/admin/users/${b.id}/sanction`, { type: 'suspension', reason: 'x', hours: 5 });
    await call(adm, 'POST', `/v1/admin/users/${b.id}/sanction`, { type: 'ban', reason: 'y' });
    expect(((await call(adm, 'POST', `/v1/admin/users/${b.id}/restore`)).json().data.reversed)).toBe(2);
    expect(((await db.query('SELECT account_status s FROM users WHERE id=$1', [b.id])).rows[0] as any).s).toBe('active');
    const rep = (await call(adm, 'GET', '/v1/admin/reports?q=' + ((await db.query('SELECT reference FROM reports WHERE session_id=$1', [sid])).rows[0] as any).reference)).json().data[0];
    expect((await call(adm, 'POST', `/v1/admin/reports/${rep.id}/reject`, {})).json().error.code).toBe('reason_required');
    expect((await call(adm, 'POST', `/v1/admin/reports/${rep.id}/reject`, { reason: 'no evidence' })).statusCode).toBe(200);
    expect((await call(adm, 'POST', '/v1/admin/notes', { targetType: 'report', targetId: rep.id, note: 'checked twice' })).statusCode).toBe(200);
    const notes = (await call(adm, 'GET', `/v1/admin/notes?targetType=report&targetId=${rep.id}`)).json().data;
    expect(notes.map((n: any) => n.note).sort()).toEqual(['Rejected: no evidence', 'checked twice']);
    const det = (await call(adm, 'GET', `/v1/admin/reports/${rep.id}`)).json().data;
    expect(det.session.status).toBeTruthy(); expect(det.reportedHistory.sanctions).toBe(2); expect(det.reporter.id).toBe(a.id);
    await db.query("UPDATE admin_roles SET permissions = array_remove(permissions,'users.read') WHERE name='moderator'");
    const det2 = (await call(mod, 'GET', `/v1/admin/reports/${rep.id}`)).json().data;
    expect(det2.reporter).toBeNull();
    await db.query("UPDATE admin_roles SET permissions = array_append(permissions,'users.read') WHERE name='moderator'");
  });
  it('settings: unknown keys, critical confirmation, audit trail, and maintenance mode blocks users but not admins or health', async () => {
    const adm = await mk('s@x.io', 'admin'); const u = await acct('mt_u');
    expect((await call(adm, 'PUT', '/v1/admin/settings/nope', { value: {} })).statusCode).toBe(404);
    expect((await call(adm, 'PUT', '/v1/admin/settings/feature_flags', { value: { newHome: true } })).statusCode).toBe(200);
    expect((await call(adm, 'PUT', '/v1/admin/settings/maintenance', { value: { enabled: true, message: 'back soon' } })).json().error.code).toBe('confirmation_required');
    expect((await call(adm, 'PUT', '/v1/admin/settings/maintenance', { value: { enabled: 'yes' }, confirm: 'maintenance' })).statusCode).toBe(400);
    expect((await call(adm, 'PUT', '/v1/admin/settings/maintenance', { value: { enabled: true, message: 'back soon' }, confirm: 'maintenance' })).statusCode).toBe(200);
    expect((await call(u.token, 'GET', '/v1/me')).json().error.code).toBe('maintenance');
    expect((await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:mt_u', age18: true } })).statusCode).toBe(503);
    expect((await app.inject({ method: 'GET', url: '/v1/health' })).statusCode).toBe(200);
    expect((await call(adm, 'GET', '/v1/admin/settings')).statusCode).toBe(200);
    expect((await call(adm, 'PUT', '/v1/admin/settings/maintenance', { value: { enabled: false }, confirm: 'maintenance' })).statusCode).toBe(200);
    expect((await call(u.token, 'GET', '/v1/me')).statusCode).toBe(200);
    const log = (await db.query("SELECT metadata FROM audit_logs WHERE action='setting_changed' AND metadata->>'key'='maintenance' ORDER BY created_at")).rows as any[];
    expect(log).toHaveLength(2); expect(log[1].metadata.old.enabled).toBe(true);
  });
  it('permission matrix: every admin endpoint against every role', async () => {
    const roles = ['super_admin', 'admin', 'moderator', 'support', 'analytics_viewer'];
    const tok: Record<string, string> = {}; for (const r of roles) tok[r] = await mk(`m_${r}@x.io`, r);
    const x = await acct('pm_x'); const z = '00000000-0000-4000-8000-000000000000';
    // [method, url, body, roles that must NOT get 403]
    const M: Array<[string, string, unknown, string[]]> = [
      ['GET', '/v1/admin/reports', undefined, ['super_admin', 'admin', 'moderator']],
      ['POST', `/v1/admin/reports/${z}/resolve`, {}, ['super_admin', 'admin', 'moderator']],
      ['GET', `/v1/admin/users/${x.id}`, undefined, ['super_admin', 'admin', 'moderator', 'support']],
      ['GET', '/v1/admin/users', undefined, ['super_admin', 'admin', 'moderator', 'support']],
      ['POST', `/v1/admin/users/${z}/sanction`, { type: 'warning', reason: 'r' }, ['super_admin', 'admin', 'moderator']],
      ['POST', `/v1/admin/users/${z}/restore`, {}, ['super_admin', 'admin', 'moderator']],
      ['POST', `/v1/admin/sanctions/${z}/reverse`, {}, ['super_admin', 'admin', 'moderator']],
      ['GET', '/v1/admin/appeals', undefined, ['super_admin', 'admin', 'moderator', 'support']],
      ['GET', `/v1/admin/appeals/${z}`, undefined, ['super_admin', 'admin', 'moderator', 'support']],
      ['POST', `/v1/admin/appeals/${z}/decide`, { accept: true }, ['super_admin', 'admin']],
      ['POST', '/v1/admin/notes', { targetType: 'user', targetId: z, note: 'n' }, ['super_admin', 'admin', 'moderator']],
      ['GET', `/v1/admin/notes?targetType=user&targetId=${z}`, undefined, ['super_admin', 'admin', 'moderator']],
      ['GET', '/v1/admin/overview', undefined, ['super_admin', 'admin', 'analytics_viewer']],
      ['GET', '/v1/admin/analytics', undefined, ['super_admin', 'admin', 'analytics_viewer']],
      ['GET', '/v1/admin/analytics/export?metric=sessions', undefined, ['super_admin', 'admin']],
      ['GET', '/v1/admin/settings', undefined, ['super_admin', 'admin']],
      ['PUT', '/v1/admin/settings/feature_flags', { value: {} }, ['super_admin', 'admin']],
    ];
    for (const [method, url, body, allowed] of M) for (const r of roles) {
      const res = await call(tok[r], method, url, body);
      const forbidden = res.statusCode === 403;
      expect(forbidden, `${r} ${method} ${url} -> ${res.statusCode}`).toBe(!allowed.includes(r));
    }
    for (const [method, url, body] of M) expect((await app.inject({ method: method as any, url, payload: body as any })).statusCode, url).toBe(401);
  });
});
