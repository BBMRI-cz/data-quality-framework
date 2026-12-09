package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.PreviousRelease;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LocalOnlyNoiseLedgerTest {

  private final NoiseLedger delegate = mock(NoiseLedger.class);
  private final NoiseLedger localOnly = new LocalOnlyNoiseLedger(delegate);

  private static Report reportSendableTo(Boolean sendToServers) {
    Report report = new Report();
    report.setSendToServers(sendToServers);
    return report;
  }

  @Test
  void forReport_localOnlyReport_returnsReadOnlyLedger() {
    assertThat(LocalOnlyNoiseLedger.forReport(delegate, reportSendableTo(false)))
        .isNotSameAs(delegate);
  }

  @Test
  void forReport_sharedOrUnsetReport_returnsOriginalLedger() {
    assertThat(LocalOnlyNoiseLedger.forReport(delegate, reportSendableTo(true))).isSameAs(delegate);
    assertThat(LocalOnlyNoiseLedger.forReport(delegate, reportSendableTo(null))).isSameAs(delegate);
  }

  @Test
  void readOperations_delegateToWrappedLedger() {
    PreviousRelease previous = new PreviousRelease(10.0, 1.0, LocalDateTime.now());
    when(delegate.findLatestRelease(ReleaseKey.PATIENT_TOTAL)).thenReturn(Optional.of(previous));

    assertThat(localOnly.findLatestRelease(ReleaseKey.PATIENT_TOTAL)).contains(previous);
    assertThat(localOnly.hasRefreshRequest(ReleaseKey.PATIENT_TOTAL)).isFalse();
    verify(delegate).hasRefreshRequest(ReleaseKey.PATIENT_TOTAL);
  }

  @Test
  void append_recordsNothing() {
    localOnly.append(new NoiseDrawDTO());

    verifyNoInteractions(delegate);
  }

  @Test
  void requestRefresh_isNeverValidDuringReportGeneration() {
    assertThatThrownBy(() -> localOnly.requestRefresh(ReleaseKey.PATIENT_TOTAL))
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
