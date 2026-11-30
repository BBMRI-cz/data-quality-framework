package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.ReportPipelineStep;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseDraw;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;
import eu.bbmri_eric.quality.agent.dataquality.privacy.EpsilonAllocator;
import eu.bbmri_eric.quality.agent.dataquality.privacy.LaplaceSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * This pipeline step takes care of adding noise to a report's metrics: the individual check results
 * and the entity totals.
 *
 * <p>To prevent averaging attacks across repeated reports, a metric whose raw count stayed within
 * the refresh threshold of its anchor reuses the previously published noisy value instead of
 * drawing fresh noise. The reuse rule lives in {@link CountReleaser}; the previous release is read
 * from the append-only {@link NoiseDraw} ledger, keyed by {@link CheckHash} + stratum (or the
 * total's fixed name), so report deletion and check re-creation cannot discard it. Every fresh draw
 * appends one ledger row; reuses append nothing.
 *
 * <p>Check results use the configured noise mechanism with sensitivity {@link #RESULT_SENSITIVITY}.
 * Entity totals always use Laplace noise (pure ε-DP) and their own per-individual sensitivities,
 * since one patient can contribute many samples.
 */
@Slf4j
@Component
class ObfuscationStep implements ReportPipelineStep {

  static final int RESULT_SENSITIVITY = 1;
  static final int PATIENT_SENSITIVITY = 1;

  /**
   * Assumed maximum number of samples (secondary entities) per patient. Used as the sensitivity of
   * the noisy sample total; patients with more samples are protected proportionally less for this
   * number. Documented in docs/user/privacy.md.
   */
  static final int SECONDARY_ENTITY_SENSITIVITY = 20;

  /** Mechanism the entity totals always use, regardless of the configured one. */
  static final NoiseMechanism ENTITY_TOTAL_MECHANISM = NoiseMechanism.LAPLACE;

  /** Ledger metric keys of the two entity totals (never stratified). */
  static final String ENTITIES_METRIC_KEY = "total:entities";

  static final String SECONDARY_ENTITIES_METRIC_KEY = "total:secondary-entities";

  private final SettingsService settingsService;
  private final QualityCheckService qualityCheckService;
  private final NoiseLedgerRepository noiseLedgerRepository;
  private final NoiseLedgerSeeder noiseLedgerSeeder;
  private final RandomGenerator randomGenerator;

  ObfuscationStep(
      SettingsService settingsService,
      QualityCheckService qualityCheckService,
      NoiseLedgerRepository noiseLedgerRepository,
      NoiseLedgerSeeder noiseLedgerSeeder,
      RandomGenerator randomGenerator) {
    this.settingsService = settingsService;
    this.qualityCheckService = qualityCheckService;
    this.noiseLedgerRepository = noiseLedgerRepository;
    this.noiseLedgerSeeder = noiseLedgerSeeder;
    this.randomGenerator = randomGenerator;
  }

  @Override
  public Report execute(Report report) {
    noiseLedgerSeeder.seedIfEmpty();
    SettingsDTO settings = settingsService.getSettings();
    PrivacyParameters parameters = PrivacyParameters.from(settings);
    List<QualityCheckDTO> qualityChecks = qualityCheckService.findAll();
    obfuscateResults(report, parameters, qualityChecks);
    obfuscateEntityTotals(report, parameters);
    log.info("Completed obfuscation for report id: {}", report.getId());
    return report;
  }

  @Override
  public int getOrder() {
    return OBFUSCATION_ORDER;
  }

  private void obfuscateResults(
      Report report, PrivacyParameters parameters, List<QualityCheckDTO> qualityChecks) {
    List<Result> results = resultsWithNonNullRawValues(report.getResults());
    if (results.isEmpty()) {
      return;
    }
    log.debug("Adding obfuscated values for report id: {}", report.getId());
    CountReleaser releaser =
        new CountReleaser(
            NoiseSampler.of(parameters.mechanism(), randomGenerator, parameters.delta()),
            parameters.minThreshold());
    List<Double> epsilons =
        allocateBudget(results, parameters, preferredBudgetByCheckId(qualityChecks));
    Map<Long, String> queryByCheckId = queriesByCheckId(qualityChecks);
    Map<CheckInstanceKey, PreviousRelease> previousReleases =
        previousReleasesByMetricKey(results, queryByCheckId);
    for (int i = 0; i < results.size(); i++) {
      Result result = results.get(i);
      CheckInstanceKey key = CheckInstanceKey.of(result, queryByCheckId);
      CountReleaser.Release release =
          releaser.release(
              result.getRawValue(), previousReleases.get(key), epsilons.get(i), RESULT_SENSITIVITY);
      result.setObfuscatedValue(release.value());
      result.setEpsilon(release.epsilon());
      if (!release.reused()) {
        // The in-memory map lets a second result with the same key in this very report reuse the
        // draw just made instead of appending a second, independent one.
        previousReleases.put(
            key, new PreviousRelease(release.value(), result.getRawValue(), release.epsilon()));
        noiseLedgerRepository.save(
            new NoiseDraw(
                key.metricKey(),
                key.stratum(),
                result.getRawValue(),
                release.value(),
                release.epsilon(),
                RESULT_SENSITIVITY,
                parameters.mechanism(),
                LocalDateTime.now(),
                report.getId()));
      }
    }
  }

  private void obfuscateEntityTotals(Report report, PrivacyParameters parameters) {
    // Totals always use Laplace (pure ε-DP): at the small per-total ε the Gaussian standard
    // deviation would be several times larger than the Laplace scale and ruin utility.
    CountReleaser releaser =
        new CountReleaser(new LaplaceSampler(randomGenerator), parameters.minThreshold());
    double epsilonPerTotal = PrivacyBudget.epsilonPerEntityTotal(parameters.epsilon());
    report.setObfuscatedNumberOfEntities(
        releaseTotal(
            report.getNumberOfEntities(),
            ENTITIES_METRIC_KEY,
            releaser,
            epsilonPerTotal,
            PATIENT_SENSITIVITY,
            report.getId()));
    report.setObfuscatedNumberOfSecondaryEntities(
        releaseTotal(
            report.getNumberOfSecondaryEntities(),
            SECONDARY_ENTITIES_METRIC_KEY,
            releaser,
            epsilonPerTotal,
            SECONDARY_ENTITY_SENSITIVITY,
            report.getId()));
  }

  /** Releases one total: takes the previous release from the ledger, then releases or reuses. */
  private Integer releaseTotal(
      Integer count,
      String metricKey,
      CountReleaser releaser,
      double epsilon,
      int sensitivity,
      Long reportId) {
    if (count == null) {
      return null;
    }
    PreviousRelease previous = newestLedgerRelease(metricKey).orElse(null);
    CountReleaser.Release release = releaser.release(count, previous, epsilon, sensitivity);
    int released = (int) Math.round(release.value());
    if (!release.reused()) {
      noiseLedgerRepository.save(
          new NoiseDraw(
              metricKey,
              null,
              count,
              (double) released,
              release.epsilon(),
              sensitivity,
              ENTITY_TOTAL_MECHANISM,
              LocalDateTime.now(),
              reportId));
    }
    return released;
  }

  /** The newest ledger release of a non-stratified metric key, if any. */
  private Optional<PreviousRelease> newestLedgerRelease(String metricKey) {
    return noiseLedgerRepository.findByMetricKeyInOrderByIdDesc(List.of(metricKey)).stream()
        .filter(draw -> draw.getStratum() == null)
        .findFirst()
        .map(ObfuscationStep::toPreviousRelease);
  }

  /**
   * The newest ledger release for every (query hash, stratum) present in the current results. Rows
   * come newest-first, so the first row seen per key wins; results without a row draw fresh noise.
   */
  private Map<CheckInstanceKey, PreviousRelease> previousReleasesByMetricKey(
      List<Result> currentResults, Map<Long, String> queryByCheckId) {
    Set<String> metricKeys =
        currentResults.stream()
            .map(result -> CheckInstanceKey.of(result, queryByCheckId).metricKey())
            .collect(Collectors.toSet());
    Map<CheckInstanceKey, PreviousRelease> previousReleases = new HashMap<>();
    for (NoiseDraw draw : noiseLedgerRepository.findByMetricKeyInOrderByIdDesc(metricKeys)) {
      previousReleases.putIfAbsent(
          new CheckInstanceKey(draw.getMetricKey(), draw.getStratum()), toPreviousRelease(draw));
    }
    return previousReleases;
  }

  private static PreviousRelease toPreviousRelease(NoiseDraw draw) {
    return new PreviousRelease(draw.getReleasedValue(), draw.getRawValue(), draw.getEpsilon());
  }

  private static List<Result> resultsWithNonNullRawValues(List<Result> results) {
    return results.stream().filter(r -> r.getRawValue() != null).toList();
  }

  private List<Double> allocateBudget(
      List<Result> results, PrivacyParameters parameters, Map<Long, Double> preferredBudget) {
    return EpsilonAllocator.allocate(
        PrivacyBudget.epsilonForCheckResults(parameters.epsilon()),
        results.stream().map(Result::getCheckId).toList(),
        preferredBudget);
  }

  private static Map<Long, Double> preferredBudgetByCheckId(List<QualityCheckDTO> qualityChecks) {
    return qualityChecks.stream()
        .filter(qc -> qc.getEpsilonBudget() != null)
        .collect(Collectors.toMap(QualityCheckDTO::getId, QualityCheckDTO::getEpsilonBudget));
  }

  static Map<Long, String> queriesByCheckId(List<QualityCheckDTO> qualityChecks) {
    Map<Long, String> queryByCheckId = new HashMap<>();
    for (QualityCheckDTO qualityCheck : qualityChecks) {
      queryByCheckId.put(qualityCheck.getId(), qualityCheck.getQuery());
    }
    return queryByCheckId;
  }

  private record CheckInstanceKey(String metricKey, String stratum) {
    private static CheckInstanceKey of(Result result, Map<Long, String> queryByCheckId) {
      return new CheckInstanceKey(
          CheckHash.of(queryByCheckId.get(result.getCheckId()), result.getCheckId()),
          result.getStratum());
    }
  }
}
