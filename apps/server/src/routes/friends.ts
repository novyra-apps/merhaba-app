import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { allowAction } from '../ratelimit.js';
import { notify } from '../notify.js';
import { publicProfile } from './profile.js';

const UUID = /^[0-9a-f-]{36}$/i;
const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';

/** Either-direction row between two users, if one exists. */
async function between(db: Db, a: string, b: string) {
  return (await db.query(
    'SELECT id, requester_id, addressee_id, status FROM friendships WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1)',
    [a, b])).rows[0];
}

export function friendRoutes(app: FastifyInstance, db: Db, secret: string) {
  // Send a friend request. If the other side already asked us, this accepts it instead (mutual interest = friends).
  app.post<{ Params: { id: string } }>('/v1/friends/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    // Friend requests are the cheapest way to pester someone, so they carry their own ceiling.
    if (!allowAction(uid, 'friend_request', 40)) return fail(reply, 429, 'rate_limited', 'Too many friend requests. Try again later.');
    const other = req.params.id;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const t = (await db.query(`SELECT ${PCOLS}, friend_request_policy FROM users WHERE id=$1 AND account_status='active'`, [other])).rows[0];
    if (!t) return fail(reply, 404, 'not_found', 'User not found');
    // Their privacy choice decides who may knock. A request that already exists is still answered
    // below, so turning requests off never strands a pending request between the two.
    const policy = t.friend_request_policy ?? 'everyone';
    if (policy === 'nobody') return fail(reply, 403, 'requests_closed', 'This account does not accept friend requests');
    if (policy === 'friends_of_friends') {
      const mutual = (await db.query(
        `SELECT 1 FROM friendships a
           JOIN friendships b ON b.status='accepted'
            AND ((b.requester_id=$1 OR b.addressee_id=$1))
            AND ((b.requester_id <> $1 AND b.requester_id <> $2) OR (b.addressee_id <> $1 AND b.addressee_id <> $2))
            AND ((b.requester_id=$2 AND b.addressee_id <> $1) OR (b.addressee_id=$2 AND b.requester_id <> $1))
          WHERE a.status='accepted' AND a.requester_id=$1 AND a.addressee_id <> $2
          LIMIT 1`, [uid, other])).rows[0];
      // A simpler, exact check: is anybody a friend of both?
      const both = (await db.query(
        `SELECT 1 FROM (
           SELECT CASE WHEN requester_id=$1 THEN addressee_id ELSE requester_id END AS friend FROM friendships
            WHERE status='accepted' AND ($1 IN (requester_id, addressee_id))
         ) mine
         JOIN (
           SELECT CASE WHEN requester_id=$2 THEN addressee_id ELSE requester_id END AS friend FROM friendships
            WHERE status='accepted' AND ($2 IN (requester_id, addressee_id))
         ) theirs ON theirs.friend = mine.friend
         LIMIT 1`, [uid, other])).rows[0];
      if (!mutual && !both) return fail(reply, 403, 'requests_friends_only', 'This account only accepts requests from friends of friends');
    }
    const blocked = (await db.query('SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)', [uid, other])).rows[0];
    if (blocked) return fail(reply, 403, 'blocked', 'Friend request not allowed');
    const existing = await between(db, uid, other);
    if (existing) {
      if (existing.status === 'accepted') return { ok: true, data: { status: 'friends' } };
      if (existing.addressee_id === uid) {
        // They asked first; our request is our acceptance.
        await db.query("UPDATE friendships SET status='accepted', responded_at=now() WHERE id=$1", [existing.id]);
        const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
        await notify(db, existing.requester_id, 'friend_accepted', 'قبلوا صداقتك', `${me.display_name} قبل طلب الصداقة.`, { data: { peerId: me.id } });
        return { ok: true, data: { status: 'accepted' } };
      }
      return { ok: true, data: { status: 'requested' } };    // our own pending request, idempotent
    }
    try {
      await db.query('INSERT INTO friendships (requester_id, addressee_id, status) VALUES ($1,$2,$3)', [uid, other, 'pending']);
    } catch (e: any) {
      if (e?.code === '23505') return { ok: true, data: { status: 'requested' } };   // raced with the reverse request
      throw e;
    }
    const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
    await notify(db, other, 'friend_request', 'طلب صداقة', `${me.display_name} أرسل لك طلب صداقة.`, { data: { peerId: me.id } });
    return { ok: true, data: { status: 'requested' } };
  });

  // Accept a request addressed to me.
  app.post<{ Params: { id: string } }>('/v1/friends/:id/accept', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.id;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const row = (await db.query("SELECT id FROM friendships WHERE requester_id=$1 AND addressee_id=$2 AND status='pending'", [other, uid])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'No pending request from this user');
    await db.query("UPDATE friendships SET status='accepted', responded_at=now() WHERE id=$1", [row.id]);
    const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
    await notify(db, other, 'friend_accepted', 'قبلوا صداقتك', `${me.display_name} قبل طلب الصداقة.`, { data: { peerId: me.id } });
    return { ok: true, data: { status: 'accepted' } };
  });

  /** The person who was asked says no. Same effect as the delete, but it is its own action so the app can label it. */
  app.post<{ Params: { id: string } }>('/v1/friends/:id/decline', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.id;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const row = (await db.query("SELECT id FROM friendships WHERE requester_id=$1 AND addressee_id=$2 AND status='pending'", [other, uid])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'No pending request from this user');
    await db.query("UPDATE friendships SET status='declined', responded_at=now() WHERE id=$1", [row.id]);
    return { ok: true, data: { status: 'declined' } };
  });

  // One delete covers decline (incoming pending), cancel (outgoing pending) and unfriend (accepted).
  app.delete<{ Params: { id: string } }>('/v1/friends/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.id;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    await db.query('DELETE FROM friendships WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1)', [uid, other]);
    return { ok: true, data: {} };
  });

  app.get('/v1/friends', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const q = (where: string) => db.query(
      `SELECT u.${PCOLS.replace(/, /g, ', u.')} FROM friendships f JOIN users u ON u.id = CASE WHEN f.requester_id=$1 THEN f.addressee_id ELSE f.requester_id END WHERE ${where}`,
      [uid]).then((r) => r.rows.map(publicProfile));
    const [friends, incoming, outgoing] = await Promise.all([
      q("f.status='accepted' AND (f.requester_id=$1 OR f.addressee_id=$1)"),
      q("f.status='pending' AND f.addressee_id=$1"),
      q("f.status='pending' AND f.requester_id=$1"),
    ]);
    return { ok: true, data: { friends, incoming, outgoing } };
  });
}
