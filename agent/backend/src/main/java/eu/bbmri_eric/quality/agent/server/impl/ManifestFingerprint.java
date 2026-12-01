package eu.bbmri_eric.quality.agent.server.impl;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** Computes a fingerprint over exactly the fields of a manifest version the agent installs. */
final class ManifestFingerprint {

  private static final char FIELD_SEPARATOR = '\u0000';

  private ManifestFingerprint() {}

  static String of(Long manifestId, int version, List<QualityCheckDTO> checks) {
    StringBuilder payload = new StringBuilder();
    payload.append(manifestId).append('\n').append(version).append('\n');
    for (QualityCheckDTO check : checks) {
      appendField(payload, check.getName());
      appendField(payload, check.getDescription());
      appendField(payload, check.getType());
      appendField(payload, check.getQuery());
      appendField(payload, check.getWarningThreshold());
      appendField(payload, check.getErrorThreshold());
      appendField(payload, check.getEpsilonBudget());
      payload.append('\n');
    }
    return sha256Hex(payload.toString());
  }

  private static void appendField(StringBuilder payload, Object value) {
    payload.append(String.valueOf(value)).append(FIELD_SEPARATOR);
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
