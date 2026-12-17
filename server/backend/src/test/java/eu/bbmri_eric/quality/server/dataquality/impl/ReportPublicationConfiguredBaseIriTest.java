package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.QueryType;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.util.IntegrationTest;
import java.io.StringReader;
import java.util.UUID;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/** Verifies that the configured DQV base IRI drives the public publication URL. */
@IntegrationTest
@TestPropertySource(properties = "app.dqv.base-iri=https://dq.example.org/fdqf")
@Transactional
class ReportPublicationConfiguredBaseIriTest {

  private static final String BASE = "https://dq.example.org/fdqf/";
  private static final String REPORTS = BASE + "reports/";
  private static final String PUBLIC_URL_PREFIX = BASE + "published-reports/";
  private static final String NS_DCAT = "http://www.w3.org/ns/dcat#";
  private static final String CHECK_HASH = "configured-base-abc123";

  @Autowired private MockMvc mockMvc;
  @Autowired private AgentRepository agentRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;

  private Agent testAgent;

  @BeforeEach
  void setUp() {
    agentRepository.deleteAll();
    testAgent = agentRepository.save(new Agent(UUID.randomUUID().toString()));
    testAgent.setName("Brno Site");
    testAgent.setVersion("1.4.2");
  }

  @Test
  @WithUserDetails("admin")
  void publish_shouldUseConfiguredBaseIriForUrlLocationAndLandingPage() throws Exception {
    Report report = seedReportWithResult();
    String publicUrl = PUBLIC_URL_PREFIX + report.getId();

    mockMvc
        .perform(post("/api/v1/reports/{id}/publication", report.getId()))
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.LOCATION, publicUrl))
        .andExpect(jsonPath("$.url").value(publicUrl));

    MvcResult turtle =
        mockMvc
            .perform(
                get("/api/v1/published-reports/{reportId}", report.getId()).accept("text/turtle"))
            .andExpect(status().isOk())
            .andReturn();
    Model model = parse(turtle.getResponse().getContentAsString(), Lang.TURTLE);
    assertTrue(
        model.contains(
            model.getResource(REPORTS + report.getId()),
            model.createProperty(NS_DCAT, "landingPage"),
            model.getResource(publicUrl)),
        "Frozen Turtle landingPage must use the configured base IRI");
  }

  private Report seedReportWithResult() {
    QualityCheck check = new QualityCheck("Missing birth date", "Share missing.", 2.0, 10.0);
    QualityCheckVersion version =
        new QualityCheckVersion(check, 1, "SELECT 1", CHECK_HASH, QueryType.CQL);
    check.addVersion(version);
    qualityCheckRepository.save(check);

    Report report = new Report();
    report.setTotalPatients(150);
    report.addQualityCheckResult(version, 0.05);
    testAgent.addReport(report);
    agentRepository.saveAndFlush(testAgent);
    return report;
  }

  private static Model parse(String content, Lang lang) {
    Model model = ModelFactory.createDefaultModel();
    RDFDataMgr.read(model, new StringReader(content), BASE, lang);
    return model;
  }
}
