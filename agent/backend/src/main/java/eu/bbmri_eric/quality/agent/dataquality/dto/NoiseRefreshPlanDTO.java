package eu.bbmri_eric.quality.agent.dataquality.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Noise refresh plan shown in the generate-report dialog (#866). */
@Setter
@Getter
@Schema(description = "Noise refresh plan of the next report")
public class NoiseRefreshPlanDTO {

  @Schema(
      description = "Epsilon spent by all recorded draws in the last 365 days",
      example = "24.5")
  private double epsilonSpentLast365Days;

  @Schema(
      description =
          "One entry per quality check, in the order of the quality checks, "
              + "followed by one entry for the patient and sample totals")
  private List<NoiseRefreshValueDTO> values;
}
