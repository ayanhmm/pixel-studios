# Auto-pilot: testing the studio

Auto-pilot's (and MCP's) tools for the Dev test studio's cases: list and open one, save what was seen, write or change one.

A folder taken away takes its tools with it. Without the Dev test studio add-on the tools aren't offered.

## Classes

- `AutopilotTestingTools`: its five tools, in the group "Testing the studio" (Allowed at first; offered over MCP).

## Depends on

The add-on's `tools` package; the Dev test studio only through the studio's own routes (`/api/dev-test-studio`).

## Used by

Nothing imports it: the studio loads it from `../addon.json`.

## Tests

In the add-on's `test/`: `AutopilotTestingChecks.java`.
