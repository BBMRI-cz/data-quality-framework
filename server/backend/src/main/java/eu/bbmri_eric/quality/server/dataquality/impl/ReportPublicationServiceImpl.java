package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.common.EntityAlreadyExistsException;
import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import eu.bbmri_eric.quality.server.dataquality.ReportPublicationService;
import eu.bbmri_eric.quality.server.dataquality.domain.PublicationStamp;
import eu.bbmri_eric.quality.server.dataquality.domain.PublishedReport;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Service implementation that freezes a report into an immutable public snapshot. */
@Service
class ReportPublicationServiceImpl implements ReportPublicationService {

  private static final String NOT_PUBLISHED = "Publication not found";

  private final PublishedReportRepository publishedReportRepository;
  private final ReportPublicationRenderer reportPublicationRenderer;
  private final AuthenticationContextService authenticationContextService;

  ReportPublicationServiceImpl(
      PublishedReportRepository publishedReportRepository,
      ReportPublicationRenderer reportPublicationRenderer,
      AuthenticationContextService authenticationContextService) {
    this.publishedReportRepository = publishedReportRepository;
    this.reportPublicationRenderer = reportPublicationRenderer;
    this.authenticationContextService = authenticationContextService;
  }

  @Override
  @Transactional
  public ReportPublicationDTO publish(String reportId) {
    requireNotPublished(reportId);
    PublicationStamp stamp = stamp(reportId);
    String url = publicUrl(reportId);
    if (url == null) {
      throw new RuntimeException(
          "No request context available to publish report %s".formatted(reportId));
    }
    String turtle = reportPublicationRenderer.frozenTurtle(reportId, url, stamp.publishedAt());
    String sha256 = PublishedReport.sha256Of(turtle);
    ReportPublicationDTO dto =
        new ReportPublicationDTO(stamp.publishedAt(), stamp.publishedBy(), url, sha256);
    String html = reportPublicationRenderer.summaryHtml(reportId, dto);
    publishedReportRepository.saveAndFlush(new PublishedReport(stamp, turtle, html));
    return dto;
  }

  @Override
  @Transactional(readOnly = true)
  public ReportPublicationDTO findByReportId(String reportId) {
    return toDto(load(reportId));
  }

  @Override
  @Transactional(readOnly = true)
  public Map<String, ReportPublicationDTO> findPublications(Collection<String> reportIds) {
    Map<String, ReportPublicationDTO> publications = new HashMap<>();
    if (reportIds.isEmpty()) {
      return publications;
    }
    for (PublishedReport report : publishedReportRepository.findAllById(reportIds)) {
      publications.put(report.getReportId(), toDto(report));
    }
    return publications;
  }

  @Override
  @Transactional(readOnly = true)
  public Snapshot findSnapshot(String reportId) {
    PublishedReport report = load(reportId);
    return new Snapshot(report.getTurtle(), report.getHtml(), report.getSha256());
  }

  @Override
  public String publicUrl(String reportId) {
    if (RequestContextHolder.getRequestAttributes() == null) {
      return null;
    }
    return ServletUriComponentsBuilder.fromCurrentContextPath()
        .path("/api/v1/published-reports/{reportId}")
        .buildAndExpand(reportId)
        .toUriString();
  }

  private void requireNotPublished(String reportId) {
    if (publishedReportRepository.existsById(reportId)) {
      throw new EntityAlreadyExistsException("Report %s is already published".formatted(reportId));
    }
  }

  private PublicationStamp stamp(String reportId) {
    Instant publishedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    String publishedBy = authenticationContextService.getCurrentUser().getUsername();
    return new PublicationStamp(reportId, publishedBy, publishedAt);
  }

  private PublishedReport load(String reportId) {
    return publishedReportRepository
        .findById(reportId)
        .orElseThrow(() -> new EntityNotFoundException(NOT_PUBLISHED));
  }

  private ReportPublicationDTO toDto(PublishedReport report) {
    return new ReportPublicationDTO(
        report.getPublishedAt(),
        report.getPublishedBy(),
        publicUrl(report.getReportId()),
        report.getSha256());
  }
}
