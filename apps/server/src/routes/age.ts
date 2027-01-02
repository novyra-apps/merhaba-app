import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';

/**
 * Google Play Age Signals, prepared but off. The store is the only authority on a user's age once the
 * app ships there, so its verdict is recorded next to the declaration the user made at signup.
 * Until the integration exists the flag stays off and this answers not_enabled: nothing here pretends
 * to have verified anybody.
 */
const body = z.object({
  status: z.enum(['verified', 'supervised', 'declared', 'unknown']),
  raw: z.unknown().optional(),
}).strict();

export function ageRoutes(app: FastifyInstance, db: Db, secret: string, enabled: boolean) {
  app.post('/v1/age/signals', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!enabled) return fail(reply, 404, 'not_enabled', 'Age signals are not enabled yet');
    const b = body.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'status is required');
    const ip = /^[0-9a-f.:]+$/i.test(req.ip ?? '') ? req.ip : null;
    await db.query('INSERT INTO age_signals (user_id, status, raw, ip_address) VALUES ($1,$2,$3::jsonb,$4)',
      [uid, b.data.status, JSON.stringify(b.data.raw ?? {}), ip]);
    if (b.data.status === 'verified') {
      await db.query("UPDATE users SET verification_status='age_verified', age_verified_via='play_age_signals', age_verified_at=now() WHERE id=$1", [uid]);
    }
    return { ok: true, data: { status: b.data.status } };
  });

  /** What the app should tell the user about their age state. */
  app.get('/v1/age/state', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const u = (await db.query('SELECT age_declared_18, age_declared_at, age_verified_via, age_verified_at, verification_status FROM users WHERE id=$1', [uid])).rows[0];
    if (!u) return fail(reply, 404, 'not_found', 'user not found');
    return { ok: true, data: {
      declared18: !!u.age_declared_18, declaredAt: u.age_declared_at ?? null,
      verifiedVia: u.age_verified_via ?? null, verifiedAt: u.age_verified_at ?? null,
      verificationStatus: u.verification_status, storeSignalsEnabled: enabled,
    } };
  });
}
