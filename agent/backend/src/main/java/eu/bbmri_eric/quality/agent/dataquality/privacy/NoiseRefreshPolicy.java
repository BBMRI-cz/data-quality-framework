package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Data-independent noise-refresh policy (#866): decides whether a release key gets a fresh draw
 * purely from time, admin refresh requests and the configured period — never from raw counts. A key
 * draws fresh noise when it was never released, or when its latest draw happened on an earlier
 * calendar day and is either at least {@code refreshPeriodDays} old or superseded by a manual
 * refresh request. Otherwise the published value is reused, whatever the current count is; the
 * calendar-day rule caps every value at one fresh draw per day.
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
   * Whether the key gets a fresh draw now, given its newest ledger release and its latest admin
   * refresh request (if any). A request counts only when it arrived after that release.
   */
  public boolean freshDrawDue(
      PreviousRelease previous, Optional<LocalDateTime> refreshRequestedAt) {
    if (previous == null) {
      return true;
    }
    if (!previous.drawnAt().toLocalDate().isBefore(now.toLocalDate())) {
      return false;
    }
    return !previous.drawnAt().plusDays(refreshPeriodDays).isAfter(now)
        || refreshRequestedAt
            .filter(requested -> requested.isAfter(previous.drawnAt()))
            .isPresent();
  }
}
