# Checks of what is sent to be imported

Whether what was sent really is a document. It gives back the document, or the reply that says what is wrong.

## Classes

- `ImportDocumentValidator`: a video's or project's document, as an object or as pasted text.

## Depends on

`http`, `imports`, `util`.

## Used by

`imports.service`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/imports/` and `src/test/java/pixelstudios/web/projects/` (`ProjectImportTests`).
