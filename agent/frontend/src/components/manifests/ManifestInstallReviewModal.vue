<template>
  <BaseModal
    :show="show"
    :title="modalTitle"
    size="xl"
    icon="bi bi-shield-check"
    :loading="installing"
    :save-button-props="{ text: installButtonText, icon: 'bi bi-download' }"
    @close="emit('close')"
    @save="emit('confirm')"
  >
    <template v-if="changes">
      <p class="mb-1">{{ installedLine }}</p>
      <p class="review-summary text-muted mb-3">{{ summaryLine }}</p>

      <div
        v-for="(check, index) in changeCards"
        :key="`${check.status}-${index}`"
        class="check-card card border-0 shadow-sm mb-3"
      >
        <div class="card-header bg-white border-bottom py-2">
          <span class="fw-medium">{{ check.name }}</span>
          <span class="badge ms-2" :class="STATUS_BADGES[check.status]">
            {{ STATUS_LABELS[check.status] }}
          </span>
          <span v-if="check.type" class="badge bg-secondary ms-1">{{ check.type }}</span>
        </div>
        <div class="card-body">
          <div
            v-if="check.warnings?.length > 0"
            class="alert alert-warning py-2 small mb-2"
            role="alert"
          >
            <div v-for="(warning, warningIndex) in check.warnings" :key="warningIndex">
              <i class="bi bi-exclamation-triangle me-1"></i>{{ warning }}
            </div>
          </div>
          <div v-if="check.status === 'CHANGED'" class="row g-3">
            <div class="col-12 col-lg-6">
              <span class="query-label">Installed query</span>
              <CodeViewer :code="check.installedQuery" :language="check.type" />
            </div>
            <div class="col-12 col-lg-6">
              <span class="query-label">New query</span>
              <CodeViewer :code="check.query" :language="check.type" />
            </div>
          </div>
          <template v-else>
            <span class="query-label">{{ queryLabelFor(check) }}</span>
            <CodeViewer :code="queryFor(check)" :language="check.type" />
          </template>
        </div>
      </div>

      <details v-if="cleanUnchangedChecks.length > 0" class="unchanged-details mb-3">
        <summary>{{ cleanUnchangedChecks.length }} unchanged checks</summary>
        <ul class="mb-0">
          <li v-for="(check, index) in cleanUnchangedChecks" :key="`unchanged-${index}`">
            {{ check.name }}
          </li>
        </ul>
      </details>

      <p class="review-note text-muted small mb-0">
        The agent installs exactly the checks shown here. Warnings point to queries that deserve a
        closer look; they do not block the install.
      </p>
    </template>
  </BaseModal>
</template>

<script setup>
  import { computed } from 'vue';
  import BaseModal from '@/components/BaseModal.vue';
  import CodeViewer from '@/components/CodeViewer.vue';

  /** Review dialog listing how a manifest version differs from the installed checks. */
  const STATUS_LABELS = {
    ADDED: 'Added',
    CHANGED: 'Changed',
    REMOVED: 'Removed',
    UNCHANGED: 'Unchanged',
  };

  const STATUS_BADGES = {
    ADDED: 'text-bg-success',
    CHANGED: 'text-bg-warning',
    REMOVED: 'text-bg-secondary',
    UNCHANGED: 'text-bg-secondary',
  };

  const props = defineProps({
    show: {
      type: Boolean,
      default: false,
    },
    changes: {
      type: Object,
      default: null,
    },
    installing: {
      type: Boolean,
      default: false,
    },
  });

  const emit = defineEmits(['close', 'confirm']);

  const checks = computed(() => props.changes?.checks || []);
  const addedChecks = computed(() => filterByStatus('ADDED'));
  const changedChecks = computed(() => filterByStatus('CHANGED'));
  const removedChecks = computed(() => filterByStatus('REMOVED'));
  const unchangedChecks = computed(() => filterByStatus('UNCHANGED'));
  const cleanUnchangedChecks = computed(() => unchangedChecks.value.filter(isClean));

  const changeCards = computed(() => [
    ...addedChecks.value,
    ...changedChecks.value,
    ...removedChecks.value,
    ...unchangedChecks.value.filter((check) => !isClean(check)),
  ]);

  const modalTitle = computed(() =>
    props.changes ? `Review v${props.changes.version} of "${props.changes.name}"` : 'Review Version'
  );

  const installedLine = computed(() =>
    props.changes?.installedVersion != null
      ? `Installed now: v${props.changes.installedVersion}`
      : 'Not installed yet'
  );

  const summaryLine = computed(() => {
    const added = addedChecks.value.length;
    const changed = changedChecks.value.length;
    const removed = removedChecks.value.length;
    const unchanged = unchangedChecks.value.length;
    return `${added} added · ${changed} changed · ${removed} removed · ${unchanged} unchanged`;
  });

  const installButtonText = computed(() => `Install v${props.changes?.version ?? ''}`);

  function filterByStatus(status) {
    return checks.value.filter((check) => check.status === status);
  }

  function isClean(check) {
    return !(check.warnings?.length > 0);
  }

  function queryFor(check) {
    return check.status === 'REMOVED' ? check.installedQuery : check.query;
  }

  function queryLabelFor(check) {
    return check.status === 'REMOVED' ? 'Installed query (will be removed)' : 'Query';
  }
</script>

<style scoped>
  .review-summary {
    font-size: 0.9rem;
  }

  .check-card .card-header {
    display: flex;
    align-items: center;
  }

  .query-label {
    display: block;
    font-size: 0.75rem;
    font-weight: 600;
    color: var(--color-gray-500);
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }

  .unchanged-details summary {
    cursor: pointer;
    font-weight: 600;
  }

  .unchanged-details ul {
    margin-top: var(--spacing-xs);
    padding-left: var(--spacing-lg);
  }
</style>
