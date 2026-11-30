package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;
import eu.bbmri_eric.quality.agent.dataquality.privacy.LaplaceSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyBudget;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PrivacyParameters;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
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

  EntityTotalObfuscator(NoiseLedger noiseLedger, RandomGenerator randomGenerator) {
    this.noiseLedger = noiseLedger;
    this.randomGenerator = randomGenerator;
  }

  /** Releases both totals (or leaves them null when the raw count is missing). */
  void obfuscate(Report report, PrivacyParameters parameters) {
    // Totals always use Laplace (pure ε-DP): at the small per-total ε the Gaussian standard
    // deviation would be several times larger than the Laplace scale and ruin utility.
    CountReleaser releaser =
        new CountReleaser(new LaplaceSampler(randomGenerator), parameters.minThreshold());
    LedgerReleaser ledgerReleaser = new LedgerReleaser(releaser, noiseLedger, report.getId());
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
    CountReleaser.Release release = releaser.release(total.toRequest(epsilonPerTotal));
    return (int) Math.round(release.value());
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
