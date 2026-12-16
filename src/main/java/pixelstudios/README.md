# The studio's server

All the server code of Pixel Studios: one package per use, and the folder name matches the package name. `app.Main` starts it.

## Classes

No classes sit directly in this folder. The packages are:

| Package | What is in it |
|---|---|
| `app` | Starting the studio. |
| `web` | Requests in, answers out: the routes. |
| `http` | A request and its answer. |
| `store` | The files on disk. |
| `projects` | Projects. |
| `videos` | A video, its clips, and building it. |
| `scenes` | A scene and what is drawn in it. |
| `templates` | Scene templates. |
| `voices` | A scene's voice. |
| `bin` | Recently deleted: bringing things back. |
| `catalog` | The Catalog: what videos are made from. |
| `search` | One search over everything in the studio (2026-12-16). |
| `imports` | Importing a video or a project from JSON, and exporting. |
| `ai` | Asking models, and what is made with their help. |
| `connections` | Sites outside the studio. |
| `addons` | How add-ons plug in. |
| `instructions` | What an AI is told. |
| `config` | Paths and settings. |
| `util` | Small helpers used everywhere. |

## Depends on

No outside libraries: only Java 21. The program also runs `ffmpeg` and `ffprobe`.

## Used by

The add-ons in `user-additional-features/`, and the tests.

## Tests

API tests are in `src/test/java/pixelstudios/web/<area>/`; unit tests are in `src/test/java/pixelstudios/<package>/`; each add-on's tests are in `user-additional-features/<name>/test/`.

## How the layers fit

Folders are by feature, not by layer: each feature (`projects`, `videos`, `catalog`…) keeps its own `api/`, `service/` and, where it checks input, `validation/`. Shared by all of them: `web`, `http`, `store` and `store/dao`, `util`, `config`.

A request travels downwards:

`web` (routes) → `<feature>.api` (interfaces and records) → `<feature>.service` (does the work) → `store.dao` (knows where files are) → `store` (reads and writes them).

`util`, `config` and `http` are at the bottom. Not every package has all the layers, and routes and services also call the feature package's own classes directly.

## Rules

- Only what another package uses is `public`.
- Dependencies run one way: no two packages use each other. `util`, `config` and `http` use nothing above them. The `layout_guard` test checks this.
- Where a package needs something from one that already uses it, the interface goes in an `api` sub-package and `app.Main` connects the two.
- Each feature owns its data: its DAO in `store.dao` is used only by that feature, `app` and `store` (`UserData` and `AddOnDao` are everyone's). Others ask through the feature's `api` (`VideoFiles`, `CatalogFiles`, `ProjectFiles`, `IdeaFiles`, `SiteFiles`; `app.FeatureWiring` connects them). An add-on's own `dao` is only for that add-on. The `layout_guard` test checks this.
- No shared changing state: no `public static` field that can be set again (keep it private, with a method such as `use(…)`), and a `public static` collection is a read-only view or an unchangeable one, changed through methods of the class that owns it (`Store.putReel`, `Store.removeReel`). No public arrays or `Atomic…`s. The `layout_guard` test checks this.
- A package's `api` sub-package holds its interfaces and the records of fixed request shapes; `validation` holds the checks of them. Checks of a template's settings and parts are still in `templates`, because they and the template code call each other.
