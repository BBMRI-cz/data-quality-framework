<template>
  <BaseModal
    :show="show"
    title="Generate report"
    subtitle="Choose which published values get fresh noise"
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
      <p class="budget-line">
        Privacy budget consumed (last 365 days):
        <strong>&epsilon; {{ formatEpsilon(plan.epsilonSpentLast365Days) }}</strong>
      </p>
      <p class="budget-line">
        Additional budget for this report:
        <strong>&epsilon; {{ formatEpsilon(additionalBudget) }}</strong>
      </p>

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
            <span class="value-epsilon ms-auto">&epsilon; {{ formatEpsilon(value.epsilon) }}</span>
          </label>
        </div>
      </div>

      <p class="values-note">
        Unticked values resend their last published value. Fresh values are drawn when the report is
        generated and spend privacy budget.
      </p>
    </div>
  </BaseModal>
</template>

<script setup>
  import { computed, ref, watch } from 'vue';
  import BaseModal from '@/components/BaseModal.vue';
  import { noiseRefreshService } from '@/services/noiseRefreshService.js';
  import { notificationService } from '@/services/notificationService.js';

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

  const values = computed(() => plan.value?.values ?? []);

  const additionalBudget = computed(() =>
    values.value.reduce(
      (sum, value) => (value.ticked || value.drawDue ? sum + value.epsilon : sum),
      0
    )
  );

  const selectableValues = computed(() => values.value.filter((value) => !value.drawDue));

  const allTicked = computed({
    get: () => selectableValues.value.every((value) => value.ticked),
    set: (ticked) => selectableValues.value.forEach((value) => (value.ticked = ticked)),
  });

  const formatEpsilon = (value) => Number(value).toFixed(3);

  const rowKey = (value) => value.checkId ?? 'totals';

  const loadPlan = async () => {
    loading.value = true;
    error.value = null;
    plan.value = null;
    try {
      const data = await noiseRefreshService.getPlan();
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
    const manual = manualCheckRows();
    const includeTotals = totalsTicked();
    if (manual.length === 0 && !includeTotals) {
      emit('confirm');
      return;
    }
    submitting.value = true;
    try {
      await noiseRefreshService.refresh({
        checkIds: manual.flatMap((value) => value.checkIds ?? [value.checkId]),
        includeTotals,
      });
      emit('confirm');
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
  .dialog-status {
    display: flex;
    align-items: center;
    color: var(--color-gray-600);
    padding: var(--spacing-md) 0;
  }

  .budget-line {
    margin-bottom: var(--spacing-sm);
  }

  .values-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: var(--spacing-md);
    margin: var(--spacing-md) 0 var(--spacing-sm) 0;
  }

  .values-list {
    max-height: 320px;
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
