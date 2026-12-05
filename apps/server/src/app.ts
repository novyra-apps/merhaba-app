import Fastify from 'fastify';
import type { Config } from './config.js';
import type { Db } from './db.js';
import type { GoogleVerifier } from './google.js';
import { authRoutes } from './routes/auth.js';
import { profileRoutes } from './routes/profile.js';
import { sessionRoutes } from './routes/sessions.js';
import { reportRoutes } from './routes/reports.js';
import { noticeRoutes } from './routes/notices.js';
import { fcmSender, setPushSender } from './notify.js';
import { adminRoutes } from './routes/admin.js';
import { adminOpsRoutes } from './routes/adminOps.js';
import { blockRoutes } from './routes/blocks.js';
import { attachRealtime } from './realtime.js';
import { parseIceServers } from './ice.js';

export interface Deps { db: Db; google: GoogleVerifier }

export function buildApp(cfg: Config, deps?: Deps) {
  const app = Fastify({ logger: cfg.NODE_ENV !== 'test' });
  // Consistent response envelope for errors.
  app.setErrorHandler((err, _req, reply) => {
    const status = err.statusCode && err.statusCode < 500 ? err.statusCode : 500;
    reply.status(status).send({ ok: false, error: { code: status === 500 ? 'internal' : 'bad_request', message: status === 500 ? 'Internal error' : err.message } });
  });
  app.get('/v1/health', async () => ({ ok: true, data: { status: 'up', time: new Date().toISOString() } }));
  if (deps) {
    if (!cfg.JWT_SECRET) throw new Error('JWT_SECRET is required to enable auth routes');
    let liveRef: { online: () => number; queued: () => number } | null = null;
    adminOpsRoutes(app, deps.db, cfg.JWT_SECRET, () => liveRef);
    if (cfg.FCM_SERVICE_ACCOUNT_JSON) setPushSender(fcmSender(cfg.FCM_SERVICE_ACCOUNT_JSON));
    noticeRoutes(app, deps.db, cfg.JWT_SECRET);
    authRoutes(app, deps.db, deps.google, cfg.JWT_SECRET);
    profileRoutes(app, deps.db, cfg.JWT_SECRET);
    sessionRoutes(app, deps.db, cfg.JWT_SECRET);
    blockRoutes(app, deps.db, cfg.JWT_SECRET);
    reportRoutes(app, deps.db, cfg.JWT_SECRET);
    adminRoutes(app, deps.db, cfg.JWT_SECRET);
    const rt = attachRealtime(app.server, deps.db, cfg.JWT_SECRET, parseIceServers(cfg.ICE_SERVERS_JSON));
    liveRef = { online: () => rt.online(), queued: () => rt.queueSize() };
    app.addHook('onClose', async () => { await rt.close(); });
  }
  return app;
}
