package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.QueryType;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class ReportPdfServiceImplTest {

  private static final String REPORT_ID = "r-1";
  private static final String AGENT_ID = "agent-42";

  private ReportRepository reportRepository;
  private AgentRepository agentRepository;
  private ObjectProvider<BuildProperties> buildPropertiesProvider;
  private ReportPdfServiceImpl service;

  @BeforeEach
  void setUp() {
    reportRepository = mock(ReportRepository.class);
    agentRepository = mock(AgentRepository.class);
    buildPropertiesProvider = mock(ObjectProvider.class);
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    SpringTemplateEngine engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    service =
        new ReportPdfServiceImpl(
            engine, reportRepository, agentRepository, buildPropertiesProvider);
  }

  @Test
  void generateReportSummary_withResultsAndAgent_rendersCheckNamesStatusesAndTotals()
      throws Exception {
    QualityCheck birthDate = check("Missing birth date", "Missing birth dates.", 2.0, 10.0);
    QualityCheck consistency = check("Sample consistency", "", 1.0, 2.0);
    QualityCheck coverage = check("Donor coverage", null, 5.0, 15.0);
    Report report = report();
    report.setTotalPatients(150);
    report.setTotalSamples(420);
    report.addQualityCheckResult(version(birthDate, "hash-a"), 0.05);
    report.addQualityCheckResult(version(consistency, "hash-b"), 0.075);
    report.addQualityCheckResult(version(coverage, "hash-c"), null);
    Agent agent = new Agent(AGENT_ID);
    agent.setName("Brno Site");
    agent.setVersion("1.4.2");
    when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(buildPropertiesProvider.getIfAvailable()).thenReturn(null);

    byte[] pdf = service.generateReportSummary(REPORT_ID);

    String text = textOf(pdf);
    assertTrue(text.contains("Brno Site"));
    assertTrue(text.contains(AGENT_ID));
    assertTrue(text.contains("1.4.2"));
    assertTrue(text.contains("Missing birth date"));
    assertTrue(text.contains("Sample consistency"));
    assertTrue(text.contains("Donor coverage"));
    assertTrue(text.contains("~5%"), "warning result shown: " + text);
    assertTrue(text.contains("WARNING"));
    assertTrue(text.contains("~7.5%"), "fractional percentage formatted with one decimal");
    // uppercased/letter-spaced labels make exact extraction brittle; count case-insensitive instead
    String flat = text.toLowerCase().replaceAll("\\s+", "");
    assertTrue(
        countMatches(flat, "error") >= 3,
        "two FAILED badges plus the Errors summary label expected");
    assertTrue(text.contains("Result unavailable"), "null result rendered as unavailable");
    assertTrue(text.contains("150"));
    assertTrue(text.contains("420"));
    assertTrue(text.contains("unknown"), "missing build properties render as unknown version");
  }

  @Test
  void generateReportSummary_withBuildProperties_rendersPlatformVersion() throws Exception {
    when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report()));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());
    BuildProperties buildProperties = mock(BuildProperties.class);
    when(buildProperties.getVersion()).thenReturn("9.9.9");
    when(buildPropertiesProvider.getIfAvailable()).thenReturn(buildProperties);

    String text = textOf(service.generateReportSummary(REPORT_ID));

    assertTrue(text.contains("9.9.9"));
  }

  @Test
  void generateReportSummary_withUnknownAgent_rendersAgentPlaceholders() throws Exception {
    when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report()));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());
    when(buildPropertiesProvider.getIfAvailable()).thenReturn(null);

    String text = textOf(service.generateReportSummary(REPORT_ID));

    assertTrue(text.contains("Unknown Agent"));
    assertTrue(text.contains("Unknown"));
  }

  @Test
  void generateReportSummary_withEmptyResultsAndMissingTotals_rendersZeroCountsAndNA()
      throws Exception {
    Report report = report();
    when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(new Agent(AGENT_ID)));
    when(buildPropertiesProvider.getIfAvailable()).thenReturn(null);

    String text = textOf(service.generateReportSummary(REPORT_ID));

    assertTrue(text.contains(REPORT_ID));
    assertTrue(text.contains("N/A"), "missing timestamp/totals render as N/A");
    assertFalse(
        text.contains("of records have this problem"), "no result rows expected for empty report");
  }

  @Test
  void renderReportSummaryHtml_withPublication_containsAlternateLinksAndSha256() {
    when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(report()));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(new Agent(AGENT_ID)));
    when(buildPropertiesProvider.getIfAvailable()).thenReturn(null);
    ReportPublicationDTO publication =
        new ReportPublicationDTO(
            Instant.parse("2026-02-01T08:00:00Z"),
            "admin",
            "http://localhost/api/v1/published-reports/" + REPORT_ID,
            "d1b3f4a9c7e60524b0c1d2e3f4051627");

    String html = service.renderReportSummaryHtml(REPORT_ID, publication);

    assertTrue(html.contains("d1b3f4a9c7e60524b0c1d2e3f4051627"));
    assertTrue(html.contains("rel=\"alternate\""));
    assertTrue(html.contains("?format=ttl"));
    assertTrue(html.contains("?format=jsonld"));
  }

  @Test
  void generateReportSummary_whenReportDoesNotExist_throwsEntityNotFound() {
    when(reportRepository.findById("missing")).thenReturn(Optional.empty());

    EntityNotFoundException error =
        assertThrows(EntityNotFoundException.class, () -> service.generateReportSummary("missing"));

    assertTrue(error.getMessage().contains("missing"));
  }

  private static Report report() {
    Report report = new Report();
    ReflectionTestUtils.setField(report, "id", REPORT_ID);
    ReflectionTestUtils.setField(report, "timestamp", Instant.parse("2026-01-15T10:15:30Z"));
    report.setAgentId(AGENT_ID);
    return report;
  }

  private static QualityCheck check(String name, String description, double warn, double error) {
    return new QualityCheck(name, description, warn, error, null);
  }

  private static QualityCheckVersion version(QualityCheck check, String hash) {
    QualityCheckVersion version =
        new QualityCheckVersion(check, 1, "SELECT 1", hash, QueryType.UNKNOWN);
    check.addVersion(version);
    return version;
  }

  private static int countMatches(String text, String needle) {
    int count = 0;
    for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) {
      count++;
    }
    return count;
  }

  private static String textOf(byte[] pdf) throws IOException {
    String raw = new String(pdf, 0, 4, StandardCharsets.US_ASCII);
    assertEquals("%PDF", raw);
    try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdf))) {
      return new PDFTextStripper().getText(document);
    }
  }
}
