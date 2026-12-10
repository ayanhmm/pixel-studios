# Importing and exporting, as asked

What each request about a JSON document does.

## Classes

- `ImportServiceImpl`: carries out `ImportService`.

## Depends on

`http`, `imports`, `imports.api`, `imports.validation`, `projects.validation`, `store`, `util`, `videos`.

## Used by

`app`. `app.Main` gives it to `web.ImportRoutes`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/imports/` and `src/test/java/pixelstudios/web/projects/` (`ProjectImportTests`).
