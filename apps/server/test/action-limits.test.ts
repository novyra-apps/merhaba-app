import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { configureUserLimit } from '../src/ratelimit.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any), { db: dbx, google });
  // The broad per-minute limit stays high; the per-action caps ride the same switch.
  configureUserLimit(600);
});

async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const H = (t: string) => ({ authorization: `Bearer ${t}` });

describe('per-action limits', () => {
  it('stops one account at 40 friend requests an hour and says so', async () => {
    const me = await acct('lim_a');
    const others: string[] = [];
    for (let i = 0; i < 41; i++) others.push((await acct('lim_t' + i)).id);
    const codes: number[] = [];
    for (const id of others) codes.push((await app.inject({ method: 'POST', url: `/v1/friends/${id}`, headers: H(me.token) })).statusCode);
    expect(codes.slice(0, 40).every((c) => c === 200)).toBe(true);
    expect(codes[40]).toBe(429);
    const body = (await app.inject({ method: 'POST', url: `/v1/friends/${others[40]}`, headers: H(me.token) })).json();
    expect(body.error.code).toBe('rate_limited');
  });

  it('keeps the block ceiling separate from the friend-request one', async () => {
    const me = await acct('lim_b');
    const other = await acct('lim_c');
    const blocked = await app.inject({ method: 'POST', url: `/v1/blocks/${other.id}`, headers: H(me.token) });
    expect(blocked.statusCode).toBe(200);   // a fresh action is not spent by the previous test
  });
});
