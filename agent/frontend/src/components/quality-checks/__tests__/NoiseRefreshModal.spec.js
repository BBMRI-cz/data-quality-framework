import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';

vi.mock('@/services/notificationService.js', () => ({
  notificationService: {
    error: vi.fn(),
    success: vi.fn(),
    info: vi.fn(),
  },
}));

vi.mock('@/services/noiseRefreshService.js', () => ({
  noiseRefreshService: {
    preview: vi.fn(),
    refresh: vi.fn(),
  },
}));

import NoiseRefreshModal from '@/components/quality-checks/NoiseRefreshModal.vue';
import { notificationService } from '@/services/notificationService.js';
import { noiseRefreshService } from '@/services/noiseRefreshService.js';

const PREVIEW = { releaseCount: 42, epsilonCost: 0.25, epsilonSpentLast365Days: 3.5 };

function mountModal(props = {}) {
  return mount(NoiseRefreshModal, {
    // The modal is teleported to document.body.
    attachTo: document.body,
    props: { checkIds: [1, 2], includeTotals: true, ...props },
  });
}

function findButtonByText(text) {
  return Array.from(document.body.querySelectorAll('button')).find((button) =>
    button.textContent.trim().startsWith(text)
  );
}

describe('NoiseRefreshModal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('shows the preview costs on open', async () => {
    noiseRefreshService.preview.mockResolvedValue(PREVIEW);
    mountModal();
    await flushPromises();

    expect(noiseRefreshService.preview).toHaveBeenCalledWith({
      checkIds: [1, 2],
      includeTotals: true,
    });
    const text = document.body.textContent;
    expect(text).toContain('42');
    expect(text).toContain('0.250');
    expect(text).toContain('3.500');
    expect(text).toContain('At most one fresh draw per value per day');
  });

  it('posts the refresh on confirm and closes with a success toast', async () => {
    noiseRefreshService.preview.mockResolvedValue(PREVIEW);
    noiseRefreshService.refresh.mockResolvedValue(PREVIEW);
    const wrapper = mountModal();
    await flushPromises();

    const confirmButton = findButtonByText('Refresh values');
    expect(confirmButton).toBeTruthy();
    expect(confirmButton.disabled).toBe(false);
    confirmButton.click();
    await flushPromises();

    expect(noiseRefreshService.refresh).toHaveBeenCalledWith({
      checkIds: [1, 2],
      includeTotals: true,
    });
    expect(notificationService.success).toHaveBeenCalled();
    expect(wrapper.emitted('close')).toBeTruthy();
  });

  it('shows an error and blocks confirm when the preview fails', async () => {
    noiseRefreshService.preview.mockRejectedValue({
      response: { data: { detail: 'No such check' } },
    });
    mountModal();
    await flushPromises();

    expect(document.body.textContent).toContain('No such check');
    const confirmButton = findButtonByText('Refresh values');
    expect(confirmButton.disabled).toBe(true);
    expect(noiseRefreshService.refresh).not.toHaveBeenCalled();
  });

  it('reports a failed refresh without closing', async () => {
    noiseRefreshService.preview.mockResolvedValue(PREVIEW);
    noiseRefreshService.refresh.mockRejectedValue(new Error('boom'));
    const wrapper = mountModal();
    await flushPromises();

    findButtonByText('Refresh values').click();
    await flushPromises();

    expect(notificationService.error).toHaveBeenCalled();
    expect(wrapper.emitted('close')).toBeFalsy();
  });
});
