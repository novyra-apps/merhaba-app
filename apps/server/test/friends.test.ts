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
const req = (t: string, id: string) => app.inject({ method: 'POST', url: `/v1/friends/${id}`, headers: H(t) });
const accept = (t: string, id: string) => app.inject({ method: 'POST', url: `/v1/friends/${id}/accept`, headers: H(t) });
const del = (t: string, id: string) => app.inject({ method: 'DELETE', url: `/v1/friends/${id}`, headers: H(t) });
const list = async (t: string) => (await app.inject({ method: 'GET', url: '/v1/friends', headers: H(t) })).json().data;
const unread = async (t: string) => (await app.inject({ method: 'GET', url: '/v1/me/notifications', headers: H(t) })).json().data;

describe('friends', () => {
  it('request notifies the addressee, accept notifies the requester, and both lists reflect each step', async () => {
    const a = await acct('fr_a'), b = await acct('fr_b');
    expect((await req(a.token, b.id)).json().data).toEqual({ status: 'requested' });
    let lb = await list(b.token);
    expect(lb.incoming.map((x: any) => x.id)).toEqual([a.id]);
    expect(lb.friends).toHaveLength(0);
    expect((await list(a.token)).outgoing.map((x: any) => x.id)).toEqual([b.id]);
    let nb = await unread(b.token);
    expect(nb.items[0].type).toBe('friend_request');
    expect((await accept(b.token, a.id)).json().data).toEqual({ status: 'accepted' });
    expect((await list(a.token)).friends.map((x: any) => x.id)).toEqual([b.id]);
    expect((await list(b.token)).friends.map((x: any) => x.id)).toEqual([a.id]);
    const na = await unread(a.token);
    expect(na.items.some((x: any) => x.type === 'friend_accepted')).toBe(true);
  });
  it('a request in the reverse direction accepts the pending one (mutual interest)', async () => {
    const a = await acct('fr_c'), b = await acct('fr_d');
    await req(a.token, b.id);
    expect((await req(b.token, a.id)).json().data).toEqual({ status: 'accepted' });
    expect((await list(a.token)).friends.map((x: any) => x.id)).toEqual([b.id]);
  });
  it('repeating my own request is idempotent and friends stay friends', async () => {
    const a = await acct('fr_e'), b = await acct('fr_f');
    await req(a.token, b.id);
    expect((await req(a.token, b.id)).json().data).toEqual({ status: 'requested' });
    expect(((await db.query('SELECT count(*)::int n FROM friendships')).rows[0] as any).n).toBeGreaterThan(0);
    await accept(b.token, a.id);
    expect((await req(a.token, b.id)).json().data).toEqual({ status: 'friends' });
  });
  it('delete declines an incoming request, cancels an outgoing one, and unfriends', async () => {
    const a = await acct('fr_g'), b = await acct('fr_h');
    await req(a.token, b.id);
    await del(b.token, a.id);   // decline
    expect((await list(b.token)).incoming).toHaveLength(0);
    await req(a.token, b.id);
    await del(a.token, b.id);   // cancel
    expect((await list(a.token)).outgoing).toHaveLength(0);
    await req(a.token, b.id);
    await accept(b.token, a.id);
    await del(a.token, b.id);   // unfriend
    expect((await list(a.token)).friends).toHaveLength(0);
    expect((await list(b.token)).friends).toHaveLength(0);
  });
  it('accept without a pending request 404s, and self/unknown/bad ids 400/404', async () => {
    const a = await acct('fr_i'), b = await acct('fr_j');
    expect((await accept(a.token, b.id)).statusCode).toBe(404);
    expect((await req(a.token, a.id)).statusCode).toBe(400);
    expect((await req(a.token, 'not-a-uuid')).statusCode).toBe(400);
    expect((await req(a.token, '00000000-0000-0000-0000-000000000000')).statusCode).toBe(404);
    expect((await app.inject({ method: 'GET', url: '/v1/friends' })).statusCode).toBe(401);
  });
  it('a block in either direction forbids requests, and blocking unfriends and drops pending requests', async () => {
    const a = await acct('fr_k'), b = await acct('fr_l');
    await req(a.token, b.id);
    await app.inject({ method: 'POST', url: `/v1/blocks/${a.id}`, headers: H(b.token) });
    expect((await list(a.token)).outgoing).toHaveLength(0);
    expect((await req(a.token, b.id)).statusCode).toBe(403);
    await app.inject({ method: 'DELETE', url: `/v1/blocks/${a.id}`, headers: H(b.token) });
    await req(a.token, b.id);
    await accept(b.token, a.id);
    await app.inject({ method: 'POST', url: `/v1/blocks/${b.id}`, headers: H(a.token) });
    expect((await list(a.token)).friends).toHaveLength(0);
    expect((await req(b.token, a.id)).statusCode).toBe(403);
  });
  it('friend lists expose only the public profile shape', async () => {
    const a = await acct('fr_m'), b = await acct('fr_n');
    await req(a.token, b.id);
    const lb = await list(b.token);
    const p = lb.incoming[0];
    expect(Object.keys(p).sort()).toEqual(['age', 'bio', 'country', 'displayName', 'gender', 'id', 'language', 'profileImage']);
  });
});
