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

vi.mock('@/services/serverService.js', () => ({
  serverService: {
    getAll: vi.fn(),
  },
}));

vi.mock('@/services/settingsService.js', () => ({
  settingsService: {
    get: vi.fn(),
  },
}));

import GenerateReportDialog from '@/components/reports/GenerateReportDialog.vue';
import { notificationService } from '@/services/notificationService.js';
import { noiseRefreshService } from '@/services/noiseRefreshService.js';
import { serverService } from '@/services/serverService.js';
import { settingsService } from '@/services/settingsService.js';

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

function sendToggle() {
  return document.body.querySelector('#send-to-servers');
}

const ACTIVE_SERVER = [{ name: 'Central One', status: 'ACTIVE' }];

describe('GenerateReportDialog', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    noiseRefreshService.getPlan.mockResolvedValue(planCopy());
    serverService.getAll.mockResolvedValue(ACTIVE_SERVER);
    settingsService.get.mockResolvedValue({ automaticReporting: true });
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

  it('names the active central servers that receive the report', async () => {
    serverService.getAll.mockResolvedValue([
      { name: 'Central One', status: 'ACTIVE' },
      { name: 'Old Hub', status: 'PENDING' },
      { name: 'Central Two', status: 'ACTIVE' },
    ]);
    mountDialog();
    await flushPromises();

    const text = document.body.textContent;
    expect(text).toContain('This report will be sent to Central One, Central Two.');
    expect(text).toContain('Only the noisy values below leave this agent.');
    expect(text).not.toContain('Old Hub');
    expect(text).not.toContain('stays on this agent');
  });

  it('forces the send toggle off and disabled when no central server is active', async () => {
    serverService.getAll.mockResolvedValue([{ name: 'Old Hub', status: 'PENDING' }]);
    mountDialog();
    await flushPromises();

    expect(sendToggle().checked).toBe(false);
    expect(sendToggle().disabled).toBe(true);
    const text = document.body.textContent;
    expect(text).toContain('No central server is connected');
    expect(text).toContain('stays on this agent');
    expect(text).toContain('spends no privacy budget');
    expect(text).not.toContain('Old Hub');
  });

  it('defaults the send toggle to the automaticReporting setting', async () => {
    settingsService.get.mockResolvedValue({ automaticReporting: false });
    mountDialog();
    await flushPromises();

    expect(sendToggle().checked).toBe(false);
    expect(sendToggle().disabled).toBe(false);
    expect(budgetText()).toContain('0.000');
    expect(document.body.textContent).not.toContain('Values to refresh');
  });

  it('treats a missing automaticReporting setting as on', async () => {
    settingsService.get.mockResolvedValue({});
    mountDialog();
    await flushPromises();

    expect(sendToggle().checked).toBe(true);
  });

  it('skips the refresh and emits confirm with false when the toggle is off', async () => {
    settingsService.get.mockResolvedValue({ automaticReporting: false });
    const wrapper = mountDialog();
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).not.toHaveBeenCalled();
    expect(wrapper.emitted('confirm')).toEqual([[false]]);
  });

  it('requests the refresh and emits confirm with true when the toggle is on', async () => {
    noiseRefreshService.refresh.mockResolvedValue(undefined);
    const wrapper = mountDialog();
    await flushPromises();

    findButtonByText('Generate report').click();
    await flushPromises();

    expect(noiseRefreshService.refresh).toHaveBeenCalled();
    expect(wrapper.emitted('confirm')).toEqual([[true]]);
  });

  it('says the report stays on the agent when the toggle is turned off', async () => {
    mountDialog();
    await flushPromises();

    sendToggle().click();
    await flushPromises();

    const text = document.body.textContent;
    expect(text).toContain('stays on this agent and is not sent to any central server');
    expect(text).not.toContain('This report will be sent to');
    expect(text).not.toContain('Values to refresh');
    expect(budgetText()).toContain('0.000');
  });

  it('keeps the plan visible and shows no server notice when the server request fails', async () => {
    serverService.getAll.mockRejectedValue(new Error('offline'));
    mountDialog();
    await flushPromises();

    const text = document.body.textContent;
    expect(text).toContain('Check A');
    expect(text).toContain('Additional budget for this report');
    expect(text).not.toContain('This report will be sent to');
    expect(text).not.toContain('stays on this agent');
  });

  it('links to the privacy budget documentation', async () => {
    mountDialog();
    await flushPromises();

    const link = Array.from(document.body.querySelectorAll('a')).find((element) =>
      element.textContent.includes('How the privacy budget works')
    );
    expect(link).toBeTruthy();
    expect(link.getAttribute('href')).toBe(
      'https://fdqf.bbmri-eric.eu/user/privacy-configuration#choosing-epsilon'
    );
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toContain('noopener');
  });

  it('explains epsilon under the budget lines', async () => {
    mountDialog();
    await flushPromises();

    expect(document.body.textContent).toContain(
      'measures how much the published values can reveal about any single patient'
    );
  });
});
