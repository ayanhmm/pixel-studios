# Film editor: services

What is done for each route, behind the interfaces in `api`.

## Classes

- `ReelEditServiceImpl`: opening and saving a studio video's edit.
- `ReelExportServiceImpl`: exporting it as the Final video, switching back, and the saved versions.
- `FilmProjectServiceImpl`: the editor's own projects (not tied to a studio video).
- `FilmFileServiceImpl`: files brought in, and stills.

## Depends on

`api`, `reel`, `export`, `validation`, `dao`; the studio's `store`, `store.dao`, `videos`, `videos.api`, `catalog`, `config`, `http`, `util`.

## Used by

`FilmEditorAddOn` creates them; `web` calls them through `api`.

## Tests

`../../test/java/unit/FilmServicesTest`; and `../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
