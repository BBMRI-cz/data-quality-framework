import { describe, expect, it } from 'vitest';
import { sharingStatus } from '@/utils/reportSharing.js';

describe('sharingStatus', () => {
  it('marks delivered reports as Shared with the delivery date as title', () => {
    const status = sharingStatus({
      status: 'GENERATED',
      sendToServers: true,
      sharedAt: '2026-03-01T08:30:00',
    });
    expect(status.label).toBe('Shared');
    expect(status.variant).toContain('text-bg-success');
    expect(status.title).toContain('Mar');
    expect(status.title).toContain('2026');
    expect(status.title).toContain('08:30');
  });

  it('shows the delivery date even when the sharing flag is missing', () => {
    const status = sharingStatus({ status: 'GENERATED', sharedAt: '2026-03-01T08:30:00' });
    expect(status.label).toBe('Shared');
  });

  it('marks local-only reports with a secondary badge', () => {
    const status = sharingStatus({ status: 'GENERATED', sendToServers: false, sharedAt: null });
    expect(status.label).toBe('Local only');
    expect(status.variant).toContain('text-bg-secondary');
    expect(status.title).toContain('spends no privacy budget');
  });

  it('marks finished unsent reports as Not delivered', () => {
    const status = sharingStatus({ status: 'GENERATED', sendToServers: true, sharedAt: null });
    expect(status.label).toBe('Not delivered');
    expect(status.variant).toBe('text-muted');
  });

  it('shows no state while the report is generating or when the flag is unknown', () => {
    expect(sharingStatus({ status: 'GENERATING', sendToServers: true }).label).toBe('—');
    expect(sharingStatus({ status: 'GENERATING', sendToServers: false }).label).toBe('Local only');
    expect(sharingStatus({ status: 'GENERATED', sendToServers: null }).label).toBe('—');
    expect(sharingStatus({ status: 'GENERATED' }).label).toBe('—');
    expect(sharingStatus(null).label).toBe('—');
  });
});
