# Film editor: validation

Checks an edit the page sends, and keeps only what belongs in the saved edit list.

## Classes

- `FilmDocumentCheck`: why an edit list can't be kept, and the cleaned copy that is saved.
- `FilmPlaceCheck`: a piece's place on the frame, its crop and its shape.

## Depends on

`api`, `dao`; the studio's `store`, `util`.

## Used by

`service`, `export`.

## Tests

`../../test/java/unit/FilmValidationTest`; and `../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
