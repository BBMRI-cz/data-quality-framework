/**
 * Utilities to compare the results of a report with a baseline report.
 */

/**
 * Direction of change between two versions of a check result.
 */
export const Trend = {
  IMPROVED: 'IMPROVED',
  WORSENED: 'WORSENED',
  UNCHANGED: 'UNCHANGED',
  NEW: 'NEW',
  UNKNOWN: 'UNKNOWN',
};

function matchKey(result, checkMap) {
  const check = checkMap.get(result.hash);
  return check?.id ?? result.hash;
}

function evaluate(current, previous) {
  if (previous === undefined) {
    return { previous: null, deltaPp: null, trend: Trend.NEW };
  }
  const currentValue = current.result;
  const previousValue = previous.result;
  if (typeof currentValue !== 'number' || typeof previousValue !== 'number') {
    return { previous, deltaPp: null, trend: Trend.UNKNOWN };
  }
  const deltaPp = Math.round((currentValue - previousValue) * 1000) / 10;
  if (Math.abs(deltaPp) < 0.05) {
    return { previous, deltaPp, trend: Trend.UNCHANGED };
  }
  if (deltaPp > 0) {
    return { previous, deltaPp, trend: Trend.WORSENED };
  }
  return { previous, deltaPp, trend: Trend.IMPROVED };
}

/**
 * Compare the results of a report with a baseline report.
 * @param {Array} currentResults - Results of the current report
 * @param {Array} baselineResults - Results of the baseline report
 * @param {Map} checkMap - version hash -> quality check
 * @returns {{ byHash: Map<string, {previous: object|null, deltaPp: number|null, trend: string}>,
 *            summary: {improved: number, worsened: number, unchanged: number, new: number},
 *            missing: Array<object> }} missing holds baseline results with no match in the current report
 */
export function compareReports(currentResults, baselineResults, checkMap) {
  const current = Array.isArray(currentResults) ? currentResults : [];
  const baseline = Array.isArray(baselineResults) ? baselineResults : [];
  const map = checkMap instanceof Map ? checkMap : new Map();

  const baselineByKey = new Map();
  baseline.forEach((result) => baselineByKey.set(matchKey(result, map), result));

  const byHash = new Map();
  const currentKeys = new Set();
  const summary = { improved: 0, worsened: 0, unchanged: 0, new: 0 };

  current.forEach((result) => {
    const key = matchKey(result, map);
    currentKeys.add(key);
    const evaluation = evaluate(result, baselineByKey.get(key));
    byHash.set(result.hash, evaluation);
    switch (evaluation.trend) {
      case Trend.IMPROVED:
        summary.improved++;
        break;
      case Trend.WORSENED:
        summary.worsened++;
        break;
      case Trend.UNCHANGED:
        summary.unchanged++;
        break;
      case Trend.NEW:
        summary.new++;
        break;
      default:
        break;
    }
  });

  const missing = baseline.filter((result) => !currentKeys.has(matchKey(result, map)));

  return { byHash, summary, missing };
}
