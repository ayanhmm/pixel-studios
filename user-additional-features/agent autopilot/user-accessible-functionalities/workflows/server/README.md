# Auto-pilot: workflows

Auto-pilot's tools that read, make and change the owner's workflows and start, follow and stop their runs. Each is one studio route (`/api/autopilot/workflows/…`), the same the Workflows page calls.

`run_workflow` asks the owner first (Ask me) even when the group is Allowed. There's no tool for the owner's OK on a step that waits before it starts: that OK is the owner's own, on the run's Chats tab.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotWorkflowTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

`test/java/AutopilotWorkflowTests.java` calls the routes these tools call; `test/java/AutopilotTests.java` checks every group has its tools.
