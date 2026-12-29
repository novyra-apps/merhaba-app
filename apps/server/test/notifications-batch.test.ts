import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { setPushSender } from '../src/notify.js';
import type { GoogleVerifier } from '../src/google.js';

/**
 * The notification batch: the chat list says what kind of message came last, a push carries only the
 * type (the phone writes the Arabic text and honours its own switch), a burst of messages is one
 * notice, and a busy photo is one notice per window instead of one per like.
 */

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
const jpeg = () => Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(400, 7)]);

async function account(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const token = r.json().data.accessToken as string;
  const id = (await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any;
  return { token, id: id.id as string };
}
async function friends(a: string, b: string, ta: string, tb: string) {
  await app.inject({ method: 'POST', url: `/v1/friends/${b}`, headers: H(ta) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a}`, headers: H(tb) });
}
const notes = async (t: string, type: string) =>
  ((await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(t) })).json().data.items as any[]).filter((n) => n.type === type);

describe('chat list preview', () => {
  it('names the kind of the last message so the list is not blank for a photo or a gift', async () => {
    const a = await account('nb_a'); const b = await account('nb_b');
    await friends(a.id, b.id, a.token, b.token);
    const list = async () => ((await app.inject({ method: 'GET', url: '/v1/chats', headers: H(b.token) })).json().data.chats as any[])[0];

    await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text: 'مرحبا' } });
    expect((await list()).lastKind).toBe('text');

    await app.inject({
      method: 'POST', url: `/v1/chats/${b.id}/attachment`,
      headers: { ...H(a.token), 'content-type': 'application/octet-stream', 'x-caption': '' }, payload: jpeg(),
    });
    const photo = await list();
    expect(photo.lastKind).toBe('image');
    expect(photo.last).toBe('');

    await db.query("UPDATE users SET coins = 100 WHERE id=$1", [a.id]);
    expect((await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/gift`, headers: H(a.token), payload: { gift: '🌹' } })).statusCode).toBe(200);
    expect((await list()).lastKind).toBe('gift');
  });
});

describe('push carries the type only', () => {
  it('sends data.type and no text, so the phone decides', async () => {
    const sent: any[] = [];
    setPushSender({ send: async (t, p) => { sent.push({ t, p }); return 'ok'; } });
    try {
      const a = await account('nb_c'); const b = await account('nb_d');
      await app.inject({ method: 'PUT', url: '/v1/me/device', headers: H(b.token), payload: { token: 'fcm-token-nb-d-000000000000' } });
      await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
      expect(sent).toHaveLength(1);
      expect(sent[0].p).toEqual({ data: { type: 'friend_request' } });
    } finally { setPushSender(null); }
  });
});

describe('notice windows', () => {
  it('folds a burst of messages into one notice, and speaks again after two minutes', async () => {
    const a = await account('nb_e'); const b = await account('nb_f');
    await friends(a.id, b.id, a.token, b.token);
    const send = (text: string) => app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text } });
    await send('واحدة'); await send('تانية'); await send('تالتة');
    expect(await notes(b.token, 'message')).toHaveLength(1);

    await db.query("UPDATE notifications SET created_at = now() - interval '1 minute' WHERE notification_type='message'");
    await send('رابعة');
    expect(await notes(b.token, 'message')).toHaveLength(1);   // still inside the two minutes

    await db.query("UPDATE notifications SET created_at = now() - interval '3 minutes' WHERE notification_type='message'");
    await send('خامسة');
    expect(await notes(b.token, 'message')).toHaveLength(2);
  });

  it('gives one like notice per post per window, not one per like', async () => {
    const owner = await account('nb_g');
    const one = await account('nb_h'); const two = await account('nb_i');
    const post = (await app.inject({
      method: 'POST', url: '/v1/posts',
      headers: { ...H(owner.token), 'content-type': 'application/octet-stream', 'x-caption': encodeURIComponent('غروب') }, payload: jpeg(),
    })).json().data.id as string;
    const other = (await app.inject({
      method: 'POST', url: '/v1/posts',
      headers: { ...H(owner.token), 'content-type': 'application/octet-stream', 'x-caption': encodeURIComponent('بحر') }, payload: jpeg(),
    })).json().data.id as string;

    expect((await app.inject({ method: 'POST', url: `/v1/posts/${post}/like`, headers: H(one.token) })).statusCode).toBe(200);
    expect((await app.inject({ method: 'POST', url: `/v1/posts/${post}/like`, headers: H(two.token) })).statusCode).toBe(200);
    expect(await notes(owner.token, 'post_like')).toHaveLength(1);        // same post, same window

    expect((await app.inject({ method: 'POST', url: `/v1/posts/${other}/like`, headers: H(one.token) })).statusCode).toBe(200);
    expect(await notes(owner.token, 'post_like')).toHaveLength(2);        // a different post speaks for itself

    // And the like notice itself is in Arabic now.
    expect((await notes(owner.token, 'post_like'))[0].title).toBe('إعجاب جديد');
  });
});
