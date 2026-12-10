# Doing things with outside sites

Adding, changing and removing the user's own sites, and saving where a site puts its watermark.

## Classes

- `SiteServiceImpl`: carries out each request of `SiteService`.

## Depends on

`connections.api`, `connections.validation`, `store`, `config`.

## Used by

`app.Main` (which gives it to `web.SiteRoutes`).

## Tests

`src/test/java/pixelstudios/web/connections/`.
