package eu.bbmri_eric.quality.agent.dataquality.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** Epsilon cost of a manual noise refresh, shown to the admin before the request is recorded. */
@Setter
@Getter
@Schema(description = "Cost preview of a manual noise refresh")
public class NoiseRefreshPreviewDTO {

  @Schema(description = "Number of published values that will get a fresh draw", example = "3")
  private int releaseCount;

  @Schema(description = "Epsilon the fresh draws of this refresh will spend", example = "10.0")
  private double epsilonCost;

  @Schema(
      description = "Epsilon spent by all recorded draws in the last 365 days",
      example = "24.5")
  private double epsilonSpentLast365Days;
}
