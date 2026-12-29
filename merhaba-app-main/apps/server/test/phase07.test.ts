import { describe, it, expect, beforeAll, afterAll, afterEach } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { hashPassword } from '../src/adminAuth.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };
const ICE = JSON.stringify([{ urls: 'stun:stun.example.com:3478' }, { urls: ['turn:turn.example.com:80'], username: 'u', credential: 'c' }, { urls: 'http://bad' }]);

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), ICE_SERVERS_JSON: ICE } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

async function account(sub: string, profile: Record<string, unknown> = { country: 'TR', language: 'ar', gender: 'male' }) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  await app.inject({ method: 'PATCH', url: '/v1/me', payload: profile, headers: { authorization: `Bearer ${token}` } });
  const id = (await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;
  return { token, id: id.id as string };
}

class Client {
  ws: WebSocket; msgs: any[] = []; private waiters: Array<{ type: string; res: (m: any) => void }> = [];
  constructor() {
    this.ws = new WebSocket(`ws://127.0.0.1:${port}/ws`);
    this.ws.on('message', (d) => { const m = JSON.parse(d.toString()); this.msgs.push(m); const i = this.waiters.findIndex((w) => w.type === m.type); if (i >= 0) this.waiters.splice(i, 1)[0].res(m); });
  }
  open() { return new Promise<void>((r) => this.ws.once('open', () => r())); }
  send(o: unknown) { this.ws.send(JSON.stringify(o)); }
  next(type: string, ms = 3000): Promise<any> {
    const i = this.msgs.findIndex((m) => m.type === type);
    if (i >= 0) return Promise.resolve(this.msgs.splice(i, 1)[0]);
    return new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout waiting for ' + type + ' got ' + JSON.stringify(this.msgs))), ms); this.waiters.push({ type, res: (m) => { clearTimeout(t); this.msgs.splice(this.msgs.indexOf(m), 1); res(m); } }); });
  }
  closed() { return new Promise<number>((r) => this.ws.once('close', (c) => r(c))); }
  async hello(token: string) { await this.open(); this.send({ type: 'hello', token }); return this.next('ready'); }
}
const clients: Client[] = [];
const connect = async (token: string) => { const c = new Client(); clients.push(c); const ready = await c.hello(token); return { c, ready }; };
afterEach(async () => { clients.splice(0).forEach((c) => c.ws.terminate()); await new Promise((r) => setTimeout(r, 120)); });


const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function adminToken(role = 'admin') {
  const email = `a${Math.random().toString(36).slice(2)}@x.io`;
  await db.query('INSERT INTO admin_users (email, password_hash, role_id) VALUES ($1,$2,(SELECT id FROM admin_roles WHERE name=$3))', [email, hashPassword('pw'), role]);
  return (await app.inject({ method: 'POST', url: '/v1/admin/login', payload: { email, password: 'pw' } })).json().data.token as string;
}

describe('phase 07: server-side enforcement', () => {
  it('an admin suspension closes the live socket and drops the user from the queue', async () => {
    const a = await account('e1'), b = await account('e2');
    const { c: ca } = await connect(a.token); ca.send({ type: 'find' }); await ca.next('queued');
    const closed = ca.closed();
    const adm = await adminToken();
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${a.id}/sanction`, headers: H(adm), payload: { type: 'suspension', reason: 'x', hours: 1 } })).statusCode).toBe(200);
    await closed;
    const { c: cb } = await connect(b.token); cb.send({ type: 'find' }); await cb.next('queued');
    await new Promise((r) => setTimeout(r, 150));
    expect(cb.msgs.find((m) => m.type === 'matched')).toBeUndefined();     // a is gone, not matched
  });
  it('a ban ends an active session for the peer and the banned token is useless everywhere', async () => {
    const a = await account('e3'), b = await account('e4');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    const m = await cb.next('matched'); await ca.next('matched');
    const adm = await adminToken();
    await app.inject({ method: 'POST', url: `/v1/admin/users/${a.id}/sanction`, headers: H(adm), payload: { type: 'ban', reason: 'x' } });
    await cb.next('peer_left');
    expect(((await db.query('SELECT status FROM sessions WHERE id=$1', [m.session])).rows[0] as any).status).not.toBe('active');
    for (const [method, url] of [['GET', '/v1/me'], ['GET', '/v1/blocks'], ['GET', '/v1/sessions/current']] as const)
      expect((await app.inject({ method, url, headers: H(a.token) })).statusCode, url).toBe(403);
    expect((await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:e3', age18: true } })).statusCode).toBe(403);
    const rt = (await db.query('SELECT count(*)::int n FROM refresh_tokens WHERE user_id=$1 AND revoked_at IS NULL', [a.id])).rows[0] as any;
    expect(rt.n).toBe(0);
  });
  it('block API: no self-block, unknown user, idempotent, list, unblock restores matching', async () => {
    const a = await account('e5'), b = await account('e6');
    expect((await app.inject({ method: 'POST', url: `/v1/blocks/${a.id}`, headers: H(a.token) })).statusCode).toBe(400);
    expect((await app.inject({ method: 'POST', url: '/v1/blocks/00000000-0000-4000-8000-000000000000', headers: H(a.token) })).statusCode).toBeGreaterThanOrEqual(400);
    expect((await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: H(a.token) })).statusCode).toBe(200);
    expect((await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: H(a.token) })).statusCode).toBe(200);
    const list = (await app.inject({ method: 'GET', url: '/v1/blocks', headers: H(a.token) })).json().data;
    expect(list).toHaveLength(1); expect(JSON.stringify(list)).not.toMatch(/example\.com/);   // no email of the blocked user
    expect((await app.inject({ method: 'GET', url: '/v1/blocks', headers: H(b.token) })).json().data).toHaveLength(0);   // the blocked user is not told
    await app.inject({ method: 'DELETE', url: `/v1/blocks/${b.id}`, headers: H(a.token) });
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    await cb.next('matched');
  });
  it('a user cannot end or read someone else\'s session', async () => {
    const a = await account('e7'), b = await account('e8'), c = await account('e9');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    const m = await cb.next('matched');
    expect((await app.inject({ method: 'POST', url: `/v1/sessions/${m.session}/end`, headers: H(c.token) })).statusCode).toBe(404);
    expect(((await db.query('SELECT status FROM sessions WHERE id=$1', [m.session])).rows[0] as any).status).not.toBe('ended');
  });
  it('a deleted account loses sockets and tokens', async () => {
    const a = await account('e10');
    const { c: ca } = await connect(a.token); const closed = ca.closed();
    expect((await app.inject({ method: 'DELETE', url: '/v1/me', headers: H(a.token) })).statusCode).toBe(200);
    await closed;
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: H(a.token) })).statusCode).toBe(401);
  });
  it('a user cannot self-grant: unknown profile fields and admin routes are refused', async () => {
    const a = await account('e11');
    expect((await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(a.token), payload: { accountStatus: 'active', id: 'x' } })).statusCode).toBe(400);
    expect((await app.inject({ method: 'GET', url: '/v1/admin/reports', headers: H(a.token) })).statusCode).toBe(401);
    expect((await app.inject({ method: 'POST', url: `/v1/admin/users/${a.id}/sanction`, headers: H(a.token), payload: { type: 'warning', reason: 'x' } })).statusCode).toBe(401);
  });
});
