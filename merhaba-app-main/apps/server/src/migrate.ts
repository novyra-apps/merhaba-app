import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

export interface SqlRunner {
  exec(sql: string): Promise<unknown>;
  query(sql: string, params?: unknown[]): Promise<{ rows: any[] }>;
}

/** Applies db/migrations/*.sql in filename order, each once, recorded in schema_migrations. */
export async function migrate(db: SqlRunner, dir: string): Promise<string[]> {
  await db.exec('CREATE TABLE IF NOT EXISTS schema_migrations (name text PRIMARY KEY, applied_at timestamptz NOT NULL DEFAULT now())');
  const done = new Set((await db.query('SELECT name FROM schema_migrations')).rows.map((r) => r.name as string));
  const applied: string[] = [];
  for (const f of readdirSync(dir).filter((x) => x.endsWith('.sql')).sort()) {
    if (done.has(f)) continue;
    await db.exec('BEGIN');
    try {
      await db.exec(readFileSync(join(dir, f), 'utf8'));
      await db.query('INSERT INTO schema_migrations (name) VALUES ($1)', [f]);
      await db.exec('COMMIT');
      applied.push(f);
    } catch (e) {
      await db.exec('ROLLBACK');
      throw new Error(`migration ${f} failed: ${(e as Error).message}`);
    }
  }
  return applied;
}
