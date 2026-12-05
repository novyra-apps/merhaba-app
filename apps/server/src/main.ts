import pg from 'pg';
import { buildApp } from './app.js';
import { loadConfig } from './config.js';
import { googleVerifier } from './google.js';

const cfg = loadConfig();
const deps = cfg.DATABASE_URL && cfg.GOOGLE_WEB_CLIENT_ID
  ? { db: new pg.Pool({ connectionString: cfg.DATABASE_URL }), google: googleVerifier(cfg.GOOGLE_WEB_CLIENT_ID) }
  : undefined;
if (!deps) console.warn('DATABASE_URL / GOOGLE_WEB_CLIENT_ID not set: only /v1/health is served');
const app = buildApp(cfg, deps);
app.listen({ port: cfg.PORT, host: '0.0.0.0' }).catch((e) => { console.error(e); process.exit(1); });
