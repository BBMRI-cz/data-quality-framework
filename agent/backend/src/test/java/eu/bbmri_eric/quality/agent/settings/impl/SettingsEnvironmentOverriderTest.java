package eu.bbmri_eric.quality.agent.settings.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import jakarta.validation.ConstraintViolationException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class SettingsEnvironmentOverriderTest {

  private final JsonMapper objectMapper = new JsonMapper();
  @Mock private SettingsService settingsService;
  @Mock private ApplicationArguments args;
  private Map<String, String> testEnv;
  private SettingsEnvironmentOverrider overrider;

  @BeforeEach
  void setUp() {
    testEnv = new HashMap<>();
    overrider =
        new SettingsEnvironmentOverrider(settingsService, objectMapper) {
          @Override
          protected Map<String, String> getSystemEnv() {
            return testEnv;
          }
        };
  }

  private SettingsDTO defaultSettingsDTO() {
    return SettingsDTO.builder()
        .agentId("agent-123")
        .fhirUrl("http://url.com")
        .fhirUsername("user")
        .fhirPassword("cGFzcw==")
        .epsilon(1.0)
        .delta(1e-8)
        .minThreshold(10)
        .noiseMechanism(NoiseMechanism.LAPLACE)
        .build();
  }

  @Test
  void run_shouldOverrideFhirSettings_whenEnvironmentVariableExists() {
    SettingsDTO initial = defaultSettingsDTO();
    initial.setFhirUrl("http://old-url.com");
    initial.setFhirUsername("oldUser");
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_FHIR_URL", "http://new-url.com");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals("http://new-url.com", captor.getValue().getFhirUrl());
    assertEquals("oldUser", captor.getValue().getFhirUsername());
  }

  @Test
  void run_shouldNotUpdateSettings_whenValueIsSame() {
    when(settingsService.getSettings()).thenReturn(defaultSettingsDTO());
    testEnv.put("APP_SETTING_FHIR_URL", "http://url.com");
    overrider.run(args);
    verify(settingsService, never()).updateSettings(any());
  }

  @Test
  void run_shouldIgnoreEnvironmentVariablesWithoutPrefix() {
    testEnv.put("FHIR_URL", "http://ignored-url.com");
    overrider.run(args);
    verify(settingsService, never()).updateSettings(any());
  }

  @Test
  void run_shouldNotApplyInvalidOverride_butKeepStartupAlive() {
    SettingsDTO initial = defaultSettingsDTO();
    when(settingsService.getSettings()).thenReturn(initial);
    when(settingsService.updateSettings(any()))
        .thenThrow(new ConstraintViolationException("rejected", Set.of()));
    testEnv.put("APP_SETTING_EPSILON", "1e9");

    // The invalid override must be logged and skipped, not crash the startup.
    overrider.run(args);
  }

  @Test
  void run_shouldHandleCaseInsensitiveMatching() {
    SettingsDTO initial = defaultSettingsDTO();
    initial.setFhirUsername("oldUser");
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_FHIRUSERNAME", "newUser");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals("newUser", captor.getValue().getFhirUsername());
  }

  @Test
  void run_shouldNormalizeUnderscoresAndDots() {
    SettingsDTO initial = defaultSettingsDTO();
    initial.setFhirUrl("http://old-url.com");
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_FHIR.URL", "http://new-url.com");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals("http://new-url.com", captor.getValue().getFhirUrl());
  }

  @Test
  void run_shouldHandleDuplicateNormalizedKeysDeterministically() {
    SettingsDTO initial = defaultSettingsDTO();
    initial.setFhirUrl("http://old-url.com");
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_FHIRURL", "http://winner.com");
    testEnv.put("APP_SETTING_FHIR_URL", "http://loser.com");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals("http://winner.com", captor.getValue().getFhirUrl());
  }

  @Test
  void run_shouldOverrideAutomaticReporting_whenEnvironmentVariableExists() {
    SettingsDTO initial = defaultSettingsDTO();
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_AUTOMATIC_REPORTING", "false");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals(Boolean.FALSE, captor.getValue().getAutomaticReporting());
  }

  @Test
  void run_shouldOverrideDiffPrivacySettings_whenEnvironmentVariableExists() {
    SettingsDTO initial = defaultSettingsDTO();
    when(settingsService.getSettings()).thenReturn(initial);

    testEnv.put("APP_SETTING_EPSILON", "5.0");
    overrider.run(args);

    ArgumentCaptor<SettingsDTO> captor = ArgumentCaptor.forClass(SettingsDTO.class);
    verify(settingsService).updateSettings(captor.capture());
    assertEquals("5.0", captor.getValue().getEpsilon().toString());
  }
}
