package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckService;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import eu.bbmri_eric.quality.agent.server.ManifestReviewService;
import eu.bbmri_eric.quality.agent.server.domain.Manifest;
import eu.bbmri_eric.quality.agent.server.dto.ManifestCheckChangeDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestCheckChangeStatus;
import eu.bbmri_eric.quality.agent.server.dto.ManifestFieldChangeDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionChangesDto;
import eu.bbmri_eric.quality.agent.server.dto.ManifestVersionRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Default implementation of {@link ManifestReviewService}. */
@Service
@Transactional(readOnly = true)
class ManifestReviewServiceImpl implements ManifestReviewService {

  private final ManifestVersionFetcher fetcher;
  private final ManifestRepository manifestRepository;
  private final QualityCheckService qualityCheckService;
  private final ManifestQueryLinter linter;
  private final ManifestFieldComparator fieldComparator;

  ManifestReviewServiceImpl(
      ManifestVersionFetcher fetcher,
      ManifestRepository manifestRepository,
      QualityCheckService qualityCheckService,
      ManifestQueryLinter linter,
      ManifestFieldComparator fieldComparator) {
    this.fetcher = fetcher;
    this.manifestRepository = manifestRepository;
    this.qualityCheckService = qualityCheckService;
    this.linter = linter;
    this.fieldComparator = fieldComparator;
  }

  @Override
  public ManifestVersionChangesDto reviewVersion(ManifestVersionRef ref) {
    FetchedManifestVersion fetched = fetcher.fetch(ref);
    List<ManifestCheckChangeDto> changes =
        compareWithInstalled(installedChecks(ref), fetched.checks());
    ManifestVersionChangesDto dto = new ManifestVersionChangesDto();
    dto.setRemoteId(fetched.manifest().getRemoteId());
    dto.setName(fetched.manifest().getName());
    dto.setVersion(fetched.version());
    dto.setInstalledVersion(installedVersionOf(ref));
    dto.setChecks(changes);
    dto.setFingerprint(fetched.fingerprint());
    dto.setUpToDate(isUpToDate(dto));
    return dto;
  }

  private Integer installedVersionOf(ManifestVersionRef ref) {
    return installedManifest(ref).map(Manifest::getInstalledVersion).orElse(null);
  }

  private Optional<Manifest> installedManifest(ManifestVersionRef ref) {
    return manifestRepository.findByServerIdAndRemoteId(ref.serverId(), ref.manifestId());
  }

  private boolean isUpToDate(ManifestVersionChangesDto dto) {
    return dto.getInstalledVersion() != null
        && dto.getInstalledVersion() == dto.getVersion()
        && dto.getChecks().stream()
            .allMatch(change -> change.getStatus() == ManifestCheckChangeStatus.UNCHANGED);
  }

  private List<QualityCheckDTO> installedChecks(ManifestVersionRef ref) {
    List<QualityCheckDTO> installed = new ArrayList<>();
    for (Long checkId : installedCheckIds(ref)) {
      findInstalledCheck(checkId).ifPresent(installed::add);
    }
    return installed;
  }

  private Set<Long> installedCheckIds(ManifestVersionRef ref) {
    return installedManifest(ref).map(Manifest::getQualityCheckIds).orElse(Set.of());
  }

  private Optional<QualityCheckDTO> findInstalledCheck(Long checkId) {
    try {
      return Optional.ofNullable(qualityCheckService.findById(checkId));
    } catch (eu.bbmri_eric.quality.agent.common.exception.EntityNotFoundException e) {
      return Optional.empty();
    }
  }

  private List<ManifestCheckChangeDto> compareWithInstalled(
      List<QualityCheckDTO> installed, List<QualityCheckDTO> checks) {
    List<QualityCheckDTO> unmatchedInstalled = new ArrayList<>(installed);
    List<ManifestCheckChangeDto> changes = new ArrayList<>();
    for (QualityCheckDTO check : checks) {
      Optional<QualityCheckDTO> previous = firstWithName(unmatchedInstalled, check.getName());
      changes.add(toChange(check, previous));
      previous.ifPresent(unmatchedInstalled::remove);
    }
    for (QualityCheckDTO removed : unmatchedInstalled) {
      changes.add(toRemovedChange(removed));
    }
    return changes;
  }

  private Optional<QualityCheckDTO> firstWithName(List<QualityCheckDTO> installed, String name) {
    return installed.stream()
        .filter(candidate -> Objects.equals(candidate.getName(), name))
        .findFirst();
  }

  private ManifestCheckChangeDto toChange(
      QualityCheckDTO check, Optional<QualityCheckDTO> previous) {
    ManifestCheckChangeDto change = new ManifestCheckChangeDto();
    change.setName(check.getName());
    change.setType(check.getType());
    change.setQuery(check.getQuery());
    change.setWarnings(linter.lint(check));
    if (previous.isEmpty()) {
      change.setStatus(ManifestCheckChangeStatus.ADDED);
      return change;
    }
    change.setInstalledQuery(previous.get().getQuery());
    List<ManifestFieldChangeDto> fieldChanges = fieldComparator.compare(previous.get(), check);
    change.setFieldChanges(fieldChanges);
    change.setStatus(
        isSameCheck(check, previous.get(), fieldChanges)
            ? ManifestCheckChangeStatus.UNCHANGED
            : ManifestCheckChangeStatus.CHANGED);
    return change;
  }

  private boolean isSameCheck(
      QualityCheckDTO check, QualityCheckDTO installed, List<ManifestFieldChangeDto> fieldChanges) {
    return Objects.equals(check.getQuery(), installed.getQuery()) && fieldChanges.isEmpty();
  }

  private ManifestCheckChangeDto toRemovedChange(QualityCheckDTO installed) {
    ManifestCheckChangeDto change = new ManifestCheckChangeDto();
    change.setName(installed.getName());
    change.setType(installed.getType());
    change.setStatus(ManifestCheckChangeStatus.REMOVED);
    change.setInstalledQuery(installed.getQuery());
    change.setWarnings(List.of());
    return change;
  }
}
