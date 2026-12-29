import { describe, it, expect, beforeAll } from 'vitest';
import { PGlite } from '@electric-sql/pglite';
import { fileURLToPath } from 'node:url';
import { migrate } from '../src/migrate.js';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';

const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
let db: PGlite;
const q = (s: string, p?: unknown[]) => db.query(s, p as any[]);
async function user(name: string) {
  const r = await q("INSERT INTO users (auth_provider, provider_subject, display_name) VALUES ('google', gen_random_uuid()::text, $1) RETURNING id", [name]);
  return (r.rows[0] as any).id as string;
}

beforeAll(async () => {
  db = new PGlite();
  await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
});

describe('migrations', () => {
  it('apply once and are idempotent', async () => {
    const again = await migrate({ exec: (s) => db.exec(s), query: (s, p) => db.query(s, p as any[]) as any }, dir);
    expect(again).toEqual([]);
  });
  it('seeds the five admin roles', async () => {
    const r = await q('SELECT name FROM admin_roles ORDER BY id');
    expect(r.rows.map((x: any) => x.name)).toEqual(['super_admin', 'admin', 'moderator', 'support', 'analytics_viewer']);
  });
});

describe('database-level safety rules', () => {
  it('rejects a second open session for the same user', async () => {
    const a = await user('a'), b = await user('b'), c = await user('c');
    await q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2)", [a, b]);
    await expect(q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2)", [c, a])).rejects.toThrow();
    await expect(q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2)", [b, c])).rejects.toThrow();
  });
  it('allows a new session after the old one ended', async () => {
    const a = await user('a2'), b = await user('b2');
    const s = await q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2) RETURNING id", [a, b]);
    await q("UPDATE sessions SET status='ended', ended_at=now() WHERE id=$1", [(s.rows[0] as any).id]);
    await q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$2)", [a, b]);
  });
  it('rejects a session with oneself, a self-block, and a self-report', async () => {
    const a = await user('self');
    await expect(q("INSERT INTO sessions (participant_one_id, participant_two_id) VALUES ($1,$1)", [a])).rejects.toThrow();
    await expect(q("INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$1)", [a])).rejects.toThrow();
    await expect(q("INSERT INTO reports (reference, reporter_id, reported_user_id, category) VALUES ('R-1',$1,$1,'spam')", [a])).rejects.toThrow();
  });
  it('rejects duplicate blocks and duplicate open reports', async () => {
    const a = await user('d1'), b = await user('d2');
    await q("INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2)", [a, b]);
    await expect(q("INSERT INTO blocks (blocker_id, blocked_user_id) VALUES ($1,$2)", [a, b])).rejects.toThrow();
    const s = await q("INSERT INTO sessions (participant_one_id, participant_two_id, status) VALUES ($1,$2,'ended') RETURNING id", [a, b]);
    const sid = (s.rows[0] as any).id;
    await q("INSERT INTO reports (reference, reporter_id, reported_user_id, session_id, category) VALUES ('R-10',$1,$2,$3,'spam')", [a, b, sid]);
    await expect(q("INSERT INTO reports (reference, reporter_id, reported_user_id, session_id, category) VALUES ('R-11',$1,$2,$3,'spam')", [a, b, sid])).rejects.toThrow();
  });
  it('requires a sanction issuer', async () => {
    const a = await user('s1');
    await expect(q("INSERT INTO user_sanctions (user_id, sanction_type, reason) VALUES ($1,'warning','x')", [a])).rejects.toThrow();
    await q("INSERT INTO user_sanctions (user_id, sanction_type, reason, issued_by_system) VALUES ($1,'warning','x','auto')", [a]);
  });
  it('rejects unknown account status and duplicate emails (case-insensitive)', async () => {
    await expect(q("INSERT INTO users (auth_provider, display_name, account_status) VALUES ('google','x','weird')")).rejects.toThrow();
    await q("INSERT INTO users (email, auth_provider, display_name) VALUES ('A@x.com','email','e1')");
    await expect(q("INSERT INTO users (email, auth_provider, display_name) VALUES ('a@X.com','email','e2')")).rejects.toThrow();
  });
});

describe('app', () => {
  it('answers /v1/health in the standard envelope', async () => {
    const app = buildApp(loadConfig({ NODE_ENV: 'test' } as any));
    const res = await app.inject({ method: 'GET', url: '/v1/health' });
    expect(res.statusCode).toBe(200);
    expect(res.json().ok).toBe(true);
  });
  it('requires secrets in production', () => {
    expect(() => loadConfig({ NODE_ENV: 'production' } as any)).toThrow();
  });
});
