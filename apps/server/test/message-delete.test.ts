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

const H = (t: string) => ({ authorization: `Bearer ${t}` });
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(200, 7)]);

async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const befriend = async (a: any, b: any) => {
  await app.inject({ method: 'POST', url: `/v1/friends/${b.id}`, headers: H(a.token) });
  await app.inject({ method: 'POST', url: `/v1/friends/${a.id}/accept`, headers: H(b.token) });
};
const say = (a: any, b: any, text: string) =>
  app.inject({ method: 'POST', url: `/v1/chats/${b.id}/messages`, headers: H(a.token), payload: { text } });
const sendPhoto = (a: any, b: any, caption = '') =>
  app.inject({ method: 'POST', url: `/v1/chats/${b.id}/attachment`, headers: { ...H(a.token), 'content-type': 'application/octet-stream', 'x-caption': encodeURIComponent(caption) }, payload: JPEG });
const thread = async (me: any, other: any) =>
  (await app.inject({ method: 'GET', url: `/v1/chats/${other.id}/messages`, headers: H(me.token) })).json().data.messages as any[];
const mediaOf = async (me: any, other: any) =>
  (await app.inject({ method: 'GET', url: `/v1/chats/${other.id}/media`, headers: H(me.token) })).json().data.media as any[];
const del = (me: any, other: any, mid: number, scope: 'all' | 'me') =>
  app.inject({ method: 'DELETE', url: `/v1/chats/${other.id}/messages/${mid}?scope=${scope}`, headers: H(me.token) });

describe('deleting a message', () => {
  it('takes it away from both sides, text and media alike, and leaves a tombstone', async () => {
    const a = await acct('del_a'); const b = await acct('del_b'); await befriend(a, b);
    const photo = (await sendPhoto(a, b, 'look')).json().data.id as number;
    expect((await mediaOf(b, a)).length).toBe(1);

    // The recipient cannot take it back for the sender.
    expect((await del(b, a, photo, 'all')).statusCode).toBe(403);

    const r = await del(a, b, photo, 'all');
    expect(r.statusCode).toBe(200);
    expect(r.json().data.deletedForBoth).toBe(true);

    for (const [me, other] of [[a, b], [b, a]] as const) {
      const line = (await thread(me, other)).find((m) => m.id === photo);
      expect(line.kind).toBe('deleted');
      expect(line.text).toBe('');
      expect(line.mediaUrl).toBeNull();
      expect(line.mediaSize).toBeNull();
    }
    // The bytes are gone, not just hidden: nothing left to fetch and nothing left to list.
    expect(await mediaOf(b, a)).toHaveLength(0);
    const row = (await db.query('SELECT media, media_size, text, deleted_at FROM chat_messages WHERE id=$1', [photo])).rows[0] as any;
    expect(row.media).toBeNull();
    expect(row.media_size).toBeNull();
    expect(row.text).toBe('');
    expect(row.deleted_at).not.toBeNull();
  });

  it('hides it on my side only, and the other person keeps it whole', async () => {
    const a = await acct('del2_a'); const b = await acct('del2_b'); await befriend(a, b);
    const text = (await say(a, b, 'بنتكلم بكرا')).json().data.id as number;
    const photo = (await sendPhoto(a, b)).json().data.id as number;

    expect((await del(b, a, text, 'me')).statusCode).toBe(200);
    expect((await thread(b, a)).some((m) => m.id === text)).toBe(false);
    expect((await thread(a, b)).some((m) => m.id === text)).toBe(true);

    // The recipient hides the photo from their own view; the sender's media list is untouched.
    expect((await del(b, a, photo, 'me')).statusCode).toBe(200);
    expect(await mediaOf(b, a)).toHaveLength(0);
    expect(await mediaOf(a, b)).toHaveLength(1);
    expect((await db.query('SELECT media_size FROM chat_messages WHERE id=$1', [photo])).rows[0]).toBeTruthy();
  });

  it('refuses delete-for-everyone once the window has passed', async () => {
    const a = await acct('del3_a'); const b = await acct('del3_b'); await befriend(a, b);
    const id = (await say(a, b, 'قديم')).json().data.id as number;
    await db.query("UPDATE chat_messages SET created_at = now() - interval '20 minutes' WHERE id=$1", [id]);
    const r = await del(a, b, id, 'all');
    expect(r.statusCode).toBe(403);
    expect((await thread(b, a)).find((m) => m.id === id).text).toBe('قديم');
  });
});
