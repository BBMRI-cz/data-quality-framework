package eu.bbmri_eric.quality.server.setting;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SettingsControllerTest {

  public static final String API_V1_SETTINGS = "/api/v1/settings";
  public static final String API_V1_SETTINGS_OIDC = "/api/v1/settings/oidc";

  @Autowired private MockMvc mockMvc;

  @Test
  @WithMockUser(roles = "HUMAN_USER")
  void patchOidcSettings_withHumanUserRole_shouldReturn403() throws Exception {
    mockMvc
        .perform(patch(API_V1_SETTINGS_OIDC).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getSettings_endpointRemoved_returns403ForAdmin() throws Exception {
    mockMvc.perform(get(API_V1_SETTINGS)).andExpect(status().isForbidden());
  }
}
