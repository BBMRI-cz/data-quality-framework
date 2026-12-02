package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Computes a fingerprint over exactly the fields of a manifest version the agent installs.
 *
 * <p>Every field is written as its length, a colon, the value and a semicolon, and the number of
 * checks is written like a field of its own. No value can therefore be mistaken for another value
 * or for the boundary between two values: a name that contains a NUL character, a field whose value
 * is the word {@code null}, or a query that contains the fields of a second check all change the
 * fingerprint just like the fields themselves do.
 */
final class ManifestFingerprint {

  private ManifestFingerprint() {}

  static String of(Long manifestId, int version, List<QualityCheckDTO> checks) {
    StringBuilder payload = new StringBuilder();
    appendField(payload, manifestId);
    appendField(payload, version);
    appendField(payload, checks.size());
    for (QualityCheckDTO check : checks) {
      appendField(payload, check.getName());
      appendField(payload, check.getDescription());
      appendField(payload, check.getType());
      appendField(payload, check.getQuery());
      appendField(payload, check.getWarningThreshold());
      appendField(payload, check.getErrorThreshold());
      appendField(payload, check.getEpsilonBudget());
    }
    return sha256Hex(payload.toString());
  }

  /** Writes one field, using {@code -;} for a value that is absent. */
  private static void appendField(StringBuilder payload, Object value) {
    if (value == null) {
      payload.append("-;");
      return;
    }
    String text = String.valueOf(value);
    payload.append(text.length()).append(':').append(text).append(';');
  }

  private static String sha256Hex(String payload) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 message digest is not available", e);
    }
  }
}
