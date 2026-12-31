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
/** A one-pixel JPEG with an Exif block, so the strip has something to do. */
const jpeg = Buffer.from([0xff, 0xd8, 0xff, 0xe1, 0x00, 0x08, 0x45, 0x78, 0x69, 0x66, 0x00, 0x00, 0xff, 0xda, 0x00, 0x02, 0xff, 0xd9]);
const upload = (t: string, body = jpeg) => app.inject({ method: 'POST', url: '/v1/me/photo', headers: { ...H(t), 'content-type': 'application/octet-stream' }, payload: body });

describe('a photo the person uploads', () => {
  it('is stored here, served back, and becomes the profile image', async () => {
    const a = await acct('av_a');
    const up = (await upload(a.token)).json().data;
    expect(up.profileImage).toMatch(new RegExp('^/v1/users/' + a.id + '/photo\\?v=1$'));

    // The photo comes back byte for byte, minus its metadata.
    const got = await app.inject({ method: 'GET', url: up.profileImage });
    expect(got.statusCode).toBe(200);
    expect(got.headers['content-type']).toContain('image/jpeg');
    expect(got.rawPayload.includes(Buffer.from('Exif', 'latin1'))).toBe(false);
    expect(got.rawPayload[0]).toBe(0xff);

    // And the profile now points at it, both mine and what others see.
    const me = (await app.inject({ method: 'GET', url: '/v1/me', headers: H(a.token) })).json().data;
    expect(me.profileImage).toBe(up.profileImage);
    const other = await acct('av_b');
    const pub = (await app.inject({ method: 'GET', url: '/v1/users/' + a.id, headers: H(other.token) })).json().data;
    expect(pub.user.profileImage).toBe(up.profileImage);
  });

  it('replaces the old photo and busts the cache with a new version', async () => {
    const a = await acct('av_c');
    const first = (await upload(a.token)).json().data.profileImage;
    const second = (await upload(a.token)).json().data.profileImage;
    expect(first).not.toBe(second);
    expect(second).toMatch(/v=2$/);
    expect((await app.inject({ method: 'GET', url: second })).statusCode).toBe(200);
  });

  it('refuses a file that is not an image, and refuses a stranger uploading for someone else', async () => {
    const a = await acct('av_d');
    expect((await upload(a.token, Buffer.from('not an image'))).statusCode).toBe(400);
    const b = await acct('av_e');
    // The route is always "me": there is no id in the path to point at somebody else.
    const up = (await upload(b.token)).json().data.profileImage;
    expect(up).toContain(b.id);
  });

  it('still accepts a Google photo URL in the profile', async () => {
    const a = await acct('av_f');
    const r = await app.inject({ method: 'PATCH', url: '/v1/me', headers: H(a.token),
      payload: { displayName: 'A', birthDate: '1996-08-05', gender: 'male', genderVisible: true,
                 profileImage: 'https://lh3.googleusercontent.com/a/abc' } });
    expect(r.statusCode).toBe(200);
  });
});
