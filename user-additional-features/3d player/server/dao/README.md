# 3D player: files

Where the 3D models are (`media/images/models/` in user-data), and a file read the way a scene carries it (gzip, then base64).

## Classes

- `ModelFiles`: the models folder, and a file packed.

## Depends on

`player3d.api`; the studio's `catalog.api`.

## Used by

`Player3dAddOn`, `service`.

## Tests

`../../test/java/unit/ModelServiceTest`.
