<template>
  <div class="quality-checks-page">
    <PageHeader
      title="Quality Checks"
      mobile-title="Checks"
      subtitle="View and manage Data Quality Checks for your data"
      icon="bi bi-check-square"
    />

    <div class="page-content">
      <div class="page-actions">
        <ActionButton
          variant="secondary"
          icon="bi bi-download"
          text="Export"
          :loading="exporting"
          @click="handleExport"
        />
        <ActionButton
          variant="secondary"
          icon="bi bi-upload"
          text="Import"
          :loading="importing"
          @click="fileInput.click()"
        />
        <input
          ref="fileInput"
          type="file"
          accept=".json,application/json"
          style="display: none"
          @change="handleImport"
        />
        <ActionButton
          variant="secondary"
          icon="bi bi-arrow-repeat"
          text="Refresh all published values"
          :loading="refreshingAll"
          @click="handleRefreshAll"
        />
        <ActionButton to="/quality-checks/new" icon="bi bi-plus" text="Add Quality Check" />
      </div>

      <div class="stats-grid">
        <StatCard
          :number="totalChecks"
          label="Total Checks"
          number-class="text-dark"
          help-text="Total number of quality checks configured"
        />
      </div>

      <div class="filter-section">
        <label class="filter-label">
          <i class="bi bi-funnel"></i>
          Filter by Category
        </label>
        <CategoryFilter v-model="selectedCategoryName" :categories="categories" />
      </div>

      <QualityCheckTable
        ref="tableRef"
        :items="qualityChecks"
        :loading="loading"
        :error="error"
        :updating="bulkUpdating"
        :pagination="pagination"
        :fetch-all-ids="handleFetchAllIds"
        @page-change="handlePageChange"
        @bulk-update="handleBulkUpdate"
        @refresh-noise="handleRefreshNoise"
      />
    </div>

    <NoiseRefreshModal
      v-if="noiseRefresh"
      :check-ids="noiseRefresh.checkIds"
      :include-totals="noiseRefresh.includeTotals"
      @close="closeNoiseRefresh"
    />
  </div>
</template>

<script setup>
  import { ref, computed, onMounted, watch } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import QualityCheckTable from '@/components/QualityCheckTable.vue';
  import NoiseRefreshModal from '@/components/quality-checks/NoiseRefreshModal.vue';
  import PageHeader from '@/components/PageHeader.vue';
  import StatCard from '@/components/StatCard.vue';
  import ActionButton from '@/components/ActionButton.vue';
  import CategoryFilter from '@/components/CategoryFilter.vue';
  import { useQualityChecks } from '@/composables/useQualityChecks.js';
  import { categoryService } from '@/services/categoryService.js';
  import { qualityCheckService } from '@/services/qualityCheckService.js';
  import { notificationService } from '@/services/notificationService.js';
  import { downloadBlob } from '@/utils/downloadUtils.js';

  const route = useRoute();
  const router = useRouter();
  const {
    qualityChecks,
    loading,
    error,
    pagination,
    totalChecks,
    fetchChecks,
    setChecksActive,
    fetchAllIds,
  } = useQualityChecks();
  const categories = ref([]);
  const selectedCategoryName = ref(null);
  const tableRef = ref(null);
  const bulkUpdating = ref(false);
  const exporting = ref(false);
  const importing = ref(false);
  const fileInput = ref(null);
  const refreshingAll = ref(false);
  const noiseRefresh = ref(null);

  const categoryNameForApi = computed(() => {
    if (selectedCategoryName.value === 'none') {
      return '';
    }
    return selectedCategoryName.value;
  });

  const getPageFromUrl = () => {
    const pageParam = route.query.page;
    const page = parseInt(pageParam, 10);
    return isNaN(page) || page < 0 ? 0 : page;
  };

  const loadChecks = () => {
    fetchChecks({
      page: getPageFromUrl(),
      size: pagination.value.size,
      categoryName: categoryNameForApi.value,
    });
  };

  const handlePageChange = (page) => {
    router.replace({ query: { ...route.query, page: page.toString() } });
  };

  const handleBulkUpdate = async ({ ids, active }) => {
    bulkUpdating.value = true;
    try {
      await setChecksActive(ids, active);
      notificationService.success(
        'Quality Checks Updated',
        `${ids.length} quality check(s) ${active ? 'activated' : 'deactivated'}.`
      );
      tableRef.value?.clearSelection();
    } catch (error) {
      console.error('Failed to update quality checks:', error);
      notificationService.error(
        'Update Failed',
        'Unable to update the selected quality checks. Please try again.'
      );
    } finally {
      bulkUpdating.value = false;
    }
  };

  const handleRefreshNoise = (ids) => {
    noiseRefresh.value = { checkIds: ids, includeTotals: false };
  };

  const handleRefreshAll = async () => {
    refreshingAll.value = true;
    try {
      const first = await qualityCheckService.getAll({ page: 0, size: 1 });
      const total = first.page.totalElements ?? 0;
      let ids = [];
      if (total > 0) {
        const all = await qualityCheckService.getAll({ page: 0, size: total });
        ids = all.items.map((check) => check.id);
      }
      noiseRefresh.value = { checkIds: ids, includeTotals: true };
    } catch (error) {
      console.error('Failed to load all quality checks:', error);
      notificationService.error(
        'Load Failed',
        'Unable to load all quality checks. Please try again.'
      );
    } finally {
      refreshingAll.value = false;
    }
  };

  const closeNoiseRefresh = () => {
    noiseRefresh.value = null;
    tableRef.value?.clearSelection();
  };

  const handleExport = async () => {
    exporting.value = true;
    try {
      const { blob, filename } = await qualityCheckService.exportAll({
        categoryName: categoryNameForApi.value,
      });
      downloadBlob(blob, filename);
    } catch (error) {
      console.error('Failed to export quality checks:', error);
      notificationService.error('Export Failed', 'Unable to export the quality checks.');
    } finally {
      exporting.value = false;
    }
  };

  const importErrorMessage = (error) => {
    const data = error.response?.data;
    if (data?.invalidEntries?.length) {
      const detail = data.detail || 'The file contains invalid entries.';
      return `${detail} (${data.invalidEntries.length} invalid entries)`;
    }
    const fieldErrors = data?.violations || data?.validationErrors;
    if (fieldErrors) {
      const fields = Object.entries(fieldErrors)
        .map(([field, message]) => `${field}: ${message}`)
        .join('; ');
      return `The file contains invalid entries. ${fields}`;
    }
    return data?.detail || 'Unable to import the quality checks. Please try again.';
  };

  const handleImport = async (event) => {
    importing.value = true;
    try {
      const file = event.target.files[0];
      if (!file) {
        return;
      }
      let entries;
      try {
        entries = JSON.parse(await file.text());
      } catch (parseError) {
        console.error('Failed to parse the import file:', parseError);
        notificationService.error('Import Failed', 'The file is not a valid JSON file.');
        return;
      }
      const { created, updated, unchanged } = await qualityCheckService.importChecks(entries);
      notificationService.success(
        'Quality Checks Imported',
        `Created: ${created}, Updated: ${updated}, Unchanged: ${unchanged}.`
      );
      loadCategories();
      loadChecks();
    } catch (error) {
      console.error('Failed to import quality checks:', error);
      notificationService.error('Import Failed', importErrorMessage(error), { autoClose: false });
    } finally {
      importing.value = false;
      event.target.value = '';
    }
  };

  const handleFetchAllIds = async () => {
    try {
      return await fetchAllIds({ categoryName: categoryNameForApi.value });
    } catch (error) {
      console.error('Failed to load all quality checks:', error);
      notificationService.error(
        'Load Failed',
        'Unable to load all quality checks. Please try again.'
      );
      return null;
    }
  };

  const loadCategories = async () => {
    try {
      categories.value = await categoryService.getAll();
    } catch (error) {
      console.error('Failed to load categories:', error);
      notificationService.error('Load Failed', 'Unable to load categories. Please try again.');
    }
  };

  const filterParams = computed(() => ({
    page: getPageFromUrl(),
    categoryName: categoryNameForApi.value,
  }));

  watch(
    filterParams,
    () => {
      loadChecks();
    },
    { deep: true }
  );

  watch(selectedCategoryName, () => {
    tableRef.value?.clearSelection();
    router.replace({ query: { ...route.query, page: '0' } });
  });

  onMounted(() => {
    loadCategories();
    loadChecks();
  });
</script>

<style scoped>
  .quality-checks-page {
    min-height: 100%;
    padding: var(--spacing-xl);
  }

  .page-content {
    width: 100%;
  }

  .page-actions {
    display: flex;
    justify-content: flex-end;
    gap: var(--spacing-sm);
    margin-bottom: var(--spacing-md);
  }

  .stats-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
    gap: var(--spacing-md);
    margin-bottom: var(--spacing-lg);
  }

  .filter-section {
    margin-bottom: var(--spacing-lg);
    padding: var(--spacing-md);
    background: var(--bg-card);
    border-radius: var(--radius-lg);
    box-shadow: var(--shadow-sm);
  }

  .filter-label {
    display: flex;
    align-items: center;
    gap: var(--spacing-sm);
    font-size: 0.875rem;
    font-weight: 600;
    color: var(--color-gray-600);
    margin-bottom: var(--spacing-sm);
  }

  .filter-label i {
    color: var(--color-primary);
  }

  @media (max-width: 768px) {
    .quality-checks-page {
      padding: var(--spacing-md);
    }
  }

  @media (max-width: 576px) {
    .quality-checks-page {
      padding: var(--spacing-sm);
    }

    .stats-grid {
      grid-template-columns: 1fr;
    }
  }
</style>
