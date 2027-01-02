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
- `ReadyEqualisers` (2027-01-02): the ready-made equalisers, from `resources/configs/catalog/equalisers/`, each checked as a person's own is; a wrong one is left out and named in the log.
- `ReadySounds` (2027-01-02): the ready sound recipes, from `resources/configs/catalog/sound-starters/`, each recipe checked as a person's own is; a wrong one is left out and named in the log.

## Depends on

`api`, `abc`, `dao` (the mood cards), and the studio's `config`, `util` and `voices`.

## Used by

`service`, `render`.

## Tests

`voice studio/test/java/unit/` (`VoiceStudioValidatorsTest`).
