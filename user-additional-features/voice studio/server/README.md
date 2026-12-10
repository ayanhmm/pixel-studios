# Voice studio: server

The server part of the Voice studio add-on. This package only plugs it into the studio; the work is in the folders beside it.

## Classes

- `VoiceStudioAddOn`: its routes, its start-up tidy, its uploads, and voice cards' effects.

## Depends on

`api`, `service`, `web`, and the studio's `addons` and `http`.

## Used by

The studio, which makes it from the class name in `addon.json`.

## Tests

`voice studio/test/` (through the running studio).
