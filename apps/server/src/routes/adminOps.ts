import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail } from '../http.js';
import { notify } from '../notify.js';
import { adminGuard } from '../adminGuard.js';
import { hasPermission } from '../adminAuth.js';
import { moderationEvents } from '../moderation.js';

const UUID = /^[0-9a-f-]{36}$/i;
const DAY = /^\d{4}-\d{2}-\d{2}$/;

/** Settings an admin may change. Critical ones need `confirm` set to the key name. Stored as JSON; only maintenance is enforced by the server so far. */
export const SETTING_KEYS = {
  matching: false, countries: false, languages: false, interests: false, feature_flags: false, notification_templates: false,
  maintenance: true, rate_limits: true, moderation: true, subscription_plans: true,
} as const;
export type SettingKey = keyof typeof SETTING_KEYS;

export interface Live { online: () => number; queued: () => number }

const noteBody = z.object({ targetType: z.enum(['user', 'report', 'appeal']), targetId: z.string().uuid(), note: z.string().trim().min(1).max(2000) }).strict();
const settingBody = z.object({ value: z.unknown(), confirm: z.string().optional() }).strict();
const maintenanceShape = z.object({ enabled: z.boolean(), message: z.string().max(300).optional() }).strict();

function range(q: { from?: string; to?: string }): { from: string; to: string } | null {
  const to = q.to ?? new Date().toISOString().slice(0, 10);
  const from = q.from ?? new Date(Date.parse(to) - 29 * 86400_000).toISOString().slice(0, 10);
  if (!DAY.test(from) || !DAY.test(to) || Date.parse(from) > Date.parse(to) || Date.parse(to) - Date.parse(from) > 365 * 86400_000) return null;
  return { from, to };
}

export function adminOpsRoutes(app: FastifyInstance, db: Db, secret: string, live: () => Live | null) {
  const { audit, need } = adminGuard(db, secret);

  // ---- maintenance mode: the one setting the server enforces itself
  let maintenance: { enabled: boolean; message?: string } | null = null;
  async function maintenanceState() {
    if (maintenance) return maintenance;
    const r = (await db.query("SELECT value FROM system_settings WHERE key='maintenance'")).rows[0];
    maintenance = r ? r.value : { enabled: false };
    return maintenance!;
  }
  app.addHook('onRequest', async (req, reply) => {
    const u = req.url;
    if (!u.startsWith('/v1/') || u.startsWith('/v1/health') || u.startsWith('/v1/admin')) return;
    const m = await maintenanceState();
    if (m.enabled) return fail(reply, 503, 'maintenance', m.message ?? 'Under maintenance');
  });

  // ---- overview
  app.get('/v1/admin/overview', async (req, reply) => {
    const a = await need(req, reply, 'analytics.read'); if (!a) return;
    const n = async (sql: string) => (await db.query(sql)).rows[0].n as number;
    const [total, active24, newToday, suspended, banned, pending, sessActive, sessToday, sessTotal, failed] = await Promise.all([
      n("SELECT count(*)::int n FROM users WHERE account_status<>'deleted'"),
      n("SELECT count(*)::int n FROM users WHERE account_status<>'deleted' AND last_seen_at > now() - interval '24 hours'"),
      n("SELECT count(*)::int n FROM users WHERE created_at > now() - interval '24 hours'"),
      n("SELECT count(*)::int n FROM users WHERE account_status='suspended'"),
      n("SELECT count(*)::int n FROM users WHERE account_status='banned'"),
      n("SELECT count(*)::int n FROM reports WHERE status IN ('pending','escalated')"),
      n("SELECT count(*)::int n FROM sessions WHERE status='active'"),
      n("SELECT count(*)::int n FROM sessions WHERE started_at >= date_trunc('day', now())"),
      n("SELECT count(*)::int n FROM sessions"),
      n("SELECT count(*)::int n FROM sessions WHERE status='failed'"),
    ]);
    const avg = (await db.query("SELECT avg(extract(epoch FROM (ended_at - started_at)))::float s FROM sessions WHERE status='ended' AND ended_at IS NOT NULL")).rows[0].s as number | null;
    let dbOk = true; try { await db.query('SELECT 1'); } catch { dbOk = false; }
    const l = live();
    return { ok: true, data: {
      totalUsers: total, activeUsers24h: active24, onlineUsers: l ? l.online() : null, queuedUsers: l ? l.queued() : null,
      activeSessions: sessActive, sessionsToday: sessToday, totalSessions: sessTotal,
      avgSessionSeconds: avg === null ? null : Math.round(avg), newRegistrations24h: newToday,
      reportsAwaitingReview: pending, suspendedAccounts: suspended, bannedAccounts: banned,
      // Share of sessions that did not end as failed. Wait time is not recorded yet, so it is null rather than invented.
      matchingSuccessRate: sessTotal ? Math.round((1 - failed / sessTotal) * 1000) / 10 : null,
      matchingWaitSeconds: null,
      health: { database: dbOk ? 'up' : 'down', realtime: l ? 'up' : 'down', uptimeSeconds: Math.round(process.uptime()) },
    } };
  });

  /**
   * The daily report as data: today's numbers, the 24-hour deltas, and what is waiting for a human.
   * One call, so the number in the message and the number in the console can never disagree.
   */
  app.get('/v1/admin/daily', async (req, reply) => {
    const a = await need(req, reply, 'analytics.read'); if (!a) return;
    const one = async (sql: string) => (await db.query(sql)).rows[0] as any;
    const [users, sessions, content, issues, versions] = await Promise.all([
      one(`SELECT count(*)::int total,
                  count(*) FILTER (WHERE created_at > now() - interval '24 hours')::int new24,
                  count(*) FILTER (WHERE last_seen_at > now() - interval '24 hours')::int active24,
                  count(*) FILTER (WHERE account_status='pending_deletion')::int pendingDeletion,
                  count(*) FILTER (WHERE account_status IN ('suspended','banned'))::int restricted
           FROM users WHERE account_status<>'deleted'`),
      one(`SELECT count(*) FILTER (WHERE started_at > now() - interval '24 hours')::int today,
                  count(*) FILTER (WHERE status='active')::int active,
                  count(*) FILTER (WHERE status='failed' AND started_at > now() - interval '24 hours')::int failed24,
                  coalesce(round(avg(extract(epoch FROM (ended_at - started_at))) FILTER (WHERE ended_at IS NOT NULL))::int, 0) avgSeconds
           FROM sessions`),
      one(`SELECT (SELECT count(*) FROM posts WHERE created_at > now() - interval '24 hours')::int posts24,
                  (SELECT count(*) FROM post_comments WHERE created_at > now() - interval '24 hours')::int comments24,
                  (SELECT count(*) FROM chat_messages WHERE created_at > now() - interval '24 hours')::int messages24`),
      one(`SELECT (SELECT count(*) FROM reports WHERE status IN ('pending','escalated'))::int reportsOpen,
                  (SELECT count(*) FROM reports WHERE created_at > now() - interval '24 hours')::int reports24,
                  (SELECT count(*) FROM crash_reports WHERE kind='crash' AND created_at > now() - interval '24 hours')::int crashes24,
                  (SELECT count(DISTINCT pr.post_id) FROM post_reports pr JOIN posts p ON p.id=pr.post_id WHERE NOT p.hidden)::int postReportsOpen`),
      db.query(`SELECT app_version, count(*)::int n FROM crash_reports
                WHERE kind='crash' AND created_at > now() - interval '24 hours'
                GROUP BY app_version ORDER BY n DESC LIMIT 5`).then((r) => r.rows),
    ]);
    return { ok: true, data: {
      generatedAt: new Date().toISOString(),
      users, sessions, content, issues,
      crashesByVersion: versions,
      health: { database: 'up', uptimeSeconds: Math.round(process.uptime()) },
    } };
  });

  // ---- users
  app.get<{ Querystring: { q?: string; status?: string; country?: string; limit?: string } }>('/v1/admin/users', async (req, reply) => {
    const a = await need(req, reply, ['users.read', 'users.read.limited']); if (!a) return;
    const full = hasPermission(a.perms, 'users.read');
    const { q, status, country } = req.query; const limit = Math.min(Math.max(Number(req.query.limit) || 25, 1), 100);
    const where: string[] = ["account_status<>'deleted'"]; const p: unknown[] = [];
    if (status && ['active', 'suspended', 'banned'].includes(status)) { p.push(status); where.push(`account_status=$${p.length}`); }
    if (full && country && /^[A-Za-z]{2}$/.test(country)) { p.push(country.toUpperCase()); where.push(`country=$${p.length}`); }
    if (q) {
      const t = q.trim().slice(0, 100);
      if (UUID.test(t)) { p.push(t); where.push(`id=$${p.length}`); }
      else if (full && t.includes('@')) { p.push(t.toLowerCase()); where.push(`lower(email)=$${p.length}`); }   // exact match only, never a fuzzy email search
      else { p.push('%' + t.replace(/[%_\\]/g, '\\$&') + '%'); where.push(`display_name ILIKE $${p.length}`); }
    }
    p.push(limit);
    const rows = (await db.query(`SELECT id, display_name, account_status, country, gender, created_at FROM users WHERE ${where.join(' AND ')} ORDER BY created_at DESC LIMIT $${p.length}`, p)).rows;
    await audit(a, 'users_searched', null, null, { hasQuery: !!q, byEmail: !!q?.includes('@'), status: status ?? null }, req);
    return { ok: true, data: rows.map((r) => ({ id: r.id, displayName: r.display_name, status: r.account_status, ...(full ? { country: r.country, gender: r.gender, createdAt: r.created_at } : {}) })) };
  });

  app.post<{ Params: { id: string } }>('/v1/admin/users/:id/restore', async (req, reply) => {
    const a = await need(req, reply, 'users.sanction'); if (!a) return;
    if (!UUID.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [req.params.id])).rows[0];
    if (!u || u.account_status === 'deleted') return fail(reply, 404, 'not_found', 'Not found');
    const r = await db.query("UPDATE user_sanctions SET status='reversed' WHERE user_id=$1 AND status='active' RETURNING id", [req.params.id]);
    await db.query("UPDATE users SET account_status='active', updated_at=now() WHERE id=$1 AND account_status IN ('suspended','banned')", [req.params.id]);
    await notify(db, req.params.id, 'sanction', 'Account restored', 'Your account access was restored.');
    await audit(a, 'account_restored', 'user', req.params.id, { reversed: r.rows.length, previous: u.account_status }, req);
    return { ok: true, data: { reversed: r.rows.length } };
  });

  // ---- notes
  app.post('/v1/admin/notes', async (req, reply) => {
    const a = await need(req, reply, ['reports.update', 'users.sanction']); if (!a) return;
    const b = noteBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const r = (await db.query('INSERT INTO moderator_notes (target_type, target_id, admin_id, note) VALUES ($1,$2,$3,$4) RETURNING id', [b.data.targetType, b.data.targetId, a.id, b.data.note])).rows[0];
    await audit(a, 'note_added', b.data.targetType, b.data.targetId, { noteId: r.id }, req);
    return { ok: true, data: { id: r.id } };
  });
  app.get<{ Querystring: { targetType?: string; targetId?: string } }>('/v1/admin/notes', async (req, reply) => {
    const a = await need(req, reply, ['reports.read', 'users.read']); if (!a) return;
    const { targetType, targetId } = req.query;
    if (!targetType || !['user', 'report', 'appeal'].includes(targetType) || !targetId || !UUID.test(targetId)) return fail(reply, 400, 'invalid_request', 'targetType and targetId required');
    const rows = (await db.query('SELECT id, admin_id, note, created_at FROM moderator_notes WHERE target_type=$1 AND target_id=$2 ORDER BY created_at DESC LIMIT 100', [targetType, targetId])).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, adminId: r.admin_id, note: r.note, createdAt: r.created_at })) };
  });

  // ---- analytics
  async function series(from: string, to: string) {
    const days = `generate_series($1::date, $2::date, interval '1 day') d(dt)`;
    const q = async (sql: string) => (await db.query(sql, [from, to])).rows;
    const [reg, ses, dau, cat, san, ctry] = await Promise.all([
      q(`SELECT d.dt::date::text AS day, count(u.id)::int n FROM ${days} LEFT JOIN users u ON u.created_at::date = d.dt::date GROUP BY 1 ORDER BY 1`),
      q(`SELECT d.dt::date::text AS day, count(s.id)::int n, coalesce(round(avg(extract(epoch FROM (s.ended_at - s.started_at))) FILTER (WHERE s.ended_at IS NOT NULL))::int, 0) avg_seconds,
           count(s.id) FILTER (WHERE s.status<>'failed')::int ok FROM ${days} LEFT JOIN sessions s ON s.started_at::date = d.dt::date GROUP BY 1 ORDER BY 1`),
      // Activity means "was in a call". Presence without a call is not recorded.
      q(`SELECT d.dt::date::text AS day,
           (SELECT count(DISTINCT x.u)::int FROM (SELECT participant_one_id u, started_at FROM sessions UNION ALL SELECT participant_two_id, started_at FROM sessions) x WHERE x.started_at::date = d.dt::date) dau,
           (SELECT count(DISTINCT x.u)::int FROM (SELECT participant_one_id u, started_at FROM sessions UNION ALL SELECT participant_two_id, started_at FROM sessions) x WHERE x.started_at::date > d.dt::date - 7 AND x.started_at::date <= d.dt::date) wau,
           (SELECT count(DISTINCT x.u)::int FROM (SELECT participant_one_id u, started_at FROM sessions UNION ALL SELECT participant_two_id, started_at FROM sessions) x WHERE x.started_at::date > d.dt::date - 30 AND x.started_at::date <= d.dt::date) mau
         FROM ${days} ORDER BY 1`),
      q(`SELECT category, count(*)::int n FROM reports WHERE created_at::date BETWEEN $1::date AND $2::date GROUP BY 1 ORDER BY 2 DESC`),
      q(`SELECT d.dt::date::text AS day, count(s.id)::int n FROM ${days} LEFT JOIN user_sanctions s ON s.issued_at::date = d.dt::date GROUP BY 1 ORDER BY 1`),
      db.query("SELECT coalesce(country,'unknown') country, count(*)::int n FROM users WHERE account_status<>'deleted' GROUP BY 1 ORDER BY 2 DESC LIMIT 50").then((r) => r.rows),
    ]);
    // Day-7 retention of people who registered in the window: share who were in a call 1 to 7 days after registering.
    const ret = (await db.query(`SELECT count(*)::int cohort, count(*) FILTER (WHERE EXISTS (SELECT 1 FROM sessions s WHERE (s.participant_one_id=u.id OR s.participant_two_id=u.id) AND s.started_at > u.created_at + interval '1 day' AND s.started_at <= u.created_at + interval '7 days'))::int retained
      FROM users u WHERE u.created_at::date BETWEEN $1::date AND $2::date AND u.created_at < now() - interval '7 days'`, [from, to])).rows[0];
    return {
      from, to,
      registrations: reg.map((r) => ({ day: r.day, count: r.n })),
      sessions: ses.map((r) => ({ day: r.day, count: r.n, avgSeconds: r.avg_seconds, matchingSuccessPct: r.n ? Math.round((r.ok / r.n) * 1000) / 10 : null })),
      activeUsers: dau.map((r) => ({ day: r.day, daily: r.dau, weekly: r.wau, monthly: r.mau })),
      reportsByCategory: cat.map((r) => ({ category: r.category, count: r.n })),
      sanctionsPerDay: san.map((r) => ({ day: r.day, count: r.n })),
      countries: ctry.map((r) => ({ country: r.country, users: r.n })),
      retentionDay7: { cohort: ret.cohort, retained: ret.retained, pct: ret.cohort ? Math.round((ret.retained / ret.cohort) * 1000) / 10 : null },
    };
  }
  app.get<{ Querystring: { from?: string; to?: string } }>('/v1/admin/analytics', async (req, reply) => {
    const a = await need(req, reply, 'analytics.read'); if (!a) return;
    const r = range(req.query); if (!r) return fail(reply, 400, 'invalid_request', 'from/to must be YYYY-MM-DD, at most 365 days');
    return { ok: true, data: await series(r.from, r.to) };
  });
  app.get<{ Querystring: { from?: string; to?: string; metric?: string } }>('/v1/admin/analytics/export', async (req, reply) => {
    const a = await need(req, reply, 'analytics.export'); if (!a) return;
    const r = range(req.query); if (!r) return fail(reply, 400, 'invalid_request', 'from/to must be YYYY-MM-DD, at most 365 days');
    const metric = req.query.metric ?? 'sessions';
    const d: any = await series(r.from, r.to);
    const tables: Record<string, [string[], any[]]> = {
      registrations: [['day', 'count'], d.registrations], sessions: [['day', 'count', 'avgSeconds', 'matchingSuccessPct'], d.sessions],
      activeUsers: [['day', 'daily', 'weekly', 'monthly'], d.activeUsers], reportsByCategory: [['category', 'count'], d.reportsByCategory],
      sanctionsPerDay: [['day', 'count'], d.sanctionsPerDay], countries: [['country', 'users'], d.countries],
    };
    const t = tables[metric]; if (!t) return fail(reply, 400, 'invalid_request', 'unknown metric');
    await audit(a, 'analytics_exported', null, null, { metric, from: r.from, to: r.to }, req);
    // Aggregates only: no user ids, emails or names are ever in an export.
    const csv = [t[0].join(','), ...t[1].map((row) => t[0].map((k) => String(row[k] ?? '')).join(','))].join('\n') + '\n';
    return reply.header('content-type', 'text/csv; charset=utf-8').header('content-disposition', `attachment; filename="${metric}-${r.from}-${r.to}.csv"`).send(csv);
  });

  // ---- settings
  app.get('/v1/admin/settings', async (req, reply) => {
    const a = await need(req, reply, 'settings.write'); if (!a) return;
    const rows = (await db.query('SELECT key, value, updated_at FROM system_settings')).rows;
    const m = new Map(rows.map((r) => [r.key, r]));
    return { ok: true, data: (Object.keys(SETTING_KEYS) as SettingKey[]).map((k) => ({ key: k, critical: SETTING_KEYS[k], value: m.get(k)?.value ?? null, updatedAt: m.get(k)?.updated_at ?? null })) };
  });
  app.put<{ Params: { key: string } }>('/v1/admin/settings/:key', async (req, reply) => {
    const a = await need(req, reply, 'settings.write'); if (!a) return;
    const key = req.params.key as SettingKey;
    if (!(key in SETTING_KEYS)) return fail(reply, 404, 'not_found', 'Unknown setting');
    const b = settingBody.safeParse(req.body);
    if (!b.success || b.data.value === undefined || b.data.value === null) return fail(reply, 400, 'invalid_request', 'value required');
    if (JSON.stringify(b.data.value).length > 20_000) return fail(reply, 400, 'invalid_request', 'value too large');
    if (SETTING_KEYS[key] && b.data.confirm !== key) return fail(reply, 400, 'confirmation_required', `Critical setting: send confirm="${key}"`);
    if (key === 'maintenance') { const m = maintenanceShape.safeParse(b.data.value); if (!m.success) return fail(reply, 400, 'invalid_request', 'maintenance needs {enabled, message?}'); }
    const old = (await db.query('SELECT value FROM system_settings WHERE key=$1', [key])).rows[0]?.value ?? null;
    await db.query(`INSERT INTO system_settings (key, value, updated_by, updated_at) VALUES ($1,$2::jsonb,$3,now()) ON CONFLICT (key) DO UPDATE SET value=EXCLUDED.value, updated_by=EXCLUDED.updated_by, updated_at=now()`, [key, JSON.stringify(b.data.value), a.id]);
    if (key === 'maintenance') maintenance = b.data.value as any;
    await audit(a, 'setting_changed', 'setting', null, { key, old, new: b.data.value }, req);
    return { ok: true, data: {} };
  });
  void moderationEvents;
}
