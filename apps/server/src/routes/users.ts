import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { publicProfile } from './profile.js';

const UUID = /^[0-9a-f-]{36}$/i;

/**
 * Another person's profile as the viewer may see it: the public fields, their interests, how the
 * viewer relates to them, and how many posts they have. This is the page a name in a post, a chat,
 * a call or a match-history row opens.
 *
 * Two rules are deliberate:
 *  - Someone who blocked me is "not found", never "blocked": a block must not tell its target that
 *    it exists. Someone I blocked is returned with blockedByMe, so the page can offer "unblock".
 *  - The response carries no email, no birth date and no exact age, only what publicProfile allows.
 */
export function userRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.get<{ Params: { id: string } }>('/v1/users/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const id = req.params.id;
    if (!UUID.test(id)) return fail(reply, 400, 'invalid_request', 'Invalid user');

    const r = (await db.query(
      'SELECT id, display_name, bio, country, country_visible, language, gender, gender_visible, profile_image, birth_year, created_at, account_status FROM users WHERE id=$1',
      [id])).rows[0];
    if (!r || r.account_status === 'deleted') return fail(reply, 404, 'not_found', 'User not found');

    const blocks = (await db.query(
      'SELECT blocker_id FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)',
      [uid, id])).rows;
    const blockedByMe = blocks.some((b: any) => b.blocker_id === uid);
    if (blocks.length > 0 && !blockedByMe) return fail(reply, 404, 'not_found', 'User not found');

    const f = (await db.query(
      'SELECT requester_id, status FROM friendships WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1)',
      [uid, id])).rows[0];
    const friendStatus = id === uid ? 'self'
      : !f ? 'none'
      : f.status === 'accepted' ? 'friends'
      : f.requester_id === uid ? 'requested' : 'incoming';

    const prefs = (await db.query('SELECT interests FROM user_preferences WHERE user_id=$1', [id])).rows[0];
    // The number has to match the grid under it: same rule as /v1/users/:id/posts, or the page
    // says "3 posts" above "nothing to show". A blocked pair already got 404 above.
    const posts = (await db.query(
      "SELECT count(*)::int n FROM posts p JOIN users u ON u.id=p.user_id WHERE p.user_id=$1 AND NOT p.hidden AND u.account_status='active'", [id])).rows[0];

    return {
      ok: true,
      data: {
        user: publicProfile(r),
        interests: (prefs?.interests as string[] | undefined) ?? [],
        joinedAt: r.created_at,
        postsCount: posts?.n ?? 0,
        friendStatus,
        blockedByMe,
      },
    };
  });
}
