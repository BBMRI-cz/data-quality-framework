package eu.bbmri_eric.quality.agent.dataquality.controller;

import eu.bbmri_eric.quality.agent.dataquality.NoiseRefreshService;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPreviewDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agent-local admin API for manual noise refreshes (#866). Deliberately not exposed to the central
 * server: a server-triggered refresh would let the remote side force the agent to spend epsilon on
 * demand, so these endpoints exist only behind the local admin authentication.
 */
@RestController
@RequestMapping("/api/noise-refresh")
@Tag(name = "Noise refresh", description = "Manual refresh of published noisy values")
@SecurityRequirement(name = "bearerAuth")
class NoiseRefreshController {

  private final NoiseRefreshService noiseRefreshService;

  NoiseRefreshController(NoiseRefreshService noiseRefreshService) {
    this.noiseRefreshService = noiseRefreshService;
  }

  @PostMapping("/preview")
  @Operation(
      summary = "Preview the cost of a manual noise refresh",
      description =
          "Returns how many values would get a fresh draw and the epsilon they would spend, "
              + "without recording the request")
  public NoiseRefreshPreviewDTO preview(@RequestBody @Valid NoiseRefreshRequestDTO request) {
    return noiseRefreshService.previewRefresh(request);
  }

  @PostMapping
  @Operation(
      summary = "Request a manual noise refresh",
      description =
          "Marks the selected published values for a fresh noise draw in the next report and "
              + "returns the cost; at most one fresh draw per value per day")
  public NoiseRefreshPreviewDTO refresh(@RequestBody @Valid NoiseRefreshRequestDTO request) {
    return noiseRefreshService.requestRefresh(request);
  }
}
