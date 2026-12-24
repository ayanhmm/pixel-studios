# Auto-pilot: MCP server: bridge

For MCP clients that only speak stdio (Claude Desktop): reads JSON-RPC lines on stdin, sends each to `http://127.0.0.1:<port>/mcp`, and writes the answers on stdout. Started by `../../stdio-bridge.sh`, not by the studio.

## Classes

- `McpStdioBridge`: the bridge. Keeps the session, starts a new one if the studio restarted, and answers with a clear error when the studio isn't running or the server is off.

## Depends on

The JDK only.

## Used by

`stdio-bridge.sh`.

## Tests

`AutopilotMcpTests` (group `autopilot_mcp`) runs it against a live server.
