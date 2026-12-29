import { createSign } from 'node:crypto';
import type { Db } from './db.js';

export interface PushPayload { title: string; body: string; data: Record<string, string> }
/** 'invalid' means the token is dead and should be forgotten. */
export interface PushSender { send(token: string, p: PushPayload): Promise<'ok' | 'invalid' | 'error'> }

let sender: PushSender | null = null;
export const setPushSender = (s: PushSender | null) => { sender = s; };

/** What a locked screen may show: nothing about the reason. The details are in the app after the user opens it. */
export const LOCK_SCREEN = { title: 'Merhaba', body: 'You have a new notice' };

/** Stores an in-app notice and, if push is configured, sends a generic push. Never throws: a push failure must not undo a sanction or a decision. */
export async function notify(db: Db, userId: string, type: string, title: string, message: string): Promise<void> {
  try {
    await db.query('INSERT INTO notifications (user_id, notification_type, title, message) VALUES ($1,$2,$3,$4)', [userId, type, title, message]);
    if (!sender) return;
    const toks = (await db.query('SELECT token FROM device_tokens WHERE user_id=$1', [userId])).rows;
    for (const t of toks) {
      const r = await sender.send(t.token, { ...LOCK_SCREEN, data: { type } });
      if (r === 'invalid') await db.query('DELETE FROM device_tokens WHERE token=$1', [t.token]);
    }
  } catch { /* logged by the caller's own flow; notices are best effort */ }
}

type F = typeof fetch;
const b64 = (x: Buffer | string) => Buffer.from(x).toString('base64url');

/** Firebase Cloud Messaging (HTTP v1, free). Needs a service account JSON given by environment, never stored in the repo. */
export function fcmSender(serviceAccountJson: string, f: F = fetch): PushSender | null {
  let sa: { client_email: string; private_key: string; project_id: string };
  try { sa = JSON.parse(serviceAccountJson); } catch { return null; }
  if (!sa.client_email || !sa.private_key || !sa.project_id) return null;
  let cached: { token: string; exp: number } | null = null;
  async function access(): Promise<string> {
    if (cached && cached.exp > Date.now() + 60_000) return cached.token;
    const now = Math.floor(Date.now() / 1000);
    const head = b64(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
    const claim = b64(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600 }));
    const sig = createSign('RSA-SHA256').update(`${head}.${claim}`).sign(sa.private_key).toString('base64url');
    const r = await f('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${head}.${claim}.${sig}` }) });
    const j: any = await r.json(); if (!r.ok || !j.access_token) throw new Error('fcm_auth');
    cached = { token: j.access_token, exp: Date.now() + (j.expires_in ?? 3600) * 1000 };
    return cached.token;
  }
  return {
    async send(token, p) {
      try {
        const r = await f(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
          method: 'POST', headers: { authorization: 'Bearer ' + await access(), 'content-type': 'application/json' },
          body: JSON.stringify({ message: { token, notification: { title: p.title, body: p.body }, data: p.data, android: { priority: 'HIGH', notification: { channel_id: 'merhaba_notices', visibility: 'PRIVATE' } } } }),
        });
        if (r.ok) return 'ok';
        const e: any = await r.json().catch(() => null);
        return r.status === 404 || e?.error?.status === 'UNREGISTERED' || e?.error?.status === 'INVALID_ARGUMENT' ? 'invalid' : 'error';
      } catch { return 'error'; }
    },
  };
}
