package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class NoiseSamplerTest {

  /** Delegates only {@code nextLong()} and fails on any floating-point randomness. */
  private static final class IntegerOnlyRandom implements RandomGenerator {

    private final SplittableRandom source;

    IntegerOnlyRandom(long seed) {
      this.source = new SplittableRandom(seed);
    }

    @Override
    public long nextLong() {
      return source.nextLong();
    }

    @Override
    public double nextDouble() {
      throw new AssertionError("Floating-point randomness must not be used");
    }

    @Override
    public float nextFloat() {
      throw new AssertionError("Floating-point randomness must not be used");
    }

    @Override
    public double nextGaussian() {
      throw new AssertionError("Floating-point randomness must not be used");
    }
  }

  @Test
  void sample_laplaceWithNonPositiveEpsilon_throws() {
    DiscreteLaplaceSampler sampler = new DiscreteLaplaceSampler(new SplittableRandom(1));
    assertThatThrownBy(() -> sampler.sample(100, 0.0, 1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Epsilon must be positive");
    assertThatThrownBy(() -> sampler.sample(100, Double.NaN, 1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Epsilon must be positive");
  }

  @Test
  void sample_laplaceWithNonPositiveSensitivity_throws() {
    DiscreteLaplaceSampler sampler = new DiscreteLaplaceSampler(new SplittableRandom(1));
    assertThatThrownBy(() -> sampler.sample(100, 1.0, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Sensitivity must be positive");
  }

  @Test
  void sample_neverUsesFloatingPointRandomness() {
    NoiseSampler laplace = new DiscreteLaplaceSampler(new IntegerOnlyRandom(1L));
    NoiseSampler gaussian = new DiscreteGaussianSampler(new IntegerOnlyRandom(2L), 1e-8);
    for (int i = 0; i < 1_000; i++) {
      laplace.sample(1_000, 0.5, 1);
      gaussian.sample(1_000, 1.0, 1);
    }
  }

  @Test
  void sample_laplaceMatchesDiscreteLaplaceDistribution() {
    DiscreteLaplaceSampler sampler = new DiscreteLaplaceSampler(new SplittableRandom(3L));
    int samples = 100_000;
    long[] hits = new long[7];
    double sum = 0;
    double sumSquares = 0;
    for (int i = 0; i < samples; i++) {
      long noise = sampler.sample(1_000, 0.5, 1) - 1_000;
      if (Math.abs(noise) <= 3) {
        hits[(int) noise + 3]++;
      }
      sum += noise;
      sumSquares += (double) noise * noise;
    }
    double p = Math.exp(-0.5);
    double pmfZero = (1 - p) / (1 + p);
    for (int magnitude = 0; magnitude <= 3; magnitude++) {
      double expected = pmfZero * Math.pow(p, magnitude);
      for (int sign = -1; sign <= 1; sign += 2) {
        double observed = hits[magnitude * sign + 3] / (double) samples;
        assertThat(observed).isBetween(0.95 * expected, 1.05 * expected);
      }
    }
    double mean = sum / samples;
    assertThat(mean).isBetween(-0.05, 0.05);
    double expectedVariance = 2 * p / Math.pow(1 - p, 2);
    assertThat(sumSquares / samples - mean * mean)
        .isBetween(0.95 * expectedVariance, 1.05 * expectedVariance);
  }

  @Test
  void sample_laplaceNoiseScaleMatchesEpsilonOverSensitivity() {
    // Seeded deterministic estimate of discrete Laplace MAE: E|X| = b = sensitivity / epsilon.
    DiscreteLaplaceSampler sampler = new DiscreteLaplaceSampler(new SplittableRandom(20261030L));
    int sensitivity = 20;
    double epsilon = 0.1;
    double sumAbsError = 0;
    int samples = 20_000;
    for (int i = 0; i < samples; i++) {
      sumAbsError += Math.abs(sampler.sample(10_000, epsilon, sensitivity) - 10_000);
    }
    assertThat(sumAbsError / samples).isBetween(190.0, 210.0);
  }

  @Test
  void sample_gaussianRejectsEpsilonAboveOne() {
    DiscreteGaussianSampler sampler = new DiscreteGaussianSampler(new SplittableRandom(1), 1e-8);
    assertThatThrownBy(() -> sampler.sample(100, 1.1, 1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Epsilon must be in (0, 1]");
  }

  @Test
  void constructor_gaussianRejectsInvalidDelta() {
    assertThatThrownBy(() -> new DiscreteGaussianSampler(new SplittableRandom(1), 0.0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Delta must be in (0, 1)");
    assertThatThrownBy(() -> new DiscreteGaussianSampler(new SplittableRandom(1), Double.NaN))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Delta must be in (0, 1)");
  }

  @Test
  void sample_gaussianMatchesDiscreteGaussianDistribution() {
    DiscreteGaussianSampler sampler = new DiscreteGaussianSampler(new SplittableRandom(7L), 1e-8);
    double sigma = DiscreteGaussianSampler.standardDeviation(1.0, 1e-8, 1.0);
    int samples = 50_000;
    long zeros = 0;
    double sum = 0;
    double sumSquares = 0;
    for (int i = 0; i < samples; i++) {
      double noise = sampler.sample(1_000, 1.0, 1) - 1_000;
      if (noise == 0) {
        zeros++;
      }
      sum += noise;
      sumSquares += noise * noise;
    }
    double mean = sum / samples;
    assertThat(mean).isBetween(-0.1, 0.1);
    assertThat(sumSquares / samples - mean * mean)
        .isBetween(0.97 * sigma * sigma, 1.03 * sigma * sigma);
    int k = (int) (20 * sigma);
    double partitionSum = 0;
    for (int value = -k; value <= k; value++) {
      partitionSum += Math.exp(-value * value / (2 * sigma * sigma));
    }
    double expectedZeroFrequency = 1 / partitionSum;
    assertThat(zeros / (double) samples)
        .isBetween(0.95 * expectedZeroFrequency, 1.05 * expectedZeroFrequency);
  }

  @Test
  void of_selectsTheConfiguredSamplerExhaustively() {
    assertThat(NoiseSampler.of(NoiseMechanism.LAPLACE, new SplittableRandom(1), 1e-8))
        .isInstanceOf(DiscreteLaplaceSampler.class);
    assertThat(NoiseSampler.of(NoiseMechanism.GAUSSIAN, new SplittableRandom(1), 1e-8))
        .isInstanceOf(DiscreteGaussianSampler.class);
  }
}
