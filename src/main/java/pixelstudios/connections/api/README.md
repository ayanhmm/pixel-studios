# Request records and services for outside sites

What is sent when a site is added or changed, and what can be done with it.

## Classes

- `SiteForm`: a site as sent to be added or changed.
- `WatermarkArea`: where a site puts a watermark.
- `SiteService`: add, change or remove a site, and save its watermarks.
- `SiteExtrasService`: a site's limit, usage and icon, and an open API's Test.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`connections.validation`, `connections.service`, `web.SiteRoutes`, `web.SiteExtraRoutes` and `app.Main`.

## Tests

`src/test/java/pixelstudios/web/connections/`.
