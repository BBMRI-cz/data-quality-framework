package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.quality.agent.dataquality.NoiseLedger;
import eu.bbmri_eric.quality.agent.dataquality.domain.NoiseRefreshRequest;
import eu.bbmri_eric.quality.agent.dataquality.domain.QualityCheck;
import eu.bbmri_eric.quality.agent.dataquality.dto.NoiseDrawDTO;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleaseKey;
import eu.bbmri_eric.quality.agent.dataquality.privacy.ReleasePolicy;
import eu.bbmri_eric.quality.agent.settings.NoiseMechanism;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NoiseRefreshControllerTest {

  private static final String ENDPOINT = "/api/noise-refresh";

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper objectMapper;
  @Autowired private SettingsService settingsService;
  @Autowired private QualityCheckRepository qualityCheckRepository;
  @Autowired private NoiseLedger noiseLedger;
  @Autowired private NoiseLedgerRepository noiseLedgerRepository;
  @Autowired private NoiseRefreshRequestRepository noiseRefreshRequestRepository;

  @BeforeEach
  void setUp() {
    noiseLedgerRepository.deleteAll();
    noiseRefreshRequestRepository.deleteAll();
    qualityCheckRepository.deleteAll(); // deterministic epsilon allocation without built-in checks
    settingsService.updateSettings(
        SettingsDTO.builder()
            .epsilon(10.0)
            .delta(1e-8)
            .minThreshold(10)
            .noiseMechanism(NoiseMechanism.LAPLACE)
            .build());
  }

  private String json(List<Long> checkIds, boolean includeTotals) throws Exception {
    return objectMapper.writeValueAsString(
        Map.of("checkIds", checkIds, "includeTotals", includeTotals));
  }

  @Test
  @WithMockUser(username = "admin")
  void preview_withCheckAndTotals_returnsCostWithoutRecording() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));

    // Single check gets the whole 80% results budget (8.0); each total costs 1.0.
    mockMvc
        .perform(
            post(ENDPOINT + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(check.getId()), true)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.releaseCount").value(3))
        .andExpect(jsonPath("$.epsilonCost").value(10.0))
        .andExpect(jsonPath("$.epsilonSpentLast365Days").value(0.0));

    assertThat(noiseRefreshRequestRepository.findAll()).isEmpty();
  }

  @Test
  @WithMockUser(username = "admin")
  void requestRefresh_recordsOneRequestPerSelectedKey() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));

    mockMvc
        .perform(
            post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(check.getId()), true)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.releaseCount").value(3))
        .andExpect(jsonPath("$.epsilonCost").value(10.0));

    assertThat(noiseRefreshRequestRepository.findAll())
        .extracting(NoiseRefreshRequest::getReleaseKey)
        .containsExactlyInAnyOrder(
            ReleaseKey.forCheck("query1", check.getId()).value(),
            ReleaseKey.PATIENT_TOTAL.value(),
            ReleaseKey.SAMPLE_TOTAL.value());
  }

  @Test
  @WithMockUser(username = "admin")
  void requestRefresh_withUnknownCheckId_returns404AndRecordsNothing() throws Exception {
    mockMvc
        .perform(
            post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(999_999L), false)))
        .andExpect(status().isNotFound());

    assertThat(noiseRefreshRequestRepository.findAll()).isEmpty();
  }

  @Test
  @WithMockUser(username = "admin")
  void preview_withValueDrawnToday_excludesItFromTheCost() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));
    ReleaseKey key = ReleaseKey.forCheck("query1", check.getId());
    givenDrawToday(key, 8.0);

    mockMvc
        .perform(
            post(ENDPOINT + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(check.getId()), false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.releaseCount").value(0))
        .andExpect(jsonPath("$.epsilonCost").value(0.0))
        .andExpect(jsonPath("$.epsilonSpentLast365Days").value(8.0));
  }

  @Test
  void endpoints_withoutAuthentication_return401() throws Exception {
    mockMvc
        .perform(
            post(ENDPOINT + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(), false)))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(json(List.of(), false)))
        .andExpect(status().isUnauthorized());
  }

  private void givenDrawToday(ReleaseKey key, double epsilon) {
    NoiseDrawDTO draw = new NoiseDrawDTO();
    draw.setReleaseKey(key.value());
    draw.setRawValue(100);
    draw.setReleasedValue(95.5);
    draw.setEpsilon(epsilon);
    draw.setSensitivity(ReleasePolicy.CHECK_RESULT_SENSITIVITY);
    draw.setMechanism(NoiseMechanism.LAPLACE);
    noiseLedger.append(draw);
  }
}
