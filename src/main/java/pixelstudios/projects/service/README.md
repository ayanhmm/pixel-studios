# Doing things with projects

The work behind `projects.api`.

## Classes

- `ProjectServiceImpl`: new, edit, delete, layout and pictures.
- `ToProjectServiceImpl`: moves a video's card to its project.
- `ProjectSettings`: what a new project starts from, and how sent settings are put into a project.

## Depends on

`catalog`, `config`, `http`, `projects`, `projects.api`, `projects.validation`, `scenes`, `store`, `store.dao`, `util`, `videos`, `videos.api`, `voices`.

## Used by

`app`. `app.Main` gives them to `web.ProjectRoutes` and `web.ToProjectRoutes`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/projects/`.
