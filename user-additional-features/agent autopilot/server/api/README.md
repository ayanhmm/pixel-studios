# Agent autopilot: what it offers

The interfaces the routes call, and the names and fixed lists every layer shares.

## Classes

- `AutopilotService`: the page as a whole: state, settings, usage, page jobs.
- `ProviderService`: the owner's AI providers and their keys.
- `ChatService`: the chats.
- `ScriptInboxService`: the script inbox.
- `AgentGuideService`: the guide for AI agents.
- `ToolGroup`: a permission group of tools (its id and whether it is allowed, asks first or is never allowed), and the list of all of them. (2027-01-02) Its name and what it does are words, in `resources/configs/autopilot/words.json`.
- `AutopilotKeys`: the names of the add-on's fields in saved JSON, requests and replies.
- `StopSignal`: whether the owner pressed Stop on the chat the current thread works for, and a sleep that ends early on Stop.
- `ChatPause`: thrown to pause a chat until the owner answers; a tool's own error handling lets it through.
- `WorkflowService`: (2026-12-19) what the Workflows page and Auto-pilot's workflow tools call: workflows, their alerts, runs, a run's combined chat, Stop and the owner's OK (`NotFound` for a missing one).

## Depends on

The studio's `http` only.

## Used by

Every other package of the add-on.

## Tests

Through the packages that use them.
