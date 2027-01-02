# Voice studio: its files

Where the add-on's files are in user-data, and reading and writing them.

## Classes

- `StudioFiles`: the working folder: takes, previews, kept takes, and the file a plan's piece names.
- `VoicePresetDao`: `settings/voice-studio-voices.json`.
- `EqualiserDao`: `settings/voice-studio-eq.json` (the owner's own equalisers).
- `MoodCards` (2027-01-02): the music moods, from `resources/configs/catalog/music-moods/`, checked; a wrong one is left out and named in the log.

## Depends on

The studio's `config`, `store`, `store.dao`, `voices`, `util`.

## Used by

`service`, `render`, `synth`, `validation`.

## Tests

`voice studio/test/java/unit/` (`VoiceStudioDaoTest`).
