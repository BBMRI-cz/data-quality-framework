/**
 * Utility functions for report sharing presentation (central servers vs local only)
 */

const DATE_FORMAT = {
  month: 'short',
  day: 'numeric',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
};

/**
 * Describe the sharing state of a report.
 * @param {object} report - Report with status, sendToServers and sharedAt fields
 * @returns {{label: string, tone: string, title: string}} tone selects the cell color used by the Status column
 */
export function sharingStatus(report) {
  if (report?.sharedAt) {
    return {
      label: 'SHARED',
      tone: 'success',
      title: new Date(report.sharedAt).toLocaleDateString('en-US', DATE_FORMAT),
    };
  }
  if (report?.sendToServers === false) {
    return {
      label: 'LOCAL ONLY',
      tone: '',
      title: 'Generated for this agent only; spends no privacy budget',
    };
  }
  if (report?.sendToServers === true && report?.status === 'GENERATED') {
    return {
      label: 'NOT DELIVERED',
      tone: 'warning',
      title: 'Marked for the central servers but not delivered yet',
    };
  }
  return { label: '—', tone: '', title: '' };
}
