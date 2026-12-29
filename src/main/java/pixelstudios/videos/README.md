# A video, its clips, and building it

Everything about a video: its clips, thumbnail and captions, and joining the clips into the finished file with `ffmpeg`.

## Classes

- Clips: `ClipExport`, `ClipCopies`, `ClipViewsImpl` (a scene as the page is told about it, for `voices.api.ClipViews`).
- `VideoFilesImpl`: where videos' files are, for other features (`api.VideoFiles`, and the Catalog's `catalog.api.VideoFolders`).
- `VideoWarnings`: a video's warnings that need no drawing (scenes left out, missing pictures, voices, files, no cover), for `GET /api/reels/<id>/warnings`.
- `VariantMovementWarnings`: the scenes that use a movement the shown variant has no part for (2026-12-29), part of `VideoWarnings`.
- `Model`: rules about phases and what will be sent.
- `Extras`: thumbnails, and the caption and hashtag library.
- `SceneRenderer`: makes a scene on this Mac.
- Building: `Builds` (the queue), `Builder` (works through it in the background), `BuildPlan`, `Progress` (the progress bar).
- `FinishedChecks`, `FinishedMeasure`: checks of the compiled video that need no model (loudness, voice over music, dead air, black or still picture), kept beside it; pictures of it at given moments (2026-12-14).
- `SceneMusic`: the music of its scenes' Audio cards, mixed in where the video has no music of its own (2026-12-28).
- `Media`, `VideoBuild`, `AudioMix`, `Captions`: the `ffmpeg` work (taking in clips, joining them, mixing sound, adding captions).

## Depends on

`addons`, `ai`, `catalog`, `catalog.api`, `config`, `connections`, `http`, `lipsync`, `scenes`, `store`, `store.dao`, `templates`, `util`, `videos.api`, `voices`, `voices.api`.

## Used by

`app`, `bin.service`, `imports`, `imports.service`, `projects.service`, `projects.validation`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.autopilot`, `addons.filmeditor`, `addons.publishing`, `addons.watermarks`.

## Tests

Unit tests: `src/test/java/pixelstudios/videos/validation/`. API tests: `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/`.

Sub-packages: `api` (interfaces and request records), `validation` (checks), `service` (what the routes ask for).
