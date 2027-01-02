import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { publicProfile } from './profile.js';
import { notify } from '../notify.js';
import { armAcceptTimer, emitToUser, endCallRoom, INVITE_TTL_SECONDS, MAX_RINGS_PER_DAY, RING_COOLDOWN_MS } from '../calls.js';

const UUID = /^[0-9a-f-]{36}$/i;
const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';

/** The row as the app needs it: status and who is on the other side. */
const view = (r: any, meId: string, peer: any) => ({
  id: r.id, status: r.status, mine: r.caller_id === meId,
  expiresAt: new Date(r.expires_at).toISOString(), peer: publicProfile(peer),
  startedAt: r.started_at ? new Date(r.started_at).toISOString() : null,
  // The delivery trace: did the phone see the ring, and if it dropped it, why. Both null means the
  // push never reached the phone at all, which is a different bug from a phone that refused to draw it.
  firstSeenAt: r.first_seen_at ? new Date(r.first_seen_at).toISOString() : null,
  pushBlockedAt: r.push_blocked_at ? new Date(r.push_blocked_at).toISOString() : null,
  pushBlockedReason: r.push_blocked_reason ?? null,
});

export function callRoutes(app: FastifyInstance, db: Db, secret: string) {
  /** Ring a friend. Busy, blocked, not-a-friend and too-soon all answer with their own code. */
  app.post('/v1/calls/invite', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = z.object({ toId: z.string().uuid() }).strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'toId is required');
    const other = b.data.toId;
    if (other === uid) return fail(reply, 400, 'invalid_request', 'You cannot call yourself');

    const u = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1 AND account_status='active'`, [other])).rows[0];
    if (!u) return fail(reply, 404, 'not_found', 'User not found');
    const blocked = (await db.query(
      'SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)',
      [uid, other])).rows[0];
    if (blocked) return fail(reply, 403, 'blocked', 'Calling is not allowed');
    const friends = (await db.query(
      "SELECT 1 FROM friendships WHERE status='accepted' AND ((requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1))",
      [uid, other])).rows[0];
    if (!friends) return fail(reply, 403, 'not_friends', 'Calling is for friends only');

    // Busy: an open match session, or a friend call that is ringing or running, either way.
    // A friend call lives in call_invites now, so this is the only place that knows about both.
    const busy = (await db.query(
      "SELECT 1 FROM sessions WHERE status IN ('connecting','active') AND (participant_one_id=$1 OR participant_two_id=$1 OR participant_one_id=$2 OR participant_two_id=$2)",
      [uid, other])).rows[0];
    if (busy) return fail(reply, 409, 'busy', 'One of you is already in a call');
    const inCall = (await db.query(
      "SELECT 1 FROM call_invites WHERE status IN ('ringing','accepted','active') AND (caller_id=$1 OR callee_id=$1 OR caller_id=$2 OR callee_id=$2)",
      [uid, other])).rows[0];
    if (inCall) return fail(reply, 409, 'busy', 'One of you is already in a call');
    // A ring left over from a restarted process is closed here, so it never blocks a new one.
    await db.query(
      `UPDATE call_invites SET status='expired'
       WHERE status='ringing' AND expires_at <= now() AND (caller_id=$1 OR callee_id=$1 OR caller_id=$2 OR callee_id=$2)`,
      [uid, other]);
    await db.query(
      `UPDATE call_invites SET status='expired'
       WHERE status='accepted' AND started_at IS NULL AND created_at < now() - interval '2 minutes'
         AND (caller_id=$1 OR callee_id=$1 OR caller_id=$2 OR callee_id=$2)`,
      [uid, other]);
    // The cooldown belongs to the pair: ringing one friend must not lock you out of another,
    // and ringing the same friend over and over is the thing worth slowing down.
    const recent = (await db.query(
      "SELECT 1 FROM call_invites WHERE caller_id=$1 AND callee_id=$2 AND created_at > now() - ($3 || ' milliseconds')::interval",
      [uid, other, String(RING_COOLDOWN_MS)])).rows[0];
    if (recent) return fail(reply, 429, 'too_soon', 'You just called this friend');
    const today = (await db.query(
      "SELECT count(*)::int AS n FROM call_invites WHERE caller_id=$1 AND created_at > now() - interval '1 day'",
      [uid])).rows[0];
    if (today && today.n >= MAX_RINGS_PER_DAY) return fail(reply, 429, 'too_many_calls', 'That is a lot of calls for one day');

    // The unique partial indexes are the last line of defence for two invites that race in.
    const row = await (async () => {
      try {
        return (await db.query(
          `INSERT INTO call_invites (caller_id, callee_id, expires_at)
           VALUES ($1,$2, now() + ($3 || ' seconds')::interval) RETURNING *`,
          [uid, other, String(INVITE_TTL_SECONDS)])).rows[0];
      } catch (e) {
        if (/duplicate key|unique/i.test((e as Error).message)) return null;
        throw e;
      }
    })();
    if (!row) return fail(reply, 409, 'busy', 'A call is already ringing');

    // One timer per ring instead of a sweeper: nothing runs in the database while no call is pending.
    const closeRing = setTimeout(() => {
      void (async () => {
        const done = (await db.query(
          "UPDATE call_invites SET status='expired' WHERE id=$1 AND status='ringing' RETURNING id, caller_id, callee_id", [row.id])).rows[0];
        if (done) {
          emitToUser(String(done.caller_id), { type: 'call_no_answer', callId: done.id });
          // The phone that was ringing hears it too: its notification must come down when the ring
          // runs out, or a ring nobody answered stays in the shade for good.
          emitToUser(String(done.callee_id), { type: 'call_cancelled', callId: done.id });
        }
      })().catch(() => undefined);
    }, INVITE_TTL_SECONDS * 1000);
    closeRing.unref?.();

    const me = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [uid])).rows[0];
    // Live socket first: an open app shows the incoming screen at once.
    emitToUser(other, { type: 'call_invite', callId: row.id, peer: publicProfile(me), expiresAt: new Date(row.expires_at).toISOString() });
    // And a data push, for a phone with the app closed. No notice row: a ring is not a message.
    await notify(db, other, 'call_invite', 'مكالمة واردة', 'صديقك بيتصل فيك.', { data: { callId: row.id }, pushOnly: true });
    return { ok: true, data: view(row, uid, u) };
  });

  /** The callee agrees. The winner of the conditional update is the only one that can start a call. */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/accept', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const won = (await db.query(
      `UPDATE call_invites SET status='accepted'
       WHERE id=$1 AND callee_id=$2 AND status='ringing' AND expires_at > now()
       RETURNING *`, [req.params.id, uid])).rows[0];
    if (!won) return settled(reply, db, req.params.id, uid);
    const caller = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [won.caller_id])).rows[0];
    // If neither side opens a socket in time, the call is called off by the server. A client that
    // dies after accepting must not leave the other side waiting on a screen that never changes.
    armAcceptTimer(won.id, () => {
      void (async () => {
        const done = (await db.query(
          "UPDATE call_invites SET status='expired' WHERE id=$1 AND status='accepted' RETURNING id, caller_id, callee_id", [won.id])).rows[0];
        if (!done) return;
        for (const who of [done.caller_id, done.callee_id]) emitToUser(String(who), { type: 'call_incomplete', callId: done.id });
      })().catch(() => undefined);
    });
    emitToUser(won.caller_id, { type: 'call_accepted', callId: won.id, peer: publicProfile(caller) });
    return { ok: true, data: view(won, uid, caller) };
  });

  /** The callee says no. No session is ever created on this path. */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/decline', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const won = (await db.query(
      `UPDATE call_invites SET status='declined'
       WHERE id=$1 AND callee_id=$2 AND status='ringing' RETURNING *`, [req.params.id, uid])).rows[0];
    if (!won) return settled(reply, db, req.params.id, uid);
    emitToUser(won.caller_id, { type: 'call_declined', callId: won.id });
    return { ok: true, data: { id: won.id, status: 'declined' } };
  });

  /** The caller gives up while it rings. The callee's screen clears. */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/cancel', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const won = (await db.query(
      `UPDATE call_invites SET status='cancelled'
       WHERE id=$1 AND caller_id=$2 AND status='ringing' RETURNING *`, [req.params.id, uid])).rows[0];
    if (!won) return settled(reply, db, req.params.id, uid);
    emitToUser(won.callee_id, { type: 'call_cancelled', callId: won.id });
    // The callee's phone may be asleep: without this the ring stays on the lock screen for a call
    // that no longer exists.
    await notify(db, won.callee_id, 'call_cancelled', 'مكالمة ملغاة', 'صاحبك أغلق المكالمة.', { data: { callId: won.id }, pushOnly: true });
    return { ok: true, data: { id: won.id, status: 'cancelled' } };
  });

  /**
   * Hang up. The socket carries the ordinary hangup; this is the path for a phone whose socket has
   * already dropped, so a call is never left open just because the last message could not be sent.
   */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/end', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const won = (await db.query(
      `UPDATE call_invites SET status='ended', ended_at=COALESCE(ended_at, now()), end_reason=COALESCE(end_reason, 'hangup')
       WHERE id=$1 AND (caller_id=$2 OR callee_id=$2) AND status IN ('accepted','active')
       RETURNING *`, [req.params.id, uid])).rows[0];
    if (!won) return settled(reply, db, req.params.id, uid);
    endCallRoom(won.id, 'hangup');
    return { ok: true, data: { id: won.id, status: 'ended' } };
  });

  /**
   * The phone got the ring. Sent by the app the moment a call_invite push arrives, before it draws
   * anything: a ring with no first_seen_at is a push that never made it to the device.
   */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/seen', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const row = (await db.query(
      'UPDATE call_invites SET first_seen_at = COALESCE(first_seen_at, now()) WHERE id=$1 AND callee_id=$2 RETURNING id, caller_id, first_seen_at',
      [req.params.id, uid])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'Call not found');
    // The caller watches this land: it is how a ring that never reached a phone is told apart live.
    emitToUser(String(row.caller_id), { type: 'call_seen', callId: row.id });
    return { ok: true, data: { id: row.id, firstSeenAt: new Date(row.first_seen_at).toISOString() } };
  });

  /**
   * The phone got the ring and could not draw it: no notification permission, the channel muted, or
   * the app restricted by the system. Recorded with the reason, so the next test names the cause.
   */
  app.post<{ Params: { id: string } }>('/v1/calls/:id/blocked', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const b = z.object({ reason: z.enum(['no_permission', 'channel_off', 'app_restricted']) }).strict().safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'reason is required');
    const row = (await db.query(
      `UPDATE call_invites SET first_seen_at = COALESCE(first_seen_at, now()),
              push_blocked_at = COALESCE(push_blocked_at, now()),
              push_blocked_reason = COALESCE(push_blocked_reason, $3)
        WHERE id=$1 AND callee_id=$2 RETURNING id, caller_id, push_blocked_reason`,
      [req.params.id, uid, b.data.reason])).rows[0];
    if (!row) return fail(reply, 404, 'not_found', 'Call not found');
    emitToUser(String(row.caller_id), { type: 'call_push_blocked', callId: row.id, reason: row.push_blocked_reason });
    return { ok: true, data: { id: row.id, pushBlockedReason: row.push_blocked_reason } };
  });

  /** The state of one call, for an app that was opened by a notification. */
  app.get<{ Params: { id: string } }>('/v1/calls/:id', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    if (!UUID.test(req.params.id)) return fail(reply, 400, 'invalid_request', 'Invalid call');
    const r = (await db.query('SELECT * FROM call_invites WHERE id=$1 AND (caller_id=$2 OR callee_id=$2)', [req.params.id, uid])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Call not found');
    const otherId = r.caller_id === uid ? r.callee_id : r.caller_id;
    const peer = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [otherId])).rows[0];
    return { ok: true, data: view(r, uid, peer) };
  });

  /**
   * Whoever loses the race reads the current row and is told what happened, instead of being left with
   * an error that says nothing. A ring that timed out is reported as expired here.
   */
  async function settled(reply: any, db: Db, id: string, uid: string) {
    const r = (await db.query('SELECT * FROM call_invites WHERE id=$1 AND (caller_id=$2 OR callee_id=$2)', [id, uid])).rows[0];
    if (!r) return fail(reply, 404, 'not_found', 'Call not found');
    const status = r.status === 'ringing' && new Date(r.expires_at).getTime() <= Date.now() ? 'expired' : r.status;
    return fail(reply, 409, 'call_' + status, 'This call is ' + status);
  }
}
