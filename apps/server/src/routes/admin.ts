import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail } from '../http.js';
import { notify } from '../notify.js';
import { adminGuard, type Admin } from '../adminGuard.js';
import { hashPassword, decryptSecret, hasPermission, signAdmin, verifyAdmin, verifyPassword, verifyTotp } from '../adminAuth.js';
import { moderationEvents } from '../moderation.js';

const MAX_FAILS = 5, LOCK_MIN = 15;
const login = z.object({ email: z.string().email(), password: z.string().min(1).max(200), totp: z.string().regex(/^\d{6}$/).optional() }).strict();
const sanctionBody = z.object({ type: z.enum(['warning', 'matching_restriction', 'suspension', 'ban']), reason: z.string().trim().min(1).max(1000), hours: z.number().int().min(1).max(24 * 365).optional(), reportIds: z.array(z.string().uuid()).max(50).optional() }).strict();
const decideBody = z.object({ accept: z.boolean(), note: z.string().max(1000).optional() }).strict();
const DUMMY_HASH = hashPassword('not-a-real-password');
const UUID = /^[0-9a-f-]{36}$/i;


export function adminRoutes(app: FastifyInstance, db: Db, secret: string) {
  const { audit, need } = adminGuard(db, secret);
  app.post('/v1/admin/login', async (req, reply) => {
    const b = login.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Email and password required');
    const a = (await db.query('SELECT id, password_hash, mfa_secret_encrypted, status, failed_logins, locked_until FROM admin_users WHERE lower(email)=lower($1)', [b.data.email])).rows[0];
    // Same answer for unknown email, wrong password and wrong code, so the form does not reveal which part failed.
    const bad = async () => { await audit(a ? { id: a.id, role: '', perms: [] } : null, 'login_failed', 'admin', a?.id ?? null, {}, req); return fail(reply, 401, 'invalid_credentials', 'Wrong email, password or code'); };
    if (!a || a.status !== 'active') { verifyPassword(b.data.password, DUMMY_HASH); return bad(); }   // same work as a real check, so timing does not reveal which emails exist
    if (a.locked_until && new Date(a.locked_until).getTime() > Date.now()) return fail(reply, 429, 'locked', 'Too many attempts. Try again later.');
    let ok = verifyPassword(b.data.password, a.password_hash);
    if (ok && a.mfa_secret_encrypted) { const s = decryptSecret(secret, a.mfa_secret_encrypted); ok = !!s && !!b.data.totp && verifyTotp(s, b.data.totp); }
    if (!ok) {
      await db.query("UPDATE admin_users SET failed_logins = failed_logins + 1, locked_until = CASE WHEN failed_logins + 1 >= $2 THEN now() + make_interval(mins => $3) ELSE locked_until END WHERE id=$1", [a.id, MAX_FAILS, LOCK_MIN]);
      return bad();
    }
    await db.query('UPDATE admin_users SET failed_logins=0, locked_until=NULL, last_login_at=now() WHERE id=$1', [a.id]);
    await audit({ id: a.id, role: '', perms: [] }, 'login', 'admin', a.id, {}, req);
    return { ok: true, data: { token: await signAdmin(secret, a.id) } };
  });

  // Who am I: a plain session check with no permission needed.
  app.get('/v1/admin/session', async (req, reply) => {
    const h = req.headers.authorization; const t = h?.startsWith('Bearer ') ? h.slice(7) : null; const id = t ? await verifyAdmin(secret, t) : null;
    const row = id ? (await db.query('SELECT a.id, r.name role, r.permissions perms FROM admin_users a JOIN admin_roles r ON r.id=a.role_id WHERE a.id=$1 AND a.status=\'active\'', [id])).rows[0] : null;
    if (!row) return fail(reply, 401, 'unauthorized', 'Sign in required');
    return { ok: true, data: { id: row.id, role: row.role, permissions: row.perms } };
  });

  // ---- reports
  app.get<{ Querystring: { status?: string; priority?: string; q?: string; category?: string } }>('/v1/admin/reports', async (req, reply) => {
    const a = await need(req, reply, 'reports.read'); if (!a) return;
    const p: unknown[] = []; const where: string[] = [];
    if (req.query.status !== 'all') { p.push(['pending', 'in_review', 'resolved', 'rejected', 'escalated'].includes(req.query.status ?? '') ? req.query.status : 'pending'); where.push(`status=$${p.length}`); }
    if (req.query.priority === 'high') where.push('priority >= 2');
    if (req.query.category && /^[a-z_]{1,30}$/.test(req.query.category)) { p.push(req.query.category); where.push(`category=$${p.length}`); }
    if (req.query.q) { p.push(req.query.q.trim().slice(0, 40).toUpperCase()); where.push(`reference=$${p.length}`); }
    const rows = (await db.query(`SELECT id, reference, category, status, priority, created_at, reported_user_id, assigned_moderator_id FROM reports ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY priority DESC, created_at LIMIT 100`, p)).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, reference: r.reference, category: r.category, status: r.status, priority: r.priority, createdAt: r.created_at, reportedUserId: r.reported_user_id, assignedTo: r.assigned_moderator_id })) };
  });
  app.get<{ Params: { id: string } }>('/v1/admin/reports/:id', async (req, reply) => {
    const a = await need(req, reply, 'reports.read'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const r = (await db.query('SELECT r.*, ru.display_name reported_name, pu.display_name reporter_name FROM reports r JOIN users ru ON ru.id=r.reported_user_id JOIN users pu ON pu.id=r.reporter_id WHERE r.id=$1', [req.params.id])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Not found');
    await audit(a, 'report_viewed', 'report', r.id, {}, req);
    const ses = r.session_id ? (await db.query('SELECT status, started_at, ended_at, termination_reason FROM sessions WHERE id=$1', [r.session_id])).rows[0] : null;
    const hist = (await db.query(`SELECT (SELECT count(*)::int FROM reports WHERE reported_user_id=$1) reports_against,
      (SELECT count(*)::int FROM user_sanctions WHERE user_id=$1) sanctions`, [r.reported_user_id])).rows[0];
    const showReporter = hasPermission(a.perms, 'users.read');      // reporter identity is limited to roles that may read user data
    return { ok: true, data: { session: ses ? { status: ses.status, startedAt: ses.started_at, endedAt: ses.ended_at, endReason: ses.termination_reason } : null,
      reportedHistory: { reportsAgainst: hist.reports_against, sanctions: hist.sanctions }, hasEvidence: Boolean(r.evidence), evidenceAt: r.evidence_at ?? null, id: r.id, reference: r.reference, category: r.category, description: r.description, status: r.status, priority: r.priority, sessionId: r.session_id, reporter: showReporter ? { id: r.reporter_id, displayName: r.reporter_name } : null, reported: { id: r.reported_user_id, displayName: r.reported_name }, createdAt: r.created_at, resolvedAt: r.resolved_at } };
  });
  /** The frame the reporter sent with the report. Reading it is logged like reading the report. */
  app.get<{ Params: { id: string } }>('/v1/admin/reports/:id/frame', async (req, reply) => {
    const a = await need(req, reply, 'reports.read'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const r = (await db.query('SELECT evidence, evidence_mime FROM reports WHERE id=$1', [req.params.id])).rows[0];
    if (!r?.evidence) return fail(reply, 404, 'no_evidence', 'This report has no frame');
    await audit(a, 'report_evidence_viewed', 'report', req.params.id, {}, req);
    const body = Buffer.isBuffer(r.evidence) ? r.evidence : Buffer.from(r.evidence);
    return reply.header('Cache-Control', 'no-store').type(r.evidence_mime || 'image/jpeg').send(body);
  });

  // Everything that happened to one report, in order: the audit trail plus the moderators' notes.
  app.get<{ Params: { id: string } }>('/v1/admin/reports/:id/history', async (req, reply) => {
    const a = await need(req, reply, 'reports.read'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const logs = (await db.query(
      `SELECT l.action, l.metadata, l.created_at, u.email admin_email
         FROM audit_logs l LEFT JOIN admin_users u ON u.id = l.admin_id
        WHERE l.target_type='report' AND l.target_id=$1 ORDER BY l.created_at`, [req.params.id])).rows;
    const notes = (await db.query(
      `SELECT n.note, n.created_at, u.email admin_email
         FROM moderator_notes n LEFT JOIN admin_users u ON u.id = n.admin_id
        WHERE n.target_type='report' AND n.target_id=$1 ORDER BY n.created_at`, [req.params.id])).rows;
    return { ok: true, data: {
      audit: logs.map((l) => ({ action: l.action, at: l.created_at, by: l.admin_email ?? null, meta: l.metadata ?? {} })),
      notes: notes.map((n) => ({ note: n.note, at: n.created_at, by: n.admin_email ?? null })),
    } };
  });

  for (const [path, status] of [['assign', 'in_review'], ['resolve', 'resolved'], ['reject', 'rejected'], ['escalate', 'escalated']] as const) {
    app.post<{ Params: { id: string } }>(`/v1/admin/reports/:id/${path}`, async (req, reply) => {
      const a = await need(req, reply, 'reports.update'); if (!a) return;
      if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
      const reason = typeof (req.body as any)?.reason === 'string' ? (req.body as any).reason.trim().slice(0, 1000) : '';
      if (path === 'reject' && !reason) return fail(reply, 400, 'reason_required', 'A reason is required to reject a report');
      const r = (await db.query(`UPDATE reports SET status=$2, assigned_moderator_id = COALESCE(assigned_moderator_id, $3), resolved_at = CASE WHEN $2 IN ('resolved','rejected') THEN now() ELSE resolved_at END WHERE id=$1 RETURNING id, reporter_id`, [req.params.id, status, a.id])).rows[0];
      if (!r) return fail(reply, 404, 'not_found', 'Not found');
      // The reporter is told the outcome, and nothing else: no sanction, no reason, no name.
      if (status === 'resolved') await notify(db, r.reporter_id, 'report', 'بلاغك انعالج', 'راجعنا بلاغك واتخذنا الإجراء المناسب. شكراً لمساعدتك بخلي مرحبا أأمن.');
      if (status === 'rejected') await notify(db, r.reporter_id, 'report', 'بلاغك انراجع', 'راجعنا بلاغك وما لقينا فيه مخالفة لشروط الاستخدام.');
      if (reason) await db.query("INSERT INTO moderator_notes (target_type, target_id, admin_id, note) VALUES ('report',$1,$2,$3)", [r.id, a.id, (path === 'reject' ? 'Rejected: ' : '') + reason]);
      await audit(a, 'report_' + path, 'report', r.id, reason ? { reason } : {}, req);
      return { ok: true, data: {} };
    });
  }

  // ---- users and sanctions
  app.get<{ Params: { id: string } }>('/v1/admin/users/:id', async (req, reply) => {
    const a = await need(req, reply, ['users.read', 'users.read.limited']); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const u = (await db.query('SELECT id, display_name, account_status, email, country, language, created_at, last_seen_at FROM users WHERE id=$1', [req.params.id])).rows[0];
    if (!u) return fail(reply, 404, 'not_found', 'Not found');
    const full = hasPermission(a.perms, 'users.read');
    await audit(a, 'user_viewed', 'user', u.id, { limited: !full }, req);
    const base = { id: u.id, displayName: u.display_name, status: u.account_status };
    if (!full) return { ok: true, data: base };     // support sees no email, country or activity
    const sanctions = (await db.query('SELECT id, sanction_type, reason, status, issued_at, expires_at FROM user_sanctions WHERE user_id=$1 ORDER BY issued_at DESC LIMIT 50', [u.id])).rows;
    const reports = (await db.query('SELECT count(*)::int n FROM reports WHERE reported_user_id=$1', [u.id])).rows[0].n;
    return { ok: true, data: { ...base, email: u.email, country: u.country, language: u.language, createdAt: u.created_at, lastSeenAt: u.last_seen_at, reportsAgainst: reports, sanctions } };
  });

  app.post<{ Params: { id: string } }>('/v1/admin/users/:id/sanction', async (req, reply) => {
    const a = await need(req, reply, 'users.sanction'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const b = sanctionBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [req.params.id])).rows[0];
    if (!u || u.account_status === 'deleted') return fail(reply, 404, 'not_found', 'Not found');
    const d = b.data;
    if (d.type === 'ban' && !hasPermission(a.perms, 'users.ban') && !hasPermission(a.perms, 'users.sanction.*') && a.role === 'moderator') return fail(reply, 403, 'forbidden', 'Moderators cannot ban');
    const expires = d.type === 'ban' || d.type === 'warning' ? null : d.hours ? new Date(Date.now() + d.hours * 3600_000).toISOString() : null;
    if ((d.type === 'suspension' || d.type === 'matching_restriction') && !expires) return fail(reply, 400, 'invalid_request', 'hours is required for a suspension or matching restriction');
    const s = (await db.query(`INSERT INTO user_sanctions (user_id, sanction_type, reason, issued_by_admin_id, report_ids, expires_at) VALUES ($1,$2,$3,$4,$5::uuid[],$6) RETURNING id`,
      [req.params.id, d.type, d.reason, a.id, d.reportIds ?? [], expires])).rows[0];
    if (d.type === 'suspension' || d.type === 'ban') {
      await db.query('UPDATE users SET account_status=$2, updated_at=now() WHERE id=$1', [req.params.id, d.type === 'ban' ? 'banned' : 'suspended']);
      await db.query('UPDATE refresh_tokens SET revoked_at=now() WHERE user_id=$1 AND revoked_at IS NULL', [req.params.id]);
      moderationEvents.emit('suspended', req.params.id);
    }
    await notify(db, req.params.id, 'sanction', 'إشعار عن حسابك', d.type === 'warning' ? 'وصلك تنبيه عن سلوكك.' : 'انحطّ قيد على حسابك. تقدر تستأنف من التطبيق.');
    await audit(a, 'sanction_issued', 'user', req.params.id, { type: d.type, sanctionId: s.id, hours: d.hours ?? null }, req);
    return { ok: true, data: { sanctionId: s.id } };
  });

  async function reverse(sanctionId: string) {
    const s = (await db.query("UPDATE user_sanctions SET status='reversed' WHERE id=$1 AND status='active' RETURNING user_id", [sanctionId])).rows[0];
    if (!s) return null;
    const live = (await db.query("SELECT 1 FROM user_sanctions WHERE user_id=$1 AND status='active' AND sanction_type IN ('suspension','ban')", [s.user_id])).rows[0];
    if (!live) await db.query("UPDATE users SET account_status='active', updated_at=now() WHERE id=$1 AND account_status IN ('suspended','banned')", [s.user_id]);
    return s.user_id as string;
  }
  app.post<{ Params: { id: string } }>('/v1/admin/sanctions/:id/reverse', async (req, reply) => {
    const a = await need(req, reply, 'users.sanction'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const uid = await reverse(req.params.id);
    if (!uid) return fail(reply, 404, 'not_found', 'Active sanction not found');
    await audit(a, 'sanction_reversed', 'sanction', req.params.id, { userId: uid }, req);
    return { ok: true, data: {} };
  });

  // ---- appeals
  app.get('/v1/admin/appeals', async (req, reply) => {
    const a = await need(req, reply, 'appeals.read'); if (!a) return;
    const rows = (await db.query("SELECT p.id, p.user_id, p.sanction_id, p.appeal_reason, p.created_at, s.sanction_type, s.reason FROM appeals p JOIN user_sanctions s ON s.id=p.sanction_id WHERE p.status='pending' ORDER BY p.created_at LIMIT 100")).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, userId: r.user_id, sanctionId: r.sanction_id, reason: r.appeal_reason, sanctionType: r.sanction_type, sanctionReason: r.reason, createdAt: r.created_at })) };
  });
  app.get<{ Params: { id: string } }>('/v1/admin/appeals/:id', async (req, reply) => {
    const a = await need(req, reply, 'appeals.read'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const p = (await db.query(`SELECT p.id, p.user_id, p.appeal_reason, p.status, p.decision_note, p.created_at, s.id sid, s.sanction_type, s.reason, s.status sstatus, s.issued_at, s.expires_at, s.report_ids
      FROM appeals p JOIN user_sanctions s ON s.id=p.sanction_id WHERE p.id=$1`, [req.params.id])).rows[0];
    if (!p) return fail(reply, 404, 'not_found', 'Not found');
    const reps = p.report_ids?.length ? (await db.query('SELECT id, reference, category, status, created_at FROM reports WHERE id = ANY($1::uuid[])', [p.report_ids])).rows : [];
    await audit(a, 'appeal_viewed', 'appeal', p.id, {}, req);
    return { ok: true, data: { id: p.id, userId: p.user_id, reason: p.appeal_reason, status: p.status, decisionNote: p.decision_note, createdAt: p.created_at,
      sanction: { id: p.sid, type: p.sanction_type, reason: p.reason, status: p.sstatus, issuedAt: p.issued_at, expiresAt: p.expires_at },
      relatedReports: reps.map((r: any) => ({ id: r.id, reference: r.reference, category: r.category, status: r.status, createdAt: r.created_at })) } };
  });
  app.post<{ Params: { id: string } }>('/v1/admin/appeals/:id/decide', async (req, reply) => {
    const a = await need(req, reply, 'appeals.decide'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const b = decideBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'accept (true/false) is required');
    const p = (await db.query("UPDATE appeals SET status=$2, reviewer_id=$3, decision_note=$4, reviewed_at=now() WHERE id=$1 AND status='pending' RETURNING user_id, sanction_id", [req.params.id, b.data.accept ? 'accepted' : 'rejected', a.id, b.data.note ?? null])).rows[0];
    if (!p) return fail(reply, 404, 'not_found', 'Pending appeal not found');
    if (b.data.accept) await reverse(p.sanction_id);
    await notify(db, p.user_id, 'appeal', 'قرار الاستئناف', b.data.accept ? 'انقبل استئنافك وانرفع القيد.' : 'انراجع استئنافك والقيد باقي.');
    await audit(a, b.data.accept ? 'appeal_accepted' : 'appeal_rejected', 'appeal', req.params.id, {}, req);
    return { ok: true, data: {} };
  });
}
