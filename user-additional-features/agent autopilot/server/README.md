# Agent autopilot: server

The server part of the add-on: the agents' guide, the script inbox agents hand scripts into, and Auto-pilot (chats with an AI model the owner connects). This package holds only the entry class; the work is in the folders below, each depending only on the ones under it:

`web` → `api` ← `service` → `validation`, `chat` → `tools` → `llm` → `dao` → `api`

## Classes

- `AgentAutopilotAddOn`: the entry class `addon.json` names: makes the services, hands each request to `web`, starts the chat worker.

## Depends on

`api`, `chat`, `service`, `web`; the studio's `addons`, `http`, `util`.

## Used by

The studio's add-on loader.

## Tests

`test/AutopilotTests.java` and the other groups there.
