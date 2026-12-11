<template>
  <div class="fhir-bundle-view">
    <div class="card mb-3">
      <div class="card-header">Patient</div>
      <div class="card-body">
        <table v-if="patientRows.length > 0" class="table table-sm mb-0">
          <tbody>
            <tr v-for="row in patientRows" :key="row.label">
              <th scope="row" class="w-25">{{ row.label }}</th>
              <td>{{ row.value }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="text-muted mb-0">No Patient resource in the response.</p>
      </div>
    </div>

    <p class="text-muted small mb-2">{{ totalLabel }}</p>

    <div v-for="group in groups" :key="group.type" class="card mb-2">
      <button
        type="button"
        class="card-header text-start fhir-group-toggle"
        :aria-expanded="String(openTypes[group.type] === true)"
        @click="toggleGroup(group.type)"
      >
        <i
          class="bi me-1"
          :class="openTypes[group.type] ? 'bi-caret-down-fill' : 'bi-caret-right-fill'"
        ></i>
        {{ group.type }} ({{ group.resources.length }})
      </button>
      <div v-if="openTypes[group.type]" class="table-responsive">
        <table class="table table-sm mb-0">
          <thead>
            <tr>
              <th aria-label="Expand"></th>
              <th>Code</th>
              <th>System</th>
              <th>Date</th>
              <th>Status</th>
              <th>Value</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="(resource, index) in group.resources" :key="index">
              <tr>
                <td>
                  <button
                    type="button"
                    class="fhir-row-toggle"
                    :aria-expanded="String(isRowOpen(group.type, index))"
                    :aria-label="isRowOpen(group.type, index) ? 'Collapse' : 'Expand'"
                    @click="toggleRow(group.type, index)"
                  >
                    <i
                      class="bi"
                      :class="
                        isRowOpen(group.type, index) ? 'bi-caret-down-fill' : 'bi-caret-right-fill'
                      "
                    ></i>
                  </button>
                </td>
                <td v-for="field in ROW_FIELDS" :key="field">
                  <span :class="{ 'text-muted': !summary(group.type, index)[field] }">
                    {{ summary(group.type, index)[field] || '—' }}
                  </span>
                </td>
              </tr>
              <tr v-if="isRowOpen(group.type, index)">
                <td :colspan="6" class="fhir-row-json">
                  <JsonTree :data="resource" :expand-depth="2" />
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
  import { computed, reactive } from 'vue';
  import JsonTree from '@/components/patient/JsonTree.vue';
  import { groupBundle, patientSummary, resourceSummary } from '@/utils/patientData.js';

  const props = defineProps({
    data: {
      type: Object,
      required: true,
    },
  });

  const grouped = computed(() => groupBundle(props.data));
  const patientRows = computed(() => patientSummary(grouped.value.patient));
  const groups = computed(() => grouped.value.groups);
  const totalLabel = computed(() => {
    const total = grouped.value.total;
    return `${total} resource${total === 1 ? '' : 's'}`;
  });

  const ROW_FIELDS = ['code', 'system', 'date', 'status', 'value'];

  function summary(type, index) {
    const group = groups.value.find((entry) => entry.type === type);
    return resourceSummary(group.resources[index]);
  }

  const openTypes = reactive({});
  const openRows = reactive({});

  function toggleGroup(type) {
    openTypes[type] = !openTypes[type];
  }

  function isRowOpen(type, index) {
    return openRows[`${type}-${index}`] === true;
  }

  function toggleRow(type, index) {
    const key = `${type}-${index}`;
    openRows[key] = !openRows[key];
  }
</script>

<style scoped>
  .fhir-group-toggle {
    background: none;
    border: none;
    font-weight: 600;
    width: 100%;
  }

  .fhir-row-toggle {
    border: none;
    background: none;
    padding: 0;
    color: var(--color-gray-500);
    cursor: pointer;
  }

  .fhir-row-toggle:hover {
    color: var(--color-gray-700);
  }

  .fhir-row-json {
    background: var(--bg-hover);
  }
</style>
