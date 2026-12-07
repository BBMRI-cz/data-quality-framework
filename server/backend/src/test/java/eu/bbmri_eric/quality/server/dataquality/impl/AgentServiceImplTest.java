package eu.bbmri_eric.quality.server.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.server.common.EntityAlreadyExistsException;
import eu.bbmri_eric.quality.server.dataquality.domain.Agent;
import eu.bbmri_eric.quality.server.dataquality.domain.AgentInteraction;
import eu.bbmri_eric.quality.server.dataquality.domain.AgentInteractionType;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentInteractionDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentRegistrationRequest;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentUpdateRequest;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import eu.bbmri_eric.quality.server.user.UserService;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.dao.DataIntegrityViolationException;

/** Unit tests for AgentServiceImpl. */
@ExtendWith(MockitoExtension.class)
class AgentServiceImplTest {

  @Mock private AgentRepository agentRepository;
  @Mock private ModelMapper modelMapper;
  @Mock private UserService userService;
  @Mock private AuthenticationContextService authenticationContextService;

  private AgentServiceImpl agentService;

  private static final String AGENT_ID = "agent-001";

  @BeforeEach
  void setUp() {
    agentService =
        new AgentServiceImpl(
            agentRepository, modelMapper, userService, authenticationContextService);
  }

  @Test
  @DisplayName("create_whenSaveViolatesIntegrity_throwsEntityAlreadyExistsException")
  void create_whenSaveViolatesIntegrity_throwsEntityAlreadyExistsException() {
    when(agentRepository.findByIdForUpdate(AGENT_ID)).thenReturn(Optional.empty());
    when(agentRepository.findFirstByIpAddress("10.0.0.1")).thenReturn(Optional.empty());
    when(agentRepository.save(any(Agent.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate key"));

    EntityAlreadyExistsException exception =
        assertThrows(
            EntityAlreadyExistsException.class,
            () -> agentService.create(new AgentRegistrationRequest(AGENT_ID, "1.0"), "10.0.0.1"));

    assertEquals("Agent agent-001 already exists", exception.getMessage());
  }

  @Test
  @DisplayName("update_withChangedVersion_setsVersionAndRecordsInteraction")
  void update_withChangedVersion_setsVersionAndRecordsInteraction() {
    Agent agent = new Agent(AGENT_ID);
    agent.setVersion("1.0");
    int before = countVersionUpdates(agent);
    when(authenticationContextService.getCurrentUser()).thenReturn(linkedUser(AGENT_ID));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    AgentDTO mapped = new AgentDTO();
    when(modelMapper.map(agent, AgentDTO.class)).thenReturn(mapped);
    AgentUpdateRequest request = new AgentUpdateRequest();
    request.setVersion("2.0");

    AgentDTO result = agentService.update(request, AGENT_ID);

    assertSame(mapped, result);
    assertEquals("2.0", agent.getVersion());
    assertTrue(countVersionUpdates(agent) > before);
  }

  @Test
  @DisplayName("update_withSameVersion_doesNotRecordVersionUpdateInteraction")
  void update_withSameVersion_doesNotRecordVersionUpdateInteraction() {
    Agent agent = new Agent(AGENT_ID);
    agent.setVersion("2.0");
    int before = countVersionUpdates(agent);
    when(authenticationContextService.getCurrentUser()).thenReturn(linkedUser(AGENT_ID));
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(modelMapper.map(agent, AgentDTO.class)).thenReturn(new AgentDTO());
    AgentUpdateRequest request = new AgentUpdateRequest();
    request.setVersion("2.0");

    agentService.update(request, AGENT_ID);

    assertEquals(before, countVersionUpdates(agent));
  }

  @Test
  @DisplayName("findById_delegatesWithoutExpandingInteractionsOrPinging")
  void findById_delegatesWithoutExpandingInteractionsOrPinging() {
    Agent agent = new Agent(AGENT_ID);
    when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
    when(authenticationContextService.getCurrentUser()).thenReturn(linkedUser("other-agent"));
    AgentDTO mapped = new AgentDTO();
    when(modelMapper.map(agent, AgentDTO.class)).thenReturn(mapped);

    AgentDTO result = agentService.findById(AGENT_ID);

    assertSame(mapped, result);
    assertFalse(
        agent.getInteractions().stream()
            .map(AgentInteraction::getType)
            .anyMatch(AgentInteractionType.PING::equals));
    verify(modelMapper, never()).map(any(AgentInteraction.class), eq(AgentInteractionDTO.class));
  }

  private static int countVersionUpdates(Agent agent) {
    return (int)
        agent.getInteractions().stream()
            .map(AgentInteraction::getType)
            .filter(AgentInteractionType.VERSION_UPDATE::equals)
            .count();
  }

  private static UserDTO linkedUser(String agentId) {
    UserDTO user = new UserDTO("user", 1L);
    user.setAgentId(agentId);
    return user;
  }
}
