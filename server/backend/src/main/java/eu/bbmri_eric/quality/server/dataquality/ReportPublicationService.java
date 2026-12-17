package eu.bbmri_eric.quality.server.dataquality;

import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import java.util.Collection;
import java.util.Map;

/** Service interface for publishing reports as frozen, publicly readable snapshots. */
public interface ReportPublicationService {

  /**
   * Freezes the report's DQV export and summary page as an immutable public snapshot.
   *
   * @param reportId the report ID
   * @return the created publication
   */
  ReportPublicationDTO publish(String reportId);

  /**
   * Finds the publication of a report.
   *
   * @param reportId the report ID
   * @return the publication
   */
  ReportPublicationDTO findByReportId(String reportId);

  /**
   * Finds the publications of several reports.
   *
   * @param reportIds the report IDs
   * @return publications keyed by report ID, present only for published reports
   */
  Map<String, ReportPublicationDTO> findPublications(Collection<String> reportIds);

  /**
   * Finds the frozen documents served at a report's public URL.
   *
   * @param reportId the report ID
   * @return the frozen snapshot
   */
  Snapshot findSnapshot(String reportId);

  /**
   * Builds the public URL serving a report's frozen snapshot.
   *
   * @param reportId the report ID
   * @return the public URL, or {@code null} when no request is active
   */
  String publicUrl(String reportId);

  /** Frozen documents served at a report's public URL. */
  record Snapshot(String turtle, String html, String sha256) {}
}
