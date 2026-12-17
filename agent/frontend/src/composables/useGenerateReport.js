import { ref } from 'vue';
import { serverService } from '@/services/serverService.js';
import { useReportStore } from '@/stores/reportStore.js';

/**
 * Composable for the Generate Report action: opens the sharing dialog only when a central
 * server is active; otherwise the report is generated locally right away.
 * @returns {Object} { showGenerateDialog, startGenerateReport, confirmGenerateReport }
 */
export function useGenerateReport() {
  const reportStore = useReportStore();

  const showGenerateDialog = ref(false);

  async function startGenerateReport() {
    let servers = null;
    try {
      servers = await serverService.getAll();
    } catch (err) {
      console.error('Failed to load the central servers:', err);
    }
    if (Array.isArray(servers) && !servers.some((server) => server.status === 'ACTIVE')) {
      await reportStore.generateReport(false);
      return;
    }
    showGenerateDialog.value = true;
  }

  async function confirmGenerateReport(sendToServers) {
    showGenerateDialog.value = false;
    await reportStore.generateReport(sendToServers);
  }

  return {
    showGenerateDialog,
    startGenerateReport,
    confirmGenerateReport,
  };
}
