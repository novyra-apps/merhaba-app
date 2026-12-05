import { buildApp } from './app.js';
import { loadConfig } from './config.js';

const cfg = loadConfig();
const app = buildApp(cfg);
app.listen({ port: cfg.PORT, host: '0.0.0.0' }).catch((e) => { console.error(e); process.exit(1); });
