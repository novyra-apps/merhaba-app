import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';

const record = z.object({
  peerId: z.string().uuid().nullable(),
  peerName: z.string().trim().min(1).max(40).nullable(),
  peerCountry: z.string().regex(/^[A-Za-z]{2}$/).transform((s) => s.toUpperCase()).nullable(),
  peerGender: z.enum(['male', 'female', 'other']).nullable(),
  peerBirthYear: z.number().int().min(1900).max(2100).nullable(),
  durationSeconds: z.number().int().min(0).max(86400).nullable(),
}).strict();

export function matchHistoryRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.post('/v1/match-history', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = record.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', b.error.issues[0]?.message ?? 'invalid');
    const d = b.data;
    const r = (await db.query(
      'INSERT INTO match_history (user_id, peer_id, peer_name, peer_country, peer_gender, peer_birth_year, duration_seconds) VALUES ($1,$2,$3,$4,$5,$6,$7) RETURNING id, connected_at',
      [uid, d.peerId, d.peerName, d.peerCountry, d.peerGender, d.peerBirthYear, d.durationSeconds])).rows[0];
    return { ok: true, data: { id: r.id, connectedAt: r.connected_at } };
  });

  app.get('/v1/match-history', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const rows = (await db.query(
      'SELECT id, peer_id, peer_name, peer_country, peer_gender, peer_birth_year, connected_at, duration_seconds FROM match_history WHERE user_id=$1 ORDER BY connected_at DESC LIMIT 50',
      [uid])).rows;
    return { ok: true, data: { items: rows.map((r) => ({ id: r.id, peerId: r.peer_id, peerName: r.peer_name, peerCountry: r.peer_country, peerGender: r.peer_gender, peerBirthYear: r.peer_birth_year, connectedAt: r.connected_at, durationSeconds: r.duration_seconds })) } };
  });
}
