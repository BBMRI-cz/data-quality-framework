package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReleaseKeyTest {

  @Test
  void forCheck_knownQuery_returnsLowercaseHexSha256OfQuery() {
    assertThat(ReleaseKey.forCheck("query1", 1L).value())
        .isEqualTo("2e87d494473e31662aa53ea6c88696f74581895a8ae0daa86ed9f59e1f6b8682");
  }

  @Test
  void forCheck_nullQuery_fallsBackToCheckId() {
    assertThat(ReleaseKey.forCheck(null, 12L).value())
        .isEqualTo("6b51d431df5d7f141cbececcf79edf3dd861c3b4069f0b11661a3eefacbba918");
  }

  @Test
  void equals_sameKeyValue_areEqual() {
    assertThat(ReleaseKey.forCheck("query1", 1L)).isEqualTo(ReleaseKey.forCheck("query1", 2L));
    assertThat(ReleaseKey.PATIENT_TOTAL).isEqualTo(ReleaseKey.PATIENT_TOTAL);
    assertThat(ReleaseKey.PATIENT_TOTAL).isNotEqualTo(ReleaseKey.SAMPLE_TOTAL);
  }

  @Test
  void toString_key_returnsValue() {
    assertThat(ReleaseKey.PATIENT_TOTAL).hasToString("total:patients");
  }
}
