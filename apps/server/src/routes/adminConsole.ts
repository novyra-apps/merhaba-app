import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import type { GoogleVerifier } from '../google.js';
import type { Config } from '../config.js';
import { fail } from '../http.js';
import { hashPassword, signAdmin, verifyAdmin } from '../adminAuth.js';
import { randomBytes } from 'node:crypto';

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
      <div class="k">آخر المستخدمين</div>
      <table id="users"><thead><tr><th>الاسم</th><th>الدولة</th><th>الجنس</th><th>التسجيل</th></tr></thead><tbody></tbody></table>
    </div>
  </div>
</div>
<script src="https://accounts.google.com/gsi/client" async defer></script>
<script>
let token = null;
const $ = (s) => document.querySelector(s);
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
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
  const u = await api('/v1/admin/users?limit=15');
  const rows = (u.users || u.items || []).map((x) => '<tr><td>' + esc(x.displayName || x.display_name || '—') + '</td><td>' + esc(x.country || '—') + '</td><td>' + esc(x.gender || '—') + '</td><td>' + esc((x.createdAt || x.created_at || '').slice(0, 10)) + '</td></tr>');
  $('#users tbody').innerHTML = rows.join('') || '<tr><td colspan="4" class="k">لا مستخدمين بعد</td></tr>';
}

async function signIn(resp) {
  try {
    const r = await fetch('/v1/admin/google', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ credential: resp.credential }) });
    const j = await r.json();
    if (!r.ok) throw new Error((j.error && j.error.message) || 'تعذر الدخول');
    token = j.data.token;
    $('#loginCard').classList.add('hide');
    $('#panel').classList.remove('hide');
    $('#who').innerHTML = '<span class="pill">' + esc(j.data.email) + '</span>';
    await load();
  } catch (e) { show(esc(e.message)); }
}

function boot() {
  if (!window.google || !google.accounts) return setTimeout(boot, 300);
  google.accounts.id.initialize({ client_id: '__CLIENT_ID__', callback: signIn });
  google.accounts.id.renderButton($('#gbtn'), { theme: 'filled_black', size: 'large', text: 'signin_with', locale: 'ar' });
}
boot();
$('#refresh').onclick = () => load().catch((e) => show(esc(e.message)));
$('#out').onclick = () => { token = null; location.reload(); };
</script></body></html>`;
