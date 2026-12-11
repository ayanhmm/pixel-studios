# Film editor: files

Where the film editor's files are (`user-data/film-editor/` for projects and brought-in files, a video's own folder for its edit), and reading and writing the edit lists.

## Classes

- `FilmDao`: the paths, and reading and writing an edit list.

## Depends on

The studio's `store`, `store.dao`, `videos.api`, `config`.

## Used by

`FilmEditorAddOn`, `service`, `reel`, `export`, `validation`.

## Tests

`../../test/java/unit/FilmDaoTest`.
