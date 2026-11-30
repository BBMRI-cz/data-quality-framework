package eu.bbmri_eric.quality.agent.dataquality.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import lombok.Getter;
import lombok.Setter;

/**
 * Data-independent description of the differential-privacy configuration that produced a report:
 * the configured mechanism and parameters plus the budget split and query sensitivities, so a
 * recipient can interpret the noise scale of the released values. Nullable fields are omitted from
 * the payload.
 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PrivacyMetadataDTO {

  private NoiseMechanism mechanism;

  private Double epsilon;

  private Double delta;

  private Integer minThreshold;

  private Double checkResultsEpsilon;

  private Double entityTotalEpsilon;

  private NoiseMechanism entityTotalMechanism;

  /** Largest sensitivity among the checks in this report; an upper bound for every check result. */
  private Integer resultSensitivity;

  private Integer patientTotalSensitivity;

  private Integer sampleTotalSensitivity;
}
