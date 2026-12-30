import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { createHash, randomBytes } from 'node:crypto';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
const SECRET = 'x'.repeat(40);
const DEV_SECRET = 'd'.repeat(24);
const MINT_KEY = randomBytes(24).toString('hex');
const sha = (v: string) => createHash('sha256').update(v).digest('hex');

let db: PGlite;
let app: any;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => {
  const m = /^tok:(\w+):(\w+)$/.exec(t);
  return m ? { sub: m[1], email: `${m[2]}@example.com`, emailVerified: true, name: m[2], picture: null } : null;
};
const mint = (headers: Record<string, string> = {}) => app.inject({ method: 'POST', url: '/v1/dev/code', headers });
const redeem = (code: string) => app.inject({ method: 'POST', url: '/v1/dev/token', payload: { code } });

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s: string) => db.exec(s), query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as any }, dir);
  const boot = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: SECRET } as any), { db: dbx, google });
  await boot.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:devuser:dev', age18: true } });
  await boot.close();
  const id = (await db.query("SELECT id FROM users WHERE provider_subject='devuser'")).rows[0] as any;
  app = buildApp(loadConfig({
    NODE_ENV: 'test', JWT_SECRET: SECRET, DEV_TOKEN_SECRET: DEV_SECRET, DEV_TEST_USER_ID: id.id, DEV_CODE_KEY_SHA256: sha(MINT_KEY),
  } as any), { db: dbx, google });
});

describe('test-client code minting', () => {
  it('refuses a caller with no key and one with the wrong key', async () => {
    expect((await mint()).statusCode).toBe(401);
    expect((await mint({ 'x-dev-key': 'not-the-key' })).statusCode).toBe(401);
    expect((await mint({ 'x-dev-secret': 'nope' })).statusCode).toBe(401);
    const rows = (await db.query("SELECT count(*)::int AS n FROM dev_login_codes WHERE used_at IS NULL")).rows[0] as any;
    expect(rows.n).toBe(0);
  });

  it('mints a six-digit code for the owner secret and for the mint key', async () => {
    const a = await mint({ 'x-dev-secret': DEV_SECRET });
    expect(a.statusCode).toBe(200);
    expect(a.json().data.code).toMatch(/^\d{6}$/);
    const b = await mint({ 'x-dev-key': MINT_KEY });
    expect(b.statusCode).toBe(200);
    expect(b.json().data.code).toMatch(/^\d{6}$/);
  });

  it('the minted code signs in once, and never twice', async () => {
    const code = (await mint({ 'x-dev-key': MINT_KEY })).json().data.code;
    const first = await redeem(code);
    expect(first.statusCode).toBe(200);
    expect(typeof first.json().data.accessToken).toBe('string');
    expect((await redeem(code)).statusCode).toBe(401);
  });

  it('minting a new code spends the old one, so only one way in is ever live', async () => {
    const oldCode = (await mint({ 'x-dev-key': MINT_KEY })).json().data.code;
    const newCode = (await mint({ 'x-dev-key': MINT_KEY })).json().data.code;
    const live = (await db.query("SELECT count(*)::int AS n FROM dev_login_codes WHERE used_at IS NULL")).rows[0] as any;
    expect(live.n).toBe(1);
    expect((await redeem(oldCode)).statusCode).toBe(401);
    expect((await redeem(newCode)).statusCode).toBe(200);
  });

  it('a code that was never minted is refused', async () => {
    expect((await redeem('000000')).statusCode).toBe(401);
  });
});
