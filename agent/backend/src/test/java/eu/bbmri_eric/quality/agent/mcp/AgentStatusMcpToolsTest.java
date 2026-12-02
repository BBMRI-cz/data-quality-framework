package eu.bbmri_eric.quality.agent.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.DataStore;
import eu.bbmri_eric.quality.agent.dataquality.DataStoreFactory;
import eu.bbmri_eric.quality.agent.dataquality.dto.DBStatus;
import eu.bbmri_eric.quality.agent.dataquality.dto.DatabaseHealthDTO;
import eu.bbmri_eric.quality.agent.server.ServerService;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class AgentStatusMcpToolsTest {

  private final DataStoreFactory dataStoreFactory = mock(DataStoreFactory.class);
  private final DataStore dataStore = mock(DataStore.class);
  private final AgentStatusMcpTools tools =
      new AgentStatusMcpTools(
          dataStoreFactory, mock(SettingsService.class), mock(ServerService.class));

  @Test
  void getHealth_fhirUp_returnsUpStatus() throws Exception {
    when(dataStoreFactory.resolveDataStore()).thenReturn(dataStore);
    when(dataStore.checkHealth())
        .thenReturn(new JSONObject("{\"status\":\"UP\",\"details\":null}"));

    DatabaseHealthDTO health = tools.getHealth();

    assertThat(health.getStatus()).isEqualTo(DBStatus.UP);
    assertThat(health.getError()).isNull();
    verify(dataStore).checkHealth();
    verifyNoMoreInteractions(dataStore);
  }

  @Test
  void getHealth_fhirDown_returnsDownWithMappedError() throws Exception {
    when(dataStoreFactory.resolveDataStore()).thenReturn(dataStore);
    JSONObject details = new JSONObject().put("error", "I/O error on GET request for /metadata");
    when(dataStore.checkHealth())
        .thenReturn(new JSONObject().put("status", "DOWN").put("details", details));

    DatabaseHealthDTO health = tools.getHealth();

    assertThat(health.getStatus()).isEqualTo(DBStatus.DOWN);
    assertThat(health.getError()).isEqualTo("I/O error on GET request for /metadata");
    assertThat(health.getDetails()).isNull();
    verify(dataStore).checkHealth();
    verifyNoMoreInteractions(dataStore);
  }
}
