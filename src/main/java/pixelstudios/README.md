# The studio's server (package pixelstudios)

One package per use; the folder and the package name match. `app/Main` starts it.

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
| `imports` | Importing a video or a project from JSON or a zip, and exporting. |
| `ai` | Asking models, and what is made with their help. |
| `connections` | Sites outside the studio. |
| `addons` | How add-ons plug in. |
| `instructions` | What an AI is told. |
| `config` | Paths and settings. |
| `util` | Small helpers used everywhere. |

Only what another package uses is `public`.

Dependencies run one way, with no two packages using each other (the `layout_guard` test checks it). `util`, `config`
and `http` use nothing above them. Where a package needs something from one that already uses it, the interface is in
that package's `api` sub-package, and `app.Main` connects the two.

A package's `api` sub-package holds its interfaces and the records of fixed request shapes; its `validation`
sub-package holds the checks of them. Checks of a template's settings and parts are still in `templates`: they and the template code call each other.
