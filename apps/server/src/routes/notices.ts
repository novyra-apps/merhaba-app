import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';

const tokenBody = z.object({ token: z.string().min(20).max(4096) }).strict();
const readBody = z.object({ ids: z.array(z.string().uuid()).max(100).optional() }).strict();

export function noticeRoutes(app: FastifyInstance, db: Db, secret: string) {
  // Restricted users can still read their notices: the sanction notice is how they learn why.
  app.get('/v1/me/notifications', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const rows = (await db.query('SELECT id, notification_type, title, message, read_at, created_at, data FROM notifications WHERE user_id=$1 ORDER BY created_at DESC LIMIT 50', [uid])).rows;
    return { ok: true, data: { unread: rows.filter((r) => !r.read_at).length, items: rows.map((r) => ({ id: r.id, type: r.notification_type, title: r.title, message: r.message, read: !!r.read_at, createdAt: r.created_at, data: r.data ?? null })) } };
  });
  app.post('/v1/me/notifications/read', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const b = readBody.safeParse(req.body ?? {});
    if (!b.success) return fail(reply, 400, 'invalid_request', 'ids must be uuids');
    await db.query('UPDATE notifications SET read_at=now() WHERE user_id=$1 AND read_at IS NULL AND ($2::uuid[] IS NULL OR id = ANY($2::uuid[]))', [uid, b.data.ids ?? null]);
    return { ok: true, data: {} };
  });
  app.put('/v1/me/device', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const b = tokenBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'token required');
    await db.query('INSERT INTO device_tokens (user_id, token) VALUES ($1,$2) ON CONFLICT (token) DO UPDATE SET user_id=EXCLUDED.user_id', [uid, b.data.token]);
    return { ok: true, data: {} };
  });
  app.delete('/v1/me/device', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret, true); if (!uid) return;
    const b = tokenBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'token required');
    await db.query('DELETE FROM device_tokens WHERE user_id=$1 AND token=$2', [uid, b.data.token]);
    return { ok: true, data: {} };
  });
}
