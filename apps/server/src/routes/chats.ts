import { createHmac, timingSafeEqual } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { publicProfile } from './profile.js';
import { notify } from '../notify.js';
import { isOnline } from '../presence.js';
import { GIFT_PRICES } from './coins.js';
import { stripImageMetadata } from '../mediaSanitize.js';
import { blockIfUnsafe } from '../contentFilter.js';

const UUID = /^[0-9a-f-]{36}$/i;
/** Media caps. Video is deliberately small: it is stored in the database, like post photos. */
const MAX_IMAGE = 3_000_000;
const MAX_VIDEO = 8_000_000;
const MEDIA_TTL_SECONDS = 24 * 3600;
/** One message notice per recipient inside this window, so a burst of messages is one alert. */
const MESSAGE_NOTICE_MINUTES = 2;

/** Sniff the real format from magic bytes; the declared content type is never trusted. */
function sniff(b: Buffer): { kind: 'image' | 'video'; mime: string } | null {
  if (b.length >= 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return { kind: 'image', mime: 'image/jpeg' };
  if (b.length >= 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return { kind: 'image', mime: 'image/png' };
  if (b.length >= 12 && b.slice(4, 8).toString('latin1') === 'ftyp') {
    const brand = b.slice(8, 12).toString('latin1');
    return { kind: 'video', mime: brand === 'qt  ' ? 'video/quicktime' : 'video/mp4' };
  }
  if (b.length >= 4 && b[0] === 0x1a && b[1] === 0x45 && b[2] === 0xdf && b[3] === 0xa3) return { kind: 'video', mime: 'video/webm' };
  return null;
}

/** Short-lived signature for one message's media, so the app can load it like any URL. */
const mediaSig = (secret: string, id: string, exp: number) =>
  createHmac('sha256', 'chat-media:' + secret).update(id + '.' + exp).digest('hex').slice(0, 40);

export function mediaUrl(secret: string, id: string, now = Date.now()): string {
  const exp = Math.floor(now / 1000) + MEDIA_TTL_SECONDS;
  return '/v1/chats/media/' + id + '?exp=' + exp + '&sig=' + mediaSig(secret, id, exp);
}
const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';

/** Messaging is friends-only: an accepted friendship and no block in either direction. */
async function chatGate(db: Db, uid: string, other: string): Promise<'ok' | 'not_found' | 'blocked' | 'not_friends'> {
  const u = (await db.query(`SELECT 1 FROM users WHERE id=$1 AND account_status='active'`, [other])).rows[0];
  if (!u) return 'not_found';
  const b = (await db.query('SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)', [uid, other])).rows[0];
  if (b) return 'blocked';
  const f = (await db.query(
    "SELECT 1 FROM friendships WHERE status='accepted' AND ((requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1))",
    [uid, other])).rows[0];
  if (f) return 'ok';
  // An accepted coffee is a message request accepted: the two of them can talk without being friends.
  const coffee = (await db.query(
    "SELECT 1 FROM coffee_requests WHERE status='accepted' AND ((from_id=$1 AND to_id=$2) OR (from_id=$2 AND to_id=$1))",
    [uid, other])).rows[0];
  return coffee ? 'ok' : 'not_friends';
}

/** How long a sender may take a message back for both sides. */
const DELETE_FOR_BOTH_MINUTES = 15;

export function chatRoutes(app: FastifyInstance, db: Db, secret: string) {
  // One row per friend who has at least one message with me: their profile, the last text and its time.
  app.get('/v1/chats', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const friends = (await db.query(
      `SELECT u.${PCOLS.replace(/, /g, ', u.')}, u.last_seen_at, u.last_seen_visible FROM friendships f JOIN users u
         ON u.id = CASE WHEN f.requester_id=$1 THEN f.addressee_id ELSE f.requester_id END
       WHERE f.status='accepted' AND (f.requester_id=$1 OR f.addressee_id=$1) AND u.account_status='active'`,
      [uid])).rows;
    const chats = (await Promise.all(friends.map(async (f) => {
      const m = (await db.query(
        `SELECT text, created_at, kind FROM chat_messages
         WHERE (sender_id=$1 AND recipient_id=$2) OR (sender_id=$2 AND recipient_id=$1)
         ORDER BY id DESC LIMIT 1`,
        [uid, f.id])).rows[0];
      if (!m) return null;
      // Unread: messages this friend sent after my read position in this conversation.
      const read = (await db.query('SELECT last_read_id FROM chat_reads WHERE user_id=$1 AND peer_id=$2', [uid, f.id])).rows[0];
      const unread = Number((await db.query(
        'SELECT count(*)::int AS n FROM chat_messages WHERE sender_id=$1 AND recipient_id=$2 AND id > $3',
        [f.id, uid, Number(read?.last_read_id ?? 0)])).rows[0].n);
      return {
        with: publicProfile(f), last: m.text, lastKind: m.kind ?? 'text', at: new Date(m.created_at).toISOString(), unread,
        // Presence follows the peer's own switch: off means offline to me, whatever the server knows.
        online: f.last_seen_visible === false ? false : isOnline(f.id),
        lastSeenAt: f.last_seen_visible === false || !f.last_seen_at ? null : new Date(f.last_seen_at).toISOString(),
      };
    }))).filter((c): c is NonNullable<typeof c> => c !== null);
    chats.sort((a, b) => (a.at < b.at ? 1 : -1));
    return { ok: true, data: { chats } };
  });

  // Messages with one friend, ascending. [after] is the last id the client already has (incremental poll).
  app.get<{ Params: { withId: string }; Querystring: { after?: string } }>('/v1/chats/:withId/messages', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other)) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const gate = await chatGate(db, uid, other);
    if (gate === 'not_found') return fail(reply, 404, 'not_found', 'User not found');
    if (gate === 'blocked') return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    if (gate === 'not_friends') return fail(reply, 403, 'not_friends', 'Messaging is for friends only');
    const after = /^\d+$/.test(req.query.after ?? '') ? BigInt(req.query.after!) : 0n;
    const rows = (await db.query(
      `SELECT m.id, m.sender_id, m.text, m.created_at, m.kind, m.gift, m.media_mime, m.media_size,
              m.deleted_at, m.reply_to_id, r.sender_id AS r_sender, r.text AS r_text, r.kind AS r_kind, r.deleted_at AS r_deleted
         FROM chat_messages m
         LEFT JOIN chat_messages r ON r.id = m.reply_to_id
        WHERE ((m.sender_id=$1 AND m.recipient_id=$2) OR (m.sender_id=$2 AND m.recipient_id=$1)) AND m.id > $3
          AND NOT EXISTS (SELECT 1 FROM chat_message_hides h WHERE h.message_id = m.id AND h.user_id=$1)
        ORDER BY m.id ASC LIMIT 200`,
      [uid, other, after])).rows;
    // How far the other side has read, and whether they are in the app, in one query.
    const peer = (await db.query(
      `SELECT u.last_seen_at, u.last_seen_visible, COALESCE(r.last_read_id, 0) AS last_read_id
       FROM users u LEFT JOIN chat_reads r ON r.user_id = u.id AND r.peer_id = $1
       WHERE u.id = $2`, [uid, other])).rows[0];
    return {
      ok: true,
      data: {
        messages: rows.map((r) => {
          // A tombstone keeps its place and its time, and nothing else.
          const gone = !!r.deleted_at;
          return {
            id: Number(r.id), mine: r.sender_id === uid, text: gone ? '' : r.text, at: new Date(r.created_at).toISOString(),
            kind: gone ? 'deleted' : (r.kind ?? 'text'),
            gift: gone ? null : (r.gift ?? null),
            mediaMime: gone ? null : (r.media_mime ?? null),
            mediaSize: gone ? null : (r.media_size ?? null),
            mediaUrl: !gone && r.media_size ? mediaUrl(secret, String(r.id)) : null,   // signed, loads like any image
            deleted: gone,
            // The line this one answers: its own words, or the fact that it was taken back.
            replyTo: r.reply_to_id ? {
              id: Number(r.reply_to_id),
              mine: r.r_sender === uid,
              text: r.r_deleted ? '' : (r.r_text ?? ''),
              kind: r.r_deleted ? 'deleted' : (r.r_kind ?? 'text'),
            } : null,
          };
        }),
        peerLastReadId: Number(peer?.last_read_id ?? 0),   // read receipts: what the double tick keys on
        peerOnline: isOnline(other),
        peerLastSeenAt: peer?.last_seen_at ? new Date(peer.last_seen_at).toISOString() : null,
      },
    };
  });

  // Mark a conversation read up to a message id I have actually seen.
  app.post<{ Params: { withId: string } }>('/v1/chats/:withId/read', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const b = z.object({ lastId: z.number().int().nonnegative() }).strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'lastId is required');
    // Never let a read position move backwards, and never past a message that is not ours.
    const ceiling = (await db.query(
      'SELECT COALESCE(MAX(id),0) AS m FROM chat_messages WHERE (sender_id=$1 AND recipient_id=$2) OR (sender_id=$2 AND recipient_id=$1)',
      [uid, other])).rows[0].m;
    const last = Math.min(b.data.lastId, Number(ceiling));
    await db.query(
      `INSERT INTO chat_reads (user_id, peer_id, last_read_id, updated_at) VALUES ($1,$2,$3,now())
       ON CONFLICT (user_id, peer_id) DO UPDATE SET last_read_id = GREATEST(chat_reads.last_read_id, EXCLUDED.last_read_id), updated_at = now()`,
      [uid, other, last]);
    return { ok: true, data: { lastReadId: last } };
  });

  app.post<{ Params: { withId: string } }>('/v1/chats/:withId/messages', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const b = z.object({ text: z.string().trim().min(1).max(500), replyTo: z.number().int().positive().optional() })
      .strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Message text must be 1-500 characters');
    if (await blockIfUnsafe(db, req, reply, uid, b.data.text, 'message')) return;
    const gate = await chatGate(db, uid, other);
    if (gate === 'not_found') return fail(reply, 404, 'not_found', 'User not found');
    if (gate === 'blocked') return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    if (gate === 'not_friends') return fail(reply, 403, 'not_friends', 'Messaging is for friends only');
    // A reply must point at a message of this same conversation, never at someone else's thread.
    let replyTo: number | null = null;
    if (b.data.replyTo) {
      const target = (await db.query(
        'SELECT id FROM chat_messages WHERE id=$1 AND ((sender_id=$2 AND recipient_id=$3) OR (sender_id=$3 AND recipient_id=$2))',
        [b.data.replyTo, uid, other])).rows[0];
      if (!target) return fail(reply, 400, 'invalid_request', 'That message is not in this conversation');
      replyTo = Number(target.id);
    }
    const id = (await db.query(
      'INSERT INTO chat_messages (sender_id, recipient_id, text, reply_to_id) VALUES ($1,$2,$3,$4) RETURNING id',
      [uid, other, b.data.text, replyTo])).rows[0].id;
    await noticeMessage(other, uid);
    return { ok: true, data: { id: Number(id) } };
  });

  /**
   * The sender takes a message back. Inside the window it disappears for both sides; after it, the
   * sender can still clear it from their own view only.
   */
  app.delete<{ Params: { withId: string; mid: string }; Querystring: { scope?: string } }>('/v1/chats/:withId/messages/:mid', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    const mid = Number(req.params.mid);
    if (!UUID.test(other) || !Number.isInteger(mid)) return fail(reply, 400, 'invalid_request', 'Invalid message');
    const scope = req.query.scope === 'me' ? 'me' : 'all';
    const m = (await db.query(
      'SELECT id, sender_id, recipient_id, created_at, deleted_at FROM chat_messages WHERE id=$1', [mid])).rows[0];
    if (!m || (m.sender_id !== uid && m.recipient_id !== uid)) return fail(reply, 404, 'not_found', 'Message not found');

    // Delete for me: only my side stops seeing it. No window, because it changes nothing for the other
    // person, and the media stays for them.
    if (scope === 'me') {
      await db.query(
        'INSERT INTO chat_message_hides (message_id, user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING', [mid, uid]);
      return { ok: true, data: { deletedForMe: true } };
    }

    // Delete for everyone: the sender takes it back inside the window. The row stays as a tombstone and
    // the media bytes go with it, so nothing is left to fetch on either side.
    if (m.sender_id !== uid) return fail(reply, 403, 'not_allowed', 'Only the sender can delete a message for both sides');
    if (m.deleted_at) return { ok: true, data: { deletedForBoth: true } };
    const age = Date.now() - new Date(m.created_at).getTime();
    if (age > DELETE_FOR_BOTH_MINUTES * 60_000) return fail(reply, 403, 'too_late', 'Too late to delete it for both sides');
    await db.query(
      `UPDATE chat_messages SET text='', kind='deleted', gift=NULL, media=NULL, media_mime=NULL, media_size=NULL,
         deleted_at=now(), deleted_by=$2 WHERE id=$1`, [mid, uid]);
    return { ok: true, data: { deletedForBoth: true } };
  });

  /**
   * The calls between me and one friend, newest first: the call history inside the conversation.
   * A friend call carries its own start and end on the invite row now. Older rows predate that and
   * borrowed a match session, so the session join stays as the fallback for them.
   */
  app.get<{ Params: { withId: string } }>('/v1/chats/:withId/calls', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const rows = (await db.query(
      `SELECT ci.id, ci.caller_id, ci.status, ci.created_at,
              COALESCE(ci.started_at, s.started_at) AS started_at,
              COALESCE(ci.ended_at, s.ended_at) AS ended_at
         FROM call_invites ci
         LEFT JOIN LATERAL (
           SELECT started_at, ended_at FROM sessions
            WHERE ((participant_one_id=ci.caller_id AND participant_two_id=ci.callee_id)
                OR (participant_one_id=ci.callee_id AND participant_two_id=ci.caller_id))
              AND started_at >= ci.created_at
              AND started_at <= ci.created_at + interval '3 minutes'
            ORDER BY started_at LIMIT 1
         ) s ON true
        WHERE (ci.caller_id=$1 AND ci.callee_id=$2) OR (ci.caller_id=$2 AND ci.callee_id=$1)
        ORDER BY ci.created_at DESC LIMIT 100`,
      [uid, other])).rows;
    return {
      ok: true,
      data: {
        calls: rows.map((r: any) => {
          const status = r.started_at
            ? 'completed'
            : r.status === 'declined' ? 'declined'
            : r.status === 'cancelled' ? 'cancelled'
            : 'missed';
          const durationSeconds = r.started_at && r.ended_at
            ? Math.max(0, Math.round((new Date(r.ended_at).getTime() - new Date(r.started_at).getTime()) / 1000))
            : 0;
          return { id: r.id, mine: r.caller_id === uid, status, at: new Date(r.created_at).toISOString(), durationSeconds };
        }),
      },
    };
  });

  /** Every photo and video exchanged with one person, newest first: the shared media screen. */
  app.get<{ Params: { withId: string } }>('/v1/chats/:withId/media', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const rows = (await db.query(
      `SELECT id, sender_id, kind, media_mime, media_size, created_at FROM chat_messages m
       WHERE ((sender_id=$1 AND recipient_id=$2) OR (sender_id=$2 AND recipient_id=$1))
         AND kind IN ('image','video') AND deleted_at IS NULL AND media_size IS NOT NULL
         AND NOT EXISTS (SELECT 1 FROM chat_message_hides h WHERE h.message_id = m.id AND h.user_id=$1)
       ORDER BY id DESC LIMIT 200`,
      [uid, other])).rows;
    return {
      ok: true,
      data: {
        media: rows.map((r) => ({
          id: Number(r.id), mine: r.sender_id === uid, kind: r.kind,
          mime: r.media_mime, size: r.media_size, at: new Date(r.created_at).toISOString(),
          url: mediaUrl(secret, String(r.id)),
        })),
      },
    };
  });

  /** One generic notice per quiet window: the lock screen never carries the message itself. */
  async function noticeMessage(other: string, from: string) {
    await notify(db, other, 'message', 'رسالة جديدة', 'وصلتك رسالة جديدة من صديق. افتح التطبيق لتقرأها.',
      { dedupeKey: 'chat', windowMinutes: MESSAGE_NOTICE_MINUTES, data: { peerId: from } });
  }

  /**
   * A photo or a short video in the conversation. The body is the raw bytes and the caption rides in
   * x-caption, exactly like post photos. The real format is sniffed, never taken from the request.
   */
  app.post<{ Params: { withId: string } }>('/v1/chats/:withId/attachment', { bodyLimit: MAX_VIDEO + 64 * 1024 }, async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const gate = await chatGate(db, uid, other);
    if (gate === 'not_found') return fail(reply, 404, 'not_found', 'User not found');
    if (gate === 'blocked') return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    if (gate === 'not_friends') return fail(reply, 403, 'not_friends', 'Messaging is for friends only');
    const buf = req.body as Buffer;
    if (!Buffer.isBuffer(buf) || buf.length === 0) return fail(reply, 400, 'invalid_request', 'Media body required');
    const kind = sniff(buf);
    if (!kind) return fail(reply, 400, 'unsupported_media', 'Only JPEG, PNG, MP4 or WebM are accepted');
    if (buf.length > (kind.kind === 'image' ? MAX_IMAGE : MAX_VIDEO)) return fail(reply, 413, 'too_large', 'Media is too large');
    let caption = '';
    const h = req.headers['x-caption'];
    if (typeof h === 'string' && h) {
      try { caption = decodeURIComponent(h).slice(0, 500); } catch { return fail(reply, 400, 'invalid_request', 'Bad caption encoding'); }
    }
    // A phone photo carries GPS and device details; the pixels are what the friend asked for.
    const stored = kind.kind === 'image' ? stripImageMetadata(buf).buffer : buf;
    const id = (await db.query(
      `INSERT INTO chat_messages (sender_id, recipient_id, text, kind, media_mime, media_size, media)
       VALUES ($1,$2,$3,$4,$5,$6,$7) RETURNING id`,
      [uid, other, caption, kind.kind, kind.mime, stored.length, stored])).rows[0].id;
    await noticeMessage(other, uid);
    return { ok: true, data: { id: Number(id), kind: kind.kind } };
  });

  /** Media is served by a signed link (so the app can load it like an image) or to a participant. */
  app.get<{ Params: { id: string }; Querystring: { exp?: string; sig?: string } }>('/v1/chats/media/:id', async (req, reply) => {
    const id = req.params.id;
    if (!/^[0-9]+$/.test(id)) return fail(reply, 400, 'invalid_request', 'Invalid media');
    const exp = Number(req.query.exp ?? 0), sig = req.query.sig ?? '';
    let signed = false;
    if (sig && exp > 0) {
      if (exp * 1000 < Date.now()) return fail(reply, 403, 'expired', 'Media link expired');
      const want = Buffer.from(mediaSig(secret, id, exp)), got = Buffer.from(sig);
      signed = want.length === got.length && timingSafeEqual(want, got);
      if (!signed) return fail(reply, 403, 'bad_signature', 'Bad media signature');
    }
    if (!signed) {
      const uid = await requireUser(req, reply, db, secret); if (!uid) return;
      const part = (await db.query('SELECT 1 FROM chat_messages WHERE id=$1 AND (sender_id=$2 OR recipient_id=$2)', [Number(id), uid])).rows[0];
      if (!part) return fail(reply, 404, 'not_found', 'Media not found');
    }
    const r = (await db.query('SELECT media, media_mime FROM chat_messages WHERE id=$1', [Number(id)])).rows[0];
    if (!r || !r.media) return fail(reply, 404, 'not_found', 'Media not found');
    const body = Buffer.isBuffer(r.media) ? r.media : Buffer.from(r.media);
    return reply.header('Cache-Control', signed ? 'public, max-age=86400' : 'private, max-age=86400').type(r.media_mime || 'application/octet-stream').send(body);
  });

  /** A gift inside the conversation: the price comes off the balance, and the message says what was sent. */
  app.post<{ Params: { withId: string } }>('/v1/chats/:withId/gift', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.withId;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const b = z.object({ gift: z.string().min(1).max(8) }).strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'gift is required');
    const price = GIFT_PRICES[b.data.gift];
    if (price == null) return fail(reply, 400, 'unknown_gift', 'unknown gift');
    const gate = await chatGate(db, uid, other);
    if (gate === 'not_found') return fail(reply, 404, 'not_found', 'User not found');
    if (gate === 'blocked') return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    if (gate === 'not_friends') return fail(reply, 403, 'not_friends', 'Messaging is for friends only');
    const spent = (await db.query('UPDATE users SET coins = coins - $2 WHERE id=$1 AND coins >= $2 RETURNING coins', [uid, price])).rows[0];
    if (!spent) {
      const r = (await db.query('SELECT coins FROM users WHERE id=$1', [uid])).rows[0];
      return reply.status(402).send({ ok: false, error: { code: 'insufficient_coins', message: 'not enough coins', coins: r?.coins ?? 0, price } });
    }
    await db.query('INSERT INTO coin_ledger (user_id, delta, reason, meta) VALUES ($1,$2,$3,$4)',
      [uid, -price, 'gift', JSON.stringify({ gift: b.data.gift, to: other })]);
    const id = (await db.query(
      "INSERT INTO chat_messages (sender_id, recipient_id, text, kind, gift) VALUES ($1,$2,'',$3,$4) RETURNING id",
      [uid, other, 'gift', b.data.gift])).rows[0].id;
    await noticeMessage(other, uid);
    return { ok: true, data: { id: Number(id), coins: spent.coins, price } };
  });
}
