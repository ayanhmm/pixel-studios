# Wikimedia Commons API: server

What the two Commons folders (pictures, videos) share: the address, the search with its licences and filters, and reading a result. Small enough to stay one package.

## Classes

- `Commons`: search, licences, filters and reading a result.
- `CommonsSettings`: its addresses in `resources/configs/addresses.json`.

## Depends on

`openapis.api`, and the studio's `catalog`, `config`, `http`, `util`.

## Used by

The `pictures` and `videos` folders inside it.

## Tests

The open API groups of the running studio (`src/test/java/pixelstudios/web/`), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
