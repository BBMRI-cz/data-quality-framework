package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.server.dataquality.domain.PublicationStamp;
import eu.bbmri_eric.quality.server.dataquality.domain.PublishedReport;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for ReportPublicationServiceImpl. */
@ExtendWith(MockitoExtension.class)
class ReportPublicationServiceImplTest {

  private static final String TURTLE =
      "@prefix dqv: <http://www.w3.org/ns/dqv#> . <> a dqv:QualityMeasurementDataset .";
  private static final Instant PUBLISHED_AT = Instant.parse("2026-02-03T10:15:30Z");

  @Mock private PublishedReportRepository publishedReportRepository;
  @Mock private ReportPublicationRenderer reportPublicationRenderer;
  @Mock private PublicationContext publicationContext;

  private ReportPublicationServiceImpl service;

  @BeforeEach
  void setUp() {
    service =
        new ReportPublicationServiceImpl(
            publishedReportRepository, reportPublicationRenderer, publicationContext);
  }

  @Test
  void findPublications_withEmptyIds_returnsEmptyMapWithoutQuery() {
    Map<String, ReportPublicationDTO> publications = service.findPublications(List.of());

    assertTrue(publications.isEmpty());
    verifyNoInteractions(publishedReportRepository, publicationContext);
  }

  @Test
  void findPublications_withKnownIds_returnsDtoForEachStoredSnapshot() {
    PublishedReport stored =
        new PublishedReport(
            new PublicationStamp("report-1", "admin", PUBLISHED_AT), TURTLE, "<html/>");
    when(publishedReportRepository.findAllById(List.of("report-1", "report-2")))
        .thenReturn(List.of(stored));
    when(publicationContext.publicUrl("report-1"))
        .thenReturn("http://localhost/api/v1/published-reports/report-1");

    Map<String, ReportPublicationDTO> publications =
        service.findPublications(List.of("report-1", "report-2"));

    assertEquals(1, publications.size());
    ReportPublicationDTO dto = publications.get("report-1");
    assertEquals(PUBLISHED_AT, dto.getPublishedAt());
    assertEquals("admin", dto.getPublishedBy());
    assertEquals("http://localhost/api/v1/published-reports/report-1", dto.getUrl());
    assertEquals(PublishedReport.sha256Of(TURTLE), dto.getSha256());
  }
}
