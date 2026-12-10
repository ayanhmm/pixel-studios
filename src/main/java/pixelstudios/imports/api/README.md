# What can be asked of importing

The interface the routes call.

## Classes

- `ImportService`: a video out as JSON, a document into a video, a new video, a new project.
- `ImportKeys`: names of the saved and sent fields only `imports` uses.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`imports`, `imports.service`, `web`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/imports/` and `src/test/java/pixelstudios/web/projects/` (`ProjectImportTests`).
