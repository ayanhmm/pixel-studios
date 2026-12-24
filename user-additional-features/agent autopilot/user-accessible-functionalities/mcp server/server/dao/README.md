# Auto-pilot: MCP server: dao

Its own data, in `user-data/` inside the add-on's folder (or the test data folder in tests).

## Classes

- `McpData`: `settings.json` (on, off by default; port, 8766 by default, 1024 to 65535 and never the studio's own; groups) and `calls.json` (the last 200 calls, no arguments). Writes are atomic.

## Depends on

Core's `addons`, `config` and `util`.

## Used by

The `web` and `service` packages.

## Tests

`AutopilotMcpTests` (group `autopilot_mcp`).
