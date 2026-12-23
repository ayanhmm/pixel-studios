# Auto-pilot: raising issues: tools

Auto-pilot's tools that raise an issue (`raise_issue`, asks the owner first even when the group is Allowed) and list the ones raised (`list_issues`). Each is one studio route (`/api/autopilot/issues`); the add-on's `service.AutopilotIssues` keeps every issue in `user-data/autopilot/issues/` and sends it to the issue form only when `resources/configs/issues.json` (or the owner's copy) turns sending on and names a real form address. The shipped file has a placeholder address and sending off, so nothing leaves the studio yet.

## Classes

- `AutopilotIssueTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

`test/java/AutopilotWorkflowTests.java` calls the routes these tools call; `test/java/AutopilotTests.java` checks every group has its tools.
