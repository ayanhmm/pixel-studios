# Importing and exporting, as asked

What each request about a JSON document does.

## Classes

- `ImportServiceImpl`: carries out each request of `ImportService`.

## Depends on

`imports`, `imports.api`, `imports.validation`, `projects.validation`, `videos`, `store`, `http`, `util`.

## Used by

`app.Main` (which gives it to `web.ImportRoutes`).

## Tests

`src/test/java/pixelstudios/web/`: the groups that import and export.
