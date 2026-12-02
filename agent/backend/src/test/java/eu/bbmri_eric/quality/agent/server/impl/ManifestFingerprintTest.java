package eu.bbmri_eric.quality.agent.server.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.util.List;
import org.junit.jupiter.api.Test;

class ManifestFingerprintTest {

  @Test
  void of_isStableAndHexEncoded() {
    String fingerprint = ManifestFingerprint.of(1L, 2, List.of(check("SELECT 1")));

    assertThat(fingerprint).hasSize(64).matches("[0-9a-f]{64}");
    assertThat(ManifestFingerprint.of(1L, 2, List.of(check("SELECT 1")))).isEqualTo(fingerprint);
  }

  @Test
  void of_changesWhenQueryChanges() {
    String original = ManifestFingerprint.of(1L, 2, List.of(check("SELECT 1")));
    String changed = ManifestFingerprint.of(1L, 2, List.of(check("SELECT 2")));

    assertThat(changed).isNotEqualTo(original);
  }

  @Test
  void of_changesWhenVersionOrManifestChanges() {
    String original = ManifestFingerprint.of(1L, 2, List.of(check("SELECT 1")));

    assertThat(ManifestFingerprint.of(1L, 3, List.of(check("SELECT 1")))).isNotEqualTo(original);
    assertThat(ManifestFingerprint.of(2L, 2, List.of(check("SELECT 1")))).isNotEqualTo(original);
  }

  @Test
  void of_changesWhenThresholdChanges() {
    QualityCheckDTO base = check("SELECT 1");
    QualityCheckDTO otherThreshold = check("SELECT 1");
    otherThreshold.setWarningThreshold(base.getWarningThreshold() + 1);

    assertThat(ManifestFingerprint.of(1L, 2, List.of(otherThreshold)))
        .isNotEqualTo(ManifestFingerprint.of(1L, 2, List.of(base)));
  }

  @Test
  void of_changesWhenCheckOrderChanges() {
    QualityCheckDTO first = check("SELECT 1");
    first.setName("A");
    QualityCheckDTO second = check("SELECT 2");
    second.setName("B");

    assertThat(ManifestFingerprint.of(1L, 2, List.of(second, first)))
        .isNotEqualTo(ManifestFingerprint.of(1L, 2, List.of(first, second)));
  }

  @Test
  void of_emptyChecks_hasStableFingerprint() {
    assertThat(ManifestFingerprint.of(1L, 2, List.of()))
        .isEqualTo(ManifestFingerprint.of(1L, 2, List.of()))
        .isNotEqualTo(ManifestFingerprint.of(1L, 3, List.of()));
  }

  @Test
  void of_nullFields_doesNotFailAndChangesWithMissingDescription() {
    QualityCheckDTO minimal = new QualityCheckDTO();
    minimal.setName("Minimal");

    String fingerprint = ManifestFingerprint.of(1L, 2, List.of(minimal));

    minimal.setDescription("Now documented");
    assertThat(ManifestFingerprint.of(1L, 2, List.of(minimal))).isNotEqualTo(fingerprint);
  }

  @Test
  void of_nullDescription_differsFromLiteralNullText() {
    QualityCheckDTO withoutDescription = check("SELECT 1");
    withoutDescription.setDescription(null);
    QualityCheckDTO literalNullDescription = check("SELECT 1");
    literalNullDescription.setDescription("null");

    assertThat(ManifestFingerprint.of(1L, 2, List.of(withoutDescription)))
        .isNotEqualTo(ManifestFingerprint.of(1L, 2, List.of(literalNullDescription)));
  }

  @Test
  void of_separatorInsideField_differsFromShiftedFields() {
    QualityCheckDTO nameWithSeparator = check("SELECT 1");
    nameWithSeparator.setName("a\u0000b");
    nameWithSeparator.setDescription("c");
    QualityCheckDTO descriptionWithSeparator = check("SELECT 1");
    descriptionWithSeparator.setName("a");
    descriptionWithSeparator.setDescription("b\u0000c");

    assertThat(ManifestFingerprint.of(1L, 2, List.of(nameWithSeparator)))
        .isNotEqualTo(ManifestFingerprint.of(1L, 2, List.of(descriptionWithSeparator)));
  }

  @Test
  void of_queryEmbeddingSerialisedCheck_differsFromTwoChecks() {
    QualityCheckDTO first = check("SELECT 1");
    first.setName("A");
    first.setDescription("D1");
    QualityCheckDTO second = check("SELECT 2");
    second.setName("B");
    second.setDescription("D2");
    QualityCheckDTO merged =
        check("SELECT 1\u000010\u000030\u00000.5\u0000\nB\u0000D2\u0000SQL\u0000SELECT 2");
    merged.setName("A");
    merged.setDescription("D1");

    assertThat(ManifestFingerprint.of(1L, 2, List.of(merged)))
        .isNotEqualTo(ManifestFingerprint.of(1L, 2, List.of(first, second)));
  }

  private QualityCheckDTO check(String query) {
    QualityCheckDTO check = new QualityCheckDTO();
    check.setName("Patient Count");
    check.setDescription("Counts patients");
    check.setQuery(query);
    check.setType(QualityCheckType.SQL);
    check.setWarningThreshold(10);
    check.setErrorThreshold(30);
    check.setEpsilonBudget(0.5);
    return check;
  }
}
