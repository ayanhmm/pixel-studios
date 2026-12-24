# Importing and exporting

Turns one JSON document into a video or a whole project, and writes a video out as JSON. The video format is described in `static/video-format.json`, the project format in `static/project-format.json`.

## Classes

- `Import`: the way in for importing a video.
- `ImportRun`: one import's state and steps.
- `ImportVideoSteps`, `ImportSceneSteps`, `ImportSceneRefSteps`, `ImportSoundSteps`, `ImportPictureSteps`, `ImportFileSteps`: the steps (video settings, scenes, what scenes refer to, sounds, pictures, files). A sound may be named by `track`, `id` or `audio`; a nearly right name takes the closest sound and says so.
- `ImportIssues`: the problems found, the fixes offered and the one chosen.
- `ImportRefs`: turns names in a document into ids, and back.
- `ImportExport`: writes a video out as one document.
- `ProjectImport`, `ProjectImportSettings`: a whole new project, and its settings.

## Depends on

`addons`, `ai`, `catalog`, `config`, `http`, `imports.api`, `instructions`, `projects.validation`, `scenes`, `scenes.validation`, `store`, `templates`, `util`, `videos`, `videos.validation`, `voices`.

## Used by

`imports.service`, `imports.validation`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/imports/` and `src/test/java/pixelstudios/web/projects/` (`ProjectImportTests`).

Sub-packages: `api` (what the routes ask for), `service` (carrying it out), `validation` (checks of what is sent).
