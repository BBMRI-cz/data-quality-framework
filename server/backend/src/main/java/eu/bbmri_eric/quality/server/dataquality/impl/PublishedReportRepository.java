package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.dataquality.domain.PublishedReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Repository for immutable publication snapshots. */
@Repository
interface PublishedReportRepository extends JpaRepository<PublishedReport, String> {}
