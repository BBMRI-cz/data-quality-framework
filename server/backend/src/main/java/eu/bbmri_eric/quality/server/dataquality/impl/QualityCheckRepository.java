package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository for managing QualityCheck entities. */
@Repository
interface QualityCheckRepository extends JpaRepository<QualityCheck, Long> {

  Optional<QualityCheck> findByVersions_Hash(String hash);

  /**
   * Blocks until no other transaction holds the registration lock for the hash; released on commit
   * or rollback.
   */
  @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(hashtext(:hash))", nativeQuery = true)
  Integer lockRegistration(@Param("hash") String hash);
}
