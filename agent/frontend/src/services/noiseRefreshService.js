import { api } from '@/api';

const BASE_URL = '/api/noise-refresh';

export const noiseRefreshService = {
  /**
   * Computes the cost of a manual noise refresh without recording it
   * @param {object} request - Refresh request
   * @param {Array<number>} request.checkIds - IDs of the quality checks to refresh
   * @param {boolean} request.includeTotals - Whether to refresh the patient and sample totals too
   * @returns {Promise<{releaseCount: number, epsilonCost: number, epsilonSpentLast365Days: number}>}
   */
  async preview(request) {
    const response = await api.post(`${BASE_URL}/preview`, request);
    return response.data;
  },

  /**
   * Records a refresh request; affected values are redrawn with the next report
   * @param {object} request - Refresh request, same shape as preview
   * @returns {Promise<{releaseCount: number, epsilonCost: number, epsilonSpentLast365Days: number}>}
   */
  async refresh(request) {
    const response = await api.post(BASE_URL, request);
    return response.data;
  },
};
