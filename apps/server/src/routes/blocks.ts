import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { allowAction } from '../ratelimit.js';

const UUID = /^[0-9a-f-]{36}$/i;

export function blockRoutes(app: FastifyInstance, db: Db, secret: string) {
  // Blocking is one-way to set, two-way in effect: neither side is ever matched with the other again.
  app.post<{ Params: { id: string } }>('/v1/blocks/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!allowAction(uid, 'block', 60)) return fail(reply, 429, 'rate_limited', 'Too many blocks. Try again later.');
    if (!UUID.test(req.params.id) || req.params.id === uid) return fail(reply, 400, 'invalid_request', 'Invalid user');
    const t = (await db.query('SELECT 1 FROM users WHERE id=$1', [req.params.id])).rows[0];
    if (!t) return fail(reply, 404, 'not_found', 'User not found');
    await db.query('INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING', [uid, req.params.id]);
    // Blocking unfriends and drops any pending request between the pair. The app says so before the
    // tap, and the response says it again so the screen can show what just happened instead of going
    // quiet. Unblocking does not put the friendship back: the pair simply has none.
    const had = (await db.query(
      'DELETE FROM friendships WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1) RETURNING status',
      [uid, req.params.id])).rows;
    return { ok: true, data: { friendshipEnded: had.some((r: any) => r.status === 'accepted') } };
  });
  app.delete<{ Params: { id: string } }>('/v1/blocks/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid user');
    await db.query('DELETE FROM blocks WHERE blocker_id=$1 AND blocked_user_id=$2', [uid, req.params.id]);
    return { ok: true, data: {} };
  });
  // The blocked list carries the name and photo, so the settings page can show people and not ids.
  app.get('/v1/blocks', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const rows = (await db.query(
      `SELECT b.blocked_user_id AS id, u.display_name, u.profile_image
         FROM blocks b JOIN users u ON u.id = b.blocked_user_id
        WHERE b.blocker_id=$1 ORDER BY b.created_at DESC`, [uid])).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, displayName: r.display_name ?? '', profileImage: r.profile_image ?? null })) };
  });
}
