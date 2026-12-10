# Checks of what is sent about sites

Whether what is sent about a site can be kept.

## Classes

- `SiteFormValidator`: whether a site can be added or changed.
- `WatermarkAreaValidator`: whether watermark areas can be kept.
- `SiteTimingValidator`: whether start, end and timed marks can be kept.
- `SiteUsageValidator`: whether a limit and used count can be kept.

## Depends on

`config`, `connections`, `connections.api`, `store`, `util`.

## Used by

`connections.service`.

## Tests

Unit tests: `src/test/java/pixelstudios/connections/validation/`. API tests: `src/test/java/pixelstudios/web/connections/`.
