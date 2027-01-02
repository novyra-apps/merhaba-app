export interface IceServer { urls: string | string[]; username?: string; credential?: string }

/**
 * Cloudflare Realtime TURN, when its key is configured. The key id and secret are the credential pair
 * Cloudflare issues for its TURN service; they are handed only to authenticated sockets, in the same
 * "ready" message that already carries the STUN servers, and never logged.
 *
 * Without a relay, a user behind a symmetric NAT cannot be reached at all: the two phones never find a
 * path and the call rings into nothing. This is that path.
 */
export function cloudflareTurn(keyId?: string, keySecret?: string): IceServer[] {
  if (!keyId || !keySecret) return [];
  return [{
    urls: [
      'turn:turn.cloudflare.com:3478?transport=udp',
      'turn:turn.cloudflare.com:3478?transport=tcp',
      'turns:turn.cloudflare.com:5349?transport=tcp',
    ],
    username: keyId,
    credential: keySecret,
  }];
}

/** Parses ICE_SERVERS_JSON. Invalid entries are dropped. Credentials are passed through to clients, never logged. */
export function parseIceServers(json: string | undefined): IceServer[] {
  if (!json) return [];
  let v: unknown;
  try { v = JSON.parse(json); } catch { return []; }
  if (!Array.isArray(v)) return [];
  const out: IceServer[] = [];
  for (const e of v) {
    if (!e || typeof e !== 'object') continue;
    const o = e as Record<string, unknown>;
    const urls = typeof o.urls === 'string' ? [o.urls] : Array.isArray(o.urls) ? o.urls.filter((u): u is string => typeof u === 'string') : [];
    const ok = urls.filter((u) => /^(stun|stuns|turn|turns):/.test(u));
    if (!ok.length) continue;
    const s: IceServer = { urls: ok.length === 1 ? ok[0] : ok };
    if (typeof o.username === 'string') s.username = o.username;
    if (typeof o.credential === 'string') s.credential = o.credential;
    out.push(s);
  }
  return out;
}
