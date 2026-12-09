package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.DataStore;
import eu.bbmri_eric.quality.agent.dataquality.DataStoreFactory;
import eu.bbmri_eric.quality.agent.dataquality.ReportService;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportCreateDTO;
import eu.bbmri_eric.quality.agent.dataquality.dto.ReportDTO;
import eu.bbmri_eric.quality.agent.server.CentralServerClient;
import eu.bbmri_eric.quality.agent.server.CentralServerClientFactory;
import eu.bbmri_eric.quality.agent.server.domain.Server;
import eu.bbmri_eric.quality.agent.server.domain.ServerConnectionStatus;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * A report marked local only must never reach a central server and must never be marked shared,
 * while later shared reports are delivered normally and stamped with the first successful send.
 */
@SpringBootTest
@WithUserDetails("admin")
class ReportSendSharingIntegrationTest {

  private static final String SERVER_URL = "https://send-sharing.example.com";

  @Autowired private ReportService reportService;
  @Autowired private SettingsService settingsService;
  @MockitoSpyBean private ServerRepository serverRepository;

  @MockitoBean private CentralServerClientFactory clientFactory;
  @MockitoBean private DataStoreFactory dataStoreFactory;

  private final CentralServerClient client = mock(CentralServerClient.class);
  private final DataStore dataStore = mock(DataStore.class);

  private Server server;
  private final List<Long> createdReportIds = new ArrayList<>();

  @BeforeEach
  void setUp() {
    when(dataStoreFactory.resolveDataStore()).thenReturn(dataStore);
    when(dataStore.countPatients()).thenReturn(1000);
    when(dataStore.countSecondaryEntities()).thenReturn(2500);
    server =
        serverRepository.save(
            new Server(
                SERVER_URL,
                "Sharing Test Central",
                "client-id",
                "client-secret",
                ServerConnectionStatus.ACTIVE));
  }

  @AfterEach
  void tearDown() {
    createdReportIds.forEach(reportService::delete);
    serverRepository.deleteById(server.getId());
    settingsService.updateSettings(SettingsDTO.builder().automaticReporting(true).build());
  }

  @Test
  void localOnlyReport_staysUnsentWhileTheNextSharedReportIsDelivered() throws Exception {
    when(clientFactory.createClient(any(), any(), any(), any())).thenReturn(client);

    ReportCreateDTO local = new ReportCreateDTO();
    local.setSendToServers(false);
    Long localReportId = createReport(local);
    awaitReportStatus(localReportId, ReportStatus.GENERATED);

    Long sharedReportId = createReport(new ReportCreateDTO());
    awaitReportStatus(sharedReportId, ReportStatus.GENERATED);
    verify(client, timeout(10_000)).sendReport(any());

    verify(clientFactory, times(1)).createClient(any(), any(), any(), any());
    verify(client, times(1)).sendReport(any());
    assertThat(reportService.findById(sharedReportId).getSharedAt()).isNotNull();
    ReportDTO localReport = reportService.findById(localReportId);
    assertThat(localReport.getSendToServers()).isFalse();
    assertThat(localReport.getSharedAt()).isNull();
  }

  @Test
  void automaticReportingOff_keepsReportsLocalUnlessExplicitlySent() throws Exception {
    when(clientFactory.createClient(any(), any(), any(), any())).thenReturn(client);
    settingsService.updateSettings(SettingsDTO.builder().automaticReporting(false).build());

    Long localReportId = createReport(new ReportCreateDTO());
    awaitReportStatus(localReportId, ReportStatus.GENERATED);
    assertThat(reportService.findById(localReportId).getSendToServers()).isFalse();

    ReportCreateDTO explicit = new ReportCreateDTO();
    explicit.setSendToServers(true);
    Long sharedReportId = createReport(explicit);
    awaitReportStatus(sharedReportId, ReportStatus.GENERATED);
    verify(client, timeout(10_000)).sendReport(any());

    verify(clientFactory, times(1)).createClient(any(), any(), any(), any());
    assertThat(reportService.findById(sharedReportId).getSharedAt()).isNotNull();
    assertThat(reportService.findById(localReportId).getSharedAt()).isNull();
  }

  @Test
  void failedSend_leavesSharedAtNull() {
    when(clientFactory.createClient(any(), any(), any(), any()))
        .thenThrow(new RuntimeException("Simulated send failure"));

    Long reportId = createReport(new ReportCreateDTO());
    awaitReportStatus(reportId, ReportStatus.GENERATED);
    verify(clientFactory, timeout(10_000)).createClient(any(), any(), any(), any());

    assertThat(reportService.findById(reportId).getSharedAt()).isNull();
  }

  private Long createReport(ReportCreateDTO createDTO) {
    Long id = reportService.create(createDTO).getId();
    createdReportIds.add(id);
    return id;
  }

  private void awaitReportStatus(Long reportId, ReportStatus expected) {
    await()
        .atMost(Duration.ofSeconds(30))
        .pollInterval(Duration.ofMillis(200))
        .untilAsserted(
            () -> assertThat(reportService.findById(reportId).getStatus()).isEqualTo(expected));
  }
}
