package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.util.Optional;

/**
 * Append-only record of every noisy value the agent has published, keyed by {@link ReleaseKey}. It
 * is the single source of truth for noise reuse: report deletion and check re-creation cannot
 * discard published noise state.
 */
public interface NoiseLedger {

  /** The most recent release for a key, if the key was ever released. */
  Optional<PreviousRelease> findLatestRelease(ReleaseKey key);

  /** Appends one release record; the draw timestamp is stamped by the implementation. */
  void append(NoiseDrawDTO draw);

  /** Whether nothing was ever recorded; used to seed the ledger only once. */
  boolean isEmpty();
}
