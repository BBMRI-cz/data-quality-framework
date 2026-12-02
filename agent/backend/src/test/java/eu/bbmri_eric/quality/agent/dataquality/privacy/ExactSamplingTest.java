package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class ExactSamplingTest {

  private static final int DRAWS = 100_000;

  @Test
  void bernoulliExp_zeroGamma_alwaysTrue() {
    RandomGenerator random = new SplittableRandom(1L);
    int successes = 0;
    for (int i = 0; i < DRAWS; i++) {
      if (ExactSampling.bernoulliExp(random, Fraction.ZERO)) {
        successes++;
      }
    }
    assertThat(successes).isEqualTo(DRAWS);
  }

  @Test
  void bernoulliExp_positiveGamma_frequencyMatchesExpMinusGamma() {
    assertFrequencyMatches(Math.exp(-0.5), 2L, 0.5);
    assertFrequencyMatches(Math.exp(-1.0), 3L, 1.0);
    assertFrequencyMatches(Math.exp(-2.5), 4L, 2.5);
  }

  private static void assertFrequencyMatches(double expected, long seed, double gamma) {
    RandomGenerator random = new SplittableRandom(seed);
    int successes = 0;
    for (int i = 0; i < DRAWS; i++) {
      if (ExactSampling.bernoulliExp(random, Fraction.exact(gamma))) {
        successes++;
      }
    }
    double observed = successes / (double) DRAWS;
    double standardError = Math.sqrt(expected * (1 - expected) / DRAWS);
    assertThat(Math.abs(observed - expected)).isLessThan(4 * standardError);
  }

  @Test
  void uniform_staysInRangeForLargeAndUnitBounds() {
    RandomGenerator random = new SplittableRandom(5L);
    BigInteger largeBound = BigInteger.ONE.shiftLeft(100).add(BigInteger.valueOf(7));
    for (int i = 0; i < 1_000; i++) {
      BigInteger drawn = ExactSampling.uniform(random, largeBound);
      assertThat(drawn.signum()).isNotNegative();
      assertThat(drawn.compareTo(largeBound)).isLessThan(0);
    }
    for (int i = 0; i < 100; i++) {
      assertThat(ExactSampling.uniform(random, BigInteger.ONE)).isZero();
    }
  }

  @Test
  void fraction_exactMatchesBinaryValueOfDouble() {
    Fraction exact = Fraction.exact(0.1);
    BigDecimal binaryValue = new BigDecimal(0.1);
    assertThat(
            new BigDecimal(exact.numerator())
                .compareTo(binaryValue.multiply(new BigDecimal(exact.denominator()))))
        .isZero();
  }

  @Test
  void fraction_reducesByGcd() {
    Fraction reduced = new Fraction(BigInteger.valueOf(6), BigInteger.valueOf(4));
    assertThat(reduced.numerator()).isEqualTo(BigInteger.valueOf(3));
    assertThat(reduced.denominator()).isEqualTo(BigInteger.valueOf(2));
  }
}
