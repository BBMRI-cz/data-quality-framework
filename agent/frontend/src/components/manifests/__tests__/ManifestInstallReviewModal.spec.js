import { afterEach, describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';

import ManifestInstallReviewModal from '@/components/manifests/ManifestInstallReviewModal.vue';

const PATIENT_ID_WARNING =
  'Compares a patient identifier with a fixed value. A check must not single out a patient.';

const CHANGES = {
  remoteId: 1,
  name: 'Core checks',
  version: 2,
  installedVersion: 1,
  upToDate: false,
  fingerprint: 'a'.repeat(64),
  checks: [
    {
      name: 'Patient Count',
      type: 'SQL',
      status: 'ADDED',
      installedQuery: null,
      query: 'SELECT COUNT(*) FROM patients',
      warnings: [],
    },
    {
      name: 'Gender Missing',
      type: 'SQL',
      status: 'CHANGED',
      installedQuery: 'SELECT COUNT(*) FROM person WHERE gender IS NULL',
      query: "SELECT COUNT(*) FROM person WHERE person_id = 'P1'",
      warnings: [PATIENT_ID_WARNING],
    },
    {
      name: 'Old Check',
      type: 'SQL',
      status: 'REMOVED',
      installedQuery: 'SELECT COUNT(*) FROM samples',
      query: null,
      warnings: [],
    },
    {
      name: 'Clean Check',
      type: 'SQL',
      status: 'UNCHANGED',
      installedQuery: 'SELECT COUNT(*) FROM visits',
      query: 'SELECT COUNT(*) FROM visits',
      warnings: [],
    },
  ],
};

function mountModal(changes = CHANGES) {
  return mount(ManifestInstallReviewModal, {
    // The modal is teleported to document.body.
    attachTo: document.body,
    props: { show: true, changes },
  });
}

function findCardByText(text) {
  return Array.from(document.body.querySelectorAll('.check-card')).find((element) =>
    element.textContent.includes(text)
  );
}

function findButtonByText(text) {
  return Array.from(document.body.querySelectorAll('button')).find((button) =>
    button.textContent.trim().startsWith(text)
  );
}

describe('ManifestInstallReviewModal', () => {
  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('shows the installed version and the summary counts', () => {
    mountModal();

    const text = document.body.textContent;
    expect(text).toContain('Review v2 of "Core checks"');
    expect(text).toContain('Installed now: v1');
    expect(text).toContain('1 added · 1 changed · 1 removed · 1 unchanged');
  });

  it('shows the warning next to the flagged check', () => {
    mountModal();

    expect(findCardByText('Gender Missing').textContent).toContain(PATIENT_ID_WARNING);
  });

  it('shows the installed and the new query of a changed check side by side', () => {
    mountModal();

    const card = findCardByText('Gender Missing').textContent;
    expect(card).toContain('Installed query');
    expect(card).toContain('New query');
    expect(card).toContain('SELECT COUNT(*) FROM person WHERE gender IS NULL');
    expect(card).toContain("SELECT COUNT(*) FROM person WHERE person_id = 'P1'");
  });

  it('lists changed settings and shows an unchanged query once', () => {
    mountModal({
      ...CHANGES,
      checks: [
        {
          name: 'Privacy Budget Tweak',
          type: 'SQL',
          status: 'CHANGED',
          installedQuery: 'SELECT COUNT(*) FROM person',
          query: 'SELECT COUNT(*) FROM person',
          warnings: [],
          fieldChanges: [{ field: 'epsilonBudget', installed: '1.0', published: '0.5' }],
        },
      ],
    });

    const card = findCardByText('Privacy Budget Tweak').textContent;
    expect(card).toContain('Privacy budget (ε)');
    expect(card).toContain('1.0');
    expect(card).toContain('0.5');
    expect(card).toContain('Query (unchanged)');
    expect(card).not.toContain('New query');
  });

  it('emits confirm when the install button is clicked', async () => {
    const wrapper = mountModal();

    findButtonByText('Install v2').click();
    await wrapper.vm.$nextTick();

    expect(wrapper.emitted('confirm')).toBeTruthy();
  });
});
