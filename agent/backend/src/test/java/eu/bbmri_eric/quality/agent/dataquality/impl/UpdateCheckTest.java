package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.dataquality.DataStore;
import eu.bbmri_eric.quality.agent.dataquality.FHIRServer;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.dataquality.dto.ResultDTO;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Patient;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.Test;

class UpdateCheckTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-06-15T00:00:00Z"), ZoneOffset.UTC);

  private static QualityCheck config() {
    return new QualityCheck("Data update", "patients updated in the last 3 months", "");
  }

  private static Patient patient(String id, Instant lastUpdated) {
    Patient patient = new Patient();
    patient.setId(id);
    if (lastUpdated != null) {
      patient.getMeta().setLastUpdated(Date.from(lastUpdated));
    }
    return patient;
  }

  private FHIRServer fhirStoreReturning(Resource... resources) {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList())).thenReturn(List.of(resources));
    return store;
  }

  private ResultDTO run(Resource... resources) {
    return new UpdateCheck(config(), CLOCK).execute(fhirStoreReturning(resources));
  }

  @Test
  void execute_whenStoreIsNotFhir_shouldReturnError() {
    ResultDTO result = new UpdateCheck(config(), CLOCK).execute(mock(DataStore.class));

    assertEquals("FHIR data store required for Data update", result.error());
    assertNull(result.rawResult());
  }

  @Test
  void execute_shouldRequestOnlyIdAndMetaElements() {
    FHIRServer store = fhirStoreReturning();

    new UpdateCheck(config(), CLOCK).execute(store);

    verify(store).fetchAllResources("Patient", List.of("id", "meta"));
  }

  @Test
  void execute_whenPatientOlderThanThreeMonths_shouldFlagAsStale() {
    ResultDTO result =
        run(
            patient("p1", Instant.parse("2026-03-01T00:00:00Z")),
            patient("p2", Instant.parse("2026-06-01T00:00:00Z")));

    assertEquals(1, result.rawResult());
    assertEquals(Set.of("p1"), result.idSet());
    assertEquals("Patient", result.entityType());
    assertNull(result.error());
  }

  @Test
  void execute_whenAllPatientsRecentlyUpdated_shouldReturnZero() {
    ResultDTO result =
        run(
            patient("p1", Instant.parse("2026-06-14T23:59:59Z")),
            patient("p2", Instant.parse("2026-04-01T00:00:00Z")));

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_whenPatientHasNoLastUpdated_shouldBeIgnored() {
    ResultDTO result =
        run(patient("p1", null), patient("p2", Instant.parse("2020-01-01T00:00:00Z")));

    assertEquals(1, result.rawResult());
    assertEquals(Set.of("p2"), result.idSet());
  }

  @Test
  void execute_whenPatientWithoutIdIsStale_shouldBeIgnored() {
    Patient stale = new Patient();
    stale.getMeta().setLastUpdated(Date.from(Instant.parse("2020-01-01T00:00:00Z")));

    ResultDTO result = run(stale);

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_whenResourceIsNotPatient_shouldBeIgnored() {
    Observation observation = new Observation();
    observation.setId("o1");
    observation.getMeta().setLastUpdated(Date.from(Instant.parse("2020-01-01T00:00:00Z")));

    ResultDTO result = run(observation, patient("p1", Instant.parse("2020-01-01T00:00:00Z")));

    assertEquals(1, result.rawResult());
    assertEquals(Set.of("p1"), result.idSet());
  }

  @Test
  void execute_whenStoreThrows_shouldReturnErrorResult() {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList()))
        .thenThrow(new RuntimeException("timeout"));

    ResultDTO result = new UpdateCheck(config(), CLOCK).execute(store);

    assertEquals("timeout", result.error());
  }

  @Test
  void execute_shouldUseProvidedClockForCutoff() {
    FHIRServer store = fhirStoreReturning(patient("p1", Instant.parse("2026-03-16T00:00:00Z")));

    ResultDTO fromJune = new UpdateCheck(config(), CLOCK).execute(store);
    ResultDTO fromAugust =
        new UpdateCheck(
                config(), Clock.fixed(Instant.parse("2026-08-01T00:00:00Z"), ZoneOffset.UTC))
            .execute(store);

    assertEquals(0, fromJune.rawResult(), "03-16 is inside the 3-month window of 06-15");
    assertEquals(Set.of("p1"), fromAugust.idSet(), "03-16 is stale relative to 08-01 cutoff 05-01");
  }

  @Test
  void execute_whenClockIsNull_shouldRejectAtConstruction() {
    assertThrows(NullPointerException.class, () -> new UpdateCheck(config(), null));
  }
}
