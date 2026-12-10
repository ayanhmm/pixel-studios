# Publishing: server

What every platform shares: uploading, scheduling, stats, accounts and sign-in checks. Each platform is a folder of its own in `user-accessible-dashboards/`; nothing here imports one.

## Classes

- `PublishingAddOn`: the add-on's entry: makes the services, hands them to the routes and to the platform folders.

## Depends on

`api`, `channel`, `service`, `web`, and the studio's `addons`, `config`, `http`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

`src/test/java/pixelstudios/web/publishing/` (through the running studio).
