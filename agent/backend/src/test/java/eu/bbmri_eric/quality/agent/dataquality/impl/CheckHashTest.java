package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CheckHashTest {

  @Test
  void of_knownQuery_returnsLowercaseHexSha256OfQuery() {
    assertEquals(
        "2e87d494473e31662aa53ea6c88696f74581895a8ae0daa86ed9f59e1f6b8682",
        CheckHash.of("query1", 1L));
  }

  @Test
  void of_nullQuery_fallsBackToCheckId() {
    assertEquals(
        "6b51d431df5d7f141cbececcf79edf3dd861c3b4069f0b11661a3eefacbba918",
        CheckHash.of(null, 12L));
  }
}
