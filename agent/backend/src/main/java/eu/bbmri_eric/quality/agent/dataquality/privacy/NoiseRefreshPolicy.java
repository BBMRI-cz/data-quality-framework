package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Data-independent noise-refresh policy: decides whether a release key gets a fresh draw purely
 * from time, pending admin refresh requests and the configured period — never from raw counts. A
 * key draws fresh noise when it was never released, or when its latest draw is at least {@code
 * refreshPeriodDays} old or a refresh request for it is still pending. Otherwise the published
 * value is reused.
 */
public record NoiseRefreshPolicy(LocalDateTime now, int refreshPeriodDays) {

  public NoiseRefreshPolicy {
    Objects.requireNonNull(now, "now");
    if (refreshPeriodDays < 1) {
      throw new IllegalArgumentException(
          "Refresh period must be at least 1 day, got: " + refreshPeriodDays);
    }
  }

  /**
   * Whether the key gets a fresh draw now, given its newest ledger release and whether a pending
   * admin refresh request exists for it.
   */
  public boolean freshDrawDue(PreviousRelease previous, boolean refreshRequested) {
    if (previous == null) {
      return true;
    }
    return refreshRequested || !previous.drawnAt().plusDays(refreshPeriodDays).isAfter(now);
  }
}
