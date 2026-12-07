package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.server.ServerService;
import eu.bbmri_eric.quality.agent.server.domain.ServerConnectionStatus;
import eu.bbmri_eric.quality.agent.server.dto.ServerCreateDto;
import eu.bbmri_eric.quality.agent.server.dto.ServerDto;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class AutoServerRegistrationTest {

  private static final String URL = "https://central.example.com";

  private ServerService serverService;
  private AutoServerRegistration registration;

  @BeforeEach
  void setUp() {
    serverService = mock(ServerService.class);
    registration = new AutoServerRegistration(serverService);
    ReflectionTestUtils.setField(registration, "reportingServerName", "Central Reporting Server");
  }

  private void withUrl(String url) {
    ReflectionTestUtils.setField(registration, "reportingServerUrl", url);
  }

  @Test
  void run_whenUrlConfiguredAndUnknown_shouldCreateServerWithTrimmedUrl() {
    withUrl("  " + URL + "  ");
    when(serverService.findAll()).thenReturn(List.of());
    when(serverService.create(any()))
        .thenReturn(new ServerDto("1", URL, "Central Reporting Server", null));

    registration.run(null);

    ArgumentCaptor<ServerCreateDto> captor = ArgumentCaptor.forClass(ServerCreateDto.class);
    verify(serverService).create(captor.capture());
    assertThat(captor.getValue().getUrl()).isEqualTo(URL);
    assertThat(captor.getValue().getName()).isEqualTo("Central Reporting Server");
  }

  @Test
  void run_whenUrlAlreadyRegistered_shouldNotCreateDuplicate() {
    withUrl(URL);
    when(serverService.findAll())
        .thenReturn(List.of(new ServerDto("1", URL, "Existing", ServerConnectionStatus.ACTIVE)));

    registration.run(null);

    verify(serverService, never()).create(any());
  }

  @Test
  void run_whenNoUrlConfigured_shouldNotTouchServerService() {
    withUrl("");

    registration.run(null);

    verifyNoInteractions(serverService);
  }

  @Test
  void run_whenUrlIsBlankWhitespace_shouldNotTouchServerService() {
    withUrl("   ");

    registration.run(null);

    verifyNoInteractions(serverService);
  }

  @Test
  void run_whenUrlIsNull_shouldNotTouchServerService() {
    registration.run(null);

    verifyNoInteractions(serverService);
  }

  @Test
  void run_whenAnotherUrlIsRegistered_shouldStillCreateConfiguredOne() {
    withUrl(URL);
    when(serverService.findAll())
        .thenReturn(List.of(new ServerDto("1", "https://other.example.com", "Other", null)));
    when(serverService.create(any())).thenReturn(new ServerDto("2", URL, "Central", null));

    registration.run(null);

    verify(serverService).create(any(ServerCreateDto.class));
  }

  @Test
  void run_whenCreationFails_shouldSwallowFailureAfterAttempt() {
    withUrl(URL);
    when(serverService.findAll()).thenReturn(List.of());
    when(serverService.create(any())).thenThrow(new RuntimeException("central unreachable"));

    assertDoesNotThrow(() -> registration.run(null));

    verify(serverService).create(any(ServerCreateDto.class));
  }
}
