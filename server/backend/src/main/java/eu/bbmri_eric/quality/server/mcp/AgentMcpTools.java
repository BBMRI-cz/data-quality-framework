package eu.bbmri_eric.quality.server.mcp;

import eu.bbmri_eric.quality.server.dataquality.AgentService;
import eu.bbmri_eric.quality.server.dataquality.GroupService;
import eu.bbmri_eric.quality.server.dataquality.domain.AgentStatus;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentDTO;
import eu.bbmri_eric.quality.server.dataquality.dto.AgentUpdateRequest;
import eu.bbmri_eric.quality.server.dataquality.dto.GroupDTO;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Set;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** MCP tools for browsing agents and groups and for approving agent statuses. */
@Component
@ConditionalOnProperty(name = "app.mcp.enabled", havingValue = "true")
class AgentMcpTools {

  private final AgentService agentService;
  private final GroupService groupService;
  private final McpAccessGuard accessGuard;

  AgentMcpTools(AgentService agentService, GroupService groupService, McpAccessGuard accessGuard) {
    this.agentService = agentService;
    this.groupService = groupService;
    this.accessGuard = accessGuard;
  }

  /** Lists all registered agents. */
  @McpTool(
      name = "list_agents",
      description =
          "Lists all registered agents with id, name, version, status and last interaction info.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<AgentDTO> listAgents() {
    return agentService.listAll();
  }

  /** Returns one agent by id, including its interactions. */
  @McpTool(
      name = "get_agent",
      description =
          "Gets one agent by id, including its interactions and the groups it belongs to.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public AgentDTO getAgent(@McpToolParam(description = "UUID of the agent") String id) {
    return agentService.findById(id, true);
  }

  /** Lists all agent groups. */
  @McpTool(
      name = "list_groups",
      description = "Lists all agent groups with their member agent ids.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<GroupDTO> listGroups() {
    return groupService.findAll();
  }

  /** Updates only the status of one agent. */
  @McpTool(
      name = "update_agent_status",
      description =
          "Updates only the status of one agent; name and version stay untouched. Status is PENDING,"
              + " ACTIVE or INACTIVE; ACTIVE approves a newly registered agent. Requires the Admin"
              + " role.",
      annotations =
          @McpTool.McpAnnotations(
              readOnlyHint = false,
              destructiveHint = true,
              idempotentHint = true,
              openWorldHint = false))
  public AgentDTO updateAgentStatus(
      @McpToolParam(description = "UUID of the agent") String id,
      @McpToolParam(description = "New status: PENDING, ACTIVE or INACTIVE") AgentStatus status) {
    accessGuard.requireAdmin();
    if (status == null) {
      throw new ConstraintViolationException("Required argument is missing", Set.of());
    }
    return agentService.update(new AgentUpdateRequest(null, status), id);
  }
}
