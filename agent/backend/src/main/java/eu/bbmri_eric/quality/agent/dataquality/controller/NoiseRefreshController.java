package eu.bbmri_eric.quality.agent.dataquality.controller;

import eu.bbmri_eric.quality.agent.dataquality.NoiseRefreshService;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPlanDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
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

  @GetMapping
  @Operation(
      summary = "Get the noise refresh plan of the next report",
      description =
          "Epsilon spent in the last 365 days and, for every published value of an active check, "
              + "the epsilon a fresh draw costs and whether the next report redraws it anyway")
  public NoiseRefreshPlanDTO plan() {
    return noiseRefreshService.getPlan();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      summary = "Request a manual noise refresh",
      description = "Marks the selected published values for a fresh noise draw in the next report")
  public void refresh(@RequestBody @Valid NoiseRefreshRequestDTO request) {
    noiseRefreshService.requestRefresh(request);
  }
}
