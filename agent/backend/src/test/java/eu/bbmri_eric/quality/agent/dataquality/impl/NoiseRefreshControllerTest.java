package eu.bbmri_eric.quality.agent.dataquality.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
  private static final String TOTALS_NAME = "Patient and sample totals";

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
  void plan_withOneNeverReleasedCheck_listsCheckAndTotalsAsDue() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));

    // Single check gets the whole 80% results budget (8.0); the totals entry costs 2 x 1.0.
    mockMvc
        .perform(get(ENDPOINT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.epsilonSpentLast365Days").value(0.0))
        .andExpect(jsonPath("$.values.length()").value(2))
        .andExpect(jsonPath("$.values[0].checkId").value(check.getId()))
        .andExpect(jsonPath("$.values[0].name").value("c1"))
        .andExpect(jsonPath("$.values[0].epsilon").value(8.0))
        .andExpect(jsonPath("$.values[0].drawDue").value(true))
        .andExpect(jsonPath("$.values[1].checkId").doesNotExist())
        .andExpect(jsonPath("$.values[1].name").value(TOTALS_NAME))
        .andExpect(jsonPath("$.values[1].epsilon").value(2.0))
        .andExpect(jsonPath("$.values[1].drawDue").value(true));
  }

  @Test
  @WithMockUser(username = "admin")
  void plan_withInactiveCheck_excludesItAndLeavesActiveEpsilonUnchanged() throws Exception {
    QualityCheck active = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));
    QualityCheck inactive = new QualityCheck("c2", "Check 2", "query2");
    inactive.setActive(false);
    qualityCheckRepository.save(inactive);

    // The inactive check gets no row and no share of the budget, so the active check keeps the
    // same 8.0 as in plan_withOneNeverReleasedCheck_listsCheckAndTotalsAsDue.
    mockMvc
        .perform(get(ENDPOINT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.values.length()").value(2))
        .andExpect(jsonPath("$.values[0].checkId").value(active.getId()))
        .andExpect(jsonPath("$.values[0].name").value("c1"))
        .andExpect(jsonPath("$.values[0].epsilon").value(8.0))
        .andExpect(jsonPath("$.values[1].checkId").doesNotExist())
        .andExpect(jsonPath("$.values[1].name").value(TOTALS_NAME));
  }

  @Test
  @WithMockUser(username = "admin")
  void plan_afterDraw_releasedCheckIsNotDueButNeverDrawnTotalsAre() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));
    givenDraw(ReleaseKey.forCheck("query1", check.getId()), 8.0);

    mockMvc
        .perform(get(ENDPOINT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.epsilonSpentLast365Days").value(8.0))
        .andExpect(jsonPath("$.values[0].drawDue").value(false))
        .andExpect(jsonPath("$.values[1].name").value(TOTALS_NAME))
        .andExpect(jsonPath("$.values[1].drawDue").value(true));
  }

  @Test
  @WithMockUser(username = "admin")
  void plan_withPendingRefreshRequest_releasedCheckIsDueAgain() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));
    ReleaseKey key = ReleaseKey.forCheck("query1", check.getId());
    givenDraw(key, 8.0);
    noiseLedger.requestRefresh(key);

    mockMvc
        .perform(get(ENDPOINT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.values[0].drawDue").value(true));
  }

  @Test
  @WithMockUser(username = "admin")
  void plan_withTwoChecksSharingAQuery_emitsOneGroupedRowWithTheFirstCheckEpsilon()
      throws Exception {
    QualityCheck first = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "same"));
    QualityCheck second = qualityCheckRepository.save(new QualityCheck("c2", "Check 2", "same"));

    // The two checks share one draw: one row priced with the first check's 4.0, so the sum over
    // the rows (4.0 + 2.0 totals) counts the shared draw exactly once.
    mockMvc
        .perform(get(ENDPOINT))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.values.length()").value(2))
        .andExpect(jsonPath("$.values[0].checkId").value(first.getId()))
        .andExpect(jsonPath("$.values[0].checkIds[0]").value(first.getId()))
        .andExpect(jsonPath("$.values[0].checkIds[1]").value(second.getId()))
        .andExpect(jsonPath("$.values[0].name").value("c1, c2"))
        .andExpect(jsonPath("$.values[0].epsilon").value(4.0))
        .andExpect(jsonPath("$.values[0].drawDue").value(true))
        .andExpect(jsonPath("$.values[1].name").value(TOTALS_NAME))
        .andExpect(jsonPath("$.values[1].epsilon").value(2.0));
  }

  @Test
  @WithMockUser(username = "admin")
  void requestRefresh_recordsOneRequestPerSelectedKey_andReturnsNoContent() throws Exception {
    QualityCheck check = qualityCheckRepository.save(new QualityCheck("c1", "Check 1", "query1"));

    mockMvc
        .perform(
            post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(List.of(check.getId()), true)))
        .andExpect(status().isNoContent());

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
  void endpoints_withoutAuthentication_return401() throws Exception {
    mockMvc.perform(get(ENDPOINT)).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(json(List.of(), false)))
        .andExpect(status().isUnauthorized());
  }

  private void givenDraw(ReleaseKey key, double epsilon) {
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
