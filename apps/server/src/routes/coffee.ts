import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { notify } from '../notify.js';
import { allowAction } from '../ratelimit.js';
import { publicProfile } from './profile.js';
import { emitToUser } from '../calls.js';

const UUID = /^[0-9a-f-]{36}$/i;
const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';

/**
 * A coffee is a message request. One person offers, the other accepts or declines, and an accepted
 * coffee is what lets the two of them open a conversation — without becoming friends.
 */
export function coffeeRoutes(app: FastifyInstance, db: Db, secret: string) {
  /** Offer a coffee. Answering twice with the same pending offer is the same offer, not a second one. */
  app.post<{ Params: { id: string } }>('/v1/coffee/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const other = req.params.id;
    if (!UUID.test(other) || other === uid) return fail(reply, 400, 'invalid_request', 'Invalid person');
    if (!allowAction(uid, 'coffee', 60)) return fail(reply, 429, 'rate_limited', 'Too many coffees for now');
    const u = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1 AND account_status='active'`, [other])).rows[0];
    if (!u) return fail(reply, 404, 'not_found', 'User not found');
    const blocked = (await db.query(
      'SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)',
      [uid, other])).rows[0];
    if (blocked) return fail(reply, 403, 'blocked', 'Not allowed');
    const existing = (await db.query(
      `SELECT id, status, from_id FROM coffee_requests
        WHERE ((from_id=$1 AND to_id=$2) OR (from_id=$2 AND to_id=$1))
        ORDER BY created_at DESC LIMIT 1`, [uid, other])).rows[0];
    if (existing?.status === 'accepted') return { ok: true, data: { id: existing.id, status: 'accepted' } };
    if (existing?.status === 'pending') {
      // If they offered first, this offer is the answer: a coffee back is a yes.
      if (existing.from_id !== uid) {
        const done = (await db.query(
          "UPDATE coffee_requests SET status='accepted', responded_at=now() WHERE id=$1 AND status='pending' RETURNING id", [existing.id])).rows[0];
        if (done) {
          await notify(db, String(existing.from_id), 'coffee_accepted', 'قُبلت قهوتك', 'قُبلت قهوتك. يمكنكما التحدث الآن.', { data: { peerId: uid } });
          emitToUser(String(existing.from_id), { type: 'coffee_accepted', peerId: uid });
          return { ok: true, data: { id: done.id, status: 'accepted' } };
        }
      }
      return { ok: true, data: { id: existing.id, status: 'pending' } };
    }
    const row = (await db.query(
      'INSERT INTO coffee_requests (from_id, to_id) VALUES ($1,$2) RETURNING id, status, created_at', [uid, other])).rows[0];
    const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
    await notify(db, other, 'coffee_received', 'قهوة واردة', `${me?.display_name ?? 'شخص'} أرسل لك قهوة. اقبلها لتتمكنا من التحدث.`, { data: { peerId: uid } });
    emitToUser(other, { type: 'coffee_received', peerId: uid });
    return { ok: true, data: { id: row.id, status: 'pending', peer: publicProfile(u) } };
  });

  /** My coffees both ways: who offered me one, and which of mine is still waiting. */
  app.get('/v1/coffee', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const q = (dir: 'in' | 'out') => db.query(
      `SELECT c.id AS coffee_id, c.status, c.created_at, u.${PCOLS.replace(/, /g, ', u.')}
         FROM coffee_requests c JOIN users u ON u.id = ${dir === 'in' ? 'c.from_id' : 'c.to_id'}
        WHERE ${dir === 'in' ? 'c.to_id' : 'c.from_id'} = $1
          AND c.status = ${dir === 'in' ? "'pending'" : "'pending' OR c.status = 'accepted'"}
        ORDER BY c.created_at DESC LIMIT 50`, [uid]).then((r) => r.rows.map((x: any) => ({
          id: x.coffee_id, status: x.status, at: new Date(x.created_at).toISOString(), peer: publicProfile(x),
        })));
    const [incoming, outgoing] = await Promise.all([q('in'), q('out')]);
    return { ok: true, data: { incoming, outgoing } };
  });

  /** Accept: from here the two of them can talk, and the offerer is told. */
  app.post<{ Params: { id: string } }>('/v1/coffee/:id/accept', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid coffee');
    const row = (await db.query(
      "UPDATE coffee_requests SET status='accepted', responded_at=now() WHERE id=$1 AND to_id=$2 AND status='pending' RETURNING from_id",
      [req.params.id, uid])).rows[0];
    if (!row) return fail(reply, 409, 'coffee_not_pending', 'That coffee is not waiting for an answer');
    await notify(db, String(row.from_id), 'coffee_accepted', 'قُبلت قهوتك', 'قُبلت قهوتك. يمكنكما التحدث الآن.', { data: { peerId: uid } });
    emitToUser(String(row.from_id), { type: 'coffee_accepted', peerId: uid });
    return { ok: true, data: { id: req.params.id, status: 'accepted' } };
  });

  /** Decline. Quiet: the offerer is not told, and no conversation opens. */
  app.post<{ Params: { id: string } }>('/v1/coffee/:id/decline', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid coffee');
    const row = (await db.query(
      "UPDATE coffee_requests SET status='declined', responded_at=now() WHERE id=$1 AND to_id=$2 AND status='pending' RETURNING id",
      [req.params.id, uid])).rows[0];
    if (!row) return fail(reply, 409, 'coffee_not_pending', 'That coffee is not waiting for an answer');
    return { ok: true, data: { id: req.params.id, status: 'declined' } };
  });
}
