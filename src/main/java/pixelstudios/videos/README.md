# A video, its clips, and building it

Everything about a video: its clips, thumbnail and captions, and joining the clips into the finished file with `ffmpeg`.

## Classes

- Clips: `ClipExport`, `ClipCopies`, `ClipViewsImpl` (a scene as the page is told about it).
- `VideoFilesImpl`: where videos' files are, for other features (`api.VideoFiles`).
- `Model`: rules about phases and what will be sent.
- `Extras`: thumbnails, and the caption and hashtag library.
- `SceneRenderer`: makes a scene on this Mac.
- Building: `Builds` (the queue), `Builder` (works through it in the background), `BuildPlan`, `Progress` (the progress bar).
- `Media`, `VideoBuild`, `AudioMix`, `Captions`: the `ffmpeg` work (taking in clips, joining them, mixing sound, adding captions).

## Depends on

`addons`, `ai`, `catalog`, `config`, `connections`, `http`, `lipsync`, `scenes`, `store`, `store.dao`, `util`, `videos.api`, `voices`.

## Used by

`app`, `bin.service`, `imports`, `imports.service`, `projects.service`, `projects.validation`, `store.backup`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.autopilot`, `addons.filmeditor`, `addons.publishing`, `addons.watermarks`.

## Tests

Unit tests: `src/test/java/pixelstudios/videos/validation/`. API tests: `src/test/java/pixelstudios/web/videos/` and `src/test/java/pixelstudios/web/builds/`.

Sub-packages: `api` (interfaces and request records), `validation` (checks), `service` (what the routes ask for).
