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
  return r.json().data.accessToken as string;
}
const H = (t: string) => ({ authorization: `Bearer ${t}` });

describe('crash reports', () => {
  it('stores a signed-in user trace and rejects junk', async () => {
    const t = await acct('cr_a');
    const ok = await app.inject({ method: 'POST', url: '/v1/crash-report', headers: H(t), payload: { kind: 'event', appVersion: '0.6.1', androidSdk: 34, trace: 'thread_open' } });
    expect(ok.statusCode).toBe(200);
    const rows = (await db.query('SELECT app_version, android_sdk, trace, kind FROM crash_reports')).rows as any[];
    expect(rows.length).toBe(1);
    expect(rows[0].app_version).toBe('0.6.1');
    expect(rows[0].trace).toBe('thread_open');
    expect(rows[0].kind).toBe('event');
    const bad = await app.inject({ method: 'POST', url: '/v1/crash-report', headers: H(t), payload: { appVersion: '0.6.1' } });
    expect(bad.statusCode).toBe(400);
    const anon = await app.inject({ method: 'POST', url: '/v1/crash-report', payload: { appVersion: '0.6.1', trace: 'x'.repeat(20) } });
    expect(anon.statusCode).toBe(401);
  });

  it('expires diagnostics older than 30 days on the next insert', async () => {
    const t = await acct('cr_b');
    await db.query("INSERT INTO crash_reports (user_id, kind, app_version, android_sdk, trace, created_at) VALUES (NULL,'crash','0.5.0',30,$1, now() - interval '31 days')", ['old trace older than retention']);
    await db.query("INSERT INTO crash_reports (user_id, kind, app_version, android_sdk, trace, created_at) VALUES (NULL,'crash','0.5.9',30,$1, now() - interval '29 days')", ['recent trace inside retention']);
    const ok = await app.inject({ method: 'POST', url: '/v1/crash-report', headers: H(t), payload: { kind: 'crash', appVersion: '0.6.4', androidSdk: 34, trace: 'fresh crash trace body' } });
    expect(ok.statusCode).toBe(200);
    const traces = (await db.query('SELECT trace FROM crash_reports')).rows.map((r: any) => r.trace as string);
    expect(traces.some((x: string) => x.includes('31 days') || x === 'old trace older than retention')).toBe(false);
    expect(traces).toContain('recent trace inside retention');
    expect(traces).toContain('fresh crash trace body');
  });

  it('offers no read endpoint for crash data', async () => {
    const t = await acct('cr_c');
    for (const url of ['/v1/crash-report', '/v1/crash-reports', '/v1/me/crash-reports']) {
      const r = await app.inject({ method: 'GET', url, headers: H(t) });
      expect(r.statusCode).toBe(404);
    }
  });
});
