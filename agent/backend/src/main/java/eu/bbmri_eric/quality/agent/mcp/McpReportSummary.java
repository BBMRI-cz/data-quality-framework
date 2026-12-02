package eu.bbmri_eric.quality.agent.mcp;

import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import java.time.LocalDateTime;

/** Privacy-safe summary of a report run, without results or raw counts. */
record McpReportSummary(Long id, LocalDateTime generatedAt, String status, double epsilonBudget) {

  /** Builds a summary from a report DTO. */
  static McpReportSummary from(ReportDTO dto) {
    Object status = dto.getStatus();
    return new McpReportSummary(
        dto.getId(),
        dto.getGeneratedAt(),
        status == null ? null : String.valueOf(status),
        dto.getEpsilonBudget());
  }
}
