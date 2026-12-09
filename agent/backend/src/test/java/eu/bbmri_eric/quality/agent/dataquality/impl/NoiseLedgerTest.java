package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@SpringBootTest
@Transactional
class NoiseLedgerTest {

  /** Frozen wall clock: ledger draws and refresh requests are stamped at the very same instant. */
  private static final Instant FIXED_INSTANT = Instant.now();

  /** Deterministic randomness for the fresh-noise draws in this class. */
  @TestConfiguration
  static class SeededRandomnessConfiguration {
    @Bean
    @Primary
    RandomGenerator seededRandomGenerator() {
      return new SplittableRandom(20261130L);
    }

    @Bean
    @Primary
    Clock fixedClock() {
      return Clock.fixed(FIXED_INSTANT, ZoneId.systemDefault());
    }
  }

  @Autowired private ObfuscationStep step;
  @Autowired private NoiseLedger noiseLedger;
  @Autowired private SettingsService settingsService;
  @Autowired private ReportRepository reportRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;
  @Autowired private NoiseLedgerRepository noiseLedgerRepository;

  @BeforeEach
  void setUp() {
    reportRepository.deleteAll();
    noiseLedgerRepository.deleteAll();
    settingsService.updateSettings(
        SettingsDTO.builder()
            .epsilon(10.0)
            .delta(1e-8)
            .minThreshold(10)
            .noiseMechanism(NoiseMechanism.LAPLACE)
            .build());
  }

  @Test
  void execute_afterCheckReinstallWithSameQuery_releasesSameValue() {
    QualityCheck check = persistCheck("query1");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);
    double released = first.getResults().getFirst().getObfuscatedValue();

    qualityCheckRepository.delete(check);
    QualityCheck reinstalled = persistCheck("query1");

    Report second = reportWithResult(reinstalled.getId(), 100);
    step.execute(second);

    assertThat(second.getResults().getFirst().getObfuscatedValue()).isEqualTo(released);
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void execute_afterReportDeletion_releasesSameValue() {
    QualityCheck check = persistCheck("query1");
    Report first = reportRepository.save(reportWithResult(check.getId(), 100));
    step.execute(first);
    double released = first.getResults().getFirst().getObfuscatedValue();

    reportRepository.deleteAll();

    Report second = step.execute(reportWithResult(check.getId(), 100));

    assertThat(second.getResults().getFirst().getObfuscatedValue()).isEqualTo(released);
  }

  @Test
  void execute_afterReportDeletion_releasesSameTotals() {
    Report first = reportRepository.save(newReportWithTotals(4321, 9876));
    step.execute(first);
    int patients = first.getObfuscatedNumberOfEntities();
    int samples = first.getObfuscatedNumberOfSecondaryEntities();

    reportRepository.deleteAll();

    Report second = step.execute(newReportWithTotals(4321, 9876));

    assertThat(second.getObfuscatedNumberOfEntities()).isEqualTo(patients);
    assertThat(second.getObfuscatedNumberOfSecondaryEntities()).isEqualTo(samples);
    assertThat(noiseLedgerRepository.findAll())
        .extracting(NoiseLedgerEntry::getReleaseKey)
        .containsExactlyInAnyOrder(
            ReleaseKey.PATIENT_TOTAL.value(), ReleaseKey.SAMPLE_TOTAL.value());
  }

  @Test
  void execute_afterCheckReinstallWithChangedQuery_drawsFreshNoise() {
    QualityCheck check = persistCheck("queryA");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);

    qualityCheckRepository.delete(check);
    QualityCheck reinstalled = persistCheck("queryB");

    Report second = reportWithResult(reinstalled.getId(), 100);
    step.execute(second);

    assertThat(second.getResults().getFirst().getObfuscatedValue())
        .isNotEqualTo(first.getResults().getFirst().getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll())
        .hasSize(2)
        .extracting(NoiseLedgerEntry::getReleaseKey)
        .doesNotHaveDuplicates();
  }

  @Test
  void freshDraw_appendsLedgerRowWithAllColumns() {
    QualityCheck check = persistCheck("query1");
    Report report = reportRepository.save(reportWithResult(check.getId(), 100));

    step.execute(report);

    List<NoiseLedgerEntry> draws = noiseLedgerRepository.findAll();
    assertThat(draws).hasSize(1);
    NoiseLedgerEntry draw = draws.getFirst();
    assertThat(draw.getReleaseKey())
        .isEqualTo(ReleaseKey.forCheck("query1", check.getId()).value());
    assertThat(draw.getRawValue()).isEqualTo(100);
    assertThat(draw.getReleasedValue())
        .isEqualTo(report.getResults().getFirst().getObfuscatedValue());
    assertThat(draw.getEpsilon()).isEqualTo(8.0);
    assertThat(draw.getSensitivity()).isEqualTo(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    assertThat(draw.getMechanism()).isEqualTo(NoiseMechanism.LAPLACE);
    assertThat(draw.getDrawnAt()).isNotNull();
    assertThat(draw.getReportId()).isEqualTo(report.getId());
  }

  @Test
  void reuse_appendsNoLedgerRowEvenForLargeCountChange() {
    QualityCheck check = persistCheck("query1");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);
    double released = first.getResults().getFirst().getObfuscatedValue();

    Report second = reportWithResult(check.getId(), 500);
    step.execute(second);

    assertThat(second.getResults().getFirst().getObfuscatedValue()).isEqualTo(released);
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void newCheck_drawsFreshNoiseOnItsFirstReport() {
    QualityCheck check = persistCheck("query1");

    Report report = step.execute(reportWithResult(check.getId(), 100));

    assertThat(report.getResults().getFirst().getObfuscatedValue()).isNotNull();
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void manualRefresh_afterRecentDraw_drawsOnceThenReuses() {
    QualityCheck check = persistCheck("query1");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);
    backdateLastDraw(3); // within the refresh period: only the request can trigger a redraw

    noiseLedger.requestRefresh(ReleaseKey.forCheck("query1", check.getId()));

    Report second = step.execute(reportWithResult(check.getId(), 120));
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // exactly one new draw

    Report third = step.execute(reportWithResult(check.getId(), 999));
    assertThat(third.getResults().getFirst().getObfuscatedValue())
        .isEqualTo(second.getResults().getFirst().getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // request consumed, no further spend
  }

  @Test
  void elapsedRefreshPeriod_drawsFreshWithoutAnyRequest() {
    QualityCheck check = persistCheck("query1");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);
    backdateLastDraw(91); // beyond the configured noiseRefreshPeriodDays

    Report second = step.execute(reportWithResult(check.getId(), 100));
    assertThat(noiseLedgerRepository.findAll()).hasSize(2);

    Report third = step.execute(reportWithResult(check.getId(), 101));
    assertThat(third.getResults().getFirst().getObfuscatedValue())
        .isEqualTo(second.getResults().getFirst().getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(2);
  }

  @Test
  void sameDayRefreshRequest_drawsExactlyOnceThenReuses() {
    QualityCheck check = persistCheck("query1");
    step.execute(reportWithResult(check.getId(), 100)); // fresh draw today

    noiseLedger.requestRefresh(ReleaseKey.forCheck("query1", check.getId()));

    Report second = step.execute(reportWithResult(check.getId(), 120));
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // the request still redraws today

    Report third = step.execute(reportWithResult(check.getId(), 999));
    assertThat(third.getResults().getFirst().getObfuscatedValue())
        .isEqualTo(second.getResults().getFirst().getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // request consumed, no further spend
  }

  @Test
  void refreshRequestedAtTheDrawInstant_drawsExactlyOnceThenReuses() {
    // Fixed clock: the request reloads with a timestamp equal to the draw, never after it.
    QualityCheck check = persistCheck("query1");
    step.execute(reportWithResult(check.getId(), 100));

    noiseLedger.requestRefresh(ReleaseKey.forCheck("query1", check.getId()));

    Report second = step.execute(reportWithResult(check.getId(), 120));
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // equal timestamps still redraw

    Report third = step.execute(reportWithResult(check.getId(), 999));
    assertThat(third.getResults().getFirst().getObfuscatedValue())
        .isEqualTo(second.getResults().getFirst().getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // request consumed, no further spend
  }

  @Test
  void execute_whenDataStoreIsDown_spendsNothingAndKeepsPendingRefreshRequests() {
    QualityCheck check = persistCheck("query1");
    ReleaseKey checkKey = ReleaseKey.forCheck("query1", check.getId());
    step.execute(reportWithResultAndTotals(check.getId(), 100, 4321, 9876)); // previous draws
    assertThat(noiseLedgerRepository.findAll()).hasSize(3);
    double spentBefore = epsilonSpentSoFar();

    noiseLedger.requestRefresh(checkKey);
    noiseLedger.requestRefresh(ReleaseKey.PATIENT_TOTAL);
    noiseLedger.requestRefresh(ReleaseKey.SAMPLE_TOTAL);

    // The store is unreachable: ResultDTO(errorMessage) leaves rawValue null and the stores
    // report null totals, so this report carries no counts to release at all.
    step.execute(reportWithResultAndTotals(check.getId(), null, null, null));

    assertThat(epsilonSpentSoFar()).isEqualTo(spentBefore); // the failed report spends nothing
    assertThat(noiseLedgerRepository.findAll()).hasSize(3);
    assertThat(noiseLedger.hasRefreshRequest(checkKey)).isTrue();
    assertThat(noiseLedger.hasRefreshRequest(ReleaseKey.PATIENT_TOTAL)).isTrue();
    assertThat(noiseLedger.hasRefreshRequest(ReleaseKey.SAMPLE_TOTAL)).isTrue();

    // Once the store answers again, every pending request yields exactly one fresh draw.
    step.execute(reportWithResultAndTotals(check.getId(), 100, 4321, 9876));
    noiseLedgerRepository.flush();

    assertThat(noiseLedgerRepository.findAll()).hasSize(6);
    assertThat(noiseLedger.hasRefreshRequest(checkKey)).isFalse();
    assertThat(noiseLedger.hasRefreshRequest(ReleaseKey.PATIENT_TOTAL)).isFalse();
    assertThat(noiseLedger.hasRefreshRequest(ReleaseKey.SAMPLE_TOTAL)).isFalse();

    step.execute(reportWithResultAndTotals(check.getId(), 120, 4400, 9900));

    assertThat(noiseLedgerRepository.findAll()).hasSize(6); // requests consumed, no further spend
  }

  @Test
  void execute_withTwoChecksSharingAQuery_releasesOneValueAndAppendsOneRow() {
    QualityCheck checkA = persistCheck("same query");
    QualityCheck checkB = persistCheck("same query");
    Report report = new Report();
    Result first = new Result("a", checkA.getId(), 100, null, 80, 50, null, null);
    Result second = new Result("b", checkB.getId(), 100, null, 80, 50, null, null);
    report.setResults(new ArrayList<>(List.of(first, second)));

    step.execute(report);

    assertThat(second.getObfuscatedValue()).isEqualTo(first.getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void localOnlyReport_newCheck_publishesValueWithoutRecordingIt() {
    QualityCheck check = persistCheck("query1");
    Report report = reportWithResult(check.getId(), 100);
    report.setSendToServers(false);

    step.execute(report);

    assertThat(report.getResults().getFirst().getObfuscatedValue()).isNotNull();
    assertThat(noiseLedgerRepository.findAll()).isEmpty();
    assertThat(epsilonSpentSoFar()).isZero();
  }

  @Test
  void localOnlyReport_reusesPublishedValueAndSpendsNothing() {
    QualityCheck check = persistCheck("query1");
    Report shared = step.execute(reportWithResult(check.getId(), 100));
    double released = shared.getResults().getFirst().getObfuscatedValue();
    double spentBefore = epsilonSpentSoFar();

    Report localOnly = reportWithResult(check.getId(), 120);
    localOnly.setSendToServers(false);
    step.execute(localOnly);

    assertThat(localOnly.getResults().getFirst().getObfuscatedValue()).isEqualTo(released);
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
    assertThat(epsilonSpentSoFar()).isEqualTo(spentBefore);
  }

  @Test
  void localOnlyReport_leavesPendingRefreshRequestForTheNextSharedReport() {
    QualityCheck check = persistCheck("query1");
    ReleaseKey key = ReleaseKey.forCheck("query1", check.getId());
    step.execute(reportWithResult(check.getId(), 100));
    noiseLedger.requestRefresh(key);
    double spentBefore = epsilonSpentSoFar();

    Report localOnly = reportWithResult(check.getId(), 120);
    localOnly.setSendToServers(false);
    step.execute(localOnly);

    assertThat(noiseLedgerRepository.findAll()).hasSize(1); // the local-only draw is not recorded
    assertThat(noiseLedger.hasRefreshRequest(key)).isTrue();
    assertThat(epsilonSpentSoFar()).isEqualTo(spentBefore);

    step.execute(reportWithResult(check.getId(), 120));

    assertThat(noiseLedgerRepository.findAll()).hasSize(2); // the shared report consumes it
    assertThat(noiseLedger.hasRefreshRequest(key)).isFalse();
  }

  private QualityCheck persistCheck(String query) {
    return qualityCheckRepository.save(new QualityCheck("c1", "Check 1", query));
  }

  /** Moves the single recorded draw into the past, simulating elapsed time within the test. */
  private void backdateLastDraw(int days) {
    NoiseLedgerEntry last = noiseLedgerRepository.findAll().getFirst();
    last.setDrawnAt(LocalDateTime.now().minusDays(days));
    noiseLedgerRepository.saveAndFlush(last);
  }

  private Report reportWithResult(Long checkId, int rawValue) {
    Report report = new Report();
    report.setResults(
        new ArrayList<>(List.of(new Result("c1", checkId, rawValue, null, 80, 50, null, null))));
    return report;
  }

  private Report newReportWithTotals(int patients, int samples) {
    Report report = new Report();
    report.setNumberOfEntities(patients);
    report.setNumberOfSecondaryEntities(samples);
    return report;
  }

  private Report reportWithResultAndTotals(
      Long checkId, Integer rawValue, Integer patients, Integer samples) {
    Report report = new Report();
    report.setResults(
        new ArrayList<>(List.of(new Result("c1", checkId, rawValue, null, 80, 50, null, null))));
    report.setNumberOfEntities(patients);
    report.setNumberOfSecondaryEntities(samples);
    return report;
  }

  /** Total epsilon recorded so far; a report that releases nothing must not move it. */
  private double epsilonSpentSoFar() {
    return noiseLedgerRepository.sumEpsilonDrawnSince(LocalDateTime.now().minusDays(1));
  }
}
