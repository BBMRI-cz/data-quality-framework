import { describe, expect, it } from 'vitest';
import { sharingStatus } from '@/utils/reportSharing.js';

describe('sharingStatus', () => {
  it('marks delivered reports as SHARED with the delivery date as title', () => {
    const status = sharingStatus({
      status: 'GENERATED',
      sendToServers: true,
      sharedAt: '2026-03-01T08:30:00',
    });
    expect(status.label).toBe('SHARED');
    expect(status.tone).toBe('success');
    expect(status.title).toContain('Mar');
    expect(status.title).toContain('2026');
    expect(status.title).toContain('08:30');
  });

  it('shows the delivery date even when the sharing flag is missing', () => {
    const status = sharingStatus({ status: 'GENERATED', sharedAt: '2026-03-01T08:30:00' });
    expect(status.label).toBe('SHARED');
  });

  it('marks local-only reports without a tone', () => {
    const status = sharingStatus({ status: 'GENERATED', sendToServers: false, sharedAt: null });
    expect(status.label).toBe('LOCAL ONLY');
    expect(status.tone).toBe('');
    expect(status.title).toContain('spends no privacy budget');
  });

  it('marks finished unsent reports as NOT DELIVERED with the warning tone', () => {
    const status = sharingStatus({ status: 'GENERATED', sendToServers: true, sharedAt: null });
    expect(status.label).toBe('NOT DELIVERED');
    expect(status.tone).toBe('warning');
    expect(status.title).toContain('not delivered yet');
  });

  it('shows no state while the report is generating or when the flag is unknown', () => {
    expect(sharingStatus({ status: 'GENERATING', sendToServers: true }).label).toBe('—');
    expect(sharingStatus({ status: 'GENERATING', sendToServers: false }).label).toBe('LOCAL ONLY');
    expect(sharingStatus({ status: 'GENERATED', sendToServers: null }).label).toBe('—');
    expect(sharingStatus({ status: 'GENERATED' }).label).toBe('—');
    expect(sharingStatus(null).label).toBe('—');
    expect(sharingStatus({ status: 'GENERATED' }).tone).toBe('');
    expect(sharingStatus({ status: 'GENERATED' }).title).toBe('');
  });
});
