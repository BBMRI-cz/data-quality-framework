package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Flags constructs in manifest check queries that can compromise privacy and deserve a closer look
 * during review. Warnings never block an installation.
 */
@Component
class ManifestQueryLinter {

  private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;

  private static final String PATIENT_ID_LITERAL_PATTERN =
      "\\b(person_id|person_source_value)\\s*(=|<>|!=|\\bin\\s*\\()\\s*'?";
  private static final String ALPHANUMERIC = "[0-9A-Za-z]";

  private static final Pattern PATIENT_ID_LITERAL =
      Pattern.compile(PATIENT_ID_LITERAL_PATTERN + ALPHANUMERIC, FLAGS);
  private static final Pattern GENERATE_SERIES =
      Pattern.compile("\\bgenerate_series\\s*\\(", FLAGS);
  private static final Pattern CONDITIONAL_ERROR =
      Pattern.compile("/\\s*0(?![0-9.])|\\braise\\b|\\berror\\s*\\(", FLAGS);
  private static final Pattern CROSS_PATIENT_SUBQUERY =
      Pattern.compile("\\(\\s*select\\b[^()]*\\b(count|sum|avg|min|max)\\s*\\(", FLAGS);

  List<String> lint(QualityCheckDTO check) {
    List<String> warnings = new ArrayList<>();
    if (check.getType() != QualityCheckType.SQL || check.getQuery() == null) {
      return warnings;
    }
    String query = check.getQuery();
    if (PATIENT_ID_LITERAL.matcher(query).find()) {
      warnings.add(
          "Compares a patient identifier with a fixed value. A check must not single out a patient.");
    }
    if (GENERATE_SERIES.matcher(query).find()) {
      warnings.add(
          "Uses generate_series. It can multiply rows or invent values that are not in the data.");
    }
    if (CONDITIONAL_ERROR.matcher(query).find()) {
      warnings.add(
          "Can fail on purpose depending on the data (for example division by zero). Whether a check fails can reveal information.");
    }
    if (CROSS_PATIENT_SUBQUERY.matcher(query).find()) {
      warnings.add(
          "Contains a subquery with an aggregate. The result for one patient may depend on other patients' data.");
    }
    return warnings;
  }
}
