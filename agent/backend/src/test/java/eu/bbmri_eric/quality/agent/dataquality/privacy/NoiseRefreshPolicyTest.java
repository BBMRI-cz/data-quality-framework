package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NoiseRefreshPolicyTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0);
  private static final int PERIOD_DAYS = 90;

  private final NoiseRefreshPolicy policy = new NoiseRefreshPolicy(NOW, PERIOD_DAYS);

  private static PreviousRelease drawnDaysAgo(int days) {
    return new PreviousRelease(95.5, 0.5, NOW.minusDays(days));
  }

  @Test
  void freshDrawDue_neverReleased_isDue() {
    assertThat(policy.freshDrawDue(null, false)).isTrue();
  }

  @Test
  void freshDrawDue_drawnEarlierTodayWithPendingRequest_isDue() {
    PreviousRelease drawnToday = new PreviousRelease(95.5, 0.5, NOW.minusHours(2));
    assertThat(policy.freshDrawDue(drawnToday, true)).isTrue();
  }

  @Test
  void freshDrawDue_drawnPeriodAgo_isDueWithoutRequest() {
    assertThat(policy.freshDrawDue(drawnDaysAgo(PERIOD_DAYS), false)).isTrue();
  }

  @Test
  void freshDrawDue_drawnJustWithinPeriod_isNotDueWithoutRequest() {
    assertThat(policy.freshDrawDue(drawnDaysAgo(PERIOD_DAYS - 1), false)).isFalse();
  }

  @Test
  void freshDrawDue_pendingRequest_isDueBeforePeriodElapsed() {
    assertThat(policy.freshDrawDue(drawnDaysAgo(3), true)).isTrue();
  }

  @Test
  void freshDrawDue_noPendingRequest_drawnRecently_isNotDue() {
    assertThat(policy.freshDrawDue(drawnDaysAgo(3), false)).isFalse();
  }

  @Test
  void constructor_withPeriodBelowOne_throws() {
    assertThatThrownBy(() -> new NoiseRefreshPolicy(NOW, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Refresh period must be at least 1 day");
  }

  @Test
  void constructor_withNullNow_throws() {
    assertThatThrownBy(() -> new NoiseRefreshPolicy(null, PERIOD_DAYS))
        .isInstanceOf(NullPointerException.class);
  }
}
