package eu.bbmri_eric.quality.agent.server.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Confirmation payload binding a manifest download to the exactly reviewed content. */
@Schema(
    name = "Manifest Install Request",
    description = "Confirmation that the reviewed manifest content is the one to install")
public class ManifestInstallRequestDto {

  @Schema(
      description =
          "Fingerprint of the reviewed manifest version, as returned by the changes endpoint",
      example = "9f2c1a4b7e8d6c5b4a39281706f5e4d3c2b1a09f8e7d6c5b4a39281706f5e4d3")
  @NotBlank
  private String fingerprint;

  /** Default constructor for serialization frameworks. */
  public ManifestInstallRequestDto() {}

  public String getFingerprint() {
    return fingerprint;
  }

  public void setFingerprint(String fingerprint) {
    this.fingerprint = fingerprint;
  }
}
