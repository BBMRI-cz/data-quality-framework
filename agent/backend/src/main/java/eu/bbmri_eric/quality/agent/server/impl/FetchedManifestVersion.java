package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.domain.Server;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDto;
import java.util.List;

/**
 * A manifest version fetched from a central server and verified against the server's public key,
 * together with the quality checks it pins down.
 */
record FetchedManifestVersion(
    Server server, ManifestDto manifest, List<QualityCheckDTO> checks, int version) {

  String fingerprint() {
    return ManifestFingerprint.of(manifest.getRemoteId(), version, checks);
  }
}
