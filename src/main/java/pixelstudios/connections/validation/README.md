# Checks of what is sent about sites

One validator per request record.

## Classes

- `SiteFormValidator`: whether a site can be added or changed; the plans a site may have.
- `WatermarkAreaValidator`: whether watermark areas can be kept.
- `SiteTimingValidator`: whether a site's start and end marks and timed marks can be kept.

## Depends on

`connections.api`, `config`, `store`.

## Used by

`connections.service`.

## Tests

`src/test/java/pixelstudios/web/connections/`.
