import pg from 'pg';
import { fileURLToPath } from 'node:url';
import { migrate } from './migrate.js';

const url = process.env.DATABASE_URL;
if (!url) { console.error('DATABASE_URL is required'); process.exit(1); }
const client = new pg.Client({ connectionString: url });
await client.connect();
const runner = { exec: (s: string) => client.query(s), query: (s: string, p?: unknown[]) => client.query(s, p as any[]) };
const dir = fileURLToPath(new URL('../../../db/migrations', import.meta.url));
console.log('applied:', await migrate(runner, dir));
await client.end();
