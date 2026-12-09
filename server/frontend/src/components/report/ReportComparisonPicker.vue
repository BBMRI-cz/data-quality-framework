<template>
  <div class="card border-0 shadow-sm mb-4">
    <div class="card-header bg-white border-bottom py-3">
      <h5 class="mb-0 fw-semibold">
        <i class="bi bi-arrow-left-right text-primary me-2"></i>
        Compare with an earlier report
      </h5>
    </div>
    <div class="card-body p-4">
      <select
        v-model="selected"
        class="form-select"
        aria-label="Compare with an earlier report"
        :disabled="reports.length === 0"
      >
        <option v-if="reports.length === 0" value="">No earlier reports from this agent</option>
        <template v-else>
          <option value="">No comparison</option>
          <option v-for="report in reports" :key="report.id" :value="String(report.id)">
            Report {{ report.id }} · {{ formatDateShort(report.timestamp) }}
            {{ formatTime(report.timestamp) }}
          </option>
        </template>
      </select>

      <div v-if="loading" class="text-muted small mt-3 d-flex align-items-center gap-2">
        <span class="spinner-border spinner-border-sm" role="status" aria-hidden="true"></span>
        Loading comparison...
      </div>

      <template v-else-if="baseline && comparison">
        <div class="mt-3 d-flex align-items-center flex-wrap gap-2">
          <span>
            Compared with the report from {{ formatDateShort(baseline.timestamp) }}
            {{ formatTime(baseline.timestamp) }}:
          </span>
          <span class="badge bg-success">{{ comparison.summary.improved }} improved</span>
          <span class="badge bg-danger">{{ comparison.summary.worsened }} worsened</span>
          <span class="badge bg-secondary">{{ comparison.summary.unchanged }} unchanged</span>
          <span class="badge bg-info text-dark">{{ comparison.summary.new }} new</span>
        </div>
        <div class="mt-2">
          Total patients: {{ formatPatients(baseline.totalPatients) }} →
          {{ formatPatients(currentTotalPatients) }}
        </div>
        <div v-if="comparison.missing.length" class="text-muted small mt-2">
          Not in this report: {{ missingNames }}
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
  import { computed } from 'vue';
  import { formatDateShort, formatTime } from '@/utils/dateUtils.js';

  const props = defineProps({
    reports: {
      type: Array,
      required: true,
    },
    modelValue: {
      type: String,
      default: '',
    },
    baseline: {
      type: Object,
      default: null,
    },
    comparison: {
      type: Object,
      default: null,
    },
    currentTotalPatients: {
      type: Number,
      default: null,
    },
    loading: {
      type: Boolean,
      default: false,
    },
    checkName: {
      type: Function,
      required: true,
    },
  });

  const emit = defineEmits(['update:modelValue']);

  const selected = computed({
    get: () => props.modelValue,
    set: (value) => emit('update:modelValue', value),
  });

  const missingNames = computed(() => props.comparison.missing.map(props.checkName).join(', '));

  function formatPatients(value) {
    return value == null ? 'N/A' : value;
  }
</script>
