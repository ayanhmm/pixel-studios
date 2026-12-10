# Checks of what is sent about sites

One validator per request record.

## Classes

- `SiteFormValidator`: whether a site can be added or changed; the plans a site may have.
- `WatermarkAreaValidator`: whether watermark areas can be kept.

## Depends on

`connections.api`, `config`, `store`.

## Used by

`web.SiteRoutes`.

## Tests

`tests/areas/connections/`.
