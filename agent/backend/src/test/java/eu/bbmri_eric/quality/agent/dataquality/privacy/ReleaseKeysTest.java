package eu.bbmri_eric.quality.agent.dataquality.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseKeysTest {

  @Test
  void forCheck_knownCheck_returnsKeyOfItsQuery() {
    ReleaseKeys keys = ReleaseKeys.of(List.of(check(1L, "query1")));

    assertThat(keys.forCheck(1L)).isEqualTo(ReleaseKey.forCheck("query1", 1L));
  }

  @Test
  void forCheck_unknownCheckId_fallsBackToHashedCheckId() {
    ReleaseKeys keys = ReleaseKeys.of(List.of(check(1L, "query1")));

    assertThat(keys.forCheck(7L)).isEqualTo(ReleaseKey.forCheck(null, 7L));
  }

  @Test
  void isCurrentCheck_listedCheck_returnsTrue() {
    ReleaseKeys keys = ReleaseKeys.of(List.of(check(1L, "query1")));

    assertThat(keys.isCurrentCheck(1L)).isTrue();
  }

  @Test
  void isCurrentCheck_removedCheck_returnsFalse() {
    ReleaseKeys keys = ReleaseKeys.of(List.of());

    assertThat(keys.isCurrentCheck(1L)).isFalse();
  }

  private static QualityCheckDTO check(Long id, String query) {
    QualityCheckDTO dto = new QualityCheckDTO();
    dto.setId(id);
    dto.setQuery(query);
    return dto;
  }
}
