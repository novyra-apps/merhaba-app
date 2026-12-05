import { EventEmitter } from 'node:events';
import type { Db } from './db.js';

/** Tunable moderation rules. Chosen 5 Dec 2026 as defaults; change here. */
export const REPORT_RULES = {
  distinctReportersToSuspend: 3,   // this many different reporters inside the window trigger an automatic suspension
  windowHours: 24,
  suspensionHours: 24,             // automatic suspensions are short and pending admin review
  reportsPerHourPerReporter: 5,
};

/** Emits 'suspended' (userId) so live sockets can be closed. */
export const moderationEvents = new EventEmitter();

/** Lifts a suspension whose sanctions have all expired. Returns the account status after the check. */
export async function refreshSuspension(db: Db, userId: string): Promise<string | null> {
  const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [userId])).rows[0];
  if (!u) return null;
  if (u.account_status !== 'suspended') return u.account_status;
  await db.query("UPDATE user_sanctions SET status='expired' WHERE user_id=$1 AND status='active' AND expires_at IS NOT NULL AND expires_at < now()", [userId]);
  const live = (await db.query("SELECT 1 FROM user_sanctions WHERE user_id=$1 AND status='active' AND sanction_type IN ('suspension','ban')", [userId])).rows[0];
  if (live) return 'suspended';
  // Only lift a suspension that ran out. A status set by hand with no sanction record stays until an admin changes it.
  const ran = (await db.query("SELECT 1 FROM user_sanctions WHERE user_id=$1 AND sanction_type='suspension' AND status='expired'", [userId])).rows[0];
  if (!ran) return 'suspended';
  await db.query("UPDATE users SET account_status='active', updated_at=now() WHERE id=$1 AND account_status='suspended'", [userId]);
  return 'active';
}

const HIGH = new Set(['threats', 'sexual', 'nudity']);
export const priorityFor = (category: string) => (category === 'underage' ? 3 : HIGH.has(category) ? 2 : 1);

/** Suspends the reported user when enough distinct people reported them recently. Returns true when a suspension was issued. */
export async function evaluateAutoSuspend(db: Db, reportedId: string): Promise<boolean> {
  const r = REPORT_RULES;
  const row = (await db.query(
    `SELECT count(DISTINCT reporter_id)::int n, array_agg(id) ids FROM reports
     WHERE reported_user_id=$1 AND status <> 'rejected' AND created_at > now() - make_interval(hours => $2)`, [reportedId, r.windowHours])).rows[0];
  if (!row || row.n < r.distinctReportersToSuspend) return false;
  const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [reportedId])).rows[0];
  if (!u || u.account_status !== 'active') return false;
  await db.query(
    `INSERT INTO user_sanctions (user_id, sanction_type, reason, issued_by_system, report_ids, expires_at)
     VALUES ($1,'suspension',$2,'auto_reports',$3::uuid[], now() + make_interval(hours => $4))`,
    [reportedId, `${row.n} different people reported this account within ${r.windowHours}h`, row.ids, r.suspensionHours]);
  await db.query("UPDATE users SET account_status='suspended', updated_at=now() WHERE id=$1", [reportedId]);
  await db.query("INSERT INTO notifications (user_id, notification_type, title, message) VALUES ($1,'sanction','Account suspended','Your account is suspended while we review reports. You can appeal from the app.')", [reportedId]);
  moderationEvents.emit('suspended', reportedId);
  return true;
}
