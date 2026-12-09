<template>
  <div class="card border-0 shadow-sm mb-4">
    <div class="card-header bg-white border-bottom py-3">
      <h5 class="mb-0 fw-semibold">
        <i class="bi bi-arrow-left-right text-primary me-2"></i>
        Compare with an earlier report
      </h5>
    </div>
    <div class="card-body p-4">
      <div ref="rootRef" class="position-relative">
        <button
          type="button"
          class="form-select text-start"
          :disabled="reports.length === 0"
          aria-label="Compare with an earlier report"
          aria-haspopup="listbox"
          :aria-expanded="open ? 'true' : 'false'"
          @click="toggleDropdown"
        >
          {{ toggleLabel }}
        </button>
        <ul
          v-if="open"
          ref="panelRef"
          class="list-group shadow comparison-panel"
          role="listbox"
          aria-label="Earlier reports from this agent"
          @scroll="onPanelScroll"
        >
          <li role="none">
            <button
              type="button"
              class="list-group-item list-group-item-action"
              :class="{ active: !modelValue }"
              role="option"
              :aria-selected="modelValue ? 'false' : 'true'"
              @click="select('')"
            >
              No comparison
            </button>
          </li>
          <li v-for="report in reports" :key="report.id" role="none">
            <button
              type="button"
              class="list-group-item list-group-item-action"
              :class="{ active: isSelected(report) }"
              role="option"
              :aria-selected="isSelected(report) ? 'true' : 'false'"
              @click="select(String(report.id))"
            >
              {{ reportLabel(report) }}
            </button>
          </li>
          <li v-if="loadingMore" class="list-group-item text-muted small">
            <span
              class="spinner-border spinner-border-sm me-2"
              role="status"
              aria-hidden="true"
            ></span>
            Loading more…
          </li>
        </ul>
      </div>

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
  import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
  import { formatDateShort, formatTime } from '@/utils/dateUtils.js';

  const SCROLL_THRESHOLD_PX = 24;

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
    hasMore: {
      type: Boolean,
      default: false,
    },
    loadingMore: {
      type: Boolean,
      default: false,
    },
    checkName: {
      type: Function,
      required: true,
    },
  });

  const emit = defineEmits(['update:modelValue', 'load-more']);

  const rootRef = ref(null);
  const panelRef = ref(null);
  const open = ref(false);

  const selected = computed({
    get: () => props.modelValue,
    set: (value) => emit('update:modelValue', value),
  });

  const missingNames = computed(() => props.comparison.missing.map(props.checkName).join(', '));

  const toggleLabel = computed(() => {
    if (props.reports.length === 0) return 'No earlier reports from this agent';
    const report = props.reports.find((item) => String(item.id) === selected.value);
    if (report) return reportLabel(report);
    if (props.baseline && String(props.baseline.id) === selected.value) {
      return reportLabel(props.baseline);
    }
    return 'No comparison';
  });

  watch([() => props.reports.length, open], () => nextTick(fillViewport));

  onMounted(() => {
    document.addEventListener('click', onDocumentClick);
    document.addEventListener('keydown', onDocumentKeydown);
  });

  onBeforeUnmount(() => {
    document.removeEventListener('click', onDocumentClick);
    document.removeEventListener('keydown', onDocumentKeydown);
  });

  function reportLabel(report) {
    return `Report ${report.id} · ${formatDateShort(report.timestamp)} ${formatTime(
      report.timestamp
    )}`;
  }

  function isSelected(report) {
    return String(report.id) === selected.value;
  }

  function toggleDropdown() {
    if (props.reports.length === 0) return;
    open.value = !open.value;
  }

  function select(value) {
    selected.value = value;
    open.value = false;
  }

  function onPanelScroll(event) {
    const panel = event.target;
    if (panel.scrollTop + panel.clientHeight >= panel.scrollHeight - SCROLL_THRESHOLD_PX) {
      requestMore();
    }
  }

  function fillViewport() {
    const panel = panelRef.value;
    if (open.value && panel && panel.scrollHeight <= panel.clientHeight) {
      requestMore();
    }
  }

  function requestMore() {
    if (props.hasMore && !props.loadingMore) {
      emit('load-more');
    }
  }

  function onDocumentClick(event) {
    if (open.value && rootRef.value && !rootRef.value.contains(event.target)) {
      open.value = false;
    }
  }

  function onDocumentKeydown(event) {
    if (event.key === 'Escape') {
      open.value = false;
    }
  }

  function formatPatients(value) {
    return value == null ? 'N/A' : value;
  }
</script>

<style scoped>
  .comparison-panel {
    position: absolute;
    top: 100%;
    left: 0;
    right: 0;
    z-index: 1000; /* Bootstrap dropdown z-index */
    max-height: 18rem;
    overflow-y: auto;
  }
</style>
