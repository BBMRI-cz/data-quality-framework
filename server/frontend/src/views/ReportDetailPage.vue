<template>
  <div class="report-detail-page">
    <PageHeader
      :title="`Report ${report?.id || ''}`"
      :mobile-title="`Report ${report?.id || ''}`"
      subtitle="Detailed view of data quality report"
      icon="bi bi-file-earmark-text-fill"
    />

    <div class="page-content">
      <!-- Back button and actions -->
      <div class="mb-3 d-flex gap-2">
        <button class="btn btn-outline-secondary btn-sm" @click="goBack">
          <i class="bi bi-arrow-left me-2"></i>Back to Reports
        </button>
        <button
          v-if="report"
          class="btn btn-outline-primary btn-sm"
          :disabled="isDownloading"
          @click="downloadFile('pdf')"
        >
          <i class="bi bi-file-earmark-pdf me-2" aria-hidden="true"></i>
          <span v-if="isDownloading">Downloading...</span>
          <span v-else>Download as PDF</span>
        </button>
        <button
          v-if="report"
          class="btn btn-outline-primary btn-sm"
          :disabled="isDownloadingDqv"
          @click="downloadFile('dqv')"
        >
          <i class="bi bi-file-earmark-code me-2" aria-hidden="true"></i>
          <span v-if="isDownloadingDqv">Downloading...</span>
          <span v-else>Export DQV (Turtle)</span>
        </button>
      </div>

      <!-- Loading state -->
      <div v-if="loading" class="text-center py-5">
        <div class="spinner-border text-primary" role="status" style="width: 3rem; height: 3rem">
          <span class="visually-hidden">Loading...</span>
        </div>
        <p class="text-muted mt-3">Loading report details...</p>
      </div>

      <!-- Error state -->
      <div v-else-if="error" class="alert alert-danger">
        <i :class="`${getStatusIcon(CheckStatus.FAILED)} me-2`"></i>
        {{ error }}
      </div>

      <!-- Report details -->
      <template v-else-if="report">
        <!-- Stats Cards -->
        <div class="stats-grid mb-4">
          <StatsCard v-if="agent" :label="'Agent Name'" :value="agent.name || 'N/A'" />
          <StatsCard
            :label="'Total Patients'"
            :value="report.totalPatients || 'N/A'"
            icon="bi bi-person"
          />
          <StatsCard
            :label="'Total Samples'"
            :value="report.totalSamples || 'N/A'"
            icon="bi bi-eyedropper"
          />
          <StatsCard
            :label="'Total Checks'"
            :value="report.results?.length || 0"
            icon="bi bi-list-check"
          />
          <StatsCard :label="'Received Date'" :value="formatTimestamp(report.timestamp)" />
          <StatsCard
            :label="'Passed'"
            :value="countPassed()"
            color="var(--color-success)"
            :icon="getStatusIcon(CheckStatus.PASSED)"
          />
          <StatsCard
            :label="'Warnings'"
            :value="countWarnings()"
            color="var(--color-warning)"
            :icon="getStatusIcon(CheckStatus.WARNING)"
          />
          <StatsCard
            :label="'Errors'"
            :value="countErrors()"
            color="var(--color-danger)"
            :icon="getStatusIcon(CheckStatus.FAILED)"
          />
        </div>

        <!-- Category Filter -->
        <div class="mb-4">
          <div class="filter-label">Category:</div>
          <ValuesFilter v-model="selectedCategory" :categories="categories" />
        </div>

        <div class="mb-4">
          <div class="filter-label">Status:</div>
          <ValuesFilter v-model="selectedStatus" :categories="statuses" />
        </div>

        <ReportComparisonPicker
          v-if="report.agentId"
          v-model="compareToId"
          :reports="olderReports"
          :baseline="baseline"
          :comparison="comparison"
          :current-total-patients="report.totalPatients ?? null"
          :loading="comparisonLoading"
          :has-more="olderReportsHasMore"
          :loading-more="olderReportsLoading"
          :check-name="getCheckDisplayName"
          @load-more="loadOlderReports"
        />

        <!-- Results Section -->
        <div class="card border-0 shadow-sm">
          <div class="card-body">
            <div v-if="filteredResults.length === 0" class="text-center py-4 text-muted">
              <i class="bi bi-inbox fs-1 d-block mb-2 opacity-50"></i>
              <p class="mb-0">No results available</p>
            </div>
            <div v-else class="results-container">
              <div
                v-for="result in filteredResults"
                :id="getCheckIdKey(result)"
                :key="getCheckIdKey(result)"
                :class="['result-card', 'card', 'mb-3', getResultClass(result), 'cursor-pointer']"
                @click="navigateToCheckDetail(result)"
              >
                <div class="card-body">
                  <div class="d-flex justify-content-between align-items-start">
                    <div class="flex-grow-1">
                      <h6 class="card-title mb-2">{{ getCheckName(result) }}</h6>
                      <p v-if="getCheckDescription(result)" class="check-description mb-2">
                        {{ getCheckDescription(result) }}
                      </p>
                      <p class="check-hash mb-2">
                        <span class="hash-label">Hash:</span>
                        <code class="hash-value">{{ result.hash }}</code>
                      </p>
                      <div class="result-details">
                        <div class="detail-row">
                          <span class="detail-label">Occurrence Rate:</span>
                          <span class="detail-value">{{ getResultValue(result) }}</span>
                        </div>
                        <div v-if="prevInfo(result)" class="detail-row">
                          <span class="detail-label">Previous:</span>
                          <span class="detail-value d-flex align-items-center gap-2 flex-wrap">
                            <span>{{ prevInfo(result).previousText }}</span>
                            <span
                              v-if="prevInfo(result).badge"
                              :class="
                                prevInfo(result).badge.plain
                                  ? prevInfo(result).badge.class
                                  : ['badge', prevInfo(result).badge.class]
                              "
                            >
                              <i
                                v-if="prevInfo(result).badge.icon"
                                :class="[prevInfo(result).badge.icon, 'me-1']"
                                aria-hidden="true"
                              ></i>
                              {{ prevInfo(result).badge.text }}
                            </span>
                            <span v-if="prevInfo(result).wasText" class="text-muted small">
                              {{ prevInfo(result).wasText }}
                            </span>
                          </span>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
  import { ref, onMounted, nextTick, computed, watch } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import { useHead } from '@unhead/vue';
  import PageHeader from '@/components/ui/PageHeader.vue';
  import StatsCard from '@/components/ui/StatsCard.vue';
  import ValuesFilter from '@/components/ui/ValuesFilter.vue';
  import ReportComparisonPicker from '@/components/report/ReportComparisonPicker.vue';
  import { apiService } from '@/services/apiService.js';
  import { compareReports, Trend } from '@/utils/reportComparison.js';
  import {
    getCheckStatus,
    CheckStatus,
    getStatusIcon,
    buildQualityCheckMap,
  } from '@/utils/qualityCheckUtils.js';

  const route = useRoute();
  const router = useRouter();

  const loading = ref(true);
  const error = ref(null);
  const report = ref(null);
  const agent = ref(null);
  const isDownloading = ref(false);
  const isDownloadingDqv = ref(false);
  useHead({
    title: computed(() => (report.value?.id ? `Report ${report.value.id}` : 'Report Detail')),
  });
  const qualityCheckMap = ref(new Map());
  const selectedCategory = ref(null);
  const selectedStatus = ref(null);
  const statuses = [CheckStatus.PASSED, CheckStatus.WARNING, CheckStatus.FAILED];
  const olderReports = ref([]);
  const olderReportsPage = ref(0);
  const olderReportsHasMore = ref(true);
  const olderReportsLoading = ref(false);
  const baseline = ref(null);
  const comparisonLoading = ref(false);

  const categories = computed(() => {
    const cats = new Set();
    qualityCheckMap.value.forEach((check) => {
      if (check.category && check.category.name) {
        cats.add(check.category.name);
      } else {
        cats.add('No Category');
      }
    });
    return Array.from(cats).sort();
  });

  const filteredResults = computed(() => {
    if (!report.value?.results) return [];

    const filtered = report.value.results.filter((result) => {
      const check = qualityCheckMap.value.get(result.hash);

      if (selectedCategory.value) {
        const categoryName = check?.category?.name || 'No Category';
        if (categoryName !== selectedCategory.value) {
          return false;
        }
      }

      if (selectedStatus.value) {
        const status = getCheckStatus(result, check);
        if (status !== selectedStatus.value) {
          return false;
        }
      }

      return true;
    });

    const statusOrder = {
      [CheckStatus.FAILED]: 0,
      [CheckStatus.WARNING]: 1,
      [CheckStatus.PASSED]: 2,
    };

    return [...filtered].sort((a, b) => {
      const order = (item) => {
        const check = qualityCheckMap.value.get(item.hash);
        const status = getCheckStatus(item, check);
        return statusOrder[status] ?? 999;
      };

      return order(a) - order(b) || a.hash.localeCompare(b.hash);
    });
  });

  const compareToId = computed({
    get: () => (route.query.compareTo ? String(route.query.compareTo) : ''),
    set: (value) => {
      const query = { ...route.query };
      if (value) {
        query.compareTo = value;
      } else {
        delete query.compareTo;
      }
      router.replace({ query, hash: route.hash });
    },
  });

  const OLDER_REPORTS_PAGE_SIZE = 10;

  const loadOlderReports = async () => {
    if (!report.value?.agentId || olderReportsLoading.value || !olderReportsHasMore.value) {
      return;
    }
    olderReportsLoading.value = true;
    try {
      const response = await apiService.getAgentReports(report.value.agentId, {
        page: olderReportsPage.value,
        size: OLDER_REPORTS_PAGE_SIZE,
        before: report.value.timestamp,
      });
      olderReports.value.push(...extractReports(response));
      const page = response?.page;
      olderReportsHasMore.value = page ? page.number + 1 < page.totalPages : false;
      olderReportsPage.value += 1;
    } catch (err) {
      console.error('Failed to load earlier reports for comparison:', err);
      olderReportsHasMore.value = false;
    } finally {
      olderReportsLoading.value = false;
    }
  };

  function extractReports(response) {
    return (
      response?._embedded?.reports || response?.reports || (Array.isArray(response) ? response : [])
    );
  }

  let baselineRequestId = 0;

  const loadBaseline = async (id) => {
    const requestId = ++baselineRequestId;
    if (!id) {
      baseline.value = null;
      comparisonLoading.value = false;
      return;
    }
    comparisonLoading.value = true;
    try {
      const data = await apiService.getReport(id);
      if (requestId !== baselineRequestId) return;
      if (!isEarlierReportOfSameAgent(data)) {
        baseline.value = null;
        compareToId.value = '';
        return;
      }
      baseline.value = data;
    } catch (err) {
      console.error('Failed to load comparison report:', err);
      if (requestId === baselineRequestId) {
        const { notificationService } = await import('@/services/notificationService.js');
        notificationService.error('Comparison Failed', err?.message || 'Unknown error');
        compareToId.value = '';
        baseline.value = null;
      }
    } finally {
      if (requestId === baselineRequestId) {
        comparisonLoading.value = false;
      }
    }
  };

  function isEarlierReportOfSameAgent(candidate) {
    return (
      candidate?.agentId === report.value?.agentId &&
      new Date(candidate.timestamp) < new Date(report.value?.timestamp)
    );
  }

  watch(compareToId, (id) => {
    loadBaseline(id);
  });

  const comparison = computed(() =>
    baseline.value
      ? compareReports(
          report.value?.results || [],
          baseline.value.results || [],
          qualityCheckMap.value
        )
      : null
  );

  const comparisonRows = computed(() => {
    if (!comparison.value || !report.value?.results) return null;
    const rows = new Map();
    report.value.results.forEach((result) => {
      const entry = comparison.value.byHash.get(result.hash);
      if (entry) rows.set(result.hash, buildComparisonInfo(result, entry));
    });
    return rows;
  });

  function buildComparisonInfo(result, entry) {
    const info = {
      previousText: entry.previous ? getResultValue(entry.previous) : '—',
      badge: null,
      wasText: null,
    };
    if (entry.trend === Trend.WORSENED) {
      info.badge = { class: 'bg-danger', icon: 'bi bi-arrow-up', text: `+${entry.deltaPp} pp` };
    } else if (entry.trend === Trend.IMPROVED) {
      info.badge = {
        class: 'bg-success',
        icon: 'bi bi-arrow-down',
        text: `-${Math.abs(entry.deltaPp)} pp`,
      };
    } else if (entry.trend === Trend.UNCHANGED) {
      info.badge = {
        class: 'text-muted fw-normal small',
        icon: null,
        text: 'No change',
        plain: true,
      };
    } else if (entry.trend === Trend.NEW) {
      info.badge = { class: 'bg-info text-dark', icon: null, text: 'New' };
    }
    if (entry.previous) {
      const check = qualityCheckMap.value.get(result.hash);
      const baseCheck = check || qualityCheckMap.value.get(entry.previous.hash);
      const currentStatus = getCheckStatus(result, check);
      const previousStatus = getCheckStatus(entry.previous, baseCheck);
      if (previousStatus !== CheckStatus.UNKNOWN && previousStatus !== currentStatus) {
        info.wasText = `(was ${previousStatus})`;
      }
    }
    return info;
  }

  function prevInfo(result) {
    return comparisonRows.value?.get(result.hash) || null;
  }

  function getCheckDisplayName(result) {
    const check = qualityCheckMap.value.get(result.hash);
    return check?.name || result.hash;
  }

  const goBack = () => {
    router.go(-1);
  };

  const downloadFile = async (kind) => {
    if (!report.value?.id) return;
    const downloading = kind === 'dqv' ? isDownloadingDqv : isDownloading;
    downloading.value = true;
    try {
      if (kind === 'dqv') {
        await apiService.downloadReportDqvExport(report.value.id);
      } else {
        await apiService.downloadReportSummary(report.value.id);
      }
    } catch (err) {
      const { notificationService } = await import('@/services/notificationService.js');
      notificationService.error('Download Failed', err?.message || 'Unknown error');
    } finally {
      downloading.value = false;
    }
  };

  const navigateToCheckDetail = (result) => {
    const check = qualityCheckMap.value.get(result.hash);
    if (check?.id) {
      const url = router.resolve(`/quality-checks/${check.id}`).href;
      window.open(url, '_blank');
    }
  };

  function getCheckIdKey(result) {
    return result.hash;
  }

  function getCheckName(result) {
    const check = qualityCheckMap.value.get(result.hash);
    return check?.name || 'No Name';
  }

  function getCheckDescription(result) {
    const check = qualityCheckMap.value.get(result.hash);
    return check?.description || 'No Description';
  }

  const countErrors = () => {
    if (!report.value?.results) return 0;
    return report.value.results.filter((result) => {
      const check = qualityCheckMap.value.get(result.hash);
      if (!check) return false;
      return getCheckStatus(result, check) === CheckStatus.FAILED;
    }).length;
  };

  const countWarnings = () => {
    if (!report.value?.results) return 0;
    return report.value.results.filter((result) => {
      const check = qualityCheckMap.value.get(result.hash);
      if (!check) return false;
      return getCheckStatus(result, check) === CheckStatus.WARNING;
    }).length;
  };

  const countPassed = () => {
    if (!report.value?.results) return 0;
    return report.value.results.filter((result) => {
      const check = qualityCheckMap.value.get(result.hash);
      if (!check) return false;
      return getCheckStatus(result, check) === CheckStatus.PASSED;
    }).length;
  };

  const getResultClass = (result) => {
    const check = qualityCheckMap.value.get(result.hash);
    if (!check) return 'bg-secondary';

    const status = getCheckStatus(result, check);
    if (status === CheckStatus.FAILED) {
      return 'bg-danger';
    } else if (status === CheckStatus.WARNING) {
      return 'bg-warning';
    } else if (status === CheckStatus.PASSED) {
      return 'bg-success';
    }

    return 'bg-secondary';
  };

  function getResultValue(result) {
    if (result.result == null) return 'N/A';
    return `${(result.result * 100).toFixed(1)}%`;
  }

  function formatTimestamp(timestamp) {
    if (!timestamp) return 'N/A';

    try {
      const date = new Date(timestamp);
      const now = new Date();
      const diffMs = now - date;
      const diffMins = Math.floor(diffMs / 60000);
      const diffHours = Math.floor(diffMs / 3600000);
      const diffDays = Math.floor(diffMs / 86400000);

      // If less than 1 hour ago, show "X minutes ago"
      if (diffMins < 60) {
        return diffMins <= 1 ? 'Just now' : `${diffMins} min ago`;
      }

      // If less than 24 hours ago, show "X hours ago"
      if (diffHours < 24) {
        return diffHours === 1 ? '1 hour ago' : `${diffHours} hours ago`;
      }

      // If less than 7 days ago, show "X days ago"
      if (diffDays < 7) {
        return diffDays === 1 ? '1 day ago' : `${diffDays} days ago`;
      }

      // Otherwise show formatted date
      return date.toLocaleDateString('en-US', {
        month: 'short',
        day: 'numeric',
        year: date.getFullYear() !== now.getFullYear() ? 'numeric' : undefined,
      });
    } catch {
      return 'Invalid date';
    }
  }

  const scrollToCheck = async () => {
    if (route.hash) {
      // Remove the # from the hash
      const checkId = route.hash.substring(1);

      // Wait for DOM to be fully rendered
      await nextTick();

      // Small additional delay to ensure everything is rendered
      setTimeout(() => {
        const element = document.getElementById(checkId);
        if (element) {
          element.scrollIntoView({
            behavior: 'smooth',
            block: 'center',
          });

          // Add a highlight animation
          element.classList.add('highlight-check');
          setTimeout(() => {
            element.classList.remove('highlight-check');
          }, 2000);
        }
      }, 100);
    }
  };

  onMounted(async () => {
    try {
      loading.value = true;
      const reportId = route.params.id;

      // Fetch report and quality checks in parallel
      const [reportData, checksData] = await Promise.all([
        apiService.getReport(reportId),
        apiService.getQualityChecksDetailed(),
      ]);

      report.value = reportData;

      // Fetch agent details if agentId is available
      if (report.value?.agentId) {
        try {
          agent.value = await apiService.getAgent(report.value.agentId);
        } catch (err) {
          console.error('Failed to fetch agent details:', err);
          // Don't fail the entire page load if agent fetch fails
        }
      }

      // Quality checks are returned as detailed list (with versions)
      const checks = Array.isArray(checksData) ? checksData : [];
      qualityCheckMap.value = buildQualityCheckMap(checks);

      // Load the first page of earlier reports; the server filters and sorts them
      await loadOlderReports();

      // Scroll to the specific check if hash is present
      await scrollToCheck();

      if (compareToId.value) {
        await loadBaseline(compareToId.value);
      }
    } catch (err) {
      error.value = `Failed to load report: ${err.message || 'Unknown error'}`;
    } finally {
      loading.value = false;
    }
  });
</script>

<style scoped>
  .report-detail-page {
    min-height: 100%;
    padding: var(--spacing-xl);
  }

  .page-content {
    width: 100%;
  }

  .stats-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
    gap: var(--spacing-md);
  }

  .stats-grid > * {
    overflow: hidden;
  }

  .results-container {
    display: flex;
    flex-direction: column;
  }

  .cursor-pointer {
    cursor: pointer;
  }

  .result-card {
    transition:
      transform var(--transition-base),
      box-shadow var(--transition-base);
    border: 1px solid var(--color-gray-200);
    scroll-margin-top: 100px;
  }

  .result-card:hover {
    transform: translateY(-2px);
    box-shadow: var(--shadow-md);
  }

  .result-card.bg-success {
    background-color: var(--bg-card) !important;
    border-left: 4px solid var(--color-success);
  }

  .result-card.bg-warning {
    background-color: var(--bg-card) !important;
    border-left: 4px solid var(--color-warning);
  }

  .result-card.bg-danger {
    background-color: var(--bg-card) !important;
    border-left: 4px solid var(--color-danger);
  }

  .highlight-check {
    animation: highlightPulse 2s ease-in-out;
  }

  .check-description {
    color: var(--color-gray-500);
    font-size: 0.875rem;
    font-style: italic;
  }

  .check-hash {
    color: var(--color-gray-600);
    font-size: 0.8rem;
    margin-bottom: 0.5rem;
  }

  .hash-label {
    font-weight: 600;
    margin-right: 0.5rem;
  }

  .hash-value {
    background-color: var(--color-gray-100);
    padding: 0.2rem 0.4rem;
    border-radius: 0.25rem;
    font-size: 0.75rem;
    color: var(--color-gray-700);
    font-family: var(--font-mono), monospace;
  }

  .filter-label {
    font-size: 0.875rem;
    color: #6c757d;
    font-weight: 500;
    margin-bottom: 0.5rem;
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }

  @keyframes highlightPulse {
    0%,
    100% {
      box-shadow: 0 0 0 rgba(102, 126, 234, 0);
    }
    50% {
      box-shadow: 0 0 20px 5px rgba(102, 126, 234, 0.5);
    }
  }

  .result-details {
    display: flex;
    flex-direction: column;
    gap: var(--spacing-sm);
  }

  .detail-row {
    display: flex;
    gap: var(--spacing-sm);
    font-size: 0.9rem;
  }

  .detail-label {
    font-weight: 600;
    color: var(--color-gray-500);
    min-width: 120px;
  }

  .detail-value {
    color: var(--color-gray-900);
  }

  .patient-ids-section {
    background-color: var(--color-gray-50);
    padding: var(--spacing-md);
    border-radius: var(--radius-sm);
  }

  .patient-cell {
    padding: var(--spacing-sm);
    width: 16.66%;
  }

  .patient-link {
    text-decoration: none;
    color: var(--color-primary);
    padding: var(--spacing-xs) var(--spacing-sm);
    border-radius: var(--radius-sm);
    transition: background-color var(--transition-base);
    display: inline-block;
  }

  .patient-link:hover {
    background-color: var(--bg-hover);
    text-decoration: underline;
  }

  .badge {
    font-weight: 500;
    padding: var(--spacing-sm) var(--spacing-md);
    font-size: 0.875rem;
  }

  @media (max-width: 768px) {
    .report-detail-page {
      padding: var(--spacing-md);
    }

    .stats-grid {
      grid-template-columns: repeat(2, 1fr);
    }

    .detail-label {
      min-width: 100px;
      font-size: 0.85rem;
    }

    .detail-value {
      font-size: 0.85rem;
    }
  }

  @media (max-width: 576px) {
    .report-detail-page {
      padding: 0.75rem;
    }

    .stats-grid {
      grid-template-columns: 1fr;
    }

    .patient-cell {
      width: 33.33%;
    }
  }
</style>
