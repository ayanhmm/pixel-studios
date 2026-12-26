# 3D player: api

What the player's layers offer each other, and what the add-ons it holds may use.

## Classes

- `ModelService`: uploading, adding and listing 3D models.
- `LookService`: a picture of a model from chosen angles (the route Auto-pilot asks).
- `StageService`: keeping a 3D scene.
- `SceneEmbedder`: putting the player inside a scene about to be rendered.
- `Movement3d`: one built-in 3D movement, as the studio lists it.
- `Player3dKeys`: the JSON field names only the 3D player uses, and the models folder's name.

## Depends on

The studio's `util` and `http` only.

## Used by

The player's other packages; the add-ons `movement maker`, `3d characters`, `prop maker` and `sculta prop maker`.

## Tests

`../../test/`: the group `addons_3d`.
