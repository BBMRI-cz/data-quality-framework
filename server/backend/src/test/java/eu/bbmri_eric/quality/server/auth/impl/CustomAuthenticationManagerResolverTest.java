package eu.bbmri_eric.quality.server.auth.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;
import eu.bbmri_eric.quality.server.setting.OidcIssuerProvider;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Unit tests for CustomAuthenticationManagerResolver. */
@ExtendWith(MockitoExtension.class)
class CustomAuthenticationManagerResolverTest {

  @Mock private JwtUtilImpl jwtUtil;

  @Mock private JwtAuthenticationConverter jwtAuthenticationConverter;

  @Mock private UserDetailsService userDetailsService;

  @Mock private HttpServletRequest request;

  @Mock private OidcIssuerProvider oidcIssuerProvider;

  private CustomAuthenticationManagerResolver resolver;
  private static final String INTERNAL_ISSUER = "quality-server";
  private static final String OIDC_ISSUER = "https://oidc.example.com";
  private static final String BEARER_TOKEN = "Bearer valid.jwt.token";
  private static final String JWT_TOKEN = "valid.jwt.token";

  @BeforeEach
  void setUp() {
    resolver =
        new CustomAuthenticationManagerResolver(
            jwtUtil, jwtAuthenticationConverter, userDetailsService, null);
  }

  @Test
  @DisplayName("Should resolve internal authentication manager for internal issuer")
  void resolve_withInternalIssuer_returnsInternalAuthManager() {
    when(request.getHeader("Authorization")).thenReturn(BEARER_TOKEN);
    when(jwtUtil.extractIssuer(JWT_TOKEN)).thenReturn(INTERNAL_ISSUER);

    AuthenticationManager authManager = resolver.resolve(request);

    assertNotNull(authManager);
    verify(jwtUtil).extractIssuer(JWT_TOKEN);
  }

  @Test
  @DisplayName("Should throw IllegalStateException when Authorization header is missing")
  void resolve_withMissingAuthHeader_throwsIllegalStateException() {
    when(request.getHeader("Authorization")).thenReturn(null);

    IllegalStateException exception =
        assertThrows(IllegalStateException.class, () -> resolver.resolve(request));

    assertEquals("No bearer token found in request", exception.getMessage());
    verify(request).getHeader("Authorization");
    verify(jwtUtil, never()).extractIssuer(any());
  }

  @Test
  @DisplayName(
      "Should throw IllegalStateException when Authorization header doesn't start with Bearer")
  void resolve_withInvalidAuthHeader_throwsIllegalStateException() {
    when(request.getHeader("Authorization")).thenReturn("Basic dXNlcjpwYXNz");

    IllegalStateException exception =
        assertThrows(IllegalStateException.class, () -> resolver.resolve(request));

    assertEquals("No bearer token found in request", exception.getMessage());
    verify(request).getHeader("Authorization");
    verify(jwtUtil, never()).extractIssuer(any());
  }

  @Test
  @DisplayName("Should throw OAuth2AuthenticationException when Bearer token is empty")
  void resolve_withEmptyToken_throwsOAuth2AuthenticationException() {
    when(request.getHeader("Authorization")).thenReturn("Bearer ");

    OAuth2AuthenticationException exception =
        assertThrows(OAuth2AuthenticationException.class, () -> resolver.resolve(request));

    assertEquals("Bearer token is malformed", exception.getError().getDescription());
    verify(jwtUtil, never()).extractIssuer(any());
  }

  @Test
  @DisplayName("Should throw OAuth2AuthenticationException when Bearer token is blank")
  void resolve_withBlankToken_throwsOAuth2AuthenticationException() {
    when(request.getHeader("Authorization")).thenReturn("Bearer    ");

    OAuth2AuthenticationException exception =
        assertThrows(OAuth2AuthenticationException.class, () -> resolver.resolve(request));

    assertEquals("Bearer token is malformed", exception.getError().getDescription());
    verify(jwtUtil, never()).extractIssuer(any());
  }

  @Test
  @DisplayName("Should return default manager when extracting issuer fails")
  void resolve_whenExtractIssuerFails_returnsDefaultManager() {
    when(request.getHeader("Authorization")).thenReturn(BEARER_TOKEN);
    when(jwtUtil.extractIssuer(JWT_TOKEN))
        .thenThrow(new IllegalArgumentException("JWT token missing 'iss' (issuer) claim"));

    AuthenticationManager result = resolver.resolve(request);

    assertNotNull(result);
    verify(jwtUtil).extractIssuer(JWT_TOKEN);
  }

  @Test
  void createOidcJwtValidator_withSupportedTypes_succeeds() {
    var validator = CustomAuthenticationManagerResolver.createOidcJwtValidator(OIDC_ISSUER);

    assertFalse(validator.validate(oidcJwt("at+jwt", OIDC_ISSUER, future())).hasErrors());
    assertFalse(validator.validate(oidcJwt("JWT", OIDC_ISSUER, future())).hasErrors());
  }

  @Test
  void createOidcJwtValidator_withUnsupportedType_fails() {
    var validator = CustomAuthenticationManagerResolver.createOidcJwtValidator(OIDC_ISSUER);

    assertTrue(validator.validate(oidcJwt("application/jwt", OIDC_ISSUER, future())).hasErrors());
  }

  @Test
  void createOidcJwtValidator_withInvalidIssuerOrExpiration_fails() {
    var validator = CustomAuthenticationManagerResolver.createOidcJwtValidator(OIDC_ISSUER);

    assertTrue(
        validator.validate(oidcJwt("JWT", "https://other.example.com", future())).hasErrors());
    assertTrue(
        validator
            .validate(oidcJwt("JWT", OIDC_ISSUER, Instant.now().minusSeconds(300)))
            .hasErrors());
  }

  private static Jwt oidcJwt(String type, String issuer, Instant expiresAt) {
    return Jwt.withTokenValue("token")
        .header("typ", type)
        .issuer(issuer)
        .issuedAt(expiresAt.minusSeconds(600))
        .expiresAt(expiresAt)
        .subject("subject")
        .build();
  }

  private static Instant future() {
    return Instant.now().plusSeconds(300);
  }

  @Test
  void resolve_withConfiguredOidcIssuer_returnsDedicatedManager() throws Exception {
    try (StubOidcServer issuer = new StubOidcServer()) {
      when(oidcIssuerProvider.getIssuerUri()).thenReturn(issuer.baseUrl());
      CustomAuthenticationManagerResolver resolver = resolverWithOidcProvider();
      AuthenticationManager internalManager = resolver.resolve(requestWithIssuer(INTERNAL_ISSUER));

      AuthenticationManager oidcManager = resolver.resolve(requestWithIssuer(issuer.baseUrl()));

      assertNotNull(oidcManager);
      assertNotSame(internalManager, oidcManager);
      verify(oidcIssuerProvider).getIssuerUri();
    }
  }

  @Test
  void resolve_withUntrustedIssuer_fallsBackToInternalManager() throws Exception {
    try (StubOidcServer issuer = new StubOidcServer()) {
      when(oidcIssuerProvider.getIssuerUri()).thenReturn(issuer.baseUrl());
      CustomAuthenticationManagerResolver resolver = resolverWithOidcProvider();
      AuthenticationManager internalManager = resolver.resolve(requestWithIssuer(INTERNAL_ISSUER));

      AuthenticationManager resolved = resolver.resolve(requestWithIssuer("https://evil.test"));

      assertSame(internalManager, resolved);
    }
  }

  @Test
  void resolve_withOidcDisabled_returnsInternalManagerAndStopsRetrying() {
    when(oidcIssuerProvider.getIssuerUri()).thenReturn(null);
    CustomAuthenticationManagerResolver resolver = resolverWithOidcProvider();

    AuthenticationManager resolved = resolver.resolve(requestWithIssuer(OIDC_ISSUER));
    AuthenticationManager again = resolver.resolve(requestWithIssuer(OIDC_ISSUER));

    assertSame(resolver.resolve(requestWithIssuer(INTERNAL_ISSUER)), resolved);
    assertSame(resolved, again);
    verify(oidcIssuerProvider, times(1)).getIssuerUri();
  }

  @Test
  void resolve_whenOidcInitializationFails_fallsBackAndRetriesNextRequest() {
    when(oidcIssuerProvider.getIssuerUri()).thenThrow(new IllegalStateException("db down"));
    CustomAuthenticationManagerResolver resolver = resolverWithOidcProvider();

    AuthenticationManager first = resolver.resolve(requestWithIssuer(OIDC_ISSUER));
    AuthenticationManager second = resolver.resolve(requestWithIssuer(OIDC_ISSUER));

    assertSame(resolver.resolve(requestWithIssuer(INTERNAL_ISSUER)), first);
    assertSame(first, second);
    verify(oidcIssuerProvider, times(2)).getIssuerUri();
  }

  @Test
  void reinitializeOidcAuthentication_afterIssuerChange_swapsCachedManager() throws Exception {
    try (StubOidcServer oldIssuer = new StubOidcServer();
        StubOidcServer newIssuer = new StubOidcServer()) {
      when(oidcIssuerProvider.getIssuerUri()).thenReturn(oldIssuer.baseUrl());
      CustomAuthenticationManagerResolver resolver = resolverWithOidcProvider();
      AuthenticationManager internalManager = resolver.resolve(requestWithIssuer(INTERNAL_ISSUER));
      AuthenticationManager oldOidcManager =
          resolver.resolve(requestWithIssuer(oldIssuer.baseUrl()));

      when(oidcIssuerProvider.getIssuerUri()).thenReturn(newIssuer.baseUrl());
      resolver.reinitializeOidcAuthentication();

      AuthenticationManager newOidcManager =
          resolver.resolve(requestWithIssuer(newIssuer.baseUrl()));
      AuthenticationManager staleIssuerManager =
          resolver.resolve(requestWithIssuer(oldIssuer.baseUrl()));

      assertNotSame(internalManager, newOidcManager);
      assertNotSame(oldOidcManager, newOidcManager);
      assertSame(internalManager, staleIssuerManager);
    }
  }

  private CustomAuthenticationManagerResolver resolverWithOidcProvider() {
    return new CustomAuthenticationManagerResolver(
        jwtUtil, jwtAuthenticationConverter, userDetailsService, oidcIssuerProvider);
  }

  private HttpServletRequest requestWithIssuer(String issuer) {
    when(request.getHeader("Authorization")).thenReturn(BEARER_TOKEN);
    when(jwtUtil.extractIssuer(JWT_TOKEN)).thenReturn(issuer);
    return request;
  }

  private static final class StubOidcServer implements AutoCloseable {

    private static final String JWK_SET = rsaJwkSet();

    private final HttpServer server;
    private final Map<String, String> responses = new HashMap<>();

    private StubOidcServer() throws Exception {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext(
          "/",
          exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body = responses.get(path);
            byte[] bytes = (body != null ? body : "not found").getBytes(StandardCharsets.UTF_8);
            int status = body != null ? 200 : 404;
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var out = exchange.getResponseBody()) {
              out.write(bytes);
            }
          });
      responses.put(
          "/.well-known/openid-configuration",
          "{\"issuer\":\"" + baseUrl() + "\",\"jwks_uri\":\"" + baseUrl() + "/jwks\"}");
      responses.put("/jwks", JWK_SET);
      server.start();
    }

    private static String rsaJwkSet() {
      try {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var keyPair = generator.generateKeyPair();
        var jwk = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic()).keyID("stub-key").build();
        return "{\"keys\":[" + jwk.toPublicJWK().toJSONString() + "]}";
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
    }

    private String baseUrl() {
      return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
      server.stop(0);
    }
  }
}
