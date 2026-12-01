package eu.bbmri_eric.quality.agent.server.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Per-check diff of a manifest version against the checks installed from the same manifest. */
@Schema(
    name = "Manifest Version Changes",
    description =
        "Diff of a manifest version against the installed checks, with a fingerprint of what would be installed")
public class ManifestVersionChangesDto {

  @Schema(description = "ID of the manifest on the central server", example = "1")
  private Long remoteId;

  @Schema(description = "Name of the manifest", example = "Quality Checks 2026-08")
  private String name;

  @Schema(description = "Version number reviewed", example = "2")
  private int version;

  @Schema(
      description = "Version currently installed from this manifest, null when never installed",
      example = "1")
  private Integer installedVersion;

  @Schema(
      description =
          "Whether the reviewed version is already installed with exactly the same checks",
      example = "false")
  private boolean upToDate;

  @Schema(
      description =
          "Fingerprint of exactly the checks that would be installed; the download endpoint requires it",
      example = "9f2c1a4b7e8d6c5b4a39281706f5e4d3c2b1a09f8e7d6c5b4a39281706f5e4d3")
  private String fingerprint;

  @Schema(description = "Per-check diff, in the order of the manifest version")
  private List<ManifestCheckChangeDto> checks;

  /** Default constructor for serialization frameworks. */
  public ManifestVersionChangesDto() {}

  public Long getRemoteId() {
    return remoteId;
  }

  public void setRemoteId(Long remoteId) {
    this.remoteId = remoteId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public int getVersion() {
    return version;
  }

  public void setVersion(int version) {
    this.version = version;
  }

  public Integer getInstalledVersion() {
    return installedVersion;
  }

  public void setInstalledVersion(Integer installedVersion) {
    this.installedVersion = installedVersion;
  }

  public boolean isUpToDate() {
    return upToDate;
  }

  public void setUpToDate(boolean upToDate) {
    this.upToDate = upToDate;
  }

  public String getFingerprint() {
    return fingerprint;
  }

  public void setFingerprint(String fingerprint) {
    this.fingerprint = fingerprint;
  }

  public List<ManifestCheckChangeDto> getChecks() {
    return checks;
  }

  public void setChecks(List<ManifestCheckChangeDto> checks) {
    this.checks = checks;
  }
}
