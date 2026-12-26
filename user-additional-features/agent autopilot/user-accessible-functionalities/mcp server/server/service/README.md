# Auto-pilot: MCP server: service

What MCP calls mean in the studio.

## Classes

- `McpProtocol`: JSON-RPC over MCP: `initialize` (opens a session), `ping`, `tools/list`, `tools/call`, notifications and batches; anything else is "method not found". Protocol versions 2024-11-05 to 2025-11-25.
- `McpSessions`: the open sessions (at most 50; one idle for an hour is ended).
- `McpSessionContext`: one session's working space, an `AutopilotContext` with in-memory drafts, snapshots and what it made. It never calls Auto-pilot's models.
- `McpToolbox`: which tools are offered (the chosen read and edit groups, installed, set to Allowed), their MCP definitions, and running a call through `AutopilotTools.run`. Adds `save_draft`, the MCP stand-in for `write_video_document`. Refuses while Auto-pilot is paused. What a studio page has to make is asked for through `AutopilotPageJobs` and waited for.

## Depends on

Auto-pilot's `tools` (including `AutopilotContext`), `api`, `dao` and `llm` packages; core's `util`.

## Used by

The `web` package.

## Tests

`AutopilotMcpTests` (group `autopilot_mcp`).
