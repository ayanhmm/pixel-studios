# Film editor: a studio video as a timeline

Lays a video's scenes, voices, sound effects and music out as pieces on tracks, and keeps a saved edit in step with the video.

## Classes

- `FilmReelDocument`: makes each scene's piece ready and lays them out as Compile joins them (a video with auto-ducking on, while the voice studio add-on applies it, gets its Music track ducked under the other sound with the film editor's own ducking, 2026-12-18).
- `FilmReelVoices`: the voices of a video as pieces on the editor's tracks.
- `FilmReelFollow`: a saved edit against the video as it is now, and the Catalog things an edit uses.
- `FilmTracks`: making a track, and never two pieces at once on one.

## Depends on

`api`, `export` (a piece's speed), `dao`; the studio's `videos`, `catalog`, `store`, `config`, `addons`, `util`.

## Used by

`service`.

## Tests

`../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
