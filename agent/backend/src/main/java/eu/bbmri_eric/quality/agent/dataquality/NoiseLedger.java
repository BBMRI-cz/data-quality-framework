package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.util.Optional;

/**
 * Append-only record of every noisy value the agent has published, keyed by {@link ReleaseKey}. It
 * is the single source of truth for noise reuse: report deletion and check re-creation cannot
 * discard published noise state. It also stores the admin refresh requests that make a key draw
 * fresh noise again (#866); a request is a pending row until the fresh draw it triggers consumes
 * it.
 */
public interface NoiseLedger {

  /** The most recent release for a key, if the key was ever released. */
  Optional<PreviousRelease> findLatestRelease(ReleaseKey key);

  /**
   * Appends one release record; the draw timestamp is stamped by the implementation. Appending a
   * fresh draw consumes (deletes) any pending refresh request of the same key in the same
   * transaction.
   */
  void append(NoiseDrawDTO draw);

  /** Whether a refresh request is pending for this key, i.e. an admin asked for a fresh draw. */
  boolean hasRefreshRequest(ReleaseKey key);

  /**
   * Records (or renews) a pending admin refresh request for a key; the request timestamp is stamped
   * by the implementation for audit only. Never touches the ledger itself, so a request alone
   * spends no epsilon.
   */
  void requestRefresh(ReleaseKey key);
}
