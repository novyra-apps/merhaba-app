import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { migrate } from '../src/migrate.js';
import { purgeExpiredDeletions, DELETION_GRACE_DAYS } from '../src/accountDeletion.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+):(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[2]}@example.com`, emailVerified: true, name: m[2], picture: null } as any : null; };
const signIn = async (sub: string, name: string) => (await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}:${name}`, age18: true } })).json();
const row = async (sub: string) => (await db.query('SELECT id, account_status, display_name, email, deletion_requested_at FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
});

describe('account deletion grace period', () => {
  it('delete keeps the data, locks the account and reports the grace days', async () => {
    const a = (await signIn('g1', 'gina')).data;
    const r = await app.inject({ method: 'DELETE', url: '/v1/me', headers: { authorization: `Bearer ${a.accessToken}` } });
    expect(r.json().data.graceDays).toBe(DELETION_GRACE_DAYS);
    const u = await row('g1');
    expect(u.account_status).toBe('pending_deletion'); expect(u.display_name).toBe('gina'); expect(u.deletion_requested_at).toBeTruthy();
    const me = await app.inject({ method: 'GET', url: '/v1/me', headers: { authorization: `Bearer ${a.accessToken}` } });
    expect(me.statusCode).toBe(401); expect(me.json().error.code).toBe('account_pending_deletion');
  });
  it('signing in again inside the grace period restores the same account', async () => {
    const before = await row('g1');
    const r = await signIn('g1', 'gina');
    expect(r.data.restored).toBe(true); expect(r.data.isNewUser).toBe(false);
    const u = await row('g1');
    expect(u.id).toBe(before.id); expect(u.account_status).toBe('active'); expect(u.deletion_requested_at).toBeNull();
  });
  it('the sweep purges only accounts past the grace period', async () => {
    const a = (await signIn('g2', 'hana')).data; await signIn('g3', 'ivan');
    for (const sub of ['g2', 'g3']) await db.query("UPDATE users SET account_status='pending_deletion', deletion_requested_at=now() - make_interval(days => $2) WHERE provider_subject=$1", [sub, sub === 'g2' ? DELETION_GRACE_DAYS + 1 : 1]);
    expect(await purgeExpiredDeletions(dbx)).toBe(1);
    expect((await db.query("SELECT account_status, email, display_name FROM users WHERE display_name='Deleted user' AND account_status='deleted'")).rows.length).toBe(1);
    expect((await row('g3')).account_status).toBe('pending_deletion');
    expect(a.accessToken).toBeTruthy();
  });
  it('signing in after the grace period starts a fresh account and purges the old data', async () => {
    await signIn('g4', 'jo');
    await db.query("UPDATE users SET account_status='pending_deletion', deletion_requested_at=now() - interval '40 days' WHERE provider_subject='g4'");
    const old = await row('g4');
    const r = await signIn('g4', 'jo');
    expect(r.data.isNewUser).toBe(true); expect(r.data.restored).toBe(false);
    expect((await db.query('SELECT account_status, email FROM users WHERE id=$1', [old.id])).rows[0]).toEqual({ account_status: 'deleted', email: null });
  });
});
