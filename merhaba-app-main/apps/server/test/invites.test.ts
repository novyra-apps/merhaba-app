import { describe, it, expect, beforeAll } from 'vitest';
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
async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const H = (t: string) => ({ authorization: `Bearer ${t}` });
const makeInvite = async (a: { token: string }) => (await app.inject({ method: 'POST', url: '/v1/invites', headers: H(a.token) })).json().data as { code: string; url: string; text: string };

describe('invites', () => {
  it('gives a code, a share link and share text, and reuses the open code', async () => {
    const a = await acct('inv_a');
    const first = await makeInvite(a);
    expect(first.code).toMatch(/^[A-Z2-9]{8}$/);
    expect(first.url).toContain('/invite/' + first.code);
    expect(first.text).toContain(first.code);
    const again = await makeInvite(a);
    expect(again.code).toBe(first.code);
  });

  it('claiming a code makes the two friends, in both directions', async () => {
    const a = await acct('inv_b'); const b = await acct('inv_c');
    const { code } = await makeInvite(a);
    const claimed = await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(b.token), payload: { code: code.toLowerCase() } });
    expect(claimed.statusCode).toBe(200);
    expect(claimed.json().data.alreadyFriends).toBe(false);
    expect(claimed.json().data.friend).toBeTruthy();
    // Both sides see each other as friends.
    const bFriends = (await app.inject({ method: 'GET', url: '/v1/friends', headers: H(b.token) })).json().data.friends as any[];
    const aFriends = (await app.inject({ method: 'GET', url: '/v1/friends', headers: H(a.token) })).json().data.friends as any[];
    expect(bFriends.some((f) => f.id === a.id)).toBe(true);
    expect(aFriends.some((f) => f.id === b.id)).toBe(true);
    // The inviter is told, and can now message the new friend.
    const notes = (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(a.token) })).json().data.items as any[];
    expect(notes.some((n) => n.type === 'invite_claimed')).toBe(true);
    const msg = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'أهلاً' } });
    expect(msg.statusCode).toBe(200);
  });

  it('refuses a bad code, my own code, and a second claim is harmless', async () => {
    const a = await acct('inv_d'); const b = await acct('inv_e');
    const { code } = await makeInvite(a);
    expect((await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(b.token), payload: { code: 'ZZZZZZZZ' } })).statusCode).toBe(404);
    expect((await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(a.token), payload: { code } })).statusCode).toBe(400);
    await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(b.token), payload: { code } });
    const second = await app.inject({ method: 'POST', url: '/v1/invites/claim', headers: H(b.token), payload: { code } });
    expect(second.statusCode).toBe(200);
    expect(second.json().data.alreadyFriends).toBe(true);
  });

  it('serves a public invite page and 404s an unknown link', async () => {
    const a = await acct('inv_f');
    const { code } = await makeInvite(a);
    const page = await app.inject({ method: 'GET', url: `/invite/${code}` });
    expect(page.statusCode).toBe(200);
    expect(page.headers['content-type']).toContain('text/html');
    expect(page.body).toContain(code);
    expect((await app.inject({ method: 'GET', url: '/invite/NOSUCHCD' })).statusCode).toBe(404);
  });
});
