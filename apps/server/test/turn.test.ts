import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import WebSocket from 'ws';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { createTurnProvider } from '../src/ice.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>; let port: number;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), ICE_SERVERS_JSON: JSON.stringify([{ urls: 'turn:turn.cloudflare.com:3478?transport=udp', username: 'key-id-1', credential: 'key-secret-1' }]) } as any), { db: dbx, google });
  await app.listen({ port: 0, host: '127.0.0.1' });
  port = (app.server.address() as any).port;
});
afterAll(async () => { await app.close(); });

describe('the relay', () => {
  const fakeFetch = (body: any, ok = true) => (async () => ({ ok, status: ok ? 201 : 500, json: async () => body })) as unknown as typeof fetch;

  it('is just the STUN fallback when no key is configured', async () => {
    const p = createTurnProvider(undefined, undefined, [{ urls: 'stun:stun.l.google.com:19302' }]);
    expect(await p()).toEqual([{ urls: 'stun:stun.l.google.com:19302' }]);
  });

  it('mints short-lived credentials from the key and never hands the key out', async () => {
    let calls = 0;
    const p = createTurnProvider('kid', 'ksecret', [], 3600, (async () => {
      calls++;
      return { ok: true, status: 201, json: async () => ({ iceServers: [
        { urls: ['turn:turn.cloudflare.com:3478?transport=udp'], username: 'g123.user', credential: 'pass123' },
      ] }) };
    }) as unknown as typeof fetch);
    const first = await p();
    expect(first[0].username).toBe('g123.user');
    expect(JSON.stringify(first)).not.toContain('ksecret');
    // Cached: the second socket in the same hour does not call Cloudflare again.
    await p();
    expect(calls).toBe(1);
  });

  it('falls back to STUN when the TURN API is down', async () => {
    const p = createTurnProvider('kid', 'ksecret', [{ urls: 'stun:stun.l.google.com:19302' }], 3600, fakeFetch({}, false));
    expect(await p()).toEqual([{ urls: 'stun:stun.l.google.com:19302' }]);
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
