import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { publicProfile } from './profile.js';

export class SessionError extends Error { constructor(public code: string, msg: string) { super(msg); } }

/** Creates a session between two users. Used by matching (next phase). Refuses blocked pairs, inactive users and users already in a session. */
export async function createSession(db: Db, a: string, b: string): Promise<string> {
  if (a === b) throw new SessionError('same_user', 'Cannot pair a user with themself');
  const us = (await db.query("SELECT id FROM users WHERE id = ANY($1::uuid[]) AND account_status='active'", [[a, b]])).rows;
  if (us.length !== 2) throw new SessionError('user_inactive', 'Both users must be active');
  const bl = (await db.query('SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)', [a, b])).rows;
  if (bl.length) throw new SessionError('blocked', 'Users are blocked');
  try {
    return (await db.query('INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2) RETURNING id', [a, b])).rows[0].id;
  } catch (e) {
    if (/open_session_users|duplicate key/i.test((e as Error).message)) throw new SessionError('already_in_session', 'A user is already in a session');
    throw e;
  }
}

export type SessionStatus = 'active' | 'ended' | 'failed';
/** Moves an open session to a final state. Only a participant may do it. Idempotent for already-closed sessions. */
export async function closeSession(db: Db, sessionId: string, by: string, status: SessionStatus, reason: string) {
  const s = (await db.query('SELECT id, participant_one_id, participant_two_id, status FROM sessions WHERE id=$1', [sessionId])).rows[0];
  if (!s || (s.participant_one_id !== by && s.participant_two_id !== by)) throw new SessionError('not_found', 'Session not found');
  if (status === 'active') {
    if (s.status === 'connecting') await db.query("UPDATE sessions SET status='active' WHERE id=$1", [sessionId]);
    return;
  }
  if (s.status === 'ended' || s.status === 'failed') return;
  await db.query('UPDATE sessions SET status=$2, ended_at=now(), termination_reason=$3 WHERE id=$1', [sessionId, status, reason]);
}

export function sessionRoutes(app: FastifyInstance, db: Db, secret: string) {
  app.get('/v1/sessions/current', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const s = (await db.query("SELECT id, status, started_at, participant_one_id, participant_two_id FROM sessions WHERE status IN ('connecting','active') AND $1 IN (participant_one_id, participant_two_id)", [uid])).rows[0];
    if (!s) return { ok: true, data: null };
    const peer = (await db.query('SELECT id, display_name, bio, country, language, gender, gender_visible, profile_image FROM users WHERE id=$1', [s.participant_one_id === uid ? s.participant_two_id : s.participant_one_id])).rows[0];
    return { ok: true, data: { id: s.id, status: s.status, startedAt: s.started_at, peer: publicProfile(peer) } };
  });

  app.post<{ Params: { id: string } }>('/v1/sessions/:id/end', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!/^[0-9a-f-]{36}$/i.test(req.params.id)) return fail(reply, 404, 'not_found', 'Session not found');
    try { await closeSession(db, req.params.id, uid, 'ended', 'user_ended'); } catch (e) {
      if (e instanceof SessionError) return fail(reply, 404, e.code, e.message);
      throw e;
    }
    return { ok: true, data: {} };
  });

  // History shows only the caller's own sessions, with the peer's public profile.
  app.get('/v1/sessions', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const rows = (await db.query(
      `SELECT s.id, s.status, s.started_at, s.ended_at, s.termination_reason, u.id AS pid, u.display_name, u.bio, u.country, u.language, u.gender, u.gender_visible, u.profile_image
       FROM sessions s JOIN users u ON u.id = CASE WHEN s.participant_one_id=$1 THEN s.participant_two_id ELSE s.participant_one_id END
       WHERE $1 IN (s.participant_one_id, s.participant_two_id) ORDER BY s.started_at DESC LIMIT 50`, [uid])).rows;
    return { ok: true, data: rows.map((r) => ({ id: r.id, status: r.status, startedAt: r.started_at, endedAt: r.ended_at, reason: r.termination_reason, peer: publicProfile({ ...r, id: r.pid }) })) };
  });
}
