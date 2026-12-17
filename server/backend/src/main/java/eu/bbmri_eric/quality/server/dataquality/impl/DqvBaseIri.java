package eu.bbmri_eric.quality.server.dataquality.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Resolves the base IRI for report IRIs from configuration or the current request. */
@Component
class DqvBaseIri {

  private final String configuredBaseIri;

  DqvBaseIri(@Value("${app.dqv.base-iri:}") String configuredBaseIri) {
    this.configuredBaseIri = configuredBaseIri;
  }

  /** Resolves the base IRI, or {@code null} when unconfigured and no request is active. */
  String resolve() {
    if (configuredBaseIri != null && !configuredBaseIri.isBlank()) {
      return configuredBaseIri.endsWith("/") ? configuredBaseIri : configuredBaseIri + "/";
    }
    if (RequestContextHolder.getRequestAttributes() == null) {
      return null;
    }
    return ServletUriComponentsBuilder.fromCurrentContextPath()
        .path("/api/v1/")
        .build()
        .toUriString();
  }
}
