package eu.bbmri_eric.quality.server.mcp;

import eu.bbmri_eric.quality.server.dataquality.CategoryService;
import eu.bbmri_eric.quality.server.dataquality.dto.CategoryCreateDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.CategoryDTO;
import java.util.List;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for browsing and managing quality check categories. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class CategoryMcpTools {

  private final CategoryService categoryService;
  private final McpDtoValidator validator;
  private final McpAccessGuard accessGuard;

  CategoryMcpTools(
      CategoryService categoryService, McpDtoValidator validator, McpAccessGuard accessGuard) {
    this.categoryService = categoryService;
    this.validator = validator;
    this.accessGuard = accessGuard;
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
              + " #FF5733). Requires the Admin role.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public CategoryDTO createCategory(
      @McpToolParam(description = "Category to create") CategoryCreateDTO category) {
    accessGuard.requireAdmin();
    validator.validate(category);
    return categoryService.create(category);
  }
}
