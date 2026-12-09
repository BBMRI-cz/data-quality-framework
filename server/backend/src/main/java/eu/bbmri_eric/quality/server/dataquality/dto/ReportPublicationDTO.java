package eu.bbmri_eric.quality.server.dataquality.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.springframework.hateoas.server.core.Relation;

/** Response DTO describing the public publication of a report. */
@Schema(description = "Public publication of a report")
@Relation(itemRelation = "publication", collectionRelation = "publications")
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportPublicationDTO {

  @Schema(description = "Timestamp when the report was published", example = "2025-10-12T13:30:00Z")
  private Instant publishedAt;

  @Schema(description = "Username of the user who published the report", example = "admin")
  private String publishedBy;

  @Schema(
      description = "Public URL serving the frozen snapshot without authentication",
      example =
          "http://localhost:8082/api/v1/published-reports/550e8400-e29b-41d4-a716-446655440000")
  private String url;

  @Schema(
      description = "Lowercase hex SHA-256 of the published Turtle document",
      example = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08")
  private String sha256;

  public ReportPublicationDTO() {}

  public ReportPublicationDTO(Instant publishedAt, String publishedBy, String url, String sha256) {
    this.publishedAt = publishedAt;
    this.publishedBy = publishedBy;
    this.url = url;
    this.sha256 = sha256;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public void setPublishedAt(Instant publishedAt) {
    this.publishedAt = publishedAt;
  }

  public String getPublishedBy() {
    return publishedBy;
  }

  public void setPublishedBy(String publishedBy) {
    this.publishedBy = publishedBy;
  }

  public String getUrl() {
    return url;
  }

  public void setUrl(String url) {
    this.url = url;
  }

  public String getSha256() {
    return sha256;
  }

  public void setSha256(String sha256) {
    this.sha256 = sha256;
  }
}
