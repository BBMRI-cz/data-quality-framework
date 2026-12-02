package eu.bbmri_eric.quality.agent.server.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** One setting of a quality check whose installed value differs from the published one. */
@Schema(
    name = "Manifest Field Change",
    description =
        "A non-query setting of a check that differs between the installed and the published version")
public class ManifestFieldChangeDto {

  @Schema(
      description = "Name of the changed setting",
      example = "warningThreshold",
      allowableValues = {
        "type",
        "description",
        "warningThreshold",
        "errorThreshold",
        "epsilonBudget"
      })
  private String field;

  @Schema(description = "Value of the installed check, null when it was not set", example = "10")
  private String installed;

  @Schema(description = "Value of the published check, null when it is not set", example = "20")
  private String published;

  /** Default constructor for serialization frameworks. */
  public ManifestFieldChangeDto() {}

  public String getField() {
    return field;
  }

  public void setField(String field) {
    this.field = field;
  }

  public String getInstalled() {
    return installed;
  }

  public void setInstalled(String installed) {
    this.installed = installed;
  }

  public String getPublished() {
    return published;
  }

  public void setPublished(String published) {
    this.published = published;
  }
}
