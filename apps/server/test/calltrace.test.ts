import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
});
afterAll(async () => { await app.close(); });

const H = (t: string) => ({ authorization: `Bearer ${t}` });
async function account(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token, id };
}
async function ring(a: { token: string; id: string }, b: { token: string; id: string }) {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
  const r = await app.inject({ method: 'POST', url: '/v1/calls/invite', headers: H(a.token), payload: { toId: b.id } });
  return r.json().data;
}

describe('a ring records whether it reached the phone', () => {
  it('a fresh ring has no trace yet: nothing has reported it', async () => {
    const a = await account('tr_a'); const b = await account('tr_b');
    const call = await ring(a, b);
    const got = await app.inject({ method: 'GET', url: `/v1/calls/${call.id}`, headers: H(a.token) });
    expect(got.json().data.firstSeenAt).toBeNull();
    expect(got.json().data.pushBlockedAt).toBeNull();
    expect(got.json().data.pushBlockedReason).toBeNull();
  });

  it('seen is recorded, and the caller reads it back', async () => {
    const a = await account('tr_c'); const b = await account('tr_d');
    const call = await ring(a, b);
    const seen = await app.inject({ method: 'POST', url: `/v1/calls/${call.id}/seen`, headers: H(b.token), payload: {} });
    expect(seen.statusCode).toBe(200);
    const got = await app.inject({ method: 'GET', url: `/v1/calls/${call.id}`, headers: H(a.token) });
    expect(got.json().data.firstSeenAt).toBeTruthy();
    expect(got.json().data.pushBlockedReason).toBeNull();
  });

  it('blocked records the reason the phone gave, and the first report wins', async () => {
    const a = await account('tr_e'); const b = await account('tr_f');
    const call = await ring(a, b);
    const first = await app.inject({ method: 'POST', url: `/v1/calls/${call.id}/blocked`, headers: H(b.token), payload: { reason: 'no_permission' } });
    expect(first.statusCode).toBe(200);
    const second = await app.inject({ method: 'POST', url: `/v1/calls/${call.id}/blocked`, headers: H(b.token), payload: { reason: 'channel_off' } });
    expect(second.statusCode).toBe(200);
    const got = await app.inject({ method: 'GET', url: `/v1/calls/${call.id}`, headers: H(a.token) });
    expect(got.json().data.pushBlockedReason).toBe('no_permission');
    expect(got.json().data.firstSeenAt).toBeTruthy();
  });

  it('refuses a reason outside the known set, and a caller who is not the callee', async () => {
    const a = await account('tr_g'); const b = await account('tr_h');
    const call = await ring(a, b);
    const bad = await app.inject({ method: 'POST', url: `/v1/calls/${call.id}/blocked`, headers: H(b.token), payload: { reason: 'because' } });
    expect(bad.statusCode).toBe(400);
    // The caller cannot claim the callee's phone saw or refused anything.
    const wrongSide = await app.inject({ method: 'POST', url: `/v1/calls/${call.id}/seen`, headers: H(a.token), payload: {} });
    expect(wrongSide.statusCode).toBe(404);
  });
});
