# MCP Server

The Data Quality Agent and the central Data Quality Server can expose their functionality as an
[MCP](https://modelcontextprotocol.io) (Model Context Protocol) server. AI assistants that speak MCP
(for example Claude or other MCP clients) can then list and manage quality checks, look at reports
and check status through a single endpoint, using the same account and permissions as the web UI.

## Enabling the MCP server

The MCP server is disabled by default. Enable it with the environment variable
`APP_MCP_ENABLED=true` (or the `app.mcp.enabled=true` application property) and restart the agent.
When disabled, the endpoint `/mcp` returns `404`.

## Endpoint and transport

* Endpoint: `https://<your-agent>/mcp`
* Transport: Streamable HTTP in **stateless** mode — every JSON-RPC message is a single `POST`
  request to `/mcp`; no session handling is required by the client.

## Authentication

The MCP endpoint is protected exactly like the REST API. Obtain a token by logging in:

```bash
curl -X POST https://<your-agent>/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username": "admin", "password": "<password>"}'
```

Then send the token as a bearer header on every MCP request:

```
Authorization: Bearer <token>
```

Tokens expire like UI sessions. Requests without a valid token get `401`.

## Available tools

| Tool | Type | Description |
|:-----|:-----|:------------|
| `list_quality_checks` | read | Lists quality checks (paginated, optional category filter). |
| `get_quality_check` | read | Gets one quality check with query, thresholds and epsilon budget. |
| `create_quality_check` | write | Creates a quality check. |
| `update_quality_check` | write, destructive | Updates a quality check, overwriting query, category and thresholds. |
| `delete_quality_check` | write, destructive | Deletes a quality check. |
| `list_categories` | read | Lists quality check categories. |
| `create_category` | write | Creates a quality check category. |
| `list_reports` | read | Lists report runs as summaries without results or raw counts. |
| `get_report` | read | Returns a report in its obfuscated, released form. |
| `run_report` | write | Starts a new report run (spends differential-privacy budget). |
| `get_health` | read | Checks connectivity to the configured data source. |
| `get_settings` | read | Returns the agent settings with secrets redacted. |
| `list_servers` | read | Lists the central servers this agent is registered with. |

## Privacy notes

* Read tools never spend differential-privacy budget. `run_report` is the **only** tool that does:
  every report run consumes the configured epsilon per released count.
* Reports are returned only in their obfuscated form (noisy ratios, obfuscated totals). Raw counts
  and patient identifiers are never exposed through MCP.
* Secrets in the settings (passwords, API tokens) are redacted and connection URLs are returned
  without credentials or parameters.
* Every write through MCP is recorded in the audit log under the logged-in user.

## Example client configuration

Generic MCP client configuration:

```json
{
  "mcpServers": {
    "fdqf-agent": {
      "url": "https://agent.example.org/mcp",
      "headers": {
        "Authorization": "Bearer <token>"
      }
    }
  }
}
```

List the available tools with `curl`:

```bash
curl -X POST https://<your-agent>/mcp \
  -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
```

## Central server

The central Data Quality Server exposes an MCP endpoint the same way: enable it with
`APP_MCP_ENABLED=true` on the server and restart it. When disabled, `/mcp` returns `404`.

* Endpoint: `https://<your-server>/mcp` (stateless Streamable HTTP, as above)
* Authentication: a login token from `POST /api/auth/login` or an OIDC access token, sent as a
  bearer header. Requests require the **Human user** or **Admin** role; write tools additionally
  require the **Admin** role.

| Tool                           | Type                        | Description                                                        |
|:-------------------------------|:----------------------------|:-------------------------------------------------------------------|
| `list_quality_checks`          | read                        | Lists quality checks with thresholds and versions.                  |
| `get_quality_check`            | read                        | Gets one quality check including all its versions.                  |
| `create_quality_check`         | write, admin                | Creates a quality check (without versions).                         |
| `update_quality_check`         | write, destructive, admin   | Updates a quality check, overwriting all of its fields.             |
| `create_quality_check_version` | write, admin                | Adds a new immutable version (query and type) to a quality check.   |
| `list_categories`              | read                        | Lists quality check categories.                                     |
| `create_category`              | write, admin                | Creates a quality check category.                                   |
| `list_agents`                  | read                        | Lists registered agents.                                            |
| `get_agent`                    | read                        | Gets one agent with its interactions and groups.                    |
| `list_groups`                  | read                        | Lists agent groups.                                                 |
| `update_agent_status`          | write, destructive, admin   | Sets an agent's status; `ACTIVE` approves a newly registered agent. |
| `list_reports`                 | read                        | Lists submitted reports, optionally restricted to one agent.        |
| `get_report`                   | read                        | Gets one report with its per-check results.                         |
| `get_counts`                   | read                        | Returns the number of registered agents and stored reports.         |

Report values on the server are obfuscated: per-check result values are noisy ratios in 0-1
(e.g. 0.42 = 42 % of patients) and totalPatients/totalSamples are obfuscated counts; the server
never sees raw counts.
