package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;
import eu.bbmri_eric.quality.agent.dataquality.privacy.LaplaceSampler;
import eu.bbmri_eric.quality.agent.dataquality.privacy.NoiseRefreshPolicy;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseRequest;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LedgerReleaserTest {

  private static final ReleaseKey KEY = ReleaseKey.forCheck("query1", 1L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0);

  private final NoiseLedger ledger = mock(NoiseLedger.class);
  private final LedgerReleaser releaser = newReleaser(new SplittableRandom(42));

  private LedgerReleaser newReleaser(RandomGenerator random) {
    return new LedgerReleaser(
        new CountReleaser(new LaplaceSampler(random), 10),
        ledger,
        7L,
        new NoiseRefreshPolicy(NOW, 90));
  }

  @Test
  void release_withoutPrevious_appendsFreshDrawWithAllFields() {
    when(ledger.findLatestRelease(KEY)).thenReturn(Optional.empty());

    CountReleaser.Release release = releaser.release(new ReleaseRequest(KEY, 100, 0.5, 1));

    ArgumentCaptor<NoiseDrawDTO> draw = ArgumentCaptor.forClass(NoiseDrawDTO.class);
    verify(ledger).append(draw.capture());
    NoiseDrawDTO appended = draw.getValue();
    assertThat(appended.getReleaseKey()).isEqualTo(KEY.value());
    assertThat(appended.getRawValue()).isEqualTo(100);
    assertThat(appended.getReleasedValue()).isEqualTo(release.value());
    assertThat(appended.getEpsilon()).isEqualTo(0.5);
    assertThat(appended.getSensitivity()).isEqualTo(1);
    assertThat(appended.getMechanism()).isEqualTo(NoiseMechanism.LAPLACE);
    assertThat(appended.getReportId()).isEqualTo(7L);
  }

  @Test
  void release_previousDrawnEarlierTodayWithoutRequest_reusesValueAndAppendsNothing() {
    when(ledger.findLatestRelease(KEY))
        .thenReturn(Optional.of(new PreviousRelease(95.5, 0.5, NOW.minusHours(3))));

    CountReleaser.Release release = releaser.release(new ReleaseRequest(KEY, 103, 0.5, 1));

    assertThat(release.value()).isEqualTo(95.5);
    assertThat(release.epsilon()).isEqualTo(0.5);
    assertThat(release.reused()).isTrue();
    verify(ledger, never()).append(any());
  }

  @Test
  void release_previousOnEarlierDayWithoutRequest_reusesValueForAnyCount() {
    when(ledger.findLatestRelease(KEY))
        .thenReturn(Optional.of(new PreviousRelease(95.5, 0.5, NOW.minusDays(3))));
    when(ledger.findRefreshRequest(KEY)).thenReturn(Optional.empty());

    CountReleaser.Release release = releaser.release(new ReleaseRequest(KEY, 200, 0.5, 1));

    assertThat(release.value()).isEqualTo(95.5);
    assertThat(release.reused()).isTrue();
    verify(ledger, never()).append(any());
  }

  @Test
  void release_previousBeyondRefreshPeriod_appendsFreshDrawWithoutRequest() {
    when(ledger.findLatestRelease(KEY))
        .thenReturn(Optional.of(new PreviousRelease(95.5, 0.5, NOW.minusDays(91))));
    when(ledger.findRefreshRequest(KEY)).thenReturn(Optional.empty());

    CountReleaser.Release release = releaser.release(new ReleaseRequest(KEY, 100, 0.5, 1));

    assertThat(release.reused()).isFalse();
    verify(ledger).append(any(NoiseDrawDTO.class));
  }

  @Test
  void release_refreshRequestAfterPreviousDraw_appendsFreshDrawWithinPeriod() {
    when(ledger.findLatestRelease(KEY))
        .thenReturn(Optional.of(new PreviousRelease(95.5, 0.5, NOW.minusDays(3))));
    when(ledger.findRefreshRequest(KEY)).thenReturn(Optional.of(NOW.minusHours(1)));

    CountReleaser.Release release = releaser.release(new ReleaseRequest(KEY, 100, 0.5, 1));

    assertThat(release.reused()).isFalse();
    verify(ledger).append(any(NoiseDrawDTO.class));
  }

  @Test
  void releaseRounded_freshDraw_appendsRoundedValue() {
    RandomGenerator random = mock(RandomGenerator.class);
    // Laplace with scale 1 (sensitivity 1, ε 1): u = nextDouble() - 0.5 → draw = 50 + 0.6.
    when(random.nextDouble()).thenReturn(0.5 + (1 - Math.exp(-0.6)) / 2);
    when(ledger.findLatestRelease(KEY)).thenReturn(Optional.empty());
    LedgerReleaser roundedReleaser = newReleaser(random);

    CountReleaser.Release release =
        roundedReleaser.releaseRounded(new ReleaseRequest(KEY, 50, 1.0, 1));

    assertThat(release.reused()).isFalse();
    assertThat(release.value()).isEqualTo(51.0);
    assertThat(release.epsilon()).isEqualTo(1.0);
    ArgumentCaptor<NoiseDrawDTO> draw = ArgumentCaptor.forClass(NoiseDrawDTO.class);
    verify(ledger).append(draw.capture());
    assertThat(draw.getValue().getReleasedValue()).isEqualTo(51.0);
    assertThat(draw.getValue().getRawValue()).isEqualTo(50);
  }
}
