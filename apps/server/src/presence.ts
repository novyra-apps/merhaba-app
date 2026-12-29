import type { Db } from './db.js';

/**
 * Presence: who is using the app right now, and when everybody else was last seen.
 *
 * Activity is recorded in memory on every authenticated request and every socket message, so the
 * answer is cheap (a map write, no query). The database column `users.last_seen_at` is updated at
 * most once a minute per person, which is what survives a restart and what the chat shows for
 * somebody who is not online. Single instance, like the matching queue.
 */

/** After the last sign of life, a person still counts as online for this long. */
export const ONLINE_WINDOW_MS = 90_000;
/** How often `users.last_seen_at` is written for one person. */
const PERSIST_EVERY_MS = 60_000;

const seen = new Map<string, number>();
const persisted = new Map<string, number>();

/** Records activity. Never throws, never blocks the request on the database write. */
export function touchPresence(db: Db, userId: string, now = Date.now()): void {
  seen.set(userId, now);
  const last = persisted.get(userId) ?? 0;
  if (now - last < PERSIST_EVERY_MS) return;
  persisted.set(userId, now);
  Promise.resolve(db.query('UPDATE users SET last_seen_at = now() WHERE id=$1', [userId])).catch(() => undefined);
}

export function isOnline(userId: string, now = Date.now()): boolean {
  const t = seen.get(userId);
  return t !== undefined && now - t < ONLINE_WINDOW_MS;
}

/** Clears the in-memory part. Used by tests and on shutdown. */
export function resetPresence(): void {
  seen.clear();
  persisted.clear();
}
