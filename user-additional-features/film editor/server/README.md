# Film editor: server

The server part of the Film editor add-on. `FilmEditorAddOn` plugs it into the studio and connects the parts; each sub-folder is one layer:

- `web/`: the routes.
- `api/`: the interfaces and records the layers share.
- `service/`: what each route does.
- `reel/`: a studio video as a timeline.
- `export/`: what to render with ffmpeg.
- `validation/`: checks of an edit.
- `dao/`: where its files are, read and written.

No two of these use each other both ways.

## Classes

- `FilmEditorAddOn`: the add-on's entry (named in `addon.json`): routes, uploads, served files, and a video's files for Recently deleted.

## Depends on

`web`, `service`, `dao`; the studio's `addons`, `http`, `util`.

## Used by

The studio's add-on loader.

## Tests

`../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
