package eu.bbmri_eric.quality.agent.dataquality.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * One published value in the noise refresh plan: what a fresh draw costs and whether one is due.
 * Checks sharing a query share one ledger draw and are represented by a single row listing all of
 * them.
 */
@Setter
@Getter
@Schema(description = "One published value in the noise refresh plan")
public class NoiseRefreshValueDTO {

  @Schema(
      description =
          "ID of the first quality check behind this row; null for the patient and sample totals "
              + "entry",
      example = "1")
  private Long checkId;

  @Schema(
      description =
          "IDs of all checks sharing this release key, the first check first; "
              + "absent for the totals entry",
      example = "[1, 4]")
  private List<Long> checkIds;

  @Schema(description = "Name of the value", example = "Invalid gender values")
  private String name;

  @Schema(
      description = "Epsilon a fresh draw of this value costs in the next report",
      example = "0.123")
  private double epsilon;

  @Schema(
      description =
          "Whether the next report draws fresh noise for this value anyway "
              + "(never released or the scheduled refresh period elapsed)",
      example = "false")
  private boolean drawDue;
}
