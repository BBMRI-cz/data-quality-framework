package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.List;
import java.util.Set;
import org.hl7.fhir.r4.model.Identifier;
import org.hl7.fhir.r4.model.Patient;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.Test;

class DuplicateIdentifierCheckTest {

  private static final String SYSTEM = "https://fhir.bbmri.de/id/patient";

  private static QualityCheck config() {
    return new QualityCheck("Duplicate identifier", "duplicate identifiers", "");
  }

  private static Patient patient(String id, String system, String... values) {
    Patient patient = new Patient();
    patient.setId(id);
    for (String value : values) {
      Identifier identifier = new Identifier();
      identifier.setSystem(system);
      identifier.setValue(value);
      patient.addIdentifier(identifier);
    }
    return patient;
  }

  private FHIRServer fhirStoreReturning(Resource... patients) {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList())).thenReturn(List.of(patients));
    return store;
  }

  @Test
  void execute_whenStoreIsNotFhir_shouldReturnError() {
    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(mock(DataStore.class));

    assertEquals("FHIR data store required for Duplicate identifier", result.error());
    assertNull(result.rawResult());
  }

  @Test
  void execute_shouldRequestOnlyIdAndIdentifierElements() {
    FHIRServer store = fhirStoreReturning();

    new DuplicateIdentifierCheck(config()).execute(store);

    verify(store).fetchAllResources("Patient", List.of("id", "identifier"));
  }

  @Test
  void execute_whenPatientsShareIdentifierValue_shouldFlagBothAndIgnoreOtherSystems() {
    FHIRServer store =
        fhirStoreReturning(
            patient("p1", SYSTEM, "dup-1"),
            patient("p2", SYSTEM, "dup-1"),
            patient("p3", SYSTEM, "unique"),
            patient("p4", "http://other.system/id", "dup-1"));

    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(store);

    assertEquals(2, result.rawResult());
    assertEquals(Set.of("p1", "p2"), result.idSet());
    assertTrue(result.idSet().stream().noneMatch(id -> id.equals("p3") || id.equals("p4")));
    assertNull(result.error());
    assertEquals("Patient", result.entityType());
  }

  @Test
  void execute_whenTwoIdentifiersOfSamePatientShareValue_shouldFlagPatientOnce() {
    FHIRServer store = fhirStoreReturning(patient("p1", SYSTEM, "dup-1", "dup-1"));

    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(store);

    assertEquals(Set.of("p1"), result.idSet());
  }

  @Test
  void execute_whenIdentifierValuesBlankOrNull_shouldNotCountAsDuplicates() {
    Patient withoutValue = new Patient();
    withoutValue.setId("p2");
    withoutValue.addIdentifier(new Identifier().setSystem(SYSTEM));
    FHIRServer store =
        fhirStoreReturning(
            patient("p1", SYSTEM, ""), withoutValue, patient("p3", SYSTEM, "x", "y"));

    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(store);

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
    assertNull(result.error());
  }

  @Test
  void execute_whenStoreHasNoPatients_shouldReturnZero() {
    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(fhirStoreReturning());

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_withCustomIdentifierSystem_shouldCompareOnlyThatSystem() {
    FHIRServer store =
        fhirStoreReturning(
            patient("p1", "urn:custom:mrn", "a"),
            patient("p2", "urn:custom:mrn", "a"),
            patient("p3", SYSTEM, "a"),
            patient("p4", SYSTEM, "a"));

    ResultDTO result = new DuplicateIdentifierCheck(config(), "urn:custom:mrn").execute(store);

    assertEquals(2, result.rawResult());
    assertEquals(Set.of("p1", "p2"), result.idSet());
  }

  @Test
  void execute_whenStoreThrows_shouldReturnErrorResult() {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList()))
        .thenThrow(new RuntimeException("connection lost"));

    ResultDTO result = new DuplicateIdentifierCheck(config()).execute(store);

    assertEquals("connection lost", result.error());
    assertNull(result.rawResult());
  }
}
