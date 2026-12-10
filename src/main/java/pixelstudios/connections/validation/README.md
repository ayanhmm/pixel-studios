# Checks of what is sent about sites

Whether what is sent about a site can be kept.

## Classes

- `SiteFormValidator`: whether a site can be added or changed; the plans a site may have.
- `WatermarkAreaValidator`: whether watermark areas can be kept.
- `SiteTimingValidator`: whether a site's start and end marks and timed marks can be kept.
- `SiteUsageValidator`: whether a site's limit and used count can be kept.

## Depends on

`connections`, `connections.api`, `config`, `store`, `util`.

## Used by

`connections.service`.

## Tests

`src/test/java/pixelstudios/web/connections/`.
