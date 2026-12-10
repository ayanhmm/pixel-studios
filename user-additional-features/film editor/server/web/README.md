# Film editor: routes

Reads the address of a request under `/api/film-editor/` and passes it to a service. Its class comment describes the edit list and every route.

## Classes

- `FilmRoutes`: the routes.

## Depends on

`filmeditor.api`; the studio's `http`, `util`.

## Used by

`FilmEditorAddOn`.

## Tests

`../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
