# Doing things with projects

New and edit, delete, the left menu's layout, and a project's pictures.

## Classes

- `ProjectServiceImpl`: carries out each request of `ProjectService`.
- `ProjectSettings`: what a new project starts from, and how the settings sent are put into a project.

## Depends on

`projects`, `projects.api`, `projects.validation`, `videos`, `scenes`, `voices`, `catalog`, `store`, `config`.

## Used by

`app.Main` (which gives it to `web.ProjectRoutes`).

## Tests

`src/test/java/pixelstudios/web/projects/`.
