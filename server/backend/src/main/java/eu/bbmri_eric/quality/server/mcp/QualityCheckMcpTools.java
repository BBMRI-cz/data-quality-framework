package eu.bbmri_eric.quality.server.mcp;

import eu.bbmri_eric.quality.server.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckCreateDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckDetailedDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckUpdateDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckVersionCreateDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckVersionDTO;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for browsing and managing quality checks. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class QualityCheckMcpTools {

  private static final String THRESHOLD_HINT =
      "warningThreshold and errorThreshold are percentages of entities (0-100), e.g. 10.0 = 10 %;"
          + " the query itself lives in versions, not in the check.";

  private final QualityCheckService qualityCheckService;
  private final McpDtoValidator validator;
  private final McpAccessGuard accessGuard;

  QualityCheckMcpTools(
      QualityCheckService qualityCheckService,
      McpDtoValidator validator,
      McpAccessGuard accessGuard) {
    this.qualityCheckService = qualityCheckService;
    this.validator = validator;
    this.accessGuard = accessGuard;
  }

  /** Lists all quality checks including their versions. */
  @McpTool(
      name = "list_quality_checks",
      description =
          "Lists all configured quality checks with their warning/error thresholds and versions."
              + " warningThreshold and errorThreshold are percentages of entities (0-100).",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<QualityCheckDetailedDTO> listQualityChecks() {
    return qualityCheckService.findAll();
  }

  /** Returns one quality check by id. */
  @McpTool(
      name = "get_quality_check",
      description =
          "Gets one quality check by id, including its versions (query, hash, type). warningThreshold"
              + " and errorThreshold are percentages of entities (0-100).",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public QualityCheckDetailedDTO getQualityCheck(
      @McpToolParam(description = "Numeric id of the quality check") Long id) {
    return qualityCheckService.findById(id);
  }

  /** Creates a quality check. */
  @McpTool(
      name = "create_quality_check",
      description =
          "Creates a quality check without versions; add a version with"
              + " create_quality_check_version. "
              + THRESHOLD_HINT
              + " Requires the Admin role.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public QualityCheckDTO createQualityCheck(
      @McpToolParam(description = "Quality check to create") QualityCheckCreateDTO check) {
    accessGuard.requireAdmin();
    validator.validate(check);
    return qualityCheckService.create(check);
  }

  /** Updates an existing quality check. */
  @McpTool(
      name = "update_quality_check",
      description =
          "Updates an existing quality check by id. All fields of the check itself are overwritten,"
              + " so send the full object. "
              + THRESHOLD_HINT
              + " Requires the Admin role.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = true,
              idempotentHint = false,
              openWorldHint = false))
  public QualityCheckDTO updateQualityCheck(
      @McpToolParam(description = "Numeric id of the quality check to update") Long id,
      @McpToolParam(description = "Full quality check to store") QualityCheckUpdateDTO check) {
    accessGuard.requireAdmin();
    validator.validate(check);
    return qualityCheckService.update(id, check);
  }

  /** Adds a new immutable version to a quality check. */
  @McpTool(
      name = "create_quality_check_version",
      description =
          "Adds a new version (query and type) to a quality check. Versions are immutable once"
              + " created. Omit version to append the next number (latest + 1); an explicit version"
              + " must not exist yet and the query hash must be unique across all checks. Requires"
              + " the Admin role.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public QualityCheckVersionDTO createQualityCheckVersion(
      @McpToolParam(description = "Numeric id of the quality check") Long id,
      @McpToolParam(description = "Version to add") QualityCheckVersionCreateDTO version) {
    accessGuard.requireAdmin();
    validator.validate(version);
    return qualityCheckService.createVersion(id, version);
  }
}
