import Fastify from 'fastify';
import type { Config } from './config.js';

export function buildApp(cfg: Config) {
  const app = Fastify({ logger: cfg.NODE_ENV !== 'test' });
  // Consistent response envelope for errors.
  app.setErrorHandler((err, _req, reply) => {
    const status = err.statusCode && err.statusCode < 500 ? err.statusCode : 500;
    reply.status(status).send({ ok: false, error: { code: status === 500 ? 'internal' : 'bad_request', message: status === 500 ? 'Internal error' : err.message } });
  });
  app.get('/v1/health', async () => ({ ok: true, data: { status: 'up', time: new Date().toISOString() } }));
  return app;
}
