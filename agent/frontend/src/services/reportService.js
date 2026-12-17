/**
 * Report service
 * Handles report API calls
 */
import { api } from '@/api';

const BASE_URL = '/api/reports';

/**
 * Fetches paginated reports
 * @param {object} options - Pagination options
 * @param {number} options.page - Page number (0-based)
 * @param {number} options.size - Page size (default: 10)
 * @returns {Promise<{items: Array, page: object}>}
 */
export async function getAll({ page = 0, size = 10 } = {}) {
  const { data } = await api.get(BASE_URL, { params: { page, size } });
  return {
    items: data._embedded?.reports || [],
    page: data.page || { number: 0, size, totalElements: 0, totalPages: 0 },
  };
}

/**
 * Fetches the latest report
 * @returns {Promise<object|null>}
 */
export async function getLatest() {
  const { data } = await api.get(BASE_URL, { params: { page: 0, size: 1 } });
  const reports = data._embedded?.reports || [];
  return reports.length > 0 ? reports[0] : null;
}

/**
 * Fetches a report by ID
 * @param {string|number} id
 * @returns {Promise<object>}
 */
export async function get(id) {
  const { data } = await api.get(`${BASE_URL}/${id}`);
  return data;
}

/**
 * Generates a new report
 * @param {boolean} [sendToServers] - Send the report to the central servers; omitted = the automaticReporting setting
 * @returns {Promise<object>}
 */
export async function generate(sendToServers) {
  const body = sendToServers === undefined ? {} : { sendToServers };
  const { data } = await api.post(BASE_URL, body);
  return data;
}

/**
 * Extracts the relative path from a URL (handles both absolute and relative URLs)
 * @param {string} url
 * @returns {string}
 */
function toRelativePath(url) {
  try {
    const urlObj = new URL(url);
    return urlObj.pathname + urlObj.search;
  } catch {
    // Already a relative path
    return url;
  }
}

/**
 * Polls a report until it's no longer generating
 * @param {string} reportUrl
 * @returns {Promise<object>}
 */
export async function pollUntilComplete(reportUrl) {
  const relativePath = toRelativePath(reportUrl);
  let report = await api.get(relativePath).then((res) => res.data);

  while (report.status === 'GENERATING') {
    await new Promise((resolve) => setTimeout(resolve, 2000));
    report = await api.get(relativePath).then((res) => res.data);
  }

  return report;
}

export const reportService = {
  getAll,
  getLatest,
  get,
  generate,
  pollUntilComplete,
};
