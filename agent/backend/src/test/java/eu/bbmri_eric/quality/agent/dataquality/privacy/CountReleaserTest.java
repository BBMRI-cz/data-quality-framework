package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class CountReleaserTest {

  private static final ReleaseKey KEY = ReleaseKey.forCheck("query1", 1L);
  private static final double MIN_THRESHOLD = 50;
  private static final long ZERO_BIT = 0L;
  private static final long ONE_BIT = 0x4000000000000000L;

  private final RandomGenerator random = mock(RandomGenerator.class);
  private final CountReleaser releaser =
      new CountReleaser(new DiscreteLaplaceSampler(random), MIN_THRESHOLD);

  private static ReleaseRequest request(int count) {
    return new ReleaseRequest(KEY, count, 1.0, 1);
  }

  private static PreviousRelease previousDrawnDaysAgo(int days) {
    return new PreviousRelease(95.5, 0.4, LocalDateTime.now().minusDays(days));
  }

  private void stubDrawOfZeroNoise() {
    when(random.nextLong()).thenReturn(ZERO_BIT, ZERO_BIT, ZERO_BIT, ONE_BIT, ONE_BIT);
  }

  @Test
  void release_withoutPrevious_drawsFreshNoise() {
    stubDrawOfZeroNoise(); // scale-1 draws (0/1, exp(0), V = 0, +0)

    CountReleaser.Release release = releaser.release(request(100), null, true);

    assertThat(release.reused()).isFalse();
    assertThat(release.value()).isEqualTo(100.0);
    assertThat(release.value() % 1).isZero();
    assertThat(release.epsilon()).isEqualTo(1.0);
  }

  @Test
  void release_freshDrawDueWithPrevious_drawsOnCurrentCount() {
    stubDrawOfZeroNoise();

    CountReleaser.Release release = releaser.release(request(105), previousDrawnDaysAgo(91), true);

    assertThat(release.reused()).isFalse();
    assertThat(release.value()).isEqualTo(105.0);
    assertThat(release.epsilon()).isEqualTo(1.0);
  }

  @Test
  void release_notDue_republishesPreviousValueForAnyCountWithoutRandomness() {
    PreviousRelease previous = previousDrawnDaysAgo(3);

    for (int count : new int[] {0, 99, 595}) {
      CountReleaser.Release release = releaser.release(request(count), previous, false);
      assertThat(release.reused()).isTrue();
      assertThat(release.value()).isEqualTo(95.5);
      assertThat(release.epsilon()).isEqualTo(0.4);
    }
    verify(random, never()).nextLong(); // no data may influence a reused release
  }

  @Test
  void release_notDue_republishesSuppressedZeroWithoutDrawing() {
    PreviousRelease previous = new PreviousRelease(0.0, 0.4, LocalDateTime.now().minusDays(3));

    CountReleaser.Release release = releaser.release(request(0), previous, false);

    assertThat(release.reused()).isTrue();
    assertThat(release.value()).isZero();
    verify(random, never()).nextLong();
  }

  @Test
  void release_notDue_suppressesPreviousBelowCurrentThresholdWithoutDrawing() {
    PreviousRelease previous = new PreviousRelease(40.0, 0.4, LocalDateTime.now().minusDays(3));

    CountReleaser.Release release = releaser.release(request(40), previous, false);

    assertThat(release.reused()).isTrue();
    assertThat(release.value()).isZero();
    assertThat(release.epsilon()).isEqualTo(0.4);
    verify(random, never()).nextLong();
  }

  @Test
  void release_notDue_fallsBackToCurrentEpsilonWhenPreviousRecordedNone() {
    PreviousRelease previous = new PreviousRelease(95.5, null, LocalDateTime.now().minusDays(3));

    CountReleaser.Release release = releaser.release(request(100), previous, false);

    assertThat(release.epsilon()).isEqualTo(1.0);
  }

  @Test
  void release_freshDrawBelowThreshold_isSuppressedButDrawn() {
    stubDrawOfZeroNoise();

    CountReleaser.Release release = releaser.release(request(3), null, true);

    assertThat(release.reused()).isFalse();
    assertThat(release.value()).isEqualTo(0.0);
  }
}
