# Doing things with sites

Adding, changing and removing the owner's own sites, saving watermark areas, limits, usage and icons, and testing an open API.

## Classes

- `SiteServiceImpl`: carries out `SiteService`.
- `SiteExtrasServiceImpl`: carries out `SiteExtrasService`.

## Depends on

`catalog`, `config`, `connections`, `connections.api`, `connections.validation`, `http`, `store`, `store.dao`, `util`.

## Used by

`app`. `app.Main` gives them to `web.SiteRoutes` and `web.SiteExtraRoutes`.

## Tests

Unit tests: `src/test/java/pixelstudios/connections/service/`. API tests: `src/test/java/pixelstudios/web/connections/`.
