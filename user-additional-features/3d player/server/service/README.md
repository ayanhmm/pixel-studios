# 3D player: services

What the player does, behind the interfaces in `api`.

## Classes

- `ModelServiceImpl`: a model uploaded, added as a picture or made again, and posters put back whole at start.
- `LookServiceImpl`: runs `tools/look.mjs` (Node and headless Chrome) for one model and keeps the picture.
- `SceneEmbedderImpl`: the models, the runtime and three.js put inside a scene's page, within what the renderer takes.

## Depends on

`api`, `validation`, `dao`; the studio's `ai`, `catalog`, `store`, `store.dao`, `config`, `addons`, `http`, `util`.

## Used by

`Player3dAddOn` creates them; `web` calls them through `api`.

## Tests

`../../test/java/unit/ModelServiceTest`; and `../../test/`: the group `addons_3d`.
