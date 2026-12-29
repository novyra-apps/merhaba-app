import { describe, it, expect } from 'vitest';
import { can } from './permissions';
describe('can', () => {
  it('super admin can do anything', () => expect(can('super_admin', 'settings.write')).toBe(true));
  it('analytics viewer cannot sanction', () => expect(can('analytics_viewer', 'users.sanction')).toBe(false));
  it('moderator can act on reports but not change settings', () => { expect(can('moderator', 'reports.resolve')).toBe(true); expect(can('moderator', 'settings.write')).toBe(false); });
  it('support has limited user read only', () => { expect(can('support', 'users.read.limited')).toBe(true); expect(can('support', 'users.sanction')).toBe(false); });
  it('matches the server for the new modules', () => {
    expect(can('moderator', 'appeals.decide')).toBe(false); expect(can('admin', 'appeals.decide')).toBe(true);
    expect(can('admin', 'analytics.export')).toBe(true); expect(can('moderator', 'analytics.export')).toBe(false); expect(can('analytics_viewer', 'analytics.export')).toBe(false);
    expect(can('support', 'reports.read')).toBe(false); expect(can('moderator', 'users.read')).toBe(true);
  });
});
