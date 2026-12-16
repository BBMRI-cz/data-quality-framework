import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';

const modalSpy = vi.hoisted(() => ({ show: vi.fn(), hide: vi.fn() }));

vi.mock('bootstrap', () => ({
  Modal: class FakeModal {
    constructor() {
      this.show = modalSpy.show;
      this.hide = modalSpy.hide;
    }
  },
}));

vi.mock('@/services/patientService.js', () => ({
  patientService: { get: vi.fn() },
}));

vi.mock('@/services/notificationService.js', () => ({
  notificationService: {
    error: vi.fn(),
    success: vi.fn(),
    info: vi.fn(),
  },
}));

import PatientModal from '@/components/PatientModal.vue';
import { FHIR_BUNDLE, OMOP_PERSON } from '@/components/patient/__tests__/fixtures.js';
import { patientService } from '@/services/patientService.js';
import { notificationService } from '@/services/notificationService.js';
import { prettyJson } from '@/utils/patientData.js';

function mountModal(patientId) {
  return mount(PatientModal, {
    props: { patientId },
    attachTo: document.body,
  });
}

async function openLoadedModal(patientId = '89') {
  const wrapper = mountModal(patientId);
  await wrapper.vm.open();
  await flushPromises();
  return wrapper;
}

function deferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function findButtonByText(text) {
  return Array.from(document.body.querySelectorAll('button')).find((button) =>
    button.textContent.trim().startsWith(text)
  );
}

describe('PatientModal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('shows a loading state while fetching', async () => {
    patientService.get.mockReturnValue(new Promise(() => {}));
    const wrapper = await openLoadedModal('89');

    expect(wrapper.text()).toContain('Loading patient data for ID: 89');
  });

  it('renders an OMOP person row as a labelled table in the overview', async () => {
    patientService.get.mockResolvedValue(OMOP_PERSON);
    const wrapper = await openLoadedModal('89');

    expect(patientService.get).toHaveBeenCalledWith('89', { skipNotFoundPage: true });
    const text = wrapper.text();
    expect(text).toContain('Year of birth');
    expect(text).toContain('2025');
    expect(text).not.toContain('Loading patient data');
    expect(wrapper.find('pre').exists()).toBe(false);
  });

  it('renders a FHIR bundle as patient summary and collapsible groups', async () => {
    patientService.get.mockResolvedValue(FHIR_BUNDLE);
    const wrapper = await openLoadedModal('bbmri-26');

    const text = wrapper.text();
    expect(text).toContain('bbmri-26');
    expect(text).toContain('1889-11-18');
    expect(text).toContain('Condition (2)');
    expect(text).not.toContain('W59.9');

    findButtonByText('Condition (2)').click();
    await flushPromises();
    expect(wrapper.text()).toContain('W59.9');
    expect(wrapper.text()).toContain('ICD-10');

    wrapper.find('button.fhir-row-toggle').trigger('click');
    await flushPromises();
    expect(wrapper.find('.json-tree-node').exists()).toBe(true);
    expect(wrapper.text()).toContain('coding');
  });

  it('shows an explicit not-found state for a 404', async () => {
    patientService.get.mockRejectedValue({ response: { status: 404 } });
    const wrapper = await openLoadedModal('missing');

    expect(wrapper.text()).toContain('No record was found for patient missing in the data source.');
    expect(wrapper.text()).not.toContain('Loading patient data');
  });

  it('shows an explicit error state with the server message for a 500', async () => {
    patientService.get.mockRejectedValue({
      response: { status: 500, data: { message: 'Data source unreachable' } },
      message: 'Request failed with status code 500',
    });
    const wrapper = await openLoadedModal('89');

    expect(wrapper.text()).toContain('Could not load patient data.');
    expect(wrapper.text()).toContain('Data source unreachable');
    expect(wrapper.text()).not.toContain('Loading patient data');
  });

  it('refetches when the same patient is reopened after close', async () => {
    patientService.get.mockResolvedValue(OMOP_PERSON);
    const wrapper = await openLoadedModal('89');

    wrapper.vm.close();
    await wrapper.vm.open();
    await flushPromises();

    expect(patientService.get).toHaveBeenCalledTimes(2);
    expect(wrapper.text()).toContain('Year of birth');
    expect(modalSpy.show).toHaveBeenCalledTimes(2);
    expect(modalSpy.hide).toHaveBeenCalledTimes(1);
  });

  it('ignores a stale response resolved after the same patient is reopened', async () => {
    const first = deferred();
    const second = deferred();
    patientService.get.mockImplementationOnce(() => first.promise);
    patientService.get.mockImplementationOnce(() => second.promise);
    const wrapper = mountModal('89');
    await wrapper.vm.open();
    await flushPromises();

    wrapper.vm.close();
    await wrapper.vm.open();
    await flushPromises();
    expect(patientService.get).toHaveBeenCalledTimes(2);

    first.resolve(OMOP_PERSON);
    await flushPromises();
    expect(wrapper.text()).toContain('Loading patient data');
    expect(wrapper.text()).not.toContain('Year of birth');
    expect(wrapper.find('pre').exists()).toBe(false);

    second.resolve(OMOP_PERSON);
    await flushPromises();
    expect(wrapper.text()).toContain('Year of birth');
    expect(wrapper.text()).not.toContain('Could not load patient data');
  });

  it('ignores a stale error rejected after the same patient is reopened', async () => {
    const first = deferred();
    const second = deferred();
    patientService.get.mockImplementationOnce(() => first.promise);
    patientService.get.mockImplementationOnce(() => second.promise);
    const wrapper = mountModal('89');
    await wrapper.vm.open();
    await flushPromises();

    wrapper.vm.close();
    await wrapper.vm.open();
    await flushPromises();
    expect(patientService.get).toHaveBeenCalledTimes(2);

    first.reject({ response: { status: 500 } });
    await flushPromises();
    expect(wrapper.text()).not.toContain('Could not load patient data');
    expect(wrapper.text()).toContain('Loading patient data');

    second.resolve(OMOP_PERSON);
    await flushPromises();
    expect(wrapper.text()).toContain('Year of birth');
    expect(wrapper.text()).not.toContain('Could not load patient data');
  });

  it('shows pretty-printed JSON in the Raw JSON tab and copies it', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(window.navigator, 'clipboard', {
      value: { writeText },
      configurable: true,
    });
    patientService.get.mockResolvedValue(OMOP_PERSON);
    const wrapper = await openLoadedModal('89');

    findButtonByText('Raw JSON').click();
    await flushPromises();
    expect(wrapper.find('pre').text()).toContain('"person_id": 89');

    findButtonByText('Copy JSON').click();
    await flushPromises();
    expect(writeText).toHaveBeenCalledWith(prettyJson(OMOP_PERSON));
    expect(notificationService.success).toHaveBeenCalled();
  });
});
