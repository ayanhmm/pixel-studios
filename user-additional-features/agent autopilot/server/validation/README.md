# Agent autopilot: checks

Checks of what a request or a script file says, before anything is written.

## Classes

- `SettingsValidator`: a settings request.
- `ProviderValidator`: a provider, its models, a key, what a Test needs.
- `ChatValidator`: a chat's name.
- `ScriptCleaner`: what of a script is kept.
- `WorkflowValidator`: (2026-12-19) a workflow's fields as they're saved (ids, kinds, types, limits); half-finished work is kept, and its alerts say what to fix.
- `WorkflowGraph`: (2026-12-19) a workflow's nodes and links: what comes before what, loops, which steps can start.
- `WorkflowAlerts`: (2026-12-19) what's wrong with a workflow, each alert `must` (stops a run) or `should`, with its node.
- `WorkflowOutputs`: (2026-12-19) a step's output (and a run's inputs) checked against its fields.

## Depends on

`api`, `dao`; the studio's `catalog`, `scenes`, `store`, `templates`, `util`.

## Used by

`service`.

## Tests

`test/java/unit/AutopilotValidatorsTest.java`.
