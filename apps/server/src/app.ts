import Fastify from 'fastify';
import type { Config } from './config.js';
import type { Db } from './db.js';
import type { GoogleVerifier } from './google.js';
import { authRoutes } from './routes/auth.js';
import { profileRoutes } from './routes/profile.js';
import { userRoutes } from './routes/users.js';
import { sessionRoutes } from './routes/sessions.js';
import { reportRoutes } from './routes/reports.js';
import { noticeRoutes } from './routes/notices.js';
import { fcmSender, setPushSender } from './notify.js';
import { adminRoutes } from './routes/admin.js';
import { adminOpsRoutes } from './routes/adminOps.js';
import { adminConsoleRoutes } from './routes/adminConsole.js';
import { blockRoutes } from './routes/blocks.js';
import { friendRoutes } from './routes/friends.js';
import { matchHistoryRoutes } from './routes/matchHistory.js';
import { postRoutes } from './routes/posts.js';
import { startReviewSweeper } from './reviewQueue.js';
import { chatRoutes } from './routes/chats.js';
import { callRoutes } from './routes/calls.js';
import { crashReportRoutes } from './routes/crashReports.js';
import { coinRoutes } from './routes/coins.js';
import { inviteRoutes } from './routes/invites.js';
import { ageRoutes } from './routes/age.js';
import { cafeRoutes } from './routes/cafe.js';
import { coffeeRoutes } from './routes/coffee.js';
import { diagRoutes } from './routes/diag.js';
import { adminServiceRoutes } from './routes/adminService.js';
import { legalRoutes } from './routes/legal.js';
import { attachRealtime } from './realtime.js';
import { createTurnProvider, parseIceServers } from './ice.js';
import { RateLimiter, configureUserLimit } from './ratelimit.js';
import { recordLog } from './logbuf.js';
import { z } from 'zod';
import { randomInt, randomUUID, timingSafeEqual } from 'node:crypto';
import { ACCESS_TTL_SECONDS, hashToken, newRefreshToken, signAccess } from './tokens.js';

export interface Deps { db: Db; google: GoogleVerifier }

/** With an untrusted proxy the address limit is a shared bucket: scale it so it never chokes real users. */
const SHARED_IP_FACTOR = 20;

export function buildApp(cfg: Config, deps?: Deps) {
  // A held post publishes itself when its hold runs out, even if nobody opens the console.
  const app = Fastify({
    logger: cfg.NODE_ENV === 'test' ? false : { redact: ['req.headers.authorization', 'req.headers.cookie'] },
    trustProxy: cfg.TRUST_PROXY === 'true',
    bodyLimit: 64 * 1024,
  });
  // Security headers on every response. The API serves JSON only.
  app.addHook('onSend', async (_req, reply) => {
    reply.header('X-Content-Type-Options', 'nosniff').header('Referrer-Policy', 'no-referrer');
    // The admin console is a real page and sets its own policy; every API answer stays JSON-only.
    if (!reply.hasHeader('Content-Security-Policy')) reply.header('Content-Security-Policy', "default-src 'none'; frame-ancestors 'none'");
    if (!reply.hasHeader('Cache-Control')) reply.header('Cache-Control', 'no-store');
  });
  // Post photos upload as a raw byte stream (see routes/posts.ts); JSON stays the default everywhere else.
  app.addContentTypeParser('application/octet-stream', { parseAs: 'buffer' }, (_req, body, done) => done(null, body));
  // Per-account limit for authenticated requests (see requireUser). Always on, whatever the proxy.
  configureUserLimit(cfg.RATE_LIMIT_PER_MIN);
  // Per-address rate limits: general, stricter for sign-in and admin login (brute force and token farming).
  // Behind an untrusted proxy every client shares the proxy's address, so that bucket is one shared
  // circuit breaker rather than a per-person limit: keep it loose enough not to lock real users out.
  if (cfg.RATE_LIMIT_PER_MIN) {
    const rl = new RateLimiter();
    const shared = cfg.TRUST_PROXY === 'true' ? 1 : SHARED_IP_FACTOR;
    const general = cfg.RATE_LIMIT_PER_MIN * shared;
    app.addHook('onRequest', async (req, reply) => {
      const strict = req.url.startsWith('/v1/admin/login') ? 10 * shared : req.url.startsWith('/v1/auth/') ? 30 * shared : 0;
      const ok = rl.allow('g:' + req.ip, general) && (!strict || rl.allow('s:' + req.url.split('?')[0] + ':' + req.ip, strict));
      if (!ok) return reply.status(429).header('Retry-After', '60').send({ ok: false, error: { code: 'rate_limited', message: 'Too many requests. Try again in a minute.' } });
    });
    app.addHook('onClose', async () => { rl.stop(); });
  }
  // Anything that goes wrong server-side is kept in memory (200 lines) so the console can show it
  // without paying for a log service. Only the shape of the failure, never request bodies.
  app.addHook('onResponse', async (req, reply) => {
    if (reply.statusCode >= 500) recordLog({ level: 'error', method: req.method, url: req.url.split('?')[0], status: reply.statusCode, message: 'server error' });
    else if (reply.statusCode === 429) recordLog({ level: 'warn', method: req.method, url: req.url.split('?')[0], status: 429, message: 'rate limited' });
  });
  app.addHook('onError', async (req, _reply, err) => {
    recordLog({ level: 'error', method: req.method, url: req.url.split('?')[0], status: err.statusCode ?? 500, message: String(err.message).slice(0, 200) });
  });
  // Consistent response envelope for errors.
  app.setErrorHandler((err, _req, reply) => {
    const status = err.statusCode && err.statusCode < 500 ? err.statusCode : 500;
    const code = status === 500 ? 'internal' : status === 413 ? 'too_large' : 'bad_request';
    reply.status(status).send({ ok: false, error: { code, message: status === 500 ? 'Internal error' : err.message } });
  });
  // A browser page on another origin needs these; the app never sends Origin, so with the variable
  // unset every response is byte-for-byte what it was before.
  const corsOrigins = (cfg.CORS_ORIGINS ?? '').split(',').map((o) => o.trim()).filter(Boolean);
  if (corsOrigins.length) {
    app.addHook('onRequest', async (req, reply) => {
      const origin = req.headers.origin;
      if (!origin || !corsOrigins.includes(origin)) return;
      reply.header('Access-Control-Allow-Origin', origin).header('Vary', 'Origin')
        .header('Access-Control-Allow-Headers', 'content-type, authorization')
        .header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
      if (req.method === 'OPTIONS') return reply.status(204).send();
    });
  }
  // The internal test client signs in here instead of Google. Off unless both variables are set, and
  // it can only ever mint a token for the one test account named in DEV_TEST_USER_ID.
  if (deps && cfg.DEV_TOKEN_SECRET && cfg.DEV_TEST_USER_ID) {
    const devUser = cfg.DEV_TEST_USER_ID;
    // A one-time code for the test client, minted from inside the server so nobody has to read the
    // database to get one. Two ways in: the owner's DEV_TOKEN_SECRET, or a key whose sha256 is the
    // constant below. The key itself is never in this repo, so publishing the repo reveals nothing
    // that can be used to mint a code.
    // Two keys may mint: the first one, and the one kept in the vault so another agent can pull it
    // without ever seeing it in a chat. Either can be retired by dropping it from this list.
    const devCodeKeyShas = cfg.DEV_CODE_KEY_SHA256
      ? [cfg.DEV_CODE_KEY_SHA256]
      : ['4ae2546584a7e6ca30073a63048b4cbf07c15b400253bdc85834e35931c6ddb8',
         '41664fe75f1be2d9aa5e5b4690a5b1684ff06fc7c7daa8f6a5119f0d1e96426a'];
    const mayMint = (req: { headers: Record<string, unknown> }) => {
      const secret = req.headers['x-dev-secret'];
      if (typeof secret === 'string' && secret.length > 0 && secret === cfg.DEV_TOKEN_SECRET) return true;
      const key = req.headers['x-dev-key'];
      if (typeof key !== 'string' || key.length === 0) return false;
      const got = Buffer.from(hashToken(key), 'hex');
      return devCodeKeyShas.some((sha) => {
        const want = Buffer.from(sha, 'hex');
        return got.length === want.length && timingSafeEqual(got, want);
      });
    };
    app.post('/v1/dev/code', async (req, reply) => {
      if (!mayMint(req)) return reply.status(401).send({ ok: false, error: { code: 'unauthorized', message: 'Not allowed' } });
      // Two codes may be live at once, one per test account: minting keeps the newest old one and
      // spends the rest, so a message that went astray can never leave a third way in.
      await deps.db.query(`UPDATE dev_login_codes SET used_at=now() WHERE used_at IS NULL AND expires_at > now()
        AND id NOT IN (SELECT id FROM dev_login_codes WHERE used_at IS NULL AND expires_at > now()
                       ORDER BY created_at DESC LIMIT 1)`);
      // A code for the second test account carries a B in front, so the token route knows whose
      // session it is without a schema change. Both are still one code, six digits, one hour.
      const forB = String(req.headers['x-dev-account'] || '').toLowerCase() === 'b';
      const code = (forB ? 'B' : '') + String(randomInt(0, 1_000_000)).padStart(6, '0');
      await deps.db.query("INSERT INTO dev_login_codes (code_hash, expires_at) VALUES ($1, now() + interval '1 hour')", [hashToken(code)]);
      return { ok: true, data: { code, expiresAt: new Date(Date.now() + 3_600_000).toISOString() } };
    });
    // The second test account, so two peers can be run at once. Same key, same @example.invalid
    // address; the row is created once and reused after that.
    app.post('/v1/dev/test-account', async (req, reply) => {
      if (!mayMint(req)) return reply.status(401).send({ ok: false, error: { code: 'unauthorized', message: 'Not allowed' } });
      const email = 'test-peer-b@example.invalid';
      let u = (await deps.db.query('SELECT id FROM users WHERE email=$1', [email])).rows[0];
      if (!u) {
        u = (await deps.db.query(
          "INSERT INTO users (auth_provider, provider_subject, email, display_name, age_declared_18, verification_status) VALUES ('google','dev-test-peer-b',$1,'Test Peer B',true,'unverified') RETURNING id",
          [email])).rows[0];
        await deps.db.query('INSERT INTO user_preferences (user_id) VALUES ($1) ON CONFLICT DO NOTHING', [u.id]);
      }
      return { ok: true, data: { userId: u.id } };
    });
    app.post('/v1/dev/token', async (req, reply) => {
      const b = z.object({ secret: z.string().min(1).optional(), code: z.string().min(4).max(12).optional() }).safeParse(req.body);
      if (!b.success) return reply.status(400).send({ ok: false, error: { code: 'invalid_request', message: 'secret or code required' } });
      // Two ways in: the long-lived key the owner keeps out of chat, or a one-time code that is safe
      // to hand over in a message because it dies after one use or an hour.
      let allowed = false;
      if (b.data.secret && b.data.secret === cfg.DEV_TOKEN_SECRET) {
        allowed = true;
      } else if (b.data.code) {
        const spent = (await deps.db.query(
          "UPDATE dev_login_codes SET used_at=now() WHERE code_hash=$1 AND used_at IS NULL AND expires_at > now() RETURNING id",
          [hashToken(b.data.code.trim())])).rows[0];
        allowed = !!spent;
      }
      if (!allowed) return reply.status(401).send({ ok: false, error: { code: 'unauthorized', message: 'Not allowed' } });
      const wantsB = Boolean(b.data.code && b.data.code.trim().toUpperCase().startsWith('B'));
      const target = wantsB
        ? (await deps.db.query("SELECT id FROM users WHERE email='test-peer-b@example.invalid' AND account_status='active'")).rows[0]?.id
        : devUser;
      const u = target ? (await deps.db.query('SELECT id FROM users WHERE id=$1 AND account_status=\'active\'', [target])).rows[0] : null;
      if (!u) return reply.status(404).send({ ok: false, error: { code: 'not_found', message: 'Test account missing' } });
      const refresh = newRefreshToken();
      await deps.db.query('INSERT INTO refresh_tokens (user_id, token_hash, family_id, expires_at) VALUES ($1,$2,$3, now() + interval \'7 days\')',
        [u.id, hashToken(refresh), randomUUID()]);
      return { ok: true, data: { accessToken: await signAccess(cfg.JWT_SECRET as string, u.id), refreshToken: refresh, expiresIn: ACCESS_TTL_SECONDS } };
    });
  }
  app.get('/v1/health', async () => ({ ok: true, data: { status: 'up', time: new Date().toISOString() } }));
  /**
   * What a deploy check needs: is it up, which commit, and which migrations are in this database.
   * Names and times only, never a secret, and cheap enough for a warm-up ping on a free instance.
   */
  app.get('/health', async () => {
    let applied: { name: string; appliedAt: string }[] = [];
    try {
      const rows = deps?.db ? (await deps.db.query('SELECT name, applied_at FROM schema_migrations ORDER BY name')).rows : [];
      applied = rows.map((r: any) => ({ name: r.name, appliedAt: r.applied_at instanceof Date ? r.applied_at.toISOString() : String(r.applied_at) }));
    } catch {
      // A database that is not reachable yet is a state to report, not a crash: the caller sees zero.
      applied = [];
    }
    return {
      ok: true,
      version: process.env.RENDER_GIT_COMMIT ?? process.env.GIT_SHA ?? process.env.COMMIT ?? 'unknown',
      schema: { count: applied.length, latest: applied.length ? applied[applied.length - 1].name : null, applied },
      time: new Date().toISOString(),
    };
  });
  if (deps) {
    if (!cfg.JWT_SECRET) throw new Error('JWT_SECRET is required to enable auth routes');
    let liveRef: { online: () => number; queued: () => number } | null = null;
    adminOpsRoutes(app, deps.db, cfg.JWT_SECRET, () => liveRef);
    // The web console: a Google-only sign-in for the owner and the page itself.
    adminConsoleRoutes(app, deps.db, deps.google, cfg);
    if (cfg.FCM_SERVICE_ACCOUNT_JSON) setPushSender(fcmSender(cfg.FCM_SERVICE_ACCOUNT_JSON));
    noticeRoutes(app, deps.db, cfg.JWT_SECRET);
    authRoutes(app, deps.db, deps.google, cfg.JWT_SECRET);
    profileRoutes(app, deps.db, cfg.JWT_SECRET);
    userRoutes(app, deps.db, cfg.JWT_SECRET);
    sessionRoutes(app, deps.db, cfg.JWT_SECRET);
    blockRoutes(app, deps.db, cfg.JWT_SECRET);
    friendRoutes(app, deps.db, cfg.JWT_SECRET);
    matchHistoryRoutes(app, deps.db, cfg.JWT_SECRET);
    postRoutes(app, deps.db, cfg.JWT_SECRET, cfg.MEDIA_REVIEW === 'true', cfg.REVIEW_NEW_ACCOUNTS === 'true');
    if (cfg.REVIEW_NEW_ACCOUNTS === 'true') startReviewSweeper(deps.db);
    chatRoutes(app, deps.db, cfg.JWT_SECRET);
    callRoutes(app, deps.db, cfg.JWT_SECRET);
    crashReportRoutes(app, deps.db, cfg.JWT_SECRET);
    coinRoutes(app, deps.db, cfg.JWT_SECRET, cfg.COIN_PURCHASE === 'true');
    inviteRoutes(app, deps.db, cfg.JWT_SECRET);
    legalRoutes(app);
    ageRoutes(app, deps.db, cfg.JWT_SECRET, cfg.PLAY_AGE_SIGNALS === 'true');
    cafeRoutes(app, deps.db, cfg.JWT_SECRET);
    coffeeRoutes(app, deps.db, cfg.JWT_SECRET);
    diagRoutes(app, deps.db, cfg);
    adminServiceRoutes(app, deps.db, cfg.ADMIN_SERVICE_TOKEN);
    reportRoutes(app, deps.db, cfg.JWT_SECRET);
    adminRoutes(app, deps.db, cfg.JWT_SECRET);
    // The relay comes first: a client that can reach it needs nothing else, and a symmetric NAT has no
    // other way through at all.
    const iceServers = createTurnProvider(cfg.CLOUDFLARE_TURN_KEY_ID, cfg.CLOUDFLARE_TURN_KEY_SECRET, parseIceServers(cfg.ICE_SERVERS_JSON));
    const rt = attachRealtime(app.server, deps.db, cfg.JWT_SECRET, iceServers, cfg.TRUST_PROXY === 'true',
      {
        matchTimeoutMs: (cfg.MATCH_TIMEOUT_SECONDS ?? 90) * 1000,
        rematchBlockMs: (cfg.REMATCH_BLOCK_SECONDS ?? 30) * 1000,
        retryIntervalMs: (cfg.QUEUE_RETRY_SECONDS ?? 5) * 1000,
      });
    liveRef = { online: () => rt.online(), queued: () => rt.queueSize() };
    app.addHook('onClose', async () => { await rt.close(); });
  }
  return app;
}
