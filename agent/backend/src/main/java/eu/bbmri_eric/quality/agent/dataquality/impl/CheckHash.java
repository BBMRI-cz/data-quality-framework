package eu.bbmri_eric.quality.agent.dataquality.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Stable identity of a check across reports, check re-creation and manifest reinstalls: lower-case
 * hex SHA-256 of the query text, falling back to the local check id when no query is known. Both
 * the server payload ({@link ObfuscatedReportAssembler}) and the noise ledger key themselves with
 * it.
 */
final class CheckHash {

  private CheckHash() {}

  static String of(String query, Long checkId) {
    String text = query != null ? query : checkId.toString();
    return HexFormat.of().formatHex(sha256().digest(text.getBytes(StandardCharsets.UTF_8)));
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 is guaranteed by the JCA on every JVM; a library bug would stop startup anyway.
      throw new IllegalStateException("SHA-256 algorithm not available", e);
    }
  }
}
