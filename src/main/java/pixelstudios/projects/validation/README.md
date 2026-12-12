# Checks of project and video fields

Whether the fields sent for a project or video can be kept.

## Classes

- `ProjectValidator`: a project's fields and texts, and its extra crop versions. (Video titles and scripts are checked in `videos.validation`.)
- `ProjectBodyValidator`: every check of a New project or Edit project request, in order.
- `ProjectLayoutValidator`: the left menu's folder names and the projects in them.
- `ToProjectValidator`: whether a request to move a video's card to its project makes sense.

## Depends on

`addons`, `ai`, `catalog`, `config`, `projects`, `scenes`, `scenes.validation`, `store`, `util`, `videos`, `voices`.

## Used by

`imports`, `projects.service`.

## Tests

Unit tests: `src/test/java/pixelstudios/projects/validation/`. API tests: `src/test/java/pixelstudios/web/projects/`.
