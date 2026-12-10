# Film editor: api

What the layers offer each other: the service interfaces, the records they pass around, and the names and limits they share.

## Classes

- `ReelEditService`: opening, saving and forgetting a studio video's edit.
- `ReelExportService`: exporting it, and the saved versions.
- `FilmProjectService`: the editor's own projects.
- `FilmFileService`: files brought in, and stills.
- `FilmScene`: one scene's piece, ready to play.
- `PieceSource`: the file behind a piece on the timeline.
- `RenderJob`: what ffmpeg is given.
- `FilmProgress`: what it is doing now, and what is already exporting.
- `FilmLimits`: how many tracks, pieces and files an edit may have, and a track's choices.
- `FilmEditorKeys`: the JSON field names only the film editor uses.

## Depends on

The studio's `util` and `http` only.

## Used by

Every other package of the film editor.

## Tests

`../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
