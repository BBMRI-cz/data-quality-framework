package eu.bbmri_eric.quality.agent.mcp;

import eu.bbmri_eric.quality.agent.common.dto.PageResponse;
import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.dto.ObfuscatedReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportFilterDTO;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for inspecting and starting report runs. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class ReportMcpTools {

  private final ReportService reportService;

  ReportMcpTools(ReportService reportService) {
    this.reportService = reportService;
  }

  /** Lists report runs as privacy-safe summaries. */
  @McpTool(
      name = "list_reports",
      description =
          "Lists report runs, newest first, as summaries (id, generatedAt, status, epsilonBudget)."
              + " Never contains results or raw counts.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public PageResponse<McpReportSummary> listReports(
      @McpToolParam(
              required = false,
              description = "Pagination and sorting: page (zero-based), size, sort field, order")
          ReportFilterDTO filter) {
    ReportFilterDTO effectiveFilter = filter == null ? new ReportFilterDTO() : filter;
    PageResponse<ReportDTO> page = reportService.findAll(effectiveFilter);
    return new PageResponse<>(
        page.getContent().stream().map(McpReportSummary::from).toList(),
        page.getPage(),
        page.getSize(),
        page.getTotalElements());
  }

  /** Returns the obfuscated version of one report run. */
  @McpTool(
      name = "get_report",
      description =
          "Gets one report run by id as the obfuscated report that is released to the central"
              + " server: noisy ratios, obfuscated totals and privacy metadata. Contains no raw"
              + " counts and no patient identifiers. Does not spend privacy budget.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public ObfuscatedReportDTO getReport(
      @McpToolParam(description = "Id of the report run") Long id) {
    return reportService.getObfuscatedById(id);
  }

  /** Starts a new report run; the only tool that spends differential-privacy budget. */
  @McpTool(
      name = "run_report",
      description =
          "Starts a new report run on the local data source. This is the only MCP tool that spends"
              + " differential-privacy budget: every run consumes the configured epsilon per"
              + " released count. The run is asynchronous; poll get_report or list_reports for the"
              + " status. Fails if a report is already generating.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public McpReportSummary runReport() {
    return McpReportSummary.from(reportService.create(new ReportCreateDTO()));
  }
}
