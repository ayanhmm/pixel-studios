# Openverse API: server

What the two Openverse folders (pictures, sounds) share: the address, licences and their warnings, the filters, and "more like this". Small enough to stay one package.

## Classes

- `Openverse`: licences, shared filters, asking Openverse.
- `OpenverseSettings`: its addresses in `resources/configs/addresses.json`.

## Depends on

`openapis.api`, and the studio's `config`, `http`, `util`.

## Used by

The `pictures` and `sounds` folders inside it.

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
