package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.Report;
import eu.bbmri_eric.quality.agent.dataquality.domain.ReportStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ReportRepository extends JpaRepository<Report, Long> {
  List<Report> findAllByStatusIs(ReportStatus status);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("update Report r set r.sharedAt = :sharedAt where r.id = :id and r.sharedAt is null")
  int markShared(@Param("id") Long id, @Param("sharedAt") LocalDateTime sharedAt);
}
