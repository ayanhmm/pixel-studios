# Drawing desk: server

The server part of the Drawing desk add-on: its ready-made shapes. This package only plugs it into the studio.

## Classes

- `DrawingDeskAddOn`: makes the parts and passes requests to the routes.

## Depends on

`dao`, `service`, `web`, and the studio's `addons` and `http`.

## Used by

The studio, which makes it from the class name in `addon.json`.

## Tests

`drawing desk/test/` (through the running studio).
