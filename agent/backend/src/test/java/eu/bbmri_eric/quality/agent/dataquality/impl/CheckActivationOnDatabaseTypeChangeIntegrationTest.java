package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.bbmri_eric.quality.agent.dataquality.QualityCheckType;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.domain.Settings;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import eu.bbmri_eric.quality.agent.settings.impl.SettingsRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CheckActivationOnDatabaseTypeChangeIntegrationTest {

  @Autowired private SettingsService settingsService;
  @Autowired private SettingsRepository settingsRepository;
  @Autowired private QualityCheckRepository qualityCheckRepository;

  @BeforeEach
  void setUp() {
    setStoredDatabaseType(DatabaseType.FHIR);
    qualityCheckRepository.deleteAll();
    saveCheck("CQL check", QualityCheckType.CQL);
    saveCheck("Built-in check", QualityCheckType.JAVA);
    saveCheck("SQL check", QualityCheckType.SQL);
    saveCheck("Python check", QualityCheckType.PYTHON);
  }

  @Test
  void updateSettings_switchingFromFhirToOmicsbox_activatesOnlyPythonChecks() {
    updateDatabaseType(DatabaseType.OMICSBOX);

    assertThat(activeTypes()).containsExactly(QualityCheckType.PYTHON);
  }

  @Test
  void updateSettings_switchingFromOmicsboxBackToFhir_reactivatesCqlAndJavaChecks() {
    updateDatabaseType(DatabaseType.OMICSBOX);
    updateDatabaseType(DatabaseType.FHIR);

    assertThat(activeTypes())
        .containsExactlyInAnyOrder(QualityCheckType.CQL, QualityCheckType.JAVA);
  }

  @Test
  void updateSettings_switchingFromFhirToSql_activatesOnlySqlChecks() {
    updateDatabaseType(DatabaseType.SQL);

    assertThat(activeTypes()).containsExactly(QualityCheckType.SQL);
  }

  @Test
  void updateSettings_withUnchangedDatabaseType_keepsManualCheckSelection() {
    QualityCheck cqlCheck = findByName("CQL check");
    cqlCheck.setActive(false);
    qualityCheckRepository.save(cqlCheck);
    QualityCheck sqlCheck = findByName("SQL check");
    sqlCheck.setActive(false);
    qualityCheckRepository.save(sqlCheck);

    updateDatabaseType(DatabaseType.FHIR);

    assertThat(activeTypes())
        .containsExactlyInAnyOrder(QualityCheckType.JAVA, QualityCheckType.PYTHON);
  }

  private void updateDatabaseType(DatabaseType databaseType) {
    settingsService.updateSettings(SettingsDTO.builder().databaseType(databaseType).build());
  }

  private void setStoredDatabaseType(DatabaseType databaseType) {
    Settings databaseTypeSetting = settingsRepository.findById("databaseType").orElseThrow();
    databaseTypeSetting.setValue(databaseType.getValue());
    settingsRepository.save(databaseTypeSetting);
  }

  private void saveCheck(String name, QualityCheckType type) {
    QualityCheck check = new QualityCheck(name, "Description of " + name, "SELECT 1");
    check.setType(type);
    qualityCheckRepository.save(check);
  }

  private List<QualityCheckType> activeTypes() {
    return qualityCheckRepository.findAll().stream()
        .filter(QualityCheck::isActive)
        .map(QualityCheck::getType)
        .toList();
  }

  private QualityCheck findByName(String name) {
    return qualityCheckRepository.findAll().stream()
        .filter(check -> check.getName().equals(name))
        .findFirst()
        .orElseThrow();
  }
}
