import pg from 'pg';
import { fileURLToPath } from 'node:url';
import { existsSync } from 'node:fs';
import { migrate } from './migrate.js';
import { buildApp } from './app.js';
import { sweepCalls } from './calls.js';
import { loadConfig } from './config.js';
import { purgeExpiredDeletions } from './accountDeletion.js';
import { googleVerifier } from './google.js';

const cfg = loadConfig();
const pool = cfg.DATABASE_URL ? new pg.Pool({ connectionString: cfg.DATABASE_URL, max: 10, idleTimeoutMillis: 30_000, connectionTimeoutMillis: 5_000 }) : null;
// An idle client error must not crash the process.
pool?.on('error', (e) => console.error('pg pool error:', e.message));
const deps = pool && cfg.GOOGLE_WEB_CLIENT_ID ? { db: pool, google: googleVerifier(cfg.GOOGLE_WEB_CLIENT_ID) } : undefined;
if (!deps) console.warn('DATABASE_URL / GOOGLE_WEB_CLIENT_ID not set: only /v1/health is served');
// Apply pending schema migrations before serving (idempotent; recorded in schema_migrations).
// A failed migration exits so the host keeps the previous deploy instead of serving a broken schema.
if (pool) {
  const dir = process.env.MIGRATIONS_DIR ?? ['../../../db/migrations', '../../../../db/migrations'].map((r) => fileURLToPath(new URL(r, import.meta.url))).find((d) => existsSync(d));
  if (!dir) { console.error('migrations folder not found; set MIGRATIONS_DIR'); process.exit(1); }
  const client = await pool.connect();
  try {
    const applied = await migrate({ exec: (s) => client.query(s), query: (s, p) => client.query(s, p as any[]) }, dir);
    if (applied.length) console.log('migrations applied:', applied.join(', '));
  } catch (e) { console.error('migration failed:', (e as Error).message); process.exit(1); }
  finally { client.release(); }
}
const app = buildApp(cfg, deps);
// Purge accounts whose deletion grace period has run out: once now, then hourly.
if (pool) {
  const sweep = () => purgeExpiredDeletions(pool).then((n) => n && console.log('purged accounts:', n)).catch((e) => console.error('purge failed', e.message));
  void sweep(); setInterval(sweep, 3600_000).unref();
  // Rings that outlived their thirty seconds, and call rows nobody will read again. Every minute:
  // one indexed update, so a slept process cannot leave a stale ring behind.
  const calls = () => sweepCalls(pool).catch((e) => console.error('call sweep failed', e.message));
  void calls(); setInterval(calls, 60_000).unref();
}
app.listen({ port: cfg.PORT, host: '0.0.0.0' }).catch((e) => { console.error(e); process.exit(1); });

// Graceful stop (hosts send SIGTERM on redeploy): close sockets and the pool.
let stopping = false;
for (const sig of ['SIGTERM', 'SIGINT'] as const) process.on(sig, async () => {
  if (stopping) return; stopping = true;
  try { await app.close(); await pool?.end(); } finally { process.exit(0); }
});
process.on('unhandledRejection', (e) => console.error('unhandledRejection', e));
