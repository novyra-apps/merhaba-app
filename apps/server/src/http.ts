import type { FastifyReply, FastifyRequest } from 'fastify';
import type { Db } from './db.js';
import { verifyAccess } from './tokens.js';

export function fail(reply: FastifyReply, status: number, code: string, message: string) {
  return reply.status(status).send({ ok: false, error: { code, message } });
}

/** Returns the authenticated active user id, or sends 401/403 and returns null. */
export async function requireUser(req: FastifyRequest, reply: FastifyReply, db: Db, secret: string): Promise<string | null> {
  const h = req.headers.authorization;
  const token = h?.startsWith('Bearer ') ? h.slice(7) : null;
  const uid = token ? await verifyAccess(secret, token) : null;
  if (!uid) { fail(reply, 401, 'unauthorized', 'Missing or invalid access token'); return null; }
  const u = (await db.query('SELECT account_status FROM users WHERE id=$1', [uid])).rows[0];
  if (!u) { fail(reply, 401, 'unauthorized', 'Unknown user'); return null; }
  if (u.account_status !== 'active') { fail(reply, 403, 'account_' + u.account_status, 'Account is not active'); return null; }
  return uid;
}
