import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { GIFT_PRICES } from '../src/routes/coins.js';
import type { GoogleVerifier } from '../src/google.js';

/** Photos, short videos and gifts inside a friend-to-friend conversation. */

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
const jpeg = () => Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(600, 7)]);
const mp4 = () => Buffer.concat([Buffer.from([0, 0, 0, 0x18]), Buffer.from('ftypisom', 'latin1'), Buffer.alloc(600, 1)]);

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

describe('media and gifts in a conversation', () => {
  it('takes a photo, serves it by a signed link, and shows it in the thread', async () => {
    const a = await account('med_a'); const b = await account('med_b');
    await friends(a.id, b.id, a.token, b.token);
    const bytes = jpeg();
    const up = await app.inject({
      method: 'POST', url: `/v1/chats/${b.id}/attachment`, headers: { ...H(a.token), 'content-type': 'application/octet-stream', 'x-caption': encodeURIComponent('شوف هاد') }, payload: bytes,
    });
    expect(up.statusCode).toBe(200);
    expect(up.json().data.kind).toBe('image');

    const thread = await app.inject({ method: 'GET', url: `/v1/chats/${a.id}/messages`, headers: H(b.token) });
    const m = thread.json().data.messages[0];
    expect(m.kind).toBe('image');
    expect(m.text).toBe('شوف هاد');
    expect(m.mediaSize).toBe(bytes.length);
    expect(m.mediaMime).toBe('image/jpeg');
    expect(m.mediaUrl).toContain('/v1/chats/media/');

    // The app loads it like an image: no bearer token, signature in the URL.
    const got = await app.inject({ method: 'GET', url: m.mediaUrl });
    expect(got.statusCode).toBe(200);
    expect(got.headers['content-type']).toContain('image/jpeg');
    expect(got.rawPayload.length).toBe(bytes.length);

    // A tampered signature and no credentials at all are both refused.
    expect((await app.inject({ method: 'GET', url: m.mediaUrl.replace(/sig=[0-9a-f]+/, 'sig=' + 'a'.repeat(40)) })).statusCode).toBe(403);
    expect((await app.inject({ method: 'GET', url: `/v1/chats/media/${m.id}` })).statusCode).toBe(401);
  });

  it('takes a short video and refuses bytes that are neither image nor video', async () => {
    const a = await account('med_c'); const b = await account('med_d');
    await friends(a.id, b.id, a.token, b.token);
    const up = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/attachment`, headers: { ...H(a.token), 'content-type': 'application/octet-stream' }, payload: mp4() });
    expect(up.statusCode).toBe(200);
    expect(up.json().data.kind).toBe('video');
    const bad = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/attachment`, headers: { ...H(a.token), 'content-type': 'application/octet-stream' }, payload: Buffer.from('not a picture at all') });
    expect(bad.statusCode).toBe(400);
    expect(bad.json().error.code).toBe('unsupported_media');
  });

  it('sends a gift in the conversation and takes its price off the balance', async () => {
    const a = await account('med_e'); const b = await account('med_f');
    await friends(a.id, b.id, a.token, b.token);
    const price = GIFT_PRICES['🌹'];
    const sent = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/gift`, headers: H(a.token), payload: { gift: '🌹' } });
    expect(sent.statusCode).toBe(200);
    expect(sent.json().data.coins).toBe(50 - price);
    expect(sent.json().data.price).toBe(price);

    const thread = await app.inject({ method: 'GET', url: `/v1/chats/${a.id}/messages`, headers: H(b.token) });
    const m = thread.json().data.messages[0];
    expect(m.kind).toBe('gift');
    expect(m.gift).toBe('🌹');
    expect(m.mine).toBe(false);

    const ledger = (await db.query("SELECT delta FROM coin_ledger WHERE reason='gift' AND user_id=$1", [a.id])).rows as any[];
    expect(ledger.length).toBe(1);
    expect(ledger[0].delta).toBe(-price);
  });

  it('refuses a gift to somebody who is not a friend, and an unknown gift', async () => {
    const a = await account('med_g'); const b = await account('med_h');
    const notFriend = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/gift`, headers: H(a.token), payload: { gift: '🌹' } });
    expect(notFriend.statusCode).toBe(403);
    await friends(a.id, b.id, a.token, b.token);
    const unknown = await app.inject({ method: 'POST', url: `/v1/chats/${b.id}/gift`, headers: H(a.token), payload: { gift: '💎' } });
    expect(unknown.statusCode).toBe(400);
    expect(unknown.json().error.code).toBe('unknown_gift');
  });
});
