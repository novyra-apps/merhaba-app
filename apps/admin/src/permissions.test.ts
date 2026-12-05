import { describe, it, expect } from 'vitest';
import { can } from './permissions';
describe('can', () => {
  it('super admin can do anything', () => expect(can('super_admin', 'settings.write')).toBe(true));
  it('analytics viewer cannot sanction', () => expect(can('analytics_viewer', 'users.sanction')).toBe(false));
  it('moderator can act on reports but not change settings', () => { expect(can('moderator', 'reports.resolve')).toBe(true); expect(can('moderator', 'settings.write')).toBe(false); });
  it('support has limited user read only', () => { expect(can('support', 'users.read.limited')).toBe(true); expect(can('support', 'users.sanction')).toBe(false); });
});
