package eu.bbmri_eric.quality.agent.dataquality.dto;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import lombok.Data;

/** One noise release to append to the ledger; {@code drawnAt} is stamped by the service. */
@Data
public class NoiseDrawDTO {

  private String releaseKey;
  private Integer rawValue;
  private Double releasedValue;
  private Double epsilon;
  private Integer sensitivity;
  private NoiseMechanism mechanism;
  private Long reportId;
}
