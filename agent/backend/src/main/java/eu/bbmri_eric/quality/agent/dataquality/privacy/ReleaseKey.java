package eu.bbmri_eric.quality.agent.dataquality.privacy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import lombok.EqualsAndHashCode;

/**
 * Stable identity of one noise release: the value the agent keeps reusing for a count lives under
 * exactly one key, independent of local database ids. Check results are keyed by lower-case hex
 * SHA-256 of the query text (falling back to the local check id when no query is known), so noise
 * survives check re-creation and manifest reinstalls; entity totals use fixed keys.
 */
@EqualsAndHashCode
public final class ReleaseKey {

  /** Key of the noisy patient total (never stratified, fixed for every deployment). */
  public static final ReleaseKey PATIENT_TOTAL = new ReleaseKey("total:patients");

  /** Key of the noisy sample (secondary entity) total. */
  public static final ReleaseKey SAMPLE_TOTAL = new ReleaseKey("total:samples");

  private final String value;

  private ReleaseKey(String value) {
    this.value = value;
  }

  /** The release key of a check result: hashed query text, or the check id when unqueryable. */
  public static ReleaseKey forCheck(String query, Long checkId) {
    String text = query != null ? query : checkId.toString();
    return new ReleaseKey(sha256Hex(text));
  }

  /** The string stored in the noise ledger and the server payload. */
  public String value() {
    return value;
  }

  @Override
  public String toString() {
    return value;
  }

  private static String sha256Hex(String text) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 is guaranteed by the JCA on every JVM; a library bug would stop startup anyway.
      throw new IllegalStateException("SHA-256 algorithm not available", e);
    }
  }
}
