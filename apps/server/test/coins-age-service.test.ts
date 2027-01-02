import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };
const SERVICE_TOKEN = 'service-token-0123456789abcdef';
/** The posts table stores the pixels, so a test row needs a real (tiny) JPEG. */
const img = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(200, 0x20), Buffer.from([0xff, 0xd9])]);

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), ADMIN_SERVICE_TOKEN: SERVICE_TOKEN, PLAY_AGE_SIGNALS: 'true' } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function account(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token, id };
}
const coinsOf = async (id: string) => Number(((await db.query('SELECT coins FROM users WHERE id=$1', [id])).rows[0] as any).coins);
const ledger = async (id: string, reason: string) => ((await db.query('SELECT delta FROM coin_ledger WHERE user_id=$1 AND reason=$2 ORDER BY id', [id, reason])).rows as any[]).map((r) => Number(r.delta));

class Client {
  ws: WebSocket; msgs: any[] = []; private waiters: Array<{ type: string; res: (m: any) => void }> = [];
  constructor(token: string) {
    this.ws = new WebSocket(`ws://127.0.0.1:${port}/ws`);
    this.ws.on('message', (d) => {
      const m = JSON.parse(d.toString()); this.msgs.push(m);
      const i = this.waiters.findIndex((w) => w.type === m.type);
      if (i >= 0) this.waiters.splice(i, 1)[0].res(m);
    });
    this.ws.on('open', () => this.send({ type: 'hello', token }));
  }
  send(o: unknown) { this.ws.send(JSON.stringify(o)); }
  next(type: string, ms = 4000): Promise<any> {
    const i = this.msgs.findIndex((m) => m.type === type);
    if (i >= 0) return Promise.resolve(this.msgs.splice(i, 1)[0]);
    return new Promise((res, rej) => { const t = setTimeout(() => rej(new Error('timeout ' + type + ' got ' + JSON.stringify(this.msgs))), ms); this.waiters.push({ type, res: (m) => { clearTimeout(t); res(m); } }); });
  }
  close() { try { this.ws.close(); } catch { /* gone */ } }
}

describe('coins: earned, not bought', () => {
  it('an invite pays both sides once, and the code cannot be claimed twice', async () => {
    const a = await account('coin_a'); const b = await account('coin_b');
    const code = (await app.inject({ method: 'POST', url: '/v1/invites', headers: H(a.token) })).json().data.code;
    const before = { a: await coinsOf(a.id), b: await coinsOf(b.id) };
    const claim = await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(b.token), payload: { code } });
    expect(claim.statusCode).toBe(200);
    expect(claim.json().data.coins).toEqual({ you: 25, inviter: 25, perInvite: 25 });
    expect(await coinsOf(a.id)).toBe(before.a + 25);
    expect(await coinsOf(b.id)).toBe(before.b + 25);
    expect(await ledger(a.id, 'invite_bonus')).toEqual([25]);
    expect(await ledger(b.id, 'invite_bonus')).toEqual([25]);
    // The same code again, from somebody else: refused, and nobody is paid again.
    const c = await account('coin_c');
    const again = await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(c.token), payload: { code } });
    expect(again.statusCode).toBe(409);
    expect(again.json().error.code).toBe('invite_used');
    expect(await ledger(a.id, 'invite_bonus')).toEqual([25]);
    expect(await ledger(c.id, 'invite_bonus')).toEqual([]);
  });

  it('the daily claim pays once per window and is written to the ledger', async () => {
    const a = await account('coin_d');
    expect((await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(a.token) })).statusCode).toBe(200);
    const second = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(a.token) });
    expect(second.statusCode).toBe(429);
    expect(await ledger(a.id, 'daily_claim')).toEqual([25]);
  });

  it('buying coins stays closed, and the app is told so', async () => {
    const a = await account('coin_e');
    const packs = await app.inject({ method: 'GET', url: '/v1/coins/packs', headers: H(a.token) });
    expect(packs.json().data).toEqual({ enabled: false, packs: [] });
    const buy = await app.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(a.token), payload: { packId: 'pack_small' } });
    expect(buy.statusCode).toBe(403);
    expect(buy.json().error.code).toBe('purchases_disabled');
  });
});

describe('a narrowing search costs coins', () => {
  it('the price is published with the balance', async () => {
    const a = await account('price_a');
    const r = await app.inject({ method: 'GET', url: '/v1/coins', headers: H(a.token) });
    expect(r.json().data.matchPrices).toEqual({ female: 5 });
    expect(r.json().data.inviteBonus).toBe(25);
  });

  it('a female filter is charged before the search, and given back when it finds nobody', async () => {
    const a = await account('pay_a');
    const before = await coinsOf(a.id);
    const c = new Client(a.token);
    await c.next('ready');
    c.send({ type: 'find', gender: 'female' });
    await c.next('queued');
    expect(await coinsOf(a.id)).toBe(before - 5);
    expect(await ledger(a.id, 'match_filter')).toEqual([-5]);
    const charge = (await db.query('SELECT status, filter, price FROM match_charges WHERE user_id=$1', [a.id])).rows[0] as any;
    expect(charge).toMatchObject({ status: 'charged', filter: 'female', price: 5 });
    // The user gives up: the coins come back and the ledger says why.
    c.send({ type: 'leave' });
    await new Promise((r) => setTimeout(r, 300));
    expect(await coinsOf(a.id)).toBe(before);
    expect(await ledger(a.id, 'match_filter_refund')).toEqual([5]);
    const after = (await db.query('SELECT status FROM match_charges WHERE user_id=$1', [a.id])).rows[0] as any;
    expect(after.status).toBe('refunded');
    c.close();
  });

  it('a plain search is free, and too few coins is refused before anything is taken', async () => {
    const free = await account('pay_b');
    const cf = new Client(free.token);
    await cf.next('ready');
    cf.send({ type: 'find' });
    await cf.next('queued');
    expect(await coinsOf(free.id)).toBe(50);
    expect(((await db.query('SELECT count(*)::int n FROM match_charges WHERE user_id=$1', [free.id])).rows[0] as any).n).toBe(0);
    cf.close();

    const poor = await account('pay_c');
    await db.query('UPDATE users SET coins=2 WHERE id=$1', [poor.id]);
    const cp = new Client(poor.token);
    await cp.next('ready');
    cp.send({ type: 'find', gender: 'female' });
    const err = await cp.next('error');
    expect(err.message).toBe('insufficient_coins');
    expect(err.price).toBe(5);
    expect(err.coins).toBe(2);
    expect(await coinsOf(poor.id)).toBe(2);
    cp.close();
  });

  it('a search that pairs spends the coins, and the charge points at the session', { timeout: 20000 }, async () => {
    const one = await account('pay_d'); const two = await account('pay_e');
    // A "female" filter only pairs with an account that is female and shows it.
    for (const who of [one, two]) await db.query("UPDATE users SET gender='female', gender_visible=true WHERE id=$1", [who.id]);
    const c1 = new Client(one.token); const c2 = new Client(two.token);
    await c1.next('ready'); await c2.next('ready');
    c1.send({ type: 'find', gender: 'female' });
    await c1.next('queued');
    // The second search pairs at once, so it gets a match instead of a place in the queue.
    c2.send({ type: 'find', gender: 'female' });
    const m1 = await c1.next('matched', 8000);
    const m2 = await c2.next('matched', 8000);
    expect(m1.session).toBe(m2.session);
    for (const who of [one, two]) {
      const row = (await db.query('SELECT status, session_id FROM match_charges WHERE user_id=$1', [who.id])).rows[0] as any;
      expect(row.status).toBe('spent');
      expect(row.session_id).toBe(m1.session);
      expect(await coinsOf(who.id)).toBe(45);
    }
    c1.close(); c2.close();
  });
});

describe('the admin console works without a human session', () => {
  it('a wrong or missing service token is refused and recorded', async () => {
    const none = await app.inject({ method: 'GET', url: '/v1/admin/service/health' });
    expect(none.statusCode).toBe(401);
    const wrong = await app.inject({ method: 'GET', url: '/v1/admin/service/health', headers: { 'x-admin-service-token': 'nope' } });
    expect(wrong.statusCode).toBe(401);
    const denied = Number(((await db.query("SELECT count(*)::int n FROM audit_logs WHERE action='service_auth_denied'")).rows[0] as any).n);
    expect(denied).toBeGreaterThan(0);
    const ok = await app.inject({ method: 'GET', url: '/v1/admin/service/health', headers: { 'x-admin-service-token': SERVICE_TOKEN } });
    expect(ok.statusCode).toBe(200);
  });

  it('a held post from a clean, stable account is published; a new account waits', async () => {
    const stable = await account('rev_stable'); const fresh = await account('rev_fresh');
    await db.query("UPDATE users SET created_at = now() - interval '30 days' WHERE id=$1", [stable.id]);
    // Three published posts, so the account has a record the criteria can trust.
    for (let i = 0; i < 3; i++) {
      await db.query("INSERT INTO posts (user_id, caption, image, image_mime, hidden) VALUES ($1,$2,$3,'image/jpeg',false)", [stable.id, 'hello ' + i, img]);
    }
    const good = (await db.query(
      "INSERT INTO posts (user_id, caption, image, image_mime, hidden, hold_reason, held_until) VALUES ($1,'a clean caption',$2,'image/jpeg',true,'new_account', now() + interval '6 hours') RETURNING id",
      [stable.id, img])).rows[0] as any;
    const bad = (await db.query(
      "INSERT INTO posts (user_id, caption, image, image_mime, hidden, hold_reason, held_until) VALUES ($1,'a clean caption',$2,'image/jpeg',true,'new_account', now() + interval '6 hours') RETURNING id",
      [fresh.id, img])).rows[0] as any;

    const queue = await app.inject({ method: 'GET', url: '/v1/admin/service/review', headers: { 'x-admin-service-token': SERVICE_TOKEN } });
    expect(queue.statusCode).toBe(200);
    expect(queue.json().data.held).toBeGreaterThanOrEqual(2);

    const run = await app.inject({ method: 'POST', url: '/v1/admin/service/review/auto', headers: { 'x-admin-service-token': SERVICE_TOKEN } });
    expect(run.statusCode).toBe(200);
    expect(run.json().data.published).toContain(good.id);
    expect(run.json().data.kept).toContain(bad.id);
    const goodRow = (await db.query('SELECT hidden FROM posts WHERE id=$1', [good.id])).rows[0] as any;
    const badRow = (await db.query('SELECT hidden FROM posts WHERE id=$1', [bad.id])).rows[0] as any;
    expect(goodRow.hidden).toBe(false);
    expect(badRow.hidden).toBe(true);
    const audit = Number(((await db.query("SELECT count(*)::int n FROM audit_logs WHERE action='post_released_auto' AND target_id=$1", [good.id])).rows[0] as any).n);
    expect(audit).toBe(1);
  });

  it('a caption that fails the filter is never published automatically', async () => {
    const a = await account('rev_dirty');
    await db.query("UPDATE users SET created_at = now() - interval '30 days' WHERE id=$1", [a.id]);
    for (let i = 0; i < 3; i++) await db.query("INSERT INTO posts (user_id, caption, image, image_mime, hidden) VALUES ($1,$2,$3,'image/jpeg',false)", [a.id, 'ok ' + i, img]);
    const dirty = (await db.query(
      "INSERT INTO posts (user_id, caption, image, image_mime, hidden, hold_reason, held_until) VALUES ($1,'كس اختك',$2,'image/jpeg',true,'new_account', now() + interval '6 hours') RETURNING id",
      [a.id, img])).rows[0] as any;
    const run = await app.inject({ method: 'POST', url: '/v1/admin/service/review/auto', headers: { 'x-admin-service-token': SERVICE_TOKEN } });
    expect(run.json().data.kept).toContain(dirty.id);
    expect(((await db.query('SELECT hidden FROM posts WHERE id=$1', [dirty.id])).rows[0] as any).hidden).toBe(true);
  });
});

describe('age', () => {
  it('the 18+ declaration is recorded with its time and address', async () => {
    const a = await account('age_a');
    const u = (await db.query('SELECT age_declared_18, age_declared_at FROM users WHERE id=$1', [a.id])).rows[0] as any;
    expect(u.age_declared_18).toBe(true);
    expect(u.age_declared_at).not.toBeNull();
    const sig = (await db.query('SELECT status FROM age_signals WHERE user_id=$1', [a.id])).rows[0] as any;
    expect(sig.status).toBe('declared');
  });

  it('a birth date under 18 is refused, and the date cannot be changed afterwards', async () => {
    const a = await account('age_b');
    const under = new Date(); under.setUTCFullYear(under.getUTCFullYear() - 16);
    const r1 = await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(a.token), payload: { displayName: 'a', birthDate: under.toISOString().slice(0, 10) } });
    expect(r1.statusCode).toBe(400);
    expect(r1.json().error.code).toBe('under_age');
    const ok = await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(a.token), payload: { displayName: 'a', birthDate: '1996-05-05' } });
    expect(ok.statusCode).toBe(200);
    const changed = await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(a.token), payload: { birthDate: '1999-01-01' } });
    expect(changed.statusCode).toBe(400);
    expect(changed.json().error.code).toBe('birth_date_locked');
  });

  it('the store age signal is recorded when it is enabled, and says so when it is off', async () => {
    const a = await account('age_c');
    const on = await app.inject({ method: 'POST', url: '/v1/age/signals', headers: H(a.token), payload: { status: 'verified' } });
    expect(on.statusCode).toBe(200);
    const u = (await db.query('SELECT verification_status, age_verified_via FROM users WHERE id=$1', [a.id])).rows[0] as any;
    expect(u.verification_status).toBe('age_verified');
    expect(u.age_verified_via).toBe('play_age_signals');

    const off = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
    const r = await off.inject({ method: 'POST', url: '/v1/age/signals', headers: H(a.token), payload: { status: 'verified' } });
    expect(r.statusCode).toBe(404);
    expect(r.json().error.code).toBe('not_enabled');
    await off.close();
  });
});

describe('the cafe', () => {
  it('shows thirty strangers, never me, my friends, or anyone I blocked', async () => {
    const me = await account('cafe_me');
    const friend = await account('cafe_friend');
    const blocked = await account('cafe_blocked');
    // A friend, and somebody I blocked, must never be on my shelf.
    await app.inject({ method: 'POST', url: `/v1/friends/${me.id}`, headers: H(friend.token), payload: {} });
    await app.inject({ method: 'POST', url: `/v1/friends/${friend.id}/accept`, headers: H(me.token), payload: {} });
    await db.query('INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2)', [me.id, blocked.id]);
    const r = await app.inject({ method: 'GET', url: '/v1/cafe', headers: H(me.token) });
    expect(r.statusCode).toBe(200);
    const d = r.json().data;
    expect(d.size).toBe(30);
    expect(d.people.length).toBeGreaterThan(0);
    expect(d.people.length).toBeLessThanOrEqual(30);
    const ids = d.people.map((p: any) => p.id);
    expect(ids).not.toContain(me.id);
    expect(ids).not.toContain(friend.id);
    expect(ids).not.toContain(blocked.id);
    expect(new Date(d.nextRotationAt).getTime()).toBeGreaterThan(Date.now());
    // Same window, same shelf: a refresh does not reshuffle under the user's finger.
    const again = await app.inject({ method: 'GET', url: '/v1/cafe', headers: H(me.token) });
    expect(again.json().data.people.map((p: any) => p.id)).toEqual(ids);
    expect(again.json().data.window).toBe(d.window);
  });
});
