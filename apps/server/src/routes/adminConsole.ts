import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import type { GoogleVerifier } from '../google.js';
import type { Config } from '../config.js';
import { fail } from '../http.js';
import { hashPassword, signAdmin, verifyAdmin } from '../adminAuth.js';
import { randomBytes } from 'node:crypto';
import { gzipSync } from 'node:zlib';
import { recentLogs } from '../logbuf.js';
import { notify } from '../notify.js';

const ALLOWED_DEFAULT = 'apps.novyra@gmail.com';
const body = z.object({ credential: z.string().min(20).max(8192) }).strict();

/**
 * The owner's console. Sign-in is Google only: the ID token is verified the same way the app's
 * sign-in is, and the email must be on ADMIN_EMAILS (the owner's account by default). No password
 * is ever set for these accounts, so the password route cannot be used for them.
 */
export function adminConsoleRoutes(app: FastifyInstance, db: Db, google: GoogleVerifier, cfg: Config) {
  const allowed = (cfg.ADMIN_EMAILS ?? ALLOWED_DEFAULT).split(',').map((e) => e.trim().toLowerCase()).filter(Boolean);

  async function authed(req: FastifyRequest, reply: FastifyReply): Promise<string | null> {
    const h = req.headers.authorization;
    const t = h?.startsWith('Bearer ') ? h.slice(7) : null;
    const id = t && cfg.JWT_SECRET ? await verifyAdmin(cfg.JWT_SECRET, t) : null;
    if (!id) { fail(reply, 401, 'unauthorized', 'Sign in required'); return null; }
    return id;
  }

  app.post('/v1/admin/google', async (req, reply) => {
    if (!cfg.JWT_SECRET) return fail(reply, 503, 'not_configured', 'Server is not configured');
    const b = body.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'Google credential required');
    const who = await google(b.data.credential);
    const email = who?.email?.toLowerCase() ?? null;
    // An unknown account, an unverified email and an account off the list all look the same.
    if (!who || !email || !who.emailVerified || !allowed.includes(email)) {
      await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES (NULL,$1,$2,NULL,$3::jsonb,$4)',
        ['console_denied', 'admin', JSON.stringify({ email }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
      return fail(reply, 403, 'forbidden', 'This account cannot open the console');
    }
    let row = (await db.query('SELECT id, status FROM admin_users WHERE lower(email)=lower($1)', [email])).rows[0];
    if (!row) {
      // First sign-in for an allowlisted account creates its console row with the full role.
      await db.query("INSERT INTO admin_roles (name, permissions) VALUES ('superadmin', ARRAY['*']) ON CONFLICT (name) DO NOTHING");
      const role = (await db.query("SELECT id FROM admin_roles WHERE name='superadmin'")).rows[0];
      row = (await db.query(
        'INSERT INTO admin_users (email, password_hash, role_id, status) VALUES ($1,$2,$3,\'active\') RETURNING id, status',
        [email, hashPassword(randomBytes(32).toString('hex')), role.id],
      )).rows[0];
      await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,$4,$5::jsonb,$6)',
        [row.id, 'console_provisioned', 'admin', row.id, JSON.stringify({ email }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    }
    if (row.status !== 'active') return fail(reply, 403, 'forbidden', 'This account is disabled');
    await db.query('UPDATE admin_users SET last_login_at=now(), failed_logins=0, locked_until=NULL WHERE id=$1', [row.id]);
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,$4,$5::jsonb,$6)',
      [row.id, 'console_login', 'admin', row.id, JSON.stringify({ email }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    return { ok: true, data: { token: await signAdmin(cfg.JWT_SECRET, row.id), email } };
  });

  /** Live service state: what the owner needs to answer "is it up, and is it healthy". */
  app.get('/v1/admin/health', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    const t0 = Date.now();
    let dbMs = -1;
    try { await db.query('SELECT 1'); dbMs = Date.now() - t0; } catch { dbMs = -1; }
    const one = async (sql: string) => {
      try { return Number((await db.query(sql)).rows[0].n); } catch { return -1; }
    };
    const mem = process.memoryUsage();
    return {
      ok: true,
      data: {
        uptimeSeconds: Math.round(process.uptime()),
        dbLatencyMs: dbMs,
        rssMb: Math.round(mem.rss / 1048576),
        heapUsedMb: Math.round(mem.heapUsed / 1048576),
        users: await one('SELECT count(*) n FROM users'),
        usersToday: await one("SELECT count(*) n FROM users WHERE created_at > now() - interval '1 day'"),
        posts: await one('SELECT count(*) n FROM posts'),
        reportsPending: await one("SELECT count(*) n FROM reports WHERE status='open'"),
        crashes24h: await one("SELECT count(*) n FROM crash_reports WHERE created_at > now() - interval '1 day'"),
        version: process.env.RENDER_GIT_COMMIT?.slice(0, 7) ?? null,
        checkedAt: new Date().toISOString(),
      },
    };
  });

  /** Tables the owner may take out of the database. Anything not on this list is refused. */
  const TABLES: Record<string, { cols: string; order: string }> = {
    users: { cols: 'id, display_name, country, language, gender, account_status, created_at, last_seen_at', order: 'created_at DESC' },
    posts: { cols: 'id, user_id, caption, created_at', order: 'created_at DESC' },
    reports: { cols: 'id, reference, category, status, priority, reported_user_id, reporter_id, created_at', order: 'created_at DESC' },
    sessions: { cols: 'id, participant_one_id, participant_two_id, status, started_at, ended_at, termination_reason', order: 'started_at DESC' },
    crash_reports: { cols: 'id, user_id, kind, app_version, android_sdk, created_at', order: 'created_at DESC' },
    audit_logs: { cols: 'id, admin_id, action, target_type, target_id, created_at', order: 'created_at DESC' },
    user_sanctions: { cols: 'id, user_id, sanction_type, reason, status, issued_at, expires_at', order: 'issued_at DESC' },
  };
  const csvCell = (v: unknown) => {
    const t = v == null ? '' : String(v);
    return /[",\n]/.test(t) ? '"' + t.replace(/"/g, '""') + '"' : t;
  };
  const toCsv = (rows: any[]) => {
    if (!rows.length) return '';
    const head = Object.keys(rows[0]);
    return [head.join(','), ...rows.map((r) => head.map((h) => csvCell(r[h])).join(','))].join('\n');
  };

  /** One table, JSON or CSV, newest first, capped so a free database is never hammered. */
  app.get<{ Params: { table: string }; Querystring: { format?: string; limit?: string } }>('/v1/admin/export/:table', async (req, reply) => {
    const admin = await authed(req, reply); if (!admin) return;
    const spec = TABLES[req.params.table];
    if (!spec) return fail(reply, 404, 'not_found', 'Unknown table');
    const limit = Math.min(Math.max(Number(req.query.limit) || 5000, 1), 20000);
    const rows = (await db.query(`SELECT ${spec.cols} FROM ${req.params.table} ORDER BY ${spec.order} LIMIT ${limit}`)).rows;
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,NULL,$4::jsonb,$5)',
      [admin, 'data_export', req.params.table, JSON.stringify({ rows: rows.length, format: req.query.format ?? 'json' }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    if (req.query.format === 'csv') {
      reply.header('Content-Type', 'text/csv; charset=utf-8');
      reply.header('Content-Disposition', `attachment; filename="merhaba-${req.params.table}-${new Date().toISOString().slice(0, 10)}.csv"`);
      return toCsv(rows);
    }
    reply.header('Content-Disposition', `attachment; filename="merhaba-${req.params.table}-${new Date().toISOString().slice(0, 10)}.json"`);
    return { ok: true, data: { table: req.params.table, count: rows.length, rows } };
  });

  /** Everything the owner would need to rebuild the service, as one gzipped JSON file. */
  app.get('/v1/admin/backup', async (req, reply) => {
    const admin = await authed(req, reply); if (!admin) return;
    const dump: Record<string, any[]> = {};
    const failed: string[] = [];
    for (const [table, spec] of Object.entries(TABLES)) {
      try { dump[table] = (await db.query(`SELECT ${spec.cols} FROM ${table} ORDER BY ${spec.order} LIMIT 20000`)).rows; }
      catch { failed.push(table); }   // one unreadable table must not cost the whole backup
    }
    const payload = JSON.stringify({ takenAt: new Date().toISOString(), tables: dump, failed });
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,NULL,$4::jsonb,$5)',
      [admin, 'data_backup', 'database', JSON.stringify({ tables: Object.keys(dump).length, bytes: payload.length }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    const gz = gzipSync(Buffer.from(payload, 'utf8'));
    reply.header('Content-Type', 'application/gzip');
    reply.header('Content-Disposition', `attachment; filename="merhaba-backup-${new Date().toISOString().slice(0, 10)}.json.gz"`);
    return gz;
  });

  /** Recent server trouble, newest first. */
  app.get<{ Querystring: { limit?: string } }>('/v1/admin/logs', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    const limit = Math.min(Math.max(Number(req.query.limit) || 100, 1), 200);
    return { ok: true, data: { lines: recentLogs(limit), note: 'آخر ٢٠٠ سطر بالذاكرة. سجلات Render الكاملة بالـdashboard.' } };
  });

  /** Who did what in the console, straight from audit_logs. */
  app.get<{ Querystring: { limit?: string; action?: string } }>('/v1/admin/audit', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    const limit = Math.min(Math.max(Number(req.query.limit) || 100, 1), 500);
    const p: unknown[] = [];
    let where = '';
    if (req.query.action && /^[a-z_]{1,40}$/.test(req.query.action)) { p.push(req.query.action); where = 'WHERE action=$1'; }
    const rows = (await db.query(`SELECT at_time, action, target_type, target_id, metadata, admin_id FROM (SELECT created_at at_time, action, target_type, target_id, metadata, admin_id FROM audit_logs ${where} ORDER BY created_at DESC LIMIT ${limit}) t`, p)).rows;
    return { ok: true, data: { count: rows.length, entries: rows.map((r) => ({ at: r.at_time, action: r.action, targetType: r.target_type, targetId: r.target_id, adminId: r.admin_id, meta: r.metadata })) } };
  });

  // ---- post reports: the photo itself, because a moderator cannot judge a caption alone
  app.get<{ Querystring: { limit?: string } }>('/v1/admin/post-reports', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    const limit = Math.min(Math.max(Number(req.query.limit) || 50, 1), 200);
    const rows = (await db.query(`
      SELECT p.id, p.caption, p.hidden, p.created_at, u.display_name owner_name,
             count(r.reporter_id)::int reports, max(r.created_at) last_report
      FROM posts p
      LEFT JOIN post_reports r ON r.post_id = p.id
      LEFT JOIN users u ON u.id = p.user_id
      WHERE p.hidden OR r.reporter_id IS NOT NULL
      GROUP BY p.id, p.caption, p.hidden, p.created_at, u.display_name
      ORDER BY (p.hidden AND count(r.reporter_id) = 0) DESC, count(r.reporter_id) DESC, p.created_at DESC
      LIMIT ${limit}`)).rows;
    return { ok: true, data: { posts: rows.map((r) => ({ id: r.id, caption: r.caption, hidden: r.hidden, createdAt: r.created_at, ownerName: r.owner_name, reports: r.reports, lastReport: r.last_report })) } };
  });

  app.get<{ Params: { id: string } }>('/v1/admin/post-reports/:id/photo', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    if (!/^[0-9a-f-]{36}$/i.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const row = (await db.query('SELECT image, image_mime FROM posts WHERE id=$1', [req.params.id])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'Not found');
    reply.header('Content-Type', row.image_mime).header('Cache-Control', 'no-store');
    return row.image;
  });

  app.post<{ Params: { id: string } }>('/v1/admin/posts/:id/hide', async (req, reply) => {
    const admin = await authed(req, reply); if (!admin) return;
    if (!/^[0-9a-f-]{36}$/i.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const reason = typeof (req.body as any)?.reason === 'string' ? (req.body as any).reason.trim().slice(0, 500) : '';
    if (!reason) return fail(reply, 400, 'reason_required', 'سبب الإخفاء مطلوب');
    const r = (await db.query("UPDATE posts SET hidden=true, hold_reason='manual', held_until=NULL WHERE id=$1 RETURNING id, user_id", [req.params.id])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Not found');
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,$4,$5::jsonb,$6)',
      [admin, 'post_hidden', 'post', r.id, JSON.stringify({ reason }), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    return { ok: true, data: { id: r.id, hidden: true } };
  });

  /** Releases a post that was held for review, so it becomes visible to everyone it was meant for. */
  app.post<{ Params: { id: string } }>('/v1/admin/posts/:id/release', async (req, reply) => {
    const admin = await authed(req, reply); if (!admin) return;
    if (!/^[0-9a-f-]{36}$/i.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');
    const r = (await db.query('UPDATE posts SET hidden=false, hold_reason=NULL, held_until=NULL WHERE id=$1 RETURNING id, user_id', [req.params.id])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Not found');
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,$4,$5::jsonb,$6)',
      [admin, 'post_released', 'post', r.id, JSON.stringify({}), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    await notify(db, r.user_id, 'post_review', 'منشورك انراجع', 'راجعنا منشورك ونشرناه. شكراً لصبرك.');
    return { ok: true, data: { id: r.id, hidden: false } };
  });

  /** Retention: counts first, and only deletes when the caller says confirm. */
  app.post('/v1/admin/retention', async (req, reply) => {
    const admin = await authed(req, reply); if (!admin) return;
    const confirm = (req.body as any)?.confirm === true;
    const rules: Array<{ name: string; countSql: string; deleteSql: string }> = [
      { name: 'crash_reports_30d', countSql: "SELECT count(*) n FROM crash_reports WHERE created_at < now() - interval '30 days'", deleteSql: "DELETE FROM crash_reports WHERE created_at < now() - interval '30 days'" },
      { name: 'post_reports_180d', countSql: "SELECT count(*) n FROM post_reports WHERE created_at < now() - interval '180 days'", deleteSql: "DELETE FROM post_reports WHERE created_at < now() - interval '180 days'" },
      { name: 'audit_logs_365d', countSql: "SELECT count(*) n FROM audit_logs WHERE created_at < now() - interval '365 days'", deleteSql: "DELETE FROM audit_logs WHERE created_at < now() - interval '365 days'" },
    ];
    const out: any[] = [];
    for (const r of rules) {
      const n = Number((await db.query(r.countSql)).rows[0].n);
      let deleted = 0;
      if (confirm && n > 0) {
        const res: any = await db.query(r.deleteSql);
        deleted = res.rowCount ?? n;
      }
      out.push({ rule: r.name, eligible: n, deleted });
    }
    if (confirm) {
      await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,NULL,$4::jsonb,$5)',
        [admin, 'retention_run', 'database', JSON.stringify(out), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
    }
    return { ok: true, data: { confirmed: confirm, rules: out } };
  });

  /** Crash diagnostics: the traces the app uploaded, newest first. */
  app.get<{ Querystring: { limit?: string; kind?: string } }>('/v1/admin/crashes', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    const limit = Math.min(Math.max(Number(req.query.limit) || 50, 1), 200);
    const kind = req.query.kind && /^[a-z_]{1,20}$/.test(req.query.kind) ? req.query.kind : null;
    const p: unknown[] = [];
    let where = '';
    if (kind) { p.push(kind); where = 'WHERE kind=$1'; }
    const rows = (await db.query(`SELECT id, kind, app_version, android_sdk, created_at, left(trace, 120) preview, length(trace) size FROM crash_reports ${where} ORDER BY created_at DESC LIMIT ${limit}`, p)).rows;
    return { ok: true, data: { count: rows.length, rows: rows.map((r) => ({ id: r.id, kind: r.kind, appVersion: r.app_version, androidSdk: r.android_sdk, createdAt: r.created_at, preview: r.preview, size: r.size })) } };
  });

  app.get<{ Params: { id: string } }>('/v1/admin/crashes/:id', async (req, reply) => {
    if (!(await authed(req, reply))) return;
    if (!/^\d{1,19}$/.test(req.params.id)) return fail(reply, 404, 'not_found', 'Not found');   // bigserial id
    const r = (await db.query('SELECT id, kind, app_version, android_sdk, trace, created_at FROM crash_reports WHERE id=$1', [req.params.id])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Not found');
    return { ok: true, data: { id: r.id, kind: r.kind, appVersion: r.app_version, androidSdk: r.android_sdk, createdAt: r.created_at, trace: r.trace } };
  });

  app.get('/admin', async (_req, reply) => {
    reply.header('Content-Type', 'text/html; charset=utf-8');
    reply.header('Content-Security-Policy',
      "default-src 'none'; script-src 'self' 'unsafe-inline' https://accounts.google.com; style-src 'self' 'unsafe-inline'; img-src 'self' data: https://*.googleusercontent.com; connect-src 'self'; frame-src https://accounts.google.com; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
    return CONSOLE_HTML.replace('__CLIENT_ID__', cfg.GOOGLE_WEB_CLIENT_ID ?? '');
  });
}

/** One page, no build step: it ships with the server and costs nothing to host. */
const CONSOLE_HTML = `<!doctype html>
<html lang="ar" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>مرحبا — لوحة التحكم</title>
<style>
:root{--ink:#2E1533;--card:#FBF3DE;--purple:#5C2C8C;--gold:#FFC22E;--danger:#B3263E}
*{box-sizing:border-box}
body{margin:0;font-family:system-ui,-apple-system,"Segoe UI",sans-serif;background:#241032;color:#F7EFE2}
.wrap{max-width:960px;margin:0 auto;padding:24px 18px 60px}
h1{font-size:22px;margin:0 0 4px}
.sub{opacity:.7;font-size:13px;margin-bottom:20px}
.card{background:var(--card);color:var(--ink);border:2.5px solid var(--ink);border-radius:20px;padding:16px;box-shadow:5px 5px 0 var(--ink);margin-bottom:16px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:10px}
.k{font-size:12px;opacity:.65}
.v{font-size:22px;font-weight:800}
.row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
button{font:inherit;font-weight:700;border:2.5px solid var(--ink);border-radius:999px;background:var(--gold);color:var(--ink);padding:9px 16px;cursor:pointer}
button.ghost{background:transparent}
table{width:100%;border-collapse:collapse;font-size:13px}
th,td{text-align:right;padding:7px 6px;border-bottom:1px solid rgba(46,21,51,.15)}
th{font-size:12px;opacity:.7}
.pill{display:inline-block;padding:2px 9px;border-radius:999px;background:var(--purple);color:#fff;font-size:11px}
.err{color:var(--danger);font-weight:700}
.hide{display:none}
.tab{background:transparent}
.tab.on{background:var(--purple);color:#fff}
select,input{font:inherit;padding:8px 10px;border:2px solid var(--ink);border-radius:999px;background:#fff;color:var(--ink)}
#rList tbody tr,#aList tbody tr{cursor:pointer}
#rList tbody tr:hover,#aList tbody tr:hover{background:rgba(92,44,140,.08)}
#who{font-size:13px;opacity:.85}
</style></head><body>
<div class="wrap">
  <h1>لوحة تحكم مرحبا</h1>
  <div class="sub">للمالك فقط. الدخول بحساب Google المصرّح له.</div>

  <div class="card" id="loginCard">
    <div class="row"><div>
      <div class="k">الدخول</div>
      <div class="v" style="font-size:16px">سجّل بحساب apps.novyra</div>
    </div></div>
    <div id="gbtn" style="margin-top:12px"></div>
    <div id="loginErr" class="err" style="margin-top:8px"></div>
  </div>

  <div id="panel" class="hide">
    <div id="alertBox" class="card hide"></div>
    <div class="card">
      <div class="row" style="justify-content:space-between">
        <div id="who"></div>
        <div class="row"><button class="ghost" id="refresh">تحديث</button><button class="ghost" id="out">خروج</button></div>
      </div>
    </div>
    <div class="card">
      <div class="k">حالة الخدمة</div>
      <div class="grid" id="health" style="margin-top:10px"></div>
      <div class="k" id="checked" style="margin-top:10px"></div>
    </div>
    <div class="card">
      <div class="row" style="gap:8px;margin-bottom:6px">
        <button class="tab" data-tab="users">المستخدمون</button>
        <button class="tab" data-tab="reports">البلاغات</button>
        <button class="tab" data-tab="appeals">الاستئنافات</button>
        <button class="tab" data-tab="data">البيانات</button>
        <button class="tab" data-tab="posts">بلاغات المنشورات</button>
        <button class="tab" data-tab="crashes">الانهيارات</button>
        <button class="tab" data-tab="more">نظرة عامة وإعدادات</button>
        <button class="tab" data-tab="logs">السجلات</button>
      </div>

      <div id="tab-users">
        <div class="row" style="margin-bottom:8px">
          <input id="uQ" placeholder="بحث بالاسم" style="font:inherit;padding:8px 10px;border:2px solid var(--ink);border-radius:999px;background:#fff;color:var(--ink);max-width:160px">
          <select id="uStatus"><option value="">كل الحالات</option><option value="active">نشط</option><option value="suspended">معلّق</option><option value="banned">محظور</option><option value="deleted">محذوف</option></select>
          <select id="uLimit"><option value="25">٢٥</option><option value="50">٥٠</option><option value="100">١٠٠</option></select>
          <button id="uLoad">تحميل</button>
        </div>
        <div id="uDetail" class="hide" style="margin:10px 0;border-top:2px dashed rgba(46,21,51,.3);padding-top:10px"></div>
        <table id="users"><thead><tr><th>الاسم</th><th>الدولة</th><th>الجنس</th><th>التسجيل</th></tr></thead><tbody></tbody></table>
      </div>

      <div id="tab-reports" class="hide">
        <div class="row" style="margin-bottom:8px">
          <select id="rStatus"><option value="pending">معلّقة</option><option value="in_review">قيد المراجعة</option><option value="escalated">مصعّدة</option><option value="resolved">محلولة</option><option value="all">الكل</option></select>
          <input id="rQ" placeholder="رقم البلاغ (مرجع)" style="font:inherit;padding:8px 10px;border:2px solid var(--ink);border-radius:999px;background:#fff;color:var(--ink);max-width:180px">
          <button id="rLoad">تحميل</button>
        </div>
        <table id="rList"><thead><tr><th>المرجع</th><th>الفئة</th><th>الحالة</th><th>الأولوية</th><th>التاريخ</th></tr></thead><tbody></tbody></table>
        <div id="rDetail" class="hide" style="margin-top:14px;border-top:2px dashed rgba(46,21,51,.3);padding-top:12px">
          <div id="rInfo"></div>
          <div id="rTrail" class="k" style="margin-top:8px"></div>
          <textarea id="rNote" placeholder="سبب الإجراء (مطلوب عند الرفض أو الحظر)" rows="2" style="width:100%;margin-top:8px;font:inherit;padding:8px;border:2px solid var(--ink);border-radius:12px;background:#fff;color:var(--ink)"></textarea>
          <div class="row" style="margin-top:8px">
            <button data-act="assign">تعيين لي</button>
            <button data-act="resolve">حلّ</button>
            <button data-act="escalate" class="ghost">تصعيد</button>
            <button data-act="reject" class="ghost">رفض</button>
          </div>
          <div class="row" style="margin-top:8px">
            <button data-sanction="warning" class="ghost">تحذير</button>
            <button data-sanction="matching_restriction" class="ghost">منع مطابقة ٢٤ س</button>
            <button data-sanction="suspension" class="ghost">تعليق ٧ أيام</button>
            <button data-sanction="ban">حظر</button>
          </div>
          <div id="rMsg" class="k" style="margin-top:8px"></div>
        </div>
      </div>

      <div id="tab-data" class="hide">
        <div class="k">تصدير جدول (أحدث ٥٠٠٠ صف)</div>
        <div class="row" style="margin:8px 0">
          <select id="exTable">
            <option value="users">المستخدمون</option><option value="posts">المنشورات</option>
            <option value="reports">البلاغات</option><option value="sessions">الجلسات</option>
            <option value="crash_reports">تقارير الانهيار</option><option value="user_sanctions">العقوبات</option>
            <option value="audit_logs">سجل الإدارة</option>
          </select>
          <button data-export="json">JSON</button>
          <button data-export="csv" class="ghost">CSV</button>
        </div>
        <div class="k" style="margin-top:14px">نسخة احتياطية كاملة (كل الجداول، مضغوطة)</div>
        <div class="row" style="margin-top:8px"><button id="backup">تنزيل النسخة</button></div>
        <div id="dMsg" class="k" style="margin-top:8px"></div>
      </div>

      <div id="tab-posts" class="hide">
        <div class="k">منشورات عليها بلاغات (الأكثر بلاغاً أولاً)</div>
        <table id="pList"><thead><tr><th>الوصف</th><th>صاحب المنشور</th><th>بلاغات</th><th>مخفي</th></tr></thead><tbody></tbody></table>
        <div id="pDetail" class="hide" style="margin-top:12px">
          <img id="pPhoto" alt="صورة المنشور" style="max-width:100%;border:2.5px solid var(--ink);border-radius:14px">
          <textarea id="pReason" placeholder="سبب الإخفاء (إلزامي)" rows="2" style="width:100%;margin-top:8px;font:inherit;padding:8px;border:2px solid var(--ink);border-radius:12px;background:#fff;color:var(--ink)"></textarea>
          <div class="row" style="margin-top:8px"><button id="pHide">إخفاء المنشور</button><button id="pRelease">نشر المنشور (موقوف للمراجعة)</button></div>
          <div id="pMsg" class="k" style="margin-top:8px"></div>
        </div>
        <div class="k" style="margin-top:16px">سياسة الاحتفاظ — معاينة أولاً</div>
        <div class="row" style="margin-top:8px"><button id="retPreview" class="ghost">معاينة</button><button id="retRun" class="ghost">تنفيذ الحذف</button></div>
        <div id="retMsg" class="k" style="margin-top:8px"></div>
      </div>

      <div id="tab-crashes" class="hide">
        <div class="row" style="margin-bottom:8px">
          <select id="cKind"><option value="">الكل</option><option value="crash">انهيار</option><option value="event">حدث</option></select>
          <button id="cLoad">تحميل</button>
        </div>
        <table id="cList"><thead><tr><th>النوع</th><th>النسخة</th><th>أندرويد</th><th>الوقت</th><th>الحجم</th></tr></thead><tbody></tbody></table>
        <pre id="cTrace" class="hide" style="white-space:pre-wrap;direction:ltr;text-align:left;font-size:11px;max-height:320px;overflow:auto;background:#fff;color:var(--ink);border:2px solid var(--ink);border-radius:12px;padding:10px;margin-top:10px"></pre>
      </div>

      <div id="tab-more" class="hide">
        <div class="k">التقرير اليومي</div>
        <div class="grid" id="dailyGrid" style="margin:8px 0 10px"></div>
        <div class="row" style="margin-bottom:14px">
          <button id="dailyCopy">نسخ التقرير كنص</button>
          <span id="dailyMsg" class="k"></span>
        </div>
        <div class="k">نظرة عامة</div>
        <div class="grid" id="ovGrid" style="margin:8px 0 16px"></div>
        <div class="k">إعدادات النظام</div>
        <table id="setList"><thead><tr><th>المفتاح</th><th>القيمة</th><th>آخر تحديث</th></tr></thead><tbody></tbody></table>
        <div class="k" style="margin-top:16px">ملاحظات المشرف (على بلاغ أو مستخدم)</div>
        <div class="row" style="margin-top:8px">
          <input id="nType" placeholder="user / report" style="max-width:120px">
          <input id="nId" placeholder="المعرّف" style="max-width:260px">
          <input id="nText" placeholder="الملاحظة" style="max-width:260px">
          <button id="nAdd">إضافة</button>
        </div>
        <div id="nMsg" class="k" style="margin-top:8px"></div>
      </div>

      <div id="tab-logs" class="hide">
        <div class="k">أخطاء السيرفر (آخر ١٠٠)</div>
        <table id="logList"><thead><tr><th>الوقت</th><th>النوع</th><th>المسار</th><th>الحالة</th><th>الرسالة</th></tr></thead><tbody></tbody></table>
        <div class="k" style="margin-top:14px">سجل الإدارة (audit)</div>
        <table id="auditList"><thead><tr><th>الوقت</th><th>الإجراء</th><th>الهدف</th></tr></thead><tbody></tbody></table>
      </div>

      <div id="tab-appeals" class="hide">
        <table id="aList"><thead><tr><th>الحالة</th><th>المستخدم</th><th>السبب</th><th>التاريخ</th></tr></thead><tbody></tbody></table>
        <div id="aDetail" class="hide" style="margin-top:12px">
          <div id="aInfo"></div>
          <textarea id="aNote" placeholder="ملاحظة القرار" rows="2" style="width:100%;margin-top:8px;font:inherit;padding:8px;border:2px solid var(--ink);border-radius:12px;background:#fff;color:var(--ink)"></textarea>
          <div class="row" style="margin-top:8px"><button data-decide="true">قبول</button><button data-decide="false" class="ghost">رفض</button></div>
          <div id="aMsg" class="k" style="margin-top:8px"></div>
        </div>
      </div>
    </div>
  </div>
</div>
<script src="https://accounts.google.com/gsi/client" async defer></script>
<script>
let token = sessionStorage.getItem('merhaba_admin_token') || null;
const $ = (s) => document.querySelector(s);
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
// Gender comes from the app as male/female; the console speaks Arabic.
const gLabel = (g) => (g === 'male' ? 'ذكر' : g === 'female' ? 'أنثى' : (g ? String(g) : '—'));
function show(html, cls) { $('#loginErr').className = cls || 'err'; $('#loginErr').innerHTML = html; }

async function api(path, opts) {
  const r = await fetch(path, Object.assign({ headers: { 'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json' } }, opts || {}));
  const j = await r.json().catch(() => null);
  if (!r.ok) throw new Error((j && j.error && j.error.message) || ('HTTP ' + r.status));
  return j.data;
}

async function load() {
  const h = await api('/v1/admin/health');
  const cells = [
    ['مستخدمون', h.users], ['جدد اليوم', h.usersToday], ['منشورات', h.posts],
    ['بلاغات مفتوحة', h.reportsPending], ['انهيارات ٢٤ س', h.crashes24h],
    ['زمن القاعدة', h.dbLatencyMs + ' ms'], ['الذاكرة', h.rssMb + ' MB'],
    ['يعمل منذ', Math.round(h.uptimeSeconds / 60) + ' د']
  ];
  $('#health').innerHTML = cells.map(([k, v]) => '<div><div class="k">' + k + '</div><div class="v">' + esc(v) + '</div></div>').join('');
  $('#checked').textContent = 'آخر فحص: ' + new Date(h.checkedAt).toLocaleString('ar') + (h.version ? ' · نسخة ' + h.version : '');
  // The one number that needs a human: pending reports. Say it loudly above everything.
  const alertBox = document.getElementById('alertBox');
  if (h.reportsPending > 0) {
    alertBox.className = 'card';
    alertBox.style.background = h.reportsPending >= 5 ? '#F7C9D2' : '#FFE9B8';
    alertBox.innerHTML = '<b>' + esc(h.reportsPending) + '</b> بلاغ بانتظار المراجعة' + (h.reportsPending >= 5 ? ' — العدد مرتفع، راجعها الآن.' : '.');
    alertBox.classList.remove('hide');
  } else { alertBox.classList.add('hide'); }
  const u = await api('/v1/admin/users?limit=15');
  const rows = (Array.isArray(u) ? u : (u.users || u.items || [])).map((x) => '<tr><td>' + esc(x.displayName || x.display_name || '—') + '</td><td>' + esc(x.country || '—') + '</td><td>' + esc(gLabel(x.gender)) + '</td><td>' + esc((x.createdAt || x.created_at || '').slice(0, 10)) + '</td></tr>');
  $('#users tbody').innerHTML = rows.join('') || '<tr><td colspan="4" class="k">لا مستخدمين بعد</td></tr>';
}

async function signIn(resp) {
  try {
    const r = await fetch('/v1/admin/google', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ credential: resp.credential }) });
    const j = await r.json();
    if (!r.ok) throw new Error((j.error && j.error.message) || 'تعذر الدخول');
    token = j.data.token;
    sessionStorage.setItem('merhaba_admin_token', token);
    $('#loginCard').classList.add('hide');
    $('#panel').classList.remove('hide');
    $('#who').innerHTML = '<span class="pill">' + esc(j.data.email) + '</span>';
    tab('users');
    await load();
    await loadUsers().catch(() => {});
    await loadCrashes().catch(() => {});
    await loadMore().catch(() => {});
    await loadReports().catch(() => {});
    await loadAppeals().catch(() => {});
    await loadPostReports().catch(() => {});
    await loadLogs().catch(() => {});
  } catch (e) { show(esc(e.message)); }
}

let currentReport = null, currentAppeal = null;
function tab(name) {
  for (const n of ['users', 'reports', 'appeals', 'data', 'posts', 'crashes', 'more', 'logs']) document.getElementById('tab-' + n).classList.toggle('hide', n !== name);
  document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('on', b.dataset.tab === name));
}
document.querySelectorAll('.tab').forEach((b) => b.onclick = () => tab(b.dataset.tab));

async function loadReports() {
  const st = $('#rStatus').value, q = $('#rQ').value.trim();
  const r = await api('/v1/admin/reports?status=' + encodeURIComponent(st) + (q ? '&q=' + encodeURIComponent(q) : ''));
  const rows = (r.reports || r.items || r) || [];
  const list = Array.isArray(rows) ? rows : [];
  $('#rList tbody').innerHTML = list.map((x) =>
    '<tr data-id="' + esc(x.id) + '"><td>' + esc(x.reference) + '</td><td>' + esc(x.category) + '</td><td>' + esc(x.status) + '</td><td>' + esc(x.priority) + '</td><td>' + esc(String(x.createdAt).slice(0, 10)) + '</td></tr>'
  ).join('') || '<tr><td colspan="5" class="k">لا بلاغات بهذه الحالة</td></tr>';
  $('#rList tbody').querySelectorAll('tr[data-id]').forEach((tr) => tr.onclick = () => openReport(tr.dataset.id));
}

async function openReport(id) {
  const d = await api('/v1/admin/reports/' + id);
  currentReport = d;
  $('#rDetail').classList.remove('hide');
  $('#rInfo').innerHTML = '<div class="v" style="font-size:15px">' + esc(d.reference || id) + ' · ' + esc(d.category) + '</div>' +
    '<div class="k" style="margin-top:6px">المُبلَّغ عنه: <b>' + esc(d.reported && d.reported.displayName) + '</b> · بلاغات ضده: ' + esc(d.reportedHistory && d.reportedHistory.reportsAgainst) + ' · عقوبات سابقة: ' + esc(d.reportedHistory && d.reportedHistory.sanctions) + '</div>' +
    (d.description ? '<div style="margin-top:6px">' + esc(d.description) + '</div>' : '') +
    (d.session ? '<div class="k" style="margin-top:6px">جلسة: ' + esc(d.session.status) + ' · انتهت: ' + esc(d.session.endReason || '—') + '</div>' : '') +
    (d.hasEvidence ? '<div style="margin-top:8px"><div class="k">لقطة من المكالمة:</div><img alt="frame" style="max-width:320px;border:2px solid var(--ink);border-radius:12px;margin-top:4px" src="/v1/admin/reports/' + encodeURIComponent(id) + '/frame"></div>' : '<div class="k" style="margin-top:6px">بلا لقطة</div>');
  $('#rNote').value = '';
  $('#rMsg').textContent = '';
  loadTrail(id);
}

/** Who opened this report, what each moderator did, and every note they left, oldest first. */
async function loadTrail(id) {
  const box = $('#rTrail');
  box.textContent = '…';
  try {
    const h = await api('/v1/admin/reports/' + id + '/history');
    const rows = [];
    for (const x of (h.audit || [])) rows.push({ at: x.at, who: x.by || '—', what: ACTION_LABEL[x.action] || x.action });
    for (const x of (h.notes || [])) rows.push({ at: x.at, who: x.by || '—', what: 'ملاحظة: ' + x.note });
    rows.sort((a, b) => String(a.at).localeCompare(String(b.at)));
    box.innerHTML = rows.length
      ? '<div style="margin-bottom:4px">سجل البلاغ:</div>' + rows.map((r) =>
          '<div>' + esc(String(r.at).slice(0, 16).replace('T', ' ')) + ' · ' + esc(r.who) + ' · ' + esc(r.what) + '</div>').join('')
      : '';
  } catch (e) { box.textContent = 'تعذّر تحميل السجل'; }
}

const ACTION_LABEL = {
  report_viewed: 'فتح البلاغ',
  report_assign: 'أسنده لنفسه (قيد المراجعة)',
  report_resolve: 'عالجه',
  report_reject: 'رفضه',
  report_escalate: 'صعّده',
};

document.querySelectorAll('[data-act]').forEach((b) => b.onclick = async () => {
  if (!currentReport) return;
  const act = b.dataset.act, note = $('#rNote').value.trim();
  try {
    await api('/v1/admin/reports/' + currentReport.id + '/' + act, { method: 'POST', body: JSON.stringify({ reason: note }) });
    $('#rMsg').textContent = 'تم: ' + act;
    await loadReports();
  } catch (e) { $('#rMsg').textContent = 'خطأ: ' + e.message; }
});

document.querySelectorAll('[data-sanction]').forEach((b) => b.onclick = async () => {
  if (!currentReport) return;
  const type = b.dataset.sanction, note = $('#rNote').value.trim();
  if (!note) { $('#rMsg').textContent = 'اكتب سبب العقوبة أولاً'; return; }
  const payload = { type, reason: note };
  if (type === 'matching_restriction') payload.hours = 24;
  if (type === 'suspension') payload.hours = 24 * 7;
  try {
    await api('/v1/admin/users/' + currentReport.reported.id + '/sanction', { method: 'POST', body: JSON.stringify(payload) });
    $('#rMsg').textContent = 'تم تطبيق: ' + type;
  } catch (e) { $('#rMsg').textContent = 'خطأ: ' + e.message; }
});

async function loadAppeals() {
  const r = await api('/v1/admin/appeals');
  const list = Array.isArray(r) ? r : (r.appeals || []);
  $('#aList tbody').innerHTML = list.map((x) =>
    '<tr data-id="' + esc(x.id) + '"><td>' + esc(x.status) + '</td><td>' + esc(x.displayName || x.userId || '') + '</td><td>' + esc((x.message || '').slice(0, 60)) + '</td><td>' + esc(String(x.createdAt || '').slice(0, 10)) + '</td></tr>'
  ).join('') || '<tr><td colspan="4" class="k">لا استئنافات</td></tr>';
  $('#aList tbody').querySelectorAll('tr[data-id]').forEach((tr) => tr.onclick = () => openAppeal(tr.dataset.id));
}

async function openAppeal(id) {
  const d = await api('/v1/admin/appeals/' + id);
  currentAppeal = d;
  $('#aDetail').classList.remove('hide');
  $('#aInfo').innerHTML = '<div class="v" style="font-size:15px">استئناف ' + esc(d.status) + '</div><div style="margin-top:6px">' + esc(d.message || '') + '</div>';
  $('#aMsg').textContent = '';
}

document.querySelectorAll('[data-decide]').forEach((b) => b.onclick = async () => {
  if (!currentAppeal) return;
  try {
    await api('/v1/admin/appeals/' + currentAppeal.id + '/decide', { method: 'POST', body: JSON.stringify({ accept: b.dataset.decide === 'true', note: $('#aNote').value.trim() }) });
    $('#aMsg').textContent = 'تم تسجيل القرار';
    await loadAppeals();
  } catch (e) { $('#aMsg').textContent = 'خطأ: ' + e.message; }
});

async function download(path, fallbackName) {
  const r = await fetch(path, { headers: { 'Authorization': 'Bearer ' + token } });
  if (!r.ok) throw new Error('HTTP ' + r.status);
  const blob = await r.blob();
  const cd = r.headers.get('content-disposition') || '';
  const m = /filename="([^"]+)"/.exec(cd);
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = m ? m[1] : fallbackName;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 4000);
}

document.querySelectorAll('[data-export]').forEach((b) => b.onclick = async () => {
  const t = $('#exTable').value, f = b.dataset.export;
  $('#dMsg').textContent = 'جاري التحضير…';
  try { await download('/v1/admin/export/' + t + '?format=' + f, 'merhaba-' + t + '.' + f); $('#dMsg').textContent = 'تم التنزيل: ' + t; }
  catch (e) { $('#dMsg').textContent = 'خطأ: ' + e.message; }
});

$('#backup').onclick = async () => {
  $('#dMsg').textContent = 'جاري تجهيز النسخة…';
  try { await download('/v1/admin/backup', 'merhaba-backup.json.gz'); $('#dMsg').textContent = 'تم تنزيل النسخة الاحتياطية'; }
  catch (e) { $('#dMsg').textContent = 'خطأ: ' + e.message; }
};

let currentPost = null;
async function loadPostReports() {
  const r = await api('/v1/admin/post-reports');
  const list = r.posts || [];
  $('#pList tbody').innerHTML = list.map((x) =>
    '<tr data-id="' + esc(x.id) + '"><td>' + esc((x.caption || '—').slice(0, 40)) + '</td><td>' + esc(x.ownerName || '—') + '</td><td>' + esc(x.reports) + '</td><td>' + (x.hidden ? 'نعم' : 'لا') + '</td></tr>'
  ).join('') || '<tr><td colspan="4" class="k">لا توجد منشورات عليها بلاغات</td></tr>';
  $('#pList tbody').querySelectorAll('tr[data-id]').forEach((tr) => tr.onclick = () => openPost(tr.dataset.id));
}

async function openPost(id) {
  currentPost = id;
  $('#pDetail').classList.remove('hide');
  $('#pMsg').textContent = '';
  $('#pReason').value = '';
  const img = $('#pPhoto');
  const r = await fetch('/v1/admin/post-reports/' + id + '/photo', { headers: { 'Authorization': 'Bearer ' + token } });
  if (r.ok) { img.src = URL.createObjectURL(await r.blob()); img.style.display = 'block'; }
  else { img.removeAttribute('src'); img.style.display = 'none'; $('#pMsg').textContent = 'الصورة غير متاحة'; }
}

$('#pHide').onclick = async () => {
  if (!currentPost) return;
  const reason = $('#pReason').value.trim();
  if (!reason) { $('#pMsg').textContent = 'اكتب السبب أولاً'; return; }
  try {
    await api('/v1/admin/posts/' + currentPost + '/hide', { method: 'POST', body: JSON.stringify({ reason }) });
    $('#pMsg').textContent = 'تم إخفاء المنشور';
    await loadPostReports();
  } catch (e) { $('#pMsg').textContent = 'خطأ: ' + e.message; }
};

$('#pRelease').onclick = async () => {
  if (!currentPost) return;
  try {
    await api('/v1/admin/posts/' + currentPost + '/release', { method: 'POST', body: JSON.stringify({}) });
    $('#pMsg').textContent = 'تم نشر المنشور';
    await loadPostReports();
  } catch (e) { $('#pMsg').textContent = 'خطأ: ' + e.message; }
};

async function retention(confirm) {
  try {
    const r = await api('/v1/admin/retention', { method: 'POST', body: JSON.stringify({ confirm }) });
    $('#retMsg').innerHTML = r.rules.map((x) => esc(x.rule) + ': مؤهل ' + esc(x.eligible) + (confirm ? ' · محذوف ' + esc(x.deleted) : '')).join('<br>');
  } catch (e) { $('#retMsg').textContent = 'خطأ: ' + e.message; }
}
$('#retPreview').onclick = () => retention(false);
$('#retRun').onclick = () => retention(true);

async function loadUsers() {
  const q = $('#uQ').value.trim(), st = $('#uStatus').value, lim = $('#uLimit').value;
  const qs = '/v1/admin/users?limit=' + lim + (q ? '&q=' + encodeURIComponent(q) : '') + (st ? '&status=' + encodeURIComponent(st) : '');
  const u = await api(qs);
  const list = Array.isArray(u) ? u : (u.users || []);
  $('#users tbody').innerHTML = list.map((x) =>
    '<tr data-id="' + esc(x.id) + '"><td>' + esc(x.displayName || '—') + '</td><td>' + esc(x.country || '—') + '</td><td>' + esc(gLabel(x.gender)) + '</td><td>' + esc(String(x.createdAt || '').slice(0, 10)) + '</td></tr>'
  ).join('') || '<tr><td colspan="4" class="k">لا نتائج</td></tr>';
  $('#users tbody').querySelectorAll('tr[data-id]').forEach((tr) => tr.onclick = () => openUser(tr.dataset.id));
}

async function openUser(id) {
  const d = await api('/v1/admin/users/' + id);
  const san = (d.sanctions || []).map((s) => esc(s.sanction_type || s.type) + ' — ' + esc(s.reason || '')).join('<br>') || 'لا توجد عقوبات';
  $('#uDetail').classList.remove('hide');
  $('#uDetail').innerHTML = '<div class="v" style="font-size:15px">' + esc(d.displayName || id) + '</div>' +
    '<div class="k">الحالة: ' + esc(d.status || '—') + ' · البلد: ' + esc(d.country || '—') + ' · بلاغات ضده: ' + esc(d.reportsAgainst ?? '—') + '</div>' +
    '<div class="k" style="margin-top:6px">العقوبات:<br>' + san + '</div>';
}

async function loadCrashes() {
  const k = $('#cKind').value;
  const r = await api('/v1/admin/crashes' + (k ? '?kind=' + k : ''));
  const list = r.rows || [];
  $('#cList tbody').innerHTML = list.map((x) =>
    '<tr data-id="' + esc(x.id) + '"><td>' + esc(x.kind) + '</td><td>' + esc(x.appVersion || '') + '</td><td>' + esc(x.androidSdk ?? '') + '</td><td>' + esc(new Date(x.createdAt).toLocaleString('ar')) + '</td><td>' + esc(x.size) + '</td></tr>'
  ).join('') || '<tr><td colspan="5" class="k">لا توجد تقارير</td></tr>';
  $('#cList tbody').querySelectorAll('tr[data-id]').forEach((tr) => tr.onclick = async () => {
    try {
      const d = await api('/v1/admin/crashes/' + tr.dataset.id);
      const pre = $('#cTrace');
      pre.textContent = (d.kind + ' · app ' + d.appVersion + ' · SDK ' + d.androidSdk + '\\n\\n' + d.trace);
      pre.classList.remove('hide');
    } catch (e) { $('#cTrace').textContent = 'خطأ: ' + e.message; $('#cTrace').classList.remove('hide'); }
  });
}

async function loadMore() {
  const o = await api('/v1/admin/overview');
  const cells = [['مستخدمون', o.totalUsers], ['نشطون ٢٤س', o.activeUsers24h], ['متصلون الآن', o.onlineUsers ?? '—'],
    ['جلسات نشطة', o.activeSessions], ['جلسات اليوم', o.sessionsToday], ['متوسط المدة', (o.avgSessionSeconds ?? '—') + ' ث'],
    ['نجاح المطابقة', (o.matchingSuccessRate ?? '—') + '٪'], ['بلاغات معلّقة', o.reportsAwaitingReview]];
  $('#ovGrid').innerHTML = cells.map(([k, v]) => '<div><div class="k">' + k + '</div><div class="v">' + esc(v) + '</div></div>').join('');
  try {
    const d = await api('/v1/admin/daily');
    // the API returns Postgres-shaped keys (all lowercase); accept both shapes
    const g = (o, k) => { const v = o[k] !== undefined ? o[k] : o[k.toLowerCase()]; return v === undefined || v === null ? '—' : v; };
    const u = d.users || {}, se = d.sessions || {}, c = d.content || {}, i = d.issues || {};
    const cells2 = [['مستخدمون', g(u, 'total')], ['جدد ٢٤س', g(u, 'new24')], ['نشطون ٢٤س', g(u, 'active24')],
      ['جلسات اليوم', g(se, 'today')], ['متوسط المدة', g(se, 'avgSeconds') + ' ث'], ['فاشلة ٢٤س', g(se, 'failed24')],
      ['منشورات ٢٤س', g(c, 'posts24')], ['رسائل ٢٤س', g(c, 'messages24')],
      ['بلاغات مفتوحة', g(i, 'reportsOpen')], ['انهيارات ٢٤س', g(i, 'crashes24')], ['حذف معلّق', g(u, 'pendingDeletion')]];
    $('#dailyGrid').innerHTML = cells2.map(([k, v]) => '<div><div class="k">' + k + '</div><div class="v">' + esc(v) + '</div></div>').join('');
    const N = String.fromCharCode(10);
    const vb = (d.crashesByVersion || []).map((v) => v.app_version + ':' + v.n).join(' · ');
    window.__dailyText = 'تقرير مرحبا — ' + new Date(d.generatedAt).toLocaleString('ar') + N
      + 'مستخدمون: ' + g(u, 'total') + ' (جدد ٢٤س ' + g(u, 'new24') + ' · نشطون ' + g(u, 'active24') + ')' + N
      + 'جلسات اليوم: ' + g(se, 'today') + ' · متوسط ' + g(se, 'avgSeconds') + ' ث · فاشلة ٢٤س ' + g(se, 'failed24') + N
      + 'محتوى ٢٤س: منشورات ' + g(c, 'posts24') + ' · تعليقات ' + g(c, 'comments24') + ' · رسائل ' + g(c, 'messages24') + N
      + 'بلاغات مفتوحة: ' + g(i, 'reportsOpen') + ' (٢٤س ' + g(i, 'reports24') + ') · انهيارات ٢٤س: ' + g(i, 'crashes24') + (vb ? ' (' + vb + ')' : '');
  } catch (e) { $('#dailyGrid').innerHTML = '<div class="k">تعذّر تحميل التقرير اليومي</div>'; }
  const st = await api('/v1/admin/settings');
  const list = Array.isArray(st) ? st : [];
  $('#setList tbody').innerHTML = list.map((x) =>
    '<tr><td>' + esc(x.key) + (x.critical ? ' ⚠' : '') + '</td><td style="direction:ltr;text-align:left">' + esc(x.value == null ? '—' : JSON.stringify(x.value)) + '</td><td>' + esc(String(x.updatedAt || '').slice(0, 10)) + '</td></tr>'
  ).join('') || '<tr><td colspan="3" class="k">لا إعدادات</td></tr>';
}

$('#dailyCopy').onclick = async () => {
  try { await navigator.clipboard.writeText(window.__dailyText || ''); $('#dailyMsg').textContent = 'تم النسخ'; }
  catch { $('#dailyMsg').textContent = 'ما اننسخ — انسخه من الشبكة فوق'; }
};
$('#uLoad').onclick = () => loadUsers().catch((e) => show(esc(e.message)));
$('#cLoad').onclick = () => loadCrashes().catch((e) => show(esc(e.message)));
$('#nAdd').onclick = async () => {
  try {
    await api('/v1/admin/notes', { method: 'POST', body: JSON.stringify({ targetType: $('#nType').value.trim(), targetId: $('#nId').value.trim(), note: $('#nText').value.trim() }) });
    $('#nMsg').textContent = 'تمت الإضافة';
  } catch (e) { $('#nMsg').textContent = 'خطأ: ' + e.message; }
};

async function loadLogs() {
  const l = await api('/v1/admin/logs?limit=100');
  $('#logList tbody').innerHTML = (l.lines || []).map((x) =>
    '<tr><td>' + esc(new Date(x.at).toLocaleString('ar')) + '</td><td>' + esc(x.level) + '</td><td>' + esc(x.url) + '</td><td>' + esc(x.status) + '</td><td>' + esc(x.message) + '</td></tr>'
  ).join('') || '<tr><td colspan="5" class="k">لا توجد أخطاء مسجّلة</td></tr>';
  const a = await api('/v1/admin/audit?limit=50');
  $('#auditList tbody').innerHTML = (a.entries || []).map((x) =>
    '<tr><td>' + esc(new Date(x.at).toLocaleString('ar')) + '</td><td>' + esc(x.action) + '</td><td>' + esc(x.targetType || '') + '</td></tr>'
  ).join('') || '<tr><td colspan="3" class="k">لا سجلات</td></tr>';
}

$('#rLoad').onclick = () => loadReports().catch((e) => show(esc(e.message)));
$('#rStatus').onchange = () => loadReports().catch(() => {});

async function restore() {
  if (!token) return false;
  try {
    const r = await fetch('/v1/admin/session', { headers: { 'Authorization': 'Bearer ' + token } });
    if (!r.ok) { token = null; sessionStorage.removeItem('merhaba_admin_token'); return false; }
    $('#loginCard').classList.add('hide');
    $('#panel').classList.remove('hide');
    $('#who').innerHTML = '<span class="pill">جلسة محفوظة</span>';
    tab('users');
    await load(); await loadUsers().catch(() => {}); await loadReports().catch(() => {});
    await loadAppeals().catch(() => {}); await loadPostReports().catch(() => {});
    await loadCrashes().catch(() => {}); await loadMore().catch(() => {}); await loadLogs().catch(() => {});
    return true;
  } catch { return false; }
}
restore();

let bootTries = 0;
function boot() {
  bootTries++;
  const id = window.google && window.google.accounts && window.google.accounts.id;
  // The GIS script is async: window.google can exist before accounts.id is ready, and a throw here
  // used to leave the page with no sign-in button at all.
  if (!id) {
    if (bootTries < 40) setTimeout(boot, 250);
    else show('تعذّر تحميل زر جوجل. حدّث الصفحة.');
    return;
  }
  try {
    id.initialize({ client_id: '__CLIENT_ID__', callback: signIn });
    id.renderButton($('#gbtn'), { theme: 'filled_black', size: 'large', text: 'signin_with', locale: 'ar' });
  } catch (e) {
    if (bootTries < 40) setTimeout(boot, 250);
    else show('تعذّر تهيئة تسجيل الدخول: ' + e.message);
  }
}
boot();
$('#refresh').onclick = () => { load().catch((e) => show(esc(e.message))); loadLogs().catch(() => {}); };
$('#out').onclick = () => { token = null; sessionStorage.removeItem('merhaba_admin_token'); location.reload(); };
</script>
<div class="k" style="margin-top:18px;padding:0 16px 24px">صفحات عامة: <a href="/privacy" target="_blank">سياسة الخصوصية</a> · <a href="/terms" target="_blank">شروط الاستخدام</a></div>
</body></html>`;
