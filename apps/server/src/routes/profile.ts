import { DELETION_GRACE_DAYS } from '../accountDeletion.js';
import { moderationEvents } from '../moderation.js';
import { blockIfUnsafe } from '../contentFilter.js';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { stripImageMetadata } from '../mediaSanitize.js';
import { allowAction } from '../ratelimit.js';

const cc = z.string().regex(/^[A-Za-z]{2}$/).transform((s) => s.toUpperCase());
/** Older Android builds formatted dates with the phone locale, producing Arabic-Indic digits. Normalize to ASCII before validating. */
const asciiDigits = (s: string) => s.replace(/[٠-٩]/g, (c) => String(c.charCodeAt(0) - 0x660)).replace(/[۰-۹]/g, (c) => String(c.charCodeAt(0) - 0x6f0));
const patch = z.object({
  displayName: z.string().trim().min(1).max(40),
  bio: z.string().max(280).nullable(),
  country: cc.nullable(),
  language: z.string().regex(/^[a-z]{2,3}(-[A-Za-z]{2,4})?$/).nullable(),
  gender: z.enum(['male', 'female', 'other']).nullable(),
  genderVisible: z.boolean(),
  birthYear: z.number().int(),
  birthDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  profileImage: z.string().max(500).refine((u) => {
    if (/^\/v1\/users\/[0-9a-f-]{36}\/photo\?v=\d+$/.test(u)) return true;      // a photo stored here
    try { const h = new URL(u); return h.protocol === 'https:' && /(^|\.)googleusercontent\.com$/.test(h.hostname); } catch { return false; }
  }, 'Only a Google profile photo URL or a stored avatar is accepted').nullable(),
}).partial().strict();
const prefs = z.object({
  preferredCountry: cc.nullable(),
  preferredLanguage: z.string().max(10).nullable(),
  preferredGender: z.enum(['any', 'male', 'female']),
  interests: z.array(z.string().trim().min(1).max(30)).max(10),
}).partial().strict();

const COLS = 'id, display_name, bio, country, language, gender, gender_visible, birth_year, birth_date, profile_image, profile_image_version, verification_status, created_at, coins, last_coin_claim';
/** An avatar uploaded here is capped and stripped like every other image; the pixels are never re-encoded. */
const MAX_AVATAR = 2_000_000;
const mine = (r: any) => ({ id: r.id, displayName: r.display_name, bio: r.bio, country: r.country, language: r.language, gender: r.gender, genderVisible: r.gender_visible, birthYear: r.birth_year, birthDate: r.birth_date ? new Date(r.birth_date).toISOString().slice(0, 10) : null, profileImage: r.profile_image, verificationStatus: r.verification_status, createdAt: r.created_at, coins: r.coins ?? 50, lastCoinClaim: r.last_coin_claim ?? null });
/** What another user may see: gender only when its owner made it visible. No birth year, email or exact age. */
export const publicProfile = (r: any) => {
  // Age comes from the stored birth year, never from a default: a missing year means "unknown", not 0.
  const by = r.birth_year ?? null;
  const age = by ? Math.max(0, new Date().getUTCFullYear() - Number(by)) : null;
  // Country is a privacy switch: hidden means hidden for everyone, the viewer included.
  return { id: r.id, displayName: r.display_name, bio: r.bio, country: r.country_visible === false ? null : r.country, language: r.language, gender: r.gender_visible ? r.gender : null, profileImage: r.profile_image, age };
};

export function profileRoutes(app: FastifyInstance, db: Db, secret: string) {
  /**
   * A photo the person uploaded themselves. Stored here, not on a third-party host, and identified by
   * a version so a new upload replaces the old one at every cache without a signed link.
   */
  app.post('/v1/me/photo', { bodyLimit: MAX_AVATAR + 32 * 1024 }, async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const buf = req.body as Buffer;
    if (!Buffer.isBuffer(buf) || buf.length === 0) return fail(reply, 400, 'invalid_request', 'Image body required');
    if (buf.length > MAX_AVATAR) return fail(reply, 413, 'too_large', 'Photo is too large');
    const mime = buf[0] === 0xff && buf[1] === 0xd8 ? 'image/jpeg' : (buf[0] === 0x89 && buf[1] === 0x50 ? 'image/png' : null);
    if (!mime) return fail(reply, 400, 'unsupported_image', 'Only JPEG or PNG photos are accepted');
    const stored = stripImageMetadata(buf).buffer;
    const row = (await db.query(
      `UPDATE users SET profile_image_data=$2, profile_image_mime=$3, profile_image_version=profile_image_version+1, updated_at=now()
       WHERE id=$1 RETURNING profile_image_version`, [uid, stored, mime])).rows[0];
    const path = '/v1/users/' + uid + '/photo?v=' + row.profile_image_version;
    await db.query('UPDATE users SET profile_image=$2 WHERE id=$1', [uid, path]);
    return { ok: true, data: { profileImage: path } };
  });

  /** The stored photo itself. Public like a name: the id is unguessable and the version busts caches. */
  app.get<{ Params: { id: string } }>('/v1/users/:id/photo', async (req, reply) => {
    if (!/^[0-9a-f-]{36}$/i.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const r = (await db.query("SELECT profile_image_data, profile_image_mime FROM users WHERE id=$1 AND account_status='active'", [req.params.id])).rows[0];
    if (!r?.profile_image_data) return fail(reply, 404, 'no_photo', 'No photo');
    const body = Buffer.isBuffer(r.profile_image_data) ? r.profile_image_data : Buffer.from(r.profile_image_data);
    return reply.header('Cache-Control', 'public, max-age=86400').type(r.profile_image_mime || 'image/jpeg').send(body);
  });

  app.get('/v1/me', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const r = (await db.query(`SELECT ${COLS} FROM users WHERE id=$1`, [uid])).rows[0];
    const p = (await db.query('SELECT preferred_country, preferred_language, preferred_gender, interests FROM user_preferences WHERE user_id=$1', [uid])).rows[0];
    return { ok: true, data: { ...mine(r), preferences: p ? { preferredCountry: p.preferred_country, preferredLanguage: p.preferred_language, preferredGender: p.preferred_gender, interests: p.interests } : null } };
  });

  app.patch('/v1/me', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const body = req.body as Record<string, unknown>;
    if (body && typeof body.birthDate === 'string') body.birthDate = asciiDigits(body.birthDate);
    const b = patch.safeParse(body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const d = b.data;
    if (d.birthYear !== undefined && (d.birthYear > new Date().getUTCFullYear() - 18 || d.birthYear < 1900)) return fail(reply, 400, 'under_age', 'Birth year must make you 18 or older');
    if (d.displayName !== undefined && await blockIfUnsafe(db, req, reply, uid, d.displayName, 'name')) return;
    if (d.bio !== undefined && d.bio !== null && await blockIfUnsafe(db, req, reply, uid, d.bio, 'bio')) return;
    // Who somebody is, is set once: birth date, gender, country and language are frozen after the first
    // save. Re-sending the same value is allowed, so a later save of other fields never breaks.
    {
      const cur = (await db.query('SELECT birth_date, birth_year, gender, country, language FROM users WHERE id=$1', [uid])).rows[0];
      const storedDate = cur?.birth_date ? new Date(cur.birth_date).toISOString().slice(0, 10) : null;
      const same = (a: any, b: any) => a != null && b != null && String(a).toLowerCase() === String(b).toLowerCase();
      if (storedDate && d.birthDate !== undefined && d.birthDate !== storedDate) return fail(reply, 400, 'birth_date_locked', 'Birth date cannot be changed');
      if (storedDate && d.birthYear !== undefined && cur.birth_year != null && Number(cur.birth_year) !== d.birthYear) return fail(reply, 400, 'birth_date_locked', 'Birth year cannot be changed');
      if (cur?.gender != null && d.gender !== undefined && !same(cur.gender, d.gender)) return fail(reply, 400, 'gender_locked', 'Gender cannot be changed');
      if (cur?.country != null && d.country !== undefined && !same(cur.country, d.country)) return fail(reply, 400, 'country_locked', 'Country cannot be changed');
      if (cur?.language != null && d.language !== undefined && !same(cur.language, d.language)) return fail(reply, 400, 'language_locked', 'Language cannot be changed');
    }
    if (d.birthDate !== undefined) {
      const bd = new Date(d.birthDate + 'T00:00:00Z');
      const age = (Date.now() - bd.getTime()) / (365.25 * 24 * 3600 * 1000);
      if (Number.isNaN(bd.getTime()) || age < 18 || age > 120) return fail(reply, 400, 'under_age', 'You must be 18 or older');
    }
    const map: Record<string, string> = { displayName: 'display_name', bio: 'bio', country: 'country', language: 'language', gender: 'gender', genderVisible: 'gender_visible', birthYear: 'birth_year', birthDate: 'birth_date', profileImage: 'profile_image' };
    const sets: string[] = []; const vals: unknown[] = [];
    for (const [k, col] of Object.entries(map)) if ((d as any)[k] !== undefined) { vals.push((d as any)[k]); sets.push(`${col}=$${vals.length}`); }
    if (!sets.length) return fail(reply, 400, 'invalid_request', 'Nothing to update');
    vals.push(uid);
    const r = (await db.query(`UPDATE users SET ${sets.join(', ')}, updated_at=now() WHERE id=$${vals.length} RETURNING ${COLS}`, vals)).rows[0];
    return { ok: true, data: mine(r) };
  });

  app.put('/v1/me/preferences', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = prefs.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const d = b.data;
    // Interests are set once with the profile, like the other identity fields.
    if (d.interests !== undefined) {
      const cur = (await db.query('SELECT interests FROM user_preferences WHERE user_id=$1', [uid])).rows[0];
      const stored = (cur?.interests ?? []) as string[];
      if (stored.length > 0 && stored.slice().sort().join('|') !== d.interests.slice().sort().join('|')) return fail(reply, 400, 'interests_locked', 'Interests cannot be changed');
    }
    await db.query(
      `INSERT INTO user_preferences (user_id, preferred_country, preferred_language, preferred_gender, interests)
       VALUES ($1,$2::char(2),$3::text,COALESCE($4::text,'any'),COALESCE($5::text[],'{}'::text[]))
       ON CONFLICT (user_id) DO UPDATE SET
         preferred_country = CASE WHEN $6::boolean THEN $2::char(2) ELSE user_preferences.preferred_country END,
         preferred_language = CASE WHEN $7::boolean THEN $3::text ELSE user_preferences.preferred_language END,
         preferred_gender = COALESCE($4::text, user_preferences.preferred_gender),
         interests = COALESCE($5::text[], user_preferences.interests)`,
      [uid, d.preferredCountry ?? null, d.preferredLanguage ?? null, d.preferredGender ?? null, d.interests ?? null, d.preferredCountry !== undefined, d.preferredLanguage !== undefined]);
    return { ok: true, data: {} };
  });

  // Delete account: the account stops working at once (sessions end, tokens revoked, hidden from matching) but the data is kept
  // for DELETION_GRACE_DAYS. Signing in with Google again inside that time restores it. After that it is purged.
  // Privacy: who may send a friend request, and whether last-seen and country are shown.
  const privacy = z.object({
    friendRequestPolicy: z.enum(['everyone', 'friends_of_friends', 'nobody']).optional(),
    lastSeenVisible: z.boolean().optional(),
    countryVisible: z.boolean().optional(),
  }).strict();
  app.get('/v1/me/privacy', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const r = (await db.query('SELECT friend_request_policy, last_seen_visible, country_visible FROM users WHERE id=$1', [uid])).rows[0];
    return { ok: true, data: {
      friendRequestPolicy: r?.friend_request_policy ?? 'everyone',
      lastSeenVisible: r?.last_seen_visible ?? true,
      countryVisible: r?.country_visible ?? true,
    } };
  });

  app.put('/v1/me/privacy', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!allowAction(uid, 'privacy', 60)) return fail(reply, 429, 'rate_limited', 'Too many changes. Try again later.');
    const b = privacy.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const d = b.data;
    if (d.friendRequestPolicy !== undefined) await db.query('UPDATE users SET friend_request_policy=$2, updated_at=now() WHERE id=$1', [uid, d.friendRequestPolicy]);
    if (d.lastSeenVisible !== undefined) await db.query('UPDATE users SET last_seen_visible=$2, updated_at=now() WHERE id=$1', [uid, d.lastSeenVisible]);
    if (d.countryVisible !== undefined) await db.query('UPDATE users SET country_visible=$2, updated_at=now() WHERE id=$1', [uid, d.countryVisible]);
    const r = (await db.query('SELECT friend_request_policy, last_seen_visible, country_visible FROM users WHERE id=$1', [uid])).rows[0];
    return { ok: true, data: {
      friendRequestPolicy: r?.friend_request_policy ?? 'everyone',
      lastSeenVisible: r?.last_seen_visible ?? true,
      countryVisible: r?.country_visible ?? true,
    } };
  });

  app.delete('/v1/me', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    await db.query("UPDATE sessions SET status='ended', ended_at=now(), termination_reason='account_deleted' WHERE status IN ('connecting','active') AND $1 IN (participant_one_id, participant_two_id)", [uid]);
    await db.query("UPDATE users SET account_status='pending_deletion', deletion_requested_at=now(), updated_at=now() WHERE id=$1", [uid]);
    await db.query('UPDATE refresh_tokens SET revoked_at=now() WHERE user_id=$1 AND revoked_at IS NULL', [uid]);
    await db.query('DELETE FROM matching_queue WHERE user_id=$1', [uid]);
    await db.query('DELETE FROM device_tokens WHERE user_id=$1', [uid]);       // no push to a phone that signed out
    moderationEvents.emit('suspended', uid);      // closes the live socket and ends the call for the peer
    return { ok: true, data: { graceDays: DELETION_GRACE_DAYS } };
  });
}
