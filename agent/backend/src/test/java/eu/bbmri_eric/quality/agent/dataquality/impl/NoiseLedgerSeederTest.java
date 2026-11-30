package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.dataquality.seeder.Seeder;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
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
class NoiseLedgerSeederTest {

  /** Deterministic randomness for the fresh-noise draws after seeding. */
  @TestConfiguration
  static class SeededRandomnessConfiguration {
    @Bean
    @Primary
    RandomGenerator seededRandomGenerator() {
      return new SplittableRandom(20261130L);
    }
  }

  @Autowired private Seeder noiseLedgerSeeder;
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
  void seed_emptyLedgerWithGeneratedHistory_seedsEachReleaseKeyOnce() {
    QualityCheck check = persistCheck("query1");
    reportRepository.save(generatedReportWithResult(check.getId(), 100, 95.5, 0.5));

    noiseLedgerSeeder.seed();

    List<NoiseLedgerEntry> seeds = noiseLedgerRepository.findAll();
    assertThat(seeds).hasSize(1);
    NoiseLedgerEntry seed = seeds.getFirst();
    assertThat(seed.getReleaseKey())
        .isEqualTo(ReleaseKey.forCheck("query1", check.getId()).value());
    assertThat(seed.getRawValue()).isEqualTo(100);
    assertThat(seed.getReleasedValue()).isEqualTo(95.5);
    assertThat(seed.getEpsilon()).isEqualTo(0.5);
    assertThat(seed.getSensitivity()).isEqualTo(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    assertThat(seed.getMechanism()).isNull();
    assertThat(seed.getReportId()).isNull();

    noiseLedgerSeeder.seed();

    assertThat(noiseLedgerRepository.findAll()).hasSize(1);
  }

  @Test
  void seed_nonEmptyLedger_addsNothing() {
    QualityCheck check = persistCheck("query1");
    reportRepository.save(generatedReportWithResult(check.getId(), 100, 95.5, 0.5));
    noiseLedger.append(previousDraw(ReleaseKey.forCheck("query1", check.getId()), 100, 42.0));

    noiseLedgerSeeder.seed();

    List<NoiseLedgerEntry> rows = noiseLedgerRepository.findAll();
    assertThat(rows).hasSize(1);
    assertThat(rows.getFirst().getReleasedValue()).isEqualTo(42.0);
  }

  @Test
  void seed_historyOfRemovedCheck_seedsNothing() {
    Report previous = new Report();
    previous.setStatus(ReportStatus.GENERATED);
    previous.addResult(new Result("c1", 987_654L, 100, 95.5, 80, 50, 0.5, null, null));
    reportRepository.save(previous);

    noiseLedgerSeeder.seed();

    assertThat(noiseLedgerRepository.findAll()).isEmpty();
  }

  @Test
  void seed_generatedTotalsHistory_seedsBothTotals() {
    reportRepository.save(generatedReportWithTotals(4321, 9876, 4330, 9880));

    noiseLedgerSeeder.seed();

    List<NoiseLedgerEntry> seeds = noiseLedgerRepository.findAll();
    assertThat(seeds)
        .extracting(NoiseLedgerEntry::getReleaseKey)
        .containsExactly(ReleaseKey.PATIENT_TOTAL.value(), ReleaseKey.SAMPLE_TOTAL.value());
    NoiseLedgerEntry patients = seeds.getFirst();
    assertThat(patients.getRawValue()).isEqualTo(4321);
    assertThat(patients.getReleasedValue()).isEqualTo(4330.0);
    assertThat(patients.getSensitivity()).isEqualTo(ReleasePolicy.PATIENT_TOTAL_SENSITIVITY);
    assertThat(patients.getMechanism()).isEqualTo(ReleasePolicy.ENTITY_TOTAL_MECHANISM);
    NoiseLedgerEntry samples = seeds.getLast();
    assertThat(samples.getRawValue()).isEqualTo(9876);
    assertThat(samples.getReleasedValue()).isEqualTo(9880.0);
    assertThat(samples.getSensitivity()).isEqualTo(ReleasePolicy.SAMPLE_TOTAL_SENSITIVITY);
  }

  @Test
  void execute_afterSeedingReuseHopHistory_drawsFreshAtAnchorDrift() {
    // Chain: noise was drawn for raw 100; the latest report (raw 103) reused it. The seeded
    // anchor must therefore be 100, so a drift of 6 triggers fresh noise even though the drift
    // from the latest raw value is only 3.
    QualityCheck check = persistCheck("query1");
    backdate(generatedReportWithResult(check.getId(), 100, 95.5, 0.5), 2);
    backdate(generatedReportWithResult(check.getId(), 103, 95.5, 0.5), 1);
    noiseLedgerSeeder.seed();

    Result current = new Result("c1", check.getId(), 106, null, 80, 50, null, null, null);
    step.execute(reportWithResult(current));

    assertThat(current.getObfuscatedValue()).isNotNull().isNotEqualTo(95.5);
  }

  @Test
  void execute_afterSeedingReuseChain_reusesPublishedValue() {
    QualityCheck check = persistCheck("query1");
    reportRepository.save(generatedReportWithResult(check.getId(), 100, 97.0, 0.7));
    noiseLedgerSeeder.seed();

    Result current = new Result("c1", check.getId(), 100, null, 80, 50, null, null, null);
    step.execute(reportWithResult(current));

    assertThat(current.getObfuscatedValue()).isEqualTo(97.0);
  }

  @Test
  void execute_afterSeedingSuppressedCollisionRun_replaysAnchorToLastFreshDraw() {
    // Every draw published the same value (as suppressed draws all publishing 0.0 would); the
    // anchor must replay forward to the last fresh draw (75), not stay at the run's oldest raw
    // (70). Drift from the replayed anchor is 4 → reuse; from the oldest raw it would be 9.
    QualityCheck check = persistCheck("query1");
    backdate(generatedReportWithResult(check.getId(), 70, 75.0, 0.5), 4);
    backdate(generatedReportWithResult(check.getId(), 72, 75.0, 0.5), 3);
    backdate(generatedReportWithResult(check.getId(), 75, 75.0, 0.5), 2);
    backdate(generatedReportWithResult(check.getId(), 77, 75.0, 0.5), 1);
    noiseLedgerSeeder.seed();

    Result current = new Result("c1", check.getId(), 79, null, 80, 50, null, null, null);
    step.execute(reportWithResult(current));

    assertThat(current.getObfuscatedValue()).isEqualTo(75.0);
    assertThat(current.getEpsilon()).isEqualTo(0.5);
  }

  @Test
  void execute_afterSeedingTotalsReuseHop_drawsFreshPatientNoise() {
    // Chain: noise was drawn for 4321; the latest report (4323) reused it. The seeded anchor is
    // 4321, so a drift of 39 triggers fresh noise.
    backdate(generatedReportWithTotals(4321, 9876, 4330, 9880), 2);
    backdate(generatedReportWithTotals(4323, 9876, 4330, 9880), 1);
    noiseLedgerSeeder.seed();
    whenSettings(10.0, 50);

    Report report = step.execute(reportWithTotals(4360, 9876));

    assertThat(report.getObfuscatedNumberOfEntities()).isBetween(4340, 4380);
    assertThat(report.getObfuscatedNumberOfSecondaryEntities()).isEqualTo(9880);
  }

  @Test
  void execute_afterSeedingTotalsRoundingCollisionRun_replaysAnchorToLastFreshDraw() {
    // Two consecutive fresh integer draws rounded to the same published value; the seeded anchor
    // must be the raw of the most recent fresh draw (306): drift from it is 4 → reuse.
    backdate(generatedReportWithTotals(300, 9876, 302, 9880), 2);
    backdate(generatedReportWithTotals(306, 9876, 302, 9880), 1);
    noiseLedgerSeeder.seed();
    whenSettings(10.0, 50);

    Report report = step.execute(reportWithTotals(310, 9876));

    assertThat(report.getObfuscatedNumberOfEntities()).isEqualTo(302);
    assertThat(report.getObfuscatedNumberOfSecondaryEntities()).isEqualTo(9880);
  }

  private QualityCheck persistCheck(String query) {
    return qualityCheckRepository.save(new QualityCheck("c1", "Check 1", query));
  }

  private Report generatedReportWithResult(
      Long checkId, int raw, double published, double epsilon) {
    Report report = new Report();
    report.setStatus(ReportStatus.GENERATED);
    report.addResult(new Result("c1", checkId, raw, published, 80, 50, epsilon, null, null));
    return report;
  }

  private Report generatedReportWithTotals(
      int patients, int samples, Integer noisyPatients, Integer noisySamples) {
    Report report = new Report();
    report.setStatus(ReportStatus.GENERATED);
    report.setNumberOfEntities(patients);
    report.setNumberOfSecondaryEntities(samples);
    report.setObfuscatedNumberOfEntities(noisyPatients);
    report.setObfuscatedNumberOfSecondaryEntities(noisySamples);
    return report;
  }

  private Report reportWithResult(Result result) {
    Report report = new Report();
    report.setResults(new ArrayList<>(List.of(result)));
    return report;
  }

  private Report reportWithTotals(int patients, int samples) {
    Report report = new Report();
    report.setNumberOfEntities(patients);
    report.setNumberOfSecondaryEntities(samples);
    return report;
  }

  private NoiseDrawDTO previousDraw(ReleaseKey key, int raw, double released) {
    NoiseDrawDTO draw = new NoiseDrawDTO();
    draw.setReleaseKey(key.value());
    draw.setRawValue(raw);
    draw.setReleasedValue(released);
    draw.setEpsilon(0.5);
    draw.setSensitivity(1);
    return draw;
  }

  /** Persists the report first: {@code @PrePersist} would overwrite a date set before insert. */
  private Report backdate(Report report, int daysAgo) {
    Report saved = reportRepository.save(report);
    saved.setGeneratedAt(LocalDateTime.now().minusDays(daysAgo));
    return reportRepository.save(saved);
  }

  private void whenSettings(double epsilon, int minThreshold) {
    settingsService.updateSettings(
        SettingsDTO.builder()
            .epsilon(epsilon)
            .delta(1e-8)
            .minThreshold(minThreshold)
            .noiseMechanism(NoiseMechanism.LAPLACE)
            .build());
  }
}
