# Locally hosted models: what each request does

## Classes

- `LocalModels`: the saved models (cards in `user-data/connections/local-models/`, folders in `user-data/models/`), and where the hosts that come with the app are (`user-accessible-models/`; a start command naming their old place is pointed there).
- `HostNotes`: a model's built-in usage notes, from its folder's `pixel-host.json`, else the app's own host of the same folder name; for a model run from the app (`{hosts}`), the app's file. (2027-01-02) `offered(role)`: the short names of the models that come with the app for a role (the first word of each one's name), read once, for the studio's messages.
- `HostSettings`: a model's own settings (its `pixel-host.json` lists them; the entry keeps what was picked; its program gets `PS_SET_<KEY>`).
- `ModelSetup`: the Set up button: runs the app's `setup.py` for one model once the owner has agreed, follows it, and adds the model to Connections.
- `FreeMemory`: how much memory is free for a model now.
- `ModelRunner`: starts, stops and checks a model, and watches the running ones.
- `FolderWindow`: the computer's own "choose a folder" window (Finder's or Windows').
- `ModelTests`: the Test button, and sending a request to a model.
- `LocalModelServiceImpl`: what the routes ask of the above.

## Depends on

`api`, and the studio's `addons`, `ai`, `config`, `http`, `store`, `store.dao`, `util`.

## Used by

The root package, `web`.

## Tests

`src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`), the `local_models` and `model_queue_threads` groups, and the unit test in `test/java/unit/`.
