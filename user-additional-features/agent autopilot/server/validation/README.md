# Agent autopilot: checks

Checks of what a request or a script file says, before anything is written.

## Classes

- `SettingsValidator`: a settings request.
- `ProviderValidator`: a provider, its models, a key, what a Test needs.
- `ChatValidator`: a chat's name.
- `ScriptCleaner`: what of a script is kept.

## Depends on

`api`, `dao`; the studio's `catalog`, `scenes`, `store`, `templates`, `util`.

## Used by

`service`.

## Tests

`test/java/unit/AutopilotValidatorsTest.java`.
