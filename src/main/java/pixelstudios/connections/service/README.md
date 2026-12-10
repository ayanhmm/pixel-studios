# Doing things with outside sites

Adding, changing and removing the user's own sites, saving where a site puts its watermark, its limit, usage and icon, and testing an open API.

## Classes

- `SiteServiceImpl`: carries out each request of `SiteService`.
- `SiteExtrasServiceImpl`: carries out each request of `SiteExtrasService`.

## Depends on

`connections`, `connections.api`, `connections.validation`, `catalog`, `store`, `store.dao`, `config`, `http`, `util`.

## Used by

`app.Main` (which gives them to `web.SiteRoutes` and `web.SiteExtraRoutes`).

## Tests

`src/test/java/pixelstudios/web/connections/`.
