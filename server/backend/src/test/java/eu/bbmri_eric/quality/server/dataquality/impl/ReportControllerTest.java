package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportCreateRequest;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.domain.User;
import eu.bbmri_eric.quality.server.user.impl.UserRepository;
import eu.bbmri_eric.quality.server.util.IntegrationTest;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@Transactional
class ReportControllerTest {

  public static final String API_V1_AGENTS_REPORTS = "/api/v1/agents/{agentId}/reports";
  public static final String API_V1_REPORTS_ID = "/api/v1/reports/{id}";
  public static final String API_V1_REPORTS = "/api/v1/reports";
  public static final String API_V1_REPORTS_ID_SUMMARY = "/api/v1/reports/{id}/summary";

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private ReportRepository reportRepository;
  @Autowired private AgentRepository agentRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;
  @Autowired private UserRepository userRepository;

  private String testAgentId;
  private Agent testAgent;

  @BeforeEach
  void setUp() {
    agentRepository.deleteAll();
    testAgentId = UUID.randomUUID().toString();
    Agent agent = new Agent(testAgentId);
    testAgent = agentRepository.save(agent);
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldCreateReportAndReturnHateoasResponse() throws Exception {
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.agentId").value(testAgentId))
        .andExpect(jsonPath("$.id").exists())
        .andExpect(jsonPath("$.timestamp").exists())
        .andExpect(jsonPath("$._links.self.href").exists())
        .andExpect(jsonPath("$._links.reports.href").value("http://localhost/api/v1"));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldCreateReportWithResults() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(new QualityCheckResultDTO("hash1", 0.95), new QualityCheckResultDTO("hash2", 0.87));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.agentId").value(testAgentId))
        .andExpect(jsonPath("$.id").exists());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void create_shouldReturnBadRequestForNullResults() throws Exception {
    assertThrows(NullPointerException.class, () -> new ReportCreateRequest(null));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void create_shouldReturnBadRequestForEmptyResults() throws Exception {
    ReportCreateRequest createRequest = new ReportCreateRequest(Collections.emptyList());

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void findById_shouldReturnReportWithHateoasLinksWhenExists() throws Exception {
    Report report = new Report();
    testAgent.addReport(report);
    agentRepository.saveAndFlush(testAgent);
    mockMvc
        .perform(get(API_V1_REPORTS_ID, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(report.getId()))
        .andExpect(jsonPath("$.agentId").value(testAgentId))
        .andExpect(jsonPath("$.timestamp").exists())
        .andExpect(
            jsonPath("$._links.self.href")
                .value("http://localhost/api/v1/reports/" + report.getId()))
        .andExpect(jsonPath("$._links.reports.href").value("http://localhost/api/v1"));
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void findById_shouldReturnNotFoundWhenReportDoesNotExist() throws Exception {
    String nonExistentReportId = UUID.randomUUID().toString();

    mockMvc.perform(get(API_V1_REPORTS_ID, nonExistentReportId)).andExpect(status().isNotFound());
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldReturnEmptyListWithHateoasLinksWhenNoReports() throws Exception {
    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded").doesNotExist())
        .andExpect(jsonPath("$.page.totalElements").value(0))
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/agents/"
                        + testAgentId
                        + "/reports?page=0&size=20&sort=timestamp&order=DESC"));
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldReturnAllReportsForAgentWithHateoasLinks() throws Exception {
    Report report1 = new Report();
    Report report2 = new Report();
    testAgent.addReport(report1);
    testAgent.addReport(report2);
    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports").isArray())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[?(@.id == '" + report1.getId() + "')]").exists())
        .andExpect(jsonPath("$._embedded.reports[?(@.id == '" + report2.getId() + "')]").exists())
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/agents/"
                        + testAgentId
                        + "/reports?page=0&size=20&sort=timestamp&order=DESC"))
        .andExpect(jsonPath("$._embedded.reports[0]._links.self.href").exists())
        .andExpect(jsonPath("$._embedded.reports[1]._links.self.href").exists());
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldNotReturnReportsFromOtherAgents() throws Exception {
    String otherAgentId = UUID.randomUUID().toString();
    Agent otherAgent = new Agent(otherAgentId);
    otherAgent.addReport(new Report());
    Agent testAgent = agentRepository.findById(testAgentId).get();
    testAgent.addReport(new Report());
    agentRepository.save(testAgent);
    String reportId = testAgent.getReports().getFirst().getId();
    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1))
        .andExpect(jsonPath("$._embedded.reports[0].id").value(reportId))
        .andExpect(jsonPath("$._embedded.reports[0].agentId").value(testAgentId));
  }

  @Test
  @WithUserDetails("admin")
  void endToEndFlow_createAndRetrieveReport() throws Exception {
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(reportId))
        .andExpect(jsonPath("$.agentId").value(testAgentId));

    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports[?(@.id == '" + reportId + "')]").exists());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldGenerateUniqueIdsForMultipleReports() throws Exception {
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    String response1 =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String response2 =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId1 = objectMapper.readTree(response1).get("id").asText();
    String reportId2 = objectMapper.readTree(response2).get("id").asText();

    assertNotEquals(reportId1, reportId2);
  }

  @Test
  void create_shouldRequireAuthentication() throws Exception {
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void findById_shouldRequireAuthentication() throws Exception {
    Report report = new Report();
    reportRepository.save(report);
    mockMvc.perform(get(API_V1_REPORTS_ID, report.getId())).andExpect(status().isUnauthorized());
  }

  @Test
  void findByAgentId_shouldRequireAuthentication() throws Exception {
    mockMvc.perform(get(API_V1_AGENTS_REPORTS, testAgentId)).andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "USER")
  void findAll_shouldReturnForbiddenForUserWithoutHumanUserOrAdminRole() throws Exception {
    mockMvc.perform(get(API_V1_REPORTS)).andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void findAll_shouldAllowHumanUserRole() throws Exception {
    seedReportsWithTotals(10, 20);
    mockMvc
        .perform(get(API_V1_REPORTS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2));
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void findByAgentId_shouldAllowHumanUserRole() throws Exception {
    testAgent.addReport(new Report());
    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1));
  }

  @Test
  void create_shouldReturnForbiddenForHumanUser() throws Exception {
    User viewer = new User("viewer", "subject-viewer");
    viewer.addRole(UserRole.HUMAN_USER);
    userRepository.save(viewer);
    ReportCreateRequest createRequest =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash1", 0.95)));
    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .with(user("viewer").roles("HUMAN_USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isForbidden());
    assertTrue(reportRepository.findAll().isEmpty());
  }

  @Test
  @WithMockUser(roles = "USER")
  void findById_shouldReturnForbiddenForUserWithoutHumanUserOrAdminRole() throws Exception {
    Report report = new Report();
    reportRepository.save(report);
    mockMvc.perform(get(API_V1_REPORTS_ID, report.getId())).andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "USER")
  void findByAgentId_shouldReturnForbiddenForUserWithoutHumanUserOrAdminRole() throws Exception {
    mockMvc.perform(get(API_V1_AGENTS_REPORTS, testAgentId)).andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void findById_shouldAllowAdminRole() throws Exception {
    Report report = new Report();
    reportRepository.save(report);
    mockMvc
        .perform(get(API_V1_REPORTS_ID, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(report.getId()));
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldAllowAdminRole() throws Exception {
    testAgent.addReport(new Report());
    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1));
  }

  @Test
  @Disabled
  @WithMockUser(roles = "USER")
  void create_shouldReturnForbiddenForNonAdminUserNotLinkedToAgent() throws Exception {
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);
    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isForbidden());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldCreateQualityCheckIfNotExists() throws Exception {
    String newHash = "new-quality-check-hash";
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO(newHash, 0.85));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated());

    assertTrue(qualityCheckRepository.findByVersions_Hash(newHash).isPresent());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldReuseExistingQualityCheck() throws Exception {
    QualityCheck existingCheck = new QualityCheck("Test Check", "Test Description");
    existingCheck.addVersion(new QualityCheckVersion(existingCheck, 1, "", "existing-hash"));
    qualityCheckRepository.save(existingCheck);

    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("existing-hash", 0.92));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated());

    assertEquals(1, qualityCheckRepository.count());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldPersistMultipleResultsCorrectly() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(
            new QualityCheckResultDTO("check1", 0.95),
            new QualityCheckResultDTO("check2", 0.87),
            new QualityCheckResultDTO("check3", 0.78));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    Report savedReport = reportRepository.findById(reportId).orElseThrow();
    assertEquals(3, savedReport.getQualityCheckResults().size());
  }

  @Test
  @WithUserDetails("admin")
  void findById_shouldReturnReportWithResults() throws Exception {
    QualityCheck check1 = new QualityCheck("Check 1", "Description 1");
    QualityCheck check2 = new QualityCheck("Check 2", "Description 2");
    QualityCheckVersion version1 = new QualityCheckVersion(check1, 1, "", "check1");
    QualityCheckVersion version2 = new QualityCheckVersion(check2, 1, "", "check2");
    check1.addVersion(version1);
    check2.addVersion(version2);
    qualityCheckRepository.save(check1);
    qualityCheckRepository.save(check2);

    Report report = new Report();
    report.addQualityCheckResult(version1, 0.95);
    report.addQualityCheckResult(version2, 0.87);
    reportRepository.save(report);

    mockMvc
        .perform(get(API_V1_REPORTS_ID, report.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(report.getId()))
        .andExpect(jsonPath("$.results").isArray())
        .andExpect(jsonPath("$.results.length()").value(2))
        .andExpect(jsonPath("$.results[?(@.hash == 'check1')].result").value(0.95))
        .andExpect(jsonPath("$.results[?(@.hash == 'check2')].result").value(0.87));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldReturnNameWhenProvided() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(
            new QualityCheckResultDTO("check1", "Completeness Check", 0.95),
            new QualityCheckResultDTO("check2", "Consistency Check", 0.87));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.results.length()").value(2))
        .andExpect(jsonPath("$.results[?(@.hash == 'check1')].name").value("Completeness Check"))
        .andExpect(jsonPath("$.results[?(@.hash == 'check1')].result").value(0.95))
        .andExpect(jsonPath("$.results[?(@.hash == 'check2')].name").value("Consistency Check"))
        .andExpect(jsonPath("$.results[?(@.hash == 'check2')].result").value(0.87));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldNotUpdateExistingQualityCheckName() throws Exception {
    // Create a quality check with an initial name
    QualityCheck existingCheck = new QualityCheck("Original Name", "Original Description");
    existingCheck.addVersion(new QualityCheckVersion(existingCheck, 1, "", "existing-check"));
    qualityCheckRepository.save(existingCheck);

    // Attempt to create a report with a different name for the same hash
    List<QualityCheckResultDTO> results =
        List.of(new QualityCheckResultDTO("existing-check", "Updated Name", 0.85));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.results[0].hash").value("existing-check"))
        .andExpect(jsonPath("$.results[0].name").value("Original Name"))
        .andExpect(jsonPath("$.results[0].result").value(0.85));

    // Verify the quality check name was not updated in the database
    QualityCheck savedCheck =
        qualityCheckRepository.findByVersions_Hash("existing-check").orElseThrow();
    assertEquals("Original Name", savedCheck.getName());
    assertNotEquals("Updated Name", savedCheck.getName());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldIdentifyQualityCheckByVersionHashAndReturnSpecificVersionHash()
      throws Exception {
    QualityCheck check = new QualityCheck("Multi Version Check", "Description");
    check.addVersion(new QualityCheckVersion(check, 1, "SELECT 1", "version-1-hash"));
    qualityCheckRepository.save(check);
    check.addVersion(new QualityCheckVersion(check, 2, "SELECT 2", "version-2-hash"));
    qualityCheckRepository.save(check);

    List<QualityCheckResultDTO> results =
        List.of(
            new QualityCheckResultDTO("version-1-hash", 0.5),
            new QualityCheckResultDTO("version-2-hash", 0.7));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.results.length()").value(2))
        .andExpect(
            jsonPath("$.results[?(@.hash == 'version-1-hash')].name").value("Multi Version Check"))
        .andExpect(
            jsonPath("$.results[?(@.hash == 'version-2-hash')].name").value("Multi Version Check"))
        .andExpect(jsonPath("$.results[?(@.hash == 'version-1-hash')].result").value(0.5))
        .andExpect(jsonPath("$.results[?(@.hash == 'version-2-hash')].result").value(0.7));
  }

  @Test
  @Disabled
  void create_shouldValidateHashFormat() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(new QualityCheckResultDTO("invalid hash with spaces", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isBadRequest());
  }

  @Test
  @Disabled
  @WithUserDetails("admin")
  void create_shouldRejectHashWithSpecialCharacters() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(new QualityCheckResultDTO("hash@with$special#chars", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldAcceptHashWithUnderscoresAndHyphens() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(new QualityCheckResultDTO("valid-hash_with_123", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.results[0].hash").value("valid-hash_with_123"))
        .andExpect(jsonPath("$.results[0].result").value(0.95));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldRejectHashThatIsTooLong() throws Exception {
    String longHash = "a".repeat(256);
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO(longHash, 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldAcceptValidHashAtMaxLength() throws Exception {
    String maxLengthHash = "a".repeat(255);
    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO(maxLengthHash, 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.results[0].hash").value(maxLengthHash));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldAcceptNullResultValue() throws Exception {
    String jsonRequest =
        """
        {
          "results": [
            {
              "hash": "test-hash",
              "result": null
            }
          ]
        }
        """;

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonRequest))
        .andExpect(status().isCreated());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldPersistAndReturnPrivacyMetadata() throws Exception {
    String jsonRequest =
        """
        {
          "agentVersion": "0.7.0",
          "privacy": {
            "mechanism": "LAPLACE",
            "epsilon": 1.0,
            "delta": 1.0E-8,
            "minThreshold": 10,
            "checkResultsEpsilon": 0.8,
            "entityTotalEpsilon": 0.1,
            "entityTotalMechanism": "LAPLACE",
            "resultSensitivity": 1,
            "patientTotalSensitivity": 1,
            "sampleTotalSensitivity": 20
          },
          "results": [
            {
              "hash": "privacy-hash",
              "name": "Check A",
              "result": 0.25
            }
          ],
          "totalPatients": 1000,
          "totalSamples": 2500
        }
        """;

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonRequest))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.agentVersion").value("0.7.0"))
        .andExpect(jsonPath("$.privacy.mechanism").value("LAPLACE"))
        .andExpect(jsonPath("$.privacy.epsilon").value(1.0))
        .andExpect(jsonPath("$.privacy.delta").value(1.0e-8))
        .andExpect(jsonPath("$.privacy.minThreshold").value(10))
        .andExpect(jsonPath("$.privacy.checkResultsEpsilon").value(0.8))
        .andExpect(jsonPath("$.privacy.entityTotalEpsilon").value(0.1))
        .andExpect(jsonPath("$.privacy.entityTotalMechanism").value("LAPLACE"))
        .andExpect(jsonPath("$.privacy.resultSensitivity").value(1))
        .andExpect(jsonPath("$.privacy.patientTotalSensitivity").value(1))
        .andExpect(jsonPath("$.privacy.sampleTotalSensitivity").value(20));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldAcceptLegacyReportWithoutMetadata() throws Exception {
    String jsonRequest =
        """
        {
          "results": [
            {
              "hash": "legacy-hash",
              "name": "Check C",
              "result": 0.75
            }
          ],
          "totalPatients": 100,
          "totalSamples": 250
        }
        """;

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonRequest))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.privacy").doesNotExist())
        .andExpect(jsonPath("$.agentVersion").doesNotExist())
        .andExpect(jsonPath("$.totalPatientsEpsilon").doesNotExist())
        .andExpect(jsonPath("$.totalSamplesSensitivity").doesNotExist())
        .andExpect(jsonPath("$.results[0].epsilon").doesNotExist())
        .andExpect(jsonPath("$.results[0].sensitivity").doesNotExist());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldIgnoreUnknownFields() throws Exception {
    String jsonRequest =
        """
        {
          "unknownField": "ignored",
          "results": [
            {
              "hash": "unknown-in-result-hash",
              "result": 0.95,
              "epsilon": 0.8,
              "unknownResultField": 42
            }
          ]
        }
        """;

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonRequest))
        .andExpect(status().isCreated());
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldRejectBlankHash() throws Exception {
    String jsonRequest =
        """
        {
          "results": [
            {
              "hash": "",
              "result": 0.95
            }
          ]
        }
        """;

    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonRequest))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithUserDetails("admin")
  void endToEndFlow_createReportWithResultsAndRetrieve() throws Exception {
    List<QualityCheckResultDTO> results =
        List.of(
            new QualityCheckResultDTO("completeness-check", 0.98),
            new QualityCheckResultDTO("consistency-check", 0.85),
            new QualityCheckResultDTO("accuracy-check", 0.92));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);

    String responseContent =
        mockMvc
            .perform(
                post(API_V1_AGENTS_REPORTS, testAgentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(createRequest)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.results.length()").value(3))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String reportId = objectMapper.readTree(responseContent).get("id").asText();

    mockMvc
        .perform(get(API_V1_REPORTS_ID, reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(reportId))
        .andExpect(jsonPath("$.results.length()").value(3))
        .andExpect(jsonPath("$.results[?(@.hash == 'completeness-check')].result").value(0.98))
        .andExpect(jsonPath("$.results[?(@.hash == 'consistency-check')].result").value(0.85))
        .andExpect(jsonPath("$.results[?(@.hash == 'accuracy-check')].result").value(0.92));

    assertTrue(qualityCheckRepository.findByVersions_Hash("completeness-check").isPresent());
    assertTrue(qualityCheckRepository.findByVersions_Hash("consistency-check").isPresent());
    assertTrue(qualityCheckRepository.findByVersions_Hash("accuracy-check").isPresent());
  }

  @Test
  @WithUserDetails("admin")
  void findAll_shouldReturnPagedReportsWithMetadata() throws Exception {
    seedReportsWithTotals(30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_REPORTS)
                .param("page", "0")
                .param("size", "2")
                .param("sort", "totalPatients")
                .param("order", "ASC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports").isArray())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(10))
        .andExpect(jsonPath("$._embedded.reports[1].totalPatients").value(20))
        .andExpect(jsonPath("$.page.size").value(2))
        .andExpect(jsonPath("$.page.totalElements").value(3))
        .andExpect(jsonPath("$.page.totalPages").value(2))
        .andExpect(jsonPath("$.page.number").value(0))
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/reports?page=0&size=2&sort=totalPatients&order=ASC"))
        .andExpect(jsonPath("$._links.next.href").exists());
  }

  @Test
  @WithUserDetails("admin")
  void findAll_shouldReturnSecondPage() throws Exception {
    seedReportsWithTotals(30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_REPORTS)
                .param("page", "1")
                .param("size", "2")
                .param("sort", "totalPatients")
                .param("order", "ASC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(30))
        .andExpect(jsonPath("$.page.number").value(1))
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/reports?page=1&size=2&sort=totalPatients&order=ASC"))
        .andExpect(jsonPath("$._links.previous.href").exists())
        .andExpect(jsonPath("$._links.first.href").exists());
  }

  @Test
  @WithUserDetails("admin")
  void findAll_shouldSortDescendingWhenOrderDesc() throws Exception {
    seedReportsWithTotals(30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_REPORTS)
                .param("page", "0")
                .param("size", "3")
                .param("sort", "totalPatients")
                .param("order", "DESC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(3))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(30))
        .andExpect(jsonPath("$._embedded.reports[1].totalPatients").value(20))
        .andExpect(jsonPath("$._embedded.reports[2].totalPatients").value(10));
  }

  @Test
  @WithUserDetails("admin")
  void findAll_shouldDefaultToMostRecentFirst() throws Exception {
    Report olderReport = new Report();
    testAgent.addReport(olderReport);
    agentRepository.saveAndFlush(testAgent);

    Report newerReport = new Report();
    testAgent.addReport(newerReport);
    agentRepository.saveAndFlush(testAgent);

    mockMvc
        .perform(get(API_V1_REPORTS).param("size", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[0].id").value(newerReport.getId()))
        .andExpect(jsonPath("$._embedded.reports[1].id").value(olderReport.getId()));
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldReturnPagedReportsWithMetadata() throws Exception {
    Agent otherAgent = agentRepository.save(new Agent(UUID.randomUUID().toString()));
    seedReportsForAgent(otherAgent, 5);
    seedReportsForAgent(testAgent, 30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_AGENTS_REPORTS, testAgentId)
                .param("page", "0")
                .param("size", "2")
                .param("sort", "totalPatients")
                .param("order", "ASC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports").isArray())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(10))
        .andExpect(jsonPath("$._embedded.reports[1].totalPatients").value(20))
        .andExpect(jsonPath("$.page.size").value(2))
        .andExpect(jsonPath("$.page.totalElements").value(3))
        .andExpect(jsonPath("$.page.totalPages").value(2))
        .andExpect(jsonPath("$.page.number").value(0))
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/agents/"
                        + testAgentId
                        + "/reports?page=0&size=2&sort=totalPatients&order=ASC"))
        .andExpect(jsonPath("$._links.next.href").exists());
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldReturnSecondPage() throws Exception {
    seedReportsForAgent(testAgent, 30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_AGENTS_REPORTS, testAgentId)
                .param("page", "1")
                .param("size", "2")
                .param("sort", "totalPatients")
                .param("order", "ASC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(30))
        .andExpect(jsonPath("$.page.number").value(1))
        .andExpect(
            jsonPath("$._links.current.href")
                .value(
                    "http://localhost/api/v1/agents/"
                        + testAgentId
                        + "/reports?page=1&size=2&sort=totalPatients&order=ASC"))
        .andExpect(jsonPath("$._links.previous.href").exists())
        .andExpect(jsonPath("$._links.first.href").exists());
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldSortDescendingWhenOrderDesc() throws Exception {
    seedReportsForAgent(testAgent, 30, 10, 20);

    mockMvc
        .perform(
            get(API_V1_AGENTS_REPORTS, testAgentId)
                .param("page", "0")
                .param("size", "3")
                .param("sort", "totalPatients")
                .param("order", "DESC"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(3))
        .andExpect(jsonPath("$._embedded.reports[0].totalPatients").value(30))
        .andExpect(jsonPath("$._embedded.reports[1].totalPatients").value(20))
        .andExpect(jsonPath("$._embedded.reports[2].totalPatients").value(10));
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_shouldDefaultToMostRecentFirst() throws Exception {
    Report olderReport = new Report();
    testAgent.addReport(olderReport);
    agentRepository.saveAndFlush(testAgent);

    Report newerReport = new Report();
    testAgent.addReport(newerReport);
    agentRepository.saveAndFlush(testAgent);

    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId).param("size", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[0].id").value(newerReport.getId()))
        .andExpect(jsonPath("$._embedded.reports[1].id").value(olderReport.getId()));
  }

  @Test
  @WithUserDetails("admin")
  void findByAgentId_withBefore_excludesThatReportAndKeepsFilterInLinks() throws Exception {
    Report oldestReport = new Report();
    testAgent.addReport(oldestReport);
    agentRepository.saveAndFlush(testAgent);

    Report middleReport = new Report();
    testAgent.addReport(middleReport);
    agentRepository.saveAndFlush(testAgent);

    Report newestReport = new Report();
    testAgent.addReport(newestReport);
    agentRepository.saveAndFlush(testAgent);

    // 'before' is exclusive, so the newest report is filtered out of every page
    String before = newestReport.getTimestamp().toString();

    mockMvc
        .perform(
            get(API_V1_AGENTS_REPORTS, testAgentId).param("before", before).param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(2))
        .andExpect(jsonPath("$._embedded.reports[0].id").value(middleReport.getId()))
        .andExpect(jsonPath("$._embedded.reports[1].id").value(oldestReport.getId()))
        .andExpect(jsonPath("$.page.totalElements").value(2))
        .andExpect(jsonPath("$._links.current.href", containsString("before=")));

    mockMvc
        .perform(get(API_V1_AGENTS_REPORTS, testAgentId).param("before", before).param("size", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.reports.length()").value(1))
        .andExpect(jsonPath("$.page.totalElements").value(2))
        .andExpect(jsonPath("$.page.totalPages").value(2))
        .andExpect(jsonPath("$._links.next.href", containsString("before=")));
  }

  @Test
  @WithUserDetails("admin")
  void create_shouldKeepAllPreviousReports() throws Exception {
    seedReportCountForAgent(testAgent, 5);

    Agent agent = agentRepository.findById(testAgentId).orElseThrow();
    List<String> seededReportIds = agent.getReports().stream().map(Report::getId).toList();
    assertEquals(5, seededReportIds.size());

    List<QualityCheckResultDTO> results = List.of(new QualityCheckResultDTO("hash1", 0.95));
    ReportCreateRequest createRequest = new ReportCreateRequest(results);
    mockMvc
        .perform(
            post(API_V1_AGENTS_REPORTS, testAgentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest)))
        .andExpect(status().isCreated());

    agent = agentRepository.findById(testAgentId).orElseThrow();
    List<String> reportIds = agent.getReports().stream().map(Report::getId).toList();
    assertEquals(6, reportIds.size());
    assertTrue(reportIds.containsAll(seededReportIds));
  }

  @Test
  @WithUserDetails("admin")
  void generateSummary_shouldReturnPdfWhenAuthenticatedAsAdmin() throws Exception {
    Report report = new Report();
    testAgent.addReport(report);
    agentRepository.saveAndFlush(testAgent);

    mockMvc
        .perform(get(API_V1_REPORTS_ID_SUMMARY, report.getId()).param("format", "pdf"))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", "application/pdf"))
        .andExpect(header().exists("Content-Disposition"));
  }

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void generateSummary_shouldReturnPdfWhenAuthenticatedAsHumanUser() throws Exception {
    Report report = new Report();
    testAgent.addReport(report);
    agentRepository.saveAndFlush(testAgent);

    mockMvc
        .perform(get(API_V1_REPORTS_ID_SUMMARY, report.getId()).param("format", "pdf"))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", "application/pdf"))
        .andExpect(header().exists("Content-Disposition"));
  }

  @Test
  void generateSummary_shouldRequireAuthentication() throws Exception {
    Report report = new Report();
    reportRepository.save(report);

    mockMvc
        .perform(get(API_V1_REPORTS_ID_SUMMARY, report.getId()).param("format", "pdf"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "USER")
  void generateSummary_shouldReturnForbiddenForUserWithoutHumanUserOrAdminRole() throws Exception {
    Report report = new Report();
    reportRepository.save(report);

    mockMvc
        .perform(get(API_V1_REPORTS_ID_SUMMARY, report.getId()).param("format", "pdf"))
        .andExpect(status().isForbidden());
  }

  private void seedReportCountForAgent(Agent agent, int count) {
    for (int i = 0; i < count; i++) {
      Report report = new Report();
      agent.addReport(report);
    }
    agentRepository.saveAndFlush(agent);
  }

  private void seedReportsWithTotals(int... totals) {
    for (int total : totals) {
      Report report = new Report();
      report.setTotalPatients(total);
      testAgent.addReport(report);
    }
    agentRepository.saveAndFlush(testAgent);
  }

  private void seedReportsForAgent(Agent agent, int... totals) {
    for (int total : totals) {
      Report report = new Report();
      report.setTotalPatients(total);
      agent.addReport(report);
    }
    agentRepository.saveAndFlush(agent);
  }
}
