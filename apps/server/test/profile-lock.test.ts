import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import type { GoogleVerifier } from '../src/google.js';

/** The birth date is identity: set once, then frozen. Country and language stay editable. */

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
  return r.json().data.accessToken as string;
}
const patch = (t: string, payload: any) => app.inject({ method: 'PATCH', url: '/v1/me', headers: H(t), payload });

describe('profile fields', () => {
  it('freezes the birth date after the first save but allows re-sending it', async () => {
    const t = await account('pl_a');
    expect((await patch(t, { displayName: 'سامر', birthDate: '1996-08-05', birthYear: 1996 })).statusCode).toBe(200);
    // The progressive onboarding saves each step and then the whole profile again.
    expect((await patch(t, { birthDate: '1996-08-05', birthYear: 1996 })).statusCode).toBe(200);
    const changed = await patch(t, { birthDate: '1990-01-01' });
    expect(changed.statusCode).toBe(400);
    expect(changed.json().error.code).toBe('birth_date_locked');
    expect((await patch(t, { birthYear: 1990 })).json().error.code).toBe('birth_date_locked');
  });

  it('freezes gender, country and language after the first save and still accepts the same values', async () => {
    const t = await account('pl_b');
    expect((await patch(t, { displayName: 'ليلى', birthDate: '1998-02-02', birthYear: 1998, gender: 'female', country: 'DE', language: 'de' })).statusCode).toBe(200);
    // The whole profile is saved again at the end of onboarding: the same values must pass.
    expect((await patch(t, { gender: 'female', country: 'DE', language: 'de' })).statusCode).toBe(200);
    expect((await patch(t, { gender: 'male' })).json().error.code).toBe('gender_locked');
    expect((await patch(t, { country: 'TR' })).json().error.code).toBe('country_locked');
    expect((await patch(t, { language: 'ar' })).json().error.code).toBe('language_locked');
    // The legacy profile form used to send these; the strict schema refused the whole save.
    const legacy = await patch(t, { countrySource: 'manual', languageSource: 'manual' });
    expect(legacy.statusCode).toBe(400);
    expect(legacy.json().error.code).toBe('invalid_request');
  });

  it('freezes the interests once they are saved', async () => {
    const t = await account('pl_c');
    const put = (interests: string[]) => app.inject({ method: 'PUT', url: '/v1/me/preferences', headers: H(t), payload: { interests } });
    expect((await put(['موسيقى', 'سفر', 'طبخ', 'قراءة', 'لغات'])).statusCode).toBe(200);
    expect((await put(['موسيقى', 'سفر', 'طبخ', 'قراءة', 'لغات'])).statusCode).toBe(200);
    const changed = await put(['موسيقى', 'أفلام', 'فن', 'تصوير', 'قهوة']);
    expect(changed.statusCode).toBe(400);
    expect(changed.json().error.code).toBe('interests_locked');
  });
});
