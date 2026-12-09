package eu.bbmri_eric.quality.server.dataquality.dto;

import static org.junit.jupiter.api.Assertions.*;

import eu.bbmri_eric.quality.server.common.dto.FilterDTO;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReportFilterDTOTest {

  private static final Instant BEFORE = Instant.parse("2026-12-09T00:00:00Z");

  private ReportFilterDTO newFilter(Instant before) {
    ReportFilterDTO filter = new ReportFilterDTO(1, 10, "id", FilterDTO.SortOrder.DESC);
    filter.setBefore(before);
    return filter;
  }

  @Test
  void equals_shouldReturnTrueForSameInstance() {
    ReportFilterDTO filter = newFilter(BEFORE);

    assertEquals(filter, filter);
  }

  @Test
  void equals_shouldReturnFalseForNull() {
    ReportFilterDTO filter = newFilter(BEFORE);

    assertNotEquals(null, filter);
  }

  @Test
  void equals_shouldReturnFalseForDifferentClass() {
    ReportFilterDTO filter = newFilter(BEFORE);

    assertNotEquals(new Object(), filter);
  }

  @Test
  void equals_shouldReturnTrueForEqualObjectsWithSameBefore() {
    ReportFilterDTO filter1 = newFilter(BEFORE);
    ReportFilterDTO filter2 = newFilter(BEFORE);

    assertEquals(filter1, filter2);
    assertEquals(filter1.hashCode(), filter2.hashCode());
  }

  @Test
  void equals_shouldReturnFalseForDifferentBefore() {
    ReportFilterDTO filter1 = newFilter(BEFORE);
    ReportFilterDTO filter2 = newFilter(BEFORE.plusSeconds(3600));

    assertNotEquals(filter1, filter2);
  }

  @Test
  void equals_shouldReturnFalseForDifferentPagingFields() {
    ReportFilterDTO filter1 = newFilter(BEFORE);
    ReportFilterDTO filter2 = newFilter(BEFORE);
    filter2.setPage(2);

    assertNotEquals(filter1, filter2);

    ReportFilterDTO filter3 = newFilter(BEFORE);
    filter3.setSize(5);
    assertNotEquals(filter1, filter3);

    ReportFilterDTO filter4 = newFilter(BEFORE);
    filter4.setSort("createdAt");
    assertNotEquals(filter1, filter4);

    ReportFilterDTO filter5 = newFilter(BEFORE);
    filter5.setOrder(FilterDTO.SortOrder.ASC);
    assertNotEquals(filter1, filter5);
  }

  @Test
  void hashCode_shouldBeConsistentForEqualObjects() {
    ReportFilterDTO filter1 = newFilter(BEFORE);
    ReportFilterDTO filter2 = newFilter(BEFORE);

    assertEquals(filter1.hashCode(), filter2.hashCode());
    assertEquals(filter1.hashCode(), filter1.hashCode());
  }

  @Test
  void toString_shouldContainBeforeValue() {
    ReportFilterDTO filter = newFilter(BEFORE);

    String str = filter.toString();

    assertTrue(str.contains(BEFORE.toString()));
    assertTrue(str.contains("ReportFilterDTO"));
  }
}
