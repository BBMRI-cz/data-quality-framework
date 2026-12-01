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
    getPlan: vi.fn(),
    refresh: vi.fn(),
  },
}));

import GenerateReportDialog from '@/components/reports/GenerateReportDialog.vue';
import { notificationService } from '@/services/notificationService.js';
import { noiseRefreshService } from '@/services/noiseRefreshService.js';

const PLAN = {
  epsilonSpentLast365Days: 3.5,
  values: [
    { checkId: 1, name: 'Check A', epsilon: 0.1, drawDue: false },
    { checkId: 2, name: 'Check B', epsilon: 0.2, drawDue: false },
    { checkId: null, name: 'Patient and sample totals', epsilon: 2.0, drawDue: true },
  ],
};

function planCopy() {
  return JSON.parse(JSON.stringify(PLAN));
}

function mountDialog() {
  return mount(GenerateReportDialog, {
    // The modal is teleported to document.body.
    attachTo: document.body,
    props: { show: true },
  });
}

function checkboxFor(name) {
  const label = Array.from(document.body.querySelectorAll('label')).find((element) =>
    element.textContent.includes(name)
  );
  return label.closest('.value-row').querySelector('input[type="checkbox"]');
}

function findButtonByText(text) {
  return Array.from(document.body.querySelectorAll('button')).find((button) =>
    button.textContent.trim().startsWith(text)
  );
}

function budgetText() {
  return Array.from(document.body.querySelectorAll('p'))
    .find((element) => element.textContent.includes('Additional budget for this report'))
    .textContent.trim();
}

describe('GenerateReportDialog', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    noiseRefreshService.getPlan.mockResolvedValue(planCopy());
  });

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('loads the plan on open, renders all values and ticks them all', async () => {
    mountDialog();
    await flushPromises();

    expect(noiseRefreshService.getPlan).toHaveBeenCalled();
    const text = document.body.textContent;
    expect(text).toContain('Privacy budget consumed (last 365 days)');
    expect(text).toContain('3.500');
    expect(text).toContain('Additional budget for this report');
    expect(text).toContain('2.300'); // 0.1 + 0.2 + 2.0
    expect(text).toContain('Values to refresh');
    expect(text).toContain('Check A');
    expect(text).toContain('ε 0.100');
    expect(text).toContain('Check B');
    expect(text).toContain('Patient and sample totals');
    expect(text).toContain('always refreshed');

    const rows = Array.from(document.body.querySelectorAll('.value-row'));
    expect(rows).toHaveLength(3);
    rows.forEach((row) => expect(row.querySelector('input').checked).toBe(true));
    expect(checkboxFor('Patient and sample totals').disabled).toBe(true);
    expect(checkboxFor('Check A').disabled).toBe(false);
  });

  it('updates the additional budget when a value is unticked', async () => {
    mountDialog();
    await flushPromises();
    expect(budgetText()).toContain('2.300');

    checkboxFor('Check B').click();
    await flushPromises();

    expect(budgetText()).toContain('2.100');
  });

  it('posts only the ticked non-due ids on confirm and emits confirm', async () => {
    noiseRefreshService.refresh.mockResolvedValue(undefined);
    const wrapper = mountDialog();
    await flushPromises();

    checkboxFor('Check A').click();
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).toHaveBeenCalledWith({
      checkIds: [2],
      includeTotals: true,
    });
    expect(wrapper.emitted('confirm')).toBeTruthy();
  });

  it('emits confirm without a POST when only draw-due check rows are ticked', async () => {
    noiseRefreshService.getPlan.mockResolvedValue({
      epsilonSpentLast365Days: 0,
      values: [
        { checkId: 1, name: 'Check A', epsilon: 0.1, drawDue: true },
        { checkId: null, name: 'Patient and sample totals', epsilon: 2.0, drawDue: false },
      ],
    });
    const wrapper = mountDialog();
    await flushPromises();

    checkboxFor('Patient and sample totals').click(); // untick the not-due totals row
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).not.toHaveBeenCalled();
    expect(wrapper.emitted('confirm')).toBeTruthy();
  });

  it('posts the ticked totals row alone when every check row is unticked', async () => {
    noiseRefreshService.refresh.mockResolvedValue(undefined);
    const wrapper = mountDialog();
    await flushPromises();

    checkboxFor('Check A').click();
    checkboxFor('Check B').click();
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).toHaveBeenCalledWith({
      checkIds: [],
      includeTotals: true,
    });
    expect(wrapper.emitted('confirm')).toBeTruthy();
  });

  it('posts every check id of a ticked group sharing one draw', async () => {
    noiseRefreshService.getPlan.mockResolvedValue({
      epsilonSpentLast365Days: 0,
      values: [
        { checkId: 1, checkIds: [1, 4], name: 'Check A, Check D', epsilon: 4.0, drawDue: false },
        { checkId: null, name: 'Patient and sample totals', epsilon: 2.0, drawDue: false },
      ],
    });
    noiseRefreshService.refresh.mockResolvedValue(undefined);
    mountDialog();
    await flushPromises();

    checkboxFor('Patient and sample totals').click(); // untick the totals row
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).toHaveBeenCalledWith({
      checkIds: [1, 4],
      includeTotals: false,
    });
  });

  it('keeps the dialog open and shows a toast when the POST fails', async () => {
    noiseRefreshService.refresh.mockRejectedValue(new Error('boom'));
    const wrapper = mountDialog();
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(notificationService.error).toHaveBeenCalled();
    expect(wrapper.emitted('confirm')).toBeFalsy();
  });

  it('shows an error state and blocks confirm when the plan fails to load', async () => {
    noiseRefreshService.getPlan.mockRejectedValue({
      response: { data: { detail: 'Plan unavailable' } },
    });
    mountDialog();
    await flushPromises();

    expect(document.body.textContent).toContain('Plan unavailable');
    expect(findButtonByText('Generate report').disabled).toBe(true);
  });

  it('select all unticks and reticks every selectable value', async () => {
    mountDialog();
    await flushPromises();

    const selectAll = document.body.querySelector('#select-all-values');
    selectAll.click();
    await flushPromises();

    expect(checkboxFor('Check A').checked).toBe(false);
    expect(checkboxFor('Check B').checked).toBe(false);
    expect(checkboxFor('Patient and sample totals').checked).toBe(true);
    expect(budgetText()).toContain('2.000');

    selectAll.click();
    await flushPromises();
    expect(checkboxFor('Check A').checked).toBe(true);
    expect(budgetText()).toContain('2.300');
  });
});
