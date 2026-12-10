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
| `TemplateRoutes`, `SiteRoutes` | Scene templates, and outside sites. |
| `ApiState` | What the page reads about the whole studio. |

Add-ons keep their own routes in their own folders.
