import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { randomUUID } from 'node:crypto';
import type { Db } from '../db.js';
import type { GoogleVerifier } from '../google.js';
import { ACCESS_TTL_SECONDS, REFRESH_TTL_MS, hashToken, newRefreshToken, signAccess } from '../tokens.js';
import { fail } from '../http.js';
import { DELETION_GRACE_DAYS, purgeUser } from '../accountDeletion.js';
import { refreshSuspension } from '../moderation.js';

const googleBody = z.object({ idToken: z.string().min(1), age18: z.boolean().optional() });
const refreshBody = z.object({ refreshToken: z.string().min(10) });

/** The address a declaration came from, or null when it is not a plain address (proxies, tests). */
const clientIp = (req: { ip?: string }): string | null => (/^[0-9a-f.:]+$/i.test(req.ip ?? '') ? (req.ip as string) : null);

async function issue(db: Db, secret: string, userId: string, familyId: string) {
  const refresh = newRefreshToken();
  await db.query('INSERT INTO refresh_tokens (user_id, token_hash, family_id, expires_at) VALUES ($1,$2,$3,$4)',
    [userId, hashToken(refresh), familyId, new Date(Date.now() + REFRESH_TTL_MS).toISOString()]);
  return { accessToken: await signAccess(secret, userId), refreshToken: refresh, expiresIn: ACCESS_TTL_SECONDS };
}

export function authRoutes(app: FastifyInstance, db: Db, google: GoogleVerifier, secret: string) {
  // Google-only sign-in. A new account is created only with the 18+ declaration.
  app.post('/v1/auth/google', async (req, reply) => {
    const body = googleBody.safeParse(req.body);
    if (!body.success) return fail(reply, 400, 'invalid_request', 'idToken is required');
    const id = await google(body.data.idToken);
    if (!id) return fail(reply, 401, 'invalid_token', 'Google token rejected');
    let u = (await db.query("SELECT id, account_status FROM users WHERE auth_provider='google' AND provider_subject=$1", [id.sub])).rows[0];
    let isNew = false, restored = false;
    // Deleted inside the grace period: signing in again brings the account back. Past it, the data is purged and this is a new account.
    if (u?.account_status === 'pending_deletion') {
      const at = (await db.query('SELECT deletion_requested_at at FROM users WHERE id=$1', [u.id])).rows[0]?.at;
      if (at && Date.now() - new Date(at).getTime() < DELETION_GRACE_DAYS * 86400_000) {
        await db.query("UPDATE users SET account_status='active', deletion_requested_at=NULL, updated_at=now() WHERE id=$1", [u.id]);
        u.account_status = 'active'; restored = true;
      } else { await purgeUser(db, u.id); u = undefined; }
    }
    if (!u) {
      if (body.data.age18 !== true) return fail(reply, 403, 'age_declaration_required', 'You must declare you are 18 or older');
      const name = (id.name ?? id.email?.split('@')[0] ?? 'User').slice(0, 40) || 'User';
      u = (await db.query(
        "INSERT INTO users (auth_provider, provider_subject, email, display_name, profile_image, age_declared_18, verification_status) VALUES ('google',$1,$2,$3,$4,true,$5) RETURNING id, account_status",
        [id.sub, id.email, name, id.picture, id.emailVerified ? 'email_verified' : 'unverified'])).rows[0];
      await db.query('INSERT INTO user_preferences (user_id) VALUES ($1)', [u.id]);
      // The declaration is evidence: when it was made, from where, and what it said.
      await db.query('UPDATE users SET age_declared_at=now(), age_declared_ip=$2 WHERE id=$1', [u.id, clientIp(req)]);
      await db.query("INSERT INTO age_signals (user_id, status, raw, ip_address) VALUES ($1,'declared',$2::jsonb,$3)",
        [u.id, JSON.stringify({ source: 'signup', age18: true }), clientIp(req)]);
      isNew = true;
    }
    u.account_status = (await refreshSuspension(db, u.id)) ?? u.account_status;
    if (u.account_status !== 'active') {
      // No session. A suspended or banned user gets one short access token that only works on the appeal endpoints.
      const code = 'account_' + u.account_status;
      if (u.account_status === 'suspended' || u.account_status === 'banned') return reply.code(403).send({ ok: false, error: { code, message: 'Account is not active' }, appealToken: await signAccess(secret, u.id) });
      return fail(reply, 403, code, 'Account is not active');
    }
    await db.query('UPDATE users SET last_seen_at = now() WHERE id = $1', [u.id]);
    return { ok: true, data: { ...(await issue(db, secret, u.id, randomUUID())), isNewUser: isNew, restored } };
  });

  // Rotating refresh tokens. Reusing a rotated token revokes the whole family.
  app.post('/v1/auth/refresh', async (req, reply) => {
    const body = refreshBody.safeParse(req.body);
    if (!body.success) return fail(reply, 400, 'invalid_request', 'refreshToken is required');
    const row = (await db.query('SELECT id, user_id, family_id, expires_at, revoked_at FROM refresh_tokens WHERE token_hash=$1', [hashToken(body.data.refreshToken)])).rows[0];
    if (!row) return fail(reply, 401, 'invalid_token', 'Unknown refresh token');
    if (row.revoked_at) {
      await db.query('UPDATE refresh_tokens SET revoked_at = now() WHERE family_id=$1 AND revoked_at IS NULL', [row.family_id]);
      return fail(reply, 401, 'token_reused', 'Refresh token already used; sign in again');
    }
    if (new Date(row.expires_at).getTime() < Date.now()) return fail(reply, 401, 'token_expired', 'Refresh token expired');
    const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [row.user_id])).rows[0];
    if (!u || u.account_status !== 'active') return fail(reply, 403, 'account_inactive', 'Account is not active');
    await db.query('UPDATE refresh_tokens SET revoked_at = now() WHERE id=$1', [row.id]);
    return { ok: true, data: await issue(db, secret, row.user_id, row.family_id) };
  });

  app.post('/v1/auth/logout', async (req, reply) => {
    const body = refreshBody.safeParse(req.body);
    if (!body.success) return fail(reply, 400, 'invalid_request', 'refreshToken is required');
    const row = (await db.query('SELECT family_id FROM refresh_tokens WHERE token_hash=$1', [hashToken(body.data.refreshToken)])).rows[0];
    if (row) await db.query('UPDATE refresh_tokens SET revoked_at = now() WHERE family_id=$1 AND revoked_at IS NULL', [row.family_id]);
    return { ok: true, data: {} };
  });
}
