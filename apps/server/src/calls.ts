import { EventEmitter } from 'node:events';

/**
 * Friend calls: one invite row, one conditional status change, and an event bus that the socket layer
 * forwards. Every transition is a single UPDATE ... WHERE status='ringing', so a cancel and an accept
 * that cross each other have exactly one winner.
 */
export const INVITE_TTL_SECONDS = 30;
/** A caller may ring the same friend again after this. */
export const RING_COOLDOWN_MS = 30_000;
/** Both sides have this long to join after an accept before the call is called off. */
export const JOIN_TIMEOUT_MS = Number(process.env.CALL_JOIN_TIMEOUT_MS) || 20_000;
/** How many people one user may ring in a day. Low on purpose: a ring is an interruption. */
export const MAX_RINGS_PER_DAY = 20;
/** A call row older than this is history nobody reads. */
export const CALL_RETENTION_DAYS = 30;
/**
 * A socket that drops in the middle of a call has this long to come back before the call is over.
 * The media is peer to peer, so a signaling drop alone is not the end of a call; losing the app is.
 */
export const CALL_REJOIN_GRACE_MS = Number(process.env.CALL_REJOIN_GRACE_MS) || 20_000;

/** Accepted invites waiting for both sides to open a socket, keyed by invite id. */
const acceptTimers = new Map<string, NodeJS.Timeout>();

/** The two sides paired: the accept timer must not fire on a call that is running. */
export function clearAcceptTimer(callId: string) {
  const t = acceptTimers.get(callId);
  if (t) { clearTimeout(t); acceptTimers.delete(callId); }
}

/**
 * An accepted invite has this long to become a real session. Without it, a callee who accepts and
 * then loses the app leaves the row accepted forever and the caller waiting on a screen that will
 * never change. The server decides, not the client.
 */
export function armAcceptTimer(callId: string, onTimeout: () => void) {
  clearAcceptTimer(callId);
  // Read at call time, not at import time, so a test can shorten the wait without a rebuild.
  const ms = Number(process.env.CALL_JOIN_TIMEOUT_MS) || JOIN_TIMEOUT_MS;
  const t = setTimeout(() => { acceptTimers.delete(callId); onTimeout(); }, ms);
  t.unref?.();
  acceptTimers.set(callId, t);
}

/**
 * Rings that outlived their welcome and rows nobody will read again. A timer per ring lives in
 * memory, so a restarted (or slept) process leaves ringing rows behind; this is the sweep that
 * catches them, and it runs on a clock rather than on the next invite.
 */
export async function sweepCalls(db: { query: (s: string, p?: unknown[]) => Promise<{ rows: any[] }> }) {
  const expired = await db.query(
    "UPDATE call_invites SET status='expired' WHERE status='ringing' AND expires_at <= now() RETURNING id, caller_id",
  );
  for (const r of expired.rows) emitToUser(String(r.caller_id), { type: 'call_no_answer', callId: r.id });
  // An accept whose join never came: the timer that guarded it lived in memory, so a restarted
  // process leaves the row accepted for good and the pair looks busy to everyone.
  await db.query(
    "UPDATE call_invites SET status='expired' WHERE status='accepted' AND started_at IS NULL AND created_at < now() - interval '2 minutes'",
  );
  // A call marked active that no longer has either phone on it was left behind by a restarted
  // process: its grace timer lived in memory. Left alone it would block that pair for the whole day.
  await db.query(
    "UPDATE call_invites SET status='ended', ended_at=now(), end_reason='swept' WHERE status='active' AND started_at < now() - interval '4 hours'",
  );
  await db.query(
    "DELETE FROM call_invites WHERE created_at < now() - ($1 || ' days')::interval AND status <> 'ringing'",
    [String(CALL_RETENTION_DAYS)],
  );
  return expired.rows.length;
}

export const callEvents = new EventEmitter();
callEvents.setMaxListeners(50);

/**
 * The HTTP hangup path. The route owns the row; the sockets are held by the realtime layer, so the
 * end is announced on the same bus the rings use and that layer clears both phones.
 */
export function endCallRoom(callId: string, reason: string) {
  callEvents.emit('end', { callId, reason });
}

/** Tell one connected user something happened to a call. No-op when they have no socket. */
export function emitToUser(userId: string, payload: Record<string, unknown>) {
  callEvents.emit('call', { userId, payload });
}
