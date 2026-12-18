# Voice studio: its files

Where the add-on's files are in user-data, and reading and writing them.

## Classes

- `StudioFiles`: the working folder: takes, previews, kept takes, and the file a plan's piece names.
- `VoicePresetDao`: `settings/voice-studio-voices.json`.
- `EqualiserDao`: `settings/voice-studio-eq.json` (the owner's own equalisers).

## Depends on

The studio's `config`, `store`, `store.dao`, `voices`, `util`.

## Used by

`service`, `render`, `synth`.

## Tests

`voice studio/test/java/unit/` (`VoiceStudioDaoTest`).
