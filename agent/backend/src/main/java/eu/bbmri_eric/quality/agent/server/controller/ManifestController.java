package eu.bbmri_eric.quality.agent.server.controller;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.ManifestReviewService;
import eu.bbmri_eric.quality.agent.server.ManifestService;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDownloadDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestInstallRequestDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionChangesDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API for browsing quality check manifests published by registered central servers. These endpoints
 * proxy live requests to the central server; no manifest data is persisted on the agent by calling
 * them.
 */
@RestController
@RequestMapping("/api/servers/{serverId}/manifests")
@Tag(
    name = "Manifests",
    description = "API for browsing manifests published by registered central servers")
@SecurityRequirement(name = "bearerAuth")
class ManifestController {

  private final ManifestService manifestService;
  private final ManifestReviewService manifestReviewService;

  ManifestController(ManifestService manifestService, ManifestReviewService manifestReviewService) {
    this.manifestService = manifestService;
    this.manifestReviewService = manifestReviewService;
  }

  @GetMapping
  @Operation(
      summary = "List server manifests",
      description =
          "Fetches all manifests published by the given central server without downloading them")
  public ResponseEntity<List<ManifestDto>> findAll(
      @Parameter(description = "Server ID", required = true) @PathVariable String serverId) {
    return ResponseEntity.ok(manifestService.fetchManifests(serverId));
  }

  @GetMapping("/{manifestId}")
  @Operation(
      summary = "Get server manifest",
      description =
          "Fetches a manifest including its signed versions from the given central server without downloading it")
  public ResponseEntity<ManifestDto> findById(
      @Parameter(description = "Server ID", required = true) @PathVariable String serverId,
      @Parameter(description = "Manifest ID on the central server", required = true) @PathVariable
          Long manifestId) {
    return ResponseEntity.ok(manifestService.fetchManifest(serverId, manifestId));
  }

  @GetMapping("/{manifestId}/versions/{versionId}/quality-checks")
  @Operation(
      summary = "Get quality checks of a manifest version",
      description =
          "Fetches the quality checks pinned by the given manifest version from the central server without persisting them")
  public ResponseEntity<List<QualityCheckDTO>> findVersionQualityChecks(
      @Parameter(description = "Server ID", required = true) @PathVariable String serverId,
      @Parameter(description = "Manifest ID on the central server", required = true) @PathVariable
          Long manifestId,
      @Parameter(description = "Manifest version ID on the central server", required = true)
          @PathVariable
          Long versionId) {
    return ResponseEntity.ok(
        manifestService.fetchVersionQualityChecks(serverId, manifestId, versionId));
  }

  @GetMapping("/{manifestId}/versions/{version}/changes")
  @Operation(
      summary = "Review manifest version changes",
      description =
          "Verifies the version's signature and compares its quality checks with the checks installed from this manifest, with warnings for queries that need a closer look. Nothing is installed.")
  public ResponseEntity<ManifestVersionChangesDto> reviewVersionChanges(
      @Parameter(description = "Server ID", required = true) @PathVariable String serverId,
      @Parameter(description = "Manifest ID on the central server", required = true) @PathVariable
          Long manifestId,
      @Parameter(description = "Version number of the manifest", required = true) @PathVariable
          int version) {
    return ResponseEntity.ok(
        manifestReviewService.reviewVersion(new ManifestVersionRef(serverId, manifestId, version)));
  }

  @PostMapping("/{manifestId}/versions/{version}/download")
  @Operation(
      summary = "Download manifest version",
      description =
          "Downloads a manifest version from the central server and persists the manifest together with its quality checks locally, only if the fingerprint matches the reviewed changes; returns 409 otherwise")
  public ResponseEntity<ManifestDownloadDto> download(
      @Parameter(description = "Server ID", required = true) @PathVariable String serverId,
      @Parameter(description = "Manifest ID on the central server", required = true) @PathVariable
          Long manifestId,
      @Parameter(description = "Version number of the manifest", required = true) @PathVariable
          int version,
      @Valid @RequestBody ManifestInstallRequestDto request) {
    return ResponseEntity.ok(
        manifestService.downloadManifest(
            new ManifestVersionRef(serverId, manifestId, version), request.getFingerprint()));
  }
}
