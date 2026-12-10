# The web side: requests in, answers out.

A request goes `HttpDoor` (who may ask, reading the body) → `RequestExecutor` (checks, timing, one error reply) → `Api`
(what is answered while a build holds the lock) → the routes. Routes read the request, call into the other packages and
reply; nothing outside this package depends on them except `app.Main` and add-ons.

| File | What it does |
|---|---|
| `HttpDoor` | Takes each web request. |
| `FileServing` | The page's files and the few kinds of user file the browser may read. |
| `Uploads` | Where an upload is written while it arrives. |
| `RequestExecutor` | The one way into the API, for the browser and for add-ons. |
| `Api` | Sends a request on, in the order that keeps slow work outside the lock. |
| `StudioRoutes` | Routes that run under the lock; hands each area to its routes below. |
| `ProjectRoutes`, `ReelRoutes`, `BinRoutes` | Projects, videos, and what was deleted. |
| `MediaRoutes`, `VariantRoutes`, `MovementRoutes` | The Catalog's pictures and sounds, variants, movements. They only pick the service (`catalog.api`) that does the work. |
| `TemplateRoutes`, `SiteRoutes`, `SiteExtraRoutes` | Scene templates; outside sites; a site's limit, usage, icon and Test. |
| `CardRoutes`, `CatalogVideoRoutes`, `PoseRoutes`, `AspectRoutes` | Video cards, the Catalog's videos, poses, movable aspects. |
| `InstructionRoutes`, `CardLibraryRoutes` | User's instructions, and the routes its three libraries of cards share. |
| `BackupRoutes` | Backups. |
| `ClipRoutes`, `ThumbRoutes`, `CaptionRoutes` | A video's clips, thumbnail and captioned version. |
| `BuildRoutes` | The build queue (asked from `Api`, outside the lock). |
| `StoryRoutes`, `ToProjectRoutes` | A story's characters, places and things; a video's card moved to its project. |
| `CaptionLibraryRoutes` | The caption and hashtag library. |
| `ImportRoutes` | A video or a project in from JSON, and a video out. |
| `IdeaRoutes`, `ReviewRoutes` | The Idea Board, and a video's reviews. |
| `CutoutRoutes`, `ScoreRoutes`, `GenerateRoutes` | Remove background, Accuracy score, a card's file from a prompt: outside the lock. |
| `NetworkRoutes` | The last routes asked, outside the lock: scenes, add-ons, local models. |
| `SceneRoutes`, `LocalModelRoutes` | Making a scene and its voice, and locally hosted models. |
| `ApiState` | What the page reads about the whole studio. |

Every request is matched here and handled by a service; the layout guard fails on a route method anywhere else.
One exception: `addons.AddOns.route` and `openApi` stay in `addons`, because that is the point where add-ons plug their
own routes in. Add-ons keep their own routes in their own folders.
