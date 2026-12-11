package eu.bbmri_eric.quality.server.dataquality.controller;

import eu.bbmri_eric.quality.server.dataquality.ReportPublicationService;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for creating and reading report publications. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Reports", description = "API for publishing data quality reports")
class ReportPublicationController {

  private final ReportPublicationService reportPublicationService;
  private final ReportLinkBuilder linkBuilder;

  ReportPublicationController(
      ReportPublicationService reportPublicationService, ReportLinkBuilder linkBuilder) {
    this.reportPublicationService = reportPublicationService;
    this.linkBuilder = linkBuilder;
  }

  @PostMapping("/reports/{id}/publication")
  @Operation(
      summary = "Publish a report",
      description = "Freezes the report's DQV export and summary page as a public snapshot")
  public ResponseEntity<EntityModel<ReportPublicationDTO>> publish(@PathVariable String id) {
    ReportPublicationDTO publication = reportPublicationService.publish(id);
    EntityModel<ReportPublicationDTO> publicationModel =
        linkBuilder.toPublicationModel(id, publication);
    return ResponseEntity.status(HttpStatus.CREATED)
        .location(URI.create(publication.getUrl()))
        .body(publicationModel);
  }

  @GetMapping("/reports/{id}/publication")
  @Operation(
      summary = "Get report publication",
      description = "Retrieves metadata about the public publication of a report")
  public ResponseEntity<EntityModel<ReportPublicationDTO>> publication(@PathVariable String id) {
    ReportPublicationDTO publication = reportPublicationService.findByReportId(id);
    return ResponseEntity.ok(linkBuilder.toPublicationModel(id, publication));
  }
}
