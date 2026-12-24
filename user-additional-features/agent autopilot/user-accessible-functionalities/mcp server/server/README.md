# Auto-pilot: MCP server: server

The MCP server's Java code. `McpServerAddOn` is what the studio loads (from `../addon.json`): it answers the settings routes and, at start, starts the server if the owner turned it on.

## Classes

- `McpServerAddOn`: the add-on's `AddOns.Server`.

## Folders

- `web/`: the MCP HTTP endpoint and the panel's routes.
- `service/`: the protocol, sessions and the toolbox that maps MCP calls to Auto-pilot's tools.
- `dao/`: its settings and call log.
- `bridge/`: the stdio bridge, a separate small program.

## Depends on

Core's `addons` and `http` packages; its own `web` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`.

## Tests

`../../../test/java/AutopilotMcpTests.java` (group `autopilot_mcp`).
