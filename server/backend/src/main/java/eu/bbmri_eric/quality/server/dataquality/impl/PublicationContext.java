package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import org.springframework.stereotype.Component;

/** Supplies the current user and public URLs for report publications. */
@Component
class PublicationContext {

  private static final String PUBLICATION_PATH = "published-reports/";

  private final AuthenticationContextService authenticationContextService;
  private final DqvBaseIri dqvBaseIri;

  PublicationContext(
      AuthenticationContextService authenticationContextService, DqvBaseIri dqvBaseIri) {
    this.authenticationContextService = authenticationContextService;
    this.dqvBaseIri = dqvBaseIri;
  }

  /** Returns the username of the currently authenticated user. */
  String currentUsername() {
    return authenticationContextService.getCurrentUser().getUsername();
  }

  /** Builds the public URL for a published report, or {@code null} when unresolvable. */
  String publicUrl(String reportId) {
    String base = dqvBaseIri.resolve();
    return base == null ? null : base + PUBLICATION_PATH + reportId;
  }
}
