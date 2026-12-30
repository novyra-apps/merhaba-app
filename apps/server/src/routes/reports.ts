import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { randomBytes } from 'node:crypto';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { REPORT_RULES, evaluateAutoSuspend, priorityFor } from '../moderation.js';

const CATEGORIES = ['inappropriate', 'sexual', 'nudity', 'harassment', 'bullying', 'threats', 'hate', 'spam', 'fake_identity', 'underage', 'scam', 'other'] as const;
const reportBody = z.object({
  sessionId: z.string().uuid().optional(),
  targetUserId: z.string().uuid().optional(),
  category: z.enum(CATEGORIES),
  description: z.string().max(2000).optional(),
}).strict().refine((b) => Boolean(b.sessionId) !== Boolean(b.targetUserId), { message: 'exactly one of sessionId or targetUserId' });
const appealBody = z.object({ sanctionId: z.string().uuid(), reason: z.string().trim().min(1).max(2000) }).strict();
const ref = () => 'R-' + randomBytes(5).toString('hex').toUpperCase();

export function reportRoutes(app: FastifyInstance, db: Db, secret: string) {
  // Report the other person in a session you were in. Never reveals who else reported.
  app.post('/v1/reports', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = reportBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    // A report is about a person. It may come from a call session, or from their profile / a post,
    // where there is no session to point at: the scope column says which, and dedupes per scope.
    let target: string;
    let scope: 'session' | 'user';
    let sessionId: string | null = null;
    if (b.data.sessionId) {
      const s = (await db.query('SELECT participant_one_id p1, participant_two_id p2 FROM sessions WHERE id=$1', [b.data.sessionId])).rows[0];
      if (!s || (s.p1 !== uid && s.p2 !== uid)) return fail(reply, 404, 'not_found', 'Session not found');
      target = s.p1 === uid ? s.p2 : s.p1;
      scope = 'session'; sessionId = b.data.sessionId;
    } else {
      target = b.data.targetUserId!;
      if (target === uid) return fail(reply, 400, 'invalid_request', 'You cannot report yourself');
      const t = (await db.query("SELECT 1 FROM users WHERE id=$1 AND account_status<>'deleted'", [target])).rows[0];
      if (!t) return fail(reply, 404, 'not_found', 'User not found');
      // Someone who blocked me is not reportable through their profile: that would confirm the block.
      const hid = (await db.query('SELECT 1 FROM blocks WHERE blocker_id=$1 AND blocked_user_id=$2', [target, uid])).rows[0];
      if (hid) return fail(reply, 404, 'not_found', 'User not found');
      scope = 'user';
    }
    const recent = (await db.query("SELECT count(*)::int n FROM reports WHERE reporter_id=$1 AND created_at > now() - interval '1 hour'", [uid])).rows[0].n;
    if (recent >= REPORT_RULES.reportsPerHourPerReporter) return fail(reply, 429, 'rate_limited', 'Too many reports. Try again later.');
    let reference = ref();
    try {
      await db.query('INSERT INTO reports (reference, reporter_id, reported_user_id, session_id, scope, category, description, priority) VALUES ($1,$2,$3,$4,$5,$6,$7,$8)',
        [reference, uid, target, sessionId, scope, b.data.category, b.data.description ?? null, priorityFor(b.data.category)]);
    } catch (e) {
      if (/reports_dedupe_uq|reports_user_scope_uq|duplicate key/i.test((e as Error).message)) {
        return fail(reply, 409, 'duplicate_report', scope === 'session' ? 'You already reported this session' : 'You already reported this account');
      }
      throw e;
    }
    await evaluateAutoSuspend(db, target);
    return { ok: true, data: { reference } };
  });

  app.get('/v1/me/sanctions', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const rows = (await db.query("SELECT id, sanction_type, reason, issued_at, expires_at, status FROM user_sanctions WHERE user_id=$1 ORDER BY issued_at DESC LIMIT 20", [uid])).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, type: r.sanction_type, reason: r.reason, issuedAt: r.issued_at, expiresAt: r.expires_at, status: r.status })) };
  });

  // A suspended user can still sign in to the API to appeal.
  app.post('/v1/appeals', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const b = appealBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const s = (await db.query('SELECT id FROM user_sanctions WHERE id=$1 AND user_id=$2', [b.data.sanctionId, uid])).rows[0];
    if (!s) return fail(reply, 404, 'not_found', 'Sanction not found');
    try { await db.query('INSERT INTO appeals (user_id, sanction_id, appeal_reason) VALUES ($1,$2,$3)', [uid, s.id, b.data.reason]); }
    catch (e) { if (/appeals_one_pending_uq|duplicate key/i.test((e as Error).message)) return fail(reply, 409, 'appeal_pending', 'An appeal is already pending'); throw e; }
    return { ok: true, data: {} };
  });
}
