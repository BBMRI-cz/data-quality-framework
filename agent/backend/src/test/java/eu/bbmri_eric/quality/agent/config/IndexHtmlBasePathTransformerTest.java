package eu.bbmri_eric.quality.agent.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockHttpServletRequest;

class IndexHtmlBasePathTransformerTest {

  private static final String INDEX_HTML =
      "<html><head><base href=\"/\"><meta charset=\"UTF-8\"></head></html>";

  @Test
  void getResource_indexHtmlWithBasePath_replacesBaseHref() throws IOException {
    Resource transformed = transform("/p", namedResource("index.html", INDEX_HTML));

    assertThat(read(transformed))
        .contains("<base href=\"/p/\">")
        .doesNotContain("<base href=\"/\">");
  }

  @Test
  void getResource_indexHtmlWithoutBasePath_keepsRootBaseHref() throws IOException {
    Resource transformed = transform("", namedResource("index.html", INDEX_HTML));

    assertThat(read(transformed)).contains("<base href=\"/\">");
  }

  @Test
  void getResource_otherResource_returnsSameInstance() throws IOException {
    Resource stylesheet = namedResource("index-abc123.css", "body{}");

    assertThat(transform("/p", stylesheet)).isSameAs(stylesheet);
  }

  private Resource transform(String basePath, Resource resource) throws IOException {
    return new IndexHtmlBasePathTransformer(basePath)
        .transform(new MockHttpServletRequest(), resource, null);
  }

  private String read(Resource resource) throws IOException {
    return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
  }

  private Resource namedResource(String filename, String content) {
    return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
      @Override
      public String getFilename() {
        return filename;
      }

      @Override
      public long lastModified() {
        return 0L;
      }
    };
  }
}
