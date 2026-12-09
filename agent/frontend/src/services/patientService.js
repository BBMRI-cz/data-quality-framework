/**
 * Patient service
 * Handles patient data API calls
 */
import { api } from '@/api';

/**
 * Fetches patient data by ID
 * @param {string} patientId
 * @param {{skipNotFoundPage?: boolean}} [options] - Keep a 404 from triggering the global not-found page
 * @returns {Promise<object>}
 */
export async function get(patientId, { skipNotFoundPage = false } = {}) {
  const response = await api.get(`/api/entities/Patient/${encodeURIComponent(patientId)}`, {
    __skipNotFoundPage: skipNotFoundPage,
  });
  return response.data;
}

export const patientService = {
  get,
};
