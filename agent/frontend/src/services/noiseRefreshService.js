import { api } from '@/api';

const BASE_URL = '/api/noise-refresh';

export const noiseRefreshService = {
  /**
   * Noise refresh plan of the next report: budget consumed in the last 365 days and,
   * per published value, the cost of a fresh draw and whether the next report redraws it anyway
   * @returns {Promise<{epsilonSpentLast365Days: number, values: Array<object>}>}
   */
  async getPlan() {
    const response = await api.get(BASE_URL);
    return response.data;
  },

  /**
   * Records a refresh request; affected values are redrawn with the next report
   * @param {object} request - Refresh request
   * @param {Array<number>} request.checkIds - IDs of the quality checks to refresh
   * @param {boolean} request.includeTotals - Whether to refresh the patient and sample totals too
   * @returns {Promise<void>}
   */
  async refresh(request) {
    await api.post(BASE_URL, request);
  },
};
