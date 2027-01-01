import type { Db } from './db.js';
import { notify } from './notify.js';

/**
 * The review queue must never become a wall. A post held because its author is new publishes itself
 * after this long, and the release is written to the audit trail as automatic so a moderator can see
 * what the queue let through without them.
 */
export const HOLD_HOURS = 6;

/** Publishes every new-account post whose hold has run out. Returns how many it released. */
export async function releaseStaleHeldPosts(db: Db): Promise<number> {
  const rows = (await db.query(
    `UPDATE posts SET hidden=false, hold_reason=NULL, held_until=NULL
      WHERE hold_reason='new_account' AND held_until IS NOT NULL AND held_until < now()
      RETURNING id, user_id`)).rows as Array<{ id: string; user_id: string }>;
  for (const r of rows) {
    await db.query(
      'INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata) VALUES (NULL,$1,$2,$3,$4::jsonb)',
      ['post_released_auto', 'post', r.id, JSON.stringify({ reason: 'hold_expired', hours: HOLD_HOURS })],
    );
    await notify(db, r.user_id, 'post_review', 'منشورك اننشر', 'ما حدا راجع منشورك بوقتها، فنشرناه لحاله. صار ظاهر للكل.');
  }
  return rows.length;
}

/** Runs the sweep now and every [intervalMs]; the timer never keeps the process alive. */
export function startReviewSweeper(db: Db, intervalMs = 5 * 60_000): void {
  const tick = () => releaseStaleHeldPosts(db).catch(() => undefined);
  void tick();
  const timer = setInterval(tick, intervalMs);
  timer.unref?.();
}
