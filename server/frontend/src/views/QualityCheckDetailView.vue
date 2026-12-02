<template>
  <div class="container-fluid px-2 px-md-3 py-3 py-md-4">
    <div class="page-shell">
      <!-- Page Header -->
      <PageHeader
        :title="isNew ? 'New Quality Check' : qualityCheck?.name || 'Quality Check Details'"
        :subtitle="isNew ? 'Create a new quality check' : 'Quality Check Details'"
        icon="bi bi-check-square"
      />

      <!-- Back Button / Registration Info -->
      <div class="mb-4 d-flex justify-content-between align-items-center flex-wrap gap-2">
        <button class="btn btn-outline-secondary btn-sm" @click="goBack">
          <i class="bi bi-arrow-left me-2"></i>Back to Quality Checks
        </button>
        <span v-if="!isNew && qualityCheck" class="text-muted small">
          <i class="bi bi-calendar-event me-1"></i>
          Registered {{ formatDate(qualityCheck.registeredAt) }}
        </span>
      </div>

      <!-- Loading State -->
      <div v-if="loading" class="loading-state">
        <div class="spinner-border text-primary" role="status">
          <span class="visually-hidden">Loading quality check...</span>
        </div>
      </div>

      <!-- Error State -->
      <div v-else-if="error" class="alert alert-danger" role="alert">
        <h6 class="alert-heading">Error Loading Quality Check</h6>
        <p class="mb-0">{{ error }}</p>
      </div>

      <!-- Detail View -->
      <div v-else-if="qualityCheck || isNew">
        <!-- Edit Form Card -->
        <div class="card border-0 shadow-sm mb-4">
          <div class="card-header bg-white border-bottom py-3">
            <h5 class="mb-0 fw-semibold">
              <i class="bi bi-pencil text-primary me-2"></i>
              {{
                isNew
                  ? 'Create Quality Check'
                  : authStore.isAdmin
                    ? 'Edit Quality Check'
                    : 'Quality Check'
              }}
            </h5>
          </div>
          <div class="card-body p-4">
            <fieldset :disabled="!authStore.isAdmin">
              <div class="row g-4">
                <!-- Name Field -->
                <div class="col-12">
                  <label class="form-label fw-semibold">Name</label>
                  <input
                    v-model="editForm.name"
                    type="text"
                    class="form-control"
                    :class="{ 'is-invalid': validationErrors.name }"
                    placeholder="Enter check name"
                  />
                  <div v-if="validationErrors.name" class="invalid-feedback">
                    {{ validationErrors.name }}
                  </div>
                </div>

                <!-- Description Field -->
                <div class="col-12">
                  <label class="form-label fw-semibold">Description</label>
                  <textarea
                    v-model="editForm.description"
                    class="form-control"
                    rows="3"
                    placeholder="Enter check description"
                  ></textarea>
                </div>

                <!-- Query Field -->
                <div class="col-12 query-field">
                  <div class="d-flex justify-content-between align-items-end flex-wrap gap-2 mb-1">
                    <label class="form-label fw-semibold mb-0">
                      <i class="bi bi-braces text-primary me-1"></i>Query
                      <span v-if="latestVersion" class="badge bg-primary ms-1">
                        v{{ latestVersion.version }}
                      </span>
                    </label>
                    <div class="d-flex align-items-center gap-2">
                      <span class="text-muted small">Query Type</span>
                      <select
                        v-model="editForm.queryType"
                        class="form-select form-select-sm w-auto"
                      >
                        <option v-for="type in QUERY_TYPES" :key="type" :value="type">
                          {{ formatQueryType(type) }}
                        </option>
                      </select>
                    </div>
                  </div>
                  <FormCodeEditor
                    v-model="editForm.query"
                    :language="editForm.queryType"
                    rows="16"
                    placeholder="Enter the query for this quality check..."
                    :readonly="!authStore.isAdmin || saving"
                    :error="validationErrors.query"
                  />
                  <small v-if="!validationErrors.query" class="form-text text-muted mt-2">
                    <template v-if="isNew">
                      The query is saved as version 1 when you create the quality check.
                    </template>
                    <template v-else-if="latestVersion">
                      <i class="bi bi-info-circle me-1"></i>
                      Saving changes to the query creates version {{ nextVersionNumber }}; existing
                      versions stay immutable.
                    </template>
                    <template v-else>
                      <i class="bi bi-info-circle me-1"></i>
                      Saving a query creates version 1 of this quality check.
                    </template>
                  </small>
                </div>

                <!-- Category Field -->
                <div class="col-12">
                  <label class="form-label fw-semibold">Category</label>
                  <select v-model="editForm.categoryId" class="form-select">
                    <option :value="null">No Category</option>
                    <option v-for="category in categories" :key="category.id" :value="category.id">
                      {{ category.name }}
                    </option>
                  </select>
                </div>

                <!-- Warning Threshold -->
                <div class="col-md-6">
                  <label class="form-label fw-semibold">
                    <i class="bi bi-exclamation-triangle text-warning me-1"></i>
                    Warning Threshold
                  </label>
                  <div class="input-group">
                    <input
                      v-model.number="editForm.warningThreshold"
                      type="number"
                      step="1"
                      min="0"
                      max="100"
                      class="form-control"
                      :class="{ 'is-invalid': validationErrors.warningThreshold }"
                    />
                    <span class="input-group-text">%</span>
                  </div>
                  <div v-if="validationErrors.warningThreshold" class="invalid-feedback d-block">
                    {{ validationErrors.warningThreshold }}
                  </div>
                  <small class="form-text text-muted">
                    Value between 0 and 100 (e.g., 5 for 5%)
                  </small>
                </div>

                <!-- Error Threshold -->
                <div class="col-md-6">
                  <label class="form-label fw-semibold">
                    <i class="bi bi-x-circle text-danger me-1"></i>
                    Error Threshold
                  </label>
                  <div class="input-group">
                    <input
                      v-model.number="editForm.errorThreshold"
                      type="number"
                      step="1"
                      min="0"
                      max="100"
                      class="form-control"
                      :class="{ 'is-invalid': validationErrors.errorThreshold }"
                    />
                    <span class="input-group-text">%</span>
                  </div>
                  <div v-if="validationErrors.errorThreshold" class="invalid-feedback d-block">
                    {{ validationErrors.errorThreshold }}
                  </div>
                  <small class="form-text text-muted">
                    Value between 0 and 100 (e.g., 10 for 10%)
                  </small>
                </div>

                <!-- Keywords Section -->
                <div v-if="!isNew" class="col-12">
                  <label class="form-label fw-semibold"> Keywords </label>
                  <div class="keywords-container">
                    <Badge
                      v-for="keyword in keywords"
                      :key="keyword"
                      :text="keyword"
                      variant="primary"
                      :closable="authStore.isAdmin"
                      @remove="removeKeyword"
                    />
                  </div>
                  <div v-if="authStore.isAdmin" class="keyword-input-container mt-2">
                    <div class="input-group">
                      <input
                        v-model="newKeyword"
                        type="text"
                        class="form-control"
                        placeholder="Add new keyword..."
                        :disabled="saving"
                        @keyup.enter="addKeyword"
                      />
                      <button
                        class="btn btn-primary"
                        type="button"
                        :disabled="!newKeyword.trim() || saving"
                        @click="addKeyword"
                      >
                        <i class="bi bi-plus-lg"></i>
                      </button>
                    </div>
                    <small class="form-text text-muted">
                      Press Enter or click + to add keywords. Changes are saved when you click Save
                      Changes.
                    </small>
                  </div>
                  <div v-if="keywords.length === 0" class="text-muted mt-2">
                    <i class="bi bi-inbox me-1"></i>No keywords added yet
                  </div>
                  <small class="form-text text-muted">
                    Keywords help with NLP-based search and filtering
                  </small>
                </div>
              </div>
            </fieldset>
          </div>
        </div>

        <!-- Action Buttons -->
        <div v-if="authStore.isAdmin" class="action-buttons d-flex gap-3 justify-content-center">
          <button
            class="btn btn-action btn-save"
            :disabled="saving || (!isNew && !hasChanges)"
            @click="saveCheck"
          >
            <span v-if="saving" class="spinner-border spinner-border-sm me-2" role="status"></span>
            <i v-else class="bi bi-check-lg me-2"></i>
            {{ saving ? 'Saving...' : isNew ? 'Create Quality Check' : 'Save Changes' }}
          </button>
          <button
            class="btn btn-action btn-reset"
            :disabled="saving || (!isNew && !hasChanges)"
            @click="resetForm"
          >
            <i class="bi bi-x-circle me-2"></i>
            Reset
          </button>
        </div>

        <!-- Version History (expandable, at the bottom) -->
        <QualityCheckVersions v-if="!isNew" :versions="versions" />
      </div>
    </div>
  </div>
</template>

<script setup>
  import { ref, reactive, computed, onMounted, defineAsyncComponent } from 'vue';
  import { authStore } from '@/stores/authStore.js';
  import { useRoute, useRouter } from 'vue-router';
  import { useHead } from '@unhead/vue';
  import { apiService } from '@/services/apiService.js';
  import { notificationService } from '@/services/notificationService.js';
  import { formatDateLong } from '@/utils/dateUtils.js';
  import { QUERY_TYPES, formatQueryType } from '@/utils/queryTypeUtils.js';
  import PageHeader from '@/components/ui/PageHeader.vue';
  import Badge from '@/components/ui/Badge.vue';
  import QualityCheckVersions from '@/components/QualityCheckVersions.vue';

  const FormCodeEditor = defineAsyncComponent(
    () => import('@/components/forms/FormCodeEditor.vue')
  );

  const route = useRoute();
  const router = useRouter();

  const isNew = computed(() => route.path === '/quality-checks/new');
  const checkId = ref(route.params.id);
  const qualityCheck = ref(null);

  useHead({
    title: computed(() => {
      if (isNew.value) return 'New Quality Check';
      return qualityCheck.value?.name || 'Quality Check Details';
    }),
  });
  const categories = ref([]);
  const loading = ref(!isNew.value);
  const saving = ref(false);
  const error = ref(null);

  const editForm = reactive({
    name: '',
    description: '',
    query: '',
    queryType: 'SQL',
    categoryId: null,
    warningThreshold: 0,
    errorThreshold: 0,
  });

  const validationErrors = reactive({
    name: '',
    query: '',
    warningThreshold: '',
    errorThreshold: '',
  });

  const keywords = ref([]);
  const newKeyword = ref('');

  const versions = ref([]);

  const latestVersion = computed(() =>
    versions.value.reduce(
      (latest, version) => (latest === null || version.version > latest.version ? version : latest),
      null
    )
  );

  const nextVersionNumber = computed(() => (latestVersion.value?.version ?? 0) + 1);

  // The query editor is prefilled with the latest version's query; saving a
  // changed query creates a new immutable version.
  const queryChanged = computed(() => {
    const draft = editForm.query.trim();
    if (!draft) return false;
    return (
      draft !== (latestVersion.value?.query ?? '').trim() ||
      editForm.queryType !== (latestVersion.value?.type ?? 'SQL')
    );
  });

  // Blank queries are rejected by the version endpoint, so clearing an
  // existing query is an invalid edit, not a no-op.
  const queryCleared = computed(() => {
    const baseline = (latestVersion.value?.query ?? '').trim();
    return !!baseline && !editForm.query.trim();
  });

  const hasChanges = computed(() => {
    if (isNew.value) return true;
    if (!qualityCheck.value) return false;
    const originalKeywords = qualityCheck.value.keywords || [];
    const currentKeywords = keywords.value || [];

    // Compare keyword arrays
    const keywordsChanged =
      originalKeywords.length !== currentKeywords.length ||
      !originalKeywords.every((k) => currentKeywords.includes(k));

    return (
      editForm.name !== qualityCheck.value.name ||
      editForm.description !== (qualityCheck.value.description || '') ||
      editForm.categoryId !== (qualityCheck.value.category?.id || null) ||
      editForm.warningThreshold !== qualityCheck.value.warningThreshold ||
      editForm.errorThreshold !== qualityCheck.value.errorThreshold ||
      keywordsChanged ||
      queryChanged.value ||
      queryCleared.value
    );
  });

  const formatDate = formatDateLong;

  const loadQualityCheck = async () => {
    loading.value = true;
    error.value = null;

    try {
      const categoriesData = await apiService.getCategories();
      categories.value =
        categoriesData._embedded?.categories ||
        (Array.isArray(categoriesData) ? categoriesData : []);

      if (isNew.value) {
        return;
      }

      const detailedData = await apiService.getQualityCheck(checkId.value);
      qualityCheck.value = detailedData;

      if (!qualityCheck.value || !qualityCheck.value.id) {
        error.value = 'Quality check not found';
        return;
      }

      // Initialize form
      editForm.name = qualityCheck.value.name || '';
      editForm.description = qualityCheck.value.description || '';
      editForm.categoryId = qualityCheck.value.category?.id || null;
      editForm.warningThreshold = qualityCheck.value.warningThreshold ?? 0;
      editForm.errorThreshold = qualityCheck.value.errorThreshold ?? 0;

      // Initialize keywords and versions
      keywords.value = qualityCheck.value.keywords ? [...qualityCheck.value.keywords] : [];
      versions.value = qualityCheck.value.versions ? [...qualityCheck.value.versions] : [];

      // Prefill the query editor with the latest version's query
      editForm.query = latestVersion.value?.query ?? '';
      editForm.queryType = latestVersion.value?.type ?? 'SQL';
    } catch (err) {
      error.value = err.message || 'Failed to load quality check';
      console.error('Error loading quality check:', err);
    } finally {
      loading.value = false;
    }
  };

  const validate = () => {
    validationErrors.name = '';
    validationErrors.query = '';
    validationErrors.warningThreshold = '';
    validationErrors.errorThreshold = '';

    let isValid = true;

    if (!editForm.name.trim()) {
      validationErrors.name = 'Name is required';
      isValid = false;
    }

    if (queryCleared.value) {
      validationErrors.query =
        'Query cannot be empty. Versions are immutable, so the existing query cannot be removed — restore it or enter a new query.';
      isValid = false;
    }

    if (editForm.warningThreshold < 0 || editForm.warningThreshold > 100) {
      validationErrors.warningThreshold = 'Must be between 0 and 100';
      isValid = false;
    }

    if (editForm.errorThreshold < 0 || editForm.errorThreshold > 100) {
      validationErrors.errorThreshold = 'Must be between 0 and 100';
      isValid = false;
    }

    if (editForm.warningThreshold > editForm.errorThreshold) {
      validationErrors.warningThreshold = 'Warning threshold should be less than error threshold';
      isValid = false;
    }

    return isValid;
  };

  const saveCheck = async () => {
    if (!validate()) return;

    saving.value = true;
    error.value = null;

    try {
      if (isNew.value) {
        const created = await apiService.createQualityCheck({
          name: editForm.name,
          description: editForm.description,
          categoryId: editForm.categoryId,
          warningThreshold: editForm.warningThreshold,
          errorThreshold: editForm.errorThreshold,
        });
        notificationService.success(
          'Quality Check Created',
          'The quality check has been created successfully'
        );

        // Set the check data before navigation, as the router reuses this component instance
        qualityCheck.value = created;
        checkId.value = created.id;
        keywords.value = created.keywords ? [...created.keywords] : [];

        // Submit the draft query as version 1, if one was entered
        if (editForm.query.trim()) {
          try {
            const version = await apiService.createQualityCheckVersion(
              created.id,
              editForm.query.trim(),
              editForm.queryType
            );
            versions.value = version ? [version] : [];
          } catch (err) {
            console.error('Error creating initial version:', err);
            notificationService.error(
              'Query Not Saved',
              err.message ||
                'The quality check was created, but its query could not be saved. Add it on the check page.'
            );
          }
        }

        // Navigate to the edit page where further versions and keywords can be added
        await router.push(`/quality-checks/${created.id}`);
      } else {
        await apiService.updateQualityCheck(checkId.value, {
          name: editForm.name,
          description: editForm.description,
          categoryId: editForm.categoryId,
          warningThreshold: editForm.warningThreshold,
          errorThreshold: editForm.errorThreshold,
        });

        // Keywords and the new version are separate requests issued after the
        // metadata update: if either fails, the already-committed changes are
        // reloaded and only the failed step is reported, instead of claiming
        // the whole save failed.
        const draftKeywords = [...keywords.value];
        const draftQuery = editForm.query;
        const draftQueryType = editForm.queryType;
        let stepError = null;
        try {
          await apiService.setKeywords(checkId.value, draftKeywords);

          // A changed query creates a new immutable version
          if (queryChanged.value) {
            await apiService.createQualityCheckVersion(
              checkId.value,
              draftQuery.trim(),
              draftQueryType
            );
          }
        } catch (err) {
          stepError = err;
        }

        // Reload so the UI reflects exactly what was persisted server-side
        await loadQualityCheck();

        if (stepError) {
          // Keep the edits that failed to persist so the user can retry saving
          keywords.value = draftKeywords;
          editForm.query = draftQuery;
          editForm.queryType = draftQueryType;
          console.error('Error saving quality check:', stepError);
          notificationService.error(
            'Partially Saved',
            `${stepError.message || 'The save could not be completed.'} The changes that were already saved have been kept — press Save again to retry the remaining ones.`
          );
        } else {
          notificationService.success(
            'Quality Check Updated',
            'Your changes have been saved successfully'
          );
        }
      }
    } catch (err) {
      error.value = err.message || 'Failed to save quality check';
      console.error('Error saving quality check:', err);
      notificationService.error('Save Failed', error.value);
    } finally {
      saving.value = false;
    }
  };

  const addKeyword = () => {
    const keyword = newKeyword.value.trim();
    if (keyword && !keywords.value.includes(keyword)) {
      keywords.value.push(keyword);
      newKeyword.value = '';
    }
  };

  const removeKeyword = (keyword) => {
    const index = keywords.value.indexOf(keyword);
    if (index > -1) {
      keywords.value.splice(index, 1);
    }
  };

  const resetForm = () => {
    if (isNew.value) {
      editForm.name = '';
      editForm.description = '';
      editForm.query = '';
      editForm.queryType = 'SQL';
      editForm.categoryId = null;
      editForm.warningThreshold = 0;
      editForm.errorThreshold = 0;
    } else {
      editForm.name = qualityCheck.value.name || '';
      editForm.description = qualityCheck.value.description || '';
      editForm.query = latestVersion.value?.query ?? '';
      editForm.queryType = latestVersion.value?.type ?? 'SQL';
      editForm.categoryId = qualityCheck.value.category?.id || null;
      editForm.warningThreshold = qualityCheck.value.warningThreshold ?? 0;
      editForm.errorThreshold = qualityCheck.value.errorThreshold ?? 0;

      // Reset keywords
      keywords.value = qualityCheck.value.keywords ? [...qualityCheck.value.keywords] : [];
    }
    newKeyword.value = '';

    validationErrors.name = '';
    validationErrors.query = '';
    validationErrors.warningThreshold = '';
    validationErrors.errorThreshold = '';

    notificationService.info('Form Reset', 'Changes have been discarded');
  };

  const goBack = () => {
    router.push('/quality-checks');
  };

  onMounted(() => {
    loadQualityCheck();
  });
</script>

<style scoped>
  /* Centered content column so the query has room to breathe */
  .page-shell {
    max-width: 1200px;
    margin-inline: auto;
  }

  /* Loading State */
  .loading-state {
    display: flex;
    justify-content: center;
    align-items: center;
    padding: 4rem 0;
  }

  /* Cards */
  .card {
    border-radius: 12px;
    overflow: hidden;
  }

  .card-header {
    background: linear-gradient(135deg, #f8f9fa 0%, #ffffff 100%);
  }

  /* Form Controls */
  .form-control:focus {
    border-color: #0d6efd;
    box-shadow: 0 0 0 0.2rem rgba(13, 110, 253, 0.15);
  }

  /* Action Buttons */
  .action-buttons {
    padding: 1rem 0;
  }

  .btn-action {
    border: none;
    padding: 0.75rem 2rem;
    border-radius: 0.5rem;
    font-weight: 600;
    font-size: 0.95rem;
    transition: all 0.3s ease;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 160px;
  }

  .btn-save {
    background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
    color: white;
    box-shadow: 0 2px 8px rgba(102, 126, 234, 0.3);
  }

  .btn-save:hover:not(:disabled) {
    background: linear-gradient(135deg, #764ba2 0%, #667eea 100%);
    transform: translateY(-2px);
    box-shadow: 0 4px 12px rgba(102, 126, 234, 0.4);
    color: white;
  }

  .btn-save:active:not(:disabled) {
    transform: translateY(0);
    box-shadow: 0 2px 6px rgba(102, 126, 234, 0.3);
  }

  .btn-save:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }

  .btn-reset {
    background: linear-gradient(135deg, #f8f9fa 0%, #e9ecef 100%);
    color: #495057;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  }

  .btn-reset:hover:not(:disabled) {
    background: linear-gradient(135deg, #e9ecef 0%, #f8f9fa 100%);
    transform: translateY(-2px);
    box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
    color: #495057;
  }

  .btn-reset:active:not(:disabled) {
    transform: translateY(0);
    box-shadow: 0 2px 6px rgba(0, 0, 0, 0.1);
  }

  .btn-reset:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }

  .btn-action i {
    font-size: 1.1rem;
  }

  /* Keywords */
  .keywords-container {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
  }

  /* The code editor is a regular form field; drop its extra bottom margin */
  .query-field :deep(.form-field) {
    margin-bottom: 0;
  }

  /* Responsive */
  @media (max-width: 768px) {
    .card-body {
      padding: 1.25rem;
    }

    .action-buttons {
      flex-direction: column;
    }

    .btn-action {
      width: 100%;
      min-width: auto;
    }
  }
</style>
