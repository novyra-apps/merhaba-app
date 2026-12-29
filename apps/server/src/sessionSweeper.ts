import type { Db } from './db.js';

/**
 * A user may hold at most one open session: `open_session_users` has one row per user and
 * `createSession` refuses with `already_in_session` while it exists. A session left open by a
 * dead process (a redeploy, a crash, a restart on a free host that sleeps) therefore locks that
 * user out of matching for good. These helpers close such rows.
 */

/** Closes one open session. Returns true when this call is the one that closed it. */
export async function closeSessionRow(db: Db, sessionId: string, reason: string): Promise<boolean> {
  const rows = (await db.query(
    "UPDATE sessions SET status='failed', ended_at=now(), termination_reason=$2 WHERE id=$1 AND status IN ('connecting','active') RETURNING id",
    [sessionId, reason])).rows;
  return rows.length > 0;
}

/** The open session a user still holds in the database, if any. */
export async function openSessionOf(db: Db, userId: string): Promise<string | null> {
  const row = (await db.query('SELECT session_id FROM open_session_users WHERE user_id=$1', [userId])).rows[0];
  return row ? String(row.session_id) : null;
}

/**
 * Closes every open session this process has no live socket for. `live` holds the session ids
 * currently paired in memory; an empty set (the state right after a restart) closes all of them.
 */
export async function closeStaleSessions(db: Db, live: Set<string>): Promise<number> {
  const rows = (await db.query("SELECT id FROM sessions WHERE status IN ('connecting','active')")).rows;
  let closed = 0;
  for (const r of rows) {
    const id = String(r.id);
    if (live.has(id)) continue;
    if (await closeSessionRow(db, id, 'stale')) closed++;
  }
  return closed;
}

/**
 * Frees a user whose open session in the database is not live in this process, so the pair can be
 * created instead of the waiting person being dropped. Returns true when something was freed.
 */
export async function healStaleSession(db: Db, userId: string, live: Set<string>): Promise<boolean> {
  const sessionId = await openSessionOf(db, userId);
  if (!sessionId) return false;
  if (live.has(sessionId)) return false;          // a real live session: leave it alone
  return closeSessionRow(db, sessionId, 'stale_replaced');
}
