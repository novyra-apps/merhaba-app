import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createSession, closeSession } from '../src/routes/sessions.js';
import { REPORT_RULES } from '../src/moderation.js';
import { hashPassword } from '../src/adminAuth.js';
import { generateKeyPairSync } from 'node:crypto';
import { fcmSender, setPushSender, notify } from '../src/notify.js';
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
const TOKEN = 'fcm-token-aaaaaaaaaaaaaaaaaaaaaaaa';

describe('notifications', () => {
  it('lists, marks read, and a suspended user can still read the notice that explains it', async () => {
    const adm = await mk('n@x.io', 'admin'); const u = await acct('nt_u');
    await app.inject({ method: 'POST', url: `/v1/admin/users/${u.id}/sanction`, headers: H(adm), payload: { type: 'suspension', reason: 'r', hours: 2 } });
    const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:nt_u', age18: true } });
    const tk = r.json().appealToken as string;
    const l = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(tk) })).json().data;
    expect(l.unread).toBe(1); expect(l.items[0].type).toBe('sanction');
    await app.inject({ method: 'POST', url: '/v1/me/notifications/read', headers: H(tk), payload: {} });
    expect((await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(tk) })).json().data.unread).toBe(0);
    expect((await app.inject({ method: 'GET', url: '/v1/me/notifications' })).statusCode).toBe(401);
    expect((await app.inject({ method: 'POST', url: '/v1/me/notifications/read', headers: H(tk), payload: { ids: ['x'] } })).statusCode).toBe(400);
  });
  it('users only see their own notices and can only read their own', async () => {
    const a = await acct('nt_a'), b = await acct('nt_b');
    await notify(dbx, a.id, 'warning', 'Warning', 'secret details');
    expect((await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(b.token) })).json().data.items).toHaveLength(0);
    const id = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.items[0].id;
    await app.inject({ method: 'POST', url: '/v1/me/notifications/read', headers: H(b.token), payload: { ids: [id] } });
    expect((await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.unread).toBe(1);
  });
  it('push goes out as data that names the type only, dead tokens are dropped, and failures never break the action', async () => {
    const sent: any[] = []; let verdict: 'ok' | 'invalid' | 'error' = 'ok';
    setPushSender({ send: async (t, p) => { sent.push({ t, p }); return verdict; } });
    try {
      const adm = await mk('n2@x.io', 'admin'); const u = await acct('nt_p');
      expect((await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(u.token), payload: { token: 'short' } })).statusCode).toBe(400);
      expect((await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(u.token), payload: { token: TOKEN } })).statusCode).toBe(200);
      await app.inject({ method: 'POST', url: `/v1/admin/users/${u.id}/sanction`, headers: H(adm), payload: { type: 'warning', reason: 'very private reason' } });
      expect(sent).toHaveLength(1);
      // Data only: the phone writes the Arabic text, so nothing about the reason leaves the server.
      expect(sent[0].p.data).toEqual({ type: 'sanction' });
      expect(Object.keys(sent[0].p)).toEqual(['data']);
      expect(JSON.stringify(sent[0].p)).not.toMatch(/private|warning|suspen/i);
      verdict = 'invalid';
      await app.inject({ method: 'POST', url: `/v1/admin/users/${u.id}/sanction`, headers: H(adm), payload: { type: 'warning', reason: 'again' } });
      expect(((await db.query('SELECT count(*)::int n FROM device_tokens WHERE token=$1', [TOKEN])).rows[0] as any).n).toBe(0);
      await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(u.token), payload: { token: TOKEN } });
      setPushSender({ send: async () => { throw new Error('boom'); } });
      expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${u.id}/sanction`, headers: H(adm), payload: { type: 'warning', reason: 'third' } })).statusCode).toBe(200);
    } finally { setPushSender(null); }
  });
  it('a device token moves to the latest account that registers it, and logout of the device removes it', async () => {
    const a = await acct('nt_d1'), b = await acct('nt_d2'); const t = 'fcm-token-bbbbbbbbbbbbbbbbbbbbbbbb';
    await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(a.token), payload: { token: t } });
    await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(b.token), payload: { token: t } });
    expect(((await db.query('SELECT user_id FROM device_tokens WHERE token=$1', [t])).rows[0] as any).user_id).toBe(b.id);
    await app.inject({ method: 'DELETE', url: '/v1/me/device', headers: H(a.token), payload: { token: t } });
    expect(((await db.query('SELECT count(*)::int n FROM device_tokens WHERE token=$1', [t])).rows[0] as any).n).toBe(1);   // a cannot remove b's registration
    await app.inject({ method: 'DELETE', url: '/v1/me/device', headers: H(b.token), payload: { token: t } });
    expect(((await db.query('SELECT count(*)::int n FROM device_tokens WHERE token=$1', [t])).rows[0] as any).n).toBe(0);
  });
  it('FCM sender: signs a JWT, posts a data-only HIGH-priority message, maps unregistered tokens, rejects bad config', async () => {
    const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048, privateKeyEncoding: { type: 'pkcs8', format: 'pem' }, publicKeyEncoding: { type: 'spki', format: 'pem' } });
    const calls: any[] = []; let fcmStatus = 200;
    const f: any = async (url: string, init: any) => { calls.push({ url, init });
      if (url.includes('oauth2')) return { ok: true, status: 200, json: async () => ({ access_token: 'AT', expires_in: 3600 }) };
      return { ok: fcmStatus === 200, status: fcmStatus, json: async () => (fcmStatus === 404 ? { error: { status: 'UNREGISTERED' } } : {}) }; };
    const s = fcmSender(JSON.stringify({ client_email: 'x@y.iam.gserviceaccount.com', private_key: privateKey, project_id: 'proj' }), f)!;
    expect(await s.send('tok', { data: { type: 'sanction' } })).toBe('ok');
    const assertion = (calls[0].init.body as URLSearchParams).get('assertion')!; expect(assertion.split('.')).toHaveLength(3);
    const msg = JSON.parse(calls[1].init.body).message;
    // Data only: no notification block, so the system never draws text the app cannot control.
    expect(msg.notification).toBeUndefined();
    expect(msg.data).toEqual({ type: 'sanction' });
    expect(msg.android.priority).toBe('HIGH');
    expect(calls[1].url).toContain('/projects/proj/messages:send'); expect(calls[1].init.headers.authorization).toBe('Bearer AT');
    fcmStatus = 404; expect(await s.send('tok', { data: {} })).toBe('invalid'); expect(calls.filter((c) => c.url.includes('oauth2'))).toHaveLength(1);   // access token reused
    expect(fcmSender('not json')).toBeNull(); expect(fcmSender('{}')).toBeNull();
  });
});
