package eu.bbmri_eric.quality.agent.dataquality.privacy;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import java.math.BigInteger;
import java.util.Objects;
import java.util.random.RandomGenerator;

/** Discrete Laplace sampler for (ε, 0)-differential privacy. Returns unclamped integer draws. */
public final class DiscreteLaplaceSampler implements NoiseSampler {

  private final RandomGenerator random;

  public DiscreteLaplaceSampler(RandomGenerator random) {
    this.random = Objects.requireNonNull(random, "random");
  }

  @Override
  public long sample(int count, double epsilon, int sensitivity) {
    if (!(epsilon > 0)) {
      throw new IllegalArgumentException("Epsilon must be positive, got: " + epsilon);
    }
    if (!(sensitivity > 0)) {
      throw new IllegalArgumentException("Sensitivity must be positive, got: " + sensitivity);
    }
    return count
        + ExactSampling.discreteLaplace(random, scale(epsilon, sensitivity)).longValueExact();
  }

  @Override
  public NoiseMechanism mechanism() {
    return NoiseMechanism.LAPLACE;
  }

  /** The exact scale sensitivity/ε: with ε = p/q as a fraction, the scale is sensitivity·q/p. */
  private static Fraction scale(double epsilon, int sensitivity) {
    Fraction exactEpsilon = Fraction.exact(epsilon);
    return new Fraction(
        exactEpsilon.denominator().multiply(BigInteger.valueOf(sensitivity)),
        exactEpsilon.numerator());
  }
}
