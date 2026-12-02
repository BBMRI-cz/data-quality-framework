package eu.bbmri_eric.quality.agent.mcp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class McpDisabledTest {

  private static final String ACCEPT_VALUE = "application/json, text/event-stream";

  @Autowired private MockMvc mockMvc;

  @Test
  @WithUserDetails("admin")
  void postMcp_whenDisabled_returnsNotFound() throws Exception {
    mockMvc
        .perform(
            post("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT, ACCEPT_VALUE)
                .content("{}"))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithUserDetails("admin")
  void getMcp_whenDisabled_returnsNotFound() throws Exception {
    mockMvc
        .perform(get("/mcp").header(HttpHeaders.ACCEPT, ACCEPT_VALUE))
        .andExpect(status().isNotFound());
  }

  @Test
  void getMcp_whenDisabledWithoutCredentials_returnsNotFound() throws Exception {
    mockMvc
        .perform(get("/mcp").header(HttpHeaders.ACCEPT, ACCEPT_VALUE))
        .andExpect(status().isNotFound());
  }

  @Test
  void postMcp_whenDisabledWithoutCredentials_returnsNotFound() throws Exception {
    mockMvc
        .perform(
            post("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT, ACCEPT_VALUE)
                .content("{}"))
        .andExpect(status().isNotFound());
  }
}
