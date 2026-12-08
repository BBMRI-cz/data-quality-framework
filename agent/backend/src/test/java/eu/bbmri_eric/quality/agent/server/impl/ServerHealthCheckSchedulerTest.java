package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.server.CentralServerClient;
import eu.bbmri_eric.quality.agent.server.CentralServerClientFactory;
import eu.bbmri_eric.quality.agent.server.domain.InteractionType;
import eu.bbmri_eric.quality.agent.server.domain.Server;
import eu.bbmri_eric.quality.agent.server.domain.ServerConnectionStatus;
import eu.bbmri_eric.quality.agent.server.domain.ServerInteraction;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ServerHealthCheckSchedulerTest {

  private static final String SERVER_URL = "https://central.example.com";

  private ServerRepository serverRepository;
  private CentralServerClientFactory clientFactory;
  private CentralServerClient client;
  private ServerHealthCheckScheduler scheduler;

  @BeforeEach
  void setUp() throws Exception {
    serverRepository = mock(ServerRepository.class);
    clientFactory = mock(CentralServerClientFactory.class);
    client = mock(CentralServerClient.class);
    SettingsService settingsService = mock(SettingsService.class);
    when(settingsService.getSettings())
        .thenReturn(SettingsDTO.builder().agentId("agent-1").build());
    when(clientFactory.createClient(any(), any(), any(), any())).thenReturn(client);
    scheduler = new ServerHealthCheckScheduler(serverRepository, settingsService, clientFactory);
  }

  private Server server(ServerConnectionStatus status) {
    return new Server(SERVER_URL, "Central Server", "client-1", "secret-1", status);
  }

  @Test
  void checkPendingServerStatuses_whenServerBecameActive_shouldActivateAndSave() throws Exception {
    Server server = server(ServerConnectionStatus.PENDING);
    when(serverRepository.findAllByStatusIs(ServerConnectionStatus.PENDING))
        .thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenReturn(ServerConnectionStatus.ACTIVE);

    scheduler.checkPendingServerStatuses();

    assertThat(server.getStatus()).isEqualTo(ServerConnectionStatus.ACTIVE);
    verify(serverRepository).save(server);
    verify(clientFactory).createClient("agent-1", SERVER_URL, "client-1", "secret-1");
  }

  @Test
  void checkPendingServerStatuses_whenStatusUnchanged_shouldStillPersistWithoutExtraInteraction()
      throws Exception {
    Server server = server(ServerConnectionStatus.PENDING);
    int interactionsBefore = server.getInteractions().size();
    when(serverRepository.findAllByStatusIs(ServerConnectionStatus.PENDING))
        .thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenReturn(ServerConnectionStatus.PENDING);

    scheduler.checkPendingServerStatuses();

    assertThat(server.getStatus()).isEqualTo(ServerConnectionStatus.PENDING);
    assertThat(server.getInteractions()).hasSize(interactionsBefore);
    verify(serverRepository).save(server);
  }

  @Test
  void checkAllServerStatuses_whenCheckFails_shouldSetErrorAndRecordStatusCheckInteraction()
      throws Exception {
    Server server = server(ServerConnectionStatus.ACTIVE);
    when(serverRepository.findAll()).thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenThrow(new RuntimeException("central unreachable"));

    scheduler.checkAllServerStatuses();

    assertThat(server.getStatus()).isEqualTo(ServerConnectionStatus.ERROR);
    ServerInteraction recorded =
        server.getInteractions().stream()
            .filter(i -> i.getType() == InteractionType.STATUS_CHECK)
            .findFirst()
            .orElseThrow();
    assertThat(recorded.getDescription()).isEqualTo("central unreachable");
    verify(serverRepository).save(server);
  }

  @Test
  void checkAllServerStatuses_whenErrorHasNoMessage_shouldRecordExceptionType() throws Exception {
    Server server = server(ServerConnectionStatus.ACTIVE);
    when(serverRepository.findAll()).thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenThrow(new IllegalStateException());

    scheduler.checkAllServerStatuses();

    assertThat(server.getInteractions())
        .anySatisfy(i -> assertThat(i.getDescription()).isEqualTo("IllegalStateException"));
  }

  @Test
  void checkAllServerStatuses_whenErrorIsHuge_shouldTruncateRecordedMessage() throws Exception {
    Server server = server(ServerConnectionStatus.ACTIVE);
    when(serverRepository.findAll()).thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenThrow(new RuntimeException("e".repeat(600)));

    scheduler.checkAllServerStatuses();

    assertThat(server.getInteractions())
        .filteredOn(i -> i.getType() == InteractionType.STATUS_CHECK)
        .allSatisfy(i -> assertThat(i.getDescription()).hasSize(500));
  }

  @Test
  void checkAllServerStatuses_whenErrorRecovers_shouldSetActiveAgain() throws Exception {
    Server server = server(ServerConnectionStatus.ERROR);
    when(serverRepository.findAll()).thenReturn(List.of(server));
    when(client.checkRegistrationStatus()).thenReturn(ServerConnectionStatus.ACTIVE);

    scheduler.checkAllServerStatuses();

    assertThat(server.getStatus()).isEqualTo(ServerConnectionStatus.ACTIVE);
  }

  @Test
  void checkAllServerStatuses_shouldCheckEveryServerAndPropagateCredentials() throws Exception {
    Server first = new Server("https://one.example.com", "One", "cid-1", "sec-1", null);
    Server second = new Server("https://two.example.com", "Two", "cid-2", "sec-2", null);
    when(serverRepository.findAll()).thenReturn(List.of(first, second));
    when(client.checkRegistrationStatus()).thenReturn(ServerConnectionStatus.ACTIVE);

    scheduler.checkAllServerStatuses();

    verify(clientFactory).createClient("agent-1", "https://one.example.com", "cid-1", "sec-1");
    verify(clientFactory).createClient("agent-1", "https://two.example.com", "cid-2", "sec-2");
    verify(serverRepository).save(first);
    verify(serverRepository).save(second);
    assertThat(first.getStatus()).isEqualTo(ServerConnectionStatus.ACTIVE);
  }

  @Test
  void checkPendingServerStatuses_shouldOnlyQueryPendingServers() {
    when(serverRepository.findAllByStatusIs(ServerConnectionStatus.PENDING)).thenReturn(List.of());

    scheduler.checkPendingServerStatuses();

    verify(serverRepository).findAllByStatusIs(ServerConnectionStatus.PENDING);
    verify(serverRepository, never()).findAll();
  }
}
