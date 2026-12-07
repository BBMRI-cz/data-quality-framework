package eu.bbmri_eric.quality.agent.dataquality.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.bbmri_eric.quality.agent.dataquality.DataStore;
import eu.bbmri_eric.quality.agent.dataquality.DataStoreFactory;
import java.util.NoSuchElementException;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class DataStoreTest {

  @Test
  void getEntity_success() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);

    JSONObject entity = new JSONObject().put("id", "123").put("type", "Patient");
    Mockito.when(mockDataStore.getEntity("Patient", "123")).thenReturn(entity);

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.getEntity("Patient", "123");

    assertEquals(200, response.getStatusCode().value());
    assertTrue(response.getBody().contains("\"id\":\"123\""));
    assertTrue(response.getBody().contains("\"type\":\"Patient\""));
  }

  @Test
  void getEntity_error() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);

    Mockito.when(mockDataStore.getEntity("Patient", "fail"))
        .thenThrow(new RuntimeException("Not found"));

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.getEntity("Patient", "fail");

    assertEquals(500, response.getStatusCode().value());
    assertTrue(response.getBody().contains("Failed to retrieve entity"));
  }

  @Test
  void getEntity_missingEntity_returns404() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);
    Mockito.when(mockDataStore.getEntity("Patient", "zzz")).thenReturn(null);

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.getEntity("Patient", "zzz");

    assertEquals(404, response.getStatusCode().value());
    assertEquals("Not found.", response.getBody());
  }

  @Test
  void getEntity_noSuchElement_returns404WithMessage() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);
    Mockito.when(mockDataStore.getEntity("Patient", "gone"))
        .thenThrow(new NoSuchElementException("no such patient"));

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.getEntity("Patient", "gone");

    assertEquals(404, response.getStatusCode().value());
    assertEquals("Entity not found.", response.getBody());
  }

  @Test
  void checkHealth_up_returns200WithDetails() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);
    Mockito.when(mockDataStore.checkHealth())
        .thenReturn(new JSONObject().put("status", "UP").put("details", new JSONObject()));

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.checkHealth();

    assertEquals(200, response.getStatusCode().value());
    assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
    assertEquals("UP", new JSONObject(response.getBody()).getString("status"));
  }

  @Test
  void checkHealth_down_returns503WithBody() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);
    Mockito.when(mockDataStore.checkHealth())
        .thenReturn(
            new JSONObject()
                .put("status", "DOWN")
                .put("details", new JSONObject().put("error", "connection refused")));

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.checkHealth();

    assertEquals(503, response.getStatusCode().value());
    JSONObject body = new JSONObject(response.getBody());
    assertEquals("DOWN", body.getString("status"));
    assertEquals("connection refused", body.getJSONObject("details").getString("error"));
  }

  @Test
  void checkHealth_exception_returns503DownResponse() throws Exception {
    DataStore mockDataStore = Mockito.mock(DataStore.class);
    DataStoreFactory mockFactory = Mockito.mock(DataStoreFactory.class);
    Mockito.when(mockFactory.resolveDataStore()).thenReturn(mockDataStore);
    Mockito.when(mockDataStore.checkHealth()).thenThrow(new RuntimeException("store exploded"));

    EntityController controller = new EntityController(mockFactory);
    ResponseEntity<String> response = controller.checkHealth();

    assertEquals(503, response.getStatusCode().value());
    JSONObject body = new JSONObject(response.getBody());
    assertEquals("DOWN", body.getString("status"));
    assertEquals("store exploded", body.getJSONObject("details").getString("error"));
  }
}
