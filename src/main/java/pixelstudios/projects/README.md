# Projects

Things about projects: the folders they are sorted into, and moving a video's card up to its project.

## Classes

- `ProjectFilesImpl`: where a project's record is, for other features (`api.ProjectFiles`).
- `ProjectFolders`: the folders projects are sorted into.
- `ToProject`: what moving a video's card to its project takes.

## Depends on

`catalog`, `config`, `projects.api`, `store`, `store.dao`, `templates`, `util`, `videos.api`.

## Used by

`app`, `projects.service`, `projects.validation`, `web`.

## Tests

Unit tests: `src/test/java/pixelstudios/projects/validation/`. API tests: `src/test/java/pixelstudios/web/projects/`.

Sub-packages: `api` (what can be done), `service` (doing it), `validation` (what a project may hold).
