import type { FastifyInstance } from 'fastify';
import type { Db } from '../db.js';

/**
 * What is actually running: the commit Render built, and every migration the database has applied.
 * This is how a deploy is confirmed from outside; `/v1/health` only says the process is up.
 */
export function healthRoute(app: FastifyInstance, db: Db) {
  app.get('/health', async () => {
    const version = process.env.RENDER_GIT_COMMIT ?? process.env.GIT_COMMIT ?? null;
    let schema: { count: number; latest: string | null; applied: { name: string; appliedAt: string }[] } = { count: 0, latest: null, applied: [] };
    try {
      const rows = (await db.query('SELECT name, applied_at FROM schema_migrations ORDER BY name')).rows;
      const applied = rows.map((r: any) => ({ name: r.name as string, appliedAt: new Date(r.applied_at).toISOString() }));
      schema = { count: applied.length, latest: applied.length ? applied[applied.length - 1].name : null, applied };
    } catch {
      // A database that cannot answer still gets a health response; the empty list says why.
    }
    return { ok: true, version, schema };
  });
}
