import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { releaseStaleHeldPosts, HOLD_HOURS } from '../src/reviewQueue.js';
import type { GoogleVerifier } from '../src/google.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite; let app: ReturnType<typeof buildApp>;
const dbx = { query: (s: string, p?: unknown[]) => db.query(s, p as any[]) as Promise<{ rows: any[] }> };
const google: GoogleVerifier = async (t) => { const m = /^tok:(\w+)$/.exec(t); return m ? { sub: m[1], email: `${m[1]}@example.com`, emailVerified: true, name: m[1], picture: null } : null; };

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
  // Production settings, so a new account's post is held the way it is on the live server.
  app = buildApp(loadConfig({ NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40), REVIEW_NEW_ACCOUNTS: 'true' } as any), { db: dbx, google });
});

const H = (t: string) => ({ authorization: `Bearer ${t}` });
const JPEG = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(200, 7)]);

async function acct(sub: string) {
  const r = await app.inject({ method: 'POST', url: '/v1/auth/google', payload: { idToken: `tok:${sub}`, age18: true } });
  const id = ((await db.query('SELECT id FROM users WHERE provider_subject=$1', [sub])).rows[0] as any).id as string;
  return { token: r.json().data.accessToken as string, id };
}
const post = (t: string, caption = 'x') =>
  app.inject({ method: 'POST', url: '/v1/posts', headers: { ...H(t), 'content-type': 'application/octet-stream', 'x-caption': caption }, payload: JPEG });

describe('a new account is reviewed, and the queue lets go', () => {
  it('holds the post, shows it to its author, and publishes it when the hold runs out', async () => {
    const author = await acct('rq_author'); const other = await acct('rq_other');

    const created = (await post(author.token)).json().data;
    expect(created.pendingReview).toBe(true);
    expect(created.publishesAt).toBeTruthy();

    // Nobody else sees it, and the author can see why.
    const otherFeed = (await app.inject({ method: 'GET', url: '/v1/posts', headers: H(other.token) })).json().data.posts as any[];
    expect(otherFeed.some((p) => p.id === created.id)).toBe(false);
    const mine = (await app.inject({ method: 'GET', url: '/v1/posts/mine/pending', headers: H(author.token) })).json().data.posts as any[];
    expect(mine.map((p) => p.id)).toContain(created.id);
    expect(mine[0].reason).toBe('new_account');
    expect(mine[0].publishesAt).toBeTruthy();

    // Before the hold runs out the sweep leaves it alone.
    expect(await releaseStaleHeldPosts(dbx)).toBe(0);
    const stillHeld = (await app.inject({ method: 'GET', url: '/v1/posts/mine/pending', headers: H(author.token) })).json().data.posts as any[];
    expect(stillHeld.map((p) => p.id)).toContain(created.id);

    // Move the hold into the past: the sweep publishes it, and says so in the audit trail.
    await db.query("UPDATE posts SET held_until = now() - interval '1 minute' WHERE id=$1", [created.id]);
    expect(await releaseStaleHeldPosts(dbx)).toBe(1);
    const otherFeed2 = (await app.inject({ method: 'GET', url: '/v1/posts', headers: H(other.token) })).json().data.posts as any[];
    expect(otherFeed2.some((p) => p.id === created.id)).toBe(true);
    const mine2 = (await app.inject({ method: 'GET', url: '/v1/posts/mine/pending', headers: H(author.token) })).json().data.posts as any[];
    expect(mine2.map((p) => p.id)).not.toContain(created.id);
    const audit = (await db.query("SELECT count(*)::int n FROM audit_logs WHERE action='post_released_auto' AND target_id=$1", [created.id])).rows[0] as any;
    expect(audit.n).toBe(1);
  });

  it('never releases a post a moderator hid by hand', async () => {
    const author = await acct('rq_manual');
    const id = (await post(author.token, 'منشور')).json().data.id as string;
    await db.query("UPDATE posts SET hold_reason='manual', held_until=now() - interval '1 minute' WHERE id=$1", [id]);
    await releaseStaleHeldPosts(dbx);
    const row = (await db.query('SELECT hidden FROM posts WHERE id=$1', [id])).rows[0] as any;
    expect(row.hidden).toBe(true);
  });

  it('publishes freely once the account has a record', async () => {
    const author = await acct('rq_old');
    await db.query("UPDATE users SET created_at = now() - interval '30 days' WHERE id=$1", [author.id]);
    for (let i = 0; i < 3; i++) {
      await db.query(
        `INSERT INTO posts (user_id, caption, image, image_mime, hidden) VALUES ($1,'x',$2,'image/jpeg',false)`,
        [author.id, JPEG],
      );
    }
    const created = (await post(author.token, 'بعد التلاتة')).json().data;
    expect(created.pendingReview).toBeUndefined();
  });

  it('holds for six hours', () => {
    expect(HOLD_HOURS).toBe(6);
  });
});
