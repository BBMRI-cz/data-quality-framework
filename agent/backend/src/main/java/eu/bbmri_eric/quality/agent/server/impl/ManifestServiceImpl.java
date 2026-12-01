package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.common.EventPublisher;
import eu.bbmri_eric.quality.agent.common.event.ManifestInstalledEvent;
import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.ManifestChangedException;
import eu.bbmri_eric.quality.agent.server.ManifestService;
import eu.bbmri_eric.quality.agent.server.domain.Manifest;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDownloadDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Default implementation of {@link ManifestService}. */
@Service
@Transactional(readOnly = true)
class ManifestServiceImpl implements ManifestService {

  private static final Logger log = LoggerFactory.getLogger(ManifestServiceImpl.class);
  private static final String FALLBACK_DESCRIPTION = "No description provided";

  private final ManifestVersionFetcher fetcher;
  private final ManifestRepository manifestRepository;
  private final QualityCheckService qualityCheckService;
  private final EventPublisher eventPublisher;

  ManifestServiceImpl(
      ManifestVersionFetcher fetcher,
      ManifestRepository manifestRepository,
      QualityCheckService qualityCheckService,
      EventPublisher eventPublisher) {
    this.fetcher = fetcher;
    this.manifestRepository = manifestRepository;
    this.qualityCheckService = qualityCheckService;
    this.eventPublisher = eventPublisher;
  }

  @Override
  public List<ManifestDto> fetchManifests(String serverId) {
    return fetcher.createClient(fetcher.loadServer(serverId)).getManifests();
  }

  @Override
  public ManifestDto fetchManifest(String serverId, Long manifestId) {
    return fetcher.createClient(fetcher.loadServer(serverId)).getManifest(manifestId);
  }

  @Override
  public List<QualityCheckDTO> fetchVersionQualityChecks(
      String serverId, Long manifestId, Long versionId) {
    return fetcher
        .createClient(fetcher.loadServer(serverId))
        .getManifestVersionQualityChecks(manifestId, versionId);
  }

  @Override
  @Transactional
  public ManifestDownloadDto downloadManifest(ManifestVersionRef ref, String fingerprint) {
    FetchedManifestVersion fetched = fetcher.fetch(ref);
    if (!fetched.fingerprint().equals(fingerprint)) {
      throw new ManifestChangedException(ref.version());
    }
    Manifest installed = installManifest(ref, fetched);
    log.info(
        "Downloaded manifest {} version {} from server {} with {} quality checks",
        ref.manifestId(),
        ref.version(),
        ref.serverId(),
        fetched.checks().size());
    eventPublisher.publishEvent(toInstalledEvent(ref, installed, fetched));
    return new ManifestDownloadDto(
        installed.getId(),
        installed.getRemoteId(),
        installed.getName(),
        ref.version(),
        fetched.checks().size());
  }

  private Manifest installManifest(ManifestVersionRef ref, FetchedManifestVersion fetched) {
    Manifest manifest =
        manifestRepository
            .findByServerIdAndRemoteId(ref.serverId(), ref.manifestId())
            .orElseGet(
                () ->
                    new Manifest(ref.manifestId(), fetched.manifest().getName(), fetched.server()));
    manifest.setName(fetched.manifest().getName());
    manifest.setInstalledVersion(ref.version());
    replaceInstalledChecks(manifest, fetched.checks());
    return manifestRepository.save(manifest);
  }

  private ManifestInstalledEvent toInstalledEvent(
      ManifestVersionRef ref, Manifest manifest, FetchedManifestVersion fetched) {
    return new ManifestInstalledEvent(
        fetched.server().getName(),
        manifest.getName(),
        manifest.getRemoteId(),
        ref.version(),
        fetched.checks().size(),
        fetched.fingerprint());
  }

  /**
   * Reconciles the manifest's installed checks with the freshly downloaded set, so repeated or
   * newer downloads replace the previous installation instead of accumulating duplicates.
   */
  private void replaceInstalledChecks(Manifest manifest, List<QualityCheckDTO> checks) {
    for (Long checkId : List.copyOf(manifest.getQualityCheckIds())) {
      try {
        qualityCheckService.delete(checkId);
      } catch (eu.bbmri_eric.quality.agent.common.exception.EntityNotFoundException e) {
        log.debug("Previously installed check {} was already removed", checkId);
      }
      manifest.removeQualityCheckId(checkId);
    }
    for (QualityCheckDTO check : checks) {
      QualityCheckDTO created = qualityCheckService.create(toCreateDto(check));
      manifest.addQualityCheckId(created.getId());
    }
  }

  private QualityCheckCreateDTO toCreateDto(QualityCheckDTO check) {
    String description = check.getDescription();
    return new QualityCheckCreateDTO(
        check.getName(),
        description == null || description.isBlank() ? FALLBACK_DESCRIPTION : description,
        check.getQuery(),
        check.getType(),
        check.getWarningThreshold(),
        check.getErrorThreshold(),
        check.getEpsilonBudget());
  }
}
