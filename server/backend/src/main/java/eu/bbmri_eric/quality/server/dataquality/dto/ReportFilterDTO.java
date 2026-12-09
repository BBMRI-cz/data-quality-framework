package eu.bbmri_eric.quality.server.dataquality.dto;

import eu.bbmri_eric.quality.server.common.dto.FilterDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Objects;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Filter DTO for querying reports.
 *
 * <p>Extends the common {@link FilterDTO} with report-specific filters: an upper bound on the
 * report timestamp, which allows paging through reports older than a given one.
 */
@Schema(description = "Filter parameters for listing reports")
public class ReportFilterDTO extends FilterDTO {

  @Schema(
      description = "Only include reports created strictly before this instant (ISO-8601)",
      example = "2026-12-09T00:00:00Z")
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private Instant before;

  /** Default constructor. */
  public ReportFilterDTO() {}

  /**
   * Constructs a filter with pagination/sorting parameters only.
   *
   * @param page the page number (zero-based)
   * @param size the page size
   * @param sort the sort property
   * @param order the sort order
   */
  public ReportFilterDTO(int page, int size, String sort, SortOrder order) {
    super(page, size, sort, order);
  }

  public Instant getBefore() {
    return before;
  }

  public void setBefore(Instant before) {
    this.before = before;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    if (!super.equals(o)) return false;
    ReportFilterDTO that = (ReportFilterDTO) o;
    return Objects.equals(before, that.before);
  }

  @Override
  public int hashCode() {
    return Objects.hash(super.hashCode(), before);
  }

  @Override
  public String toString() {
    return "ReportFilterDTO{" + "before=" + before + "} " + super.toString();
  }
}
