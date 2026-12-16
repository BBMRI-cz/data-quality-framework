<template>
  <div
    id="patientModal"
    ref="modalElement"
    class="modal fade"
    tabindex="-1"
    aria-labelledby="patientModalLabel"
    aria-hidden="true"
  >
    <div class="modal-dialog modal-xl modal-dialog-scrollable" role="document">
      <div class="modal-content">
        <div class="modal-header">
          <h5 id="patientModalLabel" class="modal-title">
            Patient {{ patientId }} Detail
            <span v-if="kindBadge" class="badge text-bg-light text-muted ms-2">{{
              kindBadge
            }}</span>
          </h5>
          <button type="button" class="btn-close" aria-label="Close" @click="_close"></button>
        </div>
        <div class="modal-body">
          <div v-if="loading" class="text-center py-4">
            <div class="spinner-border" role="status">
              <span class="visually-hidden">Loading...</span>
            </div>
            <div class="mt-2">Loading patient data for ID: {{ patientId }}...</div>
          </div>
          <div v-else-if="isNotFound" class="alert alert-warning" role="alert">
            No record was found for patient {{ patientId }} in the data source.
          </div>
          <div v-else-if="error" class="alert alert-danger" role="alert">
            Could not load patient data.
            <div v-if="errorMessage" class="small mt-1">{{ errorMessage }}</div>
          </div>
          <template v-else-if="data !== null">
            <ul class="nav nav-tabs mb-3">
              <li class="nav-item">
                <button
                  type="button"
                  class="nav-link"
                  :class="{ active: activeTab === 'overview' }"
                  @click="activeTab = 'overview'"
                >
                  Overview
                </button>
              </li>
              <li class="nav-item">
                <button
                  type="button"
                  class="nav-link"
                  :class="{ active: activeTab === 'raw' }"
                  @click="activeTab = 'raw'"
                >
                  Raw JSON
                </button>
              </li>
            </ul>
            <template v-if="activeTab === 'overview'">
              <FhirBundleView
                v-if="kind === 'fhir-bundle' || kind === 'fhir-resource'"
                :data="data"
              />
              <FlatRecordView v-else-if="kind === 'flat'" :data="data" />
              <JsonTree v-else :data="data" />
            </template>
            <pre v-else class="patient-raw-json">{{ rawJson }}</pre>
          </template>
        </div>
        <div class="modal-footer">
          <button
            type="button"
            class="btn btn-outline-secondary"
            :disabled="data === null"
            @click="copyJson"
          >
            <i class="bi bi-clipboard me-1"></i>Copy JSON
          </button>
          <button type="button" class="btn btn-secondary" @click="_close">Close</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
  import { computed, nextTick, onMounted, ref } from 'vue';
  import { Modal } from 'bootstrap';
  import FhirBundleView from '@/components/patient/FhirBundleView.vue';
  import FlatRecordView from '@/components/patient/FlatRecordView.vue';
  import JsonTree from '@/components/patient/JsonTree.vue';
  import { notificationService } from '@/services/notificationService.js';
  import { patientService } from '@/services/patientService.js';
  import { detectRecordKind, prettyJson } from '@/utils/patientData.js';

  const props = defineProps({
    patientId: {
      type: String,
      default: '',
    },
  });

  const modalElement = ref(null);
  let modalInstance = null;

  const data = ref(null);
  const loading = ref(false);
  const error = ref(null);
  const activeTab = ref('overview');
  let requestToken = 0;

  const kind = computed(() => (data.value === null ? null : detectRecordKind(data.value)));
  const kindBadge = computed(
    () =>
      ({
        'fhir-bundle': 'FHIR bundle',
        'fhir-resource': 'FHIR resource',
        flat: 'Record',
        json: 'JSON',
      })[kind.value] || ''
  );
  const rawJson = computed(() => (data.value === null ? '' : prettyJson(data.value)));
  const isNotFound = computed(() => error.value?.response?.status === 404);
  const errorMessage = computed(() => {
    const body = error.value?.response?.data;
    if (typeof body === 'string' && body) {
      return body;
    }
    return body?.detail || body?.message || error.value?.message || '';
  });

  async function load(id) {
    const token = ++requestToken;
    data.value = null;
    error.value = null;
    loading.value = true;
    try {
      const result = await patientService.get(id, { skipNotFoundPage: true });
      if (token !== requestToken) {
        return;
      }
      data.value = result;
    } catch (err) {
      if (token !== requestToken) {
        return;
      }
      error.value = err;
    } finally {
      if (token === requestToken) {
        loading.value = false;
      }
    }
  }

  async function _open() {
    if (!modalInstance) {
      return;
    }
    modalInstance.show();
    await nextTick();
    load(props.patientId);
  }

  function _close() {
    requestToken++;
    loading.value = false;
    data.value = null;
    error.value = null;
    activeTab.value = 'overview';
    if (modalInstance) {
      modalInstance.hide();
    }
  }

  async function copyJson() {
    try {
      await window.navigator.clipboard.writeText(rawJson.value);
      notificationService.success('Copied', 'Patient JSON copied to clipboard');
    } catch {
      notificationService.error('Copy failed', 'Could not copy patient JSON to clipboard');
    }
  }

  onMounted(() => {
    modalInstance = new Modal(modalElement.value, {
      backdrop: true,
      keyboard: true,
      focus: true,
    });
  });

  defineExpose({ open: _open, close: _close });
</script>

<style scoped>
  .patient-raw-json {
    font-family: var(--font-mono), monospace;
    font-size: 0.85rem;
    background: var(--bg-hover);
    border: 1px solid var(--color-gray-200);
    border-radius: var(--radius-sm);
    padding: 0.75rem;
    max-height: 60vh;
    overflow: auto;
    text-align: left;
    margin-bottom: 0;
  }
</style>
