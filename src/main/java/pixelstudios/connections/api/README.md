# What can be asked about sites

The records of what is sent when a site is added or changed, and the interfaces of what can be done with it.

## Classes

- `SiteForm`: a site as sent to be added or changed.
- `WatermarkArea`: a box where a site puts a watermark.
- `SiteService`: add, change or remove a site, and save its watermarks.
- `SiteExtrasService`: a site's limit, usage and icon, and an open API's Test.
- `SiteFiles`: where the record of a site the owner added is on disk, for other features.
- `ConnectionKeys`: names of the saved and sent fields only `connections` uses.

## Depends on

`http`, `util`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`app`, `bin.service`, `connections`, `connections.service`, `connections.validation`, `web`.

## Tests

No tests of its own (interfaces and records). Covered by `src/test/java/pixelstudios/web/connections/`.
