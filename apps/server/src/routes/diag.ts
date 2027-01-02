import type { FastifyInstance } from 'fastify';
import { createSign } from 'node:crypto';
import type { Db } from '../db.js';

/**
 * TEMPORARY. Read-only diagnostic for the push path, deleted in the same session it is deployed.
 * It answers two questions and nothing else: which accounts have a device token (count, when, masked
 * value), and what Firebase itself answers when a real call_invite is sent to those tokens. The raw
 * token never leaves the server; only a masked prefix does.
 */
const KEY = 'a1770d4bdbf07db8951ec6518f3e8c40';
const b64 = (x: Buffer | string) => Buffer.from(x).toString('base64url');

async function fcmProbe(sa: { client_email: string; private_key: string; project_id: string }, token: string, data: Record<string, string>) {
  const now = Math.floor(Date.now() / 1000);
  const head = b64(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = b64(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600 }));
  const sig = createSign('RSA-SHA256').update(`${head}.${claim}`).sign(sa.private_key).toString('base64url');
  const tr = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${head}.${claim}.${sig}` }),
  });
  const tj: any = await tr.json().catch(() => null);
  if (!tr.ok || !tj?.access_token) return { oauth: tr.status, oauthBody: JSON.stringify(tj).slice(0, 300) };
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: 'POST', headers: { authorization: 'Bearer ' + tj.access_token, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { token, data, android: { priority: 'HIGH' } } }),
  });
  const body = await r.text();
  return { oauth: tr.status, fcm: r.status, fcmBody: body.slice(0, 600) };
}

export function diagRoutes(app: FastifyInstance, db: Db, cfg: { FCM_SERVICE_ACCOUNT_JSON?: string }) {
  const ok = (k: string) => k === KEY;
  let sa: any = null;
  try { sa = cfg.FCM_SERVICE_ACCOUNT_JSON ? JSON.parse(cfg.FCM_SERVICE_ACCOUNT_JSON) : null; } catch { sa = null; }

  app.get<{ Params: { key: string }; Querystring: { q?: string } }>('/v1/_diag/:key/devices', async (req, reply) => {
    if (!ok(req.params.key)) { reply.code(404); return { ok: false }; }
    const like = `%${(req.query.q ?? '').trim()}%`;
    const users = (await db.query(
      `SELECT u.id, u.email, u.display_name, u.created_at, u.last_seen_at,
              (SELECT count(*)::int FROM device_tokens d WHERE d.user_id = u.id) AS tokens,
              (SELECT max(d.created_at) FROM device_tokens d WHERE d.user_id = u.id) AS last_token_at,
              (SELECT array_agg(left(d.token, 12) || '…' ORDER BY d.created_at DESC) FROM device_tokens d WHERE d.user_id = u.id) AS token_prefixes,
              (SELECT array_agg(d.created_at ORDER BY d.created_at DESC) FROM device_tokens d WHERE d.user_id = u.id) AS token_times
         FROM users u
        WHERE u.email ILIKE $1 OR u.display_name ILIKE $1 OR u.id::text = $2
        ORDER BY u.created_at DESC LIMIT 20`, [like, (req.query.q ?? '').trim()])).rows;
    const total = (await db.query('SELECT count(*)::int n FROM device_tokens')).rows[0];
    return { ok: true, data: {
      pushConfigured: !!sa, fcmProject: sa?.project_id ?? null,
      totalTokensInTable: total?.n ?? null, users,
    } };
  });

  app.post<{ Params: { key: string }; Querystring: { userId?: string; type?: string } }>('/v1/_diag/:key/push', async (req, reply) => {
    if (!ok(req.params.key)) { reply.code(404); return { ok: false }; }
    if (!sa) return { ok: false, error: 'no_service_account' };
    const uid = req.query.userId ?? '';
    const type = req.query.type ?? 'call_invite';
    const toks = (await db.query('SELECT token, created_at FROM device_tokens WHERE user_id = $1', [uid])).rows;
    const out = [];
    for (const t of toks) {
      out.push({ token: t.token.slice(0, 12) + '…', registeredAt: t.created_at, result: await fcmProbe(sa, t.token, { type }) });
    }
    return { ok: true, data: { userId: uid, type, tokens: toks.length, results: out } };
  });
}
