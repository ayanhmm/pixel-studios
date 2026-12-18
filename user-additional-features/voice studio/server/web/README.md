# Voice studio: routes

Matches each request under `voice-studio`, calls a service, and turns what goes wrong into a status and a message.

## Classes

- `VoiceStudioRoutes`: takes, previews, saving and the owner's own voices; hands the rest on.
- `MusicBedRoutes`: `voice-studio/music/…`.
- `SoundRecipeRoutes`: `voice-studio/sfx/…`.
- `SfxrRoutes`: `voice-studio/sfxr/…`.
- `EqualiserRoutes`: `voice-studio/eq/…`.

## Depends on

`api`, and the studio's `http`.

## Used by

`VoiceStudioAddOn`.

## Tests

`voice studio/test/` (through the running studio).
