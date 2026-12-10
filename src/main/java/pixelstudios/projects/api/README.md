# What can be done with projects

The interfaces the routes call for projects.

## Classes

- `ProjectService`: new, edit, delete, the left menu's layout, and a project's pictures.
- `ToProjectService`: moving a video's card to its project.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`projects.service`, `web.ProjectRoutes`, `web.ToProjectRoutes` and `app.Main`.

## Tests

`src/test/java/pixelstudios/web/projects/`.
