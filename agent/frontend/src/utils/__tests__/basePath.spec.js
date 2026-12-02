import { afterEach, describe, expect, it, vi } from 'vitest';

async function loadBasePath(baseURI) {
  vi.resetModules();
  Object.defineProperty(document, 'baseURI', { value: baseURI, configurable: true });
  return import('@/utils/basePath.js');
}

describe('basePath', () => {
  afterEach(() => {
    vi.resetModules();
  });

  it('uses an empty prefix when served at the root', async () => {
    const { BASE_PATH, toAppPath } = await loadBasePath('http://localhost:8081/');

    expect(BASE_PATH).toBe('');
    expect(toAppPath('/reports/1')).toBe('/reports/1');
    expect(toAppPath('/login')).toBe('/login');
  });

  it('strips the configured prefix from browser paths', async () => {
    const { BASE_PATH, toAppPath } = await loadBasePath(
      'http://localhost/bbmri-data-quality-agent/'
    );

    expect(BASE_PATH).toBe('/bbmri-data-quality-agent');
    expect(toAppPath('/bbmri-data-quality-agent/reports/1')).toBe('/reports/1');
    expect(toAppPath('/bbmri-data-quality-agent')).toBe('/');
    expect(toAppPath('/other/reports/1')).toBe('/other/reports/1');
  });

  it('keeps paths that only start with the same text as the prefix', async () => {
    const { toAppPath } = await loadBasePath('http://localhost/p/');

    expect(toAppPath('/pages')).toBe('/pages');
  });
});
