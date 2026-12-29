import type { FastifyReply, FastifyRequest } from 'fastify';
import type { Db } from './db.js';
import { fail } from './http.js';
import { hasPermission, verifyAdmin } from './adminAuth.js';

export interface Admin { id: string; role: string; perms: string[] }

/** Shared by every /v1/admin route: audit logging and the authenticate-plus-permission check. */
export function adminGuard(db: Db, secret: string) {
  async function audit(admin: Admin | null, action: string, type: string | null, id: string | null, meta: unknown, req: FastifyRequest) {
    await db.query('INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES ($1,$2,$3,$4,$5::jsonb,$6)',
      [admin?.id ?? null, action, type, id, JSON.stringify(meta ?? {}), /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null]);
  }
  /** Authenticates an admin and checks one permission. Sends 401/403 and returns null on failure. */
  async function need(req: FastifyRequest, reply: FastifyReply, perm: string | string[]): Promise<Admin | null> {
    const h = req.headers.authorization; const t = h?.startsWith('Bearer ') ? h.slice(7) : null;
    const id = t ? await verifyAdmin(secret, t) : null;
    const row = id ? (await db.query('SELECT a.id, a.status, r.name role, r.permissions perms FROM admin_users a JOIN admin_roles r ON r.id=a.role_id WHERE a.id=$1', [id])).rows[0] : null;
    if (!row || row.status !== 'active') { fail(reply, 401, 'unauthorized', 'Sign in required'); return null; }
    const admin: Admin = { id: row.id, role: row.role, perms: row.perms };
    const any = Array.isArray(perm) ? perm : [perm];
    if (!any.some((p) => hasPermission(admin.perms, p))) { await audit(admin, 'permission_denied', null, null, { needed: any, path: req.url }, req); fail(reply, 403, 'forbidden', 'Not allowed'); return null; }
    return admin;
  }
  return { audit, need };
}
