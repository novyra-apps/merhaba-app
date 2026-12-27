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
// tok:owner -> apps.novyra@gmail.com, tok:stranger -> someone@else.com
const OWNER = 'cred-owner-' + 'a'.repeat(30);
const STRANGER = 'cred-stranger-' + 'b'.repeat(30);
const UNVERIFIED = 'cred-unverified-' + 'c'.repeat(30);
const google: GoogleVerifier = async (t) => {
  if (t === OWNER) return { sub: 'owner', email: 'apps.novyra@gmail.com', emailVerified: true, name: 'Owner', picture: null };
  if (t === STRANGER) return { sub: 's2', email: 'someone@else.com', emailVerified: true, name: 'Other', picture: null };
  if (t === UNVERIFIED) return { sub: 's3', email: 'apps.novyra@gmail.com', emailVerified: false, name: 'Fake', picture: null };
  return null;
};
beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
});
const login = (credential: string) => app.inject({ method: 'POST', url: '/v1/admin/google', payload: { credential } });

describe('admin console', () => {
  it('lets the owner in and provisions the row once', async () => {
    const first = await login(OWNER);
    expect(first.statusCode).toBe(200);
    const token = first.json().data.token as string;
    expect(typeof token).toBe('string');
    const again = await login(OWNER);
    expect(again.statusCode).toBe(200);
    const rows = (await db.query("SELECT count(*) n FROM admin_users WHERE email='apps.novyra@gmail.com'")).rows as any[];
    expect(Number(rows[0].n)).toBe(1);
  });

  it('refuses any other account, and an unverified email', async () => {
    expect((await login(STRANGER)).statusCode).toBe(403);
    expect((await login(UNVERIFIED)).statusCode).toBe(403);
    expect((await login('cred-nobody-' + 'd'.repeat(30))).statusCode).toBe(403);
    const denied = (await db.query("SELECT count(*) n FROM audit_logs WHERE action='console_denied'")).rows as any[];
    expect(Number(denied[0].n)).toBeGreaterThanOrEqual(3);
  });

  it('serves live health to a signed-in owner only', async () => {
    const token = (await login(OWNER)).json().data.token as string;
    const no = await app.inject({ method: 'GET', url: '/v1/admin/health' });
    expect(no.statusCode).toBe(401);
    const ok = await app.inject({ method: 'GET', url: '/v1/admin/health', headers: { authorization: `Bearer ${token}` } });
    expect(ok.statusCode).toBe(200);
    const d = ok.json().data;
    expect(d.dbLatencyMs).toBeGreaterThanOrEqual(0);
    expect(typeof d.users).toBe('number');
    expect(typeof d.reportsPending).toBe('number');
  });

  it('serves the console page with its own policy', async () => {
    const r = await app.inject({ method: 'GET', url: '/admin' });
    expect(r.statusCode).toBe(200);
    expect(r.headers['content-type']).toContain('text/html');
    expect(String(r.headers['content-security-policy'])).toContain('accounts.google.com');
    expect(r.body).toContain('لوحة تحكم مرحبا');
  });
});

describe('admin console data tools', () => {
  it('exports a whitelisted table and refuses the rest', async () => {
    const token = (await login(OWNER)).json().data.token as string;
    const bad = await app.inject({ method: 'GET', url: '/v1/admin/export/admin_users', headers: { authorization: `Bearer ${token}` } });
    expect(bad.statusCode).toBe(404);
    const csv = await app.inject({ method: 'GET', url: '/v1/admin/export/users?format=csv', headers: { authorization: `Bearer ${token}` } });
    expect(csv.statusCode).toBe(200);
    expect(csv.headers['content-type']).toContain('text/csv');
    const json = await app.inject({ method: 'GET', url: '/v1/admin/export/reports', headers: { authorization: `Bearer ${token}` } });
    expect(json.statusCode).toBe(200);
    expect(json.json().data.table).toBe('reports');
    const logged = (await db.query("SELECT count(*) n FROM audit_logs WHERE action='data_export'")).rows as any[];
    expect(Number(logged[0].n)).toBeGreaterThanOrEqual(2);
  });

  it('produces a gzipped backup', async () => {
    const token = (await login(OWNER)).json().data.token as string;
    const r = await app.inject({ method: 'GET', url: '/v1/admin/backup', headers: { authorization: `Bearer ${token}` } });
    expect(r.statusCode).toBe(200);
    expect(r.headers['content-type']).toContain('gzip');
    expect(r.rawPayload.length).toBeGreaterThan(20);
    expect(r.rawPayload[0]).toBe(0x1f);   // gzip magic
    expect(r.rawPayload[1]).toBe(0x8b);
  });
});

describe('admin console observability', () => {
  it('serves the error ring and the audit trail to the owner only', async () => {
    expect((await app.inject({ method: 'GET', url: '/v1/admin/logs' })).statusCode).toBe(401);
    const token = (await login(OWNER)).json().data.token as string;
    const logs = await app.inject({ method: 'GET', url: '/v1/admin/logs', headers: { authorization: `Bearer ${token}` } });
    expect(logs.statusCode).toBe(200);
    expect(Array.isArray(logs.json().data.lines)).toBe(true);
    const audit = await app.inject({ method: 'GET', url: '/v1/admin/audit?limit=20', headers: { authorization: `Bearer ${token}` } });
    expect(audit.statusCode).toBe(200);
    const actions = (audit.json().data.entries as any[]).map((e) => e.action);
    expect(actions).toContain('console_login');
  });
});
