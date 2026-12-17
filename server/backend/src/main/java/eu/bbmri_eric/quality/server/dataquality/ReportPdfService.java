package eu.bbmri_eric.quality.server.dataquality;

import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;

/** Service interface for generating PDF report summaries. */
public interface ReportPdfService {

  /**
   * Generates a PDF summary for the given report.
   *
   * @param reportId the report ID
   * @return the generated PDF as a byte array
   */
  byte[] generateReportSummary(String reportId);

  /**
   * Renders the report summary page as standalone HTML.
   *
   * @param reportId the report ID
   * @param publication the publication to advertise on the page, or {@code null} to omit it
   * @return the rendered HTML document
   */
  String renderReportSummaryHtml(String reportId, ReportPublicationDTO publication);
}
