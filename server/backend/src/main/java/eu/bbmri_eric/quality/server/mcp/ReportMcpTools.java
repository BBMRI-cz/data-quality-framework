package eu.bbmri_eric.quality.server.mcp;

import eu.bbmri_eric.quality.server.common.CountsDTO;
import eu.bbmri_eric.quality.server.common.dto.FilterDTO;
import eu.bbmri_eric.quality.server.common.dto.PageResponse;
import eu.bbmri_eric.quality.server.dataquality.AgentService;
import eu.bbmri_eric.quality.server.dataquality.ReportService;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportFilterDTO;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for inspecting submitted reports and overall counts. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class ReportMcpTools {

  private static final String OBFUSCATION_HINT =
      "Per-check result values are obfuscated ratios in 0-1 (e.g. 0.42 = 42 % of patients);"
          + " totalPatients/totalSamples are obfuscated counts.";

  private final ReportService reportService;
  private final AgentService agentService;

  ReportMcpTools(ReportService reportService, AgentService agentService) {
    this.reportService = reportService;
    this.agentService = agentService;
  }

  /** Lists reports, optionally restricted to one agent. */
  @McpTool(
      name = "list_reports",
      description =
          "Lists submitted quality reports with pagination, newest first; pass agentId to restrict"
              + " the list to one agent. "
              + OBFUSCATION_HINT,
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public PageResponse<ReportDTO> listReports(
      @McpToolParam(required = false, description = "Optional UUID of the reporting agent")
          String agentId,
      @McpToolParam(
              required = false,
              description =
                  "Pagination and sorting: page (zero-based), size, sort field, order (ASC/DESC)")
          FilterDTO filter) {
    FilterDTO effectiveFilter = filter == null ? new FilterDTO() : filter;
    if (agentId == null || agentId.isBlank()) {
      return reportService.findAll(effectiveFilter);
    }
    return reportService.findByAgentId(agentId, toReportFilter(effectiveFilter));
  }

  private static ReportFilterDTO toReportFilter(FilterDTO filter) {
    return new ReportFilterDTO(
        filter.getPage(), filter.getSize(), filter.getSort(), filter.getOrder());
  }

  /** Returns one report by id. */
  @McpTool(
      name = "get_report",
      description =
          "Gets one submitted quality report by id, with its per-check results and totals. "
              + OBFUSCATION_HINT,
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public ReportDTO getReport(@McpToolParam(description = "Id of the report") String id) {
    return reportService.findById(id);
  }

  /** Returns the number of agents and reports. */
  @McpTool(
      name = "get_counts",
      description =
          "Returns the total number of registered agents and of stored reports on the central"
              + " server.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public CountsDTO getCounts() {
    return new CountsDTO(agentService.countAll(), reportService.countAll());
  }
}
