package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseDraw;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import jakarta.transaction.Transactional;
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

  /** Deterministic randomness for the fresh-noise draws in this class. */
  @TestConfiguration
  static class SeededRandomnessConfiguration {
    @Bean
    @Primary
    RandomGenerator seededRandomGenerator() {
      return new SplittableRandom(20261130L);
    }
  }

  @Autowired private ObfuscationStep step;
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
        .extracting(NoiseDraw::getMetricKey)
        .containsExactlyInAnyOrder(
            ObfuscationStep.ENTITIES_METRIC_KEY, ObfuscationStep.SECONDARY_ENTITIES_METRIC_KEY);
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
        .extracting(NoiseDraw::getMetricKey)
        .doesNotHaveDuplicates();
  }

  @Test
  void freshDraw_appendsLedgerRowWithAllColumns() {
    QualityCheck check = persistCheck("query1");
    Report report = reportRepository.save(reportWithResult(check.getId(), 100));

    step.execute(report);

    List<NoiseDraw> draws = noiseLedgerRepository.findAll();
    assertThat(draws).hasSize(1);
    NoiseDraw draw = draws.getFirst();
    assertThat(draw.getMetricKey()).isEqualTo(CheckHash.of("query1", check.getId()));
    assertThat(draw.getStratum()).isNull();
    assertThat(draw.getRawValue()).isEqualTo(100);
    assertThat(draw.getReleasedValue())
        .isEqualTo(report.getResults().getFirst().getObfuscatedValue());
    assertThat(draw.getEpsilon()).isEqualTo(8.0);
    assertThat(draw.getSensitivity()).isEqualTo(ObfuscationStep.RESULT_SENSITIVITY);
    assertThat(draw.getMechanism()).isEqualTo(NoiseMechanism.LAPLACE);
    assertThat(draw.getDrawnAt()).isNotNull();
    assertThat(draw.getReportId()).isEqualTo(report.getId());
  }

  @Test
  void reuse_appendsNoLedgerRow() {
    QualityCheck check = persistCheck("query1");
    Report first = reportWithResult(check.getId(), 100);
    step.execute(first);
    double released = first.getResults().getFirst().getObfuscatedValue();

    Report second = reportWithResult(check.getId(), 103);
    step.execute(second);

    assertThat(second.getResults().getFirst().getObfuscatedValue()).isEqualTo(released);
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void execute_withTwoChecksSharingAQuery_releasesOneValueAndAppendsOneRow() {
    QualityCheck checkA = persistCheck("same query");
    QualityCheck checkB = persistCheck("same query");
    Report report = new Report();
    Result first = new Result("a", checkA.getId(), 100, null, 80, 50, null, null, null);
    Result second = new Result("b", checkB.getId(), 100, null, 80, 50, null, null, null);
    report.setResults(new ArrayList<>(List.of(first, second)));

    step.execute(report);

    assertThat(second.getObfuscatedValue()).isEqualTo(first.getObfuscatedValue());
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void execute_withEmptyLedger_seedsFromGeneratedHistoryAndNeverSeedsAgain() {
    QualityCheck check = persistCheck("query1");
    Report previous = new Report();
    previous.setStatus(ReportStatus.GENERATED);
    previous.addResult(new Result("c1", check.getId(), 100, 95.5, 80, 50, 0.5, null, null));
    reportRepository.save(previous);

    Report report = step.execute(reportWithResult(check.getId(), 100));

    assertThat(report.getResults().getFirst().getObfuscatedValue()).isEqualTo(95.5);
    List<NoiseDraw> seeds = noiseLedgerRepository.findAll();
    assertThat(seeds).hasSize(1);
    assertThat(seeds.getFirst().getMetricKey()).isEqualTo(CheckHash.of("query1", check.getId()));
    assertThat(seeds.getFirst().getRawValue()).isEqualTo(100);
    assertThat(seeds.getFirst().getReleasedValue()).isEqualTo(95.5);
    assertThat(seeds.getFirst().getEpsilon()).isEqualTo(0.5);
    assertThat(seeds.getFirst().getMechanism()).isNull();
    assertThat(seeds.getFirst().getReportId()).isNull();

    Report second = step.execute(reportWithResult(check.getId(), 100));

    assertThat(second.getResults().getFirst().getObfuscatedValue()).isEqualTo(95.5);
    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void seedIfEmpty_skipsHistoryOfRemovedChecks() {
    Report previous = new Report();
    previous.setStatus(ReportStatus.GENERATED);
    previous.addResult(new Result("c1", 987_654L, 100, 95.5, 80, 50, 0.5, null, null));
    reportRepository.save(previous);

    Report report = step.execute(reportWithResult(987_654L, 100));

    assertThat(report.getResults().getFirst().getObfuscatedValue()).isNotEqualTo(95.5);
    List<NoiseDraw> rows = noiseLedgerRepository.findAll();
    assertThat(rows).hasSize(1);
    assertThat(rows.getFirst().getMechanism()).isEqualTo(NoiseMechanism.LAPLACE);
  }

  private QualityCheck persistCheck(String query) {
    return qualityCheckRepository.save(new QualityCheck("c1", "Check 1", query));
  }

  private Report reportWithResult(Long checkId, int rawValue) {
    Report report = new Report();
    report.setResults(
        new ArrayList<>(
            List.of(new Result("c1", checkId, rawValue, null, 80, 50, null, null, null))));
    return report;
  }

  private Report newReportWithTotals(int patients, int samples) {
    Report report = new Report();
    report.setNumberOfEntities(patients);
    report.setNumberOfSecondaryEntities(samples);
    return report;
  }
}
