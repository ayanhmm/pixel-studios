# Auto-pilot: raising issues

Auto-pilot's tools that raise an issue (`raise_issue`, asks the owner first even when the group is Allowed) and list the ones raised (`list_issues`). Each is one studio route (`/api/autopilot/issues`); the add-on's `service.AutopilotIssues` keeps every issue in `user-data/autopilot/issues/` and sends it to the issue form only when `resources/configs/issues.json` (or the owner's copy) turns sending on and names a real form address. The shipped file has a placeholder address and sending off, so nothing leaves the studio yet.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

- `addon.json`: what the studio shows for it.
- `server/`: its tools.
