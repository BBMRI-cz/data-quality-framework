package eu.bbmri_eric.quality.agent.dataquality.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Selection for a manual noise refresh: which published values should get a fresh draw (#866). */
@Setter
@Getter
@Schema(description = "Manual noise refresh selection")
public class NoiseRefreshRequestDTO {

  @Schema(
      description = "IDs of the quality checks whose published value should get a fresh draw",
      example = "[1, 2]")
  private List<Long> checkIds;

  @Schema(description = "Also refresh the published patient and sample totals", example = "true")
  private boolean includeTotals;
}
