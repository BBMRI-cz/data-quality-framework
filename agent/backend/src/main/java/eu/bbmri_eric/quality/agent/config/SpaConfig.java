package eu.bbmri_eric.quality.agent.config;

import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Configuration for serving Single Page Application (SPA) resources.
 *
 * <p>This configuration handles routing for a Vue.js (or similar) SPA by:
 *
 * <ul>
 *   <li>Serving static assets (JS, CSS, images) from the classpath:/static/ directory
 *   <li>Forwarding all non-API and non-static-file requests to index.html for client-side routing
 *   <li>Allowing API endpoints to be handled by Spring controllers
 * </ul>
 */
@Configuration
class SpaConfig implements WebMvcConfigurer {

  private static final String STATIC_RESOURCE_LOCATION = "classpath:/static/";
  private static final String INDEX_HTML_PATH = "/static/index.html";
  private static final String API_PATH_PREFIX = "api/";
  private static final String MCP_PATH = "mcp";
  private static final String MCP_PATH_PREFIX = "mcp/";
  private static final String BASE_PATH_PATTERN = "^(/(?!\\.{1,2}(?:/|$))[A-Za-z0-9._~-]+)*$";

  private final String basePath;

  SpaConfig(@Value("${app.base-path:}") String basePath) {
    this.basePath = normalizeBasePath(basePath);
  }

  /**
   * Normalizes a configured base path to a leading-slash prefix without a trailing slash.
   *
   * @param basePath the configured base path, possibly blank
   * @return the normalized base path, empty when the application is served at the root
   * @throws IllegalArgumentException if the value is not a URL path prefix
   */
  static String normalizeBasePath(String basePath) {
    String normalized = basePath == null ? "" : basePath.trim();
    while (normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    if (!normalized.matches(BASE_PATH_PATTERN)) {
      throw new IllegalArgumentException(
          "APP_BASE_PATH must look like /some/path, got: " + basePath);
    }
    return normalized;
  }

  /**
   * Configures resource handlers for serving SPA static resources and handling client-side routes.
   *
   * @param registry the resource handler registry
   */
  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/**")
        .addResourceLocations(STATIC_RESOURCE_LOCATION)
        .resourceChain(false)
        .addResolver(new SpaPathResourceResolver())
        .addTransformer(new IndexHtmlBasePathTransformer(basePath));
  }

  /**
   * Custom resource resolver that serves static files or falls back to index.html for SPA routes.
   */
  private static class SpaPathResourceResolver extends PathResourceResolver {

    /**
     * Resolves the requested resource path to either a static file or the SPA index.html.
     *
     * @param resourcePath the path of the requested resource
     * @param location the base location to resolve from
     * @return the resolved resource, or null if it's an API path
     * @throws java.io.IOException if an I/O error occurs
     */
    @Override
    protected Resource getResource(String resourcePath, Resource location) throws IOException {
      if (isBackendPath(resourcePath)) {
        return null;
      }
      Resource requestedResource = location.createRelative(resourcePath);
      if (isExistingStaticResource(requestedResource)) {
        return requestedResource;
      }
      return getFallbackIndexHtml();
    }

    /**
     * Checks if the requested path is served by the backend instead of the SPA.
     *
     * @param resourcePath the resource path to check
     * @return true if the path belongs to an API or MCP endpoint
     */
    private boolean isBackendPath(String resourcePath) {
      return resourcePath.startsWith(API_PATH_PREFIX)
          || resourcePath.equals(MCP_PATH)
          || resourcePath.startsWith(MCP_PATH_PREFIX);
    }

    /**
     * Checks if the resource exists and is readable as a static file.
     *
     * @param resource the resource to check
     * @return true if the resource exists and can be read
     */
    private boolean isExistingStaticResource(Resource resource) {
      return resource.exists() && resource.isReadable();
    }

    /**
     * Returns the fallback index.html resource for SPA client-side routing.
     *
     * @return the index.html resource
     */
    private Resource getFallbackIndexHtml() {
      return new ClassPathResource(INDEX_HTML_PATH);
    }
  }
}
