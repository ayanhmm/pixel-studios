# Voice studio: what it offers

The services' interfaces, and the data and fixed lists the other folders share.

## Classes

- `VoiceService`: takes, previews, saving, a voice card's effects, the tidy.
- `VoicePresetService`: the owner's own named voices.
- `MusicBedService`: music beds.
- `SoundRecipeService`: sound effects from recipes.
- `SfxrService`: sounds written as sfxr text.
- `VoiceLimits`: how big a voice may be.
- `Mood`: one mood of a music bed.
- `Moods`: the moods, keys, instruments and lengths.
- `Tune`: a tune as read from ABC notation.
- `RecipeFormat`: a recipe's fixed words and limits.
- `SfxrFormat`: sfxr's parameters and kinds of sound.
- `VoiceStudioKeys`: names of fields only the voice studio uses.

## Depends on

The studio's `util` and `http`.

## Used by

Every other folder of the add-on.

## Tests

Through the folders that use them.
