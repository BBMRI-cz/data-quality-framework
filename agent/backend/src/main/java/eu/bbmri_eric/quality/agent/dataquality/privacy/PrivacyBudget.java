package eu.bbmri_eric.quality.agent.dataquality.privacy;

/**
 * Privacy-budget policy for a single report: how the report's epsilon budget is split between check
 * results and entity totals. When published values get fresh noise is decided independently of the
 * data by {@link NoiseRefreshPolicy}.
 */
public final class PrivacyBudget {

  /** Fraction reserved for the entity totals (each total consumes half of this share). */
  private static final double ENTITY_TOTALS_EPSILON_FRACTION = 0.2;

  private PrivacyBudget() {}

  /** Epsilon share of a report's budget that is split among the quality check results (80%). */
  public static double epsilonForCheckResults(double totalEpsilon) {
    return totalEpsilon * (1.0 - ENTITY_TOTALS_EPSILON_FRACTION);
  }

  /** Epsilon share per entity total (half of the totals' 20% share). */
  public static double epsilonPerEntityTotal(double totalEpsilon) {
    return totalEpsilon * ENTITY_TOTALS_EPSILON_FRACTION / 2;
  }
}
