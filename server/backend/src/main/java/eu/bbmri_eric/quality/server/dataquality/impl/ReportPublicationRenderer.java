package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.dataquality.ReportDqvService;
import eu.bbmri_eric.quality.server.dataquality.ReportPdfService;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import java.time.Instant;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.ResIterator;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.vocabulary.RDF;
import org.springframework.stereotype.Component;

/** Renders the immutable DQV and HTML documents of a public report publication. */
@Component
final class ReportPublicationRenderer {

  private static final String NS_DQV = "http://www.w3.org/ns/dqv#";
  private static final String NS_DCAT = "http://www.w3.org/ns/dcat#";
  private static final String NS_DCTERMS = "http://purl.org/dc/terms/";

  private final ReportDqvService reportDqvService;
  private final ReportPdfService reportPdfService;

  ReportPublicationRenderer(ReportDqvService reportDqvService, ReportPdfService reportPdfService) {
    this.reportDqvService = reportDqvService;
    this.reportPdfService = reportPdfService;
  }

  String frozenTurtle(String reportId, String publicUrl, Instant publishedAt) {
    Model model = ModelFactory.createDefaultModel();
    RDFParser.fromString(reportDqvService.exportDqv(reportId), Lang.TURTLE).parse(model);
    Resource dataset = findDatasetSubject(model);
    dataset.addProperty(
        model.createProperty(NS_DCAT, "landingPage"), model.createResource(publicUrl));
    dataset.addProperty(
        model.createProperty(NS_DCTERMS, "issued"),
        model.createTypedLiteral(publishedAt.toString(), XSDDatatype.XSDdateTime));
    return RDFWriter.source(model).lang(Lang.TURTLE).asString();
  }

  String summaryHtml(String reportId, ReportPublicationDTO publication) {
    return reportPdfService.renderReportSummaryHtml(reportId, publication);
  }

  private Resource findDatasetSubject(Model model) {
    Resource type = model.createResource(NS_DQV + "QualityMeasurementDataset");
    ResIterator subjects = model.listSubjectsWithProperty(RDF.type, type);
    try {
      if (subjects.hasNext()) {
        return subjects.nextResource();
      }
    } finally {
      subjects.close();
    }
    throw new RuntimeException("Report export has no DQV dataset subject");
  }
}
