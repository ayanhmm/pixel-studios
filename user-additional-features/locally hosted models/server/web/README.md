# Locally hosted models: routes

`/api/local-models`: picking a folder, reading it, saving and deleting a card (under the studio's lock), and starting, stopping, checking and testing a model (outside it, since they wait on the model).

## Classes

- `LocalModelRoutes`: matches each request and hands it to the service.

## Depends on

`api`, and the studio's `http`, `store`.

## Used by

The root package.

## Tests

`src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`), the `local_models` and `model_queue_threads` groups, and the unit test in `test/java/unit/`.
