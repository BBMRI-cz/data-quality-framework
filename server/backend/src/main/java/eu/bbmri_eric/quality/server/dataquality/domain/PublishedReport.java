package eu.bbmri_eric.quality.server.dataquality.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.data.domain.Persistable;

/** Immutable snapshot of a report as it was published. */
@Entity
@Table(name = "published_report")
public class PublishedReport implements Persistable<String> {

  @Id
  @Column(name = "report_id", updatable = false)
  private String reportId;

  @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
  private String turtle;

  @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
  private String html;

  @Column(nullable = false, updatable = false)
  private String sha256;

  @Column(name = "published_at", nullable = false, updatable = false)
  private Instant publishedAt;

  @Column(name = "published_by", nullable = false, updatable = false)
  private String publishedBy;

  /** Default constructor for JPA. */
  protected PublishedReport() {}

  /**
   * Stores the documents of a publication and derives the checksum of the Turtle document.
   *
   * @param stamp the published report, user and moment
   * @param turtle the DQV Turtle document to serve publicly
   * @param html the report summary page to serve publicly
   */
  public PublishedReport(PublicationStamp stamp, String turtle, String html) {
    this.reportId = stamp.reportId();
    this.publishedBy = stamp.publishedBy();
    this.publishedAt = stamp.publishedAt();
    this.turtle = turtle;
    this.html = html;
    this.sha256 = sha256Of(turtle);
  }

  /**
   * Computes the lowercase hex SHA-256 of a publication document.
   *
   * @param document the document content
   * @return the hex-encoded checksum
   */
  public static String sha256Of(String document) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(document.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new RuntimeException("SHA-256 algorithm not found", e);
    }
  }

  @Override
  public String getId() {
    return reportId;
  }

  /** Always new, so that every save inserts a row instead of overwriting one. */
  @Override
  public boolean isNew() {
    return true;
  }

  /** Gets the ID of the published report. */
  public String getReportId() {
    return reportId;
  }

  /** Gets the frozen DQV Turtle document. */
  public String getTurtle() {
    return turtle;
  }

  /** Gets the frozen report summary page. */
  public String getHtml() {
    return html;
  }

  /** Gets the hex-encoded SHA-256 of the Turtle document. */
  public String getSha256() {
    return sha256;
  }

  /** Gets the moment the report was published. */
  public Instant getPublishedAt() {
    return publishedAt;
  }

  /** Gets the username of the publishing user. */
  public String getPublishedBy() {
    return publishedBy;
  }
}
