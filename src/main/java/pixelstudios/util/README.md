# Small helpers

Small tools used everywhere. This package uses nothing else in the studio.

## Classes

- `U`: maps, text, ids, times, files, running programs.
- `Json`: reads and writes JSON (Java has none built in).
- `Net`: requests to outside sites.
- `Keys`: field names in saved JSON, requests and replies that several parts use. Changing a value changes the saved format.
- `FileTypes`: what kind of file a path is.
- `Fonts`: the Mac fonts the studio draws text in.
- `Probe`: asks `ffprobe` about a media file.
- `ImageTool`: a picture's size, and saving it again as JPEG or PNG, shrunk. macOS's `sips` on the Mac; Java's ImageIO (with `ffmpeg` for WebP and HEIC) where `sips` is missing.
- `Ranges`: whether a number is in its range.

## Depends on

No other package of the studio.

## Used by

`addons`, `ai`, `ai.service`, `ai.validation`, `app`, `bin.service`, `catalog`, `catalog.api`, `catalog.service`, `catalog.validation`, `config`, `connections`, `connections.api`, `connections.service`, `connections.validation`, `http`, `imports`, `imports.service`, `imports.validation`, `instructions`, `instructions.service`, `projects`, `projects.service`, `projects.validation`, `scenes`, `scenes.validation`, `store`, `store.backup`, `templates`, `templates.service`, `templates.validation`, `videos`, `videos.api`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`ImageToolTest` (in `src/test/java/pixelstudios/util/`, run with `src/test/run.sh unit`) checks `ImageTool`'s ImageIO way. The rest is exercised by all the other tests.
