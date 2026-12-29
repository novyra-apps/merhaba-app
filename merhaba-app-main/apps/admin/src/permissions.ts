export type Role = 'super_admin' | 'admin' | 'moderator' | 'support' | 'analytics_viewer';

/** UI-side hint only. The server enforces permissions on every request. */
const grants: Record<Role, string[]> = {
  super_admin: ['*'],
  admin: ['users.read', 'users.sanction', 'reports', 'appeals', 'analytics.read', 'analytics.export', 'settings.write'],
  moderator: ['users.read', 'reports', 'appeals.read', 'users.sanction'],
  support: ['users.read.limited', 'appeals.read'],
  analytics_viewer: ['analytics.read'],
};

export function can(role: Role, permission: string): boolean {
  const g = grants[role];
  return g.includes('*') || g.includes(permission) || g.some((x) => permission.startsWith(x + '.'));
}
