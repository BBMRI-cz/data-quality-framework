package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.ReportPipelineStep;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * This pipeline step adds noise to a report's metrics: the check results are released by {@link
 * CheckResultObfuscator} and the entity totals by {@link EntityTotalObfuscator}, both through the
 * append-only noise ledger so repeated reports reuse previously published values instead of leaking
 * new noise.
 */
@Slf4j
@Component
class ObfuscationStep implements ReportPipelineStep {

  private final SettingsService settingsService;
  private final CheckResultObfuscator checkResults;
  private final EntityTotalObfuscator entityTotals;

  ObfuscationStep(
      SettingsService settingsService,
      CheckResultObfuscator checkResults,
      EntityTotalObfuscator entityTotals) {
    this.settingsService = settingsService;
    this.checkResults = checkResults;
    this.entityTotals = entityTotals;
  }

  @Override
  public Report execute(Report report) {
    PrivacyParameters parameters = PrivacyParameters.from(settingsService.getSettings());
    checkResults.obfuscate(report, parameters);
    entityTotals.obfuscate(report, parameters);
    log.info("Completed obfuscation for report id: {}", report.getId());
    return report;
  }

  @Override
  public int getOrder() {
    return OBFUSCATION_ORDER;
  }
}
