/** Path prefix the app is served under ('' at the root), taken from the <base href> element. */
export const BASE_PATH = new URL(document.baseURI).pathname.replace(/\/+$/, '');

/**
 * Strips BASE_PATH from a browser pathname, giving the in-app route path
 * @param {string} pathname - Browser pathname, e.g. "/agent/reports/1"
 * @returns {string} Path relative to the app root, e.g. "/reports/1"
 */
export function toAppPath(pathname) {
  if (!BASE_PATH || !pathname.startsWith(BASE_PATH)) {
    return pathname;
  }
  const remaining = pathname.slice(BASE_PATH.length);
  return remaining === '' || remaining.startsWith('/') ? remaining || '/' : pathname;
}
