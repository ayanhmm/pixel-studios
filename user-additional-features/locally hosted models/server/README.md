# Locally hosted models: server

Models running on this Mac: saved, started, tested, and asked by the studio.

## Classes

- `LocalModelsAddOn`: the add-on's entry: its routes, loading the saved models and watching them at start-up, and what the studio asks of it (`AddOns.ModelHost`: find a model, ask it, mark it used, its status).

## Depends on

`api`, `service`, `web`, and the studio's `addons`, `ai`, `config`, `http`, `store`.

## Used by

The studio's add-on loader (named in `addon.json`).

## Tests

`src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`), the `local_models` and `model_queue_threads` groups, and the unit test in `test/java/unit/`.
