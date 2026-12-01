package eu.bbmri_eric.quality.agent.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SpaConfigBasePathValidationTest {

  @Test
  void normalizeBasePath_blankOrRoot_returnsEmpty() {
    assertThat(SpaConfig.normalizeBasePath("")).isEmpty();
    assertThat(SpaConfig.normalizeBasePath("   ")).isEmpty();
    assertThat(SpaConfig.normalizeBasePath("/")).isEmpty();
  }

  @Test
  void normalizeBasePath_prefixedPath_removesSurroundingSlashes() {
    assertThat(SpaConfig.normalizeBasePath(" /dq-agent/ ")).isEqualTo("/dq-agent");
    assertThat(SpaConfig.normalizeBasePath("/dq/agent")).isEqualTo("/dq/agent");
  }

  @Test
  void normalizeBasePath_invalidValue_throwsIllegalArgumentException() {
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/a b"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("/a b");
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/x\"><script>"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("dq-agent"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
