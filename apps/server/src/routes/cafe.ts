import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { requireUser } from '../http.js';
import { publicProfile } from './profile.js';

/** How many people the cafe shows, and how often the list turns over. */
export const CAFE_SIZE = 30;
export const CAFE_WINDOW_MINUTES = 30;

const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year, country_visible';

/**
 * The cafe: a fresh shelf of people to add, thirty at a time, turning over every half hour. The order
 * is a hash of the person and the window, so everybody looking in the same window sees the same
 * shelf, it does not reshuffle on every refresh, and the next window is a different one.
 */
export function cafeRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.get('/v1/cafe', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const window = Math.floor(Date.now() / (CAFE_WINDOW_MINUTES * 60_000));
    const nextRotationAt = new Date((window + 1) * CAFE_WINDOW_MINUTES * 60_000).toISOString();
    const rows = (await db.query(
      `SELECT ${PCOLS.split(', ').map((c) => 'u.' + c).join(', ')}
         FROM users u
        WHERE u.id <> $1
          AND u.account_status = 'active'
          AND NOT EXISTS (SELECT 1 FROM blocks b
                           WHERE (b.blocker_id = $1 AND b.blocked_user_id = u.id)
                              OR (b.blocker_id = u.id AND b.blocked_user_id = $1))
          AND NOT EXISTS (SELECT 1 FROM friendships f
                           WHERE f.status IN ('accepted','pending')
                             AND ((f.requester_id = $1 AND f.addressee_id = u.id)
                               OR (f.requester_id = u.id AND f.addressee_id = $1)))
          -- Anyone the user already talks to is not a stranger: an accepted coffee opens a conversation
          -- without a friendship row, so the shelf has to exclude that pair too. And a coffee already
          -- sent or waiting needs no second offer from the same shelf.
          AND NOT EXISTS (SELECT 1 FROM coffee_requests c
                           WHERE c.status IN ('pending','accepted')
                             AND ((c.from_id = $1 AND c.to_id = u.id)
                               OR (c.from_id = u.id AND c.to_id = $1)))
        ORDER BY md5(u.id::text || $2::text)
        LIMIT $3`, [uid, String(window), CAFE_SIZE])).rows;
    return { ok: true, data: { window, nextRotationAt, size: CAFE_SIZE, people: rows.map(publicProfile) } };
  });
}
