# What can be asked of importing and exporting

The interface the routes call.

## Classes

- `ImportService`: a video out as JSON, a document into a video, a new video, a new project.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`imports.service`, `web.ImportRoutes` and `app.Main`.

## Tests

`src/test/java/pixelstudios/web/`: the groups that import and export.
