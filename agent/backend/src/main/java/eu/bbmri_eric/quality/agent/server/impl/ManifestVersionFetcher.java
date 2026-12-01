package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.CentralServerClient;
import eu.bbmri_eric.quality.agent.server.CentralServerClientFactory;
import eu.bbmri_eric.quality.agent.server.ManifestSignatureVerifier;
import eu.bbmri_eric.quality.agent.server.ServerCommunicationException;
import eu.bbmri_eric.quality.agent.server.domain.Server;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.stereotype.Component;

/** Fetches a manifest version from a central server, verifying its signature and check types. */
@Component
class ManifestVersionFetcher {

  private final ServerRepository serverRepository;
  private final CentralServerClientFactory clientFactory;
  private final SettingsService settingsService;
  private final ManifestSignatureVerifier signatureVerifier;

  ManifestVersionFetcher(
      ServerRepository serverRepository,
      CentralServerClientFactory clientFactory,
      SettingsService settingsService,
      ManifestSignatureVerifier signatureVerifier) {
    this.serverRepository = serverRepository;
    this.clientFactory = clientFactory;
    this.settingsService = settingsService;
    this.signatureVerifier = signatureVerifier;
  }

  FetchedManifestVersion fetch(ManifestVersionRef ref) {
    Server server = loadServer(ref.serverId());
    CentralServerClient client = createClient(server);
    ManifestDto manifest = client.getManifest(ref.manifestId());
    ManifestVersionDto versionDto = resolveRemoteVersion(manifest, ref.version());
    signatureVerifier.verify(server.getPublicKey(), versionDto);
    List<QualityCheckDTO> checks =
        client.getManifestVersionQualityChecks(ref.manifestId(), versionDto.getRemoteId());
    rejectUnsupportedTypes(checks, ref.version());
    return new FetchedManifestVersion(server, manifest, checks, ref.version());
  }

  /**
   * Loads the registered server the manifest belongs to.
   *
   * @param serverId the ID of the registered server
   * @return the server
   */
  Server loadServer(String serverId) {
    return serverRepository
        .findById(serverId)
        .orElseThrow(() -> new EntityNotFoundException("Server not found with id: " + serverId));
  }

  /**
   * Creates an authenticated client for the registered server.
   *
   * @param server the registered server
   * @return a configured client for that server
   */
  CentralServerClient createClient(Server server) {
    String agentId = settingsService.getSettings().getAgentId();
    return clientFactory.createClient(
        agentId, server.getUrl(), server.getClientId(), server.getClientSecret());
  }

  private ManifestVersionDto resolveRemoteVersion(ManifestDto manifest, int version) {
    return manifest.getVersions().stream()
        .filter(candidate -> candidate.getVersion() == version)
        .findFirst()
        .orElseThrow(
            () ->
                new EntityNotFoundException(
                    "Manifest version %d not found for manifest %d"
                        .formatted(version, manifest.getRemoteId())));
  }

  private void rejectUnsupportedTypes(List<QualityCheckDTO> checks, int version) {
    List<String> unsupported =
        checks.stream()
            .filter(check -> check.getType() == null)
            .map(QualityCheckDTO::getName)
            .toList();
    if (!unsupported.isEmpty()) {
      throw new ServerCommunicationException(
          "Manifest version %d contains quality checks with an unsupported query type and was rejected: %s"
              .formatted(version, String.join(", ", unsupported)));
    }
  }
}
