<template>
  <div class="json-tree-node">
    <div v-if="isContainer" class="json-tree-row">
      <button
        type="button"
        class="json-tree-toggle"
        :aria-expanded="String(expanded)"
        :aria-label="expanded ? 'Collapse' : 'Expand'"
        @click="expanded = !expanded"
      >
        <i class="bi" :class="expanded ? 'bi-caret-down-fill' : 'bi-caret-right-fill'"></i>
      </button>
      <span v-if="name !== null" class="json-tree-key">{{ name }}:</span>
      <span class="json-tree-summary">{{ summary }}</span>
    </div>
    <div v-if="isContainer && expanded" class="json-tree-children">
      <JsonTree
        v-for="child in children"
        :key="child.name"
        :name="child.name"
        :data="child.value"
        :depth="depth + 1"
        :expand-depth="expandDepth"
      />
    </div>
    <div v-if="!isContainer" class="json-tree-row">
      <span class="json-tree-spacer" aria-hidden="true"></span>
      <span v-if="name !== null" class="json-tree-key">{{ name }}:</span>
      <span :class="['json-tree-value', valueClass]">{{ displayValue }}</span>
    </div>
  </div>
</template>

<script setup>
  import { computed, ref } from 'vue';

  const props = defineProps({
    data: {
      type: null,
      default: null,
    },
    name: {
      type: String,
      default: null,
    },
    depth: {
      type: Number,
      default: 0,
    },
    expandDepth: {
      type: Number,
      default: 1,
    },
  });

  const expanded = ref(props.depth < props.expandDepth);

  const isContainer = computed(() => props.data !== null && typeof props.data === 'object');
  const isArray = computed(() => Array.isArray(props.data));

  const children = computed(() => {
    if (!isContainer.value) {
      return [];
    }
    if (isArray.value) {
      return props.data.map((value, index) => ({ name: String(index), value }));
    }
    return Object.entries(props.data).map(([name, value]) => ({ name, value }));
  });

  const summary = computed(() => {
    const count = children.value.length;
    if (isArray.value) {
      return `[…] ${count} ${count === 1 ? 'item' : 'items'}`;
    }
    return `{…} ${count} ${count === 1 ? 'key' : 'keys'}`;
  });

  const valueClass = computed(() => {
    if (props.data === null) {
      return 'json-null';
    }
    if (typeof props.data === 'string') {
      return 'json-string';
    }
    if (typeof props.data === 'number') {
      return 'json-number';
    }
    if (typeof props.data === 'boolean') {
      return 'json-boolean';
    }
    return '';
  });

  const displayValue = computed(() => {
    if (typeof props.data === 'string') {
      return JSON.stringify(props.data);
    }
    return String(props.data);
  });
</script>

<style scoped>
  .json-tree-node {
    font-family: var(--font-mono), monospace;
    font-size: 0.85rem;
  }

  .json-tree-row {
    display: flex;
    align-items: baseline;
    gap: 0.35rem;
    white-space: pre-wrap;
    word-break: break-all;
  }

  .json-tree-children {
    padding-left: 1.25rem;
  }

  .json-tree-toggle,
  .json-tree-spacer {
    flex: 0 0 1rem;
    width: 1rem;
  }

  .json-tree-toggle {
    border: none;
    background: none;
    padding: 0;
    color: var(--color-gray-500);
    cursor: pointer;
    line-height: 1;
  }

  .json-tree-toggle:hover {
    color: var(--color-gray-700);
  }

  .json-tree-key {
    color: var(--color-gray-700);
    font-weight: 600;
  }

  .json-tree-summary {
    color: var(--color-gray-500);
  }

  .json-string {
    color: var(--color-success);
  }

  .json-number {
    color: var(--color-primary-dark);
  }

  .json-boolean {
    color: var(--bs-warning-text-emphasis);
  }

  .json-null {
    color: var(--color-gray-400);
    font-style: italic;
  }
</style>
