package eu.bbmri_eric.quality.agent.dataquality.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class ReportCreateDTO {

  @Schema(
      description =
          "Send this report to the central servers; omitted = the automaticReporting setting")
  private Boolean sendToServers;
}
