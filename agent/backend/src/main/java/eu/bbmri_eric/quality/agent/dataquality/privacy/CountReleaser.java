package eu.bbmri_eric.quality.agent.dataquality.privacy;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import java.util.Objects;

/**
 * The single place that publishes noisy counts: it reuses the previously published value when the
 * caller's refresh policy says no fresh draw is due, and draws fresh noise otherwise. It holds only
 * what each release needs — one explicit sampler and the suppression threshold — so it can never
 * carry a contradictory (e.g. Gaussian-configured but Laplace-sampling) state. The decision itself
 * lives in {@link NoiseRefreshPolicy}, which never looks at raw counts (#866).
 */
public final class CountReleaser {

  /** The outcome of one release: the published value, the epsilon spent, and reuse flag. */
  public record Release(double value, double epsilon, boolean reused) {}

  private final NoiseSampler sampler;
  private final double minThreshold;

  public CountReleaser(NoiseSampler sampler, double minThreshold) {
    this.sampler = Objects.requireNonNull(sampler, "sampler");
    this.minThreshold = minThreshold;
  }

  /**
   * Releases a count: when no fresh draw is due and a previous release exists, republishes the
   * previous value with the current suppression applied — without consuming any randomness,
   * whatever the current raw count is. Otherwise draws fresh noise with the per-release epsilon and
   * the sampler selected at construction. Reused results carry the epsilon of the previous release
   * (falling back to this release's epsilon when the ledger recorded none); fresh draws carry the
   * epsilon of this draw.
   */
  public Release release(ReleaseRequest request, PreviousRelease previous, boolean freshDrawDue) {
    if (previous != null && !freshDrawDue) {
      double spentEpsilon = previous.epsilon() != null ? previous.epsilon() : request.epsilon();
      double suppressed = LowCountSuppression.apply(previous.published(), minThreshold);
      return new Release(suppressed, spentEpsilon, true);
    }
    double draw = sampler.sample(request.count(), request.epsilon(), request.sensitivity());
    return new Release(LowCountSuppression.apply(draw, minThreshold), request.epsilon(), false);
  }

  /** The mechanism fresh draws from this releaser use, for recording in the noise ledger. */
  public NoiseMechanism mechanism() {
    return sampler.mechanism();
  }
}
