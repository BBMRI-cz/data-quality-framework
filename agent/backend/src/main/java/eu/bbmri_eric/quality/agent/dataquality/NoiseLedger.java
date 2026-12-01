package eu.bbmri_eric.quality.agent.dataquality;

import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Append-only record of every noisy value the agent has published, keyed by {@link ReleaseKey}. It
 * is the single source of truth for noise reuse: report deletion and check re-creation cannot
 * discard published noise state. It also stores the admin refresh requests that make a key draw
 * fresh noise again (#866).
 */
public interface NoiseLedger {

  /** The most recent release for a key, if the key was ever released. */
  Optional<PreviousRelease> findLatestRelease(ReleaseKey key);

  /** Appends one release record; the draw timestamp is stamped by the implementation. */
  void append(NoiseDrawDTO draw);

  /** When an admin last requested a fresh draw for this key, if ever. */
  Optional<LocalDateTime> findRefreshRequest(ReleaseKey key);

  /**
   * Records (or renews) an admin refresh request for a key; the request timestamp is stamped by the
   * implementation. Never touches the ledger itself, so a request alone spends no epsilon.
   */
  void requestRefresh(ReleaseKey key);
}
