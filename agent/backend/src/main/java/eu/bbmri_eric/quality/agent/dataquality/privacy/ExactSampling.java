package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.math.BigInteger;
import java.util.random.RandomGenerator;

/** Exact integer samplers for differential privacy, using only integer randomness. */
final class ExactSampling {

  private ExactSampling() {}

  /** Draws a value uniformly from [0, bound) by masked rejection over {@code nextLong()} words. */
  static BigInteger uniform(RandomGenerator random, BigInteger bound) {
    int bitLength = bound.bitLength();
    int words = Math.max(1, (bitLength + 63) / 64);
    BigInteger candidate;
    do {
      candidate = BigInteger.ZERO;
      for (int word = 0; word < words; word++) {
        candidate = candidate.shiftLeft(64).or(unsignedLong(random.nextLong()));
      }
      candidate = candidate.shiftRight(words * 64 - bitLength);
    } while (candidate.compareTo(bound) >= 0);
    return candidate;
  }

  private static BigInteger unsignedLong(long bits) {
    BigInteger value = BigInteger.valueOf(bits & Long.MAX_VALUE);
    return bits < 0 ? value.setBit(63) : value;
  }

  /** Draws a Bernoulli(p) bit for the exact rational p in [0, 1]. */
  static boolean bernoulli(RandomGenerator random, Fraction p) {
    return uniform(random, p.denominator()).compareTo(p.numerator()) < 0;
  }

  /** Draws a Bernoulli(exp(-gamma)) bit for the exact non-negative rational gamma. */
  // CKS20 Algorithm 1
  static boolean bernoulliExp(RandomGenerator random, Fraction gamma) {
    if (gamma.compareTo(Fraction.ONE) > 0) {
      return repeatedBernoulliExp(random, gamma);
    }
    BigInteger k = BigInteger.ONE;
    while (bernoulli(random, gamma.dividedBy(k))) {
      k = k.add(BigInteger.ONE);
    }
    return k.testBit(0);
  }

  private static boolean repeatedBernoulliExp(RandomGenerator random, Fraction gamma) {
    BigInteger repeats = gamma.floor();
    for (BigInteger i = BigInteger.ZERO; i.compareTo(repeats) < 0; i = i.add(BigInteger.ONE)) {
      if (!bernoulliExp(random, Fraction.ONE)) {
        return false;
      }
    }
    return bernoulliExp(random, gamma.subtract(repeats));
  }

  /** Draws from the discrete Laplace distribution with the given exact positive scale. */
  // CKS20 Algorithm 2
  static BigInteger discreteLaplace(RandomGenerator random, Fraction scale) {
    BigInteger numerator = scale.numerator();
    while (true) {
      BigInteger remainder = uniform(random, numerator);
      if (!bernoulliExp(random, new Fraction(remainder, numerator))) {
        continue;
      }
      BigInteger quotient = BigInteger.ZERO;
      while (bernoulliExp(random, Fraction.ONE)) {
        quotient = quotient.add(BigInteger.ONE);
      }
      BigInteger magnitude =
          remainder.add(numerator.multiply(quotient)).divide(scale.denominator());
      boolean negative = bernoulli(random, Fraction.ONE_HALF);
      if (!negative || magnitude.signum() != 0) {
        return negative ? magnitude.negate() : magnitude;
      }
    }
  }

  /** Draws from the discrete Gaussian distribution with the given exact variance. */
  // CKS20 Algorithm 3
  static BigInteger discreteGaussian(RandomGenerator random, Fraction sigmaSquared) {
    BigInteger t = sigmaSquared.floor().sqrt().add(BigInteger.ONE);
    while (true) {
      BigInteger candidate = discreteLaplace(random, new Fraction(t, BigInteger.ONE));
      if (bernoulliExp(random, acceptanceGamma(candidate.abs(), t, sigmaSquared))) {
        return candidate;
      }
    }
  }

  private static Fraction acceptanceGamma(BigInteger magnitude, BigInteger t, Fraction variance) {
    BigInteger difference =
        t.multiply(variance.denominator()).multiply(magnitude).subtract(variance.numerator());
    BigInteger denominator =
        variance.numerator().multiply(variance.denominator()).multiply(t).multiply(t).shiftLeft(1);
    return new Fraction(difference.multiply(difference), denominator);
  }
}
