# NASA Image and Video Library API: server

What the two NASA folders (pictures, videos) share. Small enough to stay one package.

## Classes

- `Nasa`: the search, reading a result, its credit line, and the addresses of its files (always on `nasaFiles`, whatever address an answer gives).
- `NasaRights`: whose an item is, as far as its own words say. NASA has no field for it: the description, the person credited and the title are read.
- `NasaSettings`: its addresses in `resources/configs/addresses.json`.

## Good to know

- NASA's rules (its media guidelines, read 2026-12-27): generally free of copyright, NASA is to be named as the source, some items are someone else's, its logos are protected, nothing may look approved by NASA. So nothing here says "public domain".
- A search answers at most 10,000 results; ids may have spaces and `#` in them.

## Depends on

`openapis.api`, and the studio's `config`, `http`, `util`.

## Used by

The `pictures` and `videos` folders inside it.

## Tests

The group `nasa` (`src/test/java/pixelstudios/web/catalog/NasaTests.java`, with `FakeNasa` standing in for NASA), and `open apis/test/OpenApiAloneChecks.java` (each folder can go on its own).
