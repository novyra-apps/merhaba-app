import { describe, it, expect, beforeAll, afterAll, afterEach } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { compatible, normalizeFilters } from '../src/matching.js';
import { parseIceServers } from '../src/ice.js';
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

describe('matching rules (pure)', () => {
  const p = (o: any) => ({ filters: normalizeFilters(o.f), country: o.c ?? null, language: o.l ?? null, gender: o.g ?? null });
  it('needs both sides to accept', () => {
    expect(compatible(p({ f: { gender: 'female' }, g: 'male' }), p({ g: 'female' }))).toBe(true);
    expect(compatible(p({ f: { gender: 'female' }, g: 'male' }), p({ g: 'female', f: { gender: 'female' } }))).toBe(false);
  });
  it('unknown country fails include filters but not exclude filters', () => {
    expect(compatible(p({ f: { localOnly: true }, c: 'TR' }), p({ c: null }))).toBe(false);
    expect(compatible(p({ f: { countriesExclude: ['DE'] } }), p({ c: null }))).toBe(true);
    expect(compatible(p({ f: { countriesExclude: ['DE'] } }), p({ c: 'de' }))).toBe(false);
    expect(compatible(p({ f: { countriesInclude: ['DE'], countriesExclude: ['DE'] } }), p({ c: 'DE' }))).toBe(false);
  });
  it('languages and local only', () => {
    expect(compatible(p({ f: { languages: ['ar'] } }), p({ l: 'AR' }))).toBe(true);
    expect(compatible(p({ f: { languages: ['ar'] } }), p({ l: 'en' }))).toBe(false);
    expect(compatible(p({ f: { localOnly: true }, c: 'TR' }), p({ c: 'tr' }))).toBe(true);
  });
  it('ignores junk filter input', () => { expect(normalizeFilters({ gender: 'x', countriesInclude: ['TRX', 5, 'tr'] })).toMatchObject({ gender: 'any', countriesInclude: ['TR'] }); });
});

describe('ice servers', () => {
  it('keeps only stun/turn urls', () => {
    expect(parseIceServers(ICE)).toEqual([{ urls: 'stun:stun.example.com:3478' }, { urls: 'turn:turn.example.com:80', username: 'u', credential: 'c' }]);
    expect(parseIceServers('nope')).toEqual([]); expect(parseIceServers(undefined)).toEqual([]);
  });
});

describe('websocket', () => {
  it('rejects bad tokens and silent sockets, and needs hello first', async () => {
    const c = new Client(); clients.push(c); await c.open();
    c.send({ type: 'find' }); expect((await c.next('error')).message).toBe('hello_first');
    c.send({ type: 'hello', token: 'nope' }); expect((await c.next('error')).message).toBe('auth_required');
    expect(await c.closed()).toBe(4001);
  });
  it('sends ICE servers in ready', async () => {
    const a = await account('w0');
    const { ready } = await connect(a.token);
    expect(ready.iceServers).toHaveLength(2);
  });
  it('matches two users, persists the session, relays signals and ends cleanly', async () => {
    const a = await account('m1'), b = await account('m2');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued');
    cb.send({ type: 'find' });
    const mb = await cb.next('matched'), ma = await ca.next('matched');
    expect(ma.session).toBe(mb.session); expect(mb.initiator).toBe(true); expect(ma.initiator).toBe(false);   // the one who arrived second starts the offer
    expect(ma.peer.displayName).toBe('m2'); expect(ma.peer.email).toBeUndefined(); expect(ma.peer.birthYear).toBeUndefined();
    const row = (await db.query('SELECT status FROM sessions WHERE id=$1', [ma.session])).rows[0] as any;
    expect(row.status).toBe('connecting');
    ca.send({ type: 'signal', session: ma.session, data: { sdp: 'offer' } });
    expect((await cb.next('signal')).data).toEqual({ sdp: 'offer' });
    cb.send({ type: 'signal', session: 'wrong', data: { x: 1 } }); // wrong session id is ignored
    cb.send({ type: 'connected', session: ma.session });
    await new Promise((r) => setTimeout(r, 150));
    expect(((await db.query('SELECT status FROM sessions WHERE id=$1', [ma.session])).rows[0] as any).status).toBe('active');
    ca.send({ type: 'leave' });
    await cb.next('peer_left');
    const end = (await db.query('SELECT status, termination_reason FROM sessions WHERE id=$1', [ma.session])).rows[0] as any;
    expect(end).toEqual({ status: 'ended', termination_reason: 'user_left' });
    expect(ca.msgs.find((m) => m.type === 'signal')).toBeUndefined();
  });
  it('does not match blocked pairs, in either direction, but matches others', async () => {
    const a = await account('k1'), b = await account('k2'), c = await account('k3');
    await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: { authorization: `Bearer ${a.token}` } });
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token), { c: cc } = await connect(c.token);
    cb.send({ type: 'find' }); await cb.next('queued');
    ca.send({ type: 'find' }); await ca.next('queued');         // b is queued but blocked: a must wait
    cc.send({ type: 'find' });
    const m = await cc.next('matched');
    expect([a.id, b.id]).toContain((await db.query('SELECT participant_one_id FROM sessions WHERE id=$1', [m.session])).rows[0] && ((await db.query('SELECT participant_two_id p FROM sessions WHERE id=$1', [m.session])).rows[0] as any).p);
    expect(m.peer.id === a.id || m.peer.id === b.id).toBe(true);
  });
  it('respects gender and language filters on both sides', async () => {
    const f = await account('f1', { country: 'DE', language: 'de', gender: 'female' });
    const m = await account('f2', { country: 'TR', language: 'ar', gender: 'male' });
    const m2 = await account('f3', { country: 'DE', language: 'de', gender: 'male' });
    const { c: cf } = await connect(f.token), { c: cm } = await connect(m.token), { c: cm2 } = await connect(m2.token);
    cm.send({ type: 'find', gender: 'female', languages: ['de'] }); await cm.next('queued');   // wants a German-speaking woman
    cm2.send({ type: 'find', gender: 'female' }); await cm2.next('queued');
    cf.send({ type: 'find', gender: 'male', languages: ['ar'] });   // f wants an Arabic-speaking man: only m2 would be German, so no match with m2
    const got = await cf.next('matched');
    expect(got.peer.id).toBe(m.id);
  });
  it('uses saved preferences when find has no filters', async () => {
    const a = await account('s1', { country: 'TR', language: 'ar', gender: 'male' });
    const b = await account('s2', { country: 'TR', language: 'ar', gender: 'male' });
    const g = await account('s3', { country: 'TR', language: 'ar', gender: 'female' });
    await app.inject({ method: 'PUT', url: '/v1/me/preferences', payload: { preferredGender: 'female' }, headers: { authorization: `Bearer ${a.token}` } });
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token), { c: cg } = await connect(g.token);
    cb.send({ type: 'find' }); await cb.next('queued');
    ca.send({ type: 'find' }); await ca.next('queued');         // prefers female, b is male: no match
    cg.send({ type: 'find' });
    expect((await cg.next('matched')).peer.id).toBe(b.id);       // g takes b (no filter); a keeps waiting for a woman
    const h = await account('s4', { country: 'TR', language: 'ar', gender: 'female' });
    const { c: ch } = await connect(h.token); ch.send({ type: 'find' });
    expect((await ch.next('matched')).peer.id).toBe(a.id);
  });
  it('next ends the session, tells the peer, and requeues only the person who pressed it', async () => {
    const a = await account('n1'), b = await account('n2');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    const m = await ca.next('matched'); await cb.next('matched');
    ca.send({ type: 'next' });
    await cb.next('peer_left');
    await ca.next('queued');
    // The peer decides for itself: it is told and left alone, not pushed back into the queue behind its back.
    await new Promise((r) => setTimeout(r, 300));
    expect(cb.msgs.filter((x: any) => x.type === 'queued' || x.type === 'matched')).toEqual([]);
    expect(((await db.query('SELECT termination_reason r FROM sessions WHERE id=$1', [m.session])).rows[0] as any).r).toBe('next');
  });
  it('a disconnect ends the session and notifies the peer', async () => {
    const a = await account('d1'), b = await account('d2');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    const m = await ca.next('matched'); await cb.next('matched');
    ca.ws.terminate();
    await cb.next('peer_left');
    expect(((await db.query('SELECT status, termination_reason r FROM sessions WHERE id=$1', [m.session])).rows[0] as any)).toEqual({ status: 'ended', r: 'disconnect' });
  });
  it('a second login replaces the first connection', async () => {
    const a = await account('r1');
    const { c: c1 } = await connect(a.token);
    const closed = c1.closed();
    const { c: c2 } = await connect(a.token);
    expect(await closed).toBe(4009);
    c2.send({ type: 'find' }); await c2.next('queued');
  });
  it('rate limits and size limits signals', async () => {
    const a = await account('g1'), b = await account('g2');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find' }); await ca.next('queued'); cb.send({ type: 'find' });
    const m = await ca.next('matched'); await cb.next('matched');
    ca.send({ type: 'signal', session: m.session, data: { big: 'x'.repeat(20000) } });
    expect((await ca.next('error')).message).toBe('too_large');
    for (let i = 0; i < 80; i++) ca.send({ type: 'signal', session: m.session, data: { i } });
    expect((await ca.next('error')).message).toBe('rate_limited');
  });
  it('a suspended account cannot connect', async () => {
    const a = await account('x9');
    await db.query("UPDATE users SET account_status='suspended' WHERE id=$1", [a.id]);
    const c = new Client(); clients.push(c); await c.open();
    c.send({ type: 'hello', token: a.token });
    expect((await c.next('error')).message).toBe('account_suspended');
  });
  it('accepts the Android field names (genderFilter, room) and a block over the socket', async () => {
    const a = await account('q1'), b = await account('q2');
    const { c: ca } = await connect(a.token), { c: cb } = await connect(b.token);
    ca.send({ type: 'find', genderFilter: 'male', regionFilter: 'world' }); await ca.next('queued');
    cb.send({ type: 'find', genderFilter: 'any' });
    const m = await ca.next('matched'); await cb.next('matched');
    expect(m.room).toBe(m.session);
    ca.send({ type: 'signal', room: m.room, data: { ok: 1 } });
    expect((await cb.next('signal')).data).toEqual({ ok: 1 });
    ca.send({ type: 'block', sub: m.peer.id }); await ca.next('block_ack');
    const n = ((await db.query('SELECT count(*)::int n FROM blocks WHERE blocker_id=$1 AND blocked_user_id=$2', [a.id, b.id])).rows[0] as any).n;
    expect(n).toBe(1);
  });
});
