package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseDraw;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoiseLedgerRepository extends JpaRepository<NoiseDraw, Long> {
  /** All draws for the given metric keys, newest first ("newest" = highest id, append order). */
  List<NoiseDraw> findByMetricKeyInOrderByIdDesc(Collection<String> keys);
}
