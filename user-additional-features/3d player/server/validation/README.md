# 3D player: validation

Checks an uploaded model file (.glb, or a self-contained .gltf, at most 60 MB), and a model's name and poster.

## Classes

- `ModelValidator`: why a file, or a name and poster, can't be taken.
- `StageValidator`: why a 3D scene can't be kept (its land, cast, steps and shots).

## Depends on

Only Java's own library.

## Used by

`service`.

## Tests

`../../test/java/unit/ModelValidatorTest`; and `../../test/`: the group `addons_3d`.
