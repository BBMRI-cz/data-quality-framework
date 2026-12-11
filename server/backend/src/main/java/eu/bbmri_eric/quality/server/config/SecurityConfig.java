package eu.bbmri_eric.quality.server.config;

import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

/** Application wide security configuration */
@Configuration
@EnableWebSecurity
class SecurityConfig {

  private final AuthenticationEntryPoint authenticationEntryPoint;
  private final HttpRequestLoggingFilter httpRequestLoggingFilter;
  private final AuthenticationManagerResolver<HttpServletRequest> authenticationManagerResolver;
  private final LoginRateLimitFilter loginRateLimitFilter;

  public SecurityConfig(
      AuthenticationEntryPoint authenticationEntryPoint,
      HttpRequestLoggingFilter httpRequestLoggingFilter,
      AuthenticationManagerResolver<HttpServletRequest> authenticationManagerResolver,
      LoginRateLimitFilter loginRateLimitFilter) {
    this.authenticationEntryPoint = authenticationEntryPoint;
    this.httpRequestLoggingFilter = httpRequestLoggingFilter;
    this.authenticationManagerResolver = authenticationManagerResolver;
    this.loginRateLimitFilter = loginRateLimitFilter;
  }

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, @Value("${app.mcp.enabled:false}") boolean mcpEnabled) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .anonymous(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
        .addFilterBefore(httpRequestLoggingFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(loginRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(HttpMethod.OPTIONS, "/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/auth/login")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/reports/*/publication")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/reports/*/publication")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    // publications are immutable; let these reach MVC so they answer 405
                    .requestMatchers(HttpMethod.PUT, "/api/v1/reports/*/publication")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/v1/reports/*/publication")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/v1/reports/*/publication")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/reports")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/reports/**")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/quality-checks/**")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/quality-checks")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/quality-checks/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/quality-checks/*/keywords")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/quality-checks/*/versions")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/categories/**")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/categories")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/categories/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/v1/categories/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/manifests/**")
                    .authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/v1/manifests")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/manifests/*/versions")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/groups/**")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/groups")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/groups/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/groups/*/agents")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/v1/groups/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/agents/*/reports")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/agents")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/agents")
                    .hasAnyRole("HUMAN_USER", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/agents/*")
                    .authenticated()
                    .requestMatchers(HttpMethod.PATCH, "/api/v1/agents/*")
                    .authenticated()
                    .requestMatchers(HttpMethod.DELETE, "/api/v1/agents/*")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/v1/agents/*/reports")
                    .authenticated()
                    .requestMatchers(HttpMethod.PUT, "/api/users/*/password")
                    .authenticated()
                    // NOTE: This endpoint is intentionally public to allow the frontend
                    // to bootstrap OIDC configuration (e.g. client ID, redirect URIs).
                    // It MUST NOT return any sensitive data such as client secrets or
                    // credentials. If the response model changes, ensure no secrets
                    // are exposed before keeping this as permitAll().
                    .requestMatchers(HttpMethod.GET, "/api/v1/settings/oidc")
                    .permitAll()
                    .requestMatchers(HttpMethod.PATCH, "/api/v1/settings/oidc")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/userinfo")
                    .authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/v1/users/**")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/published-reports/*")
                    .permitAll()
                    .requestMatchers(HttpMethod.PUT, "/api/v1/users/*/roles")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/v1/roles")
                    .hasRole("ADMIN")
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/public-key",
                        "/api/health",
                        "/api/info",
                        "/api/counts",
                        "/api/swagger-ui.html",
                        "/api/swagger-ui/**",
                        "/api/api-docs/**")
                    .permitAll()
                    .requestMatchers("/mcp", "/mcp/**")
                    .access(mcpAuthorizationManager(mcpEnabled))
                    .requestMatchers("/api/**")
                    .denyAll() // default deny for all API paths
                    .requestMatchers("/**")
                    .permitAll())
        .oauth2ResourceServer(
            oauth2 -> oauth2.authenticationManagerResolver(authenticationManagerResolver))
        .exceptionHandling(
            ex ->
                ex.accessDeniedHandler(
                        (request, response, accessDeniedException) ->
                            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Forbidden"))
                    .authenticationEntryPoint(authenticationEntryPoint));
    return http.build();
  }

  private static AuthorizationManager<RequestAuthorizationContext> mcpAuthorizationManager(
      boolean mcpEnabled) {
    if (mcpEnabled) {
      return AuthorityAuthorizationManager.hasAnyRole("HUMAN_USER", "ADMIN");
    }
    // MCP endpoints are not registered; permit the request so it falls through to the SPA 404
    return (authentication, context) -> new AuthorizationDecision(true);
  }

  @Bean
  PasswordEncoder argon2PasswordEncoder() {
    return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
  }

  @Bean
  AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
  }

  @Bean
  public AuthenticationEntryPoint authenticationEntryPoint() {
    return new CustomBearerTokenAuthenticationEntryPoint(new JsonMapper());
  }
}
