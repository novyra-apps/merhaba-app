import type { Db } from './db.js';

/** Days a deleted account can still be restored by signing in again. Change here. */
export const DELETION_GRACE_DAYS = 14;

/** Strips personal data and ends the account for good. */
export async function purgeUser(db: Db, userId: string) {
  await db.query("UPDATE users SET account_status='deleted', email=NULL, provider_subject=NULL, display_name='Deleted user', bio=NULL, profile_image=NULL, birth_year=NULL, country=NULL, language=NULL, gender=NULL, deletion_requested_at=NULL, updated_at=now() WHERE id=$1", [userId]);
  await db.query('DELETE FROM device_tokens WHERE user_id=$1', [userId]);
}

/** Purges every account whose grace period has run out. Returns how many. Run at start-up and hourly. */
export async function purgeExpiredDeletions(db: Db): Promise<number> {
  const ids = (await db.query("SELECT id FROM users WHERE account_status='pending_deletion' AND deletion_requested_at < now() - make_interval(days => $1)", [DELETION_GRACE_DAYS])).rows;
  for (const r of ids) await purgeUser(db, r.id);
  return ids.length;
}
