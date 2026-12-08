package eu.bbmri_eric.quality.server.dataquality.impl;

import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.server.dataquality.domain.QualityCheckVersion;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Registers a quality check first seen in a report in its own transaction. */
@Component
class QualityCheckAutoRegistrar {

  private final QualityCheckRepository qualityCheckRepository;

  public QualityCheckAutoRegistrar(QualityCheckRepository qualityCheckRepository) {
    this.qualityCheckRepository = qualityCheckRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void register(String hash, String name) {
    QualityCheck check = new QualityCheck(name, "");
    check.addVersion(new QualityCheckVersion(check, 1, "", hash));
    qualityCheckRepository.saveAndFlush(check);
  }
}
