package eu.bbmri_eric.quality.agent.dataquality.impl.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import eu.bbmri_eric.quality.agent.dataquality.dto.DBStatus;
import eu.bbmri_eric.quality.agent.dataquality.dto.DatabaseHealthDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ResultDTO;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.restclient.RestTemplateBuilder;

class OmicsBoxDataStoreTest {

  private HttpServer server;
  private String baseUrl;
  private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
  private final Map<String, StubResponse> routes = new ConcurrentHashMap<>();
  private Function<RecordedRequest, StubResponse> responder;

  private record RecordedRequest(
      String method, String path, String authorization, String contentType, String body) {}

  private record StubResponse(int status, String contentType, String body) {}

  @BeforeEach
  void setUp() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          // the request body must be consumed AND closed, or the server drops the keep-alive
          // connection and the client hangs on its next request over that pooled connection
          String body;
          try (InputStream in = exchange.getRequestBody()) {
            body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
          }
          RecordedRequest request =
              new RecordedRequest(
                  exchange.getRequestMethod(),
                  exchange.getRequestURI().getPath(),
                  exchange.getRequestHeaders().getFirst("Authorization"),
                  exchange.getRequestHeaders().getFirst("Content-Type"),
                  body);
          requests.add(request);
          StubResponse response =
              responder != null
                  ? responder.apply(request)
                  : routes.getOrDefault(
                      request.method() + " " + request.path(),
                      new StubResponse(404, "application/json", "{\"error\":\"not found\"}"));
          byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", response.contentType());
          exchange.sendResponseHeaders(response.status(), bytes.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
          }
        });
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    responder = null;
    routes.clear();
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private OmicsBoxDataStore store(String apiToken) {
    return new OmicsBoxDataStore(new RestTemplateBuilder(), baseUrl, apiToken);
  }

  private RecordedRequest onlyRequest() {
    assertEquals(1, requests.size(), "expected exactly one request to the stub");
    return requests.get(0);
  }

  private static StubResponse runOk(String stdout) {
    return new StubResponse(
        200,
        "application/json",
        new JSONObject().put("status", "ok").put("stdout", stdout).put("stderr", "").toString());
  }

  @Test
  void executeQuery_whenRunSucceeds_shouldParseResultFromLastStdoutLine() {
    routes.put(
        "POST /run",
        runOk(
            "starting check\nsecond log\n{\"count\":2,\"entityType\":\"Patient\",\"ids\":[\"p1\",\"p2\"],\"error\":null}"));

    ResultDTO result = store(null).executeQuery("print('hi')");

    assertEquals(2, result.rawResult());
    assertEquals("Patient", result.entityType());
    assertEquals(java.util.Set.of("p1", "p2"), result.idSet());
    assertNull(result.error());
    RecordedRequest request = onlyRequest();
    assertEquals("POST", request.method());
    assertEquals("/run", request.path());
    assertEquals("print('hi')", request.body());
    assertTrue(
        request.contentType().startsWith("application/octet-stream"),
        "script must be posted as raw octet-stream");
    assertNull(request.authorization());
  }

  @Test
  void executeQuery_whenApiTokenConfigured_shouldSendBearerHeader() {
    routes.put("POST /run", runOk("{\"count\":0,\"entityType\":\"Patient\",\"ids\":[]}"));

    ResultDTO result = store("s3cret").executeQuery("x=1");

    assertNull(result.error());
    assertEquals("Bearer s3cret", onlyRequest().authorization());
  }

  @Test
  void executeQuery_whenBaseUrlHasTrailingSlash_shouldNormalizeRequestPath() {
    routes.put("POST /run", runOk("{\"count\":0,\"entityType\":\"Patient\",\"ids\":[]}"));

    new OmicsBoxDataStore(new RestTemplateBuilder(), baseUrl + "/", null).executeQuery("x=1");

    assertEquals("/run", onlyRequest().path());
  }

  @Test
  void executeQuery_whenNotConfigured_shouldReturnErrorWithoutRequest() {
    ResultDTO result =
        new OmicsBoxDataStore(new RestTemplateBuilder(), " ", null).executeQuery("x=1");

    assertTrue(result.error().contains("not configured"));
    assertTrue(requests.isEmpty(), "no HTTP call may happen without a configured URL");
  }

  @Test
  void executeQuery_whenScriptBlank_shouldReturnErrorWithoutRequest() {
    ResultDTO result = store(null).executeQuery("   ");

    assertEquals("Python quality check has an empty script.", result.error());
    assertTrue(requests.isEmpty());
  }

  @Test
  void executeQuery_whenRunStatusNotOk_shouldReturnErrorWithStatusAndStderr() {
    routes.put(
        "POST /run",
        new StubResponse(
            200,
            "application/json",
            new JSONObject()
                .put("status", "timeout")
                .put("stdout", "")
                .put("stderr", "script took too long")
                .toString()));

    ResultDTO result = store(null).executeQuery("while True: pass");

    assertTrue(result.error().contains("status=timeout"), result.error());
    assertTrue(result.error().contains("script took too long"), result.error());
    assertNull(result.rawResult());
  }

  @Test
  void executeQuery_whenStderrHuge_shouldTruncateEchoedStderr() {
    String longStderr = "x".repeat(600);
    routes.put(
        "POST /run",
        new StubResponse(
            200,
            "application/json",
            new JSONObject()
                .put("status", "error")
                .put("stdout", "")
                .put("stderr", longStderr)
                .toString()));

    ResultDTO result = store(null).executeQuery("boom");

    assertTrue(
        result.error().contains("x".repeat(500) + "..."), "stderr must be truncated at 500 chars");
    assertFalse(result.error().contains("x".repeat(501)), "no more than 500 chars may be echoed");
  }

  @Test
  void executeQuery_whenResultMissingIds_shouldReturnContractError() {
    routes.put("POST /run", runOk("{\"count\":1}"));

    ResultDTO result = store(null).executeQuery("x=1");

    assertEquals(
        "Python script did not produce a valid result JSON as the last line of stdout.",
        result.error());
  }

  @Test
  void executeQuery_whenCountNegative_shouldReturnContractError() {
    routes.put("POST /run", runOk("{\"count\":-1,\"entityType\":\"Patient\",\"ids\":[]}"));

    ResultDTO result = store(null).executeQuery("x=1");

    assertEquals(
        "Python script did not produce a valid result JSON as the last line of stdout.",
        result.error());
  }

  @Test
  void executeQuery_whenEntityTypeBlank_shouldReturnContractError() {
    routes.put("POST /run", runOk("{\"count\":0,\"entityType\":\"  \",\"ids\":[]}"));

    ResultDTO result = store(null).executeQuery("x=1");

    assertEquals(
        "Python script did not produce a valid result JSON as the last line of stdout.",
        result.error());
  }

  @Test
  void executeQuery_whenStdoutBlank_shouldReturnContractError() {
    routes.put("POST /run", runOk("  \n\n"));

    ResultDTO result = store(null).executeQuery("x=1");

    assertEquals(
        "Python script did not produce a valid result JSON as the last line of stdout.",
        result.error());
  }

  @Test
  void executeQuery_whenHttpError_shouldReturnErrorResult() {
    responder = req -> new StubResponse(500, "text/plain", "sandbox exploded");

    ResultDTO result = store(null).executeQuery("x=1");

    assertTrue(result.error().contains("500"), "error should mention the HTTP status");
    assertNull(result.rawResult());
  }

  @Test
  void executeQuery_whenScriptReportsErrorField_shouldKeepErrorWithResult() {
    routes.put(
        "POST /run",
        runOk(
            "{\"count\":0,\"entityType\":\"Patient\",\"ids\":[],\"error\":\"sample file missing\"}"));

    ResultDTO result = store(null).executeQuery("x=1");

    assertEquals(0, result.rawResult());
    assertEquals("sample file missing", result.error());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void checkHealth_whenSandboxResponds_shouldReportUpWithDetails() {
    routes.put(
        "GET /health",
        new StubResponse(
            200,
            "application/json",
            "{\"status\":\"ok\",\"details\":{\"entities\":3,\"version\":\"1.2\"}}"));

    JSONObject health = store("tok").checkHealth();

    assertEquals("UP", health.getString("status"));
    assertEquals(3, health.getJSONObject("details").getInt("entities"));
    RecordedRequest request = onlyRequest();
    assertEquals("/health", request.path());
    assertEquals("Bearer tok", request.authorization());
  }

  @Test
  void checkHealth_whenBodyIsNotStatusJson_shouldReportUpWithoutDetails() {
    routes.put("GET /health", new StubResponse(200, "text/html", "<html>proxy error</html>"));

    JSONObject health = store(null).checkHealth();

    assertEquals("UP", health.getString("status"));
    assertFalse(health.has("details"), "non-JSON body must not fabricate details");
  }

  @Test
  void checkHealth_whenUnreachable_shouldReportDownWithErrorDetail() {
    JSONObject health =
        new OmicsBoxDataStore(new RestTemplateBuilder(), "http://127.0.0.1:1", null).checkHealth();

    assertEquals("DOWN", health.getString("status"));
    assertTrue(health.getJSONObject("details").has("error"));
  }

  @Test
  void checkHealthV2_whenUp_shouldReturnUpWithSerializedDetails() {
    routes.put(
        "GET /health",
        new StubResponse(
            200, "application/json", "{\"status\":\"ok\",\"details\":{\"entities\":3}}"));

    DatabaseHealthDTO health = store(null).checkHealthV2();

    assertEquals(DBStatus.UP, health.getStatus());
    assertNull(health.getError());
    assertTrue(health.getDetails().contains("entities"));
  }

  @Test
  void checkHealthV2_whenNotConfigured_shouldReturnDownWithReason() {
    DatabaseHealthDTO health =
        new OmicsBoxDataStore(new RestTemplateBuilder(), null, null).checkHealthV2();

    assertEquals(DBStatus.DOWN, health.getStatus());
    assertTrue(health.getError().contains("not configured"));
  }

  @Test
  void countPatients_whenCountsProvided_shouldReturnValuesFromCountsEndpoint() {
    routes.put(
        "GET /counts",
        new StubResponse(
            200, "application/json", "{\"patients\":10,\"secondary_entities\":4,\"other\":null}"));
    OmicsBoxDataStore store = store(null);

    assertEquals(10, store.countPatients());
    assertEquals(4, store.countSecondaryEntities());
    assertTrue(requests.stream().allMatch(r -> "/counts".equals(r.path())));
  }

  @Test
  void countPatients_whenCountIsNull_shouldReturnNull() {
    routes.put("GET /counts", new StubResponse(200, "application/json", "{\"patients\":null}"));

    assertNull(store(null).countPatients());
  }

  @Test
  void countSecondaryEntities_whenUnreachable_shouldReturnNull() {
    assertNull(
        new OmicsBoxDataStore(new RestTemplateBuilder(), "http://127.0.0.1:1", null)
            .countSecondaryEntities());
  }

  @Test
  void getEntity_whenFound_shouldReturnParsedJsonFromTemplatedPath() {
    routes.put(
        "GET /entities/File/f1", new StubResponse(200, "application/json", "{\"id\":\"f1\"}"));

    JSONObject entity = store(null).getEntity("File", "f1");

    assertEquals("f1", entity.getString("id"));
    RecordedRequest request = onlyRequest();
    assertEquals("/entities/File/f1", request.path());
  }

  @Test
  void getEntity_whenNotFound_shouldReturnNull() {
    routes.put("GET /entities/File/zzz", new StubResponse(404, "application/json", "{}"));

    assertNull(store(null).getEntity("File", "zzz"));
  }

  @Test
  void getEntity_whenServerError_shouldThrowIllegalState() {
    routes.put("GET /entities/File/f1", new StubResponse(500, "application/json", "boom"));

    IllegalStateException error =
        assertThrows(IllegalStateException.class, () -> store(null).getEntity("File", "f1"));
    assertTrue(error.getMessage().contains("Failed to retrieve entity"));
  }
}
