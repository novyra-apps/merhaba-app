import type { Db } from './db.js';
import { notify } from './notify.js';
import { checkText } from './contentFilter.js';

/**
 * The review queue must never become a wall. A post held because its author is new publishes itself
 * after this long, and the release is written to the audit trail as automatic so a moderator can see
 * what the queue let through without them.
 */
export const HOLD_HOURS = 6;

/**
 * The criteria the automatic pass uses, in one place so they can be read and argued with:
 * the caption is clean, the account has been around long enough to have a record, it has actually
 * published before, and nobody has an open report against it. Anything else waits for a human.
 */
export const AUTO_REVIEW = {
  minAccountAgeDays: 7,
  minPublishedPosts: 3,
  maxOpenReports: 0,
} as const;

type Held = {
  id: string; user_id: string; caption: string | null; hold_reason: string | null; created_at: string;
  author_created: string; published: number; open_reports: number;
};

/** Every held post with the facts the criteria are judged on. One query, no per-row round trips. */
async function heldPosts(db: Db): Promise<Held[]> {
  return (await db.query(
    `SELECT p.id, p.user_id, p.caption, p.hold_reason, p.created_at, u.created_at AS author_created,
            (SELECT count(*)::int FROM posts x WHERE x.user_id = p.user_id AND NOT x.hidden) AS published,
            (SELECT count(*)::int FROM reports r WHERE r.reported_user_id = p.user_id
               AND r.status IN ('pending','in_review','escalated')) AS open_reports
       FROM posts p JOIN users u ON u.id = p.user_id
      WHERE p.hidden AND p.hold_reason IS NOT NULL
      ORDER BY p.created_at
      LIMIT 200`)).rows as Held[];
}

/** True when this post would be published by the criteria, with the reason when it would not. */
export function judge(p: Held, now = Date.now()): { publish: boolean; because: string } {
  const hit = checkText(p.caption ?? '', 'post');
  if (hit) return { publish: false, because: 'caption:' + hit.reason };
  const days = (now - new Date(p.author_created).getTime()) / 86400_000;
  if (days < AUTO_REVIEW.minAccountAgeDays) return { publish: false, because: 'new_account' };
  if (Number(p.published) < AUTO_REVIEW.minPublishedPosts) return { publish: false, because: 'few_posts' };
  if (Number(p.open_reports) > AUTO_REVIEW.maxOpenReports) return { publish: false, because: 'open_reports' };
  return { publish: true, because: 'clean_and_stable' };
}

/** A snapshot for the console and the service route: what is held, what the criteria would publish. */
export async function heldPostQueue(db: Db): Promise<{ held: number; ready: number; blocked: number; items: Array<{ id: string; reason: string | null; because: string }> }> {
  const rows = await heldPosts(db);
  const items = rows.map((p) => { const j = judge(p); return { id: p.id, reason: p.hold_reason, because: j.because, publish: j.publish }; });
  return {
    held: rows.length,
    ready: items.filter((i) => i.publish).length,
    blocked: items.filter((i) => !i.publish).length,
    items: items.map(({ id, reason, because }) => ({ id, reason, because })),
  };
}

/**
 * Publishes every held post the criteria clear, and leaves the rest in the queue. Every release is an
 * audit row, so the automatic pass is as visible as a human one.
 */
export async function autoResolveHeldPosts(db: Db, actor = 'sweeper'): Promise<{ published: string[]; kept: string[] }> {
  const rows = await heldPosts(db);
  const published: string[] = [], kept: string[] = [];
  for (const p of rows) {
    const j = judge(p);
    if (!j.publish) { kept.push(p.id); continue; }
    const done = (await db.query(
      'UPDATE posts SET hidden=false, hold_reason=NULL, held_until=NULL WHERE id=$1 AND hidden RETURNING id', [p.id])).rows[0];
    if (!done) continue;
    await db.query(
      'INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata) VALUES (NULL,$1,$2,$3,$4::jsonb)',
      ['post_released_auto', 'post', p.id, JSON.stringify({ reason: j.because, actor, published: p.published })],
    );
    await notify(db, p.user_id, 'post_review', 'منشورك اننشر', 'راجعنا حسابك ومنشورك تلقائياً، وصار ظاهر للكل.');
    published.push(p.id);
  }
  return { published, kept };
}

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
    await notify(db, r.user_id, 'post_review', 'منشورك اننشر', 'لم يراجع أحد منشورك في وقته، فنُشر تلقائياً وأصبح ظاهراً للجميع.');
  }
  return rows.length;
}

/** Runs the sweeps now and every [intervalMs]; the timer never keeps the process alive. */
export function startReviewSweeper(db: Db, intervalMs = 5 * 60_000): void {
  const tick = () => {
    void releaseStaleHeldPosts(db).catch(() => undefined);
    void autoResolveHeldPosts(db).catch(() => undefined);
  };
  void tick();
  const timer = setInterval(tick, intervalMs);
  timer.unref?.();
}
