package eu.bbmri_eric.quality.server.setting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class OidcDiscoveryServiceImplTest {

  private static final String WELL_KNOWN = "/.well-known/openid-configuration";

  private StubServer server;
  private OidcDiscoveryServiceImpl service;

  @BeforeEach
  void setUp() throws Exception {
    server = new StubServer();
    service = new OidcDiscoveryServiceImpl(JsonMapper.builder().build());
  }

  @AfterEach
  void tearDown() {
    server.stop();
  }

  @Test
  void fetchDiscoveryDocument_withValidDocument_returnsParsedEndpoints() {
    server.respond(
        WELL_KNOWN,
        200,
        """
        {"issuer":"%1$s","authorization_endpoint":"%1$s/connect/authorize",\
        "token_endpoint":"%1$s/connect/token","end_session_endpoint":"%1$s/connect/endsession",\
        "jwks_uri":"%1$s/.well-known/jwks","userinfo_endpoint":"%1$s/connect/userinfo"}\
        """
            .formatted(server.baseUrl()));

    OidcDiscoveryDTO dto = service.fetchDiscoveryDocument(server.baseUrl());

    assertNotNull(dto);
    assertEquals(server.baseUrl(), dto.getIssuer());
    assertEquals(server.baseUrl() + "/connect/authorize", dto.getAuthorizationEndpoint());
    assertEquals(server.baseUrl() + "/connect/token", dto.getTokenEndpoint());
    assertEquals(server.baseUrl() + "/connect/endsession", dto.getEndSessionEndpoint());
    assertEquals(server.baseUrl() + "/.well-known/jwks", dto.getJwksUri());
    assertEquals(server.baseUrl() + "/connect/userinfo", dto.getUserInfoEndpoint());
    assertEquals(List.of(WELL_KNOWN), server.requestedPaths());
  }

  @Test
  void fetchDiscoveryDocument_withTrailingSlashes_requestsNormalizedUrl() {
    server.respond(WELL_KNOWN, 200, "{\"issuer\":\"" + server.baseUrl() + "\"}");

    assertNotNull(service.fetchDiscoveryDocument(server.baseUrl() + "///"));

    assertEquals(List.of(WELL_KNOWN), server.requestedPaths());
  }

  @Test
  void fetchDiscoveryDocument_withNullIssuer_returnsNullWithoutRequest() {
    assertNull(service.fetchDiscoveryDocument(null));

    assertEquals(List.of(), server.requestedPaths());
  }

  @Test
  void fetchDiscoveryDocument_withBlankIssuer_returnsNullWithoutRequest() {
    assertNull(service.fetchDiscoveryDocument("   "));

    assertEquals(List.of(), server.requestedPaths());
  }

  @Test
  void fetchDiscoveryDocument_whenEndpointReturnsNotFound_returnsNull() {
    server.respond(WELL_KNOWN, 404, "not found");

    assertNull(service.fetchDiscoveryDocument(server.baseUrl()));
  }

  @Test
  void fetchDiscoveryDocument_whenDocumentIsMalformed_returnsNull() {
    server.respond(WELL_KNOWN, 200, "this is not json {{{");

    assertNull(service.fetchDiscoveryDocument(server.baseUrl()));
  }

  @Test
  void fetchDiscoveryDocument_whenHostUnreachable_returnsNull() throws Exception {
    int closedPort = closedPort();

    assertNull(service.fetchDiscoveryDocument("http://127.0.0.1:" + closedPort));
  }

  private static int closedPort() throws Exception {
    try (var socket = new java.net.ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }

  private static final class StubServer {

    private final HttpServer httpServer;
    private final Map<String, int[]> statusByPath = new HashMap<>();
    private final Map<String, String> bodyByPath = new HashMap<>();
    private final List<String> paths = new ArrayList<>();

    private StubServer() throws Exception {
      httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      httpServer.createContext(
          "/",
          exchange -> {
            String path = exchange.getRequestURI().getPath();
            synchronized (paths) {
              paths.add(path);
            }
            int status = statusByPath.getOrDefault(path, new int[] {404})[0];
            byte[] bytes =
                bodyByPath.getOrDefault(path, "not found").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var out = exchange.getResponseBody()) {
              out.write(bytes);
            }
          });
      httpServer.start();
    }

    private String baseUrl() {
      return "http://127.0.0.1:" + httpServer.getAddress().getPort();
    }

    private void respond(String path, int status, String body) {
      statusByPath.put(path, new int[] {status});
      bodyByPath.put(path, body);
    }

    private List<String> requestedPaths() {
      synchronized (paths) {
        return List.copyOf(paths);
      }
    }

    private void stop() {
      httpServer.stop(0);
    }
  }
}
