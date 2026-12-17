package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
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
import eu.bbmri_eric.quality.server.dataquality.dto.ReportFilterDTO;
import eu.bbmri_eric.quality.server.dataquality.event.ReportSubmittedEvent;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

/** Unit tests for ReportServiceImpl. */
@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

  @Mock private AgentRepository agentRepository;
  @Mock private ReportRepository reportRepository;
  @Mock private QualityCheckRepository qualityCheckRepository;
  @Mock private AuthenticationContextService authenticationContextService;
  @Mock private ApplicationEventPublisher eventPublisher;
  @Mock private ModelMapper modelMapper;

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
            modelMapper);
  }

  @Test
  @DisplayName("create_withUnknownCheckHash_registersCheckAndPublishesEvent")
  void create_withUnknownCheckHash_registersCheckAndPublishesEvent() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "check", 42.0)));
    when(qualityCheckRepository.findByVersions_Hash("hash-1")).thenReturn(Optional.empty());
    when(qualityCheckRepository.save(any(QualityCheck.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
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
    ArgumentCaptor<QualityCheck> checkCaptor = ArgumentCaptor.forClass(QualityCheck.class);
    verify(qualityCheckRepository).save(checkCaptor.capture());
    assertEquals("check", checkCaptor.getValue().getName());
    assertEquals(
        Set.of("hash-1"),
        checkCaptor.getValue().getVersions().stream()
            .map(QualityCheckVersion::getHash)
            .collect(java.util.stream.Collectors.toSet()));
  }

  @Test
  @DisplayName("create_withUnknownCheckHash_locksHashBeforeRegistering")
  void create_withUnknownCheckHash_locksHashBeforeRegistering() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "check", 42.0)));
    when(qualityCheckRepository.findByVersions_Hash("hash-1")).thenReturn(Optional.empty());
    when(qualityCheckRepository.save(any(QualityCheck.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(modelMapper.map(any(Report.class), eq(ReportDTO.class))).thenReturn(new ReportDTO());

    reportService.create(AGENT_ID, request);

    InOrder inOrder = inOrder(qualityCheckRepository);
    inOrder.verify(qualityCheckRepository).lockRegistration("hash-1");
    inOrder.verify(qualityCheckRepository).save(any(QualityCheck.class));
  }

  @Test
  @DisplayName("create_withKnownCheckHash_doesNotLock")
  void create_withKnownCheckHash_doesNotLock() {
    when(authenticationContextService.getCurrentUser())
        .thenReturn(agentUser(AGENT_ID, Set.of(UserRole.ADMIN)));
    QualityCheck known = new QualityCheck("known", "");
    known.addVersion(new QualityCheckVersion(known, 1, "", "hash-1"));
    when(qualityCheckRepository.findByVersions_Hash("hash-1")).thenReturn(Optional.of(known));
    ReportCreateRequest request =
        new ReportCreateRequest(List.of(new QualityCheckResultDTO("hash-1", "known", 1.0)));
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(modelMapper.map(any(Report.class), eq(ReportDTO.class))).thenReturn(new ReportDTO());

    reportService.create(AGENT_ID, request);

    verify(qualityCheckRepository, never()).lockRegistration(any());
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
        () -> reportService.findByAgentId("missing", new ReportFilterDTO()));
  }

  @Test
  @DisplayName("findByAgentIdPaged_withBefore_queriesReportsBeforeThatInstant")
  void findByAgentIdPaged_withBefore_queriesReportsBeforeThatInstant() {
    Instant cutoff = Instant.parse("2026-12-09T00:00:00Z");
    ReportFilterDTO filter = new ReportFilterDTO();
    filter.setBefore(cutoff);
    when(agentRepository.existsById(AGENT_ID)).thenReturn(true);
    @SuppressWarnings("unchecked")
    Page<Report> page = mock(Page.class);
    when(page.getContent()).thenReturn(List.of());
    when(reportRepository.findByAgentIdAndTimestampBefore(eq(AGENT_ID), eq(cutoff), any()))
        .thenReturn(page);

    PageResponse<ReportDTO> result = reportService.findByAgentId(AGENT_ID, filter);

    verify(reportRepository).findByAgentIdAndTimestampBefore(eq(AGENT_ID), eq(cutoff), any());
    verify(reportRepository, never()).findByAgentId(any(), any(Pageable.class));
    assertEquals(0, result.getContent().size());
  }

  @Test
  @DisplayName("findByAgentIdPaged_withoutBefore_queriesAllAgentReports")
  void findByAgentIdPaged_withoutBefore_queriesAllAgentReports() {
    when(agentRepository.existsById(AGENT_ID)).thenReturn(true);
    @SuppressWarnings("unchecked")
    Page<Report> page = mock(Page.class);
    when(page.getContent()).thenReturn(List.of());
    when(reportRepository.findByAgentId(eq(AGENT_ID), any(Pageable.class))).thenReturn(page);

    reportService.findByAgentId(AGENT_ID, new ReportFilterDTO());

    verify(reportRepository).findByAgentId(eq(AGENT_ID), any(Pageable.class));
    verify(reportRepository, never()).findByAgentIdAndTimestampBefore(any(), any(), any());
  }

  private static UserDTO agentUser(String agentId, Set<UserRole> roles) {
    UserDTO user = new UserDTO("user", 1L);
    user.setAgentId(agentId);
    user.setRoles(roles);
    return user;
  }
}
