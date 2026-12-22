# Auto-pilot: debugging chats and workflow runs: tools

Auto-pilot's read-only tools that look into one of its own chats (`investigate_chat`) or workflow runs (`investigate_run`) and say where it got stuck, lagged or failed, plus `list_chats` to find a chat by words. Each is one studio route (`/api/autopilot/debug/chat?chat=…`, `/api/autopilot/debug/run?run=…`, `/api/autopilot/chats?q=…`); the digests are made by the add-on's `chat.AutopilotDebug`.

The starter workflow *Debug a chat or workflow run* uses these tools.

## Classes

- `AutopilotDebugTools`: its tools are all studio routes (`AutopilotTools.RoutePart`).

## Depends on

The add-on's `tools` package.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

`test/java/AutopilotWorkflowTests.java` calls the routes these tools call; `test/java/AutopilotTests.java` checks every group has its tools.
