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
| `catalog` | The Catalog: what videos are made from. |
| `imports` | Importing a video or a project from JSON or a zip, and exporting. |
| `ai` | Asking models, and what is made with their help. |
| `connections` | Sites outside the studio. |
| `addons` | How add-ons plug in. |
| `instructions` | What an AI is told. |
| `config` | Paths and settings. |
| `util` | Small helpers used everywhere. |

Only what another package uses is `public`.

Dependencies run one way: `util`, `config` and `http` import nothing above them. Two pairs import each other on
purpose: `catalog` and `ai` (a card carries its own Generate settings, and Generate writes what it makes into the
card), and `voices` and `videos` (a voice route answers with the whole scene, and a video asks whether a voice is
out of date).
