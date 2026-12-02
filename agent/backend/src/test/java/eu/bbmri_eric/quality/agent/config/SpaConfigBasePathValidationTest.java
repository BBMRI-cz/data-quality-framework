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

  @Test
  void normalizeBasePath_dotSegments_throwsIllegalArgumentException() {
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/."))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/.."))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/../dq-agent"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/./dq-agent"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/bridge/../dq-agent"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/bridge/./dq-agent"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/a/./../b"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/dq-agent/."))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/dq-agent/.."))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/dq-agent/../.."))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SpaConfig.normalizeBasePath("/a/../"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void normalizeBasePath_dottedNames_stillAllowed() {
    assertThat(SpaConfig.normalizeBasePath("/dq.agent")).isEqualTo("/dq.agent");
    assertThat(SpaConfig.normalizeBasePath("/v1.2/release")).isEqualTo("/v1.2/release");
    assertThat(SpaConfig.normalizeBasePath("/a.b.c")).isEqualTo("/a.b.c");
    assertThat(SpaConfig.normalizeBasePath("/..hidden")).isEqualTo("/..hidden");
    assertThat(SpaConfig.normalizeBasePath("/a...b")).isEqualTo("/a...b");
  }
}
