import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { GIFT_PRICES } from '../src/routes/coins.js';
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

describe('coins', () => {
  // The app only accepts an answer whose body says ok:true (MerhabaApi.kt result()). Without it the
  // daily bonus and every gift read as a failure, which is exactly what happened before this fix.
  it('answers with the ok envelope the app requires', async () => {
    const t = await acct('coin_env');
    const list = await app.inject({ method: 'GET', url: '/v1/coins', headers: H(t) });
    expect(list.json().ok).toBe(true);
    const claim = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    expect(claim.json().ok).toBe(true);
    const spend = await app.inject({ method: 'POST', url: '/v1/coins/spend', headers: H(t), payload: { gift: '❤️' } });
    expect(spend.json().ok).toBe(true);
    // Refusals keep the same shape, with ok:false.
    const tooEarly = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    expect(tooEarly.statusCode).toBe(429);
    expect(tooEarly.json().ok).toBe(false);
  });

  it('starts at 50 and shows in the own profile', async () => {
    const t = await acct('coin_a');
    const me = await app.inject({ method: 'GET', url: '/v1/me', headers: H(t) });
    expect(me.statusCode).toBe(200);
    expect(me.json().data.coins).toBe(50);
  });

  it('claims the daily bonus once per interval, then 429 with a timestamp', async () => {
    const t = await acct('coin_b');
    const first = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    expect(first.statusCode).toBe(200);
    expect(first.json().data.coins).toBe(75);
    const again = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    expect(again.statusCode).toBe(429);
    expect(again.json().error.claimAvailableAt).toBeTruthy();
    const ledger = (await db.query("SELECT delta, reason FROM coin_ledger WHERE reason='daily_claim' AND user_id=(SELECT id FROM users WHERE provider_subject='coin_b')")).rows as any[];
    expect(ledger.length).toBe(1);
    expect(ledger[0].delta).toBe(25);
  });

  it('claim opens again after the interval passes', async () => {
    const t = await acct('coin_c');
    await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    await db.query("UPDATE users SET last_coin_claim = now() - interval '21 hours'");
    const again = await app.inject({ method: 'POST', url: '/v1/coins/claim-daily', headers: H(t) });
    expect(again.statusCode).toBe(200);
    expect(again.json().data.coins).toBe(100);
  });

  it('spends on a known gift and refuses when the balance is short', async () => {
    const t = await acct('coin_d');
    const price = GIFT_PRICES['🌹'];
    const ok = await app.inject({ method: 'POST', url: '/v1/coins/spend', headers: H(t), payload: { gift: '🌹' } });
    expect(ok.statusCode).toBe(200);
    expect(ok.json().data.coins).toBe(50 - price);
    await db.query('UPDATE users SET coins = 2');
    const short = await app.inject({ method: 'POST', url: '/v1/coins/spend', headers: H(t), payload: { gift: '🌹' } });
    expect(short.statusCode).toBe(402);
    expect(short.json().error.code).toBe('insufficient_coins');
    const ledger = (await db.query("SELECT delta, reason, meta FROM coin_ledger WHERE reason='gift' AND user_id=(SELECT id FROM users WHERE provider_subject='coin_d')")).rows as any[];
    expect(ledger.length).toBe(1);
    expect(ledger[0].delta).toBe(-price);
  });

  it('rejects unknown gifts and unauthenticated calls', async () => {
    const t = await acct('coin_e');
    const bad = await app.inject({ method: 'POST', url: '/v1/coins/spend', headers: H(t), payload: { gift: '💎' } });
    expect(bad.statusCode).toBe(400);
    const noauth = await app.inject({ method: 'GET', url: '/v1/coins' });
    expect(noauth.statusCode).toBe(401);
  });
});
