import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { timingSafeEqual } from 'node:crypto';
import type { Db } from '../db.js';
import { fail } from '../http.js';
import { autoResolveHeldPosts, heldPostQueue } from '../reviewQueue.js';

/**
 * The admin console without a human session. Automation sends one long token in
 * x-admin-service-token; nothing else gets in, and every action it takes is written to the audit
 * trail with the actor named as the service. Unset ADMIN_SERVICE_TOKEN leaves these routes out.
 */
const same = (a: string, b: string) => a.length === b.length && timingSafeEqual(Buffer.from(a), Buffer.from(b));

export function adminServiceRoutes(app: FastifyInstance, db: Db, token: string | undefined) {
  const need = async (req: FastifyRequest, reply: FastifyReply): Promise<boolean> => {
    if (!token) { fail(reply, 404, 'not_enabled', 'The admin service token is not set'); return false; }
    const given = req.headers['x-admin-service-token'];
    if (typeof given !== 'string' || !same(given, token)) {
      await db.query("INSERT INTO audit_logs (admin_id, action, target_type, metadata, ip_address) VALUES (NULL,'service_auth_denied',NULL,$1::jsonb,$2)",
        [JSON.stringify({ path: req.url }), /^[0-9a-f.:]+$/i.test(req.ip ?? '') ? req.ip : null]);
      fail(reply, 401, 'unauthorized', 'Service token required'); return false;
    }
    return true;
  };

  app.get('/v1/admin/service/health', async (req, reply) => {
    if (!(await need(req, reply))) return;
    const q = await heldPostQueue(db);
    return { ok: true, data: { queue: q.held, ready: q.ready, blocked: q.blocked } };
  });

  /** What is waiting for a decision, and which of those the criteria would publish on their own. */
  app.get('/v1/admin/service/review', async (req, reply) => {
    if (!(await need(req, reply))) return;
    return { ok: true, data: await heldPostQueue(db) };
  });

  /** Runs the automatic pass now. The same pass also runs on the review sweeper's clock. */
  app.post('/v1/admin/service/review/auto', async (req, reply) => {
    if (!(await need(req, reply))) return;
    const r = await autoResolveHeldPosts(db, 'service');
    return { ok: true, data: r };
  });
}
