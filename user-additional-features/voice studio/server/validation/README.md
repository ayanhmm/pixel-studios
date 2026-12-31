# Voice studio: checks

Whether what was sent can be used, and the settings filled in where something was left out.

## Classes

- `Values`: a number in its range, a word from its list.
- `MusicSettingsValidator`: a music bed's settings.
- `BackingValidator`: (2026-12-30) a voice plan's backing music.
- `BeatSettingsValidator`: (2026-12-30) a music bed's beat and each part's volume.
- `RecipeValidator`: a sound-effect recipe.
- `SfxrValidator`: sfxr parameters, kind and seed.
- `SoundNameValidator`: the name a made sound is saved under.
- `VoicePresetValidator`: one of the owner's own voices.
- `EqualiserValidator`: an equaliser and its bands.

## Depends on

`api`, `abc`, and the studio's `util` and `voices`.

## Used by

`service`, `render`.

## Tests

`voice studio/test/java/unit/` (`VoiceStudioValidatorsTest`).
