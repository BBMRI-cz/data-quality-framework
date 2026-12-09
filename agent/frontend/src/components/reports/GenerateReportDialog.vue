<template>
  <BaseModal
    :show="show"
    title="Generate report"
    subtitle="Choose which published values get fresh noise"
    size="lg"
    icon="bi bi-shield-lock"
    :loading="submitting"
    :save-disabled="loading || error !== null || values.length === 0"
    :save-button-props="{
      text: submitting ? 'Generating...' : 'Generate report',
      icon: 'bi bi-file-earmark-text',
    }"
    @close="emit('close')"
    @save="handleConfirm"
  >
    <div v-if="loading" class="dialog-status">
      <span class="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true"></span>
      Loading the privacy budget plan...
    </div>

    <div v-else-if="error" class="alert alert-danger mb-0" role="alert">
      {{ error }}
      <button type="button" class="btn btn-secondary btn-sm ms-2" @click="loadPlan">Retry</button>
    </div>

    <div v-else-if="plan">
      <div class="form-check form-switch send-switch">
        <input
          id="send-to-servers"
          v-model="sendToggle"
          class="form-check-input"
          type="checkbox"
          :disabled="sendForcedOff"
        />
        <label class="form-check-label" for="send-to-servers">
          Send this report to central servers
        </label>
      </div>

      <div v-if="servers" class="alert alert-info small py-2" role="alert">
        <template v-if="sendOn">
          This report will be sent to {{ activeServerNames.join(', ') }}. Only the noisy values
          below leave this agent.
        </template>
        <template v-else-if="hasActiveServer">
          This report stays on this agent and is not sent to any central server. It spends no
          privacy budget; pending refreshes apply to the next shared report.
        </template>
        <template v-else>
          No central server is connected, so this report stays on this agent. It spends no privacy
          budget; pending refreshes apply to the next shared report.
        </template>
      </div>

      <p class="budget-line">
        Privacy budget consumed (last 365 days):
        <strong>&epsilon; {{ formatEpsilon(plan.epsilonSpentLast365Days) }}</strong>
      </p>
      <p class="budget-line">
        Additional budget for this report:
        <strong>&epsilon; {{ formatEpsilon(additionalBudget) }}</strong>
      </p>

      <p class="epsilon-note">
        &epsilon; (epsilon) measures how much the published values can reveal about any single
        patient: the higher it is, the less noise protects them. Each fresh value spends &epsilon;;
        resending a published value spends nothing.
      </p>
      <a
        class="docs-link"
        :href="PRIVACY_BUDGET_HELP_URL"
        target="_blank"
        rel="noopener noreferrer"
      >
        How the privacy budget works
        <i class="bi bi-box-arrow-up-right"></i>
      </a>

      <template v-if="sendOn">
        <div class="values-header">
          <h6 class="mb-0">Values to refresh</h6>
          <div class="form-check mb-0">
            <input
              id="select-all-values"
              v-model="allTicked"
              class="form-check-input"
              type="checkbox"
              :disabled="selectableValues.length === 0"
            />
            <label class="form-check-label" for="select-all-values">Select all</label>
          </div>
        </div>

        <div class="values-list">
          <div v-for="value in values" :key="rowKey(value)" class="value-row">
            <input
              :id="`refresh-value-${value.checkId ?? 'totals'}`"
              v-model="value.ticked"
              class="form-check-input mt-0"
              type="checkbox"
              :disabled="value.drawDue"
            />
            <label :for="`refresh-value-${value.checkId ?? 'totals'}`" class="value-label">
              <span>{{ value.name }}</span>
              <span
                v-if="value.drawDue"
                class="badge text-bg-light text-muted ms-2"
                title="New check, scheduled refresh or refresh already requested"
              >
                always refreshed
              </span>
              <span class="value-epsilon ms-auto"
                >&epsilon; {{ formatEpsilon(value.epsilon) }}</span
              >
            </label>
          </div>
        </div>

        <p class="values-note">
          Unticked values resend their last published value. Fresh values are drawn when the report
          is generated and spend privacy budget.
        </p>
      </template>
    </div>
  </BaseModal>
</template>

<script setup>
  import { computed, ref, watch } from 'vue';
  import BaseModal from '@/components/BaseModal.vue';
  import { noiseRefreshService } from '@/services/noiseRefreshService.js';
  import { notificationService } from '@/services/notificationService.js';
  import { serverService } from '@/services/serverService.js';
  import { settingsService } from '@/services/settingsService.js';

  /** User documentation page explaining the privacy budget and how to choose epsilon. */
  const PRIVACY_BUDGET_HELP_URL =
    'https://fdqf.bbmri-eric.eu/user/privacy-configuration#choosing-epsilon';

  const props = defineProps({
    show: {
      type: Boolean,
      default: false,
    },
  });

  const emit = defineEmits(['close', 'confirm']);

  const plan = ref(null);
  const loading = ref(false);
  const submitting = ref(false);
  const error = ref(null);
  const servers = ref(null);
  const automaticReporting = ref(true);
  const sendRequested = ref(true);

  const values = computed(() => plan.value?.values ?? []);

  const activeServerNames = computed(() =>
    (servers.value ?? [])
      .filter((server) => server.status === 'ACTIVE')
      .map((server) => server.name)
  );

  const hasActiveServer = computed(() => activeServerNames.value.length > 0);

  const sendForcedOff = computed(() => servers.value !== null && !hasActiveServer.value);

  const sendOn = computed(() => !sendForcedOff.value && sendRequested.value);

  const sendToggle = computed({
    get: () => sendOn.value,
    set: (checked) => {
      sendRequested.value = checked;
    },
  });

  const additionalBudget = computed(() =>
    sendOn.value
      ? values.value.reduce(
          (sum, value) => (value.ticked || value.drawDue ? sum + value.epsilon : sum),
          0
        )
      : 0
  );

  const selectableValues = computed(() => values.value.filter((value) => !value.drawDue));

  const allTicked = computed({
    get: () => selectableValues.value.every((value) => value.ticked),
    set: (ticked) => selectableValues.value.forEach((value) => (value.ticked = ticked)),
  });

  const formatEpsilon = (value) => Number(value).toFixed(3);

  const rowKey = (value) => value.checkId ?? 'totals';

  const loadServers = async () => {
    try {
      servers.value = await serverService.getAll();
    } catch (err) {
      console.error('Failed to load the central servers:', err);
    }
  };

  const loadAutomaticReporting = async () => {
    try {
      const settings = await settingsService.get();
      automaticReporting.value = settings?.automaticReporting !== false;
    } catch (err) {
      console.error('Failed to load the settings:', err);
    }
  };

  const loadPlan = async () => {
    loading.value = true;
    error.value = null;
    plan.value = null;
    servers.value = null;
    try {
      const [data] = await Promise.all([
        noiseRefreshService.getPlan(),
        loadServers(),
        loadAutomaticReporting(),
      ]);
      sendRequested.value = automaticReporting.value;
      plan.value = {
        ...data,
        values: (data.values ?? []).map((value) => ({ ...value, ticked: true })),
      };
    } catch (err) {
      console.error('Failed to load the noise refresh plan:', err);
      error.value =
        err.response?.data?.detail || 'Unable to load the privacy budget plan. Please try again.';
    } finally {
      loading.value = false;
    }
  };

  watch(
    () => props.show,
    (show) => {
      if (show) {
        loadPlan();
      }
    },
    { immediate: true }
  );

  /** Check rows the admin actively refreshed: ticked and not redrawn by the schedule anyway. */
  const manualCheckRows = () =>
    values.value.filter((value) => value.checkId !== null && !value.drawDue && value.ticked);

  const totalsTicked = () => values.value.some((value) => value.checkId === null && value.ticked);

  const handleConfirm = async () => {
    if (!sendOn.value) {
      emit('confirm', false);
      return;
    }
    const manual = manualCheckRows();
    const includeTotals = totalsTicked();
    if (manual.length === 0 && !includeTotals) {
      emit('confirm', true);
      return;
    }
    submitting.value = true;
    try {
      await noiseRefreshService.refresh({
        checkIds: manual.flatMap((value) => value.checkIds ?? [value.checkId]),
        includeTotals,
      });
      emit('confirm', true);
    } catch (err) {
      console.error('Failed to request the noise refresh:', err);
      notificationService.error(
        'Refresh Failed',
        err.response?.data?.detail || 'Unable to request the noise refresh. Please try again.'
      );
    } finally {
      submitting.value = false;
    }
  };
</script>

<style scoped>
  .send-switch {
    margin-bottom: var(--spacing-sm);
  }

  .dialog-status {
    display: flex;
    align-items: center;
    color: var(--color-gray-600);
    padding: var(--spacing-md) 0;
  }

  .budget-line {
    margin-bottom: var(--spacing-sm);
  }

  .epsilon-note {
    margin-bottom: var(--spacing-xs);
    font-size: 0.875rem;
    color: var(--color-gray-600);
  }

  .docs-link {
    color: var(--color-primary);
    text-decoration: none;
    display: inline-flex;
    align-items: center;
    gap: 0.375rem;
    font-size: 0.875rem;
    margin-top: var(--spacing-xs);
  }

  .docs-link:hover {
    text-decoration: underline;
  }

  .values-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: var(--spacing-md);
    margin: var(--spacing-md) 0 var(--spacing-sm) 0;
  }

  .values-list {
    max-height: 45vh;
    overflow-y: auto;
    border: 1px solid var(--color-gray-200);
    border-radius: var(--radius-md);
    padding: var(--spacing-sm);
  }

  .value-row {
    display: flex;
    align-items: center;
    gap: var(--spacing-sm);
    padding: var(--spacing-xs) var(--spacing-sm);
  }

  .value-label {
    display: flex;
    align-items: center;
    flex: 1;
    cursor: pointer;
  }

  .value-epsilon {
    color: var(--color-gray-600);
    white-space: nowrap;
  }

  .values-note {
    margin: var(--spacing-md) 0 0 0;
    font-size: 0.875rem;
  }
</style>
