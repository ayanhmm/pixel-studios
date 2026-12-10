# Request records for outside sites

What is sent when a site is added or changed.

## Classes

- `SiteForm`: a site as sent to be added or changed.
- `WatermarkArea`: where a site puts a watermark.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`connections.validation` and `web.SiteRoutes`.

## Tests

`tests/areas/connections/`.
