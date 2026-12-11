package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import eu.bbmri_eric.quality.server.common.dto.FilterDTO;
import eu.bbmri_eric.quality.server.common.dto.PageResponse;
import eu.bbmri_eric.quality.server.dataquality.ReportPublicationService;
import eu.bbmri_eric.quality.server.dataquality.ReportService;
import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.dataquality.domain.ReportPrivacy;
import eu.bbmri_eric.quality.server.dataquality.dto.PrivacyMetadataDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportCreateRequest;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportPublicationDTO;
import eu.bbmri_eric.quality.server.dataquality.event.ReportSubmittedEvent;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Service implementation for managing reports. */
@Service
@Transactional
class ReportServiceImpl implements ReportService {
  private final AgentRepository agentRepository;
  private final ReportRepository reportRepository;
  private final QualityCheckRepository qualityCheckRepository;
  private final AuthenticationContextService authenticationContextService;
  private final ApplicationEventPublisher eventPublisher;
  private final ModelMapper modelMapper;
  private final ReportPublicationService reportPublicationService;

  public ReportServiceImpl(
      AgentRepository agentRepository,
      ReportRepository reportRepository,
      QualityCheckRepository qualityCheckRepository,
      AuthenticationContextService authenticationContextService,
      ApplicationEventPublisher eventPublisher,
      ModelMapper modelMapper,
      ReportPublicationService reportPublicationService) {
    this.agentRepository = agentRepository;
    this.reportRepository = reportRepository;
    this.qualityCheckRepository = qualityCheckRepository;
    this.authenticationContextService = authenticationContextService;
    this.eventPublisher = eventPublisher;
    this.modelMapper = modelMapper;
    this.reportPublicationService = reportPublicationService;
  }

  @Override
  public ReportDTO create(String agentId, ReportCreateRequest createRequest) {
    verifyAuthorization(agentId);
    Report report = parseReportDTO(createRequest);
    saveReport(agentId, report);
    return convertToDTO(report);
  }

  private void saveReport(String agentId, Report report) {
    Agent agent =
        agentRepository.findById(agentId).orElseThrow(() -> new EntityNotFoundException(agentId));
    agent.addReport(report);
    agentRepository.saveAndFlush(agent);
    eventPublisher.publishEvent(new ReportSubmittedEvent(this, agentId, report.getId()));
  }

  private @NonNull Report parseReportDTO(ReportCreateRequest createRequest) {
    Report report = new Report();
    report.setTotalPatients(createRequest.getTotalPatients());
    report.setTotalSamples(createRequest.getTotalSamples());
    report.setAgentVersion(createRequest.getAgentVersion());
    report.setPrivacy(toReportPrivacy(createRequest.getPrivacy()));

    lockUnknownHashes(createRequest.getResults());

    for (QualityCheckResultDTO resultDTO : createRequest.getResults()) {
      QualityCheckVersion version = resolveVersion(resultDTO.getHash(), resultDTO.getName());
      report.addQualityCheckResult(version, resultDTO.getResult());
    }
    return report;
  }

  // Concurrent reports may carry the same new check; locking its hash (in sorted order, to avoid
  // deadlocks) makes them register it one after another inside their own transactions.
  private void lockUnknownHashes(List<QualityCheckResultDTO> results) {
    results.stream()
        .map(QualityCheckResultDTO::getHash)
        .filter(Objects::nonNull)
        .distinct()
        .sorted()
        .filter(hash -> qualityCheckRepository.findByVersions_Hash(hash).isEmpty())
        .forEach(qualityCheckRepository::lockRegistration);
  }

  private static ReportPrivacy toReportPrivacy(PrivacyMetadataDTO privacy) {
    if (privacy == null) {
      return null;
    }
    ReportPrivacy reportPrivacy = new ReportPrivacy();
    reportPrivacy.setMechanism(privacy.getMechanism());
    reportPrivacy.setEpsilon(privacy.getEpsilon());
    reportPrivacy.setDelta(privacy.getDelta());
    reportPrivacy.setMinThreshold(privacy.getMinThreshold());
    reportPrivacy.setCheckResultsEpsilon(privacy.getCheckResultsEpsilon());
    reportPrivacy.setEntityTotalEpsilon(privacy.getEntityTotalEpsilon());
    reportPrivacy.setEntityTotalMechanism(privacy.getEntityTotalMechanism());
    reportPrivacy.setResultSensitivity(privacy.getResultSensitivity());
    reportPrivacy.setPatientTotalSensitivity(privacy.getPatientTotalSensitivity());
    reportPrivacy.setSampleTotalSensitivity(privacy.getSampleTotalSensitivity());
    return reportPrivacy;
  }

  private QualityCheckVersion resolveVersion(String hash, String name) {
    QualityCheck qualityCheck =
        qualityCheckRepository
            .findByVersions_Hash(hash)
            .orElseGet(
                () -> {
                  QualityCheck newCheck = new QualityCheck(name, "");
                  QualityCheckVersion newVersion = new QualityCheckVersion(newCheck, 1, "", hash);
                  newCheck.addVersion(newVersion);
                  return qualityCheckRepository.save(newCheck);
                });
    return qualityCheck.getVersions().stream()
        .filter(version -> version.getHash().equals(hash))
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalStateException(
                    "No version with hash '%s' found for quality check".formatted(hash)));
  }

  private void verifyAuthorization(String agentId) {
    UserDTO currentUser = authenticationContextService.getCurrentUser();
    if (!isAuthorizedToCreateReport(currentUser, agentId)) {
      throw new AccessDeniedException(
          "User is not authorized to create reports for agent: " + agentId);
    }
  }

  private boolean isAuthorizedToCreateReport(UserDTO user, String agentId) {
    boolean isAdmin = user.getRoles() != null && user.getRoles().contains(UserRole.ADMIN);
    boolean isLinkedToAgent = agentId.equals(user.getAgentId());
    return isAdmin || isLinkedToAgent;
  }

  @Override
  @Transactional(readOnly = true)
  public ReportDTO findById(String id) {
    Report report =
        reportRepository
            .findById(id)
            .orElseThrow(
                () -> new EntityNotFoundException("Report with ID %s not found".formatted(id)));
    ReportDTO dto = convertToDTO(report);
    attachPublications(List.of(dto));
    return dto;
  }

  @Override
  @Transactional(readOnly = true)
  public List<ReportDTO> findByAgentId(String agentId) {
    List<Report> reports =
        agentRepository
            .findById(agentId)
            .orElseThrow(() -> new EntityNotFoundException(agentId))
            .getReports();
    return convertToDTOs(reports);
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<ReportDTO> findByAgentId(String agentId, FilterDTO filter) {
    if (!agentRepository.existsById(agentId)) {
      throw new EntityNotFoundException(agentId);
    }

    FilterDTO normalizedFilter = normalizeFilter(filter);
    Sort.Direction direction =
        normalizedFilter.getOrder() == FilterDTO.SortOrder.DESC
            ? Sort.Direction.DESC
            : Sort.Direction.ASC;

    Sort sort = Sort.by(direction, normalizedFilter.getSort());
    PageRequest pageRequest =
        PageRequest.of(normalizedFilter.getPage(), normalizedFilter.getSize(), sort);
    Page<Report> page = reportRepository.findByAgentId(agentId, pageRequest);

    List<ReportDTO> content = convertToDTOs(page.getContent());
    return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements());
  }

  @Override
  @Transactional(readOnly = true)
  public List<ReportDTO> findAll() {
    return convertToDTOs(reportRepository.findAll());
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<ReportDTO> findAll(FilterDTO filter) {
    FilterDTO normalizedFilter = normalizeFilter(filter);
    Sort.Direction direction =
        normalizedFilter.getOrder() == FilterDTO.SortOrder.DESC
            ? Sort.Direction.DESC
            : Sort.Direction.ASC;

    Sort sort = Sort.by(direction, normalizedFilter.getSort());
    PageRequest pageRequest =
        PageRequest.of(normalizedFilter.getPage(), normalizedFilter.getSize(), sort);
    Page<Report> page = reportRepository.findAll(pageRequest);

    List<ReportDTO> content = convertToDTOs(page.getContent());
    return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements());
  }

  @Override
  @Transactional(readOnly = true)
  public long countAll() {
    return reportRepository.count();
  }

  private ReportDTO convertToDTO(Report report) {
    return modelMapper.map(report, ReportDTO.class);
  }

  private List<ReportDTO> convertToDTOs(List<Report> reports) {
    List<ReportDTO> dtos = reports.stream().map(this::convertToDTO).toList();
    attachPublications(dtos);
    return dtos;
  }

  private void attachPublications(List<ReportDTO> reports) {
    List<String> reportIds =
        reports.stream().map(ReportDTO::getId).filter(Objects::nonNull).toList();
    if (reportIds.isEmpty()) {
      return;
    }
    Map<String, ReportPublicationDTO> publications =
        reportPublicationService.findPublications(reportIds);
    for (ReportDTO dto : reports) {
      if (dto.getId() != null) {
        dto.setPublication(publications.get(dto.getId()));
      }
    }
  }

  private FilterDTO normalizeFilter(FilterDTO filter) {
    if (filter.getOrder() == null) {
      filter.setOrder(FilterDTO.SortOrder.ASC);
    }

    if (filter.getSort() == null || filter.getSort().isBlank()) {
      filter.setSort("timestamp");
      filter.setOrder(FilterDTO.SortOrder.DESC);
    }

    return filter;
  }
}
