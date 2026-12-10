# Auto-pilot: asking a model

Calling the owner's AI providers, and choosing which model answers.

## Classes

- `ApLlm`: one call, in a neutral form, and sorting what went wrong.
- `ApLlmShapes`: that call in each provider's shape: OpenAI, Anthropic, Gemini.
- `ApRouter`: which model answers a job; switching, waiting, several keys.
- `ApRouterNotes`: what was learnt about each model: limits, rests, what it can't do.

## Depends on

`dao`, `api`; the studio's `util`.

## Used by

`tools`, `chat`, `service`.

## Tests

`test/AutopilotLimits.java`, `test/AutopilotRules.java` (with the stand-in provider `test/FakeLlm.java`).
