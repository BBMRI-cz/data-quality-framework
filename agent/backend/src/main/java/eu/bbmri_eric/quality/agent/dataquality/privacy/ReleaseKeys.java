package eu.bbmri_eric.quality.agent.dataquality.privacy;

import eu.bbmri_eric.quality.agent.dataquality.dto.QualityCheckDTO;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves {@link ReleaseKey}s from the set of currently configured checks: known checks hash their
 * query, results whose check has been removed fall back to the hashed local check id. Also answers
 * whether a check still exists, which lets the ledger seeder skip history that is no longer
 * releasable.
 */
public final class ReleaseKeys {

  private final Map<Long, QualityCheckDTO> checkById;

  private ReleaseKeys(Map<Long, QualityCheckDTO> checkById) {
    this.checkById = checkById;
  }

  public static ReleaseKeys of(List<QualityCheckDTO> currentChecks) {
    return new ReleaseKeys(
        currentChecks.stream()
            .collect(Collectors.toMap(QualityCheckDTO::getId, Function.identity())));
  }

  /** The release key of a check result, hashed from its query if the check still exists. */
  public ReleaseKey forCheck(Long checkId) {
    QualityCheckDTO check = checkById.get(checkId);
    return ReleaseKey.forCheck(check == null ? null : check.getQuery(), checkId);
  }

  public boolean isCurrentCheck(Long checkId) {
    return checkById.containsKey(checkId);
  }
}
