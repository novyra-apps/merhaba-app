import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';

/** Daily claim: +25 coins, at most once every 20 hours. */
export const DAILY_CLAIM_AMOUNT = 25;
export const DAILY_CLAIM_INTERVAL_HOURS = 20;

/** Gift prices, server-authoritative. Keys must match the client's CallWire.Gifts. */
export const GIFT_PRICES: Record<string, number> = { '❤️': 5, '🌹': 10, '🎉': 15, '⭐': 20 };

const spendBody = z.object({ gift: z.string().min(1).max(8) }).strict();

export function coinRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.get('/v1/coins', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const r = (await db.query('SELECT coins, last_coin_claim FROM users WHERE id=$1', [uid])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'user not found');
    const next = r.last_coin_claim ? new Date(r.last_coin_claim).getTime() + DAILY_CLAIM_INTERVAL_HOURS * 3600_000 : 0;
    return { ok: true, data: { coins: r.coins, claimAvailableAt: next > Date.now() ? new Date(next).toISOString() : null, dailyAmount: DAILY_CLAIM_AMOUNT, giftPrices: GIFT_PRICES } };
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
