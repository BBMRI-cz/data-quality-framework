package eu.bbmri_eric.quality.agent.settings.impl;

import eu.bbmri_eric.quality.agent.audit.AuditAction;
import eu.bbmri_eric.quality.agent.audit.Audited;
import eu.bbmri_eric.quality.agent.common.EventPublisher;
import eu.bbmri_eric.quality.agent.settings.DatabaseType;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.domain.Settings;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import eu.bbmri_eric.quality.agent.settings.event.DatabaseTypeChangedEvent;
import eu.bbmri_eric.quality.agent.settings.event.SettingsUpdatedEvent;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service implementation for managing application settings. Persists settings to the database and
 * publishes events so other components (e.g. FHIR client, differential privacy engine) can react to
 * changes without tight coupling.
 */
@Service
@Validated
@Transactional
public class SettingsServiceImpl implements SettingsService {

  private static final Logger log = LoggerFactory.getLogger(SettingsServiceImpl.class);

  private final JsonMapper objectMapper;
  private final SettingsRepository settingsRepository;
  private final EventPublisher eventPublisher;

  public SettingsServiceImpl(
      SettingsRepository settingsRepository,
      EventPublisher eventPublisher,
      JsonMapper objectMapper) {
    this.settingsRepository = settingsRepository;
    this.eventPublisher = eventPublisher;
    this.objectMapper = objectMapper;
  }

  @Override
  public SettingsDTO getSettings() {
    Map<String, String> values = loadSettingsMap();
    return objectMapper.convertValue(values, SettingsDTO.class);
  }

  @Override
  @Audited(
      action = AuditAction.SETTINGS_UPDATED,
      module = "settings",
      details = "Settings updated",
      diff = "#target.getSettings()",
      sensitive = {"fhirPassword", "sqlPassword", "omicsboxApiToken"})
  public SettingsDTO updateSettings(SettingsDTO dto) {
    DatabaseType previousDatabaseType = getSettings().getDatabaseType();
    updateSettingsFromDto(dto);
    SettingsDTO updated = getSettings();
    if (updated.getNoiseMechanism() == NoiseMechanism.GAUSSIAN
        && updated.getEpsilon() != null
        && updated.getEpsilon() > 1.0) {
      throw new IllegalArgumentException(
          "Epsilon must be less than or equal to 1.0 when using Gaussian noise");
    }
    eventPublisher.publishEvent(new SettingsUpdatedEvent(updated));
    publishDatabaseTypeChange(previousDatabaseType, updated.getDatabaseType());
    log.info(
        "Settings updated: databaseType={}, noiseMechanism={}, epsilon={}, delta={}, minThreshold={}",
        updated.getDatabaseType(),
        updated.getNoiseMechanism(),
        updated.getEpsilon(),
        updated.getDelta(),
        updated.getMinThreshold());
    return dto;
  }

  private void publishDatabaseTypeChange(
      DatabaseType previousDatabaseType, DatabaseType newDatabaseType) {
    if (newDatabaseType != null && !newDatabaseType.equals(previousDatabaseType)) {
      eventPublisher.publishEvent(new DatabaseTypeChangedEvent(newDatabaseType));
    }
  }

  private void updateSetting(String name, String value) {
    Settings setting =
        settingsRepository
            .findById(name)
            .orElseThrow(() -> new IllegalStateException("Setting not found: " + name));
    setting.setValue(value);
    settingsRepository.save(setting);
  }

  private Map<String, String> loadSettingsMap() {
    return StreamSupport.stream(settingsRepository.findAll().spliterator(), false)
        .collect(Collectors.toMap(Settings::getName, Settings::getValue));
  }

  private void updateSettingsFromDto(Object dto) {
    Map<String, Object> dtoMap = objectMapper.convertValue(dto, new TypeReference<>() {});
    dtoMap.forEach(
        (name, value) -> {
          if (value != null) {
            updateSetting(name, value.toString());
          }
        });
  }
}
