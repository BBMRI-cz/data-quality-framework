package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;

/** An exact non-negative rational number used by the integer noise samplers. */
record Fraction(BigInteger numerator, BigInteger denominator) implements Comparable<Fraction> {

  static final Fraction ZERO = new Fraction(BigInteger.ZERO, BigInteger.ONE);
  static final Fraction ONE = new Fraction(BigInteger.ONE, BigInteger.ONE);
  static final Fraction ONE_HALF = new Fraction(BigInteger.ONE, BigInteger.TWO);

  Fraction {
    Objects.requireNonNull(numerator, "numerator");
    Objects.requireNonNull(denominator, "denominator");
    if (denominator.signum() <= 0) {
      throw new IllegalArgumentException("Denominator must be positive, got: " + denominator);
    }
    if (numerator.signum() < 0) {
      throw new IllegalArgumentException(
          "Numerator must be non-negative, got: " + numerator + "/" + denominator);
    }
    BigInteger gcd = numerator.gcd(denominator);
    if (!gcd.equals(BigInteger.ONE)) {
      numerator = numerator.divide(gcd);
      denominator = denominator.divide(gcd);
    }
  }

  static Fraction of(long numerator, long denominator) {
    return new Fraction(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
  }

  /** Represents the exact binary value of a finite non-negative double as a fraction. */
  static Fraction exact(double value) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException("Value must be finite and non-negative, got: " + value);
    }
    BigDecimal decimal = new BigDecimal(value);
    return decimal.scale() >= 0
        ? new Fraction(decimal.unscaledValue(), BigInteger.TEN.pow(decimal.scale()))
        : new Fraction(
            decimal.unscaledValue().multiply(BigInteger.TEN.pow(-decimal.scale())), BigInteger.ONE);
  }

  BigInteger floor() {
    return numerator.divide(denominator);
  }

  Fraction dividedBy(BigInteger divisor) {
    return new Fraction(numerator, denominator.multiply(divisor));
  }

  Fraction subtract(BigInteger whole) {
    return new Fraction(numerator.subtract(whole.multiply(denominator)), denominator);
  }

  @Override
  public int compareTo(Fraction other) {
    return numerator
        .multiply(other.denominator)
        .compareTo(other.numerator.multiply(this.denominator));
  }
}
