package eu.bbmri_eric.quality.agent.dataquality.impl.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import eu.bbmri_eric.quality.agent.settings.event.SettingsUpdatedEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.hl7.fhir.r4.model.Patient;
import org.hl7.fhir.r4.model.Resource;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.restclient.RestTemplateBuilder;

class BlazeFHIRStoreTest {

  private static final String USERNAME = "admin";
  private static final String PASSWORD = "secret";
  private static final String EXPECTED_BASIC_AUTH =
      "Basic "
          + Base64.getEncoder()
              .encodeToString((USERNAME + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));

  private HttpServer server;
  private String baseUrl;
  private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
  private final Map<String, String> routes = new ConcurrentHashMap<>();
  private Function<RecordedRequest, StubResponse> responder;
  private BlazeFHIRStore store;

  private record RecordedRequest(
      String method, String path, String query, String authorization, String prefer, String body) {}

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
            body = readBody(in);
          }
          RecordedRequest request =
              new RecordedRequest(
                  exchange.getRequestMethod(),
                  exchange.getRequestURI().getPath(),
                  exchange.getRequestURI().getQuery(),
                  exchange.getRequestHeaders().getFirst("Authorization"),
                  exchange.getRequestHeaders().getFirst("Prefer"),
                  body);
          requests.add(request);
          String routeBody = routes.get(request.method() + " " + request.path());
          StubResponse response =
              responder != null
                  ? responder.apply(request)
                  : routeBody == null
                      ? new StubResponse(404, "application/json", "{\"error\":\"not found\"}")
                      : new StubResponse(200, "application/fhir+json", routeBody);
          byte[] bytes = response.body().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", response.contentType());
          exchange.sendResponseHeaders(response.status(), bytes.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
          }
        });
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/fhir";
    responder = null;
    routes.clear();
    store = new BlazeFHIRStore(new RestTemplateBuilder());
  }

  private static String readBody(InputStream in) throws IOException {
    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private SettingsDTO.SettingsDTOBuilder fhirSettings() {
    return SettingsDTO.builder()
        .databaseType(DatabaseType.FHIR)
        .fhirUrl(baseUrl)
        .fhirUsername(USERNAME)
        .fhirPassword(
            Base64.getEncoder().encodeToString(PASSWORD.getBytes(StandardCharsets.UTF_8)));
  }

  private void initialize() {
    store.onSettingsUpdated(new SettingsUpdatedEvent(fhirSettings().build()));
  }

  private RecordedRequest onlyRequest() {
    assertEquals(1, requests.size(), "expected exactly one request to the stub");
    return requests.get(0);
  }

  @Test
  void checkHealth_whenServerResponds_shouldReportUpAndSendBasicAuth() {
    initialize();
    routes.put("GET /fhir/metadata", "{\"resourceType\":\"CapabilityStatement\"}");

    JSONObject health = store.checkHealth();

    assertEquals("UP", health.getString("status"));
    assertEquals(JSONObject.NULL, health.get("details"));
    RecordedRequest request = onlyRequest();
    assertEquals("GET", request.method());
    assertEquals("/fhir/metadata", request.path());
    assertEquals(EXPECTED_BASIC_AUTH, request.authorization());
  }

  @Test
  void checkHealth_whenServerReturnsError_shouldReportDownWithErrorDetail() {
    initialize();
    responder = req -> new StubResponse(500, "text/plain", "boom");

    JSONObject health = store.checkHealth();

    assertEquals("DOWN", health.getString("status"));
    assertTrue(
        health.getJSONObject("details").getString("error").contains("500"),
        "error detail should mention the HTTP status");
  }

  @Test
  void checkHealth_whenNotInitialized_shouldReportDownWithoutContactingAnyServer() {
    JSONObject health = new BlazeFHIRStore(new RestTemplateBuilder()).checkHealth();

    assertEquals("DOWN", health.getString("status"));
    assertTrue(health.getJSONObject("details").getString("error").contains("not initialized"));
    assertTrue(requests.isEmpty(), "no HTTP call may happen before settings are applied");
  }

  @Test
  void onSettingsUpdated_whenDatabaseTypeIsNotFhir_shouldKeepExistingClients() {
    initialize();
    routes.put(
        "GET /fhir/Patient", "{\"resourceType\":\"Bundle\",\"type\":\"searchset\",\"total\":42}");

    store.onSettingsUpdated(
        new SettingsUpdatedEvent(
            SettingsDTO.builder()
                .databaseType(DatabaseType.SQL)
                .fhirUrl("http://127.0.0.1:1/never-used")
                .build()));

    assertEquals(42, store.countPatients());
  }

  @Test
  void onSettingsUpdated_whenUrlChanges_shouldReinitializeClientsToNewUrl() {
    store.onSettingsUpdated(
        new SettingsUpdatedEvent(fhirSettings().fhirUrl("http://127.0.0.1:1/fhir").build()));
    assertEquals("DOWN", store.checkHealth().getString("status"));

    initialize();
    routes.put("GET /fhir/metadata", "{\"resourceType\":\"CapabilityStatement\"}");

    assertEquals("UP", store.checkHealth().getString("status"));
  }

  @Test
  void countPatients_whenBundleHasTotal_shouldReturnTotalWithSummaryCountQuery() {
    initialize();
    routes.put(
        "GET /fhir/Patient", "{\"resourceType\":\"Bundle\",\"type\":\"searchset\",\"total\":42}");

    Integer count = store.countPatients();

    assertEquals(42, count);
    RecordedRequest request = onlyRequest();
    assertEquals("_summary=count", request.query());
    assertEquals(EXPECTED_BASIC_AUTH, request.authorization());
  }

  @Test
  void countSecondaryEntities_whenServerFails_shouldReturnNull() {
    initialize();
    responder = req -> new StubResponse(500, "application/fhir+json", "boom");

    assertNull(store.countSecondaryEntities());
    assertEquals(1, requests.size());
  }

  @Test
  void fetchAllResources_whenServerPagesViaNextLink_shouldFollowLinkRewrittenToConfiguredUrl() {
    initialize();
    responder =
        req -> {
          if ("offset=page2".equals(req.query())) {
            return new StubResponse(
                200,
                "application/fhir+json",
                """
                {"resourceType":"Bundle","type":"searchset","entry":[
                  {"resource":{"resourceType":"Patient","id":"p3"}}]}
                """);
          }
          return new StubResponse(
              200,
              "application/fhir+json",
              """
              {"resourceType":"Bundle","type":"searchset",
               "link":[{"relation":"next","url":"http://blaze.internal:9999/fhir?offset=page2"}],
               "entry":[{"resource":{"resourceType":"Patient","id":"p1"}},
                        {"resource":{"resourceType":"Patient","id":"p2"}}]}
              """);
        };

    List<Resource> resources = store.fetchAllResources("Patient", List.of());

    assertEquals(
        List.of("p1", "p2", "p3"), resources.stream().map(r -> ((Patient) r).getIdPart()).toList());
    assertEquals(2, requests.size());
    RecordedRequest page2 = requests.get(1);
    assertEquals("/fhir", page2.path(), "next link must be rewritten to the configured server");
    assertEquals("offset=page2", page2.query());
    assertEquals(
        "handling=lenient",
        requests.get(0).prefer(),
        "search must request lenient handling from the server");
  }

  @Test
  void fetchAllResources_withElementsSubset_shouldRequestElementsAndSkipEntriesWithoutResource() {
    initialize();
    responder =
        req -> {
          if ("offset=page2".equals(req.query())) {
            return new StubResponse(
                200,
                "application/fhir+json",
                """
                {"resourceType":"Bundle","type":"searchset","entry":[
                  {"link":[{"relation":"complete","url":"http://x/Patient/p3"}]}]}
                """);
          }
          return new StubResponse(
              200,
              "application/fhir+json",
              """
              {"resourceType":"Bundle","type":"searchset",
               "link":[{"relation":"next","url":"http://blaze.internal:9999/fhir?offset=page2"}],
               "entry":[{"resource":{"resourceType":"Patient","id":"p1"}}]}
              """);
        };

    List<Resource> resources = store.fetchAllResources("Patient", List.of("id", "identifier"));

    assertEquals(List.of("p1"), resources.stream().map(Resource::getIdPart).toList());
    assertEquals(2, requests.size());
    assertTrue(
        requests.get(0).query().matches("(^|.*&)_elements=[^&]*identifier.*"),
        "elements subset must be requested via _elements");
  }

  @Test
  void fetchAllResources_whenElementsIsNull_shouldNotSendElementsParam() {
    initialize();
    routes.put(
        "GET /fhir/Condition", "{\"resourceType\":\"Bundle\",\"type\":\"searchset\",\"entry\":[]}");

    List<Resource> resources = store.fetchAllResources("Condition", null);

    assertTrue(resources.isEmpty());
    RecordedRequest request = onlyRequest();
    assertTrue(
        request.query() == null || !request.query().contains("_elements"),
        "no _elements param expected when elements list is null");
  }

  @Test
  void fetchAllResources_whenServerError_shouldThrowWithResourceTypeInMessage() {
    initialize();
    responder = req -> new StubResponse(500, "application/fhir+json", "boom");

    RuntimeException error =
        assertThrows(RuntimeException.class, () -> store.fetchAllResources("Patient", List.of()));
    assertTrue(error.getMessage().contains("Error fetching resources of type Patient"));
  }

  @Test
  void postResource_whenCreated_shouldReturnServerBodyAndSendJsonWithBasicAuth() {
    initialize();
    routes.put("POST /fhir/Library", "{\"resourceType\":\"Library\",\"id\":\"lib-1\"}");
    JSONObject library = new JSONObject().put("resourceType", "Library").put("status", "active");

    JSONObject created = store.postResource("Library", library);

    assertEquals("lib-1", created.getString("id"));
    RecordedRequest request = onlyRequest();
    assertEquals("POST", request.method());
    assertEquals(EXPECTED_BASIC_AUTH, request.authorization());
    assertEquals("active", new JSONObject(request.body()).getString("status"));
  }

  @Test
  void postResource_whenBadRequest_shouldThrowWithHttpStatusCode() {
    initialize();
    responder = req -> new StubResponse(400, "application/json", "{\"issue\":\"bad\"}");

    RuntimeException error =
        assertThrows(
            RuntimeException.class,
            () -> store.postResource("Library", new JSONObject().put("resourceType", "Library")));
    assertTrue(error.getMessage().contains("HTTP error: 400"));
  }

  @Test
  void evaluateMeasure_shouldRequestEvaluateWithPeriodBoundsAndReturnReport() {
    initialize();
    routes.put(
        "GET /fhir/Measure/m1/$evaluate-measure",
        "{\"resourceType\":\"MeasureReport\",\"id\":\"mr-1\"}");

    JSONObject report = store.evaluateMeasure("m1");

    assertEquals("mr-1", report.getString("id"));
    RecordedRequest request = onlyRequest();
    assertEquals("periodStart=2000&periodEnd=2030", request.query());
  }

  @Test
  void evaluateMeasure_whenForbidden_shouldThrowWithHttpStatusCode() {
    initialize();
    responder = req -> new StubResponse(403, "application/json", "{}");

    RuntimeException error =
        assertThrows(RuntimeException.class, () -> store.evaluateMeasure("m1"));
    assertTrue(error.getMessage().contains("HTTP error: 403"));
  }

  @Test
  void evaluateMeasureList_shouldPostSubjectListParametersAndReturnReport() {
    initialize();
    routes.put(
        "POST /fhir/Measure/m1/$evaluate-measure",
        "{\"resourceType\":\"MeasureReport\",\"id\":\"mr-2\"}");

    JSONObject report = store.evaluateMeasureList("m1");

    assertEquals("mr-2", report.getString("id"));
    RecordedRequest request = onlyRequest();
    JSONObject payload = new JSONObject(request.body());
    assertEquals("Parameters", payload.getString("resourceType"));
    List<String> names = new java.util.ArrayList<>();
    payload.getJSONArray("parameter").forEach(p -> names.add(((JSONObject) p).getString("name")));
    assertTrue(names.containsAll(List.of("periodStart", "periodEnd", "reportType")));
    assertTrue(request.body().contains("subject-list"));
  }

  @Test
  void getPatientList_shouldFetchListResourceAndWrapHttpErrors() {
    initialize();
    routes.put(
        "GET /fhir/List/l1",
        "{\"resourceType\":\"List\",\"entry\":[{\"item\":{\"reference\":\"Patient/p1\"}}]}");

    JSONObject list = store.getPatientList("l1");

    assertEquals("List", list.getString("resourceType"));
    assertEquals("/fhir/List/l1", onlyRequest().path());

    responder = req -> new StubResponse(404, "application/json", "{}");
    RuntimeException error = assertThrows(RuntimeException.class, () -> store.getPatientList("l2"));
    assertTrue(error.getMessage().contains("HTTP error: 404"));
  }

  @Test
  void getPatientEverything_shouldCallEverythingOperationAndDelegateGetEntity() throws Exception {
    initialize();
    routes.put(
        "GET /fhir/Patient/p1/$everything",
        "{\"resourceType\":\"Bundle\",\"type\":\"searchset\",\"total\":2}");

    JSONObject everything = store.getPatientEverything("p1");
    JSONObject viaEntity = store.getEntity("Patient", "p1");

    assertEquals(2, everything.getInt("total"));
    assertEquals(2, viaEntity.getInt("total"));
    assertEquals(2, requests.size());
    assertTrue(requests.stream().allMatch(r -> "/fhir/Patient/p1/$everything".equals(r.path())));
  }

  @Test
  void getPatientEverything_whenUpstreamReturns404_shouldReturnNull() throws Exception {
    initialize();
    responder = req -> new StubResponse(404, "application/json", "{}");

    assertNull(store.getPatientEverything("p1"));
    assertNull(store.getEntity("Patient", "p1"));
  }

  @Test
  void getPatientEverything_whenUpstreamReturnsOtherClientError_shouldThrow() {
    initialize();
    responder = req -> new StubResponse(403, "application/json", "{}");

    RuntimeException error =
        assertThrows(RuntimeException.class, () -> store.getPatientEverything("p1"));
    assertTrue(error.getMessage().contains("HTTP error: 403"));
  }

  @Test
  void getPatientEverything_whenUpstreamReturnsServerError_shouldPropagate() {
    initialize();
    responder = req -> new StubResponse(500, "application/json", "boom");

    assertThrows(RuntimeException.class, () -> store.getPatientEverything("p1"));
  }

  @Test
  void createLibrary_shouldEmbedBase64CqlUnderUrnUuidUrl() {
    JSONObject library = store.createLibrary("lib-42", "Y3FsIGRhdGE=");

    assertEquals("Library", library.getString("resourceType"));
    assertEquals("urn:uuid:lib-42", library.getString("url"));
    assertEquals(
        "text/cql", library.getJSONArray("content").getJSONObject(0).getString("contentType"));
    assertEquals(
        "Y3FsIGRhdGE=", library.getJSONArray("content").getJSONObject(0).getString("data"));
  }

  @Test
  void createMeasure_shouldReferenceLibraryAndApplySubjectTypeWithCohortScoring() {
    JSONObject measure = store.createMeasure("meas-1", "lib-42", "Specimen");

    assertEquals("Measure", measure.getString("resourceType"));
    assertEquals("urn:uuid:meas-1", measure.getString("url"));
    assertEquals("urn:uuid:lib-42", measure.getJSONArray("library").getString(0));
    assertEquals(
        "Specimen",
        measure
            .getJSONObject("subjectCodeableConcept")
            .getJSONArray("coding")
            .getJSONObject(0)
            .getString("code"));
    assertEquals(
        "cohort",
        measure.getJSONObject("scoring").getJSONArray("coding").getJSONObject(0).getString("code"));
    JSONObject population =
        measure.getJSONArray("group").getJSONObject(0).getJSONArray("population").getJSONObject(0);
    assertEquals(
        "initial-population",
        population.getJSONObject("code").getJSONArray("coding").getJSONObject(0).getString("code"));
    assertEquals(
        "InInitialPopulation", population.getJSONObject("criteria").getString("expression"));
    assertNotNull(measure.getString("status"));
  }
}
