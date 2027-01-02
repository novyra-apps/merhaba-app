import type { Db } from './db.js';

/**
 * Coins are earned, never bought, until a store settles a purchase: the daily claim and bringing a
 * friend in. Every movement writes a ledger row, so a balance can always be explained line by line.
 */
export const INVITE_BONUS = 25;

/**
 * A search that narrows who you meet costs coins; a plain search is free. The app asks for the price
 * first, so nobody starts a search without seeing what it takes.
 */
export const MATCH_FILTER_PRICES: Record<string, number> = { female: 5 };

export const priceForGender = (gender: string): number => MATCH_FILTER_PRICES[gender] ?? 0;

/**
 * Credits a user once for a reason that carries a key. The unique ledger index is what makes this
 * idempotent: a second call with the same key writes nothing and pays nothing.
 */
export async function awardOnce(db: Db, userId: string, amount: number, reason: string, meta: Record<string, unknown>): Promise<number> {
  const row = (await db.query(
    `INSERT INTO coin_ledger (user_id, delta, reason, meta) VALUES ($1,$2,$3,$4::jsonb)
     ON CONFLICT DO NOTHING RETURNING id`, [userId, amount, reason, JSON.stringify(meta)])).rows[0];
  if (!row) return 0;
  await db.query('UPDATE users SET coins = coins + $2 WHERE id=$1', [userId, amount]);
  return amount;
}

/** Gives back whatever an unfinished search was holding. Returns how many coins came back. */
export async function refundOpenCharge(db: Db, userId: string): Promise<number> {
  const row = (await db.query(
    "UPDATE match_charges SET status='refunded', settled_at=now() WHERE user_id=$1 AND status='charged' RETURNING id, price",
    [userId])).rows[0];
  if (!row) return 0;
  await db.query('UPDATE users SET coins = coins + $2 WHERE id=$1', [userId, row.price]);
  await db.query("INSERT INTO coin_ledger (user_id, delta, reason, meta) VALUES ($1,$2,'match_filter_refund',$3::jsonb)",
    [userId, row.price, JSON.stringify({ chargeId: row.id })]);
  return row.price;
}

export type ChargeResult = { ok: true; coins: number; chargeId: string; price: number } | { ok: false; coins: number; price: number };

/**
 * Takes the price of a narrowing filter before the search starts. The balance check and the debit are
 * one statement, so two searches at once can never spend the same coins twice.
 */
export async function chargeMatchFilter(db: Db, userId: string, filter: string, price: number): Promise<ChargeResult> {
  const paid = (await db.query(
    'UPDATE users SET coins = coins - $2 WHERE id=$1 AND coins >= $2 RETURNING coins', [userId, price])).rows[0];
  if (!paid) {
    const r = (await db.query('SELECT coins FROM users WHERE id=$1', [userId])).rows[0];
    return { ok: false, coins: r?.coins ?? 0, price };
  }
  const charge = (await db.query(
    'INSERT INTO match_charges (user_id, filter, price) VALUES ($1,$2,$3) RETURNING id', [userId, filter, price])).rows[0];
  await db.query("INSERT INTO coin_ledger (user_id, delta, reason, meta) VALUES ($1,$2,'match_filter',$3::jsonb)",
    [userId, -price, JSON.stringify({ filter, chargeId: charge.id })]);
  return { ok: true, coins: paid.coins, chargeId: charge.id, price };
}

/** The search found someone: the coins are spent, and the charge points at the session they bought. */
export async function settleCharges(db: Db, userIds: string[], sessionId: string): Promise<void> {
  await db.query(
    "UPDATE match_charges SET status='spent', session_id=$2, settled_at=now() WHERE status='charged' AND user_id = ANY($1::uuid[])",
    [userIds, sessionId]);
}
