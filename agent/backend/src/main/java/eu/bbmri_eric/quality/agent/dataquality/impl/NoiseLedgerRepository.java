package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NoiseLedgerRepository extends JpaRepository<NoiseLedgerEntry, Long> {
  /** The newest release of a key ("newest" = highest id, append order), if any. */
  Optional<NoiseLedgerEntry> findFirstByReleaseKeyOrderByIdDesc(String releaseKey);

  /** Total epsilon spent by draws recorded at or after the given instant (budget overview). */
  @Query("select coalesce(sum(e.epsilon), 0.0) from NoiseLedgerEntry e where e.drawnAt >= :since")
  double sumEpsilonDrawnSince(@Param("since") LocalDateTime since);
}
