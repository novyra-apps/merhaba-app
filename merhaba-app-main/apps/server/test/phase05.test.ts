import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession } from '../src/routes/sessions.js';
import { REPORT_RULES } from '../src/moderation.js';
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

describe('reports', () => {
  it('files a report against the other participant with a reference and priority', async () => {
    const a = await acct('a1'), b = await acct('b1');
    const sid = await meet(a, b);
    const r = await report(a.token, sid, 'threats');
    expect(r.statusCode).toBe(200); expect(r.json().data.reference).toMatch(/^R-[0-9A-F]{10}$/);
    const row = (await db.query('SELECT reporter_id, reported_user_id, priority, status FROM reports WHERE session_id=$1', [sid])).rows[0] as any;
    expect(row).toEqual({ reporter_id: a.id, reported_user_id: b.id, priority: 2, status: 'pending' });
  });
  it('rejects outsiders, duplicates, bad categories and unknown fields', async () => {
    const a = await acct('a2'), b = await acct('b2'), c = await acct('c2');
    const sid = await meet(a, b);
    expect((await report(c.token, sid)).statusCode).toBe(404);
    expect((await report(a.token, sid)).statusCode).toBe(200);
    expect((await report(a.token, sid)).json().error.code).toBe('duplicate_report');
    expect((await report(b.token, sid, 'nonsense')).statusCode).toBe(400);
    expect((await app.inject({ method: 'POST', url: '/v1/reports', headers: H(b.token), payload: { sessionId: sid, category: 'spam', reportedUserId: a.id } })).statusCode).toBe(400);
  });
  it('rate limits a reporter', async () => {
    const a = await acct('a3');
    for (let i = 0; i < REPORT_RULES.reportsPerHourPerReporter; i++) { const x = await acct('t3_' + i); await report(a.token, await meet(a, x)); }
    const y = await acct('t3_over');
    expect((await report(a.token, await meet(a, y))).statusCode).toBe(429);
  });
});

describe('auto suspension and appeals', () => {
  it('suspends after enough distinct reporters, blocks login and API, allows appeal, and lifts after expiry', async () => {
    const bad = await acct('bad');
    for (let i = 0; i < REPORT_RULES.distinctReportersToSuspend; i++) {
      const r = await acct('rep' + i);
      expect((await report(r.token, await meet(r, bad))).statusCode).toBe(200);
      const st = ((await db.query('SELECT account_status s FROM users WHERE id=$1', [bad.id])).rows[0] as any).s;
      expect(st).toBe(i === REPORT_RULES.distinctReportersToSuspend - 1 ? 'suspended' : 'active');
    }
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: H(bad.token) })).json().error.code).toBe('account_suspended');
    expect((await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:bad' } })).statusCode).toBe(403);
    const sanctions = (await app.inject({ method: 'GET', url: '/v1/me/sanctions', headers: H(bad.token) })).json().data;
    expect(sanctions[0]).toMatchObject({ type: 'suspension', status: 'active' });
    const ap = await app.inject({ method: 'POST', url: '/v1/appeals', headers: H(bad.token), payload: { sanctionId: sanctions[0].id, reason: 'mistake' } });
    expect(ap.statusCode).toBe(200);
    expect((await app.inject({ method: 'POST', url: '/v1/appeals', headers: H(bad.token), payload: { sanctionId: sanctions[0].id, reason: 'again' } })).json().error.code).toBe('appeal_pending');
    expect(((await db.query('SELECT count(*)::int n FROM notifications WHERE user_id=$1', [bad.id])).rows[0] as any).n).toBe(1);
    await db.query("UPDATE user_sanctions SET expires_at = now() - interval '1 minute' WHERE user_id=$1", [bad.id]);
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: H(bad.token) })).statusCode).toBe(200);
  });
  it('one person reporting many times does not trigger a suspension', async () => {
    const victim = await acct('solo'), rep = await acct('soloRep');
    for (let i = 0; i < 4; i++) await report(rep.token, await meet(rep, victim));
    expect(((await db.query('SELECT account_status s FROM users WHERE id=$1', [victim.id])).rows[0] as any).s).toBe('active');
  });
  it("cannot appeal someone else's sanction", async () => {
    const a = await acct('ap1'), b = await acct('ap2');
    const s = ((await db.query("INSERT INTO user_sanctions (user_id, sanction_type, reason, issued_by_system) VALUES ($1,'warning','x','test') RETURNING id", [a.id])).rows[0] as any).id;
    expect((await app.inject({ method: 'POST', url: '/v1/appeals', headers: H(b.token), payload: { sanctionId: s, reason: 'x' } })).statusCode).toBe(404);
  });
});
