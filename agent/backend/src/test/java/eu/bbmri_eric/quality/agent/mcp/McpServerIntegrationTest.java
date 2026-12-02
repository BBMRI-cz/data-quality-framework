package eu.bbmri_eric.quality.agent.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.agent.audit.AuditAction;
import eu.bbmri_eric.quality.agent.audit.AuditService;
import eu.bbmri_eric.quality.agent.audit.dto.AuditLogFilterDTO;
import eu.bbmri_eric.quality.agent.dataquality.CategoryService;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.dto.CategoryCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckCreateDTO;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import eu.bbmri_eric.quality.agent.user.dto.LoginRequest;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "app.mcp.enabled=true")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpServerIntegrationTest {

  private static final String MCP_ENDPOINT = "/mcp";
  private static final String ACCEPT_VALUE = "application/json, text/event-stream";
  private static final List<String> READ_TOOLS =
      List.of(
          "list_quality_checks",
          "get_quality_check",
          "list_categories",
          "list_reports",
          "get_report",
          "get_health",
          "get_settings",
          "list_servers");
  private static final List<String> WRITE_TOOLS =
      List.of(
          "create_quality_check",
          "update_quality_check",
          "delete_quality_check",
          "create_category",
          "run_report");

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private QualityCheckService qualityCheckService;
  @Autowired private CategoryService categoryService;
  @Autowired private ReportService reportService;
  @Autowired private SettingsService settingsService;
  @Autowired private AuditService auditService;
  @Autowired private JdbcTemplate jdbcTemplate;

  private String token;

  @BeforeAll
  void login() throws Exception {
    String body = objectMapper.writeValueAsString(new LoginRequest("admin", "adminpass"));
    String response =
        mockMvc
            .perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    token = objectMapper.readTree(response).get("token").asText();
  }

  @Test
  void toolsList_withoutToken_returnsUnauthorized() throws Exception {
    mockMvc
        .perform(
            post(MCP_ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT, ACCEPT_VALUE)
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void toolsList_exposesAllToolsWithCorrectHints() throws Exception {
    JsonNode tools = rpc("tools/list", Map.of()).get("result").get("tools");

    List<String> names = new ArrayList<>();
    tools.forEach(tool -> names.add(tool.get("name").asText()));
    List<String> expected = new ArrayList<>(READ_TOOLS);
    expected.addAll(WRITE_TOOLS);
    assertThat(names).containsExactlyInAnyOrderElementsOf(expected);

    for (JsonNode tool : tools) {
      boolean readOnly = READ_TOOLS.contains(tool.get("name").asText());
      assertThat(tool.get("annotations").get("readOnlyHint").asBoolean()).isEqualTo(readOnly);
    }

    for (JsonNode tool : tools) {
      if ("run_report".equals(tool.get("name").asText())) {
        assertThat(tool.get("description").asText().toLowerCase()).contains("budget");
      }
    }

    for (JsonNode tool : tools) {
      if ("create_quality_check".equals(tool.get("name").asText())) {
        String schema = tool.get("inputSchema").toString();
        assertThat(schema).contains("warningThreshold").contains("query").contains("name");
      }
    }

    List<String> destructiveTools = List.of("update_quality_check", "delete_quality_check");
    for (JsonNode tool : tools) {
      if (destructiveTools.contains(tool.get("name").asText())) {
        assertThat(tool.get("annotations").get("destructiveHint").asBoolean()).isTrue();
      }
    }
  }

  @Test
  void listQualityChecks_returnsExistingChecks() throws Exception {
    String name = "mcp-list-" + UUID.randomUUID();
    qualityCheckService.create(
        new QualityCheckCreateDTO(name, "Listed via MCP", "define x: true", 50, 80, 0.1));

    String text =
        toolText(
            "list_quality_checks",
            Map.of(
                "filter",
                Map.of(
                    "page",
                    0,
                    "size",
                    1000,
                    "sort",
                    "name",
                    "order",
                    "ASC",
                    "categoryName",
                    List.of())));

    assertThat(text).contains(name);
  }

  @Test
  void createCategory_isPersistedAndAuditedForAdmin() throws Exception {
    String name = "mcp-cat-" + UUID.randomUUID();

    JsonNode result =
        toolResult(
            "create_category", Map.of("category", Map.of("name", name, "colorHex", "#FF5733")));
    assertThat(result.path("isError").asBoolean(false)).isFalse();
    assertThat(categoryService.findAll()).anyMatch(category -> name.equals(category.getName()));

    AuditLogFilterDTO filter = new AuditLogFilterDTO();
    filter.setAction(AuditAction.QUALITY_CHECK_CATEGORY_CREATED);
    filter.setActor("admin");
    assertThat(auditService.findAll(filter).getTotalElements()).isPositive();
  }

  @Test
  void createQualityCheck_withBlankName_failsWithoutCreating() throws Exception {
    long before = qualityCheckService.count();

    JsonNode result =
        toolResult(
            "create_quality_check",
            Map.of("check", Map.of("name", " ", "query", "define x: true")));

    assertThat(result.path("isError").asBoolean(false)).isTrue();
    assertThat(qualityCheckService.count()).isEqualTo(before);
  }

  @Test
  void readTools_spendNoPrivacyBudget() throws Exception {
    String name = "mcp-budget-" + UUID.randomUUID();
    long checkId =
        qualityCheckService
            .create(new QualityCheckCreateDTO(name, "Budget probe", "define x: true", 50, 80, 0.1))
            .getId();
    long reportsBefore = reportService.count();
    long ledgerBefore = noiseLedgerCount();

    toolText("list_quality_checks", Map.of());
    toolText("get_quality_check", Map.of("id", checkId));
    toolText("list_categories", Map.of());
    toolText("list_reports", Map.of());
    toolText("get_health", Map.of());
    toolText("get_settings", Map.of());
    toolText("list_servers", Map.of());

    assertThat(reportService.count()).isEqualTo(reportsBefore);
    assertThat(noiseLedgerCount()).isEqualTo(ledgerBefore);
  }

  @Test
  void getSettings_neverRevealsConfiguredSecrets() throws Exception {
    SettingsDTO current = settingsService.getSettings();
    String original = current.getSqlPassword();
    String secret = "mcp-sql-secret-" + UUID.randomUUID();
    current.setSqlPassword(secret);
    settingsService.updateSettings(current);
    try {
      String text = toolText("get_settings", Map.of());
      assertThat(text).doesNotContain(secret);
    } finally {
      SettingsDTO restored = settingsService.getSettings();
      restored.setSqlPassword(original);
      settingsService.updateSettings(restored);
    }
  }

  @Test
  void getSettings_neverRevealsUrlCredentialsInSemicolonForms() throws Exception {
    SettingsDTO current = settingsService.getSettings();
    String originalSqlUrl = current.getSqlUrl();
    String originalFhirUrl = current.getFhirUrl();
    String originalOmicsboxUrl = current.getOmicsboxUrl();
    String secret = "test-secret-" + UUID.randomUUID();
    current.setSqlUrl("jdbc:postgresql://db.internal:5432/q;password=" + secret);
    current.setFhirUrl("https://user:" + secret + "@fhir.internal/fhir");
    current.setOmicsboxUrl("http://user:" + secret + "@box.internal:8080/");
    settingsService.updateSettings(current);
    try {
      String text = toolText("get_settings", Map.of());
      assertThat(text).doesNotContain(secret);
      assertThat(text).contains("db.internal").contains("fhir.internal").contains("box.internal");
    } finally {
      restoreUrls(originalSqlUrl, originalFhirUrl, originalOmicsboxUrl);
    }
  }

  @Test
  void getSettings_neverRevealsUrlCredentialsInQueryForms() throws Exception {
    SettingsDTO current = settingsService.getSettings();
    String originalSqlUrl = current.getSqlUrl();
    String originalFhirUrl = current.getFhirUrl();
    String originalOmicsboxUrl = current.getOmicsboxUrl();
    String secret = "test-secret-" + UUID.randomUUID();
    current.setSqlUrl("jdbc:postgresql://db.internal:5432/q?user=admin&password=" + secret);
    current.setFhirUrl("https://fhir.internal:443/fhir?access_token=" + secret);
    current.setOmicsboxUrl("http://box.internal:8080/?token=" + secret);
    settingsService.updateSettings(current);
    try {
      String text = toolText("get_settings", Map.of());
      assertThat(text).doesNotContain(secret);
      assertThat(text).contains("db.internal").contains("fhir.internal").contains("box.internal");
    } finally {
      restoreUrls(originalSqlUrl, originalFhirUrl, originalOmicsboxUrl);
    }
  }

  private void restoreUrls(String sqlUrl, String fhirUrl, String omicsboxUrl) {
    SettingsDTO restored = settingsService.getSettings();
    restored.setSqlUrl(sqlUrl);
    restored.setFhirUrl(fhirUrl);
    restored.setOmicsboxUrl(omicsboxUrl);
    settingsService.updateSettings(restored);
  }

  @Test
  void getReport_neverLeaksPatientIdsOrRawValues() throws Exception {
    String patientId = "SEED-PATIENT-" + UUID.randomUUID();
    long reportId = seedGeneratedReportWithPatient(patientId);

    String text = toolText("get_report", Map.of("id", reportId));

    assertThat(text)
        .doesNotContain(patientId)
        .doesNotContain("rawValue")
        .doesNotContain("raw_value");
  }

  @Test
  void listReports_withoutFilter_listsSeededReportWithoutPatientIds() throws Exception {
    String patientId = "SEED-PATIENT-" + UUID.randomUUID();
    long reportId = seedGeneratedReportWithPatient(patientId);

    String text = toolText("list_reports", Map.of());

    assertThat(text).contains("\"id\":" + reportId).contains("GENERATED").doesNotContain(patientId);
  }

  @Test
  void getQualityCheck_returnsCreatedCheck() throws Exception {
    String name = "mcp-get-" + UUID.randomUUID();
    long checkId =
        qualityCheckService
            .create(
                new QualityCheckCreateDTO(name, "Fetched via MCP", "define x: true", 50, 80, 0.1))
            .getId();

    String text = toolText("get_quality_check", Map.of("id", checkId));

    assertThat(text).contains(name);
  }

  @Test
  void listQualityChecks_withoutFilter_listsCreatedCheck() throws Exception {
    String name = "mcp-nofilter-" + UUID.randomUUID();
    qualityCheckService.create(
        new QualityCheckCreateDTO(name, "No filter arg", "define x: true", 50, 80, 0.1));

    String text = toolText("list_quality_checks", Map.of());

    assertThat(text).contains(name);
  }

  @Test
  void updateQualityCheck_renamesCheckAndAuditsUpdate() throws Exception {
    String originalName = "mcp-update-" + UUID.randomUUID();
    String updatedName = originalName + "-updated";
    long checkId =
        qualityCheckService
            .create(
                new QualityCheckCreateDTO(
                    originalName, "Updated via MCP", "define x: true", 50, 80, 0.1))
            .getId();

    long categoryId =
        categoryService
            .create(new CategoryCreateDTO("mcp-update-cat-" + UUID.randomUUID(), "#FF5733"))
            .getId();

    toolText(
        "update_quality_check",
        Map.of(
            "id",
            checkId,
            "check",
            Map.of(
                "name",
                updatedName,
                "description",
                "Updated via MCP",
                "query",
                "define x: false",
                "type",
                "CQL",
                "warningThreshold",
                50,
                "errorThreshold",
                80,
                "epsilonBudget",
                0.1,
                "active",
                true,
                "categoryId",
                categoryId)));

    assertThat(qualityCheckService.findById(checkId).getName()).isEqualTo(updatedName);
    AuditLogFilterDTO filter = new AuditLogFilterDTO();
    filter.setAction(AuditAction.QUALITY_CHECK_UPDATED);
    filter.setActor("admin");
    assertThat(auditService.findAll(filter).getTotalElements()).isPositive();
  }

  @Test
  void deleteQualityCheck_removesCreatedCheck() throws Exception {
    String name = "mcp-delete-" + UUID.randomUUID();
    long checkId =
        qualityCheckService
            .create(
                new QualityCheckCreateDTO(name, "Deleted via MCP", "define x: true", 50, 80, 0.1))
            .getId();
    long before = qualityCheckService.count();

    toolText("delete_quality_check", Map.of("id", checkId));

    assertThat(qualityCheckService.count()).isEqualTo(before - 1);
    assertThatThrownBy(() -> qualityCheckService.findById(checkId))
        .isInstanceOf(RuntimeException.class);
  }

  private long noiseLedgerCount() {
    return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM noise_ledger", Long.class);
  }

  private long seedGeneratedReportWithPatient(String patientId) {
    KeyHolder reportKey =
        insert(
            "INSERT INTO report (generated_at, status, epsilon_budget,"
                + " obfuscated_number_of_entities, obfuscated_number_of_secondary_entities)"
                + " VALUES (?, 'GENERATED', 1.0, 100, 200)",
            ps ->
                ps.setString(
                    1,
                    LocalDateTime.now()
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))));
    long reportId = reportKey.getKey().longValue();
    KeyHolder resultKey =
        insert(
            "INSERT INTO result (check_name, check_id, raw_value,"
                + " obfuscated_value, warning_threshold, error_threshold, epsilon, report_id)"
                + " VALUES ('MCP Seed Check', 999999, 42, 47.0, 50, 80, 0.1, ?)",
            ps -> ps.setLong(1, reportId));
    jdbcTemplate.update(
        "INSERT INTO result_patient_ids (result_id, patient_id) VALUES (?, ?)",
        resultKey.getKey().longValue(),
        patientId);
    return reportId;
  }

  private KeyHolder insert(String sql, StatementCustomizer customizer) {
    KeyHolder keyHolder = new GeneratedKeyHolder();
    jdbcTemplate.update(
        connection -> {
          PreparedStatement statement =
              connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
          customizer.apply(statement);
          return statement;
        },
        keyHolder);
    return keyHolder;
  }

  @FunctionalInterface
  private interface StatementCustomizer {
    void apply(PreparedStatement statement) throws SQLException;
  }

  private JsonNode rpc(String method, Map<String, Object> params) throws Exception {
    Map<String, Object> request = new LinkedHashMap<>();
    request.put("jsonrpc", "2.0");
    request.put("id", 1);
    request.put("method", method);
    request.put("params", params);
    String response =
        mockMvc
            .perform(
                post(MCP_ENDPOINT)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.ACCEPT, ACCEPT_VALUE)
                    .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(response);
  }

  private JsonNode toolResult(String toolName, Map<String, Object> arguments) throws Exception {
    return rpc("tools/call", Map.of("name", toolName, "arguments", arguments)).get("result");
  }

  private String toolText(String toolName, Map<String, Object> arguments) throws Exception {
    JsonNode result = toolResult(toolName, arguments);
    assertThat(result.path("isError").asBoolean(false)).isFalse();
    return result.path("content").get(0).get("text").asText();
  }
}
