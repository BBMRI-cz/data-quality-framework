package eu.bbmri_eric.quality.agent.dataquality.dto;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;

/** The noise distribution a report's values were released with, as sent to the central server. */
public enum NoiseDistribution {
  DISCRETE_LAPLACE,
  DISCRETE_GAUSSIAN;

  public static NoiseDistribution of(NoiseMechanism mechanism) {
    return switch (mechanism) {
      case LAPLACE -> DISCRETE_LAPLACE;
      case GAUSSIAN -> DISCRETE_GAUSSIAN;
    };
  }
}
