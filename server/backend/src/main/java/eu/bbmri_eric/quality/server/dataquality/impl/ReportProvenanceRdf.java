package eu.bbmri_eric.quality.server.dataquality.impl;

import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.NS_FDQF;
import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.NS_OWL;
import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.NS_PROV;
import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.NS_QB;
import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.encodeSegment;
import static eu.bbmri_eric.quality.server.dataquality.impl.ReportDqvServiceImpl.notBlank;

import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.dataquality.domain.ReportPrivacy;
import java.util.List;
import java.util.function.Function;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.springframework.stereotype.Component;

/** Adds generation provenance and privacy parameters of a report to its DQV export. */
@Component
final class ReportProvenanceRdf {

  private static final String AGENT_FRAGMENT = "#agent";
  private static final String GENERATION_LABEL = "Report generation";
  private static final String PRIVACY_MECHANISM_COMMENT =
      "Differential-privacy configuration under which the agent produced a report.";

  private static final List<PrivacyParameter> PRIVACY_PARAMETERS =
      List.of(
          new PrivacyParameter(
              "mechanism",
              "Noise mechanism the agent used for the check results.",
              XSDDatatype.XSDstring,
              ReportPrivacy::getMechanism),
          new PrivacyParameter(
              "epsilon",
              "Configured total privacy budget (epsilon) of the report.",
              XSDDatatype.XSDdouble,
              ReportPrivacy::getEpsilon),
          new PrivacyParameter(
              "delta",
              "Configured delta parameter of the privacy budget.",
              XSDDatatype.XSDdouble,
              ReportPrivacy::getDelta),
          new PrivacyParameter(
              "minThreshold",
              "Noisy counts below this threshold are reported as 0.",
              XSDDatatype.XSDinteger,
              ReportPrivacy::getMinThreshold),
          new PrivacyParameter(
              "checkResultsEpsilon",
              "Share of the total epsilon split among the check results.",
              XSDDatatype.XSDdouble,
              ReportPrivacy::getCheckResultsEpsilon),
          new PrivacyParameter(
              "entityTotalEpsilon",
              "Configured epsilon allocation per entity total, not actual release expenditure.",
              XSDDatatype.XSDdouble,
              ReportPrivacy::getEntityTotalEpsilon),
          new PrivacyParameter(
              "entityTotalMechanism",
              "Noise mechanism the agent used for the entity totals.",
              XSDDatatype.XSDstring,
              ReportPrivacy::getEntityTotalMechanism),
          new PrivacyParameter(
              "resultSensitivity",
              "Sensitivity of each quality check result query.",
              XSDDatatype.XSDinteger,
              ReportPrivacy::getResultSensitivity),
          new PrivacyParameter(
              "patientTotalSensitivity",
              "Sensitivity of the patient total query.",
              XSDDatatype.XSDinteger,
              ReportPrivacy::getPatientTotalSensitivity),
          new PrivacyParameter(
              "sampleTotalSensitivity",
              "Sensitivity of the sample total query.",
              XSDDatatype.XSDinteger,
              ReportPrivacy::getSampleTotalSensitivity));

  /** Adds generation provenance and privacy parameters to the report resource when present. */
  void addProvenance(Resource reportResource, Report report) {
    ReportPrivacy privacy = report.getPrivacy();
    if (!notBlank(report.getAgentVersion()) && privacy == null) {
      return;
    }
    Model model = reportResource.getModel();
    Resource activity = addGenerationActivity(reportResource);
    Resource producingAgent = addProducingAgent(reportResource, report.getAgentVersion());
    activity.addProperty(model.createProperty(NS_PROV, "wasAssociatedWith"), producingAgent);
    if (privacy != null) {
      addQualifiedAssociation(activity, producingAgent, addPrivacyPlan(reportResource, privacy));
    }
  }

  private static Resource addGenerationActivity(Resource reportResource) {
    Model model = reportResource.getModel();
    Resource activity = model.createResource(reportResource.getURI() + "#generation");
    activity.addProperty(RDF.type, model.createResource(NS_PROV + "Activity"));
    activity.addProperty(RDFS.label, model.createLiteral(GENERATION_LABEL, "en"));
    Property wasGeneratedBy = model.createProperty(NS_PROV, "wasGeneratedBy");
    reportResource.addProperty(wasGeneratedBy, activity);
    List<Resource> measurements =
        model
            .listSubjectsWithProperty(model.createProperty(NS_QB, "dataSet"), reportResource)
            .toList();
    for (Resource measurement : measurements) {
      measurement.addProperty(wasGeneratedBy, activity);
    }
    return activity;
  }

  private static Resource addProducingAgent(Resource reportResource, String agentVersion) {
    Model model = reportResource.getModel();
    Resource agent =
        reportResource.getPropertyResourceValue(model.createProperty(NS_PROV, "wasAttributedTo"));
    if (!notBlank(agentVersion)) {
      return agent;
    }
    Resource producingAgent = model.createResource(versionedAgentIri(agent.getURI(), agentVersion));
    producingAgent.addProperty(RDF.type, model.createResource(NS_PROV + "SoftwareAgent"));
    producingAgent.addProperty(model.createProperty(NS_PROV, "specializationOf"), agent);
    producingAgent.addProperty(
        model.createProperty(NS_OWL, "versionInfo"), model.createLiteral(agentVersion));
    return producingAgent;
  }

  private static String versionedAgentIri(String agentIri, String agentVersion) {
    String stem = agentIri.substring(0, agentIri.length() - AGENT_FRAGMENT.length());
    return stem + "/versions/" + encodeSegment(agentVersion) + AGENT_FRAGMENT;
  }

  private static Resource addPrivacyPlan(Resource reportResource, ReportPrivacy privacy) {
    Model model = reportResource.getModel();
    Resource plan = model.createResource(reportResource.getURI() + "#privacy");
    plan.addProperty(RDF.type, model.createResource(NS_PROV + "Plan"));
    Resource mechanismClass = model.createResource(NS_FDQF + "PrivacyMechanism");
    plan.addProperty(RDF.type, mechanismClass);
    declarePrivacyMechanism(model, mechanismClass);
    for (PrivacyParameter parameter : PRIVACY_PARAMETERS) {
      Object value = parameter.getter.apply(privacy);
      if (value == null) {
        continue;
      }
      Property property = model.createProperty(NS_FDQF, parameter.localName);
      plan.addProperty(property, literal(model, parameter, value));
      declarePrivacyProperty(property, parameter);
    }
    return plan;
  }

  private static void addQualifiedAssociation(
      Resource activity, Resource producingAgent, Resource plan) {
    Model model = activity.getModel();
    Resource association = model.createResource();
    association.addProperty(RDF.type, model.createResource(NS_PROV + "Association"));
    association.addProperty(model.createProperty(NS_PROV, "agent"), producingAgent);
    association.addProperty(model.createProperty(NS_PROV, "hadPlan"), plan);
    activity.addProperty(model.createProperty(NS_PROV, "qualifiedAssociation"), association);
  }

  private static void declarePrivacyMechanism(Model model, Resource mechanismClass) {
    mechanismClass.addProperty(RDF.type, model.createResource(NS_OWL + "Class"));
    mechanismClass.addProperty(RDFS.subClassOf, model.createResource(NS_PROV + "Plan"));
    mechanismClass.addProperty(RDFS.comment, model.createLiteral(PRIVACY_MECHANISM_COMMENT, "en"));
  }

  private static void declarePrivacyProperty(Property property, PrivacyParameter parameter) {
    Model model = property.getModel();
    property.addProperty(RDF.type, RDF.Property);
    property.addProperty(RDF.type, model.createResource(NS_OWL + "DatatypeProperty"));
    property.addProperty(RDFS.range, model.createResource(parameter.datatype.getURI()));
    property.addProperty(RDFS.comment, model.createLiteral(parameter.comment, "en"));
  }

  private static RDFNode literal(Model model, PrivacyParameter parameter, Object value) {
    if (parameter.datatype == XSDDatatype.XSDdouble) {
      return model.createTypedLiteral(((Double) value).doubleValue());
    }
    if (parameter.datatype == XSDDatatype.XSDinteger) {
      return model.createTypedLiteral(value.toString(), XSDDatatype.XSDinteger);
    }
    return model.createLiteral((String) value);
  }

  private static final class PrivacyParameter {
    private final String localName;
    private final String comment;
    private final XSDDatatype datatype;
    private final Function<ReportPrivacy, Object> getter;

    private PrivacyParameter(
        String localName,
        String comment,
        XSDDatatype datatype,
        Function<ReportPrivacy, Object> getter) {
      this.localName = localName;
      this.comment = comment;
      this.datatype = datatype;
      this.getter = getter;
    }
  }
}
