package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.PublishedReport;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.QueryType;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.util.IntegrationTest;
import java.io.StringReader;
import java.util.List;
import java.util.UUID;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@Transactional
class ReportPublicationControllerTest {

  private static final String API_V1_REPORTS_ID = "/api/v1/reports/{id}";
  private static final String API_V1_REPORTS_ID_PUBLICATION = "/api/v1/reports/{id}/publication";
  private static final String API_V1_PUBLISHED_REPORTS_ID = "/api/v1/published-reports/{reportId}";
  private static final String API_V1_AGENTS_ID = "/api/v1/agents/{agentId}";
  private static final String PUBLIC_URL_PREFIX = "http://localhost/api/v1/published-reports/";
  private static final String REPORT_IRI_PREFIX = "http://localhost/api/v1/reports/";
  private static final String TEXT_TURTLE = "text/turtle";
  private static final String NS_DCAT = "http://www.w3.org/ns/dcat#";
  private static final String CHECK_HASH = "abc123";

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private ReportRepository reportRepository;
  @Autowired private AgentRepository agentRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;
  @Autowired private PublishedReportRepository publishedReportRepository;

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
  void publish_shouldReturnCreatedWithLocationAndPublicationBody() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isCreated())
        .andExpect(header().string(HttpHeaders.LOCATION, PUBLIC_URL_PREFIX + report.getId()))
        .andExpect(jsonPath("$.publishedAt").exists())
        .andExpect(jsonPath("$.publishedBy").value("admin"))
        .andExpect(jsonPath("$.url").value(PUBLIC_URL_PREFIX + report.getId()))
        .andExpect(jsonPath("$.sha256").value(Matchers.matchesRegex("[0-9a-f]{64}")))
        .andExpect(
            jsonPath("$._links.self.href")
                .value("http://localhost/api/v1/reports/" + report.getId() + "/publication"))
        .andExpect(jsonPath("$._links.report.href").value(REPORT_IRI_PREFIX + report.getId()));
  }

  @Test
  @WithUserDetails("admin")
  void publish_shouldReturnConflictWhenAlreadyPublished() throws Exception {
    Report report = seedReportWithResult();
    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isCreated());

    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isConflict());
  }

  @Test
  @WithUserDetails("admin")
  void publish_shouldReturnNotFoundForUnknownReport() throws Exception {
    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, UUID.randomUUID().toString()))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void publish_shouldReturnForbiddenForHumanUser() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isForbidden());
  }

  @Test
  void publish_shouldRequireAuthentication() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithUserDetails("admin")
  void publicationEndpoints_shouldRejectUpdateAndDelete() throws Exception {
    Report report = seedReportWithResult();
    mockMvc
        .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isCreated());

    mockMvc
        .perform(put(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isMethodNotAllowed());
    mockMvc
        .perform(patch(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isMethodNotAllowed());
    mockMvc
        .perform(delete(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isMethodNotAllowed());
  }

  @Test
  @WithUserDetails("admin")
  void getPublication_shouldReturnPublicationWhenPublished() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);

    mockMvc
        .perform(get(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sha256").value(sha256))
        .andExpect(jsonPath("$.publishedBy").value("admin"))
        .andExpect(jsonPath("$.url").value(PUBLIC_URL_PREFIX + report.getId()))
        .andExpect(jsonPath("$._links.self.href").exists())
        .andExpect(jsonPath("$._links.report.href").exists());
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void getPublication_shouldReturnNotFoundWhenNotPublished() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(get(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithUserDetails("admin")
  void getReport_shouldContainPublicationBlockAfterPublish() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);

    mockMvc
        .perform(get(API_V1_REPORTS_ID, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.publication.sha256").value(sha256))
        .andExpect(jsonPath("$.publication.publishedBy").value("admin"))
        .andExpect(jsonPath("$.publication.url").value(PUBLIC_URL_PREFIX + report.getId()));
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void getReport_shouldOmitPublicationWhenNotPublished() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.publication").doesNotExist());
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldNegotiateHtmlTurtleAndJsonLdViaAccept() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);
    String storedTurtle = storedTurtle(report.getId());

    MvcResult html =
        mockMvc
            .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("text/html"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/html;charset=UTF-8"))
            .andReturn();
    String htmlBody = html.getResponse().getContentAsString();
    assertTrue(htmlBody.contains(sha256), "HTML page must show the sha256");
    assertFalse(htmlBody.contains("<script"), "HTML page must not contain scripts");
    assertTrue(htmlBody.contains("rel=\"alternate\""), "HTML page must link alternate formats");

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept(TEXT_TURTLE))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"))
        .andExpect(result -> assertEquals(storedTurtle, result.getResponse().getContentAsString()));

    MvcResult jsonLd =
        mockMvc
            .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("application/ld+json"))
            .andExpect(status().isOk())
            .andExpect(
                header().string(HttpHeaders.CONTENT_TYPE, "application/ld+json;charset=UTF-8"))
            .andReturn();
    assertTrue(
        parse(jsonLd.getResponse().getContentAsString(), Lang.JSONLD)
            .isIsomorphicWith(parse(storedTurtle, Lang.TURTLE)),
        "JSON-LD must be isomorphic to the stored Turtle");
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldContainLandingPagePointingToPublicUrl() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    String turtle = fetchBody(report.getId(), TEXT_TURTLE, null);
    Model model = parse(turtle, Lang.TURTLE);
    assertTrue(
        model.contains(
            model.getResource(REPORT_IRI_PREFIX + report.getId()),
            model.createProperty(NS_DCAT, "landingPage"),
            model.getResource(PUBLIC_URL_PREFIX + report.getId())),
        "Frozen Turtle must link the report to its public URL");
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldServeFormatsViaFormatParamAndOverrideAccept() throws Exception {
    Report report = seedReportWithResult();
    String storedTurtle = storedTurtleOrPublish(report);

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "ttl"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"))
        .andExpect(result -> assertEquals(storedTurtle, result.getResponse().getContentAsString()));
    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "html"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/html;charset=UTF-8"));
    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "jsonld"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/ld+json;charset=UTF-8"));
    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .param("format", "ttl")
                .accept("text/html"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldReturnStoredTurtleForMissingAndWildcardAccept() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);
    String storedTurtle = storedTurtle(report.getId());

    for (String accept : new String[] {null, "*/*"}) {
      MvcResult result =
          mockMvc
              .perform(
                  accept == null
                      ? get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                      : get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept(accept))
              .andExpect(status().isOk())
              .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"))
              .andReturn();
      String body = result.getResponse().getContentAsString();
      assertEquals(storedTurtle, body, "Turtle must be served byte for byte");
      assertEquals(
          sha256,
          PublishedReport.sha256Of(body),
          "sha256 of the served Turtle must match the publication");
    }
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldReturnNotAcceptableForUnsupportedTypes() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("image/png"))
        .andExpect(status().isNotAcceptable());
    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "xml"))
        .andExpect(status().isNotAcceptable());
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldReturnNotModifiedForMatchingIfNoneMatch() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    MvcResult first =
        mockMvc
            .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept(TEXT_TURTLE))
            .andExpect(status().isOk())
            .andReturn();
    String etag = first.getResponse().getHeader(HttpHeaders.ETAG);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept(TEXT_TURTLE)
                .header(HttpHeaders.IF_NONE_MATCH, etag))
        .andExpect(status().isNotModified())
        .andExpect(header().string(HttpHeaders.ETAG, etag));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldSendCachingAndAlternateLinkHeaders() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);

    MvcResult result =
        mockMvc
            .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept(TEXT_TURTLE))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ETAG, "\"" + sha256 + "-ttl\""))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("public")))
            .andExpect(
                header().string(HttpHeaders.CACHE_CONTROL, containsString("max-age=31536000")))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")))
            .andReturn();

    assertTrue(
        result.getResponse().getHeaders(HttpHeaders.VARY).contains(HttpHeaders.ACCEPT),
        "Vary must advertise Accept");

    List<String> links = result.getResponse().getHeaders(HttpHeaders.LINK);
    assertTrue(
        links.stream()
            .anyMatch(
                link ->
                    link.contains(PUBLIC_URL_PREFIX + report.getId() + "?format=ttl>")
                        && link.contains("rel=\"alternate\"")
                        && link.contains("text/turtle")),
        "Link header must advertise the Turtle alternate: " + links);
    assertTrue(
        links.stream()
            .anyMatch(link -> link.contains("?format=html>") && link.contains("rel=\"alternate\"")),
        "Link header must advertise the HTML alternate: " + links);
    assertTrue(
        links.stream()
            .anyMatch(
                link -> link.contains("?format=jsonld>") && link.contains("application/ld+json")),
        "Link header must advertise the JSON-LD alternate: " + links);
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldUseFormatSpecificETags() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "html"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.ETAG, "\"" + sha256 + "-html\""));
    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", "jsonld"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.ETAG, "\"" + sha256 + "-jsonld\""));
  }

  @Test
  void publicView_shouldReturnNotFoundForUnknownReport() throws Exception {
    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, UUID.randomUUID().toString()))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void publicView_shouldReturnNotFoundForUnpublishedReport() throws Exception {
    Report report = seedReportWithResult();

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldNotChangeAfterSourceDataChanges() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);
    String turtleBefore = fetchBody(report.getId(), TEXT_TURTLE, null);
    String htmlBefore = fetchBody(report.getId(), "text/html", null);

    QualityCheck check = qualityCheckRepository.findByVersions_Hash(CHECK_HASH).orElseThrow();
    check.setName("Renamed check");
    qualityCheckRepository.saveAndFlush(check);
    testAgent.setVersion("9.9.9");
    agentRepository.saveAndFlush(testAgent);
    report.setTotalPatients(999999);
    reportRepository.saveAndFlush(report);

    assertEquals(turtleBefore, fetchBody(report.getId(), TEXT_TURTLE, null));
    assertEquals(htmlBefore, fetchBody(report.getId(), "text/html", null));
    assertEquals(sha256, storedSha256(report.getId()));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldStillServeSnapshotAfterAgentDeletion() throws Exception {
    Report report = seedReportWithResult();
    String turtle = fetchBodyAfterPublish(report);

    mockMvc.perform(delete(API_V1_AGENTS_ID, testAgent.getId())).andExpect(status().isNoContent());

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept(TEXT_TURTLE))
        .andExpect(status().isOk())
        .andExpect(result -> assertEquals(turtle, result.getResponse().getContentAsString()));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldFallBackToAcceptWhenFormatParamIsBlank() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .param("format", "")
                .accept("text/html"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/html;charset=UTF-8"));

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).param("format", " "))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldPreferTurtleForWildcardSubtypeAccept() throws Exception {
    Report report = seedReportWithResult();
    String storedTurtle = storedTurtleOrPublish(report);

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("text/*"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"))
        .andExpect(result -> assertEquals(storedTurtle, result.getResponse().getContentAsString()));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldRespectQualityValuesInAcceptHeader() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept("application/*;q=0.5, text/turtle;q=0.9"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/turtle;charset=UTF-8"));

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept("application/ld+json;q=1.0, text/turtle;q=0.2"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/ld+json;charset=UTF-8"));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldTakeQualityFromTheMostSpecificMatchingMediaRange() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("text/turtle;q=0, */*"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(HttpHeaders.CONTENT_TYPE, Matchers.not(Matchers.startsWith(TEXT_TURTLE))));

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("text/turtle;q=0"))
        .andExpect(status().isNotAcceptable());

    mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, report.getId()).accept("text/*;q=0.1, text/html"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/html;charset=UTF-8"));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldReturnNotAcceptableForAcceptWithOnlyZeroQualityEntries() throws Exception {
    Report report = seedReportWithResult();
    storedTurtleOrPublish(report);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept("text/html;q=0, text/turtle;q=0"))
        .andExpect(status().isNotAcceptable());
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldReturnNotModifiedForAsteriskIfNoneMatch() throws Exception {
    Report report = seedReportWithResult();
    String sha256 = publishAndGetSha256(report);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept(TEXT_TURTLE)
                .header(HttpHeaders.IF_NONE_MATCH, "*"))
        .andExpect(status().isNotModified())
        .andExpect(header().string(HttpHeaders.ETAG, "\"" + sha256 + "-ttl\""));
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldMatchWeakValidatorsInIfNoneMatch() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);
    String etag = fetchEtag(report.getId(), TEXT_TURTLE);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept(TEXT_TURTLE)
                .header(HttpHeaders.IF_NONE_MATCH, "W/" + etag))
        .andExpect(status().isNotModified());

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept(TEXT_TURTLE)
                .header(HttpHeaders.IF_NONE_MATCH, "W/\"not-the-right-tag\""))
        .andExpect(status().isOk());
  }

  @Test
  @WithUserDetails("admin")
  void publicView_shouldMatchAnyValidatorInIfNoneMatchList() throws Exception {
    Report report = seedReportWithResult();
    publishAndGetSha256(report);
    String etag = fetchEtag(report.getId(), TEXT_TURTLE);

    mockMvc
        .perform(
            get(API_V1_PUBLISHED_REPORTS_ID, report.getId())
                .accept(TEXT_TURTLE)
                .header(
                    HttpHeaders.IF_NONE_MATCH, "\"00000000000000000000000000000000-ttl\", " + etag))
        .andExpect(status().isNotModified());
  }

  private Report seedReportWithResult() {
    QualityCheck check =
        new QualityCheck("Missing birth date", "Share missing birth date.", 2.0, 10.0);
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

  private String publishAndGetSha256(Report report) throws Exception {
    String response =
        mockMvc
            .perform(post(API_V1_REPORTS_ID_PUBLICATION, report.getId()))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(response).get("sha256").asText();
  }

  private String storedSha256(String reportId) {
    return publishedReportRepository.findById(reportId).orElseThrow().getSha256();
  }

  private String storedTurtle(String reportId) {
    return publishedReportRepository.findById(reportId).orElseThrow().getTurtle();
  }

  private String storedTurtleOrPublish(Report report) throws Exception {
    publishAndGetSha256(report);
    return storedTurtle(report.getId());
  }

  private String fetchBodyAfterPublish(Report report) throws Exception {
    publishAndGetSha256(report);
    return fetchBody(report.getId(), TEXT_TURTLE, null);
  }

  private String fetchBody(String reportId, String accept, String format) throws Exception {
    var request = get(API_V1_PUBLISHED_REPORTS_ID, reportId).accept(accept);
    if (format != null) {
      request = request.param("format", format);
    }
    return mockMvc
        .perform(request)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private String fetchEtag(String reportId, String accept) throws Exception {
    return mockMvc
        .perform(get(API_V1_PUBLISHED_REPORTS_ID, reportId).accept(accept))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getHeader(HttpHeaders.ETAG);
  }

  private static Model parse(String content, Lang lang) {
    Model model = ModelFactory.createDefaultModel();
    RDFDataMgr.read(model, new StringReader(content), "http://localhost/api/v1/", lang);
    return model;
  }
}
