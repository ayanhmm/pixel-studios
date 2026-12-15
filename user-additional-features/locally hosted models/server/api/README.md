# Locally hosted models: interfaces

## Classes

- `LocalModelService`: what the routes ask: read a folder, save, delete, start, stop, check, test, the log.

## Depends on

The studio's `http`.

## Used by

`web`, `service`.

## Tests

`src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`), the `local_models` and `model_queue_threads` groups, and the unit test in `test/java/unit/`.
