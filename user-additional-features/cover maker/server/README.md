# Cover maker: server

The server part of the Cover maker add-on. This package only plugs it into the studio; the work is in the folders beside it.

## Classes

- `CoverMakerAddOn`: its routes, the video fields it keeps (cover, covers) and the folder it adds to a backup.

## Depends on

`api`, `dao`, `service`, `validation`, `web`, and the studio's `addons` and `http`.

## Used by

The studio, which makes it from the class name in `addon.json`.

## Tests

`cover maker/test/` (through the running studio).
