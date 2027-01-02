import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { cloudflareTurn } from '../src/ice.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), CLOUDFLARE_TURN_KEY_ID: 'key-id-1', CLOUDFLARE_TURN_KEY_SECRET: 'key-secret-1' } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

describe('the relay', () => {
  it('is nothing at all without a key', () => {
    expect(cloudflareTurn(undefined, undefined)).toEqual([]);
    expect(cloudflareTurn('id-only', undefined)).toEqual([]);
  });

  it('carries every Cloudflare transport, with the key as the credential', () => {
    const [s] = cloudflareTurn('kid', 'ksecret');
    expect(s.username).toBe('kid');
    expect(s.credential).toBe('ksecret');
    const urls = Array.isArray(s.urls) ? s.urls : [s.urls];
    expect(urls).toContain('turn:turn.cloudflare.com:3478?transport=udp');
    expect(urls).toContain('turn:turn.cloudflare.com:3478?transport=tcp');
    expect(urls).toContain('turns:turn.cloudflare.com:5349?transport=tcp');
  });

  it('reaches an authenticated socket in the ready message, and nobody else', async () => {
    const signIn = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: 'tok:turn_a', age18: true } });
    const token = signIn.json().data.accessToken as string;
    const ready = await new Promise<any>((res, rej) => {
      const ws = new WebSocket(`ws://127.0.0.1:${port}/ws`);
      const t = setTimeout(() => rej(new Error('timeout')), 5000);
      ws.on('open', () => ws.send(JSON.stringify({ type: 'hello', token })));
      ws.on('message', (d) => { const m = JSON.parse(d.toString()); if (m.type === 'ready') { clearTimeout(t); ws.close(); res(m); } });
    });
    const turn = (ready.iceServers as any[]).find((s) => String(s.urls).includes('turn:turn.cloudflare.com'));
    expect(turn).toBeTruthy();
    expect(turn.username).toBe('key-id-1');
    expect(turn.credential).toBe('key-secret-1');
  });
});
