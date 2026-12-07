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
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Condition;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.Test;

class InvalidConditionICDCheckTest {

  private static final String ICD10 = "http://hl7.org/fhir/sid/icd-10";
  private static final String ICD10_CM = "http://hl7.org/fhir/sid/icd-10-cm";
  private static final String ICD9_CM = "http://hl7.org/fhir/sid/icd-9-cm";
  private static final String SNOMED = "http://snomed.info/sct";

  private static QualityCheck config() {
    return new QualityCheck("Invalid ICD", "conditions without valid ICD code", "");
  }

  private static Condition condition(String id, String subjectRef, Coding... codings) {
    Condition condition = new Condition();
    condition.setId(id);
    if (subjectRef != null) {
      condition.setSubject(new Reference(subjectRef));
    }
    for (Coding coding : codings) {
      condition.getCode().addCoding(coding);
    }
    return condition;
  }

  private FHIRServer fhirStoreReturning(Resource... conditions) {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList())).thenReturn(List.of(conditions));
    return store;
  }

  private ResultDTO run(Resource... conditions) {
    return new InvalidConditionICDCheck(config()).execute(fhirStoreReturning(conditions));
  }

  @Test
  void execute_whenStoreIsNotFhir_shouldReturnError() {
    ResultDTO result = new InvalidConditionICDCheck(config()).execute(mock(DataStore.class));

    assertEquals("FHIR data store required for Invalid ICD", result.error());
  }

  @Test
  void execute_shouldRequestOnlyIdCodeAndSubjectElements() {
    FHIRServer store = fhirStoreReturning();

    new InvalidConditionICDCheck(config()).execute(store);

    verify(store).fetchAllResources("Condition", List.of("id", "code", "subject"));
  }

  @Test
  void execute_whenCodeIsValidIcd10_shouldNotFlag() {
    ResultDTO result =
        run(condition("c1", "Patient/p1", new Coding(ICD10, "I10", "Essential hypertension")));

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
    assertNull(result.error());
  }

  @Test
  void execute_whenCodeIsMalformedIcd_shouldFlagSubject() {
    ResultDTO result = run(condition("c1", "Patient/p1", new Coding(ICD10, "not-a-code", null)));

    assertEquals(1, result.rawResult());
    assertEquals(Set.of("p1"), result.idSet());
    assertEquals("Patient", result.entityType());
  }

  @Test
  void execute_whenOneCodingIsValid_shouldNotFlagDespiteInvalidSibling() {
    ResultDTO result =
        run(
            condition(
                "c1",
                "Patient/p1",
                new Coding(ICD10, "garbage", null),
                new Coding(ICD10_CM, "E11.9", null)));

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_whenOnlyNonIcdSystemCodes_shouldFlagSubject() {
    ResultDTO result = run(condition("c1", "Patient/p1", new Coding(SNOMED, "38341003", null)));

    assertEquals(Set.of("p1"), result.idSet());
  }

  @Test
  void execute_whenNoCodings_shouldNotFlag() {
    ResultDTO result = run(condition("c1", "Patient/p1"));

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_whenInvalidCodeButNoSubjectReference_shouldNotFlag() {
    ResultDTO result = run(condition("c1", null, new Coding(ICD10, "??", null)));

    assertEquals(0, result.rawResult());
    assertTrue(result.idSet().isEmpty());
  }

  @Test
  void execute_whenCodeIsIcd9_shouldAcceptIcd9System() {
    ResultDTO result = run(condition("c1", "Patient/p1", new Coding(ICD9_CM, "I10", null)));

    assertEquals(0, result.rawResult());
  }

  @Test
  void execute_whenIcdCodeIsNull_shouldFlagSubject() {
    ResultDTO result = run(condition("c1", "Patient/p1", new Coding(ICD10, null, null)));

    assertEquals(Set.of("p1"), result.idSet());
  }

  @Test
  void execute_shouldFlagOnlySubjectsOfConditionsWithoutValidIcd() {
    ResultDTO result =
        run(
            condition("c1", "Patient/p1", new Coding(ICD10, "I10", null)),
            condition("c2", "Patient/p2", new Coding(ICD10, "bogus", null)),
            condition("c3", "Patient/p3", new Coding(ICD10_CM, "C00!!", null)),
            condition("c4", "Patient/p2", new Coding(ICD10, "still-bogus", null)));

    assertEquals(2, result.rawResult());
    assertEquals(Set.of("p2", "p3"), result.idSet());
  }

  @Test
  void execute_whenStoreThrows_shouldReturnErrorResult() {
    FHIRServer store = mock(FHIRServer.class);
    when(store.fetchAllResources(anyString(), anyList()))
        .thenThrow(new RuntimeException("server unavailable"));

    ResultDTO result = new InvalidConditionICDCheck(config()).execute(store);

    assertEquals("server unavailable", result.error());
    assertNull(result.rawResult());
  }
}
