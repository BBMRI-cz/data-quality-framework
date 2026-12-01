package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPlanDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;

/**
 * Admin-triggered fresh noise draws (#866). Requests are deliberately agent-local: the central
 * server has no way to trigger them, because remote-forced refreshes would let it drain the agent's
 * privacy budget.
 */
public interface NoiseRefreshService {

  /** The cost of every published value in the next report and which of them redraw anyway. */
  NoiseRefreshPlanDTO getPlan();

  /** Records the refresh request for every selected release key. */
  void requestRefresh(NoiseRefreshRequestDTO request);
}
