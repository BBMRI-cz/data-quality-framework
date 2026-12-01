package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.CountReleaser;

/**
 * One count release against the persistent noise ledger: reads the previous release, applies the
 * reuse rule via {@link CountReleaser}, and records fresh draws in the ledger. Reuses append
 * nothing — the published value stays exactly as it was recorded when it was drawn.
 */
class LedgerReleaser {

  private final CountReleaser releaser;
  private final NoiseLedger noiseLedger;
  private final Long reportId;

  LedgerReleaser(CountReleaser releaser, NoiseLedger noiseLedger, Long reportId) {
    this.releaser = releaser;
    this.noiseLedger = noiseLedger;
    this.reportId = reportId;
  }

  /** Releases one count for a key: reuses the ledger's previous value or draws and records new. */
  CountReleaser.Release release(ReleaseRequest request) {
    return record(request, compute(request));
  }

  /**
   * Same as {@link #release}, but the value that is both published and recorded is {@code
   * Math.round(value)} (as a double), so the ledger holds exactly what was published and every
   * later reuse decision is taken on that published number.
   */
  CountReleaser.Release releaseRounded(ReleaseRequest request) {
    CountReleaser.Release computed = compute(request);
    return record(
        request,
        new CountReleaser.Release(
            Math.round(computed.value()), computed.epsilon(), computed.reused()));
  }

  private CountReleaser.Release compute(ReleaseRequest request) {
    return releaser.release(
        request.count(),
        noiseLedger.findLatestRelease(request.key()).orElse(null),
        request.epsilon(),
        request.sensitivity());
  }

  /** Records a fresh draw in the ledger and returns the release as published. */
  private CountReleaser.Release record(ReleaseRequest request, CountReleaser.Release release) {
    if (!release.reused()) {
      noiseLedger.append(draw(request, release));
    }
    return release;
  }

  private NoiseDrawDTO draw(ReleaseRequest request, CountReleaser.Release release) {
    NoiseDrawDTO draw = new NoiseDrawDTO();
    draw.setReleaseKey(request.key().value());
    draw.setRawValue(request.count());
    draw.setReleasedValue(release.value());
    draw.setEpsilon(request.epsilon());
    draw.setSensitivity(request.sensitivity());
    draw.setMechanism(releaser.mechanism());
    draw.setReportId(reportId);
    return draw;
  }
}
