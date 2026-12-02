package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import org.junit.jupiter.api.Test;

class ManifestQueryLinterTest {

  private final ManifestQueryLinter linter = new ManifestQueryLinter();

  @Test
  void lint_flagsPatientIdLiteral() {
    assertThat(lint("SELECT * FROM person WHERE person_id = '12345'"))
        .anyMatch(warning -> warning.contains("patient identifier"));
    assertThat(lint("SELECT * FROM person WHERE person_source_value = 'abc'"))
        .anyMatch(warning -> warning.contains("patient identifier"));
  }

  @Test
  void lint_flagsUnquotedNumericPatientIdAndInList() {
    assertThat(lint("SELECT * FROM person WHERE person_id = 123")).isNotEmpty();
    assertThat(lint("SELECT * FROM person WHERE person_source_value IN ('P1', 'P2')")).isNotEmpty();
    assertThat(lint("SELECT * FROM person WHERE person_id IN (1, 2)")).isNotEmpty();
    assertThat(lint("SELECT * FROM person WHERE person_id <> 7")).isNotEmpty();
    assertThat(lint("SELECT * FROM person WHERE p.person_id <> 5")).isNotEmpty();
  }

  @Test
  void lint_comparesPatientIdWithColumn_hasNoPatientIdWarning() {
    assertThat(
            lint(
                "SELECT COUNT(*) FROM observation o JOIN person p ON p.person_id = o.person_id"
                    + " WHERE person_id IN (SELECT person_id FROM visit)"))
        .isEmpty();
  }

  @Test
  void lint_flagsGenerateSeries() {
    assertThat(lint("SELECT generate_series(1, 10) AS n")).isNotEmpty();
  }

  @Test
  void lint_flagsConditionalError() {
    assertThat(lint("SELECT 100 / 0 AS impossible FROM t")).isNotEmpty();
    assertThat(lint("SELECT CASE WHEN c > 0 THEN RAISE('limit exceeded') END FROM t")).isNotEmpty();
    assertThat(lint("SELECT CASE WHEN c > 0 THEN ERROR('limit exceeded') END FROM t")).isNotEmpty();
  }

  @Test
  void lint_flagsCrossPatientSubquery() {
    assertThat(lint("SELECT * FROM person p WHERE (SELECT COUNT(*) FROM person) > 100"))
        .anyMatch(warning -> warning.contains("aggregate"));
  }

  @Test
  void lint_benignQuery_hasNoWarnings() {
    assertThat(lint("SELECT COUNT(*) AS n, AVG(age) AS a FROM observation")).isEmpty();
  }

  @Test
  void lint_nonSqlType_isNotLinted() {
    QualityCheckDTO check = new QualityCheckDTO();
    check.setType(QualityCheckType.PYTHON);
    check.setQuery("person_id = '12345'");

    assertThat(linter.lint(check)).isEmpty();
  }

  @Test
  void lint_nullQuery_isNotLinted() {
    QualityCheckDTO check = new QualityCheckDTO();
    check.setType(QualityCheckType.SQL);
    check.setQuery(null);

    assertThat(linter.lint(check)).isEmpty();
  }

  private java.util.List<String> lint(String query) {
    QualityCheckDTO check = new QualityCheckDTO();
    check.setType(QualityCheckType.SQL);
    check.setQuery(query);
    return linter.lint(check);
  }
}
