# Voice studio: what is done

The work behind the routes, behind the interfaces in `api`.

## Classes

- `VoiceServiceImpl`: a new take, a preview, a voice card's effects, the start-up tidy.
- `VoiceSaving`: a voice kept in Catalog → Audios or as a scene's voice.
- `VoiceTakeKeeper`: the takes of a saved voice, copied so it can be opened again.
- `VoicePresetServiceImpl`: the owner's own voices.
- `MusicBedServiceImpl`: music beds.
- `SoundRecipeServiceImpl`: sound effects from recipes.
- `SfxrServiceImpl`: sounds from sfxr text.
- `EqualiserServiceImpl`: the equaliser.
- `EqualiserAdvice`: the equaliser that brings some voices closest to clear speech.
- `MadeSounds`: keeping a made sound in Catalog → Audios.

## Depends on

`api`, `abc`, `dao`, `render`, `synth`, `validation`, and the studio's `catalog`, `scenes`, `store`, `voices`, `http`, `util`.

## Used by

`VoiceStudioAddOn` (the routes use them through `api`).

## Tests

`voice studio/test/java/unit/` (`VoiceStudioServicesTest`) and `voice studio/test/` (through the running studio).
