import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';

const body = z.object({
  kind: z.enum(['crash', 'event']).default('crash'),
  appVersion: z.string().min(1).max(40),
  androidSdk: z.number().int().min(0).max(100).default(0),
  trace: z.string().min(1).max(20000),
}).strict();

/**
 * On-device diagnostics from the Android app: crash traces and short lifecycle
 * events (e.g. "thread_open"). Own diagnostics only; never shared.
 */
export function crashReportRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.post('/v1/crash-report', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = body.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'appVersion and trace required');
    await db.query('INSERT INTO crash_reports (user_id, kind, app_version, android_sdk, trace) VALUES ($1,$2,$3,$4,$5)',
      [uid, b.data.kind, b.data.appVersion, b.data.androidSdk, b.data.trace]);
    // Retention: diagnostics expire after 30 days, enforced on every insert (no cron needed).
    await db.query("DELETE FROM crash_reports WHERE created_at < now() - interval '30 days'");
    return { ok: true, data: {} };
  });
}
