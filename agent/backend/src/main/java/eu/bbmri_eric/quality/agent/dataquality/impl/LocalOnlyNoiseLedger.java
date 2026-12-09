package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.util.Optional;

/**
 * Read-only ledger view for local-only reports: their noise draws are published to the report but
 * never recorded, so nothing they compute counts as published noise or consumes a refresh request.
 */
class LocalOnlyNoiseLedger implements NoiseLedger {

  private final NoiseLedger delegate;

  LocalOnlyNoiseLedger(NoiseLedger delegate) {
    this.delegate = delegate;
  }

  /** The ledger a report releases against: read-only for reports that are not sent. */
  static NoiseLedger forReport(NoiseLedger ledger, Report report) {
    return report.isLocalOnly() ? new LocalOnlyNoiseLedger(ledger) : ledger;
  }

  @Override
  public Optional<PreviousRelease> findLatestRelease(ReleaseKey key) {
    return delegate.findLatestRelease(key);
  }

  @Override
  public void append(NoiseDrawDTO draw) {
    // Nothing published, nothing to record: the draw is intentionally dropped.
  }

  @Override
  public boolean hasRefreshRequest(ReleaseKey key) {
    return delegate.hasRefreshRequest(key);
  }

  @Override
  public void requestRefresh(ReleaseKey key) {
    throw new UnsupportedOperationException(
        "Refresh requests must not be recorded while generating a report");
  }
}
