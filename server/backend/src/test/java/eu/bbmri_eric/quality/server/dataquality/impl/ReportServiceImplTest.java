package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.server.common.EntityNotFoundException;
import eu.bbmri_eric.quality.server.common.dto.FilterDTO;
import eu.bbmri_eric.quality.server.common.dto.PageResponse;
import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import eu.bbmri_eric.quality.server.dataquality.domain.Report;
import eu.bbmri_eric.quality.server.dataquality.dto.QualityCheckResultDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportCreateRequest;
import eu.bbmri_eric.quality.server.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.server.dataquality.event.ReportSubmittedEvent;
import eu.bbmri_eric.quality.server.setting.SettingService;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;

/** Unit tests for ReportServiceImpl. */
@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

  @Mock private AgentRepository agentRepository;
  @Mock private ReportRepository reportRepository;
  @Mock private QualityCheckRepository qualityCheckRepository;
  @Mock private AuthenticationContextService authenticationContextService;
  @Mock private ApplicationEventPublisher eventPublisher;
  @Mock private ModelMapper modelMapper;
  @Mock private SettingService settingService;
  @Mock private PlatformTransactionManager transactionManager;

  private ReportServiceImpl reportService;

  private static final String AGENT_ID = "agent-001";

  @BeforeEach
  void setUp() {
    reportService =
        new ReportServiceImpl(
            agentRepository,
            reportRepository,
            qualityCheckRepository,
            authenticationContextService,
            eventPublisher,
            modelMapper,
            settingService,
            transactionManager);
  }

  @Test
  @DisplayName("create_withUnknownCheckHashAndUnsetRetention_registersCheckAndPublishesEvent")
  void create_withUnknownCheckHashAndUnsetRetention_registersCheckAndPublishesEvent() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "check", 42.0)));
    QualityCheck registered = new QualityCheck("check", "");
    registered.addVersion(new QualityCheckVersion(registered, 1, "", "hash-1"));
    when(qualityCheckRepository.findByVersions_Hash("hash-1"))
        .thenReturn(Optional.empty(), Optional.of(registered));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(settingService.getSettings()).thenReturn(null);
    ReportDTO mapped = new ReportDTO();
    when(modelMapper.map(any(Report.class), eq(ReportDTO.class))).thenReturn(mapped);

    ReportDTO result = reportService.create(AGENT_ID, request);

    assertSame(mapped, result);
    ArgumentCaptor<ReportSubmittedEvent> eventCaptor =
        ArgumentCaptor.forClass(ReportSubmittedEvent.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertEquals(AGENT_ID, eventCaptor.getValue().getAgentId());
    verify(agentRepository).saveAndFlush(agent);
    assertEquals(1, agent.getReports().size());
    ArgumentCaptor<QualityCheck> savedCheck = ArgumentCaptor.forClass(QualityCheck.class);
    verify(qualityCheckRepository).saveAndFlush(savedCheck.capture());
    assertEquals("check", savedCheck.getValue().getName());
    assertTrue(
        savedCheck.getValue().getVersions().stream()
            .anyMatch(version -> "hash-1".equals(version.getHash())));
    verify(transactionManager).commit(any());
  }

  @Test
  @DisplayName("create_whenCheckRegisteredConcurrently_usesExistingCheck")
  void create_whenCheckRegisteredConcurrently_usesExistingCheck() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "check", 42.0)));
    when(qualityCheckRepository.saveAndFlush(any(QualityCheck.class)))
        .thenThrow(new DataIntegrityViolationException("concurrent insert"));
    QualityCheck existing = new QualityCheck("check", "");
    QualityCheckVersion existingVersion = new QualityCheckVersion(existing, 1, "", "hash-1");
    existing.addVersion(existingVersion);
    when(qualityCheckRepository.findByVersions_Hash("hash-1"))
        .thenReturn(Optional.empty(), Optional.of(existing));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(settingService.getSettings()).thenReturn(null);
    ReportDTO mapped = new ReportDTO();
    when(modelMapper.map(any(Report.class), eq(ReportDTO.class))).thenReturn(mapped);

    ReportDTO result = reportService.create(AGENT_ID, request);

    assertSame(mapped, result);
    assertEquals(1, agent.getReports().size());
    assertSame(
        existingVersion, agent.getReports().get(0).getQualityCheckResults().get(0).getVersion());
    verify(transactionManager).rollback(any());
  }

  @Test
  @DisplayName("create_withKnownCheckHash_doesNotRegister")
  void create_withKnownCheckHash_doesNotRegister() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    QualityCheck known = new QualityCheck("known", "");
    known.addVersion(new QualityCheckVersion(known, 1, "", "hash-1"));
    when(qualityCheckRepository.findByVersions_Hash("hash-1")).thenReturn(Optional.of(known));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "known", 1.0)));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(settingService.getSettings()).thenReturn(null);
    ReportDTO mapped = new ReportDTO();
    when(modelMapper.map(any(Report.class), eq(ReportDTO.class))).thenReturn(mapped);

    assertSame(mapped, reportService.create(AGENT_ID, request));

    verify(qualityCheckRepository, never()).saveAndFlush(any(QualityCheck.class));
    verify(transactionManager, never()).getTransaction(any());
  }

  @Test
  @DisplayName("create_whenKnownCheckHasNoMatchingVersion_throwsIllegalStateException")
  void create_whenKnownCheckHasNoMatchingVersion_throwsIllegalStateException() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    QualityCheck known = new QualityCheck("known", "");
    known.addVersion(new QualityCheckVersion(known, 1, "", "other-hash"));
    when(qualityCheckRepository.findByVersions_Hash("wanted-hash")).thenReturn(Optional.of(known));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("wanted-hash", "known", 1.0)));

    IllegalStateException exception =
        assertThrows(IllegalStateException.class, () -> reportService.create(AGENT_ID, request));

    assertEquals(
        "No version with hash 'wanted-hash' found for quality check", exception.getMessage());
  }

  @Test
  @DisplayName("create_byUserWithoutAdminOrAgentLink_throwsAccessDeniedException")
  void create_byUserWithoutAdminOrAgentLink_throwsAccessDeniedException() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser("other-agent", Set.of()));

    AccessDeniedException exception =
        assertThrows(
            AccessDeniedException.class,
            () ->
                reportService.create(
                    AGENT_ID, new ReportCreateRequest(List.of(new QualityCheckResultDTO()))));

    assertEquals(
        "User is not authorized to create reports for agent: " + AGENT_ID, exception.getMessage());
    verify(agentRepository, never()).findById(any());
  }

  @Test
  @DisplayName("findByAgentIdList_withUnknownAgent_throwsEntityNotFoundException")
  void findByAgentIdList_withUnknownAgent_throwsEntityNotFoundException() {
    when(agentRepository.findById("missing")).thenReturn(Optional.empty());

    assertThrows(EntityNotFoundException.class, () -> reportService.findByAgentId("missing"));
  }

  @Test
  @DisplayName("findByAgentIdList_withReports_mapsEveryReport")
  void findByAgentIdList_withReports_mapsEveryReport() {
    Agent agent = new Agent(AGENT_ID);
    Report first = new Report();
    Report second = new Report();
    agent.addReport(first);
    agent.addReport(second);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    ReportDTO firstDto = new ReportDTO();
    ReportDTO secondDto = new ReportDTO();
    when(modelMapper.map(first, ReportDTO.class)).thenReturn(firstDto);
    when(modelMapper.map(second, ReportDTO.class)).thenReturn(secondDto);

    List<ReportDTO> result = reportService.findByAgentId(AGENT_ID);

    assertEquals(List.of(firstDto, secondDto), result);
  }

  @Test
  @DisplayName("findAllList_mapsEveryReport")
  void findAllList_mapsEveryReport() {
    Report report = new Report();
    when(reportRepository.findAll()).thenReturn(List.of(report));
    ReportDTO dto = new ReportDTO();
    when(modelMapper.map(report, ReportDTO.class)).thenReturn(dto);

    assertEquals(List.of(dto), reportService.findAll());
  }

  @Test
  @DisplayName("findAllPaged_withDefaults_queriesTimestampDescending")
  void findAllPaged_withDefaults_queriesTimestampDescending() {
    @SuppressWarnings("unchecked")
    Page<Report> page = mock(Page.class);
    when(page.getContent()).thenReturn(List.of());
    when(reportRepository.findAll(any(Pageable.class))).thenReturn(page);

    PageResponse<ReportDTO> result = reportService.findAll(new FilterDTO());

    ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(reportRepository).findAll(pageableCaptor.capture());
    assertEquals(Sort.by(Sort.Direction.DESC, "timestamp"), pageableCaptor.getValue().getSort());
    assertEquals(0, result.getContent().size());
  }

  @Test
  @DisplayName("findByAgentIdPaged_withUnknownAgent_throwsEntityNotFoundException")
  void findByAgentIdPaged_withUnknownAgent_throwsEntityNotFoundException() {
    when(agentRepository.existsById("missing")).thenReturn(false);

    assertThrows(
        EntityNotFoundException.class,
        () -> reportService.findByAgentId("missing", new FilterDTO()));
  }

  private static UserDTO agentUser(String agentId, Set<UserRole> roles) {
    UserDTO user = new UserDTO("user", 1L);
    user.setAgentId(agentId);
    user.setRoles(roles);
    return user;
  }
}
