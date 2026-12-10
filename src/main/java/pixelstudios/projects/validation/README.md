# Checks of project and video fields

Whether the fields sent for a project or video can be kept.

## Classes

- `ProjectValidator`: names and texts, video titles and scripts, extra crop versions.
- `ProjectBodyValidator`: every check of a New project / Edit project body, in order.
- `ProjectLayoutValidator`: the left menu's folder names and the projects listed in them.
- `ToProjectValidator`: whether a request to move a video's card to its project makes sense.

## Depends on

`projects`, `videos`, `addons` (each platform adds fields), `scenes`, `voices`, `catalog`, `ai`, `store`, `config`.

## Used by

`projects.service`, `web` and `imports`.

## Tests

`src/test/java/pixelstudios/web/projects/`.
