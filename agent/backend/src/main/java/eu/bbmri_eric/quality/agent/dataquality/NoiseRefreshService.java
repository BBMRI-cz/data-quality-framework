package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPreviewDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;

/**
 * Admin-triggered fresh noise draws (#866). Requests are deliberately agent-local: the central
 * server has no way to trigger them, because remote-forced refreshes would let it drain the agent's
 * privacy budget.
 */
public interface NoiseRefreshService {

  /** The cost of the selected refresh, without recording anything. */
  NoiseRefreshPreviewDTO previewRefresh(NoiseRefreshRequestDTO request);

  /** Records the refresh request for every selected release key and returns its cost. */
  NoiseRefreshPreviewDTO requestRefresh(NoiseRefreshRequestDTO request);
}
