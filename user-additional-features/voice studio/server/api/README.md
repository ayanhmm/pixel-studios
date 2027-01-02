# Voice studio: what it offers

The services' interfaces, and the data and fixed lists the other folders share.

## Classes

- `VoiceService`: takes, previews, saving, a voice card's effects, the tidy.
- `VoicePresetService`: the owner's own named voices.
- `MusicBedService`: music beds.
- `SoundRecipeService`: sound effects from recipes.
- `SfxrService`: sounds written as sfxr text.
- `EqualiserService`: the equaliser: ready-made and own equalisers, previews, saving an audio through one, a video's filters.
- `VoiceLimits`: how big a voice may be.
- `Mood`: one mood of a music bed.
- `BeatPatterns`: (2026-12-30) the beat's drum rows and the ready patterns.
- `Moods`: the keys, instruments and lengths a music bed may have (the moods themselves are cards: `dao/MoodCards`).
- `Tune`: a tune as read from ABC notation.
- `RecipeFormat`: a recipe's fixed words and limits.
- `SfxrFormat`: sfxr's parameters and kinds of sound.
- `Equalisers`: the equaliser's kinds of band and its limits (2027-01-02: the ready-made ones are cards, `resources/configs/catalog/equalisers/`).
- `VoiceStudioKeys`: names of fields only the voice studio uses.

## Depends on

The studio's `util` and `http`.

## Used by

Every other folder of the add-on.

## Tests

Through the folders that use them.
