# Unit tests: small helpers

Checks the small helpers in `pixelstudios.util` that can go wrong on their own.

## Classes

- `ImageToolTest`: reading, shrinking and saving pictures with Java's ImageIO (the way used where macOS's sips is missing).
- `JsonStreamTest`: `Json.writeTo` (an answer sent a piece at a time) says exactly what `Json.write` says, for every shape, and a 6 MB one too.
- `NetTest`: which addresses a downloaded file may come from (`Net.fileAddress`): https only, nothing on this Mac or a private network except the API's own server.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/util/`.
