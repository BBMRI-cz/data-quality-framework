package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;
import eu.bbmri_eric.quality.agent.dataquality.privacy.EpsilonAllocator;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseRefreshPolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKeys;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseRequest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Obfuscates the check results of one report: each raw count is released through the noise ledger
 * under the release key of its check, so repeated reports reuse the published value until the
 * data-independent refresh policy falls due — a period elapse or an admin refresh request. Fresh
 * draws use the configured mechanism and the per-result epsilon share of the check-results budget.
 */
@Slf4j
@Component
class CheckResultObfuscator {

  private final QualityCheckService qualityCheckService;
  private final NoiseLedger noiseLedger;
  private final RandomGenerator randomGenerator;
  private final Clock clock;

  CheckResultObfuscator(
      QualityCheckService qualityCheckService,
      NoiseLedger noiseLedger,
      RandomGenerator randomGenerator,
      Clock clock) {
    this.qualityCheckService = qualityCheckService;
    this.noiseLedger = noiseLedger;
    this.randomGenerator = randomGenerator;
    this.clock = clock;
  }

  /** Releases every result with a raw value and stores its obfuscated value and epsilon. */
  void obfuscate(Report report, PrivacyParameters parameters) {
    List<Result> results = resultsWithRawValue(report);
    if (results.isEmpty()) {
      return;
    }
    log.debug("Adding obfuscated values for report id: {}", report.getId());
    List<QualityCheckDTO> checks = qualityCheckService.findAll();
    List<Double> epsilons = allocateBudget(results, parameters, checks);
    LedgerReleaser releaser = newReleaser(report, parameters);
    List<PendingRelease> pending = pendingReleases(results, ReleaseKeys.of(checks), epsilons);
    pending.forEach(pendingRelease -> publish(pendingRelease, releaser));
  }

  private void publish(PendingRelease pending, LedgerReleaser releaser) {
    CountReleaser.Release release = releaser.release(pending.request());
    pending.result().setObfuscatedValue(release.value());
    pending.result().setEpsilon(release.epsilon());
  }

  /** One result awaiting its release: the ledger request decided up front. */
  private record PendingRelease(Result result, ReleaseRequest request) {}

  private static List<PendingRelease> pendingReleases(
      List<Result> results, ReleaseKeys releaseKeys, List<Double> epsilons) {
    return IntStream.range(0, results.size())
        .mapToObj(
            i ->
                new PendingRelease(
                    results.get(i), releaseRequest(results.get(i), releaseKeys, epsilons.get(i))))
        .toList();
  }

  private static ReleaseRequest releaseRequest(
      Result result, ReleaseKeys releaseKeys, double epsilon) {
    return new ReleaseRequest(
        releaseKeys.forCheck(result.getCheckId()),
        result.getRawValue(),
        epsilon,
        ReleasePolicy.CHECK_RESULT_SENSITIVITY);
  }

  private LedgerReleaser newReleaser(Report report, PrivacyParameters parameters) {
    NoiseSampler sampler =
        NoiseSampler.of(parameters.mechanism(), randomGenerator, parameters.delta());
    CountReleaser releaser = new CountReleaser(sampler, parameters.minThreshold());
    NoiseRefreshPolicy refreshPolicy =
        new NoiseRefreshPolicy(LocalDateTime.now(clock), parameters.refreshPeriodDays());
    return new LedgerReleaser(
        releaser,
        LocalOnlyNoiseLedger.forReport(noiseLedger, report),
        report.getId(),
        refreshPolicy);
  }

  private static List<Result> resultsWithRawValue(Report report) {
    return report.getResults() == null
        ? List.of()
        : report.getResults().stream().filter(r -> r.getRawValue() != null).toList();
  }

  private static List<Double> allocateBudget(
      List<Result> results, PrivacyParameters parameters, List<QualityCheckDTO> checks) {
    return EpsilonAllocator.allocate(
        PrivacyBudget.epsilonForCheckResults(parameters.epsilon()),
        results.stream().map(Result::getCheckId).toList(),
        preferredBudgetByCheckId(checks));
  }

  private static Map<Long, Double> preferredBudgetByCheckId(List<QualityCheckDTO> checks) {
    return checks.stream()
        .filter(qc -> qc.getEpsilonBudget() != null)
        .collect(Collectors.toMap(QualityCheckDTO::getId, QualityCheckDTO::getEpsilonBudget));
  }
}
