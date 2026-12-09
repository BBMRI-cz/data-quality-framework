<template>
  <div class="table-responsive">
    <table class="table table-sm align-middle">
      <thead>
        <tr>
          <th>Field</th>
          <th>Value</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="entry in entries" :key="entry.key">
          <td :title="entry.key">
            <div>{{ entry.label }}</div>
            <div class="small text-muted">{{ entry.key }}</div>
          </td>
          <td>
            <span v-if="entry.empty" class="text-muted">—</span>
            <span v-else>{{ entry.value }}</span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup>
  import { computed } from 'vue';
  import { flatEntries } from '@/utils/patientData.js';

  const props = defineProps({
    data: {
      type: Object,
      required: true,
    },
  });

  const entries = computed(() => flatEntries(props.data));
</script>
