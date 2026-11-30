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
    CountReleaser.Release release =
        releaser.release(
            request.count(),
            noiseLedger.findLatestRelease(request.key()).orElse(null),
            request.epsilon(),
            request.sensitivity());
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
