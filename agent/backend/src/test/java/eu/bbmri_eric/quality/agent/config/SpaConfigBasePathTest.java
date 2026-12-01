package eu.bbmri_eric.quality.agent.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.base-path=/dq-agent/")
class SpaConfigBasePathTest {

  private static final String BASE_HREF = "<base href=\"/dq-agent/\">";

  @Autowired private MockMvc mockMvc;

  @Test
  void rootPath_forwardsToIndexHtml() throws Exception {
    mockMvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
  }

  @Test
  void indexHtml_requestedDirectly_containsBaseHref() throws Exception {
    mockMvc
        .perform(get("/index.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(BASE_HREF)));
  }

  @Test
  void indexHtml_forClientSideRoute_containsBaseHref() throws Exception {
    mockMvc
        .perform(get("/reports/5"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(BASE_HREF)));
  }

  @Test
  void apiHealth_isStillRoutedToController() throws Exception {
    mockMvc.perform(get("/api/health")).andExpect(status().isOk());
  }
}
