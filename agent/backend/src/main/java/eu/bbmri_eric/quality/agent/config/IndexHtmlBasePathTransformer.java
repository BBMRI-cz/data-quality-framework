package eu.bbmri_eric.quality.agent.config;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.ResourceTransformer;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;

/** Rewrites the base href placeholder of index.html to the configured base path. */
class IndexHtmlBasePathTransformer implements ResourceTransformer {

  private static final String INDEX_HTML = "index.html";
  private static final String BASE_HREF_PLACEHOLDER = "<base href=\"/\">";

  private final String basePath;

  IndexHtmlBasePathTransformer(String basePath) {
    this.basePath = basePath;
  }

  /**
   * Returns the resource, rewriting index.html to carry the configured base path.
   *
   * @param request the current request
   * @param resource the resolved resource
   * @param transformerChain the remaining chain
   * @return the transformed resource, or the original one for non-index resources
   * @throws IOException if the resource cannot be read
   */
  @Override
  public Resource transform(
      HttpServletRequest request, Resource resource, ResourceTransformerChain transformerChain)
      throws IOException {
    if (!INDEX_HTML.equals(resource.getFilename())) {
      return resource;
    }
    return new TransformedResource(resource, withBaseHref(resource));
  }

  private byte[] withBaseHref(Resource resource) throws IOException {
    String html = new String(resource.getContentAsByteArray(), StandardCharsets.UTF_8);
    String replacement = "<base href=\"" + basePath + "/\">";
    return html.replace(BASE_HREF_PLACEHOLDER, replacement).getBytes(StandardCharsets.UTF_8);
  }
}
