package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseRefreshRequest;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoiseRefreshRequestRepository extends JpaRepository<NoiseRefreshRequest, String> {}
