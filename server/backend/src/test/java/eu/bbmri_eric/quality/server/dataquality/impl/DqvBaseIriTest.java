package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Unit tests for DqvBaseIri. */
class DqvBaseIriTest {

  @AfterEach
  void tearDown() {
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  void resolve_withConfiguredBaseIri_appendsTrailingSlash() {
    assertEquals(
        "https://dq.example.org/fdqf/", new DqvBaseIri("https://dq.example.org/fdqf").resolve());
  }

  @Test
  void resolve_withTrailingSlash_keepsSingleTrailingSlash() {
    assertEquals(
        "https://dq.example.org/fdqf/", new DqvBaseIri("https://dq.example.org/fdqf/").resolve());
  }

  @Test
  void resolve_withBlankConfiguredValue_usesActiveRequestContext() {
    RequestContextHolder.setRequestAttributes(
        new ServletRequestAttributes(new MockHttpServletRequest()));

    assertEquals("http://localhost/api/v1/", new DqvBaseIri("   ").resolve());
  }

  @Test
  void resolve_withRequestAndContextPath_includesContextPath() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setContextPath("/fdqf");
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

    assertEquals("http://localhost/fdqf/api/v1/", new DqvBaseIri("").resolve());
  }

  @Test
  void resolve_withoutConfiguredBaseIriAndWithoutRequest_returnsNull() {
    RequestContextHolder.resetRequestAttributes();

    assertNull(new DqvBaseIri("").resolve());
    assertNull(new DqvBaseIri("   ").resolve());
    assertNull(new DqvBaseIri(null).resolve());
  }
}
