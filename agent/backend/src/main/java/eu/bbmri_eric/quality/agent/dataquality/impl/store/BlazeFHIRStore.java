package eu.bbmri_eric.quality.agent.dataquality.impl.store;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.parser.LenientErrorHandler;
import ca.uhn.fhir.rest.api.SummaryEnum;
import ca.uhn.fhir.rest.client.api.IGenericClient;
import ca.uhn.fhir.rest.client.api.ServerValidationModeEnum;
import ca.uhn.fhir.rest.client.interceptor.BasicAuthInterceptor;
import ca.uhn.fhir.rest.gclient.IQuery;
import eu.bbmri_eric.quality.agent.dataquality.DataStore;
import eu.bbmri_eric.quality.agent.dataquality.FHIRServer;
import eu.bbmri_eric.quality.agent.dataquality.dto.DatabaseHealthDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ResultDTO;
import eu.bbmri_eric.quality.agent.dataquality.impl.FhirCqlQueryExecutor;
import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import eu.bbmri_eric.quality.agent.settings.event.SettingsUpdatedEvent;
import java.net.ProxySelector;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.net.ssl.SSLContext;
import org.apache.http.conn.ssl.NoopHostnameVerifier;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.SystemDefaultRoutePlanner;
import org.apache.http.ssl.SSLContexts;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Resource;
import org.hl7.fhir.r4.model.Specimen;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

class BlazeFHIRStore implements FHIRServer {
  private static final Logger log = LoggerFactory.getLogger(BlazeFHIRStore.class);
  private final RestTemplateBuilder restTemplateBuilder;
  private final HttpHeaders headers;
  private final FhirContext ctx;
  private volatile IGenericClient client;
  private volatile RestTemplate restTemplate;
  private volatile String fhirUrl;

  BlazeFHIRStore(RestTemplateBuilder restTemplateBuilder) {
    this.restTemplateBuilder = restTemplateBuilder;

    this.ctx =
        FhirContext.forR4()
            .setParserErrorHandler(new LenientErrorHandler().setErrorOnInvalidValue(false));
    ctx.getRestfulClientFactory().setServerValidationMode(ServerValidationModeEnum.NEVER);

    try {
      SSLContext sslContext =
          SSLContexts.custom().loadTrustMaterial(null, (chain, authType) -> true).build();

      SSLConnectionSocketFactory socketFactory =
          new SSLConnectionSocketFactory(sslContext, NoopHostnameVerifier.INSTANCE);

      CloseableHttpClient httpClient =
          HttpClients.custom()
              .setSSLSocketFactory(socketFactory)
              .setRoutePlanner(new SystemDefaultRoutePlanner(ProxySelector.getDefault()))
              .build();

      ctx.getRestfulClientFactory().setHttpClient(httpClient);

    } catch (NoSuchAlgorithmException | KeyStoreException | KeyManagementException e) {
      log.error("Failed to create SSL context for FHIR client", e);
      throw new RuntimeException(e);
    }

    headers = new HttpHeaders();
    headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
  }

  private static JSONArray getJsonArray() {
    JSONArray group = new JSONArray();
    JSONObject groupEntry = new JSONObject();
    JSONArray population = new JSONArray();
    JSONObject populationEntry = new JSONObject();
    JSONObject populationCode = new JSONObject();
    JSONArray populationCoding = new JSONArray();
    JSONObject populationCodingEntry = new JSONObject();
    populationCodingEntry.put("system", "http://terminology.hl7.org/CodeSystem/measure-population");
    populationCodingEntry.put("code", "initial-population");
    populationCoding.put(populationCodingEntry);
    populationCode.put("coding", populationCoding);
    populationEntry.put("code", populationCode);
    JSONObject criteria = new JSONObject();
    criteria.put("language", "text/cql-identifier");
    criteria.put("expression", "InInitialPopulation");
    populationEntry.put("criteria", criteria);
    population.put(populationEntry);
    groupEntry.put("population", population);
    group.put(groupEntry);
    return group;
  }

  @EventListener
  public void onSettingsUpdated(SettingsUpdatedEvent event) {
    log.debug("Settings updated, reinitializing FHIR clients");
    if (Objects.equals(event.getSettings().getDatabaseType(), DatabaseType.FHIR)) {
      initializeClients(event.getSettings());
    }
  }

  private synchronized void initializeClients(SettingsDTO settings) {

    String decodedPassword = new String(Base64.getDecoder().decode(settings.getFhirPassword()));

    IGenericClient newClient = ctx.newRestfulGenericClient(settings.getFhirUrl());
    BasicAuthInterceptor newAuthInterceptor =
        new BasicAuthInterceptor(settings.getFhirUsername(), decodedPassword);
    newClient.registerInterceptor(newAuthInterceptor);

    RestTemplate newRestTemplate = createRestTemplate(settings.getFhirUsername(), decodedPassword);

    this.client = newClient;
    this.restTemplate = newRestTemplate;
    this.fhirUrl = settings.getFhirUrl();

    log.debug("FHIR clients reinitialized with URL: {}", settings.getFhirUrl());
  }

  private String getFhirUrl() {
    if (fhirUrl == null) {
      throw new IllegalStateException("FHIR clients not initialized. Waiting for settings event.");
    }
    return fhirUrl;
  }

  private RestTemplate createRestTemplate(String username, String password) {
    try {
      SSLContext sslContext =
          org.apache.hc.core5.ssl.SSLContextBuilder.create()
              .loadTrustMaterial(null, (chain, authType) -> true)
              .build();

      org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory csf =
          new org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory(
              sslContext, org.apache.hc.client5.http.ssl.NoopHostnameVerifier.INSTANCE);

      org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager connectionManager =
          org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder.create()
              .setSSLSocketFactory(csf)
              .build();

      org.apache.hc.client5.http.impl.classic.CloseableHttpClient httpClient =
          org.apache.hc.client5.http.impl.classic.HttpClients.custom()
              .setConnectionManager(connectionManager)
              .setRoutePlanner(
                  new org.apache.hc.client5.http.impl.routing.SystemDefaultRoutePlanner(
                      null, ProxySelector.getDefault()))
              .build();

      HttpComponentsClientHttpRequestFactory requestFactory =
          new HttpComponentsClientHttpRequestFactory();
      requestFactory.setHttpClient(httpClient);

      return restTemplateBuilder
          .requestFactory(() -> requestFactory)
          .basicAuthentication(username, password)
          .build();

    } catch (Exception e) {
      log.warn("Failed to create SSL-configured RestTemplate, falling back to default", e);
      return restTemplateBuilder.basicAuthentication(username, password).build();
    }
  }

  public JSONObject libraryTemplate() {
    JSONObject library = new JSONObject();
    library.put("resourceType", "Library");
    library.put("status", "active");

    JSONObject type = new JSONObject();
    JSONArray coding = new JSONArray();
    JSONObject codingEntry = new JSONObject();
    codingEntry.put("system", "http://terminology.hl7.org/CodeSystem/library-type");
    codingEntry.put("code", "logic-library");
    coding.put(codingEntry);
    type.put("coding", coding);
    library.put("type", type);

    JSONArray content = new JSONArray();
    JSONObject contentEntry = new JSONObject();
    contentEntry.put("contentType", "text/cql");
    content.put(contentEntry);
    library.put("content", content);

    return library;
  }

  public JSONObject measureTemplate() {
    JSONObject measure = new JSONObject();
    measure.put("resourceType", "Measure");
    measure.put("status", "active");

    JSONObject subjectCodeableConcept = new JSONObject();
    JSONArray subjectCoding = new JSONArray();
    JSONObject subjectCodingEntry = new JSONObject();
    subjectCodingEntry.put("system", "http://hl7.org/fhir/resource-types");
    subjectCodingEntry.put("code", "Patient");
    subjectCoding.put(subjectCodingEntry);
    subjectCodeableConcept.put("coding", subjectCoding);
    measure.put("subjectCodeableConcept", subjectCodeableConcept);

    JSONObject scoring = new JSONObject();
    JSONArray scoringCoding = new JSONArray();
    JSONObject scoringCodingEntry = new JSONObject();
    scoringCodingEntry.put("system", "http://terminology.hl7.org/CodeSystem/measure-scoring");
    scoringCodingEntry.put("code", "cohort");
    scoringCoding.put(scoringCodingEntry);
    scoring.put("coding", scoringCoding);
    measure.put("scoring", scoring);

    JSONArray group = getJsonArray();
    measure.put("group", group);

    return measure;
  }

  public JSONObject createLibrary(String libraryUri, String cqlData) {
    JSONObject library = libraryTemplate();
    library.put("url", "urn:uuid:" + libraryUri);
    library.getJSONArray("content").getJSONObject(0).put("data", cqlData);
    return library;
  }

  public JSONObject createMeasure(String measureUri, String libraryUri, String subjectType) {
    JSONObject measure = measureTemplate();
    measure.put("url", "urn:uuid:" + measureUri);
    JSONArray libraryArray = new JSONArray();
    libraryArray.put("urn:uuid:" + libraryUri);
    measure.put("library", libraryArray);
    measure
        .getJSONObject("subjectCodeableConcept")
        .getJSONArray("coding")
        .getJSONObject(0)
        .put("code", subjectType);
    return measure;
  }

  public JSONObject postResource(String resourceType, JSONObject resource) {
    HttpEntity<String> entity = new HttpEntity<>(resource.toString(), headers);
    String url = getFhirUrl() + "/" + resourceType;
    try {
      ResponseEntity<String> response =
          restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
      log.debug(
          "Posted {} resource to FHIR server, received status: {}",
          resourceType,
          response.getStatusCode());
      return new JSONObject(response.getBody());
    } catch (HttpClientErrorException e) {
      log.warn("Failed to post {} resource to FHIR server: {}", resourceType, e.getStatusCode());
      throw new RuntimeException("HTTP error: " + e.getStatusCode(), e);
    }
  }

  public JSONObject evaluateMeasure(String measureId) {
    String url =
        getFhirUrl()
            + "/Measure/"
            + measureId
            + "/$evaluate-measure?periodStart=2000&periodEnd=2030";
    try {
      log.debug("Evaluating measure {} on FHIR server", measureId);
      ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
      return new JSONObject(response.getBody());
    } catch (HttpClientErrorException e) {
      log.warn("Failed to evaluate measure {} on FHIR server: {}", measureId, e.getStatusCode());
      throw new RuntimeException("HTTP error: " + e.getStatusCode(), e);
    }
  }

  public JSONObject evaluateMeasureList(String measureId) {
    JSONObject payload = new JSONObject();
    payload.put("resourceType", "Parameters");
    JSONArray parameters = new JSONArray();
    JSONObject param1 = new JSONObject();
    param1.put("name", "periodStart");
    param1.put("valueDate", "2000");
    JSONObject param2 = new JSONObject();
    param2.put("name", "periodEnd");
    param2.put("valueDate", "2030");
    JSONObject param3 = new JSONObject();
    param3.put("name", "reportType");
    param3.put("valueCode", "subject-list");
    parameters.put(param1);
    parameters.put(param2);
    parameters.put(param3);
    payload.put("parameter", parameters);

    HttpEntity<String> entity = new HttpEntity<>(payload.toString(), headers);

    try {
      log.debug("Evaluating measure {} with subject-list on FHIR server", measureId);
      ResponseEntity<String> response =
          restTemplate.exchange(
              getFhirUrl() + "/Measure/" + measureId + "/$evaluate-measure",
              HttpMethod.POST,
              entity,
              String.class);
      return new JSONObject(response.getBody());
    } catch (HttpClientErrorException e) {
      log.warn("Failed to evaluate measure {} with subject-list: {}", measureId, e.getStatusCode());
      throw new RuntimeException("HTTP error: " + e.getStatusCode(), e);
    }
  }

  public JSONObject getPatientList(String listId) {
    String url = getFhirUrl() + "/List/" + listId;
    try {
      log.debug("Fetching patient list {} from FHIR server", listId);
      ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
      return new JSONObject(response.getBody());
    } catch (HttpClientErrorException e) {
      log.warn("Failed to fetch patient list {} from FHIR server: {}", listId, e.getStatusCode());
      throw new RuntimeException("HTTP error: " + e.getStatusCode(), e);
    }
  }

  public JSONObject getPatientEverything(String patientId) {
    String url = getFhirUrl() + "/Patient/" + patientId + "/$everything";
    try {
      log.debug("Fetching everything for patient {} from FHIR server", patientId);
      ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
      return new JSONObject(response.getBody());
    } catch (HttpClientErrorException e) {
      log.warn(
          "Failed to fetch everything for patient {} from FHIR server: {}",
          patientId,
          e.getStatusCode());
      throw new RuntimeException("HTTP error: " + e.getStatusCode(), e);
    }
  }

  @Override
  public Integer countResources(String resourceType) {
    try {
      Bundle bundle =
          client
              .search()
              .forResource(resourceType)
              .summaryMode(SummaryEnum.COUNT)
              .returnBundle(Bundle.class)
              .execute();

      return bundle.getTotal();
    } catch (Exception e) {
      log.error("Failed to count resources of type: {}", resourceType, e);
      return null;
    }
  }

  @Override
  public List<Resource> fetchAllResources(String resourceType, List<String> elements) {
    List<Resource> resources = new ArrayList<>();
    forEachResource(resourceType, elements, resources::add);
    return resources;
  }

  void forEachResource(String resourceType, List<String> elements, Consumer<Resource> action) {
    try {

      IQuery<Bundle> query =
          client
              .<Bundle>search()
              .forResource(resourceType)
              .withAdditionalHeader("Prefer", "handling=lenient"); // Request lenient validation
      if (elements != null && !elements.isEmpty()) {
        query = query.elementsSubset(elements.toArray(String[]::new));
      }
      Bundle bundle = query.returnBundle(Bundle.class).execute();

      while (bundle != null) {
        for (Bundle.BundleEntryComponent entry : bundle.getEntry()) {
          Resource resource = entry.getResource();
          if (resource != null) {
            action.accept(resource);
          }
        }

        if (bundle.getLink(Bundle.LINK_NEXT) != null) {
          String nextUrl = bundle.getLink(Bundle.LINK_NEXT).getUrl();
          int fhirIndex = nextUrl.indexOf("/fhir");
          if (fhirIndex != -1) {
            String suffix = nextUrl.substring(fhirIndex + "/fhir".length());
            nextUrl = getFhirUrl() + suffix;
          }
          bundle = client.loadPage().byUrl(nextUrl).andReturnBundle(Bundle.class).execute();
        } else {
          bundle = null;
        }
      }
    } catch (Exception e) {
      log.warn("Error fetching resources of type {}: {}", resourceType, e.getMessage(), e);
      throw new RuntimeException(
          "Error fetching resources of type " + resourceType + ": " + e.getMessage(), e);
    }
  }

  @Override
  public JSONObject getEntity(String entityType, String id) throws Exception {
    return getPatientEverything(id);
  }

  public JSONObject checkHealth() {
    JSONObject healthStatus = new JSONObject();
    try {
      restTemplate.getForEntity(getFhirUrl() + "/metadata", String.class);
      healthStatus.put("status", "UP");
      healthStatus.put("details", JSONObject.NULL);
    } catch (Exception e) {
      healthStatus.put("status", "DOWN");
      JSONObject details = new JSONObject();
      details.put("error", e.getMessage());
      healthStatus.put("details", details);
    }
    return healthStatus;
  }

  @Override
  public Integer countPatients() {
    return countResources("Patient");
  }

  @Override
  public Integer countSecondaryEntities() {
    try {
      Map<String, Integer> counts = new HashMap<>();
      forEachResource("Specimen", List.of("id", "subject"), r -> addSpecimen(counts, r));
      return counts.values().stream().mapToInt(Integer::intValue).sum();
    } catch (Exception e) {
      log.error("Failed to count secondary entities in FHIR store: {}", e.getMessage(), e);
      return null;
    }
  }

  /**
   * Adds a specimen to per-subject counts, capping each subject's contribution at {@link
   * DataStore#SECONDARY_ENTITY_SENSITIVITY}; specimens without an attributable subject are skipped.
   * References are keyed by their id part so different reference forms of one subject cannot split
   * into separate buckets.
   */
  static void addSpecimen(Map<String, Integer> countsBySubject, Resource specimen) {
    String subjectId = ((Specimen) specimen).getSubject().getReferenceElement().getIdPart();
    if (subjectId == null || subjectId.isBlank()) {
      return;
    }
    countsBySubject.merge(
        subjectId, 1, (a, b) -> Math.min(a + b, DataStore.SECONDARY_ENTITY_SENSITIVITY));
  }

  @Override
  public ResultDTO executeQuery(String query) {
    return FhirCqlQueryExecutor.execute(this, query);
  }

  @Override
  public DatabaseHealthDTO checkHealthV2() {
    return null;
  }
}
