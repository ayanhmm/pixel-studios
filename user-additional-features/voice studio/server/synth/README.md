# Voice studio: made sounds

Music beds and sound effects made sample by sample in Java, written as WAV files.

## Classes

- `BedSynth`: a music bed from its settings.
- `BedInstruments`: the beds' instruments.
- `BedTunes`: an ABC tune played into a bed.
- `Reverb`: the small reverb.
- `RecipeSynth`: a sound effect from its recipe.
- `SoundStarters`: the ready recipes.
- `SfxrSynth`: the retro sound synthesiser.
- `SfxrPresets`: a random sfxr sound of one kind.

## Depends on

`api`, `abc`, `dao`, and the studio's `util`.

## Used by

`service`.

## Tests

`voice studio/test/` (through the running studio).
