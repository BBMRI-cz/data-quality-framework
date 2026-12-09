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
 * Describe the sharing state of a report as a badge or muted text.
 * @param {object} report - Report with status, sendToServers and sharedAt fields
 * @returns {{label: string, variant: string, title: string}} variant holds the classes to render the label with
 */
export function sharingStatus(report) {
  if (report?.sharedAt) {
    return {
      label: 'Shared',
      variant: 'badge text-bg-success',
      title: new Date(report.sharedAt).toLocaleDateString('en-US', DATE_FORMAT),
    };
  }
  if (report?.sendToServers === false) {
    return {
      label: 'Local only',
      variant: 'badge text-bg-secondary',
      title: 'Generated for this agent only; spends no privacy budget',
    };
  }
  if (report?.sendToServers === true && report?.status === 'GENERATED') {
    return {
      label: 'Not delivered',
      variant: 'text-muted',
      title: 'Marked for the central servers but not delivered yet',
    };
  }
  return { label: '—', variant: 'text-muted', title: '' };
}
