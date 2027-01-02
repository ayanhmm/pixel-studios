# The web side: requests in, answers out

Takes each request, finds the route for it, and replies. A request goes `HttpDoor` (who may ask, reading the body) → `RequestExecutor` (checks, timing, one error reply) → `Api` (what is answered while a build holds the lock) → the routes.

## Classes

| Class | What it does |
|---|---|
| `HttpDoor` | Takes each web request: who may ask, and the body, read with a size limit (`maxBodyBytes` / `maxUploadBytes` in `server.json`; over it is a 413 that carries what the page's pop-up needs (`ask: "big"`); on the person's yes the page sends it again with `X-Allow-Big: 1` and the limit is what memory or disk can really hold. A body the studio would refuse anyway is never read). |
| `FileServing` | The page's files and the few kinds of user file the browser may read. The studio's own files carry an `ETag` and may be kept by the browser (a matching `If-None-Match` is a 304); anything in `user-data/` stays `no-store`. A link is followed before a path is allowed, so it can't lead out of the folder. |
| `Uploads` | Where an upload is written while it arrives. |
| `RequestExecutor` | The one way into the API, for the browser and for add-ons. |
| `Api` | Sends a request on, in the order that keeps slow work outside the lock. |
| `StudioRoutes` | Routes that run under the lock; hands each area to its routes below. |
| `HumanGuide` | The guide shown under How to use: `README.md`'s opening, then `docs/guide/*.md` in order. |
| `NetworkRoutes` | The last routes asked, outside the lock: scenes, add-ons, local models. |
| `ApiState` | What the page reads about the whole studio. The page's version is worked out from `static/js/` at most every 5 seconds, not on every answer. |
| `ProjectRoutes`, `ToProjectRoutes`, `StoryRoutes` | Projects; a video's card moved to its project; a story's characters, places and things. |
| `ReelRoutes`, `ClipRoutes`, `ThumbnailRoutes`, `CaptionRoutes`, `CaptionLibraryRoutes` | Videos, their clips, thumbnail, captioned version, and the caption library. |
| `SlowToolRoutes` | `GET /slow-tools` and `POST /slow-tools/<id>/keep` or `/stop`: the tools past their usual time, waiting for the person's word. Answered first of all, before anything takes the lock. |
| `WarningRoutes` | `GET /reels/<id>/warnings`: a video's warnings that need no drawing. |
| `BuildRoutes` | The build queue (outside the lock). |
| `FinishedCheckRoutes` | Checks of the compiled video, and pictures of it (outside the lock). |
| `MediaRoutes`, `VariantRoutes`, `CatalogVideoRoutes`, `CardRoutes` | The Catalog's pictures and sounds, variants, videos, video cards. |
| `MovementRoutes`, `PoseRoutes`, `AspectRoutes`, `TemplateRoutes` | Movements, poses, movable aspects, scene templates. |
| `InstructionRoutes`, `CardLibraryRoutes` | User's instructions, and what its three card libraries share. |
| `SiteRoutes`, `SiteExtraRoutes` | The owner's own sites; a site's limit, usage, icon and Test. |
| `ImportRoutes`, `BackupRoutes`, `BinRoutes` | Import and export, backups, Recently deleted. |
| `IdeaRoutes`, `ReviewRoutes` | The Idea Board, a video's reviews. |
| `CutoutRoutes`, `ScoreRoutes`, `GenerateRoutes` | Remove background (2026-12-29: `clean` on it, `/cutout/clean`, and `/cutout/brushed` for one finished by hand), accuracy score, a file from a prompt (outside the lock). |
| `QueueRoutes` | The waiting lines: list, Pause and Resume, Move to front, Skip, Try again; a card's picture queued, used or got again; a video's missing pictures queued (2026-12-29). |
| `CatalogSearchRoutes` | One search of the Catalog, by meaning or by words (`GET /catalog/search`, outside the lock). |
| `MediaFindRoutes` | One paged search of pictures or sounds (`GET`/`POST /api/images/find`, `/api/audio/find`). |
| `DeliveryRoutes` | Dialogue deliveries: list, save, delete, hear a sample. |
| `VoiceSampleRoutes` | Voice samples: list, save, delete. |
| `FeatureFlagRoutes` | Site Settings → Feature flags: every add-on's switch, now and at the next start (`GET`/`POST /feature-flags`, outside the lock). |
| `SceneRoutes`, `LocalModelRoutes` | Making a scene and its voice; locally hosted models. |
| `RateLimit` | How often one caller may ask, per minute (limits in `server.json`). |
| `ReadCounts` | For the tests: how many files a request read. |

## Depends on

`addons`, `ai`, `ai.api`, `bin.api`, `catalog`, `catalog.api`, `config`, `connections`, `connections.api`, `http`, `imports.api`, `instructions`, `instructions.api`, `projects`, `projects.api`, `scenes`, `store`, `store.backup.api`, `store.dao`, `templates`, `templates.api`, `util`, `videos`, `videos.api`, `videos.validation`, `voices`.

## Used by

`app`. Add-ons: `addons.autopilot`, `addons.drawingdesk`, `addons.openapis`.

## Tests

No unit tests of its own. The API tests are all in `src/test/java/pixelstudios/web/<area>/`: `src/test/java/pixelstudios/web/addons/`, `src/test/java/pixelstudios/web/backup/`, `src/test/java/pixelstudios/web/basics/`, `src/test/java/pixelstudios/web/builds/`, `src/test/java/pixelstudios/web/catalog/`, `src/test/java/pixelstudios/web/connections/`, `src/test/java/pixelstudios/web/imports/`, `src/test/java/pixelstudios/web/instructions/`, `src/test/java/pixelstudios/web/projects/`, `src/test/java/pixelstudios/web/publishing/`, `src/test/java/pixelstudios/web/scenes/`, `src/test/java/pixelstudios/web/templates/`, `src/test/java/pixelstudios/web/videos/`, `src/test/java/pixelstudios/web/voices/`.

## Rules

- Routes read the request, call into other packages (mostly a service behind an `api` interface; `app.Main` supplies it) and reply. A few small things, such as saving the general settings in `StudioRoutes`, are done in the route itself.
- Requests are routed only here. The `layout_guard` test fails on a route method anywhere else, except in `addons`, where add-ons plug in their own routes (`addons.AddOns.route` and `openApi`).
- `OldAddresses` (2027-01-02): where a picture that moved to `static/graphics/` is now (`configs/lists/old-addresses.json`); `FileServing` sends the browser on (301) when the old address has no file.
