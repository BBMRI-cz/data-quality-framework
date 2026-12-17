package eu.bbmri_eric.quality.agent.dataquality.scheduler;

import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.exception.ReportGenerationInProgressException;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ReportScheduler {

  private static final Logger log = LoggerFactory.getLogger(ReportScheduler.class);

  private final ReportService reportService;
  private final SettingsService settingsService;

  ReportScheduler(ReportService reportService, SettingsService settingsService) {
    this.reportService = reportService;
    this.settingsService = settingsService;
  }

  /** Scheduled task to generate reports daily at midnight. */
  @Scheduled(cron = "0 0 0 * * *")
  void generateReport() {
    if (Boolean.FALSE.equals(settingsService.getSettings().getAutomaticReporting())) {
      log.info("Automatic reporting is disabled; skipping scheduled report");
      return;
    }
    log.info("Scheduled report generation triggered");
    try {
      reportService.create(new ReportCreateDTO());
    } catch (ReportGenerationInProgressException e) {
      log.warn("Skipping scheduled report generation: {}", e.getMessage());
    }
  }
}
