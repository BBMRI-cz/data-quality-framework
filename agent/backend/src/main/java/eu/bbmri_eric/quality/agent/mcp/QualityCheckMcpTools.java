package eu.bbmri_eric.quality.agent.mcp;

import eu.bbmri_eric.quality.agent.common.dto.PageResponse;
import eu.bbmri_eric.quality.agent.dataquality.CategoryService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.dto.CategoryCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.CategoryDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckFilterDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckUpdateDTO;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for browsing and managing quality checks and their categories. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class QualityCheckMcpTools {

  private final QualityCheckService qualityCheckService;
  private final CategoryService categoryService;
  private final McpDtoValidator validator;

  QualityCheckMcpTools(
      QualityCheckService qualityCheckService,
      CategoryService categoryService,
      McpDtoValidator validator) {
    this.qualityCheckService = qualityCheckService;
    this.categoryService = categoryService;
    this.validator = validator;
  }

  /** Lists quality checks with pagination and optional category filtering. */
  @McpTool(
      name = "list_quality_checks",
      description =
          "Lists configured quality checks with pagination. Warning and error thresholds are"
              + " percentages of entities (0-100). The categoryName filter matches any of the"
              + " given category names (OR); when omitted no category filter is applied.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public PageResponse<QualityCheckDTO> listQualityChecks(
      @McpToolParam(
              required = false,
              description =
                  "Pagination and sorting: page (zero-based), size, sort field, order (ASC/DESC),"
                      + " plus optional categoryName list")
          QualityCheckFilterDTO filter) {
    QualityCheckFilterDTO effectiveFilter = filter == null ? new QualityCheckFilterDTO() : filter;
    return qualityCheckService.findAll(effectiveFilter);
  }

  /** Returns one quality check by id. */
  @McpTool(
      name = "get_quality_check",
      description =
          "Gets one quality check by id, including its query, type, warning/error thresholds as"
              + " percent of entities (0-100) and its differential-privacy epsilon budget.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public QualityCheckDTO getQualityCheck(
      @McpToolParam(description = "Id of the quality check") Long id) {
    return qualityCheckService.findById(id);
  }

  /** Creates a quality check. */
  @McpTool(
      name = "create_quality_check",
      description =
          "Creates a quality check. warningThreshold and errorThreshold are percent of entities"
              + " (0-100). epsilonBudget is the differential-privacy epsilon share spent when a"
              + " report runs this check. The query language depends on type (for example CQL for"
              + " FHIR, SQL for JDBC). Recorded in the audit log.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public QualityCheckDTO createQualityCheck(
      @McpToolParam(description = "Quality check to create") QualityCheckCreateDTO check) {
    validator.validate(check);
    return qualityCheckService.create(check);
  }

  /** Updates an existing quality check. */
  @McpTool(
      name = "update_quality_check",
      description =
          "Updates an existing quality check by id. Thresholds are percent of entities (0-100);"
              + " epsilonBudget is the differential-privacy epsilon share spent when a report runs"
              + " this check; the query language depends on type. Recorded in the audit log.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public QualityCheckDTO updateQualityCheck(
      @McpToolParam(description = "Id of the quality check to update") Long id,
      @McpToolParam(description = "Fields to update") QualityCheckUpdateDTO check) {
    validator.validate(check);
    return qualityCheckService.update(id, check);
  }

  /** Deletes a quality check. */
  @McpTool(
      name = "delete_quality_check",
      description =
          "Deletes a quality check by id. This cannot be undone. Recorded in the audit log.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = true,
              idempotentHint = true,
              openWorldHint = false))
  public void deleteQualityCheck(
      @McpToolParam(description = "Id of the quality check to delete") Long id) {
    qualityCheckService.delete(id);
  }

  /** Lists all quality check categories. */
  @McpTool(
      name = "list_categories",
      description = "Lists all quality check categories with id, name and hex color.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<CategoryDTO> listCategories() {
    return categoryService.findAll();
  }

  /** Creates a quality check category. */
  @McpTool(
      name = "create_category",
      description =
          "Creates a quality check category with a name and an optional hex color (for example"
              + " #FF5733). Recorded in the audit log.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public CategoryDTO createCategory(
      @McpToolParam(description = "Category to create") CategoryCreateDTO category) {
    validator.validate(category);
    return categoryService.create(category);
  }
}
