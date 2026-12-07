package eu.bbmri_eric.quality.agent.mcp;

import eu.bbmri_eric.quality.agent.dataquality.DataStoreFactory;
import eu.bbmri_eric.quality.agent.dataquality.dto.DBStatus;
import eu.bbmri_eric.quality.agent.dataquality.dto.DatabaseHealthDTO;
import eu.bbmri_eric.quality.agent.server.ServerService;
import eu.bbmri_eric.quality.agent.server.dto.ServerDto;
import eu.bbmri_eric.quality.agent.settings.SettingsService;
import eu.bbmri_eric.quality.agent.settings.dto.SettingsDTO;
import java.util.List;
import org.json.JSONObject;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools reporting the agent status, settings and connected servers. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class AgentStatusMcpTools {

  private final DataStoreFactory dataStoreFactory;
  private final SettingsService settingsService;
  private final ServerService serverService;

  AgentStatusMcpTools(
      DataStoreFactory dataStoreFactory,
      SettingsService settingsService,
      ServerService serverService) {
    this.dataStoreFactory = dataStoreFactory;
    this.settingsService = settingsService;
    this.serverService = serverService;
  }

  /** Checks connectivity to the configured data source. */
  @McpTool(
      name = "get_health",
      description =
          "Checks connectivity to the configured data source (FHIR or SQL) and returns its health"
              + " status.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public DatabaseHealthDTO getHealth() {
    try {
      return toHealthDTO(dataStoreFactory.resolveDataStore().checkHealth());
    } catch (Exception e) {
      return new DatabaseHealthDTO(DBStatus.DOWN, redactConfiguredUrls(e.getMessage()), null);
    }
  }

  private DatabaseHealthDTO toHealthDTO(JSONObject health) {
    if ("UP".equals(health.optString("status"))) {
      Object details = health.opt("details");
      String detailsText =
          details == null || JSONObject.NULL.equals(details) ? null : details.toString();
      return new DatabaseHealthDTO(DBStatus.UP, null, detailsText);
    }
    JSONObject details = health.optJSONObject("details");
    String error = details == null ? null : details.optString("error", null);
    return new DatabaseHealthDTO(DBStatus.DOWN, redactConfiguredUrls(error), null);
  }

  /** Replaces any configured data-source URL found in the text with its sanitized form. */
  private String redactConfiguredUrls(String text) {
    if (text == null) {
      return text;
    }
    SettingsDTO settings = settingsService.getSettings();
    String redacted = text;
    for (String url :
        new String[] {settings.getFhirUrl(), settings.getSqlUrl(), settings.getOmicsboxUrl()}) {
      if (url != null && !url.isBlank()) {
        redacted = redacted.replace(url, sanitizeUrl(url));
      }
    }
    return redacted;
  }

  /** Returns the agent settings with secrets redacted. */
  @McpTool(
      name = "get_settings",
      description =
          "Returns the agent settings with all secrets redacted. epsilon is the total"
              + " differential-privacy budget per report run, delta the privacy failure"
              + " probability, minThreshold the count below which results are suppressed, and"
              + " noiseRefreshPeriodDays the number of days after which stored noise is refreshed.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public SettingsDTO getSettings() {
    SettingsDTO settings = settingsService.getSettings();
    settings.setFhirPassword(null);
    settings.setSqlPassword(null);
    settings.setOmicsboxApiToken(null);
    settings.setFhirUrl(sanitizeUrl(settings.getFhirUrl()));
    settings.setSqlUrl(sanitizeUrl(settings.getSqlUrl()));
    settings.setOmicsboxUrl(sanitizeUrl(settings.getOmicsboxUrl()));
    return settings;
  }

  private static String sanitizeUrl(String url) {
    if (url == null || url.isBlank()) {
      return url;
    }
    String sanitized = url;
    int schemeEnd = sanitized.indexOf("://");
    if (schemeEnd >= 0) {
      int authorityEnd = firstIndexOf(sanitized, schemeEnd + 3, '/', '?', ';');
      int userInfoEnd = sanitized.lastIndexOf('@', authorityEnd - 1);
      if (userInfoEnd > schemeEnd + 2) {
        sanitized = sanitized.substring(0, schemeEnd + 3) + sanitized.substring(userInfoEnd + 1);
      }
    }
    return sanitized.substring(0, firstIndexOf(sanitized, 0, '?', ';'));
  }

  private static int firstIndexOf(String value, int from, char... candidates) {
    for (int i = from; i < value.length(); i++) {
      for (char candidate : candidates) {
        if (value.charAt(i) == candidate) {
          return i;
        }
      }
    }
    return value.length();
  }

  /** Lists the central servers this agent is registered with. */
  @McpTool(
      name = "list_servers",
      description =
          "Lists the central quality-monitor servers this agent is registered with, including"
              + " their connection status.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<ServerDto> listServers() {
    return serverService.findAll();
  }
}
