package eu.bbmri_eric.quality.agent.dataquality.privacy;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * Discrete Gaussian sampler for (ε, δ)-differential privacy with ε in (0, 1]. Returns unclamped
 * integer draws.
 */
public final class DiscreteGaussianSampler implements NoiseSampler {

  private final RandomGenerator random;
  private final double delta;

  /**
   * @param random the randomness source
   * @param delta the δ for (ε, δ)-privacy, validated once here instead of on every draw
   */
  public DiscreteGaussianSampler(RandomGenerator random, double delta) {
    this.random = Objects.requireNonNull(random, "random");
    if (!(delta > 0 && delta < 1)) {
      throw new IllegalArgumentException("Delta must be in (0, 1), got: " + delta);
    }
    this.delta = delta;
  }

  @Override
  public long sample(int count, double epsilon, int sensitivity) {
    if (!(epsilon > 0 && epsilon <= 1.0)) {
      throw new IllegalArgumentException("Epsilon must be in (0, 1], got: " + epsilon);
    }
    if (!(sensitivity > 0)) {
      throw new IllegalArgumentException("Sensitivity must be positive, got: " + sensitivity);
    }
    double sigma = standardDeviation(epsilon, delta, sensitivity);
    return count + ExactSampling.discreteGaussian(random, variance(sigma)).longValueExact();
  }

  @Override
  public NoiseMechanism mechanism() {
    return NoiseMechanism.GAUSSIAN;
  }

  /** σ = sensitivity · √(2·ln(1.25/δ)) / ε */
  static double standardDeviation(double epsilon, double delta, double sensitivity) {
    return sensitivity * Math.sqrt(2.0 * Math.log(1.25 / delta)) / epsilon;
  }

  /** Represents the variance double exactly, nudged up to the next representable value. */
  private static Fraction variance(double sigma) {
    return Fraction.exact(Math.nextUp(sigma * sigma));
  }
}
