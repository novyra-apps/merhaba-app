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
const befriend = async (a: { token: string; id: string }, b: { token: string; id: string }) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};
const notes = async (t: string) => (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(t) })).json().data.items as any[];

describe('message notices', () => {
  it('notifies the recipient once per quiet window and never leaks the text', async () => {
    const a = await acct('mn_a'); const b = await acct('mn_b');
    await befriend(a, b);
    const send = (text: string) => app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text } });
    expect((await send('الرسالة الأولى')).statusCode).toBe(200);
    expect((await send('الرسالة الثانية')).statusCode).toBe(200);
    const got = (await notes(b.token)).filter((n) => n.type === 'message');
    expect(got.length).toBe(1);
    expect(JSON.stringify(got)).not.toContain('الرسالة الأولى');
    expect(got[0].message).toContain('رسالة');
    // The sender hears nothing about their own message.
    expect((await notes(a.token)).filter((n) => n.type === 'message').length).toBe(0);
  });

  it('notifies again after the two-minute quiet window has passed', async () => {
    const a = await acct('mn_c'); const b = await acct('mn_d');
    await befriend(a, b);
    await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'واحدة' } });
    await db.query("UPDATE notifications SET created_at = now() - interval '3 minutes' WHERE notification_type='message'");
    await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'تانية' } });
    const got = (await notes(b.token)).filter((n) => n.type === 'message');
    expect(got.length).toBe(2);
  });
});
