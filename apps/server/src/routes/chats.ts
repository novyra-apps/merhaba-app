import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { publicProfile } from './profile.js';
import { notify } from '../notify.js';
import { isOnline } from '../presence.js';

const UUID = /^[0-9a-f-]{36}$/i;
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
  return f ? 'ok' : 'not_friends';
}

export function chatRoutes(app: FastifyInstance, db: Db, secret: string) {
  // One row per friend who has at least one message with me: their profile, the last text and its time.
  app.get('/v1/chats', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const friends = (await db.query(
      `SELECT u.${PCOLS.replace(/, /g, ', u.')}, u.last_seen_at FROM friendships f JOIN users u
         ON u.id = CASE WHEN f.requester_id=$1 THEN f.addressee_id ELSE f.requester_id END
       WHERE f.status='accepted' AND (f.requester_id=$1 OR f.addressee_id=$1) AND u.account_status='active'`,
      [uid])).rows;
    const chats = (await Promise.all(friends.map(async (f) => {
      const m = (await db.query(
        `SELECT text, created_at FROM chat_messages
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
        with: publicProfile(f), last: m.text, at: new Date(m.created_at).toISOString(), unread,
        online: isOnline(f.id),                       // using the app within the last 90 seconds
        lastSeenAt: f.last_seen_at ? new Date(f.last_seen_at).toISOString() : null,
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
      `SELECT id, sender_id, text, created_at FROM chat_messages
       WHERE ((sender_id=$1 AND recipient_id=$2) OR (sender_id=$2 AND recipient_id=$1)) AND id > $3
       ORDER BY id ASC LIMIT 200`,
      [uid, other, after])).rows;
    // How far the other side has read, and whether they are in the app, in one query.
    const peer = (await db.query(
      `SELECT u.last_seen_at, COALESCE(r.last_read_id, 0) AS last_read_id
       FROM users u LEFT JOIN chat_reads r ON r.user_id = u.id AND r.peer_id = $1
       WHERE u.id = $2`, [uid, other])).rows[0];
    return {
      ok: true,
      data: {
        messages: rows.map((r) => ({ id: Number(r.id), mine: r.sender_id === uid, text: r.text, at: new Date(r.created_at).toISOString() })),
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
    const b = z.object({ text: z.string().trim().min(1).max(500) }).strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Message text must be 1-500 characters');
    const gate = await chatGate(db, uid, other);
    if (gate === 'not_found') return fail(reply, 404, 'not_found', 'User not found');
    if (gate === 'blocked') return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    if (gate === 'not_friends') return fail(reply, 403, 'not_friends', 'Messaging is for friends only');
    const id = (await db.query('INSERT INTO chat_messages (sender_id, recipient_id, text) VALUES ($1,$2,$3) RETURNING id', [uid, other, b.data.text])).rows[0].id;
    // Tell the recipient something arrived, at most once per quiet window so a burst is one notice.
    // The notice never carries the message text: the lock screen stays generic and the text stays in the chat.
    const recent = (await db.query(
      "SELECT 1 FROM notifications WHERE user_id=$1 AND notification_type='message' AND created_at > now() - interval '10 minutes'", [other])).rows[0];
    if (!recent) await notify(db, other, 'message', 'رسالة جديدة', 'وصلتك رسالة جديدة من صديق. افتح التطبيق لتقرأها.');
    return { ok: true, data: { id: Number(id) } };
  });
}
