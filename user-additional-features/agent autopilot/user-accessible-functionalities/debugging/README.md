# Auto-pilot: debugging chats and workflow runs

Auto-pilot's read-only tools that look into one of its own chats (`investigate_chat`) or workflow runs (`investigate_run`) and say where it got stuck, lagged or failed, plus `list_chats` to find a chat by words. Each is one studio route (`/api/autopilot/debug/chat?chat=…`, `/api/autopilot/debug/run?run=…`, `/api/autopilot/chats?q=…`); the digests are made by the add-on's `chat.AutopilotDebug`.

The starter workflow *Debug a chat or workflow run* uses these tools.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

- `addon.json`: what the studio shows for it.
- `server/`: its tools.
