import pg from 'pg';
import { fileURLToPath } from 'node:url';
import { existsSync } from 'node:fs';
import { migrate } from './migrate.js';

const url = process.env.DATABASE_URL;
if (!url) { console.error('DATABASE_URL is required'); process.exit(1); }
const client = new pg.Client({ connectionString: url });
await client.connect();
const runner = { exec: (s: string) => client.query(s), query: (s: string, p?: unknown[]) => client.query(s, p as any[]) };
// Works from src/ (tsx) and from dist/src/ (compiled); MIGRATIONS_DIR overrides.
const dir = process.env.MIGRATIONS_DIR ?? ['../../../db/migrations', '../../../../db/migrations'].map((r) => fileURLToPath(new URL(r, import.meta.url))).find((d) => existsSync(d));
if (!dir) { console.error('migrations folder not found; set MIGRATIONS_DIR'); process.exit(1); }
console.log('applied:', await migrate(runner, dir));
await client.end();
