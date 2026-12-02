package eu.bbmri_eric.quality.agent.server.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** How the quality checks of a manifest version differ from the checks installed locally. */
@Schema(name = "Manifest Check Change Status", description = "Diff status of a manifest check")
public enum ManifestCheckChangeStatus {
  ADDED,
  REMOVED,
  CHANGED,
  UNCHANGED,
}
