import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { COIN_PACKS } from '../src/routes/coins.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let off: ReturnType<typeof buildApp>; let on: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  off = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
  on = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), COIN_PURCHASE: 'true' } as any), { db: dbx, google });
});

async function token(app: ReturnType<typeof buildApp>, sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  return r.json().data.accessToken as string;
}
const H = (t: string) => ({ authorization: `Bearer ${t}` });

describe('coin purchases, off by default', () => {
  it('says buying is closed and starts nothing', async () => {
    const t = await token(off, 'coin_off');
    const packs = (await off.inject({ method: 'GET', url: '/v1/coins/packs', headers: H(t) })).json().data;
    expect(packs).toEqual({ enabled: false, packs: [] });
    const buy = await off.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(t), payload: { packId: COIN_PACKS[0].id } });
    expect(buy.statusCode).toBe(403);
    expect(buy.json().error.code).toBe('purchases_disabled');
    const rows = (await db.query('SELECT count(*)::int n FROM coin_purchases')).rows[0] as any;
    expect(rows.n).toBe(0);                    // nothing was written
  });
});

describe('coin purchases, scaffolding on', () => {
  it('lists the packs with server-side prices and opens a pending purchase', async () => {
    const t = await token(on, 'coin_on');
    const packs = (await on.inject({ method: 'GET', url: '/v1/coins/packs', headers: H(t) })).json().data;
    expect(packs.enabled).toBe(true);
    expect(packs.packs).toEqual(COIN_PACKS);

    const buy = (await on.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(t), payload: { packId: 'pack_medium' } })).json().data;
    expect(buy.status).toBe('pending');
    expect(buy.coins).toBe(350);
    expect(buy.amountMinor).toBe(5999);
    // Nothing was credited: a purchase pays out only when a store settles it, which nothing can do yet.
    const bal = (await on.inject({ method: 'GET', url: '/v1/coins', headers: H(t) })).json().data.coins;
    expect(bal).toBe(50);
  });

  it('refuses an unknown pack, and cancels only a pending one', async () => {
    const t = await token(on, 'coin_on2');
    expect((await on.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(t), payload: { packId: 'pack_nope' } })).statusCode).toBe(400);
    const buy = (await on.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(t), payload: { packId: 'pack_small' } })).json().data;
    expect((await on.inject({ method: 'POST', url: `/v1/coins/purchases/${buy.id}/cancel`, headers: H(t) })).statusCode).toBe(200);
    // A second cancel finds nothing pending.
    expect((await on.inject({ method: 'POST', url: `/v1/coins/purchases/${buy.id}/cancel`, headers: H(t) })).statusCode).toBe(404);
    const mine = (await on.inject({ method: 'GET', url: '/v1/coins/purchases', headers: H(t) })).json().data;
    expect(mine.items[0].status).toBe('cancelled');
  });

  it('keeps one account out of another account\'s purchases', async () => {
    const a = await token(on, 'coin_a'), b = await token(on, 'coin_b');
    const buy = (await on.inject({ method: 'POST', url: '/v1/coins/purchases', headers: H(a), payload: { packId: 'pack_small' } })).json().data;
    expect((await on.inject({ method: 'POST', url: `/v1/coins/purchases/${buy.id}/cancel`, headers: H(b) })).statusCode).toBe(404);
    expect((await on.inject({ method: 'GET', url: '/v1/coins/purchases', headers: H(b) })).json().data.items).toHaveLength(0);
  });
});
