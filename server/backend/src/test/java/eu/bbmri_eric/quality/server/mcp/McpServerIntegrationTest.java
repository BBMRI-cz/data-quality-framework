package eu.bbmri_eric.quality.server.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.server.dataquality.CategoryService;
import eu.bbmri_eric.quality.server.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.server.util.IntegrationTest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
@TestPropertySource(properties = "app.mcp.enabled=true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpServerIntegrationTest {

  private static final String MCP_ENDPOINT = "/mcp";
  private static final String ACCEPT_VALUE = "application/json, text/event-stream";
  private static final List<String> READ_TOOLS =
      List.of(
          "list_quality_checks",
          "get_quality_check",
          "list_categories",
          "list_agents",
          "get_agent",
          "list_groups",
          "list_reports",
          "get_report",
          "get_counts");
  private static final List<String> WRITE_TOOLS =
      List.of(
          "create_quality_check",
          "update_quality_check",
          "create_quality_check_version",
          "create_category",
          "update_agent_status");
  private static final List<String> DESTRUCTIVE_TOOLS =
      List.of("update_quality_check", "update_agent_status");

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private QualityCheckService qualityCheckService;
  @Autowired private CategoryService categoryService;

  private String token;
  private final AtomicInteger agentIpCounter = new AtomicInteger();

  @BeforeAll
  void login() throws Exception {
    String body =
        objectMapper.writeValueAsString(Map.of("username", "admin", "password", "adminpass"));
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
      String name = tool.get("name").asText();
      boolean readOnly = READ_TOOLS.contains(name);
      assertThat(tool.get("annotations").get("readOnlyHint").asBoolean()).isEqualTo(readOnly);
      assertThat(tool.get("annotations").get("destructiveHint").asBoolean())
          .isEqualTo(DESTRUCTIVE_TOOLS.contains(name));
    }
  }

  @Test
  void createCategory_isPersisted() throws Exception {
    String name = "mcp-cat-" + UUID.randomUUID();

    toolText("create_category", Map.of("category", Map.of("name", name, "colorHex", "#FF5733")));

    assertThat(categoryService.findAll()).anyMatch(category -> name.equals(category.getName()));
  }

  @Test
  void createQualityCheck_withBlankName_failsWithoutCreating() throws Exception {
    String name = " ";

    JsonNode result = toolResult("create_quality_check", Map.of("check", Map.of("name", name)));

    assertThat(result.path("isError").asBoolean(false)).isTrue();
    assertThat(qualityCheckService.findAll()).noneMatch(check -> name.equals(check.getName()));
  }

  @Test
  void updateQualityCheck_checkSchema_requiresOnlyCoreFields() throws Exception {
    JsonNode tools = rpc("tools/list", Map.of()).get("result").get("tools");
    assertNotNull(tools);
    JsonNode checkSchema = null;
    for (JsonNode tool : tools) {
      if ("update_quality_check".equals(tool.get("name").asText())) {
        JsonNode inputSchema = tool.get("inputSchema");
        assertNotNull(inputSchema);
        JsonNode properties = inputSchema.get("properties");
        assertNotNull(properties);
        checkSchema = properties.get("check");
      }
    }
    assertNotNull(checkSchema);
    JsonNode requiredNode = checkSchema.get("required");
    assertNotNull(requiredNode);
    List<String> required = new ArrayList<>();
    requiredNode.forEach(node -> required.add(node.asText()));
    assertThat(required).containsExactlyInAnyOrder("name", "warningThreshold", "errorThreshold");
  }

  @Test
  void listReports_withPartialFilter_succeeds() throws Exception {
    assertThat(toolText("list_reports", Map.of("filter", Map.of("size", 5)))).isNotNull();
  }

  @Test
  void createCategory_withoutArguments_fails() throws Exception {
    JsonNode result = toolResult("create_category", Map.of());
    assertThat(result.path("isError").asBoolean(false)).isTrue();
  }

  @Test
  void updateAgentStatus_withoutStatus_failsWithoutChanging() throws Exception {
    String agentId = UUID.randomUUID().toString();
    registerAgent(agentId);

    JsonNode result = toolResult("update_agent_status", Map.of("id", agentId));

    assertThat(result.path("isError").asBoolean(false)).isTrue();
    String status = json(toolText("get_agent", Map.of("id", agentId))).get("status").asText();
    assertThat(status).isEqualTo("PENDING");
  }

  @Test
  void nonAdmin_cannotWriteButCanRead() throws Exception {
    String name = "mcp-forbidden-" + UUID.randomUUID();
    RequestPostProcessor humanUser = user("mcp-viewer").roles("HUMAN_USER");

    JsonNode result =
        rpcAs(
                humanUser,
                "tools/call",
                Map.of(
                    "name",
                    "create_category",
                    "arguments",
                    Map.of("category", Map.of("name", name))))
            .get("result");

    assertThat(result.path("isError").asBoolean(false)).isTrue();
    assertThat(categoryService.findAll()).noneMatch(category -> name.equals(category.getName()));

    assertThat(readToolText(humanUser, "list_categories", Map.of())).isNotNull();
  }

  @Test
  void allTools_endToEnd() throws Exception {
    String categoryName = "mcp-e2e-cat-" + UUID.randomUUID();
    long categoryId =
        json(toolText(
                "create_category",
                Map.of("category", Map.of("name", categoryName, "colorHex", "#3366CC"))))
            .get("id")
            .asLong();

    String checkName = "mcp-e2e-check-" + UUID.randomUUID();
    long checkId =
        json(toolText(
                "create_quality_check",
                Map.of(
                    "check",
                    Map.of(
                        "name",
                        checkName,
                        "description",
                        "Created via MCP",
                        "warningThreshold",
                        25.0,
                        "errorThreshold",
                        75.0,
                        "categoryId",
                        categoryId))))
            .get("id")
            .asLong();

    String query = "SELECT COUNT(*) FROM patient WHERE age > 0";
    String hash =
        json(toolText(
                "create_quality_check_version",
                Map.of("id", checkId, "version", Map.of("query", query, "type", "SQL"))))
            .get("hash")
            .asText();

    assertThat(toolText("get_quality_check", Map.of("id", checkId))).contains(hash).contains(query);

    String updatedName = checkName + "-updated";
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
                "warningThreshold",
                25.0,
                "errorThreshold",
                75.0,
                "categoryId",
                categoryId)));
    assertThat(qualityCheckService.findById(checkId).getName()).isEqualTo(updatedName);

    assertThat(toolText("list_quality_checks", Map.of())).contains(updatedName);
    assertThat(toolText("list_categories", Map.of())).contains(categoryName);

    String agentId = UUID.randomUUID().toString();
    registerAgent(agentId);
    assertThat(toolText("list_agents", Map.of())).contains(agentId);
    assertThat(toolText("get_agent", Map.of("id", agentId))).contains(agentId);

    toolText("update_agent_status", Map.of("id", agentId, "status", "ACTIVE"));
    assertThat(toolText("get_agent", Map.of("id", agentId))).contains("ACTIVE");

    assertThat(toolText("list_groups", Map.of())).isNotNull();

    String reportId = createReport(agentId, hash, updatedName);
    assertThat(toolText("get_report", Map.of("id", reportId))).contains(reportId);
    assertThat(toolText("list_reports", Map.of())).contains(reportId);
    assertThat(toolText("list_reports", Map.of("agentId", agentId))).contains(reportId);
    assertThat(
            toolText(
                "list_reports",
                Map.of("agentId", agentId, "filter", Map.of("page", 0, "size", 10))))
        .contains(reportId);

    JsonNode counts = json(toolText("get_counts", Map.of()));
    assertThat(counts.get("agents").asLong()).isPositive();
    assertThat(counts.get("reports").asLong()).isPositive();
  }

  private void registerAgent(String agentId) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/agents")
                .with(
                    request -> {
                      request.setRemoteAddr("127.0.0." + agentIpCounter.incrementAndGet());
                      return request;
                    })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("id", agentId))))
        .andExpect(status().isCreated());
  }

  private String createReport(String agentId, String hash, String checkName) throws Exception {
    String body =
        objectMapper.writeValueAsString(
            Map.of("results", List.of(Map.of("hash", hash, "name", checkName, "result", 0.42))));
    String response =
        mockMvc
            .perform(
                post("/api/v1/agents/{agentId}/reports", agentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(response).get("id").asText();
  }

  private JsonNode rpc(String method, Map<String, Object> params) throws Exception {
    return rpcAs(
        request -> {
          request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
          return request;
        },
        method,
        params);
  }

  private JsonNode rpcAs(
      RequestPostProcessor postProcessor, String method, Map<String, Object> params)
      throws Exception {
    Map<String, Object> request = new LinkedHashMap<>();
    request.put("jsonrpc", "2.0");
    request.put("id", 1);
    request.put("method", method);
    request.put("params", params);
    String response =
        mockMvc
            .perform(
                post(MCP_ENDPOINT)
                    .with(postProcessor)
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
    assertThat(result.path("isError").asBoolean(false))
        .withFailMessage("tool %s failed: %s", toolName, result)
        .isFalse();
    return result.path("content").get(0).get("text").asText();
  }

  private String readToolText(
      RequestPostProcessor postProcessor, String toolName, Map<String, Object> arguments)
      throws Exception {
    JsonNode result =
        rpcAs(postProcessor, "tools/call", Map.of("name", toolName, "arguments", arguments))
            .get("result");
    assertThat(result.path("isError").asBoolean(false))
        .withFailMessage("tool %s failed: %s", toolName, result)
        .isFalse();
    return result.path("content").get(0).get("text").asText();
  }

  private JsonNode json(String text) {
    return objectMapper.readTree(text);
  }
}
