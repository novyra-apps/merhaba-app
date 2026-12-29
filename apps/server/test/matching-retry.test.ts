import { describe, it, expect, beforeAll, afterAll, afterEach } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

/**
 * The queue is only re-examined when somebody joins it. Two people who were each other's last
 * partner therefore had to wait out the whole match timeout even after the rematch block expired.
 * These tests cover the periodic re-check: it pairs them the moment the block is over, never pairs
 * the same person twice, never pairs somebody who has left the queue, and costs no database work
 * while nothing is due.
 */

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
let queries = 0;
const dbx = { query: (s: string, p?: unknown[]) => { queries++; return db.query(s, p as any[]) as Promise<{ rows: any[] }>; } };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({
    NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40),
    MATCH_TIMEOUT_SECONDS: '30',   // long enough not to interfere with these tests
    REMATCH_BLOCK_SECONDS: '4',
    QUEUE_RETRY_SECONDS: '1',
  } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

async function account(sub: string, country = 'TR', language = 'ar') {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  await app.inject({ method: 'PATCH', url: '/v1/me', payload: { country, language, gender: 'male' }, headers: { authorization: `Bearer ${token}` } });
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
  count(type: string) { return this.msgs.filter((m) => m.type === type).length; }
  async hello(token: string) { await this.open(); this.send({ type: 'hello', token }); return this.next('ready'); }
}
const clients: Client[] = [];
const connect = async (token: string) => { const c = new Client(); clients.push(c); const ready = await c.hello(token); return { c, ready }; };
afterEach(async () => { clients.splice(0).forEach((c) => c.ws.terminate()); await new Promise((r) => setTimeout(r, 150)); });

/**
 * Matches two fresh accounts and puts both back in the queue inside the rematch block.
 * The pair carries its own country filter so separate pairs in one test never see each other.
 */
async function blockedPair(tag: string, country = 'TR', language = 'ar') {
  const a = await account(tag + 'a', country, language); const b = await account(tag + 'b', country, language);
  const { c: ca } = await connect(a.token);
  const { c: cb } = await connect(b.token);
  const only = { countriesInclude: [country] };
  ca.send({ type: 'find', ...only }); await ca.next('queued', 2000);
  cb.send({ type: 'find', ...only });
  const m = await ca.next('matched', 3000); await cb.next('matched', 3000);
  ca.send({ type: 'next' });
  await cb.next('peer_left', 3000);
  cb.send({ type: 'next' });
  await ca.next('queued', 3000);
  await cb.next('queued', 3000);
  return { a, b, ca, cb, session: m.session as string };
}

const openSessions = async (userId: string) =>
  Number(((await db.query('SELECT count(*)::int n FROM open_session_users WHERE user_id=$1', [userId])).rows[0] as any).n);

describe('periodic queue re-check', () => {
  it('pairs a blocked pair as soon as the block runs out, without waiting for the match timeout', async () => {
    const { ca, cb, a, b, session } = await blockedPair('retry');
    // They were skipped for the rematch block, so nothing happens until the block is over.
    await new Promise((r) => setTimeout(r, 800));
    expect(ca.count('matched')).toBe(0);
    // The block is 4 s here: the tick after it must pair them, well before the 30 s match timeout.
    const ma = await ca.next('matched', 9000);
    const mb = await cb.next('matched', 9000);
    expect(ma.session).not.toBe(session);
    expect(ma.peer.id).toBe(b.id);
    expect(mb.peer.id).toBe(a.id);
    expect(mb.session).toBe(ma.session);
    expect(await openSessions(a.id)).toBe(1);
  }, 20000);

  it('never pairs the same person twice', async () => {
    const { ca, cb } = await blockedPair('once');
    const ma = await ca.next('matched', 9000);
    await cb.next('matched', 9000);
    // A second pairing would arrive as another matched message; let a few ticks pass and check.
    await new Promise((r) => setTimeout(r, 1500));
    expect(ca.count('matched')).toBe(0);
    expect(cb.count('matched')).toBe(0);
    expect(ma.session).toBeTruthy();
  }, 20000);

  it('does not pair somebody who left the queue', async () => {
    const { a, ca, cb } = await blockedPair('left');
    cb.send({ type: 'leave' });
    cb.ws.terminate();                       // as if the app was closed
    await new Promise((r) => setTimeout(r, 6000));   // longer than the block, several ticks
    expect(ca.count('matched')).toBe(0);
    expect(await openSessions(a.id)).toBe(0);
  }, 20000);

  it('costs no database work while the pairs are still blocked', async () => {
    const pairs = [];
    pairs.push(await blockedPair('perf1', 'TR', 'ar'));
    pairs.push(await blockedPair('perf2', 'DE', 'de'));
    pairs.push(await blockedPair('perf3', 'FR', 'fr'));
    expect(pairs.length).toBe(3);
    await new Promise((r) => setTimeout(r, 400));   // let the queue settle
    const before = queries;
    await new Promise((r) => setTimeout(r, 2500));   // two or three ticks, all still inside the 4 s block
    expect(queries - before).toBe(0);
    // And they are still queued, not matched behind our back.
    for (const p of pairs) expect(p.ca.count('matched')).toBe(0);
  }, 25000);
});
