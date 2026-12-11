# What can be done with projects

The interfaces the routes call for projects.

## Classes

- `ProjectService`: new, edit, delete, the left menu's layout, and a project's pictures.
- `ToProjectService`: moving a video's card to its project.
- `ProjectFiles`: where a project's record is on disk, for other features.
- `ProjectKeys`: names of the saved and sent fields only `projects` uses.

## Depends on

`http` (and Java's own classes). An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`app`, `bin.service`, `projects`, `projects.service`, `web`.

## Tests

No tests of its own (interfaces). Covered by `src/test/java/pixelstudios/web/projects/`.
