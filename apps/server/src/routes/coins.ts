import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { MATCH_FILTER_PRICES, INVITE_BONUS } from '../coinEconomy.js';

/** Daily claim: +25 coins, at most once every 20 hours. */
export const DAILY_CLAIM_AMOUNT = 25;
export const DAILY_CLAIM_INTERVAL_HOURS = 20;

/** Gift prices, server-authoritative. Keys must match the client's CallWire.Gifts. */
export const GIFT_PRICES: Record<string, number> = { '❤️': 5, '🌹': 10, '🎉': 15, '⭐': 20 };

const spendBody = z.object({ gift: z.string().min(1).max(8) }).strict();

/**
 * Packs are server-authoritative, like gift prices: the app never sends a price, only a pack id.
 * Prices are in minor units (kuruş) so no rounding ever touches them.
 */
export const COIN_PACKS = [
  { id: 'pack_small', coins: 100, amountMinor: 1999, currency: 'TRY' },
  { id: 'pack_medium', coins: 350, amountMinor: 5999, currency: 'TRY' },
  { id: 'pack_large', coins: 900, amountMinor: 13999, currency: 'TRY' },
] as const;

const purchaseBody = z.object({ packId: z.string().min(1).max(40) }).strict();

/**
 * @param purchasesOn when false (the default) the purchase routes answer `purchases_disabled` and
 *        the pack list is empty, so a client cannot start something no store can finish.
 */
export function coinRoutes(app: FastifyInstance, db: Db, secret: string, purchasesOn = false) {
  app.get('/v1/coins', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const r = (await db.query('SELECT coins, last_coin_claim FROM users WHERE id=$1', [uid])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'user not found');
    const next = r.last_coin_claim ? new Date(r.last_coin_claim).getTime() + DAILY_CLAIM_INTERVAL_HOURS * 3600_000 : 0;
    // Every price the app can show lives here, so a screen never invents a number.
    return { ok: true, data: { coins: r.coins, claimAvailableAt: next > Date.now() ? new Date(next).toISOString() : null,
      dailyAmount: DAILY_CLAIM_AMOUNT, giftPrices: GIFT_PRICES, matchPrices: MATCH_FILTER_PRICES, inviteBonus: INVITE_BONUS } };
  });

  app.post('/v1/coins/claim-daily', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const claimed = (await db.query(
      `UPDATE users SET coins = coins + $2, last_coin_claim = now()
       WHERE id=$1 AND (last_coin_claim IS NULL OR last_coin_claim < now() - ($3 || ' hours')::interval)
       RETURNING coins, last_coin_claim`, [uid, DAILY_CLAIM_AMOUNT, String(DAILY_CLAIM_INTERVAL_HOURS)])).rows[0];
    if (!claimed) {
      const r = (await db.query('SELECT last_coin_claim FROM users WHERE id=$1', [uid])).rows[0];
      if (!r) return fail(reply, 404, 'not_found', 'user not found');
      const next = new Date(r.last_coin_claim).getTime() + DAILY_CLAIM_INTERVAL_HOURS * 3600_000;
      return reply.status(429).send({ ok: false, error: { code: 'claim_too_early', message: 'daily claim not ready yet', claimAvailableAt: new Date(next).toISOString() } });
    }
    await db.query('INSERT INTO coin_ledger (user_id, delta, reason) VALUES ($1, $2, $3)', [uid, DAILY_CLAIM_AMOUNT, 'daily_claim']);
    return { ok: true, data: { coins: claimed.coins, claimed: DAILY_CLAIM_AMOUNT } };
  });

  /** What could be bought, and whether buying is open at all. */
  app.get('/v1/coins/packs', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    return { ok: true, data: { enabled: purchasesOn, packs: purchasesOn ? COIN_PACKS : [] } };
  });

  /** Starts a purchase: a pending row, nothing charged. Coins move only when a store settles it. */
  app.post('/v1/coins/purchases', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!purchasesOn) return fail(reply, 403, 'purchases_disabled', 'Coin purchases are not available yet');
    const b = purchaseBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'packId is required');
    const pack = COIN_PACKS.find((p) => p.id === b.data.packId);
    if (!pack) return fail(reply, 400, 'unknown_pack', 'Unknown coin pack');
    const row = (await db.query(
      `INSERT INTO coin_purchases (user_id, pack_id, coins, amount_minor, currency) VALUES ($1,$2,$3,$4,$5)
       RETURNING id, status, coins, amount_minor, currency, created_at`,
      [uid, pack.id, pack.coins, pack.amountMinor, pack.currency])).rows[0];
    return { ok: true, data: { id: row.id, status: row.status, coins: row.coins, amountMinor: row.amount_minor, currency: row.currency, createdAt: row.created_at } };
  });

  /** The user changed their mind before paying: only a pending row can be cancelled. */
  app.post<{ Params: { id: string } }>('/v1/coins/purchases/:id/cancel', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!purchasesOn) return fail(reply, 403, 'purchases_disabled', 'Coin purchases are not available yet');
    const row = (await db.query(
      "UPDATE coin_purchases SET status='cancelled', settled_at=now() WHERE id=$1 AND user_id=$2 AND status='pending' RETURNING id",
      [req.params.id, uid])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'No pending purchase with that id');
    return { ok: true, data: {} };
  });

  /** What this account has tried to buy, newest first. */
  app.get('/v1/coins/purchases', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const rows = (await db.query(
      'SELECT id, pack_id, coins, amount_minor, currency, status, created_at FROM coin_purchases WHERE user_id=$1 ORDER BY created_at DESC LIMIT 50', [uid])).rows;
    return { ok: true, data: { enabled: purchasesOn, items: rows.map((r) => ({ id: r.id, packId: r.pack_id, coins: r.coins, amountMinor: r.amount_minor, currency: r.currency, status: r.status, createdAt: r.created_at })) } };
  });

  app.post('/v1/coins/spend', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const body = spendBody.safeParse(req.body);
    if (!body.success) return fail(reply, 400, 'bad_request', 'gift is required');
    const price = GIFT_PRICES[body.data.gift];
    if (price == null) return fail(reply, 400, 'unknown_gift', 'unknown gift');
    const spent = (await db.query(
      'UPDATE users SET coins = coins - $2 WHERE id=$1 AND coins >= $2 RETURNING coins', [uid, price])).rows[0];
    if (!spent) {
      const r = (await db.query('SELECT coins FROM users WHERE id=$1', [uid])).rows[0];
      if (!r) return fail(reply, 404, 'not_found', 'user not found');
      return reply.status(402).send({ ok: false, error: { code: 'insufficient_coins', message: 'not enough coins', coins: r.coins, price } });
    }
    await db.query('INSERT INTO coin_ledger (user_id, delta, reason, meta) VALUES ($1, $2, $3, $4)', [uid, -price, 'gift', JSON.stringify({ gift: body.data.gift })]);
    return { ok: true, data: { coins: spent.coins, spent: price } };
  });
}
