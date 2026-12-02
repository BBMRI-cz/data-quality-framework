package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDistribution;
import eu.bbmri_eric.quality.agent.dataquality.dto.ObfuscatedReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.PrivacyMetadataDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKeys;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * Assembles the privacy-safe version of a report that is sent to the central server. All
 * check-result values are ratios of a noisy count over the noisy patient total, rounded to two
 * decimals; check identities are exposed only as a SHA-256 hash of the query text (never the query
 * or the check name); entity totals come from the noisy totals stored on the report.
 *
 * <p>The payload also carries data-independent interpretation metadata: the agent version and the
 * configured privacy parameters with their budget split and query sensitivities.
 */
@Slf4j
@Component
class ObfuscatedReportAssembler {

  private final QualityCheckService qualityCheckService;
  private final SettingsService settingsService;
  private final BuildProperties buildProperties;

  ObfuscatedReportAssembler(
      QualityCheckService qualityCheckService,
      SettingsService settingsService,
      BuildProperties buildProperties) {
    this.qualityCheckService = qualityCheckService;
    this.settingsService = settingsService;
    this.buildProperties = buildProperties;
  }

  ObfuscatedReportDTO assemble(Report report) {
    ReleaseKeys releaseKeys = ReleaseKeys.of(qualityCheckService.findAll());
    List<QualityCheckResultDTO> results =
        (report.getResults() == null ? List.<Result>of() : report.getResults())
            .stream()
                .map(
                    result ->
                        toObfuscatedResult(
                            result, report.getObfuscatedNumberOfEntities(), releaseKeys))
                .toList();
    log.debug("Prepared obfuscated report {} with {} results", report.getId(), results.size());
    ObfuscatedReportDTO dto =
        new ObfuscatedReportDTO(
            results,
            report.getObfuscatedNumberOfEntities(),
            report.getObfuscatedNumberOfSecondaryEntities());
    addInterpretationMetadata(dto);
    return dto;
  }

  /**
   * Adds the data-independent metadata a recipient needs to interpret the released values: agent
   * version and configured privacy parameters with the budget split and query sensitivities.
   */
  private void addInterpretationMetadata(ObfuscatedReportDTO dto) {
    SettingsDTO settings = settingsService.getSettings();
    PrivacyParameters parameters = PrivacyParameters.from(settings);
    dto.setAgentVersion(buildProperties.getVersion());
    dto.setPrivacy(privacyMetadata(settings, parameters));
  }

  private static PrivacyMetadataDTO privacyMetadata(
      SettingsDTO settings, PrivacyParameters parameters) {
    PrivacyMetadataDTO privacy = new PrivacyMetadataDTO();
    privacy.setMechanism(NoiseDistribution.of(parameters.mechanism()));
    privacy.setEpsilon(parameters.epsilon());
    privacy.setDelta(parameters.delta());
    privacy.setMinThreshold(settings.getMinThreshold());
    privacy.setCheckResultsEpsilon(PrivacyBudget.epsilonForCheckResults(parameters.epsilon()));
    privacy.setEntityTotalEpsilon(PrivacyBudget.epsilonPerEntityTotal(parameters.epsilon()));
    privacy.setEntityTotalMechanism(NoiseDistribution.of(ReleasePolicy.ENTITY_TOTAL_MECHANISM));
    privacy.setResultSensitivity(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    privacy.setPatientTotalSensitivity(ReleasePolicy.PATIENT_TOTAL_SENSITIVITY);
    privacy.setSampleTotalSensitivity(ReleasePolicy.SAMPLE_TOTAL_SENSITIVITY);
    return privacy;
  }

  private static QualityCheckResultDTO toObfuscatedResult(
      Result result, Integer obfuscatedPatientCount, ReleaseKeys releaseKeys) {
    Double ratio = ratio(result, obfuscatedPatientCount);
    Double boundedRatio = null;
    if (ratio != null) {
      double rounded = BigDecimal.valueOf(ratio).setScale(2, RoundingMode.HALF_UP).doubleValue();
      boundedRatio = Math.clamp(rounded, 0.0, 1.0);
    }
    return new QualityCheckResultDTO(
        checkIdWithStratum(result, releaseKeys), result.getCheckName(), boundedRatio);
  }

  private static Double ratio(Result result, Integer numberOfEntities) {
    if (numberOfEntities == null || result.getObfuscatedValue() == null) {
      return null;
    }
    if (numberOfEntities == 0) {
      return 0.0;
    }
    return result.getObfuscatedValue() / numberOfEntities;
  }

  private static String checkIdWithStratum(Result result, ReleaseKeys releaseKeys) {
    String checkId = releaseKeys.forCheck(result.getCheckId()).value();
    return result.getStratum() != null
        ? "%s (%s)".formatted(checkId, result.getStratum())
        : checkId;
  }
}
