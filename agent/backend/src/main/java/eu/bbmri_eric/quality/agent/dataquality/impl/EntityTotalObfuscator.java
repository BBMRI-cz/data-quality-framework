package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;
import eu.bbmri_eric.quality.agent.dataquality.privacy.LaplaceSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseRefreshPolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseRequest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/**
 * Obfuscates the two entity totals of one report (patients and samples), each released through the
 * noise ledger under its fixed release key with its own sensitivity.
 */
@Component
class EntityTotalObfuscator {

  private final NoiseLedger noiseLedger;
  private final RandomGenerator randomGenerator;
  private final Clock clock;

  EntityTotalObfuscator(NoiseLedger noiseLedger, RandomGenerator randomGenerator, Clock clock) {
    this.noiseLedger = noiseLedger;
    this.randomGenerator = randomGenerator;
    this.clock = clock;
  }

  /** Releases both totals (or leaves them null when the raw count is missing). */
  void obfuscate(Report report, PrivacyParameters parameters) {
    // Totals always use Laplace (pure ε-DP): at the small per-total ε the Gaussian standard
    // deviation would be several times larger than the Laplace scale and ruin utility.
    CountReleaser releaser =
        new CountReleaser(new LaplaceSampler(randomGenerator), parameters.minThreshold());
    NoiseRefreshPolicy refreshPolicy =
        new NoiseRefreshPolicy(LocalDateTime.now(clock), parameters.refreshPeriodDays());
    LedgerReleaser ledgerReleaser =
        new LedgerReleaser(
            releaser,
            LocalOnlyNoiseLedger.forReport(noiseLedger, report),
            report.getId(),
            refreshPolicy);
    double epsilonPerTotal = PrivacyBudget.epsilonPerEntityTotal(parameters.epsilon());
    report.setObfuscatedNumberOfEntities(
        release(patientTotal(report), ledgerReleaser, epsilonPerTotal));
    report.setObfuscatedNumberOfSecondaryEntities(
        release(sampleTotal(report), ledgerReleaser, epsilonPerTotal));
  }

  private Integer release(EntityTotal total, LedgerReleaser releaser, double epsilonPerTotal) {
    if (total.rawCount() == null) {
      return null;
    }
    CountReleaser.Release release = releaser.releaseRounded(total.toRequest(epsilonPerTotal));
    return (int) release.value();
  }

  private static EntityTotal patientTotal(Report report) {
    return new EntityTotal(
        ReleaseKey.PATIENT_TOTAL,
        ReleasePolicy.PATIENT_TOTAL_SENSITIVITY,
        report.getNumberOfEntities());
  }

  private static EntityTotal sampleTotal(Report report) {
    return new EntityTotal(
        ReleaseKey.SAMPLE_TOTAL,
        ReleasePolicy.SAMPLE_TOTAL_SENSITIVITY,
        report.getNumberOfSecondaryEntities());
  }

  private record EntityTotal(ReleaseKey key, int sensitivity, Integer rawCount) {

    private ReleaseRequest toRequest(double epsilon) {
      return new ReleaseRequest(key, rawCount, epsilon, sensitivity);
    }
  }
}
