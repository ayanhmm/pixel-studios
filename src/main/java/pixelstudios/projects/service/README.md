# Doing things with projects

New and edit, delete, the left menu's layout, and a project's pictures.

## Classes

- `ProjectServiceImpl`: carries out each request of `ProjectService`.
- `ToProjectServiceImpl`: moves a video's card to its project.
- `ProjectSettings`: what a new project starts from, and how the settings sent are put into a project.

## Depends on

`projects`, `projects.api`, `projects.validation`, `videos`, `scenes`, `voices`, `catalog`, `store`, `config`.

## Used by

`app.Main` (which gives them to `web.ProjectRoutes` and `web.ToProjectRoutes`).

## Tests

`src/test/java/pixelstudios/web/projects/`.
