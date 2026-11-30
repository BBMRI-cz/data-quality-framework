package eu.bbmri_eric.quality.agent.dataquality.privacy;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;

/**
 * The sensitivity and mechanism policy of every kind of noise release. Single source of truth for
 * the values published to the central server as interpretation metadata.
 */
public final class ReleasePolicy {

  /** Sensitivity of a check result: one individual changes a count by at most 1. */
  public static final int CHECK_RESULT_SENSITIVITY = 1;

  /** Sensitivity of the patient total: one individual is one patient. */
  public static final int PATIENT_TOTAL_SENSITIVITY = 1;

  /**
   * Assumed maximum number of samples (secondary entities) per patient. Used as the sensitivity of
   * the noisy sample total; patients with more samples are protected proportionally less for this
   * number. Documented in docs/user/privacy.md.
   */
  public static final int SAMPLE_TOTAL_SENSITIVITY = 20;

  /** Mechanism the entity totals always use, regardless of the configured one. */
  public static final NoiseMechanism ENTITY_TOTAL_MECHANISM = NoiseMechanism.LAPLACE;

  private ReleasePolicy() {}
}
