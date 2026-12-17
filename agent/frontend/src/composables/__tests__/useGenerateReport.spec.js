import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const { generateReportMock } = vi.hoisted(() => ({ generateReportMock: vi.fn() }));

vi.mock('@/services/serverService.js', () => ({
  serverService: {
    getAll: vi.fn(),
  },
}));

vi.mock('@/stores/reportStore.js', () => ({
  useReportStore: () => ({ generateReport: generateReportMock }),
}));

import { serverService } from '@/services/serverService.js';
import { useGenerateReport } from '@/composables/useGenerateReport.js';

describe('useGenerateReport', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.spyOn(console, 'error').mockImplementation(() => {});
    generateReportMock.mockResolvedValue(undefined);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('generates the report locally without a dialog when no server is active', async () => {
    serverService.getAll.mockResolvedValue([{ name: 'Old Hub', status: 'PENDING' }]);
    const { showGenerateDialog, startGenerateReport } = useGenerateReport();

    await startGenerateReport();

    expect(generateReportMock).toHaveBeenCalledWith(false);
    expect(showGenerateDialog.value).toBe(false);
  });

  it('opens the dialog when at least one server is active', async () => {
    serverService.getAll.mockResolvedValue([
      { name: 'Old Hub', status: 'PENDING' },
      { name: 'Central One', status: 'ACTIVE' },
    ]);
    const { showGenerateDialog, startGenerateReport } = useGenerateReport();

    await startGenerateReport();

    expect(showGenerateDialog.value).toBe(true);
    expect(generateReportMock).not.toHaveBeenCalled();
  });

  it('opens the dialog when the server list cannot be loaded', async () => {
    serverService.getAll.mockRejectedValue(new Error('offline'));
    const { showGenerateDialog, startGenerateReport } = useGenerateReport();

    await startGenerateReport();

    expect(showGenerateDialog.value).toBe(true);
    expect(generateReportMock).not.toHaveBeenCalled();
  });

  it('keeps the dialog closed and propagates the failure when local generation fails', async () => {
    serverService.getAll.mockResolvedValue([{ name: 'Old Hub', status: 'PENDING' }]);
    generateReportMock.mockRejectedValue(new Error('generation failed'));
    const { showGenerateDialog, startGenerateReport } = useGenerateReport();

    await expect(startGenerateReport()).rejects.toThrow('generation failed');

    expect(showGenerateDialog.value).toBe(false);
    expect(generateReportMock).toHaveBeenCalledWith(false);
  });

  it('closes the dialog and generates the report on confirm', async () => {
    const { showGenerateDialog, confirmGenerateReport } = useGenerateReport();
    showGenerateDialog.value = true;

    await confirmGenerateReport(true);

    expect(showGenerateDialog.value).toBe(false);
    expect(generateReportMock).toHaveBeenCalledWith(true);
  });
});
