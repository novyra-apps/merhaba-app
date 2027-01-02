import type { Server } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import type { Db } from './db.js';
import { verifyAccess } from './tokens.js';
import { compatible, normalizeFilters, type Filters } from './matching.js';
import { closeSession, createSession, SessionError } from './routes/sessions.js';
import { publicProfile } from './routes/profile.js';
import type { IceServer } from './ice.js';
import { moderationEvents, refreshSuspension } from './moderation.js';
import { closeStaleSessions, healStaleSession } from './sessionSweeper.js';
import { touchPresence } from './presence.js';
import { callEvents, clearAcceptTimer, CALL_REJOIN_GRACE_MS } from './calls.js';
import { chargeMatchFilter, priceForGender, refundOpenCharge, settleCharges } from './coinEconomy.js';

interface Client {
  ws: WebSocket; userId: string; filters: Filters; country: string | null; language: string | null; gender: string | null;
  sessionId: string | null; peer: Client | null; lastPartner: string | null; lastPartnerAt: number;
  /** The friend call this socket is holding, and the person on the other end of it. */
  callId: string | null; callWith: string | null;
  sigCount: number; sigWindow: number; lastFindAt: number; lastNextAt: number; queueTimer: NodeJS.Timeout | null;
}
const MAX_SIGNAL_BYTES = 16 * 1024;
const MAX_SIGNALS_PER_SEC = 60;
const HELLO_TIMEOUT_MS = 10_000;
const MAX_MSGS_PER_SEC = 40;          // any message type, per socket: a client that floods is disconnected
/**
 * Sockets per address. Only meaningful when the host's proxy is trusted (TRUST_PROXY=true):
 * behind an untrusted proxy every client shares the proxy's address, so a small cap would lock
 * out real users instead of abusing ones. With an untrusted proxy the cap is a loose circuit
 * breaker only; the real per-user guard is the single socket a user may hold.
 */
const MAX_SOCKETS_PER_IP = 50;
const MAX_SOCKETS_PER_IP_UNTRUSTED = 500;
const FIND_COOLDOWN_MS = 3_000;       // a client cannot start a new search faster than this
const NEXT_COOLDOWN_MS = 1_000;       // the app auto-skips 1.5 s after a peer leaves, so keep this short
const REMATCH_BLOCK_MS = 30_000;      // default: the same two people are not paired again straight away
const RETRY_INTERVAL_MS = 5_000;      // default: how often blocked pairs are looked at again
const SWEEP_INTERVAL_MS = 5 * 60_000;
/** Blocked pairs remembered for a re-check. Bounded: at most two are recorded per search. */
const MAX_DEFERRED = 5_000;

/**
 * WebSocket matching and signaling at /ws. Protocol (JSON):
 *  -> hello {token}            access token from /v1/auth/google. Replies ready {iceServers?}.
 *  -> find {gender?, localOnly?, countriesInclude?, countriesExclude?, languages?}   joins the queue (omitted filters use saved preferences)
 *  <- queued | matched {session, initiator, peer}   peer is the public profile only
 *  <- no_match                 nobody compatible showed up within the match timeout; the search stays open
 *                              for clients that ignore it, so an app that does not know the message keeps waiting
 *  -> signal {session, data}   relayed to the peer (SDP / ICE)
 *  -> connected {session}      media is up: the session becomes active
 *  -> next | leave             ends the session. The peer gets peer_left and decides for itself; only the
 *                              sender is requeued (next).
 *  <- error {message}
 * The queue lives in memory (single instance). Sessions are stored in Postgres.
 */
export function attachRealtime(server: Server, db: Db, secret: string, ice: IceServer[] | (() => Promise<IceServer[]>), trustProxy = false,
  opts: { matchTimeoutMs?: number; rematchBlockMs?: number; retryIntervalMs?: number } = {}) {
  const wss = new WebSocketServer({ server, path: '/ws', maxPayload: 64 * 1024 });
  const byUser = new Map<string, Client>();
  /**
   * Friend calls are decided over HTTP; the socket only carries the news. One listener per server, so
   * a test that builds several apps does not deliver the same event several times.
   */
  const onCallEvent = ({ userId, payload }: { userId: string; payload: Record<string, unknown> }) => {
    const c = byUser.get(userId);
    if (!c) return;
    // A ring takes the callee out of the match queue. Being called is not searching, and a search
    // left running would end the call on its own match timeout.
    if (payload.type === 'call_invite') unqueue(c);
    send(c.ws, payload);
  };
  callEvents.on('call', onCallEvent);
  /** The HTTP hangup ended the row; this side clears the two sockets that were holding the room. */
  const onCallEnd = ({ callId, reason }: { callId: string; reason: string }) => { void finishCall(callId, reason).catch(() => undefined); };
  callEvents.on('end', onCallEnd);
  wss.on('close', () => { callEvents.off('call', onCallEvent); callEvents.off('end', onCallEnd); });
  const queue: Client[] = [];
  /**
   * Pairs that a search skipped only because of the rematch block. Nothing else re-examines the
   * queue, so without this a blocked pair that are the only compatible people online would wait
   * for the match timeout instead of pairing the moment the block expires.
   */
  const deferred = new Map<string, { a: Client; b: Client; at: number }>();
  const deferredKey = (x: Client, y: Client) => (x.userId < y.userId ? x.userId + '|' + y.userId : y.userId + '|' + x.userId);
  const matchTimeoutMs = opts.matchTimeoutMs ?? 90_000;
  const rematchBlockMs = opts.rematchBlockMs ?? REMATCH_BLOCK_MS;
  const retryIntervalMs = opts.retryIntervalMs ?? RETRY_INTERVAL_MS;
  const socketCap = trustProxy ? MAX_SOCKETS_PER_IP : MAX_SOCKETS_PER_IP_UNTRUSTED;
  const send = (ws: WebSocket, o: unknown) => { if (ws.readyState === 1) ws.send(JSON.stringify(o)); };
  /** Session ids this process is actually holding a pair for. Everything else open in the database is stale. */
  const liveSessions = () => new Set([...byUser.values()].map((c) => c.sessionId).filter((s): s is string => !!s));
  const clearQueueTimer = (c: Client) => { if (c.queueTimer) { clearTimeout(c.queueTimer); c.queueTimer = null; } };
  const unqueue = (c: Client) => { const i = queue.indexOf(c); if (i >= 0) queue.splice(i, 1); clearQueueTimer(c); };

  /**
   * Answers a search that found nobody instead of leaving it silent. The client is NOT removed from
   * the queue: a build that does not know no_match keeps waiting exactly as before (it can still be
   * matched), and a build that does closes its socket, which takes it out of the queue by itself.
   */
  function armQueueTimeout(c: Client) {
    clearQueueTimer(c);
    if (matchTimeoutMs <= 0) return;
    c.queueTimer = setTimeout(() => {
      c.queueTimer = null;
      if (c.sessionId || queue.indexOf(c) < 0) return;
      c.lastFindAt = 0;                 // the answer is in: searching again right away is a real user action
      // A narrowing filter is paid for when the search starts and given back when it finds nobody.
      void refundOpenCharge(db, c.userId).catch(() => undefined);
      send(c.ws, { type: 'no_match' });
    }, matchTimeoutMs);
    c.queueTimer.unref?.();
  }

  /**
   * Ends the session for both sides. The other side is told and left to decide for itself:
   * it is not silently pushed back into the queue, which used to race with its own next.
   */
  async function endSession(c: Client, reason: string) {
    const sid = c.sessionId, peer = c.peer;
    if (!sid) return;
    c.sessionId = null; c.peer = null;
    if (peer && peer.sessionId === sid) { peer.sessionId = null; peer.peer = null; send(peer.ws, { type: 'peer_left' }); }
    try { await closeSession(db, sid, c.userId, 'ended', reason); } catch { /* already closed */ }
  }

  async function profileOf(userId: string) {
    const u = (await db.query('SELECT country, language, gender FROM users WHERE id=$1', [userId])).rows[0];
    const p = (await db.query('SELECT preferred_country, preferred_language, preferred_gender FROM user_preferences WHERE user_id=$1', [userId])).rows[0];
    return { u, p };
  }

  type PairResult = { ok: true; sid: string } | { ok: false; skip: 'blocked' | 'inactive' | 'busy' };

  /**
   * Creates the session, healing a dead one first. Without the heal a single stale row makes the
   * pair impossible and the waiting person is dropped, so one broken account starves everyone it meets.
   */
  async function pair(c: Client, o: Client): Promise<PairResult> {
    for (let attempt = 0; attempt < 2; attempt++) {
      try { return { ok: true, sid: await createSession(db, c.userId, o.userId) }; }
      catch (e) {
        if (!(e instanceof SessionError)) throw e;
        if (e.code === 'blocked') return { ok: false, skip: 'blocked' };
        if (e.code === 'user_inactive') return { ok: false, skip: 'inactive' };
        if (e.code !== 'already_in_session') return { ok: false, skip: 'busy' };
        const live = liveSessions();
        const healed = (await healStaleSession(db, c.userId, live)) || (await healStaleSession(db, o.userId, live));
        if (!healed) return { ok: false, skip: 'busy' };
      }
    }
    return { ok: false, skip: 'busy' };
  }

  /** The tail every pairing shares: both sides marked, both told. Callers own the queue bookkeeping. */
  async function completeMatch(c: Client, o: Client, sid: string) {
    const now = Date.now();
    c.sessionId = o.sessionId = sid; c.peer = o; o.peer = c;
    c.lastPartner = o.userId; o.lastPartner = c.userId; c.lastPartnerAt = o.lastPartnerAt = now;
    c.lastFindAt = o.lastFindAt = 0;
    // Whoever paid for a narrowing search has now received what they paid for.
    await settleCharges(db, [c.userId, o.userId], sid).catch(() => undefined);
    const [pc, po] = await Promise.all([peerView(c.userId), peerView(o.userId)]);
    send(c.ws, { type: 'matched', session: sid, room: sid, initiator: true, peer: po });
    send(o.ws, { type: 'matched', session: sid, room: sid, initiator: false, peer: pc });
  }

  /**
   * Friend calls have their own rooms. The two phones are paired here by the call id, the room they
   * talk in is derived from that id, and no session row is ever created: a private call is not a
   * match, so it never reaches the queue, the open-session rule, or the match history.
   */
  type CallRoom = { started: boolean; grace: NodeJS.Timeout | null };
  const callRooms = new Map<string, CallRoom>();
  const callRoomId = (callId: string) => 'call:' + callId;

  function callRoom(callId: string): CallRoom {
    let r = callRooms.get(callId);
    if (!r) { r = { started: false, grace: null }; callRooms.set(callId, r); }
    if (r.grace) { clearTimeout(r.grace); r.grace = null; }
    return r;
  }

  /** Ends the call once, and tells whichever phones still hold it that it is over. */
  async function finishCall(callId: string, reason: string) {
    // The row may already be closed by the HTTP hangup route. The phones still have to be cleared
    // either way, or a socket would keep thinking it is in a call and refuse every search.
    const row = (await db.query(
      `UPDATE call_invites SET status='ended', ended_at=COALESCE(ended_at, now()), end_reason=COALESCE(end_reason, $2)
       WHERE id=$1 AND status IN ('accepted','active') RETURNING caller_id, callee_id`,
      [callId, reason])).rows[0]
      ?? (await db.query('SELECT caller_id, callee_id FROM call_invites WHERE id=$1', [callId])).rows[0];
    const room = callRooms.get(callId);
    if (room?.grace) { clearTimeout(room.grace); room.grace = null; }
    callRooms.delete(callId);
    clearAcceptTimer(callId);
    if (!row) return;
    for (const who of [row.caller_id, row.callee_id]) {
      const c = byUser.get(String(who));
      if (c && c.callId === callId) { c.callId = null; c.callWith = null; send(c.ws, { type: 'call_ended', callId, reason }); }
    }
  }

  /**
   * A side of an accepted call joins its socket here. Both sides present is what starts the media;
   * a side coming back after a dropped socket only gets its route restored, never a new call.
   */
  async function joinCall(c: Client, callId: string) {
    const inv = (await db.query(
      "SELECT * FROM call_invites WHERE id=$1 AND status IN ('accepted','active') AND (caller_id=$2 OR callee_id=$2)",
      [callId, c.userId])).rows[0];
    if (!inv) return send(c.ws, { type: 'error', message: 'call_not_accepted' });
    unqueue(c);                                   // a call is not a search
    const isCaller = inv.caller_id === c.userId;
    const otherId = String(isCaller ? inv.callee_id : inv.caller_id);
    c.callId = callId; c.callWith = otherId;
    const peer = byUser.get(otherId);
    const peerHere = !!peer && peer.callId === callId;
    const room = callRoom(callId);
    if (!peerHere) return send(c.ws, { type: 'call_waiting', callId });
    clearAcceptTimer(callId);                     // both sides are here: nothing left to guard
    if (room.started) {
      // The call is already up and this side is coming back. The media is peer to peer and never
      // stopped, so the room is only a route here: rebuilding it would tear down a working call.
      send(c.ws, { type: 'call_rejoined', callId, room: callRoomId(callId) });
      send(peer!.ws, { type: 'call_peer_back', callId });
      return;
    }
    room.started = true;
    const [mine, theirs] = await Promise.all([peerView(c.userId), peerView(otherId)]);
    send(c.ws, { type: 'call_ready', callId, room: callRoomId(callId), initiator: isCaller, peer: theirs });
    send(peer!.ws, { type: 'call_ready', callId, room: callRoomId(callId), initiator: !isCaller, peer: mine });
  }

  /** Remembers a pair the search skipped for the rematch block, so the tick can look again. */
  function rememberDeferred(a: Client, b: Client) {
    if (deferred.size >= MAX_DEFERRED) return;
    const key = deferredKey(a, b);
    if (!deferred.has(key)) deferred.set(key, { a, b, at: Math.max(a.lastPartnerAt, b.lastPartnerAt) });
  }

  async function enqueue(c: Client) {
    unqueue(c);
    for (let i = 0; i < queue.length; i++) {
      const o = queue[i];
      if (o === c) continue;
      if (o.ws.readyState !== 1 || byUser.get(o.userId) !== o) { queue.splice(i--, 1); continue; }
      const same = o.lastPartner === c.userId || c.lastPartner === o.userId;
      if (same && Date.now() - Math.max(o.lastPartnerAt, c.lastPartnerAt) < rematchBlockMs) { rememberDeferred(c, o); continue; }
      if (!compatible(c, o)) continue;
      if (c.sessionId) return;                    // matched by another find while we were waiting
      const r = await pair(c, o);
      if (!r.ok) {
        if (r.skip !== 'blocked') { const idx = queue.indexOf(o); if (idx >= 0) queue.splice(idx, 1); i--; }
        continue;
      }
      // The other client may have left while the session was being created.
      const oi = queue.indexOf(o);
      if (oi < 0 || o.ws.readyState !== 1) {
        await closeSession(db, r.sid, c.userId, 'failed', 'peer_gone').catch(() => undefined);
        if (oi >= 0) queue.splice(oi, 1);
        i--;
        continue;
      }
      queue.splice(oi, 1);
      clearQueueTimer(o);
      await completeMatch(c, o, r.sid);
      return;
    }
    if (c.sessionId || c.ws.readyState !== 1) return;
    queue.push(c);
    send(c.ws, { type: 'queued' });
    armQueueTimeout(c);
  }
  /**
   * Looks again at the pairs a search had to skip for the rematch block. No database work at all
   * unless a pair is actually due: the checks are the in-memory queue, the live sockets and the
   * same compatible() the search itself uses. Only one side starts the pairing; createSession and
   * the open-session index still make a second pairing of the same person impossible.
   */
  async function retryDeferred() {
    if (!deferred.size) return;
    const now = Date.now();
    const stillQueued = (x: Client) => !x.sessionId && x.ws.readyState === 1 && byUser.get(x.userId) === x && queue.indexOf(x) >= 0;
    for (const [key, d] of [...deferred]) {
      const { a, b, at } = d;
      if (!stillQueued(a) || !stillQueued(b)) { deferred.delete(key); continue; }   // left, matched or disconnected
      if (now - at < rematchBlockMs) continue;                                      // still blocked: next tick
      if (!compatible(a, b)) { deferred.delete(key); continue; }
      deferred.delete(key);
      const r = await pair(a, b);
      if (!r.ok) continue;
      if (!stillQueued(a) || !stillQueued(b)) {
        await closeSession(db, r.sid, a.userId, 'failed', 'peer_gone').catch(() => undefined);
        continue;
      }
      unqueue(a); unqueue(b);
      await completeMatch(a, b, r.sid);
    }
  }
  const retryTimer = setInterval(() => { void retryDeferred().catch(() => undefined); }, retryIntervalMs);
  retryTimer.unref?.();

  async function peerView(id: string) {
    const r = (await db.query('SELECT id, display_name, bio, country, language, gender, gender_visible, profile_image FROM users WHERE id=$1', [id])).rows[0];
    return publicProfile(r);
  }

  // A suspension ends the user's live socket and session at once.
  const onSuspended = (userId: string) => { const c = byUser.get(userId); if (c) { send(c.ws, { type: 'error', message: 'account_suspended' }); c.ws.close(4003, 'suspended'); } };
  moderationEvents.on('suspended', onSuspended);

  // A session row left open by a dead process would lock its users out of matching for good:
  // close every open session this process holds no socket for, now and every five minutes.
  const sweep = () => closeStaleSessions(db, liveSessions()).catch(() => 0);
  void sweep();
  const sweepTimer = setInterval(sweep, SWEEP_INTERVAL_MS);
  sweepTimer.unref?.();

  const perIp = new Map<string, number>();
  wss.on('connection', (ws, req) => {
    const ip = (trustProxy ? String(req.headers['x-forwarded-for'] ?? '').split(',')[0].trim() : '') || req.socket.remoteAddress || 'unknown';
    if ((perIp.get(ip) ?? 0) >= socketCap) { send(ws, { type: 'error', message: 'too_many_connections' }); ws.close(4008, 'too_many'); return; }
    perIp.set(ip, (perIp.get(ip) ?? 0) + 1);
    ws.on('close', () => { const n = (perIp.get(ip) ?? 1) - 1; if (n <= 0) perIp.delete(ip); else perIp.set(ip, n); });
    let msgSec = 0, msgCount = 0;
    let me: Client | null = null;
    const timer = setTimeout(() => { if (!me) { send(ws, { type: 'error', message: 'hello_timeout' }); ws.close(4001, 'hello_timeout'); } }, HELLO_TIMEOUT_MS);
    // Messages are handled one at a time per socket so a fast client cannot interleave two finds.
    let chain: Promise<void> = Promise.resolve();
    ws.on('message', (raw) => {
      const sec = Math.floor(Date.now() / 1000); if (sec !== msgSec) { msgSec = sec; msgCount = 0; }
      if (++msgCount > MAX_MSGS_PER_SEC) { send(ws, { type: 'error', message: 'rate_limited' }); ws.close(4008, 'flood'); return; }
      chain = chain.then(() => handle(raw.toString()).catch(() => send(ws, { type: 'error', message: 'internal' }))); });

    async function handle(text: string) {
      let msg: any;
      try { msg = JSON.parse(text); } catch { return send(ws, { type: 'error', message: 'bad_json' }); }
      if (!msg || typeof msg !== 'object') return send(ws, { type: 'error', message: 'bad_json' });
      if (msg.type === 'hello') {
        if (me) return;
        const uid = typeof msg.token === 'string' ? await verifyAccess(secret, msg.token) : null;
        const status = uid ? await refreshSuspension(db, uid) : null;
        const u = status ? { account_status: status } : null;
        if (!uid || !u) { send(ws, { type: 'error', message: 'auth_required' }); return ws.close(4001, 'auth_required'); }
        if (u.account_status !== 'active') { send(ws, { type: 'error', message: 'account_' + u.account_status }); return ws.close(4003, 'inactive'); }
        const old = byUser.get(uid);
        if (old) { send(old.ws, { type: 'error', message: 'replaced' }); old.ws.close(4009, 'replaced'); await dropClient(old); }
        clearTimeout(timer);
        me = { ws, userId: uid, filters: normalizeFilters({}), country: null, language: null, gender: null, sessionId: null, peer: null, lastPartner: null, lastPartnerAt: 0, callId: null, callWith: null, sigCount: 0, sigWindow: 0, lastFindAt: 0, lastNextAt: 0, queueTimer: null };
        byUser.set(uid, me);
        touchPresence(db, uid);
        // TURN credentials are minted per hour and handed to an authenticated socket only; a failure
        // to mint them still leaves the STUN servers, so the call can go direct.
        const servers = typeof ice === 'function' ? await ice().catch(() => [] as IceServer[]) : ice;
        return send(ws, servers.length ? { type: 'ready', iceServers: servers } : { type: 'ready' });
      }
      if (!me) return send(ws, { type: 'error', message: 'hello_first' });
      touchPresence(db, me.userId);
      switch (msg.type) {
        case 'find': {
          // A ring or a call owns this user. Joining the random queue here is exactly how a private
          // call used to end up in the matchmaker's hands, so it is refused outright. A ring that
          // already timed out is closed first, so an old ring can never keep anyone out of a search.
          if (me.callId) return send(ws, { type: 'error', message: 'in_call' });
          const inCall = (await db.query(
            `WITH gone AS (
               UPDATE call_invites SET status='expired'
                WHERE status='ringing' AND expires_at <= now() AND (caller_id=$1 OR callee_id=$1) RETURNING 1),
             stale AS (
               UPDATE call_invites SET status='expired'
                WHERE status='accepted' AND started_at IS NULL
                  AND created_at < now() - interval '2 minutes'
                  AND (caller_id=$1 OR callee_id=$1) RETURNING 1)
             SELECT 1 FROM call_invites
              WHERE status IN ('ringing','accepted','active') AND (caller_id=$1 OR callee_id=$1) LIMIT 1`,
            [me.userId])).rows[0];
          if (inCall) return send(ws, { type: 'error', message: 'in_call' });
          const now = Date.now();
          if (now - me.lastFindAt < FIND_COOLDOWN_MS) return;      // one search per cooldown, not ten
          me.lastFindAt = now;
          await endSession(me, 'next');
          const { u, p } = await profileOf(me.userId);
          if (!u) return;
          me.country = u.country; me.language = u.language; me.gender = u.gender;
          const given = normalizeFilters(msg);
          // Filters the client did not send fall back to saved preferences.
          const hasGender = ['male', 'female', 'any'].includes(msg.gender ?? msg.genderFilter);
          me.filters = {
            ...given,
            gender: hasGender ? given.gender : (['male', 'female'].includes(p?.preferred_gender) ? p.preferred_gender : 'any'),
            countriesInclude: given.countriesInclude.length || !p?.preferred_country ? given.countriesInclude : [String(p.preferred_country).toUpperCase()],
            languages: given.languages.length || !p?.preferred_language ? given.languages : [String(p.preferred_language).toLowerCase()],
          };
          // A search that narrowed who you meet costs coins, and the app showed the price first.
          await refundOpenCharge(db, me.userId).catch(() => undefined);
          const price = priceForGender(me.filters.gender);
          if (price > 0) {
            const charged = await chargeMatchFilter(db, me.userId, me.filters.gender, price);
            if (!charged.ok) return send(ws, { type: 'error', message: 'insufficient_coins', price, coins: charged.coins });
          }
          return enqueue(me);
        }
        case 'signal': {
          if (!me.sessionId || (msg.session ?? msg.room) !== me.sessionId || !me.peer) return;
          const now = Math.floor(Date.now() / 1000);
          if (now !== me.sigWindow) { me.sigWindow = now; me.sigCount = 0; }
          if (++me.sigCount > MAX_SIGNALS_PER_SEC) return send(ws, { type: 'error', message: 'rate_limited' });
          if (Buffer.byteLength(JSON.stringify(msg.data ?? null)) > MAX_SIGNAL_BYTES) return send(ws, { type: 'error', message: 'too_large' });
          return send(me.peer.ws, { type: 'signal', data: msg.data });
        }
        case 'connected': {
          if (me.sessionId && msg.session === me.sessionId) await closeSession(db, me.sessionId, me.userId, 'active', '');
          return;
        }
        case 'block': {
          // Block the person we were just matched with (or any user id). Stored; never matched again.
          const target = String(msg.userId ?? msg.sub ?? '');
          if (!/^[0-9a-f-]{36}$/i.test(target) || target === me.userId) return;
          const t = (await db.query('SELECT 1 FROM users WHERE id=$1', [target])).rows[0];
          if (!t) return;
          await db.query('INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING', [me.userId, target]);
          return send(ws, { type: 'block_ack' });
        }
        case 'next': {
          // Skipping to the next person is a matchmaking action: inside a friend call it would put
          // the caller back in the random queue, so it is refused here as well as hidden in the app.
          if (me.callId) return;
          await refundOpenCharge(db, me.userId).catch(() => undefined);
          const now = Date.now();
          if (now - me.lastNextAt < NEXT_COOLDOWN_MS) return;      // a tight loop of skips is ignored
          me.lastNextAt = now;
          await endSession(me, 'next');
          unqueue(me);
          return enqueue(me);
        }
        case 'typing': {
          // A typing hint is never stored: it only reaches the other phone while both are in the app,
          // and only between friends.
          const to = String(msg.toId ?? '');
          if (!/^[0-9a-f-]{36}$/i.test(to) || to === me.userId) return;
          const friend = (await db.query(
            "SELECT 1 FROM friendships WHERE status='accepted' AND ((requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1))",
            [me.userId, to])).rows[0];
          if (!friend) return;
          const peer = byUser.get(to);
          if (peer) send(peer.ws, { type: 'peer_typing', withId: me.userId });
          return;
        }
        case 'leave': { await refundOpenCharge(db, me.userId).catch(() => undefined); await endSession(me, 'user_left'); unqueue(me); return; }
        case 'call_join': {
          const callId = String(msg.callId ?? '');
          if (!/^[0-9a-f-]{36}$/i.test(callId)) return send(ws, { type: 'error', message: 'invalid_call' });
          return joinCall(me, callId);
        }
        case 'call_signal': {
          const callId = String(msg.callId ?? '');
          if (!me.callId || me.callId !== callId || !me.callWith) return;
          const now = Math.floor(Date.now() / 1000);
          if (now !== me.sigWindow) { me.sigWindow = now; me.sigCount = 0; }
          if (++me.sigCount > MAX_SIGNALS_PER_SEC) return send(ws, { type: 'error', message: 'rate_limited' });
          if (Buffer.byteLength(JSON.stringify(msg.data ?? null)) > MAX_SIGNAL_BYTES) return send(ws, { type: 'error', message: 'too_large' });
          const peer = byUser.get(me.callWith);
          if (peer && peer.callId === callId) send(peer.ws, { type: 'call_signal', callId, data: msg.data });
          return;
        }
        case 'call_connected': {
          const callId = String(msg.callId ?? '');
          if (!me.callId || me.callId !== callId) return;
          await db.query("UPDATE call_invites SET status='active', started_at=COALESCE(started_at, now()) WHERE id=$1 AND status='accepted'", [callId]);
          return;
        }
        case 'call_leave': {
          const callId = String(msg.callId ?? '');
          if (!me.callId || me.callId !== callId) return;
          return finishCall(callId, 'hangup');
        }
      }
    }

    async function dropClient(c: Client) {
      unqueue(c);
      await refundOpenCharge(db, c.userId).catch(() => undefined);
      if (byUser.get(c.userId) === c) byUser.delete(c.userId);
      const callId = c.callId, otherId = c.callWith;
      if (callId) {
        c.callId = null; c.callWith = null;
        const peer = otherId ? byUser.get(otherId) : null;
        if (peer && peer.callId === callId) send(peer.ws, { type: 'call_peer_left', callId });
        // The media is peer to peer: a dropped socket is not the end of the call. The phone has the
        // grace window to come back and rejoin its room; if it does not, the call is over.
        const room = callRooms.get(callId);
        if (room && !room.grace) {
          room.grace = setTimeout(() => { void finishCall(callId, 'peer_lost').catch(() => undefined); }, CALL_REJOIN_GRACE_MS);
          room.grace.unref?.();
        }
      }
      await endSession(c, 'disconnect');
    }
    ws.on('close', () => { clearTimeout(timer); if (me) void dropClient(me); });
  });

  // Keepalive: ping every 25s; drop sockets that did not answer by the next round.
  const alive = new WeakSet<WebSocket>();
  wss.on('connection', (ws) => { alive.add(ws); ws.on('pong', () => alive.add(ws)); });
  const ka = setInterval(() => { for (const ws of wss.clients) { if (!alive.has(ws)) { ws.terminate(); continue; } alive.delete(ws); try { ws.ping(); } catch { /* closing */ } } }, 25_000);
  wss.on('close', () => { clearInterval(ka); clearInterval(sweepTimer); clearInterval(retryTimer); deferred.clear(); for (const r of callRooms.values()) if (r.grace) clearTimeout(r.grace); callRooms.clear(); moderationEvents.off('suspended', onSuspended); });
  return { wss, queueSize: () => queue.length, online: () => byUser.size, liveSessions, close: () => new Promise<void>((r) => { for (const c of wss.clients) c.terminate(); wss.close(() => r()); }) };
}
