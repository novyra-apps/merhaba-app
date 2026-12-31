import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { readdirSync } from 'node:fs';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession } from '../src/routes/sessions.js';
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

async function moderator(email = 'mod@x.io') {
  const pw = 'pw-' + email;
  await db.query('INSERT INTO admin_users (email, password_hash, role_id) VALUES ($1,$2,(SELECT id FROM admin_roles WHERE name=$3))',
    [email, hashPassword(pw), 'moderator']);
  return (await app.inject({ method: 'POST', url: '/v1/admin/login', payload: { email, password: pw } })).json().data.token as string;
}

/** A report as the app makes it: a finished session between two people, reported by one of them. */
async function aReport(a: { id: string; token: string }, b: { id: string }) {
  const sid = await createSession(dbx, a.id, b.id);
  await closeSession(dbx, sid, a.id, 'ended', 'x');
  const r = await app.inject({ method: 'POST', url: '/v1/reports', headers: H(a.token), payload: { sessionId: sid, category: 'harassment' } });
  const id = ((await db.query('SELECT id FROM reports WHERE reference=$1', [r.json().data.reference])).rows[0] as any).id as string;
  return id;
}

describe('what the reporter is told', () => {
  it('gets a notice when the report is resolved, and nothing about the sanction', async () => {
    const a = await acct('ro_a'), b = await acct('ro_b');
    const id = await aReport(a, b);
    const mod = await moderator();
    expect((await app.inject({ method: 'POST', url: `/v1/admin/reports/${id}/resolve`, headers: H(mod), payload: { reason: 'confirmed' } })).statusCode).toBe(200);
    const notices = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.items as any[];
    const mine = notices.filter((n) => n.type === 'report');
    expect(mine).toHaveLength(1);
    expect(mine[0].title).toContain('بلاغك');
    // Nothing about the other person, their sanction or the moderator's reason leaks into the notice.
    expect(JSON.stringify(mine[0])).not.toContain('confirmed');
    expect(JSON.stringify(mine[0])).not.toContain(b.id);
  });

  it('is told when the report is rejected, in different words', async () => {
    const a = await acct('rr_a'), b = await acct('rr_b');
    const id = await aReport(a, b);
    const mod = await moderator('mod2@x.io');
    expect((await app.inject({ method: 'POST', url: `/v1/admin/reports/${id}/reject`, headers: H(mod), payload: { reason: 'not a violation' } })).statusCode).toBe(200);
    const items = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.items as any[];
    expect(items.filter((n) => n.type === 'report')).toHaveLength(1);
    expect(items.find((n) => n.type === 'report').title).toContain('انراجع');
  });
});

describe('a report keeps its own history', () => {
  it('records who opened it, what they did and the note they left', async () => {
    const a = await acct('rh_a'), b = await acct('rh_b');
    const id = await aReport(a, b);
    const mod = await moderator('mod3@x.io');
    await app.inject({ method: 'GET', url: `/v1/admin/reports/${id}`, headers: H(mod) });          // opening it is logged
    await app.inject({ method: 'POST', url: `/v1/admin/reports/${id}/assign`, headers: H(mod), payload: { reason: 'looking' } });
    await app.inject({ method: 'POST', url: `/v1/admin/reports/${id}/resolve`, headers: H(mod), payload: { reason: 'حظر ٣ أيام' } });

    const h = (await app.inject({ method: 'GET', url: `/v1/admin/reports/${id}/history`, headers: H(mod) })).json().data;
    const actions = h.audit.map((x: any) => x.action);
    expect(actions).toContain('report_viewed');
    expect(actions).toContain('report_assign');
    expect(actions).toContain('report_resolve');
    expect(h.audit.every((x: any) => typeof x.at === 'string' && x.by)).toBe(true);
    expect(h.notes.map((n: any) => n.note)).toEqual(expect.arrayContaining(['looking', 'حظر ٣ أيام']));
  });

  it('is closed to a role without reports.read', async () => {
    const a = await acct('rh_c'), b = await acct('rh_d');
    const id = await aReport(a, b);
    const support = await moderator('sup@x.io');
    await db.query("UPDATE admin_users SET role_id=(SELECT id FROM admin_roles WHERE name='support') WHERE email='sup@x.io'");
    expect((await app.inject({ method: 'GET', url: `/v1/admin/reports/${id}/history`, headers: H(support) })).statusCode).toBe(403);
  });
});

describe('the frame that came with a call report', () => {
  /** A one-pixel JPEG is enough: what is being tested is the route, not the encoder. */
  const jpeg = Buffer.from([0xff, 0xd8, 0xff, 0xdb, 0x00, 0x43, 0x00, 0xff, 0xd9]);
  const frame = (t: string, id: string, body = jpeg) =>
    app.inject({ method: 'POST', url: `/v1/reports/${id}/frame`, headers: { ...H(t), 'content-type': 'application/octet-stream' }, payload: body });

  it('is stored once, served to a moderator, and logged', async () => {
    const a = await acct('ev_a'), b = await acct('ev_b');
    const sid = await createSession(dbx, a.id, b.id);
    await closeSession(dbx, sid, a.id, 'ended', 'x');
    const created = (await app.inject({ method: 'POST', url: '/v1/reports', headers: H(a.token), payload: { sessionId: sid, category: 'harassment' } })).json().data;
    expect(created.id).toBeTruthy();
    expect((await frame(a.token, created.id)).statusCode).toBe(200);
    // A second frame is refused: one report, one picture.
    expect((await frame(a.token, created.id)).statusCode).toBe(409);

    const mod = await moderator('mod4@x.io');
    const detail = (await app.inject({ method: 'GET', url: `/v1/admin/reports/${created.id}`, headers: H(mod) })).json().data;
    expect(detail.hasEvidence).toBe(true);
    const img = await app.inject({ method: 'GET', url: `/v1/admin/reports/${created.id}/frame`, headers: H(mod) });
    expect(img.statusCode).toBe(200);
    expect(img.headers['content-type']).toContain('image/jpeg');
    expect(img.rawPayload.equals(jpeg)).toBe(true);
    const logged = (await db.query("SELECT 1 FROM audit_logs WHERE action='report_evidence_viewed' AND target_id=$1", [created.id])).rows;
    expect(logged).toHaveLength(1);
  });

  it('refuses bytes that are not an image, and refuses a stranger', async () => {
    const a = await acct('ev_c'), b = await acct('ev_d');
    const sid = await createSession(dbx, a.id, b.id);
    await closeSession(dbx, sid, a.id, 'ended', 'x');
    const created = (await app.inject({ method: 'POST', url: '/v1/reports', headers: H(a.token), payload: { sessionId: sid, category: 'harassment' } })).json().data;
    expect((await frame(a.token, created.id, Buffer.from('not an image'))).statusCode).toBe(400);
    const stranger = await acct('ev_e');
    expect((await frame(stranger.token, created.id)).statusCode).toBe(404);
  });
});

describe('the deploy check', () => {
  it('reports the migrations this database has, names and times only', async () => {
    const r = await app.inject({ method: 'GET', url: '/health' });
    expect(r.statusCode).toBe(200);
    const b = r.json();
    expect(b.ok).toBe(true);
    expect(typeof b.version).toBe('string');
    // Whatever is on disk is what a fresh database gets, so the check never goes stale.
    const files = readdirSync(dir).filter((f) => f.endsWith('.sql')).sort();
    expect(b.schema.count).toBe(files.length);
    expect(b.schema.latest).toBe(files[files.length - 1]);
    expect(b.schema.applied.every((x: any) => /^\d{4}_.*\.sql$/.test(x.name) && typeof x.appliedAt === 'string')).toBe(true);
    // Nothing secret in it.
    expect(JSON.stringify(b)).not.toContain('postgres');
  });
});
