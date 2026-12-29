import type { FastifyReply, FastifyRequest } from 'fastify';
import type { Db } from './db.js';
import { verifyAccess } from './tokens.js';
import { refreshSuspension } from './moderation.js';
import { allowUser } from './ratelimit.js';
import { touchPresence } from './presence.js';

export function fail(reply: FastifyReply, status: number, code: string, message: string) {
  return reply.status(status).send({ ok: false, error: { code, message } });
}

/** Returns the authenticated active user id, or sends 401/403 and returns null. */
export async function requireUser(req: FastifyRequest, reply: FastifyReply, db: Db, secret: string, allowInactive = false): Promise<string | null> {
  const h = req.headers.authorization;
  const token = h?.startsWith('Bearer ') ? h.slice(7) : null;
  const uid = token ? await verifyAccess(secret, token) : null;
  if (!uid) { fail(reply, 401, 'unauthorized', 'Missing or invalid access token'); return null; }
  // Per-account limit, before the database lookup so a flood costs one comparison, not a query.
  if (!allowUser(uid)) { fail(reply, 429, 'rate_limited', 'Too many requests. Try again in a minute.'); return null; }
  touchPresence(db, uid);                              // presence for the chat, at most one write a minute
  const status = await refreshSuspension(db, uid);     // lifts a suspension that has run out
  if (status === 'pending_deletion') { fail(reply, 401, 'account_pending_deletion', 'Account is scheduled for deletion'); return null; }
  if (!status || status === 'deleted') { fail(reply, 401, 'unauthorized', 'Unknown user'); return null; }
  if (status !== 'active' && !allowInactive) { fail(reply, 403, 'account_' + status, 'Account is not active'); return null; }
  return uid;
}
