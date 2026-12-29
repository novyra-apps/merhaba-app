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
export const JOIN_TIMEOUT_MS = 20_000;

export const callEvents = new EventEmitter();
callEvents.setMaxListeners(50);

/** Tell one connected user something happened to a call. No-op when they have no socket. */
export function emitToUser(userId: string, payload: Record<string, unknown>) {
  callEvents.emit('call', { userId, payload });
}
