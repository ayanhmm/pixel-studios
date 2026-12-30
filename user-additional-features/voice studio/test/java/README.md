# Tests: voice studio

The add-on's tests through the running studio. Its unit tests are in `unit/`.

## Classes

- `AbcTunesTests`: group `abc_tunes`.
- `BackingMusicTests`: group `backing_music` (2026-12-30): a take saved with its backing music stays on the beat.
- `EqualiserTests`: group `equaliser`.
- `MusicBedsTests`: group `music_beds`.
- `OwnStudioVoicesTests`: group `voice_studio_own_voices`.
- `SfxrTextTests`: group `sfxr_text`.
- `SoundRecipesTests`: group `sound_recipes`.
- `VoiceStudioTests`: group `voice_studio`.
- `VoiceTuneChecks`: part of `voice_studio`: autotune, the key found from a take, a voice edited from a Catalog audio.
- `VoiceStudioGroups`: registers this folder's groups.

## Depends on

The studio's test helpers (`testsupport.helpers`, `pixelstudios.web.addons`).

## Used by

The test runner.

## Tests

These are the tests.
