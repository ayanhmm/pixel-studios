# Locally hosted models (add-on)

Tools and models that run on this Mac and answer the studio over localhost: voices, word timings, a scene renderer, picture makers, scorers and background removers. Set up in **Connections → Locally hosted** (and the Locally hosted section of Voices, Captions, Render, Images, Scoring and Background removal). Until 2026-12-13 this was part of the studio itself; The owner moved it out because only the common code for asking a model belongs in the studio. A folder only loads from its proper place; put elsewhere it's ignored.

```
addon.json                       id "locally-hosted-models"
server/LocalModelsAddOn.java     the entry: its routes, starting the models, and what the studio asks of it (each folder below has a README)
server/web/                      the /api/local-models routes
server/service/                  LocalModels (the saved models), ModelRunner (start, stop, check), ModelTests (the Test button)
server/api/                      the routes' interface
page/local-models.js             the Locally hosted cards and their editor (loaded after the studio's page)
page/model-setup.js              Quick setup: the ones not set up yet, and what sets one up
page/local-models.css            how they look
logos/                           each model's logo, named in its pixel-host.json ("logo")
guide/08-local-models.md         the Local models chapter; the studio shows it in place of its short one while this is installed
user-accessible-models/<name>/   the programs of the models that come with the app, one folder each, run from there; setup.py sets one up
samples/                         the files Test sends a model
test/java/unit/                  unit tests
```

## How to

- **Add a model:** one that comes with the app: Connections → its page → **＋ Create → Agents**, under Quick setup → the model → Download and set up (or `setup.py <name>`; its README has the exact version). Your own: put it with its own program in `user-data/models/<name>/`, then **＋ Create → Your own model**, choose the folder, Add, Test.
- **Remove it:** stop the studio, take this folder out, start with `./run.sh`. Connections → Locally hosted stays and says "Locally hosted models cannot connect. Ask the administrator.", and so do the two tabs for it in ＋ Create. Making a voice, timing words, rendering a scene, or using a picture maker, scorer or background remover from this Mac stops with that message. Online sites and the studio's own built-in tools work as before.
- **Put it back:** the folder into the same place, then `./run.sh`. Nothing to set up again.

## Kept in the studio

Your model folders stay in `user-data/models/` and their cards in `user-data/connections/local-models/` (`ModelDao`), so they are backed up and restored with everything else, and come back as they were when this folder does. The studio keeps only the common way to ask any model: `pixelstudios.ai.ModelRole` (what each kind of model is asked: speak, timings, render, generate, score, cutout) and `pixelstudios.ai.Models` (find a model for a role, ask it, or say this add-on is missing). It reaches this add-on through `AddOns.ModelHost`. A new role, such as embed for search by meaning, is one line in `ModelRole`.

## Tests

`src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`), the `local_models` and `model_queue_threads` groups, and the unit test in `test/java/unit/`.
