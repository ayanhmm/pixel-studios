# Audio bridge: server

Finds a song's beats and keeps them per sound.

## Classes

- `AudioBridgeAddOn`: the add-on's entry: its routes, the list of sounds with beats for the page, and its backup folder.

## Depends on

`beats`, `service`, `dao`, `web`, `api`, and the studio's `addons`, `http`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

The `audio_bridge` group and `test/java/unit/AudioBridgeBeatsTest.java` (in the `unit` group).
