import { createHmac, timingSafeEqual } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { stripImageMetadata } from '../mediaSanitize.js';
import { blockIfUnsafe } from '../contentFilter.js';
import { HOLD_HOURS } from '../reviewQueue.js';
import { notify } from '../notify.js';
import { publicProfile } from './profile.js';

const UUID = /^[0-9a-f-]{36}$/i;
const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';
const MAX_IMAGE = 3_000_000;
const PAGE = 20;

/** Sniff the real format from magic bytes; the declared content type is never trusted. */
function sniffMime(b: Buffer): string | null {
  if (b.length >= 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'image/jpeg';
  if (b.length >= 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return 'image/png';
  return null;
}

/** Ids of users the given user must not see content from (a block in either direction). */
const BLOCK_EXCLUSION =
  'NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker_id=$1 AND b.blocked_user_id=p.user_id) OR (b.blocker_id=p.user_id AND b.blocked_user_id=$1))';

/**
 * Who may see a post: its owner always, everyone when it is public, and accepted friends when it is
 * friends-only. `$1` is the viewer.
 */
const VISIBLE_TO_ME =
  "(p.user_id=$1 OR p.visibility='public' OR EXISTS (SELECT 1 FROM friendships f WHERE f.status='accepted' AND ((f.requester_id=$1 AND f.addressee_id=p.user_id) OR (f.requester_id=p.user_id AND f.addressee_id=$1))))";

const PHOTO_TTL_SECONDS = 24 * 3600;

/**
 * Short-lived signature for one photo, so the app can load it like any image URL:
 * no bearer token, cacheable by the CDN and by the phone.
 */
function photoSig(secret: string, id: string, exp: number): string {
  return createHmac('sha256', 'post-photo:' + secret).update(id + '.' + exp).digest('hex').slice(0, 40);
}

export function photoUrl(secret: string, id: string, now = Date.now()): string {
  const exp = Math.floor(now / 1000) + PHOTO_TTL_SECONDS;
  return '/v1/posts/' + id + '/photo?exp=' + exp + '&sig=' + photoSig(secret, id, exp);
}

const postRow = (r: any, uid: string, secret: string) => ({
  id: r.post_id ?? r.id,   // the post id, never the joined user id that shares the column name
  owner: publicProfile(r),
  caption: r.caption,
  createdAt: new Date(r.created_at).toISOString(),
  likes: Number(r.likes),
  likedByMe: Boolean(r.liked_by_me),
  comments: Number(r.comments),
  mine: r.user_id === uid,
  photoUrl: photoUrl(secret, r.post_id ?? r.id),
  visibility: r.visibility ?? 'public',
  commentsEnabled: r.comments_enabled !== false,
});

/**
 * @param reviewPhotos when true, a new photo post is stored hidden and waits for a moderator; the
 *        uploader sees it in their own list, everyone else does not. Off unless MEDIA_REVIEW is set.
 */
/**
 * A post is held for a moderator when the global switch is on, or when the account has no record yet:
 * younger than seven days, or fewer than three posts already published. After that it publishes at once,
 * so a person who behaves is never made to wait for a queue.
 */
async function needsReview(db: Db, uid: string): Promise<boolean> {
  const u = (await db.query('SELECT created_at FROM users WHERE id=$1', [uid])).rows[0];
  if (!u) return false;
  if (Date.now() - new Date(u.created_at).getTime() < 7 * 24 * 3600_000) return true;
  const n = (await db.query('SELECT count(*)::int n FROM posts WHERE user_id=$1 AND NOT hidden', [uid])).rows[0].n;
  return n < 3;
}

export function postRoutes(app: FastifyInstance, db: Db, secret: string, reviewPhotos = false, reviewNewAccounts = true) {
  // Publish a photo post. Body is the raw image (application/octet-stream), the caption rides in x-caption
  // (URL-encoded). The route limit is above the schema cap so the cap error wins over a generic 413.
  app.post('/v1/posts', { bodyLimit: MAX_IMAGE + 64 * 1024 }, async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const buf = req.body as Buffer;
    if (!Buffer.isBuffer(buf) || buf.length === 0) return fail(reply, 400, 'invalid_request', 'Image body required');
    if (buf.length > MAX_IMAGE) return fail(reply, 413, 'too_large', 'Image is too large');
    const mime = sniffMime(buf);
    if (!mime) return fail(reply, 400, 'unsupported_image', 'Only JPEG or PNG images are accepted');
    let caption = '';
    const h = req.headers['x-caption'];
    if (typeof h === 'string' && h) {
      try { caption = decodeURIComponent(h).slice(0, 500); } catch { return fail(reply, 400, 'invalid_request', 'Bad caption encoding'); }
    }
    if (await blockIfUnsafe(db, req, reply, uid, caption, 'post')) return;
    // The client sends one key per publish attempt, so a double tap or a retry after a timeout
    // lands on the same row instead of a second post.
    const idemRaw = req.headers['x-idempotency-key'];
    const idem = typeof idemRaw === 'string' && /^[A-Za-z0-9-]{8,64}$/.test(idemRaw) ? idemRaw : null;
    if (idem) {
      const dup = (await db.query('SELECT id FROM posts WHERE user_id=$1 AND idem_key=$2', [uid, idem])).rows[0];
      if (dup) return { ok: true, data: { id: dup.id, duplicate: true } };
    }
    try {
      // Strip GPS, device and capture-time metadata before it becomes a public photo.
      const stored = stripImageMetadata(buf).buffer;
      const hold = reviewPhotos || (reviewNewAccounts && await needsReview(db, uid));
      const id = (await db.query(
        `INSERT INTO posts (user_id, caption, image, image_mime, idem_key, hidden, hold_reason, held_until)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8) RETURNING id`,
        [uid, caption, stored, mime, idem, hold, hold ? 'new_account' : null, hold ? new Date(Date.now() + HOLD_HOURS * 3600_000) : null])).rows[0].id;
      return { ok: true, data: { id, pendingReview: hold || undefined, publishesAt: hold ? new Date(Date.now() + HOLD_HOURS * 3600_000).toISOString() : undefined } };
    } catch (e: any) {
      // Two requests racing on the same key: the unique index decides, and both get the same post.
      if (idem && String(e?.code) === '23505') {
        const dup = (await db.query('SELECT id FROM posts WHERE user_id=$1 AND idem_key=$2', [uid, idem])).rows[0];
        if (dup) return { ok: true, data: { id: dup.id, duplicate: true } };
      }
      throw e;
    }
  });

  // Newest-first feed. [before] is the createdAt of the oldest post already shown (pagination cursor).
  // Optional filters, same idea as the matching filters: one country, my country, or one gender.
  app.get<{ Querystring: { before?: string; country?: string; gender?: string; local?: string } }>('/v1/posts', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const before = req.query.before;
    const when = before && !Number.isNaN(Date.parse(before)) ? new Date(before) : null;
    const country = (req.query.country || '').trim().toUpperCase().slice(0, 2);
    const gender = (req.query.gender || '').trim().toLowerCase();
    const local = req.query.local === '1' || req.query.local === 'true';
    const params: any[] = [uid];
    let where = '';
    if (when) { params.push(when); where += ' AND p.created_at < $' + params.length; }
    if (local) { where += ' AND u.country = (SELECT country FROM users WHERE id=$1)'; }
    else if (country.length === 2) { params.push(country); where += ' AND u.country = $' + params.length; }
    if (gender === 'male' || gender === 'female') { params.push(gender); where += ' AND u.gender = $' + params.length; }
    const rows = (await db.query(
      `SELECT p.id AS post_id, p.user_id, p.caption, p.created_at, p.visibility, p.comments_enabled, u.${PCOLS.replace(/, /g, ', u.')},
              (SELECT count(*) FROM post_likes l WHERE l.post_id=p.id) AS likes,
              (SELECT count(*) FROM post_comments c WHERE c.post_id=p.id) AS comments,
              EXISTS (SELECT 1 FROM post_likes l2 WHERE l2.post_id=p.id AND l2.user_id=$1) AS liked_by_me
       FROM posts p JOIN users u ON u.id=p.user_id
       WHERE NOT p.hidden AND u.account_status='active' AND ${BLOCK_EXCLUSION} AND ${VISIBLE_TO_ME}${where}
       ORDER BY p.created_at DESC, p.id DESC LIMIT ${PAGE}`,
      params)).rows;
    return { ok: true, data: { posts: rows.map((r) => postRow(r, uid, secret)) } };
  });

  // One person's own posts, newest first: the profile grid. Same visibility rules as the feed.
  app.get<{ Params: { userId: string } }>('/v1/users/:userId/posts', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const who = req.params.userId;
    if (!UUID.test(who)) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const rows = (await db.query(
      `SELECT p.id AS post_id, p.user_id, p.caption, p.created_at, p.visibility, p.comments_enabled, u.${PCOLS.replace(/, /g, ', u.')},
              (SELECT count(*) FROM post_likes l WHERE l.post_id=p.id) AS likes,
              (SELECT count(*) FROM post_comments c WHERE c.post_id=p.id) AS comments,
              EXISTS (SELECT 1 FROM post_likes l2 WHERE l2.post_id=p.id AND l2.user_id=$1) AS liked_by_me
       FROM posts p JOIN users u ON u.id=p.user_id
       WHERE p.user_id=$2 AND NOT p.hidden AND u.account_status='active' AND ${BLOCK_EXCLUSION} AND ${VISIBLE_TO_ME}
       ORDER BY p.created_at DESC, p.id DESC LIMIT ${PAGE}`,
      [uid, who])).rows;
    return { ok: true, data: { posts: rows.map((r) => postRow(r, uid, secret)) } };
  });

  // The photo bytes of a visible post. No-store from the global hook is overridden with a short private cache.
  /** The author's own posts that are waiting: the queue is theirs to see, not a silent hole. */
  app.get('/v1/posts/mine/pending', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const rows = (await db.query(
      `SELECT id, caption, created_at, hold_reason, held_until FROM posts
        WHERE user_id=$1 AND hidden ORDER BY created_at DESC LIMIT 50`, [uid])).rows;
    return { ok: true, data: { posts: rows.map((r) => ({
      id: r.id, caption: r.caption, createdAt: r.created_at,
      reason: r.hold_reason, publishesAt: r.held_until,
    })) } };
  });

  app.get<{ Params: { id: string }; Querystring: { exp?: string; sig?: string } }>('/v1/posts/:id/photo', async (req, reply) => {
    const id = req.params.id;
    if (!UUID.test(id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    // Two ways in: a valid short-lived signature (what the app uses, cacheable) or a bearer token.
    const exp = Number(req.query.exp || 0);
    const sig = String(req.query.sig || '');
    let signed = false;
    if (sig && exp > 0) {
      if (exp * 1000 < Date.now()) return fail(reply, 403, 'expired', 'Photo link expired');
      const want = Buffer.from(photoSig(secret, id, exp));
      const got = Buffer.from(sig);
      signed = want.length === got.length && timingSafeEqual(want, got);
      if (!signed) return fail(reply, 403, 'bad_signature', 'Bad photo signature');
    }
    if (!signed) {
      const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    }
    const r = (await db.query(
      `SELECT p.image, p.image_mime FROM posts p JOIN users u ON u.id=p.user_id
       WHERE p.id=$1 AND NOT p.hidden AND u.account_status='active'`,
      [id])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Post not found');
    if (!r.image || !r.image.length) return fail(reply, 404, 'no_image', 'This post has no photo');
    try {
      const body = Buffer.isBuffer(r.image) ? r.image : Buffer.from(r.image);
      return reply
        .header('Cache-Control', signed ? 'public, max-age=86400' : 'private, max-age=86400')
        .type(r.image_mime || 'image/jpeg')
        .send(body);
    } catch {
      return fail(reply, 500, 'photo_unavailable', 'Photo could not be read');
    }
  });

  /** The owner changes who sees a post, and whether it takes comments. Nothing else is editable. */
  app.patch<{ Params: { id: string } }>('/v1/posts/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const id = req.params.id;
    if (!UUID.test(id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const b = (req.body ?? {}) as { visibility?: unknown; commentsEnabled?: unknown };
    const sets: string[] = []; const params: any[] = [id, uid];
    if (b.visibility !== undefined) {
      if (b.visibility !== 'public' && b.visibility !== 'friends') return fail(reply, 400, 'invalid_request', 'Invalid visibility');
      params.push(b.visibility); sets.push('visibility=$' + params.length);
    }
    if (b.commentsEnabled !== undefined) {
      if (typeof b.commentsEnabled !== 'boolean') return fail(reply, 400, 'invalid_request', 'Invalid commentsEnabled');
      params.push(b.commentsEnabled); sets.push('comments_enabled=$' + params.length);
    }
    if (!sets.length) return fail(reply, 400, 'invalid_request', 'Nothing to change');
    const r = await db.query(`UPDATE posts SET ${sets.join(', ')} WHERE id=$1 AND user_id=$2 RETURNING id, visibility, comments_enabled`, params);
    if (!r.rows.length) return fail(reply, 404, 'not_found', 'Post not found');
    return { ok: true, data: { id: r.rows[0].id, visibility: r.rows[0].visibility, commentsEnabled: r.rows[0].comments_enabled } };
  });

  app.delete<{ Params: { id: string } }>('/v1/posts/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const r = await db.query('DELETE FROM posts WHERE id=$1 AND user_id=$2 RETURNING id', [req.params.id, uid]);
    if (r.rows.length === 0) return fail(reply, 404, 'not_found', 'Post not found');
    return { ok: true, data: {} };
  });

  const like = (on: boolean) => async (req: any, reply: any) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const id = req.params.id;
    if (!UUID.test(id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const p = (await db.query(`SELECT p.user_id FROM posts p WHERE p.id=$2 AND NOT p.hidden AND ${BLOCK_EXCLUSION}`, [uid, id])).rows[0];
    if (!p) return fail(reply, 404, 'not_found', 'Post not found');
    if (on) {
      const ins = await db.query('INSERT INTO post_likes (post_id, user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING RETURNING post_id', [id, uid]);
      if (ins.rows.length > 0 && p.user_id !== uid) {
        const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
        await notify(db, p.user_id, 'post_like', 'إعجاب جديد', `${me.display_name} أعجبه منشورك.`, { dedupeKey: 'post:' + id, windowMinutes: 10, data: { postId: String(id) } });
      }
    } else {
      await db.query('DELETE FROM post_likes WHERE post_id=$1 AND user_id=$2', [id, uid]);
    }
    const n = (await db.query('SELECT count(*)::int n FROM post_likes WHERE post_id=$1', [id])).rows[0].n;
    return { ok: true, data: { likes: n } };
  };
  app.post<{ Params: { id: string } }>('/v1/posts/:id/like', like(true));
  app.delete<{ Params: { id: string } }>('/v1/posts/:id/like', like(false));

  app.get<{ Params: { id: string } }>('/v1/posts/:id/comments', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const rows = (await db.query(
      `SELECT c.id AS comment_id, c.text, c.created_at, c.parent_id,
              (SELECT count(*) FROM post_comment_likes l WHERE l.comment_id=c.id) AS likes,
              EXISTS (SELECT 1 FROM post_comment_likes l WHERE l.comment_id=c.id AND l.user_id=$1) AS liked,
              u.${PCOLS.replace(/, /g, ', u.')}
       FROM post_comments c JOIN users u ON u.id=c.user_id JOIN posts p ON p.id=c.post_id
       WHERE c.post_id=$2 AND NOT p.hidden AND ${BLOCK_EXCLUSION.replace(/p\.user_id/g, 'c.user_id')}
       ORDER BY c.created_at ASC LIMIT 200`,
      [uid, req.params.id])).rows;
    return { ok: true, data: { comments: rows.map((r) => ({
      // The row carries two ids: the comment's and, from the joined user, the author's. The author's
      // would win the plain name, so the comment id is aliased and read under its own key.
      id: String(r.comment_id), author: publicProfile(r), text: r.text, at: new Date(r.created_at).toISOString(),
      parentId: r.parent_id ? String(r.parent_id) : null,
      likes: Number(r.likes ?? 0), likedByMe: !!r.liked,
    })) } };
  });

  app.post<{ Params: { id: string } }>('/v1/posts/:id/comments', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const b = z.object({ text: z.string().trim().min(1).max(500), replyTo: z.string().uuid().optional() })
      .strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Comment text must be 1-500 characters');
    if (await blockIfUnsafe(db, req, reply, uid, b.data.text, 'comment')) return;
    const p = (await db.query(`SELECT p.user_id, p.comments_enabled FROM posts p WHERE p.id=$2 AND NOT p.hidden AND ${BLOCK_EXCLUSION}`, [uid, req.params.id])).rows[0];
    if (!p) return fail(reply, 404, 'not_found', 'Post not found');
    // A closed post takes no new comments. The owner can still delete any that are there.
    if (p.comments_enabled === false) return fail(reply, 403, 'comments_closed', 'Comments are closed on this post');
    // A reply must point at a comment on this same post, never at another post's comment.
    let parentId: string | null = null;
    if (b.data.replyTo) {
      const parent = (await db.query('SELECT id FROM post_comments WHERE id=$1 AND post_id=$2', [b.data.replyTo, req.params.id])).rows[0];
      if (!parent) return fail(reply, 400, 'invalid_request', 'That comment is not on this post');
      parentId = String(parent.id);
    }
    const added = (await db.query(
      'INSERT INTO post_comments (post_id, user_id, text, parent_id) VALUES ($1,$2,$3,$4) RETURNING id, created_at',
      [req.params.id, uid, b.data.text, parentId])).rows[0];
    if (p.user_id !== uid) {
      const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
      await notify(db, p.user_id, 'post_comment', 'تعليق جديد', `${me.display_name} علّق على منشورك.`, { dedupeKey: 'post:' + req.params.id, windowMinutes: 10, data: { postId: String(req.params.id) } });
    }
    return { ok: true, data: { id: added.id, text: b.data.text, createdAt: new Date(added.created_at).toISOString() } };
  });

  /** Like or unlike one comment. One row per person, so the count cannot drift. */
  app.post<{ Params: { id: string; cid: string } }>('/v1/posts/:id/comments/:cid/like', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id) || !UUID.test(req.params.cid)) return fail(reply, 400, 'invalid_request', 'Invalid id');
    const c = (await db.query('SELECT id FROM post_comments WHERE id=$1 AND post_id=$2', [req.params.cid, req.params.id])).rows[0];
    if (!c) return fail(reply, 404, 'not_found', 'Comment not found');
    const gone = (await db.query('DELETE FROM post_comment_likes WHERE comment_id=$1 AND user_id=$2 RETURNING comment_id', [c.id, uid])).rows[0];
    if (!gone) {
      await db.query('INSERT INTO post_comment_likes (comment_id, user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING', [c.id, uid]);
    }
    const n = (await db.query('SELECT count(*)::int AS n FROM post_comment_likes WHERE comment_id=$1', [c.id])).rows[0];
    return { ok: true, data: { liked: !gone, likes: Number(n?.n ?? 0) } };
  });

  /** The comment's author, or the post's owner, may delete it. */
  app.delete<{ Params: { id: string; cid: string } }>('/v1/posts/:id/comments/:cid', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id) || !UUID.test(req.params.cid)) return fail(reply, 400, 'invalid_request', 'Invalid id');
    const row = (await db.query(
      `SELECT c.user_id, p.user_id AS post_owner FROM post_comments c JOIN posts p ON p.id=c.post_id
       WHERE c.id=$1 AND c.post_id=$2`, [req.params.cid, req.params.id])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'Comment not found');
    if (row.user_id !== uid && row.post_owner !== uid) return fail(reply, 403, 'not_allowed', 'Not yours to delete');
    await db.query('DELETE FROM post_comments WHERE id=$1', [req.params.cid]);
    return { ok: true, data: {} };
  });

  // Report a photo: three distinct reporters inside 24h hide it automatically, no human review promised.
  app.post<{ Params: { id: string } }>('/v1/posts/:id/report', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid post');
    const b = z.object({ reason: z.string().trim().min(1).max(60) }).strict().safeParse(req.body ?? { reason: 'user_report' });
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Invalid reason');
    const p = (await db.query('SELECT user_id FROM posts WHERE id=$1 AND NOT hidden', [req.params.id])).rows[0];
    if (!p) return fail(reply, 404, 'not_found', 'Post not found');
    if (p.user_id === uid) return fail(reply, 400, 'invalid_request', 'You cannot report your own post');
    await db.query('INSERT INTO post_reports (post_id, reporter_id, reason) VALUES ($1,$2,$3) ON CONFLICT DO NOTHING', [req.params.id, uid, b.data.reason]);
    const n = (await db.query("SELECT count(DISTINCT reporter_id)::int n FROM post_reports WHERE post_id=$1 AND created_at > now() - interval '24 hours'", [req.params.id])).rows[0].n;
    if (n >= 3) await db.query('UPDATE posts SET hidden=true WHERE id=$1', [req.params.id]);
    return { ok: true, data: { hidden: n >= 3 } };
  });
}
