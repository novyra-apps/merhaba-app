import type { Server } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import type { Db } from './db.js';
import { verifyAccess } from './tokens.js';
import { compatible, normalizeFilters, type Filters } from './matching.js';
import { closeSession, createSession, SessionError } from './routes/sessions.js';
import { publicProfile } from './routes/profile.js';
import type { IceServer } from './ice.js';
import { moderationEvents, refreshSuspension } from './moderation.js';

interface Client {
  ws: WebSocket; userId: string; filters: Filters; country: string | null; language: string | null; gender: string | null;
  sessionId: string | null; peer: Client | null; lastPartner: string | null; sigCount: number; sigWindow: number;
}
const MAX_SIGNAL_BYTES = 16 * 1024;
const MAX_SIGNALS_PER_SEC = 60;
const HELLO_TIMEOUT_MS = 10_000;
const MAX_MSGS_PER_SEC = 40;          // any message type, per socket: a client that floods is disconnected
const MAX_SOCKETS_PER_IP = 8;

/**
 * WebSocket matching and signaling at /ws. Protocol (JSON):
 *  -> hello {token}            access token from /v1/auth/google. Replies ready {iceServers?}.
 *  -> find {gender?, localOnly?, countriesInclude?, countriesExclude?, languages?}   joins the queue (omitted filters use saved preferences)
 *  <- queued | matched {session, initiator, peer}   peer is the public profile only
 *  -> signal {session, data}   relayed to the peer (SDP / ICE)
 *  -> connected {session}      media is up: the session becomes active
 *  -> next | leave             ends the session (next also requeues). The peer gets peer_left.
 *  <- error {message}
 * The queue lives in memory (single instance). Sessions are stored in Postgres.
 */
export function attachRealtime(server: Server, db: Db, secret: string, ice: IceServer[], trustProxy = false) {
  const wss = new WebSocketServer({ server, path: '/ws', maxPayload: 64 * 1024 });
  const byUser = new Map<string, Client>();
  const queue: Client[] = [];
  const send = (ws: WebSocket, o: unknown) => { if (ws.readyState === 1) ws.send(JSON.stringify(o)); };
  const unqueue = (c: Client) => { const i = queue.indexOf(c); if (i >= 0) queue.splice(i, 1); };

  async function endSession(c: Client, reason: string, requeue: boolean) {
    const sid = c.sessionId, peer = c.peer;
    if (!sid) return;
    c.sessionId = null; c.peer = null;
    if (peer && peer.sessionId === sid) { peer.sessionId = null; peer.peer = null; send(peer.ws, { type: 'peer_left' }); }
    try { await closeSession(db, sid, c.userId, 'ended', reason); } catch { /* already closed */ }
    if (peer && peer.ws.readyState === 1 && byUser.get(peer.userId) === peer && requeue) void enqueue(peer);
  }

  async function profileOf(userId: string) {
    const u = (await db.query('SELECT country, language, gender FROM users WHERE id=$1', [userId])).rows[0];
    const p = (await db.query('SELECT preferred_country, preferred_language, preferred_gender FROM user_preferences WHERE user_id=$1', [userId])).rows[0];
    return { u, p };
  }

  async function enqueue(c: Client) {
    unqueue(c);
    for (let i = 0; i < queue.length; i++) {
      const o = queue[i];
      if (o.ws.readyState !== 1 || byUser.get(o.userId) !== o) { queue.splice(i--, 1); continue; }
      if (o.lastPartner === c.userId || c.lastPartner === o.userId) { if (queue.length > 1) continue; }
      if (!compatible(c, o)) continue;
      if (c.sessionId) return;                    // matched by another find while we were waiting
      let sid: string;
      try { sid = await createSession(db, c.userId, o.userId); }
      catch (e) {
        if (e instanceof SessionError && (e.code === 'blocked')) continue;
        if (e instanceof SessionError && (e.code === 'user_inactive')) { queue.splice(i--, 1); send(o.ws, { type: 'error', message: 'account_inactive' }); continue; }
        if (e instanceof SessionError && e.code === 'already_in_session') { queue.splice(i--, 1); continue; }
        throw e;
      }
      // The other client may have left while the session was being created.
      if (queue.indexOf(o) < 0 || o.ws.readyState !== 1) { await closeSession(db, sid, c.userId, 'failed', 'peer_gone'); queue.splice(queue.indexOf(o), 1); i--; continue; }
      queue.splice(queue.indexOf(o), 1);
      c.sessionId = o.sessionId = sid; c.peer = o; o.peer = c; c.lastPartner = o.userId; o.lastPartner = c.userId;
      const [pc, po] = await Promise.all([peerView(c.userId), peerView(o.userId)]);
      send(c.ws, { type: 'matched', session: sid, room: sid, initiator: true, peer: po });
      send(o.ws, { type: 'matched', session: sid, room: sid, initiator: false, peer: pc });
      return;
    }
    queue.push(c);
    send(c.ws, { type: 'queued' });
  }
  async function peerView(id: string) {
    const r = (await db.query('SELECT id, display_name, bio, country, language, gender, gender_visible, profile_image FROM users WHERE id=$1', [id])).rows[0];
    return publicProfile(r);
  }

  // A suspension ends the user's live socket and session at once.
  const onSuspended = (userId: string) => { const c = byUser.get(userId); if (c) { send(c.ws, { type: 'error', message: 'account_suspended' }); c.ws.close(4003, 'suspended'); } };
  moderationEvents.on('suspended', onSuspended);

  const perIp = new Map<string, number>();
  wss.on('connection', (ws, req) => {
    const ip = (trustProxy ? String(req.headers['x-forwarded-for'] ?? '').split(',')[0].trim() : '') || req.socket.remoteAddress || 'unknown';
    if ((perIp.get(ip) ?? 0) >= MAX_SOCKETS_PER_IP) { send(ws, { type: 'error', message: 'too_many_connections' }); ws.close(4008, 'too_many'); return; }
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
        me = { ws, userId: uid, filters: normalizeFilters({}), country: null, language: null, gender: null, sessionId: null, peer: null, lastPartner: null, sigCount: 0, sigWindow: 0 };
        byUser.set(uid, me);
        return send(ws, ice.length ? { type: 'ready', iceServers: ice } : { type: 'ready' });
      }
      if (!me) return send(ws, { type: 'error', message: 'hello_first' });
      switch (msg.type) {
        case 'find': {
          await endSession(me, 'next', false);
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
        case 'next': { await endSession(me, 'next', true); unqueue(me); return enqueue(me); }
        case 'leave': { await endSession(me, 'user_left', true); unqueue(me); return; }
      }
    }

    async function dropClient(c: Client) {
      unqueue(c);
      if (byUser.get(c.userId) === c) byUser.delete(c.userId);
      await endSession(c, 'disconnect', true);
    }
    ws.on('close', () => { clearTimeout(timer); if (me) void dropClient(me); });
  });

  // Keepalive: ping every 25s; drop sockets that did not answer by the next round.
  const alive = new WeakSet<WebSocket>();
  wss.on('connection', (ws) => { alive.add(ws); ws.on('pong', () => alive.add(ws)); });
  const ka = setInterval(() => { for (const ws of wss.clients) { if (!alive.has(ws)) { ws.terminate(); continue; } alive.delete(ws); try { ws.ping(); } catch { /* closing */ } } }, 25_000);
  wss.on('close', () => { clearInterval(ka); moderationEvents.off('suspended', onSuspended); });
  return { wss, queueSize: () => queue.length, online: () => byUser.size, close: () => new Promise<void>((r) => { for (const c of wss.clients) c.terminate(); wss.close(() => r()); }) };
}
