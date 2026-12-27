# Tests: agent autopilot

The tests of this add-on. Most run against a test studio, with `FakeLlm` standing in for the AI providers; `unit/` calls the classes directly.

## Classes

- `AutopilotGroups`: registers this folder's groups.
- `AutopilotTests`: group `autopilot`.
- `AutopilotMissingGroupTests`: group `autopilot_missing_group`.
- `AutopilotReviewTests`: group `autopilot_review`: review_video on a compiled video, its cap per message, and the build note that asks for it.
- `AutopilotChats`: talking to Auto-pilot's chats, and writing what the stand-in model answers.
- `FakeLlm`: a stand-in AI provider answering in the OpenAI, Anthropic and Gemini shapes.
- `AutopilotMaking`: part of `autopilot`: writing a video.
- `AutopilotRouteToolsTests`: part of `autopilot`: the route tools (a drawing, a template, a movement, a watermark, an idea, the recent features' tools).
- `AutopilotBuild`: part of `autopilot`: the drafted video made and built, a delete denied, then everything reverted.
- `AutopilotWarningsTests`: part of `autopilot`: a cover without a size refused with the shape, the shape works, the warnings after create_video and change_scene.
- `AutopilotLimits`: part of `autopilot`: approval cards, money caps, rate limits, pinned chats, removing a provider.
- `AutopilotRules`: part of `autopilot`: caps, rules, saved prompts, drafts written again, reviews.
- `AutopilotCatalog`: part of `autopilot`: 3D props, accuracy scores, covers, picture details, fixing casts.
- `AutopilotNotes`: part of `autopilot`: reading the usage notes of connections, and a provider's own.
- `AutopilotFixes`: part of `autopilot`: tags, a new picture named like one in the Catalog, variants following a change, a video's warnings, the check before done, Stop and Pause.
- `AutopilotMemoryTests`: part of `autopilot`: model memory (2026-12-16): the steady start of every request, the provider's memory mode, a saved copy made, reused, expired, dead or refused, memory per model, staying on a fallback model, the shortened history and the switch note.
- `AutopilotEfficiency`: part of `autopilot` (2026-12-17): guides reach the writing model (the always-give setting and guides the chat read), a found picture becomes a card in one call and an empty card is refused, build_status hints, check_built_video before a compile, the step-by-step guide and its route, start_video, undoing one message's work (↶ Undo and undo_turn).
- `AutopilotMeaning`: part of `autopilot`: search_catalog by meaning when the semantic search add-on has an embedder (skipped without it).
- `AutopilotWorkflowTests`: group `autopilot_workflows` (2026-12-19): Workflows off by default, the starter and its copy, alerts, a run with a send-back, a refused output and a tool outside the step's groups, the owner's OK, the combined chat and history, a gate, Stop, delete.
- `AutopilotMcpTests`: group `autopilot_mcp` (2026-12-24): the MCP server off by default, turned on, real MCP calls (initialize, tools/list, a read tool, save_draft, a tool not offered, a batch, ending a session), refused Host, Origin and other requests, Ask me and Never tools left out, pausing, fewer groups, the stdio bridge, the call log without arguments, turned off.
- `AutopilotFreshReaderChecks`: part of `autopilot_workflows` (2026-12-27): a reader's chat holds no brief and no line it hasn't reached, a guess is asked before each line, its reading goes back to the writer, the second reader knows of no first; both story starters.
- `AutopilotDebugChecks`: part of `autopilot_workflows` (2026-12-21): a run's and a step chat's digests (by id and by name), a failed run's verdict, 404 and 400, every starter without alerts, raising an issue (kept, not sent while the form is the placeholder).

## Depends on

The studio's test helpers (`testsupport`).

## Used by

The test runner (`testsupport.runner.Registry` calls `AutopilotGroups`).

## Tests

These are the tests.
