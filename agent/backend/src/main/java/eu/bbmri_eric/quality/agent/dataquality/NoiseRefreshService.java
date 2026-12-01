package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshPlanDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseRefreshRequestDTO;

/** Planning and recording of admin-requested fresh noise draws. */
public interface NoiseRefreshService {

  /**
   * The cost of every published value of the active checks in the next report and which of them
   * redraw anyway.
   */
  NoiseRefreshPlanDTO getPlan();

  /** Records the refresh request for every selected release key. */
  void requestRefresh(NoiseRefreshRequestDTO request);
}
