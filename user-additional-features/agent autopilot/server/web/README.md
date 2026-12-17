# Agent autopilot: routes

Matches a request's path and method and asks a service; takes the lock the work needs.

## Classes

- `AutopilotRoutes`: `/api/autopilot/…`, under `AutopilotData.LOCK` except when a provider is asked over the network.
- `AgentScriptRoutes`: `/api/agent-scripts…`, under `Store.LOCK`.

## Depends on

`api`, `dao` (its lock); the studio's `http`, `store` (its lock), `util`.

## Used by

`AgentAutopilotAddOn`.

## Tests

`test/AutopilotTests.java` and the other groups there, against a running studio.
