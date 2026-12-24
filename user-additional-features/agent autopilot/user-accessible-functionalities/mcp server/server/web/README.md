# Auto-pilot: MCP server: web

The two ways in: the MCP endpoint itself and the settings panel's routes.

## Classes

- `McpHttp`: its own small HTTP server on `127.0.0.1:<port>` (default 8766), only path `/mcp`. POST takes JSON-RPC, DELETE ends a session; refuses a Host or Origin that isn't this computer (403), a wrong content type (415), a body over 4 MB (413) and an unknown `MCP-Protocol-Version` (400). `apply()` starts, moves or stops it to match the settings.
- `McpSettingsRoutes`: `GET /api/autopilot-mcp` (settings, status, groups, tools, recent calls, the bridge's path), `POST /api/autopilot-mcp` (on, port, groups), `POST /api/autopilot-mcp/log/clear`. These are on the studio's own port, for its page.

## Depends on

Its `service` and `dao` packages; Auto-pilot's `tools`, `api` and `dao` packages; core's `addons`, `http` and `util`.

## Used by

`McpServerAddOn`.

## Tests

`AutopilotMcpTests` (group `autopilot_mcp`).
