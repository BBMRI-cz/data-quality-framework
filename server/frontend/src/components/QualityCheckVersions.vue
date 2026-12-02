<template>
  <div class="card border-0 shadow-sm mb-4">
    <div class="card-header bg-white border-bottom py-3">
      <div class="d-flex justify-content-between align-items-center">
        <h5 class="mb-0 fw-semibold">
          <i class="bi bi-clock-history text-primary me-2"></i>
          Version History
        </h5>
        <span class="badge bg-secondary">{{ sortedVersions.length }}</span>
      </div>
    </div>
    <div class="card-body p-4">
      <div v-if="sortedVersions.length === 0" class="text-muted">
        <i class="bi bi-inbox me-1"></i>No versions yet
      </div>
      <ul v-else class="list-group list-group-flush">
        <li
          v-for="version in sortedVersions"
          :key="versionKey(version)"
          class="list-group-item px-0"
        >
          <button
            type="button"
            class="version-toggle"
            :aria-expanded="isExpanded(version) ? 'true' : 'false'"
            :aria-controls="`version-body-${versionKey(version)}`"
            @click="toggleVersion(version)"
          >
            <span class="d-flex align-items-center gap-2 flex-wrap text-start">
              <span class="badge bg-primary">v{{ version.version }}</span>
              <span class="badge bg-secondary">{{ formatQueryType(version.type) }}</span>
              <span v-if="version.version === latestVersionNumber" class="badge bg-success">
                Current
              </span>
              <span class="text-muted small font-monospace">{{ version.hash }}</span>
            </span>
            <i
              class="bi flex-shrink-0"
              :class="isExpanded(version) ? 'bi-chevron-up' : 'bi-chevron-down'"
              :title="isExpanded(version) ? 'Collapse' : 'Expand'"
            ></i>
          </button>
          <div v-if="isExpanded(version)" :id="`version-body-${versionKey(version)}`">
            <CodeViewer v-if="version.query" :code="version.query" :language="version.type" />
            <div v-else class="mt-2 text-muted small">
              <i class="bi bi-dash-circle me-1"></i>No query body stored
            </div>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
  import { computed, reactive, defineAsyncComponent } from 'vue';
  import { formatQueryType } from '@/utils/queryTypeUtils.js';

  const CodeViewer = defineAsyncComponent(() => import('./CodeViewer.vue'));

  /**
   * Collapsible history of quality check versions. Each version starts
   * collapsed and can be expanded to show its query; the newest version is
   * marked as current.
   */
  const props = defineProps({
    versions: {
      type: Array,
      default: () => [],
    },
  });

  const expandedIds = reactive(new Set());

  const sortedVersions = computed(() => [...props.versions].sort((a, b) => b.version - a.version));

  const latestVersionNumber = computed(() =>
    sortedVersions.value.length > 0 ? sortedVersions.value[0].version : null
  );

  const versionKey = (version) => version.id ?? `v${version.version}`;

  const isExpanded = (version) => expandedIds.has(versionKey(version));

  const toggleVersion = (version) => {
    const key = versionKey(version);
    if (expandedIds.has(key)) {
      expandedIds.delete(key);
    } else {
      expandedIds.add(key);
    }
  };
</script>

<style scoped>
  .font-monospace {
    font-family: var(--font-mono), monospace;
    font-size: 0.875rem;
  }

  /* Full-width row that toggles a version's query */
  .version-toggle {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: var(--spacing-md);
    width: 100%;
    padding: var(--spacing-sm) 0;
    background: none;
    border: none;
    text-align: start;
    cursor: pointer;
    color: inherit;
  }

  .version-toggle:hover {
    color: var(--color-primary);
  }

  .version-toggle:focus-visible {
    outline: 2px solid var(--color-primary);
    outline-offset: 2px;
    border-radius: var(--radius-sm);
  }
</style>
