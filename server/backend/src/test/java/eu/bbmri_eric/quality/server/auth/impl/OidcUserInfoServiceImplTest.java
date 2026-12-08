package eu.bbmri_eric.quality.server.auth.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import eu.bbmri_eric.quality.server.auth.dto.OidcUserInfo;
import eu.bbmri_eric.quality.server.setting.OidcIssuerProvider;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OidcUserInfoServiceImplTest {

  private static final String DISCOVERY_PATH = "/.well-known/openid-configuration";
  private static final String USERINFO_PATH = "/connect/userinfo";
  private static final String USERINFO_JSON =
      """
      {"sub":"user-1","preferred_username":"u1","name":"U One","email":"u1@example.test",\
      "given_name":"U","family_name":"One"}""";

  private StubOidcServer oidcServer;
  private OidcIssuerProvider oidcIssuerProvider;
  private OidcUserInfoServiceImpl service;

  @BeforeEach
  void setUp() throws IOException {
    oidcServer = new StubOidcServer();
    oidcIssuerProvider = mock(OidcIssuerProvider.class);
    service = new OidcUserInfoServiceImpl(oidcIssuerProvider);
  }

  @AfterEach
  void tearDown() {
    oidcServer.stop();
  }

  private void serveDefaultOidc() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn(oidcServer.baseUrl() + "/");
    oidcServer.respond(
        DISCOVERY_PATH,
        200,
        "{\"userinfo_endpoint\":\"" + oidcServer.baseUrl() + USERINFO_PATH + "\"}");
    oidcServer.respond(USERINFO_PATH, 200, USERINFO_JSON);
  }

  @Test
  void fetchUserInfo_withValidToken_returnsMappedUserinfoAndSendsBearerToken() {
    serveDefaultOidc();

    OidcUserInfo userInfo = service.fetchUserInfo("access-token");

    assertNotNull(userInfo);
    assertEquals("user-1", userInfo.subject());
    assertEquals("u1", userInfo.preferredUsername());
    assertEquals("U One", userInfo.name());
    assertEquals("u1@example.test", userInfo.email());
    assertEquals("U One", userInfo.getFullName());
    assertEquals(
        List.of(DISCOVERY_PATH, USERINFO_PATH),
        oidcServer.recordedRequests().stream().map(RecordedRequest::path).toList());
    assertEquals("Bearer access-token", oidcServer.lastRequestOn(USERINFO_PATH).authorization());
  }

  @Test
  void fetchUserInfo_secondCallWithSameToken_isServedFromCache() {
    serveDefaultOidc();

    OidcUserInfo first = service.fetchUserInfo("access-token");
    OidcUserInfo second = service.fetchUserInfo("access-token");

    assertEquals(first, second);
    assertEquals(1, oidcServer.countRequestsOn(USERINFO_PATH));
    assertEquals(1, oidcServer.countRequestsOn(DISCOVERY_PATH));
  }

  @Test
  void fetchUserInfo_withDifferentToken_fetchesAgain() {
    serveDefaultOidc();

    service.fetchUserInfo("token-a");
    service.fetchUserInfo("token-b");

    assertEquals(2, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_withNullToken_returnsNullWithoutCallingUserinfo() {
    serveDefaultOidc();

    assertNull(service.fetchUserInfo(null));

    assertEquals(0, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_withBlankToken_returnsNullWithoutCallingUserinfo() {
    serveDefaultOidc();

    assertNull(service.fetchUserInfo("   "));

    assertEquals(0, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_whenUserinfoReturnsUnauthorized_returnsNullAndDoesNotCache() {
    serveDefaultOidc();
    oidcServer.respond(USERINFO_PATH, 401, "{\"error\":\"invalid_token\"}");

    assertNull(service.fetchUserInfo("expired-token"));
    assertNull(service.fetchUserInfo("expired-token"));

    assertEquals(2, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_whenUserinfoReturnsServerError_returnsNull() {
    serveDefaultOidc();
    oidcServer.respond(USERINFO_PATH, 500, "boom");

    assertNull(service.fetchUserInfo("access-token"));
  }

  @Test
  void fetchUserInfo_whenDiscoveryHasNoUserinfoEndpoint_returnsNull() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn(oidcServer.baseUrl());
    oidcServer.respond(DISCOVERY_PATH, 200, "{\"issuer\":\"https://other.test\"}");

    assertNull(service.fetchUserInfo("access-token"));

    assertEquals(0, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_whenDiscoveryNotFound_returnsNull() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn(oidcServer.baseUrl());
    oidcServer.respond(DISCOVERY_PATH, 404, "not found");

    assertNull(service.fetchUserInfo("access-token"));

    assertEquals(0, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  @Test
  void fetchUserInfo_whenIssuerNotConfigured_returnsNullWithoutDiscovery() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn("  ");

    assertNull(service.fetchUserInfo("access-token"));

    assertEquals(0, oidcServer.recordedRequests().size());
  }

  @Test
  void fetchUserInfo_repeatedCallsWithUnavailableOidc_loadIssuerOnlyOnce() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn(null);

    assertNull(service.fetchUserInfo("access-token"));
    assertNull(service.fetchUserInfo("access-token"));

    verify(oidcIssuerProvider, times(1)).getIssuerUri();
  }

  @Test
  void reinitializeUserInfoEndpoint_afterIssuerChange_usesNewEndpointAndClearsCache()
      throws IOException {
    serveDefaultOidc();
    assertNotNull(service.fetchUserInfo("access-token"));

    try (StubOidcServer newServer = new StubOidcServer()) {
      when(oidcIssuerProvider.getIssuerUri()).thenReturn(newServer.baseUrl());
      newServer.respond(
          DISCOVERY_PATH,
          200,
          "{\"userinfo_endpoint\":\"" + newServer.baseUrl() + USERINFO_PATH + "\"}");
      newServer.respond(USERINFO_PATH, 200, USERINFO_JSON);

      service.reinitializeUserInfoEndpoint();
      OidcUserInfo userInfo = service.fetchUserInfo("access-token");

      assertNotNull(userInfo);
      assertEquals(1, newServer.countRequestsOn(DISCOVERY_PATH));
      assertEquals(1, newServer.countRequestsOn(USERINFO_PATH));
      assertEquals(1, oidcServer.countRequestsOn(USERINFO_PATH));
    }
  }

  @Test
  void reinitializeUserInfoEndpoint_withOidcDisabled_stopsUsingStaleEndpoint() {
    serveDefaultOidc();
    assertNotNull(service.fetchUserInfo("access-token"));

    when(oidcIssuerProvider.getIssuerUri()).thenReturn(null);

    service.reinitializeUserInfoEndpoint();

    assertNull(service.fetchUserInfo("access-token"));
    assertEquals(1, oidcServer.countRequestsOn(USERINFO_PATH));
  }

  private record RecordedRequest(String path, String authorization) {}

  private static final class StubOidcServer implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, int[]> statusByPath = new HashMap<>();
    private final Map<String, String> bodyByPath = new HashMap<>();
    private final List<RecordedRequest> requests = new ArrayList<>();

    private StubOidcServer() throws IOException {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext(
          "/",
          exchange -> {
            String path = exchange.getRequestURI().getPath();
            synchronized (requests) {
              requests.add(
                  new RecordedRequest(
                      path, exchange.getRequestHeaders().getFirst("Authorization")));
            }
            int status = statusByPath.getOrDefault(path, new int[] {404})[0];
            String body = bodyByPath.getOrDefault(path, "not found");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
              out.write(bytes);
            }
          });
      server.start();
    }

    private String baseUrl() {
      return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void respond(String path, int status, String body) {
      statusByPath.put(path, new int[] {status});
      bodyByPath.put(path, body);
    }

    private List<RecordedRequest> recordedRequests() {
      synchronized (requests) {
        return List.copyOf(requests);
      }
    }

    private RecordedRequest lastRequestOn(String path) {
      return recordedRequests().reversed().stream()
          .filter(r -> r.path().equals(path))
          .findFirst()
          .orElseThrow(() -> new AssertionError("no request recorded for " + path));
    }

    private int countRequestsOn(String path) {
      return (int) recordedRequests().stream().filter(r -> r.path().equals(path)).count();
    }

    private void stop() {
      server.stop(0);
    }

    @Override
    public void close() {
      stop();
    }
  }
}
