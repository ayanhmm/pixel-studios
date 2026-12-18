# Film editor: export

Turns an edit list into one ffmpeg command and runs it.

## Classes

- `FilmExportJob`: what an export has to render: each piece's file, and the whole command; a video's post production also puts the video's own equaliser on the final sound, before the levelling (2026-12-18, through the studio's `AudioMix.equaliserFilters`, so it needs no other add-on).
- `FilmPlacement`: where a placed piece sits on the frame, its shape, and each track's sound.
- `FilmRender`: runs ffmpeg and reports its progress.

## Depends on

`api`, `validation` (a brought-in file's entry), `dao`; the studio's `videos`, `store`, `config`, `util`.

## Used by

`service`; `reel` (a piece's speed).

## Tests

`../../test/`: the groups `film_editor`, `film_editor_review`, `film_editor_tracks`, `film_freeze_frame`, `film_square_corners`, `film_remade_scene`, `film_stills`.
