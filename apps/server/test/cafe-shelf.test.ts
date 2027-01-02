import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

/** The cafe is a shelf of strangers: nobody the user already knows gets a second introduction. */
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
const shelf = async (who: { token: string }) => (await app.inject({ method: 'GET', url: '/v1/cafe', headers: H(who.token) })).json().data.people.map((p: any) => p.id) as string[];

describe('the cafe shelf leaves out everyone the user already knows', () => {
  it('drops a friend, a pending request, a coffee partner, and a coffee still waiting', async () => {
    const me = await account('shelf_me');
    const friend = await account('shelf_friend');
    const waiting = await account('shelf_waiting');
    const coffeePartner = await account('shelf_coffee');
    const coffeeSent = await account('shelf_sent');
    const stranger = await account('shelf_stranger');

    await app.inject({ method: 'POST', url: `/v1/friends/${friend.id}`, headers: H(me.token) });
    await app.inject({ method: 'POST', url: `/v1/friends/${me.id}/accept`, headers: H(friend.token) });
    await app.inject({ method: 'POST', url: `/v1/friends/${waiting.id}`, headers: H(me.token) });
    // An accepted coffee: they talk, but no friendship row exists.
    const c = await app.inject({ method: 'POST', url: `/v1/coffee/${coffeePartner.id}`, headers: H(me.token), payload: {} });
    await app.inject({ method: 'POST', url: `/v1/coffee/${c.json().data.id}/accept`, headers: H(coffeePartner.token), payload: {} });
    // A coffee I sent that is still waiting.
    await app.inject({ method: 'POST', url: `/v1/coffee/${coffeeSent.id}`, headers: H(me.token), payload: {} });

    const ids = await shelf(me);
    expect(ids).not.toContain(friend.id);
    expect(ids).not.toContain(waiting.id);
    expect(ids).not.toContain(coffeePartner.id);
    expect(ids).not.toContain(coffeeSent.id);
    expect(ids).toContain(stranger.id);
  });

  it('a coffee offered to me is not on my shelf either', async () => {
    const me = await account('shelf_me2');
    const from = await account('shelf_from');
    await app.inject({ method: 'POST', url: `/v1/coffee/${me.id}`, headers: H(from.token), payload: {} });
    expect(await shelf(me)).not.toContain(from.id);
  });
});
