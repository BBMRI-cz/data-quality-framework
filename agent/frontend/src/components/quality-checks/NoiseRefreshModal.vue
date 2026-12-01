<template>
  <BaseModal
    :show="true"
    title="Refresh published values"
    subtitle="Fresh differential privacy noise for the selected values"
    icon="bi bi-arrow-repeat"
    :loading="refreshing"
    :save-disabled="!preview"
    :save-button-props="{
      text: refreshing ? 'Refreshing...' : 'Refresh values',
      icon: 'bi-arrow-repeat',
    }"
    @close="$emit('close')"
    @save="handleConfirm"
  >
    <div v-if="previewLoading" class="preview-status">
      <span class="spinner-border spinner-border-sm me-2" role="status" aria-hidden="true"></span>
      Calculating the cost of the refresh...
    </div>

    <div v-else-if="error" class="preview-error">
      <p class="mb-2">{{ error }}</p>
      <button type="button" class="btn btn-secondary btn-sm" @click="loadPreview">
        <i class="bi bi-arrow-clockwise me-1"></i>
        Retry
      </button>
    </div>

    <div v-else-if="preview" class="preview-content">
      <dl class="preview-list">
        <dt>{{ preview.releaseCount }}</dt>
        <dd>value(s) will get fresh noise with the next report</dd>
        <dt class="epsilon">{{ preview.epsilonCost.toFixed(3) }}</dt>
        <dd>ε this refresh will spend</dd>
        <dt class="epsilon">{{ preview.epsilonSpentLast365Days.toFixed(3) }}</dt>
        <dd>ε spent by all recorded draws in the last 365 days</dd>
      </dl>
      <div class="preview-note">
        <i class="bi bi-info-circle me-2"></i>
        Fresh values are sent with the next report. At most one fresh draw per value per day; values
        drawn today are not redrawn.
      </div>
    </div>
  </BaseModal>
</template>

<script setup>
  import { onMounted, ref } from 'vue';
  import BaseModal from '@/components/BaseModal.vue';
  import { noiseRefreshService } from '@/services/noiseRefreshService.js';
  import { notificationService } from '@/services/notificationService.js';

  const props = defineProps({
    checkIds: {
      type: Array,
      required: true,
    },
    includeTotals: {
      type: Boolean,
      default: false,
    },
  });

  const emit = defineEmits(['close']);

  const preview = ref(null);
  const previewLoading = ref(false);
  const refreshing = ref(false);
  const error = ref(null);

  const requestPayload = () => ({
    checkIds: props.checkIds,
    includeTotals: props.includeTotals,
  });

  const errorMessage = (err, fallback) => err.response?.data?.detail || fallback;

  const loadPreview = async () => {
    previewLoading.value = true;
    error.value = null;
    try {
      preview.value = await noiseRefreshService.preview(requestPayload());
    } catch (err) {
      console.error('Failed to load the noise refresh preview:', err);
      preview.value = null;
      error.value = errorMessage(err, 'Unable to calculate the cost of the refresh.');
    } finally {
      previewLoading.value = false;
    }
  };

  const handleConfirm = async () => {
    refreshing.value = true;
    try {
      await noiseRefreshService.refresh(requestPayload());
      notificationService.success(
        'Noise Refresh Requested',
        'The selected published values will be redrawn with the next report.'
      );
      emit('close');
    } catch (err) {
      console.error('Failed to request a noise refresh:', err);
      notificationService.error(
        'Refresh Failed',
        errorMessage(err, 'Unable to request the noise refresh. Please try again.')
      );
    } finally {
      refreshing.value = false;
    }
  };

  onMounted(loadPreview);
</script>

<style scoped>
  .preview-status {
    display: flex;
    align-items: center;
    color: var(--color-gray-600);
    padding: var(--spacing-md) 0;
  }

  .preview-list {
    margin: 0 0 var(--spacing-md) 0;
  }

  .preview-list dt {
    font-size: 1.5rem;
    font-weight: 700;
    color: var(--color-gray-800);
  }

  .preview-list dt.epsilon {
    color: var(--color-primary);
  }

  .preview-list dd {
    margin: 0 0 var(--spacing-md) 0;
    color: var(--color-gray-600);
    font-size: 0.875rem;
  }

  .preview-note {
    background: #dbeafe;
    border: 1px solid #93c5fd;
    color: #1e40af;
    border-radius: var(--radius-md);
    padding: var(--spacing-sm) var(--spacing-md);
    font-size: 0.875rem;
  }

  .preview-error {
    color: var(--color-danger);
  }
</style>
