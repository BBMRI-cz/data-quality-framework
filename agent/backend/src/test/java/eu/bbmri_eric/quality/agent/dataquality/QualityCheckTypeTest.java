package eu.bbmri_eric.quality.agent.dataquality;

import static org.junit.jupiter.api.Assertions.assertEquals;

import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class QualityCheckTypeTest {

  @ParameterizedTest(name = "{0} runsOn {1} = {2}")
  @MethodSource("runsOnCases")
  void runsOn_everyTypeAndDatabaseType_matchesMapping(
      QualityCheckType checkType, DatabaseType databaseType, boolean expected) {
    assertEquals(expected, checkType.runsOn(databaseType));
  }

  static Stream<Arguments> runsOnCases() {
    return Stream.of(
        Arguments.of(QualityCheckType.CQL, DatabaseType.FHIR, true),
        Arguments.of(QualityCheckType.CQL, DatabaseType.SQL, false),
        Arguments.of(QualityCheckType.CQL, DatabaseType.OMICSBOX, false),
        Arguments.of(QualityCheckType.JAVA, DatabaseType.FHIR, true),
        Arguments.of(QualityCheckType.JAVA, DatabaseType.SQL, false),
        Arguments.of(QualityCheckType.JAVA, DatabaseType.OMICSBOX, false),
        Arguments.of(QualityCheckType.SQL, DatabaseType.FHIR, false),
        Arguments.of(QualityCheckType.SQL, DatabaseType.SQL, true),
        Arguments.of(QualityCheckType.SQL, DatabaseType.OMICSBOX, false),
        Arguments.of(QualityCheckType.PYTHON, DatabaseType.FHIR, false),
        Arguments.of(QualityCheckType.PYTHON, DatabaseType.SQL, false),
        Arguments.of(QualityCheckType.PYTHON, DatabaseType.OMICSBOX, true));
  }
}
