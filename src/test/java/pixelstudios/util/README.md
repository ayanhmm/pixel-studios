# Unit tests: small helpers

Checks the small helpers in `pixelstudios.util` that can go wrong on their own.

## Classes

- `ComputerTest`: what differs between a Mac and Windows: words, opening things, finding programs, private files.
- `ImageToolTest`: reading, shrinking and saving pictures with Java's ImageIO (the way used where macOS's sips is missing).
- `JsonStreamTest`: `Json.writeTo` (an answer sent a piece at a time) says exactly what `Json.write` says, for every shape, and a 6 MB one too.
- `LazyTest`: `Lazy` values and `Lazy.proxy` services are made once, at the first call; a maker that fails is tried again; a service's own error reaches the caller unchanged.
- `LogTest`: the built-in logger. The terminal shows the message alone, as before; `user-data/logs/studio.0.log` adds the time and level; the level words; a folder that can't be written leaves the terminal working.
- `NetTest`: which addresses a downloaded file may come from (`Net.fileAddress`): https only, nothing on this Mac or a private network except the API's own server.
- `MacTurnTest`: the one turn on this Mac (2026-12-29): a queue's step lets voices, scenes and builds, and background removal go first; a build waits for a queue's running step; work that isn't a queue's never waits for one.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.unit`.

## Tests

These are unit tests. Run them with `src/test/run.sh unit`; `testsupport.unit.UnitGroups` calls them. The code they test is in `src/main/java/pixelstudios/util/`.
