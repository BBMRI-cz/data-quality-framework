package eu.bbmri_eric.quality.agent.server;

import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionChangesDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;

/**
 * Service for reviewing the quality checks of a manifest version before they are installed, so the
 * admin approves exactly what will run on the site's data.
 */
public interface ManifestReviewService {

  /**
   * Compares the quality checks of a manifest version with the checks installed from the same
   * manifest and flags queries that need a closer look. Nothing is installed by calling this
   * method.
   *
   * @param ref the manifest version to review
   * @return the per-check diff, the review fingerprint and warnings
   * @throws jakarta.persistence.EntityNotFoundException if no server exists with the given ID or
   *     the manifest has no such version
   * @throws ServerCommunicationException if the manifest version cannot be retrieved from the
   *     server or its signature is invalid
   */
  ManifestVersionChangesDto reviewVersion(ManifestVersionRef ref);
}
