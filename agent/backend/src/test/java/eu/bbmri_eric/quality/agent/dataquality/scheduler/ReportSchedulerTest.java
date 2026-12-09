package eu.bbmri_eric.quality.agent.dataquality.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReportSchedulerTest {

  @Mock private ReportService reportService;
  @Mock private SettingsService settingsService;
  @InjectMocks private ReportScheduler scheduler;

  private void withAutomaticReporting(Boolean value) {
    when(settingsService.getSettings())
        .thenReturn(SettingsDTO.builder().automaticReporting(value).build());
  }

  @Test
  void generateReport_withAutomaticReportingDisabled_createsNoReport() {
    withAutomaticReporting(false);

    scheduler.generateReport();

    verify(reportService, never()).create(any());
  }

  @Test
  void generateReport_withAutomaticReportingEnabled_createsReport() {
    withAutomaticReporting(true);

    scheduler.generateReport();

    verify(reportService).create(new ReportCreateDTO());
  }

  @Test
  void generateReport_withMissingSetting_createsReport() {
    withAutomaticReporting(null);

    scheduler.generateReport();

    verify(reportService).create(new ReportCreateDTO());
  }
}
