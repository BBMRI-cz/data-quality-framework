package eu.bbmri_eric.quality.agent.server.dto;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** One quality check of a manifest version compared with the checks installed locally. */
@Schema(
    name = "Manifest Check Change",
    description = "A quality check of a manifest version compared with the installed checks")
public class ManifestCheckChangeDto {

  @Schema(description = "Name of the quality check", example = "Patient Count")
  private String name;

  @Schema(description = "Type of the quality check", example = "SQL")
  private QualityCheckType type;

  @Schema(description = "How this check differs from the installed checks", example = "ADDED")
  private ManifestCheckChangeStatus status;

  @Schema(
      description = "Query of the locally installed check with the same name, null when added",
      example = "SELECT COUNT(*) FROM patients")
  private String installedQuery;

  @Schema(
      description = "Query of the check in the manifest version, null when removed",
      example = "SELECT COUNT(*) FROM patients")
  private String query;

  @Schema(
      description =
          "Warnings about constructs in the query that need a closer look; empty when the check is clean")
  private List<String> warnings;

  @Schema(
      description =
          "Settings other than the query that differ from the installed check; empty unless the check changed")
  private List<ManifestFieldChangeDto> fieldChanges = List.of();

  /** Default constructor for serialization frameworks. */
  public ManifestCheckChangeDto() {}

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public QualityCheckType getType() {
    return type;
  }

  public void setType(QualityCheckType type) {
    this.type = type;
  }

  public ManifestCheckChangeStatus getStatus() {
    return status;
  }

  public void setStatus(ManifestCheckChangeStatus status) {
    this.status = status;
  }

  public String getInstalledQuery() {
    return installedQuery;
  }

  public void setInstalledQuery(String installedQuery) {
    this.installedQuery = installedQuery;
  }

  public String getQuery() {
    return query;
  }

  public void setQuery(String query) {
    this.query = query;
  }

  public List<String> getWarnings() {
    return warnings;
  }

  public void setWarnings(List<String> warnings) {
    this.warnings = warnings;
  }

  public List<ManifestFieldChangeDto> getFieldChanges() {
    return fieldChanges;
  }

  public void setFieldChanges(List<ManifestFieldChangeDto> fieldChanges) {
    this.fieldChanges = fieldChanges;
  }
}
