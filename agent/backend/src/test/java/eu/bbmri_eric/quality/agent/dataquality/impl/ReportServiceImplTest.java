package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.common.dto.FilterDTO.SortOrder;
import eu.bbmri_eric.quality.agent.common.dto.PageResponse;
import eu.bbmri_eric.quality.agent.common.exception.EntityNotFoundException;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.ReportPipeline;
import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import eu.bbmri_eric.quality.agent.dataquality.domain.Result;
import eu.bbmri_eric.quality.agent.dataquality.dto.ObfuscatedReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportFilterDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportUpdateDTO;
import eu.bbmri_eric.quality.agent.dataquality.exception.ReportGenerationInProgressException;
import eu.bbmri_eric.quality.agent.settings.domain.Settings;
import eu.bbmri_eric.quality.agent.settings.impl.SettingsRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ReportServiceImplTest {

  @Autowired private ReportRepository reportRepository;
  @Autowired private ReportService reportService;
  @Autowired private StaleReportReaper staleReportReaper;
  @Autowired private SettingsRepository settingsRepository;
  @MockitoBean private QualityCheckService cqlQueryService;
  @MockitoBean private ReportPipeline reportPipeline;

  private Report testReport;

  @BeforeEach
  void setUp() {
    reportRepository.deleteAll();

    QualityCheckDTO mockQuery1 =
        new QualityCheckDTO(
            1L,
            "Query 1",
            "Description 1",
            "library Query1 version '1.0.0'",
            QualityCheckType.CQL,
            10,
            30,
            1.0f);

    QualityCheckDTO mockQuery2 =
        new QualityCheckDTO(
            2L,
            "Query 2",
            "Description 2",
            "library Query2 version '1.0.0'",
            QualityCheckType.CQL,
            10,
            30,
            1.0f);

    when(cqlQueryService.findAll()).thenReturn(List.of(mockQuery1, mockQuery2));
    when(cqlQueryService.findById(1L)).thenReturn(mockQuery1);
    when(cqlQueryService.findById(2L)).thenReturn(mockQuery2);

    testReport = new Report();
    testReport.setNumberOfEntities(1000);
    testReport.setObfuscatedNumberOfEntities(1000);
    testReport.setStatus(ReportStatus.GENERATED);

    addResultToReport(testReport, "Check 1", 1L, 150, 155.5);
    addResultToReport(testReport, "Check 2", 1L, 75, 73.2);
    addResultToReport(testReport, "Check 3", 1L, 5, 0.0);
    addResultToReport(testReport, "Check 4", 2L, 200, 205.8);
    addResultToReport(testReport, "Check 5", 2L, 8, 0.0);

    testReport = reportRepository.save(testReport);
  }

  @AfterEach
  void tearDown() {
    // Do not leak reports in GENERATING state to other test classes sharing the test database:
    // only one report may be generated at a time.
    reportRepository.deleteAll();
  }

  private void addResultToReport(
      Report report, String checkName, Long checkId, Integer rawValue, Double obfuscatedValue) {
    Result result = new Result(checkName, checkId, rawValue, obfuscatedValue, 10, 30, 1.0, null);
    report.addResult(result);
  }

  @Nested
  @DisplayName("Create")
  class Create {

    @Test
    @DisplayName("should create a report in GENERATING state when none is being generated")
    void create_whenNoReportIsGenerating_createsReport() {
      ReportDTO created = reportService.create(new ReportCreateDTO());

      assertThat(created.getId()).isNotNull();
      Report persisted = reportRepository.findById(created.getId()).orElseThrow();
      assertThat(persisted.getStatus()).isEqualTo(ReportStatus.GENERATING);
    }

    @Test
    @DisplayName("should reject report creation while another report is being generated")
    void create_whenReportIsGenerating_throws() {
      Report generating = new Report();
      generating.setStatus(ReportStatus.GENERATING);
      reportRepository.save(generating);
      long countBefore = reportRepository.count();

      assertThatThrownBy(() -> reportService.create(new ReportCreateDTO()))
          .isInstanceOf(ReportGenerationInProgressException.class)
          .hasMessageContaining(generating.getId().toString());

      assertThat(reportRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("should mark reports stuck in GENERATING as FAILED on startup")
    void failStaleGeneratingReportsOnStartup_marksThemFailed() {
      Report stale = new Report();
      stale.setStatus(ReportStatus.GENERATING);
      stale = reportRepository.save(stale);

      staleReportReaper.failStaleGeneratingReportsOnStartup();

      assertThat(reportRepository.findById(stale.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.FAILED);
    }

    @Test
    @DisplayName("should not touch completed reports on startup")
    void failStaleGeneratingReportsOnStartup_keepsGeneratedReports() {
      staleReportReaper.failStaleGeneratingReportsOnStartup();

      assertThat(reportRepository.findById(testReport.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.GENERATED);
    }

    @Test
    @DisplayName("should fail stale generating reports and allow a new report instead")
    void create_whenGeneratingReportIsStale_failsItAndCreatesReport() {
      Report stale = new Report();
      stale.setStatus(ReportStatus.GENERATING);
      stale = reportRepository.save(stale);
      stale.setGeneratedAt(java.time.LocalDateTime.now().minusHours(7));
      reportRepository.save(stale);

      ReportDTO created = reportService.create(new ReportCreateDTO());

      assertThat(created.getId()).isNotNull();
      assertThat(reportRepository.findById(stale.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.FAILED);
    }

    @Test
    @DisplayName("should only fail stale reports in the scheduled sweep")
    void failStaleGeneratingReports_failsOnlyStaleReports() {
      Report stale = new Report();
      stale.setStatus(ReportStatus.GENERATING);
      stale = reportRepository.save(stale);
      stale.setGeneratedAt(java.time.LocalDateTime.now().minusHours(7));
      reportRepository.save(stale);
      Report fresh = new Report();
      fresh.setStatus(ReportStatus.GENERATING);
      fresh = reportRepository.save(fresh);

      staleReportReaper.failStaleGeneratingReports();

      assertThat(reportRepository.findById(stale.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.FAILED);
      assertThat(reportRepository.findById(fresh.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.GENERATING);
    }
  }

  @Nested
  @DisplayName("Send to servers")
  class SendToServers {

    private void setAutomaticReporting(boolean value) {
      settingsRepository.save(new Settings("automaticReporting", String.valueOf(value)));
    }

    @Test
    @DisplayName("should follow the setting when the request omits sendToServers")
    void create_withoutSendToServers_usesSetting() {
      setAutomaticReporting(false);

      ReportDTO created = reportService.create(new ReportCreateDTO());

      assertThat(created.getSendToServers()).isFalse();
      ReportDTO reread = reportService.findById(created.getId());
      assertThat(reread.getSendToServers()).isFalse();
      assertThat(reread.getSharedAt()).isNull();
    }

    @Test
    @DisplayName("should read a missing setting row as automatic reporting on")
    void create_withMissingSettingRow_sends() {
      settingsRepository.deleteById("automaticReporting");

      ReportDTO created = reportService.create(new ReportCreateDTO());

      assertThat(created.getSendToServers()).isTrue();
    }

    @Test
    @DisplayName("should stay local only when the request says so against an enabled setting")
    void create_withExplicitFalseAndSettingOn_staysLocalOnly() {
      ReportCreateDTO create = new ReportCreateDTO();
      create.setSendToServers(false);

      ReportDTO created = reportService.create(create);

      assertThat(created.getSendToServers()).isFalse();
    }

    @Test
    @DisplayName("should send when the request asks explicitly against a disabled setting")
    void create_withExplicitTrueAndSettingOff_sends() {
      setAutomaticReporting(false);
      ReportCreateDTO create = new ReportCreateDTO();
      create.setSendToServers(true);

      ReportDTO created = reportService.create(create);

      assertThat(created.getSendToServers()).isTrue();
    }

    @Test
    @DisplayName("should stamp sharedAt only on the first mark")
    void markShared_calledTwice_keepsFirstTimestamp() {
      reportService.markShared(testReport.getId());
      LocalDateTime first = reportService.findById(testReport.getId()).getSharedAt();
      assertThat(first).isNotNull();

      reportService.markShared(testReport.getId());

      assertThat(reportService.findById(testReport.getId()).getSharedAt()).isEqualTo(first);
    }
  }

  @Nested
  @DisplayName("Differential Privacy Obfuscation")
  class DifferentialPrivacyObfuscation {

    @Test
    @DisplayName("should never expose raw count values")
    void shouldNeverExposeRawValues() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      double[] returnedValues =
          reportDTO.getResults().stream().mapToDouble(QualityCheckResultDTO::getResult).toArray();

      double[] expectedRawProportions = {0.15, 0.075, 0.005, 0.20, 0.008};

      for (int i = 0; i < returnedValues.length; i++) {
        boolean isDifferent = Math.abs(returnedValues[i] - expectedRawProportions[i]) > 0.0001;
        boolean isSuppressed = returnedValues[i] == 0.0;

        assertThat(isDifferent || isSuppressed)
            .as("Value at index %d should be obfuscated or suppressed", i)
            .isTrue();
      }
    }

    @Test
    @DisplayName("should apply noise to all non-suppressed values")
    void shouldApplyNoiseToValues() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      QualityCheckResultDTO check1 = reportDTO.getResults().getFirst();
      assertThat(check1.getResult()).isEqualTo(0.16);

      QualityCheckResultDTO check2 = reportDTO.getResults().get(1);
      assertThat(check2.getResult()).isEqualTo(0.07);
    }

    @Test
    @DisplayName("should suppress low counts (return 0.0)")
    void shouldSuppressLowCounts() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      QualityCheckResultDTO check3 = reportDTO.getResults().get(2);
      assertThat(check3.getResult()).isEqualTo(0.0);

      QualityCheckResultDTO check5 = reportDTO.getResults().get(4);
      assertThat(check5.getResult()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("should use obfuscated totals as denominator, not raw counts")
    void shouldUseObfuscatedValues() {
      Report report = new Report();
      report.setNumberOfEntities(100);
      report.setObfuscatedNumberOfEntities(120);
      report.setStatus(ReportStatus.GENERATED);

      addResultToReport(report, "Test Check", 1L, 50, 60.0);
      Report savedReport = reportRepository.save(report);

      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(savedReport.getId());

      assertThat(reportDTO.getResults().getFirst().getResult()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("should return different values for normal and obfuscated reports")
    void shouldReturnDifferentValuesForNormalAndObfuscatedReports() {
      ReportDTO normalReport = reportService.findById(testReport.getId());
      ObfuscatedReportDTO obfuscatedReport = reportService.getObfuscatedById(testReport.getId());

      double normalCount = normalReport.getResults().getFirst().getRawValue();
      double obfuscatedValue = obfuscatedReport.getResults().getFirst().getResult();

      assertThat(obfuscatedValue).isNotEqualTo(normalCount);
    }

    @Test
    @DisplayName("should handle reports with zero entities (0/0 case)")
    void shouldHandleZeroEntities() {
      Report report = new Report();
      report.setNumberOfEntities(0);
      report.setObfuscatedNumberOfEntities(0);
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Test Check", 1L, 0, 0.0);
      Report savedReport = reportRepository.save(report);

      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(savedReport.getId());

      assertThat(reportDTO.getResults()).hasSize(1);
      assertThat(reportDTO.getResults().getFirst().getResult()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("should handle reports with null entities")
    void shouldHandleNullEntities() {
      Report report = new Report();
      report.setNumberOfEntities(0);
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Test Check", 1L, null, null);
      Report savedReport = reportRepository.save(report);

      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(savedReport.getId());

      assertThat(reportDTO.getResults()).hasSize(1);
      assertThat(reportDTO.getResults().getFirst().getResult()).isEqualTo(null);
    }

    @Test
    @DisplayName("should share obfuscated entity counts instead of raw counts")
    void shouldShareObfuscatedEntityCounts() {
      Report report = new Report();
      report.setNumberOfEntities(678);
      report.setNumberOfSecondaryEntities(1273);
      report.setObfuscatedNumberOfEntities(700);
      report.setObfuscatedNumberOfSecondaryEntities(1290);
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Test Check", 1L, null, null);
      Report savedReport = reportRepository.save(report);
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(savedReport.getId());
      assertThat(reportDTO.getTotalPatients()).isEqualTo(700);
      assertThat(reportDTO.getTotalSamples()).isEqualTo(1290);
      assertThat(reportDTO.getTotalPatients()).isNotEqualTo(savedReport.getNumberOfEntities());
      assertThat(reportDTO.getTotalSamples())
          .isNotEqualTo(savedReport.getNumberOfSecondaryEntities());
    }

    @Test
    @DisplayName("should never expose raw totals for reports without obfuscated counts")
    void shouldSuppressTotalsWhenObfuscatedCountsMissing() {
      Report report = new Report();
      report.setNumberOfEntities(678);
      report.setNumberOfSecondaryEntities(1273);
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Test Check", 1L, null, null);
      Report savedReport = reportRepository.save(report);
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(savedReport.getId());
      assertThat(reportDTO.getTotalPatients()).isNull();
      assertThat(reportDTO.getTotalSamples()).isNull();
    }

    @Test
    @DisplayName(
        "should protect against inference attacks - multiple queries don't reveal exact values")
    void shouldProtectAgainstInferenceAttacks() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      QualityCheckResultDTO check1 = reportDTO.getResults().getFirst();
      double noisyProportion = check1.getResult();
      double noisyCount = noisyProportion * 1000;

      assertThat(noisyCount).isNotEqualTo(150.0);
      assertThat(noisyCount).isGreaterThan(0.0);
    }
  }

  @Nested
  @DisplayName("Check ID Formatting")
  class CheckIdFormatting {

    @Test
    @DisplayName("should create hash for check ID")
    void shouldCreateHashForCheckId() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      for (QualityCheckResultDTO result : reportDTO.getResults()) {
        assertThat(result.getHash())
            .as("Check ID hash should not be null or empty")
            .isNotNull()
            .isNotEmpty();
      }
    }

    @Test
    @DisplayName("should hash CQL query content, not just ID")
    void shouldHashQueryContent() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      String hash = reportDTO.getResults().getFirst().getHash();
      assertThat(hash).matches("[a-f0-9]{64}");
    }

    @Test
    @DisplayName("should use same hash for same check ID")
    void shouldUseSameHashForSameCheckId() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      String hash1 = reportDTO.getResults().getFirst().getHash();
      String hash2 = reportDTO.getResults().get(1).getHash();
      String hash3 = reportDTO.getResults().get(2).getHash();

      assertThat(hash1).isEqualTo(hash2);
      assertThat(hash2).isEqualTo(hash3);
    }

    @Test
    @DisplayName("should use different hash for different check IDs")
    void shouldUseDifferentHashForDifferentCheckIds() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      String hash1 = reportDTO.getResults().getFirst().getHash();
      String hash4 = reportDTO.getResults().get(3).getHash();

      assertThat(hash1).isNotEqualTo(hash4);
    }
  }

  @Nested
  @DisplayName("Get by ID")
  class GetById {

    @Test
    @DisplayName("should return report with obfuscated results")
    void shouldReturnReportWithObfuscatedResults() {
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(testReport.getId());

      assertThat(reportDTO.getResults()).hasSize(5);
      assertThat(reportDTO.getResults().getFirst().getResult()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("should return zero when number of entities is null")
    void shouldReturnZeroWhenNumberOfEntitiesIsNull() {
      Report report = new Report();
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Check with null entities", 1L, 50, 25.0);
      report = reportRepository.save(report);

      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(report.getId());

      assertThat(reportDTO.getResults()).hasSize(1);
      assertThat(reportDTO.getResults().getFirst().getResult()).isNull();
    }

    @Test
    @DisplayName("should accept null values")
    void nullValuesForResults() {
      Report report = new Report();
      report.setNumberOfEntities(1000);
      report.setStatus(ReportStatus.GENERATED);
      addResultToReport(report, "Check with null obfuscated value", 1L, null, null);
      report = reportRepository.save(report);
      ObfuscatedReportDTO reportDTO = reportService.getObfuscatedById(report.getId());
      assertThat(reportDTO.getResults()).hasSize(1);
      assertThat(reportDTO.getResults().getFirst().getResult()).isNull();
    }
  }

  @Nested
  @DisplayName("Lifecycle")
  class Lifecycle {

    @Test
    @DisplayName("should reject updating a missing report")
    void update_whenReportMissing_throwsEntityNotFound() {
      ReportUpdateDTO update = new ReportUpdateDTO();
      update.setStatus(ReportStatus.FAILED);

      assertThatThrownBy(() -> reportService.update(999_999L, update))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("999999");
    }

    @Test
    @DisplayName("should reject user-driven transitions into GENERATING")
    void update_toGenerating_throwsIllegalState() {
      ReportUpdateDTO update = new ReportUpdateDTO();
      update.setStatus(ReportStatus.GENERATING);

      assertThatThrownBy(() -> reportService.update(testReport.getId(), update))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("pipeline-managed");
    }

    @Test
    @DisplayName("should reject reviving a failed report")
    void update_failedReportToGenerated_throwsIllegalState() {
      Report failed = new Report();
      failed.setStatus(ReportStatus.FAILED);
      Long failedId = reportRepository.save(failed).getId();
      ReportUpdateDTO update = new ReportUpdateDTO();
      update.setStatus(ReportStatus.GENERATED);

      assertThatThrownBy(() -> reportService.update(failedId, update))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("cannot be revived");
    }

    @Test
    @DisplayName("should reject re-failing an already failed report")
    void update_failedReportToFailed_throwsIllegalState() {
      Report failed = new Report();
      failed.setStatus(ReportStatus.FAILED);
      Long failedId = reportRepository.save(failed).getId();
      ReportUpdateDTO update = new ReportUpdateDTO();
      update.setStatus(ReportStatus.FAILED);

      assertThatThrownBy(() -> reportService.update(failedId, update))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("already failed");
    }

    @Test
    @DisplayName("should mark a report as failed and persist the change")
    void update_toFailed_marksFailed() {
      ReportUpdateDTO update = new ReportUpdateDTO();
      update.setStatus(ReportStatus.FAILED);

      ReportDTO updated = reportService.update(testReport.getId(), update);

      assertThat(updated.getStatus()).isEqualTo(ReportStatus.FAILED);
      assertThat(reportRepository.findById(testReport.getId()).orElseThrow().getStatus())
          .isEqualTo(ReportStatus.FAILED);
    }

    @Test
    @DisplayName("should keep status when the update carries none")
    void update_withoutStatus_keepsCurrentStatus() {
      ReportDTO updated = reportService.update(testReport.getId(), new ReportUpdateDTO());

      assertThat(updated.getStatus()).isEqualTo(ReportStatus.GENERATED);
    }

    @Test
    @DisplayName("should reject deleting a missing report")
    void delete_whenReportMissing_throwsEntityNotFound() {
      assertThatThrownBy(() -> reportService.delete(999_999L))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("999999");

      assertThat(reportService.exists(testReport.getId())).isTrue();
    }

    @Test
    @DisplayName("should remove an existing report")
    void delete_existingReport_removesIt() {
      reportService.delete(testReport.getId());

      assertThat(reportService.exists(testReport.getId())).isFalse();
    }

    @Test
    @DisplayName("should reject reading a missing report")
    void findById_whenReportMissing_throwsEntityNotFound() {
      assertThatThrownBy(() -> reportService.findById(999_999L))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("999999");
    }

    @Test
    @DisplayName("should map raw results when reading by id")
    void findById_mapsResults() {
      ReportDTO report = reportService.findById(testReport.getId());

      assertThat(report.getResults()).hasSize(5);
      assertThat(report.getResults().getFirst().getRawValue()).isEqualTo(150);
    }

    @Test
    @DisplayName("should reject reading obfuscated data of a missing report")
    void getObfuscatedById_whenReportMissing_throwsEntityNotFound() {
      assertThatThrownBy(() -> reportService.getObfuscatedById(999_999L))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("999999");
    }

    @Test
    @DisplayName("should page reports ordered by the requested property")
    void findAll_ordersAndPagesByRequestedProperty() {
      for (int count : new int[] {10, 20}) {
        Report report = new Report();
        report.setNumberOfEntities(count);
        report.setStatus(ReportStatus.GENERATED);
        reportRepository.save(report);
      }

      PageResponse<ReportDTO> page =
          reportService.findAll(new ReportFilterDTO(0, 2, "numberOfEntities", SortOrder.DESC));

      assertThat(page.getContent())
          .extracting(ReportDTO::getNumberOfEntities)
          .containsExactly(1000, 20);
      assertThat(page.getTotalElements()).isGreaterThanOrEqualTo(3);
      assertThat(page.getPage()).isZero();
    }
  }
}
