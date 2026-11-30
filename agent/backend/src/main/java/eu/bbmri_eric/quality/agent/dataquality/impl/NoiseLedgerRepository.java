package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseLedgerEntry;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoiseLedgerRepository extends JpaRepository<NoiseLedgerEntry, Long> {
  /** The newest release of a key ("newest" = highest id, append order), if any. */
  Optional<NoiseLedgerEntry> findFirstByReleaseKeyOrderByIdDesc(String releaseKey);
}
