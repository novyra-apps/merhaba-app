export interface IceServer { urls: string | string[]; username?: string; credential?: string }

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

const TURN_API = 'https://rtc.live.cloudflare.com/v1/turn/keys';

/**
 * Cloudflare Realtime TURN, the right way round.
 *
 * The TURN key never reaches a phone: the server asks Cloudflare for short-lived credentials and hands
 * those out instead. They expire on their own, so a copied credential is worth nothing after an hour,
 * and the key stays here. Without a relay a user behind a symmetric NAT cannot be reached at all.
 *
 * The credential is cached until shortly before it expires: one API call per hour, not one per socket.
 */
export function createTurnProvider(
  keyId: string | undefined,
  keySecret: string | undefined,
  fallback: IceServer[] = [],
  ttlSeconds = 3600,
  fetchImpl: typeof fetch = fetch,
): () => Promise<IceServer[]> {
  if (!keyId || !keySecret) return async () => fallback;
  let cached: { servers: IceServer[]; until: number } | null = null;
  let inflight: Promise<IceServer[]> | null = null;

  async function mint(): Promise<IceServer[]> {
    const r = await fetchImpl(`${TURN_API}/${encodeURIComponent(keyId!)}/credentials/generate-ice-servers`, {
      method: 'POST',
      headers: { authorization: `Bearer ${keySecret}`, 'content-type': 'application/json' },
      body: JSON.stringify({ ttl: ttlSeconds }),
    });
    if (!r.ok) throw new Error('turn ' + r.status);
    const body = await r.json() as { iceServers?: IceServer[] };
    const servers = Array.isArray(body.iceServers) ? body.iceServers : [];
    if (!servers.length) throw new Error('turn empty');
    // Renew a minute early so a call never starts on a credential that dies mid-negotiation.
    cached = { servers, until: Date.now() + Math.max(60, ttlSeconds - 60) * 1000 };
    return servers;
  }

  return async () => {
    if (cached && Date.now() < cached.until) return [...cached.servers, ...fallback];
    if (!inflight) inflight = mint().finally(() => { inflight = null; });
    try {
      const fresh = await inflight;
      return [...fresh, ...fallback];
    } catch {
      // A TURN outage must not stop a call that direct STUN can still carry.
      return cached ? [...cached.servers, ...fallback] : fallback;
    }
  };
}
