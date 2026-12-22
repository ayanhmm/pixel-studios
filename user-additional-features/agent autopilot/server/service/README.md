# Agent autopilot: services

What is done for each route, behind the interfaces in `api`.

## Classes

- `AutopilotServiceImpl`: the state the page shows, the providers offered (`providers.json`), saving settings, usage, page jobs.
- `ProviderServiceImpl`: saving and removing providers and keys, fetching a provider's model list, Test.
- `AutopilotIssues`: (2026-12-21) raising an issue: kept in `issues/`, sent to the form that `resources/configs/issues.json` names only when it turns sending on (a placeholder address is never sent to).
- `ChatServiceImpl`: what the page asks of a chat.
- `ScriptInboxServiceImpl`: reading, handing in, changing, discarding scripts, and making a video from one.
- `AgentGuideServiceImpl`: the `agents/` files joined into one guide.
- `WorkflowServiceImpl`: (2026-12-19) `WorkflowService`: cleans and saves workflows, works out their alerts, starts and reads runs.

## Depends on

`api`, `validation`, `chat`, `tools`, `llm`, `dao`; the studio's `addons`, `connections`, `http`, `store`, `util`, `videos`.

## Used by

`AgentAutopilotAddOn` (hands them to `web`).

## Tests

`test/java/unit/AutopilotServicesTest.java`; `test/AutopilotTests.java` and the other groups there, against a running studio.
