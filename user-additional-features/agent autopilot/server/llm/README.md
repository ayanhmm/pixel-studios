# Auto-pilot: asking a model

Calling the owner's AI providers, and choosing which model answers.

## Classes

- `AutopilotLlm`: one call, in a neutral form, and sorting what went wrong.
- `AutopilotLlmShapes`: that call in each provider's shape: OpenAI, Anthropic, Gemini.
- `AutopilotRouter`: which model answers a job; switching, waiting, several keys.
- `AutopilotMemory`: model memory (2026-12-16): a chat's records (a saved copy per model and job, with its end time and a fingerprint), the model it last used, the model it stays on after a fallback (with the cooldown), the shortened history for a model that takes over; `resources/configs/memory.json`.
- `AutopilotRemembered`: one call with the provider's memory (explicit mode): make or reuse the saved copy, and send the full request when it is missing, out of date or dead.
- `AutopilotGeminiCache`: Gemini's `cachedContents` (create, and what a dead copy's error looks like).
- `AutopilotRouterNotes`: what was learnt about each model: limits, rests, what it can't do.

## Depends on

`dao`, `api`; the studio's `util`.

## Used by

`tools`, `chat`, `service`.

## Tests

`test/AutopilotLimits.java`, `test/AutopilotRules.java`, `test/AutopilotMemoryTests.java`, `test/unit/AutopilotMemoryUnitTest.java` (with the stand-in provider `test/FakeLlm.java`).
