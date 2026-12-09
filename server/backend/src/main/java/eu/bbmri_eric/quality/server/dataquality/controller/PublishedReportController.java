package eu.bbmri_eric.quality.server.dataquality.controller;

import eu.bbmri_eric.quality.server.dataquality.ReportPublicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RDFWriter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller that serves published reports without authentication. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Public Reports", description = "API for reading published data quality reports")
class PublishedReportController {

  private final ReportPublicationService reportPublicationService;

  PublishedReportController(ReportPublicationService reportPublicationService) {
    this.reportPublicationService = reportPublicationService;
  }

  @GetMapping("/published-reports/{reportId}")
  @Operation(
      summary = "Get a published report",
      description =
          "Retrieves the frozen snapshot of a published report as HTML, Turtle, or JSON-LD")
  public ResponseEntity<byte[]> view(
      @PathVariable String reportId,
      @RequestParam(name = "format", required = false) String format,
      @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept,
      @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
    ReportPublicationService.Snapshot snapshot = reportPublicationService.findSnapshot(reportId);
    Representation representation = chooseRepresentation(format, accept);
    if (representation == null) {
      return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
    }
    String etag = etag(snapshot, representation);
    if (isNotModified(ifNoneMatch, etag)) {
      return notModified(snapshot, representation, reportId);
    }
    return ok(snapshot, representation, etag, reportId);
  }

  private ResponseEntity<byte[]> ok(
      ReportPublicationService.Snapshot snapshot,
      Representation representation,
      String etag,
      String reportId) {
    return builder(snapshot, representation, etag, reportId)
        .contentType(representation.contentType)
        .body(body(snapshot, representation));
  }

  private ResponseEntity<byte[]> notModified(
      ReportPublicationService.Snapshot snapshot, Representation representation, String reportId) {
    ResponseEntity.BodyBuilder builder =
        ResponseEntity.status(HttpStatus.NOT_MODIFIED)
            .eTag(etag(snapshot, representation))
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .header(HttpHeaders.VARY, HttpHeaders.ACCEPT);
    return addLinkAlternates(builder, reportPublicationService.publicUrl(reportId)).build();
  }

  private ResponseEntity.BodyBuilder builder(
      ReportPublicationService.Snapshot snapshot,
      Representation representation,
      String etag,
      String reportId) {
    ResponseEntity.BodyBuilder builder =
        ResponseEntity.ok()
            .eTag(etag)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .header(HttpHeaders.VARY, HttpHeaders.ACCEPT);
    return addLinkAlternates(builder, reportPublicationService.publicUrl(reportId));
  }

  private static ResponseEntity.BodyBuilder addLinkAlternates(
      ResponseEntity.BodyBuilder builder, String publicUrl) {
    if (publicUrl == null) {
      return builder;
    }
    for (Representation representation : Representation.values()) {
      builder.header(
          HttpHeaders.LINK,
          "<%s>; rel=\"alternate\"; type=\"%s\""
              .formatted(alternateUrl(publicUrl, representation), representation.mediaType));
    }
    return builder;
  }

  private static String alternateUrl(String publicUrl, Representation representation) {
    return "%s?format=%s".formatted(publicUrl, representation.suffix);
  }

  private static Representation chooseRepresentation(String format, String accept) {
    if (format != null && !format.isBlank()) {
      return fromFormat(format);
    }
    return fromAccept(accept);
  }

  private static Representation fromFormat(String format) {
    return switch (format.toLowerCase(Locale.ROOT)) {
      case "html" -> Representation.HTML;
      case "ttl", "turtle" -> Representation.TURTLE;
      case "jsonld", "json-ld" -> Representation.JSON_LD;
      default -> null;
    };
  }

  private static Representation fromAccept(String accept) {
    if (accept == null || accept.isBlank()) {
      return Representation.TURTLE;
    }
    var accepted = MediaType.parseMediaTypes(accept);
    if (accepted.isEmpty()) {
      return Representation.TURTLE;
    }
    return Arrays.stream(Representation.values())
        .filter(representation -> quality(accepted, representation) >= 0)
        .max(
            Comparator.comparingDouble(
                    (Representation representation) -> quality(accepted, representation))
                .thenComparingInt(representation -> specificity(accepted, representation)))
        .orElse(null);
  }

  private static double quality(Iterable<MediaType> accepted, Representation representation) {
    double quality = -1;
    for (MediaType type : accepted) {
      if (type.includes(representation.mediaType)) {
        quality = Math.max(quality, type.getQualityValue());
      }
    }
    return quality;
  }

  private static int specificity(Iterable<MediaType> accepted, Representation representation) {
    int specificity = -1;
    for (MediaType type : accepted) {
      if (type.includes(representation.mediaType)) {
        specificity = Math.max(specificity, specificity(type));
      }
    }
    return specificity;
  }

  private static int specificity(MediaType type) {
    if (type.isWildcardType()) {
      return 0;
    }
    if (type.isWildcardSubtype()) {
      return 1;
    }
    return 2;
  }

  private static boolean isNotModified(String ifNoneMatch, String etag) {
    if (ifNoneMatch == null) {
      return false;
    }
    if (ifNoneMatch.trim().equals("*")) {
      return true;
    }
    String expected = stripEntityTag(etag);
    return Arrays.stream(ifNoneMatch.split(","))
        .map(PublishedReportController::stripEntityTag)
        .anyMatch(expected::equals);
  }

  private static String stripEntityTag(String value) {
    var entityTag = value.trim();
    if (entityTag.startsWith("W/")) {
      entityTag = entityTag.substring(2).trim();
    }
    if (entityTag.length() > 1 && entityTag.startsWith("\"") && entityTag.endsWith("\"")) {
      entityTag = entityTag.substring(1, entityTag.length() - 1);
    }
    return entityTag;
  }

  private static String etag(
      ReportPublicationService.Snapshot snapshot, Representation representation) {
    return "\"%s-%s\"".formatted(snapshot.sha256(), representation.suffix);
  }

  private static byte[] body(
      ReportPublicationService.Snapshot snapshot, Representation representation) {
    return switch (representation) {
      case HTML -> bytes(snapshot.html());
      case TURTLE -> bytes(snapshot.turtle());
      case JSON_LD -> bytes(jsonLd(snapshot.turtle()));
    };
  }

  private static String jsonLd(String turtle) {
    Model model = ModelFactory.createDefaultModel();
    RDFParser.fromString(turtle, Lang.TURTLE).parse(model);
    return RDFWriter.source(model).lang(Lang.JSONLD).asString();
  }

  private static byte[] bytes(String content) {
    return content.getBytes(StandardCharsets.UTF_8);
  }

  private enum Representation {
    TURTLE("ttl", "text/turtle", "text/turtle;charset=UTF-8"),
    HTML("html", "text/html", "text/html;charset=UTF-8"),
    JSON_LD("jsonld", "application/ld+json", "application/ld+json;charset=UTF-8");

    private final String suffix;
    private final MediaType mediaType;
    private final MediaType contentType;

    Representation(String suffix, String mediaType, String contentType) {
      this.suffix = suffix;
      this.mediaType = MediaType.parseMediaType(mediaType);
      this.contentType = MediaType.parseMediaType(contentType);
    }
  }
}
