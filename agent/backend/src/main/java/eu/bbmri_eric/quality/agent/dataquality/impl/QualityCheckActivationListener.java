package eu.bbmri_eric.quality.agent.dataquality.impl;

import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.event.DatabaseTypeChangedEvent;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps check activation aligned with the configured data store: when an admin switches the data
 * source type, checks compatible with the new type are activated and the others deactivated, so
 * that activation shown in the UI matches what the report pipeline will actually run.
 */
@Slf4j
@Component
class QualityCheckActivationListener {

  private final QualityCheckRepository qualityCheckRepository;

  QualityCheckActivationListener(QualityCheckRepository qualityCheckRepository) {
    this.qualityCheckRepository = qualityCheckRepository;
  }

  @EventListener
  @Transactional
  public void onDatabaseTypeChanged(DatabaseTypeChangedEvent event) {
    DatabaseType databaseType = event.getDatabaseType();
    List<QualityCheck> changedChecks = new ArrayList<>();
    int activated = 0;
    int deactivated = 0;
    for (QualityCheck check : qualityCheckRepository.findAll()) {
      boolean shouldRunOnNewType = check.getType().runsOn(databaseType);
      if (check.isActive() == shouldRunOnNewType) {
        continue;
      }
      check.setActive(shouldRunOnNewType);
      if (shouldRunOnNewType) {
        activated++;
      } else {
        deactivated++;
      }
      changedChecks.add(check);
    }
    qualityCheckRepository.saveAll(changedChecks);
    log.info(
        "Data store type changed to {}: {} quality checks activated, {} deactivated",
        databaseType,
        activated,
        deactivated);
  }
}
