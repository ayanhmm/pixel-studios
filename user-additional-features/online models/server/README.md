# Online models: server

## Classes

- `OnlineModelsAddOn`: the add-on's entry: its routes, and what the studio asks of any model (`AddOns.ModelHost`).
- `OnlineModels`: what can be connected, what is, connecting, changing, removing, and speaking.
- `OnlineFiles`: the add-on's files; the keys' one is readable only by the owner.
- `GeminiSpeech`: asks Google Gemini's voices, and says its refusals in plain words.
- `Spoken`: an answer in the shape the studio reads from any model.

## Depends on

The studio's `addons`, `ai`, `config`, `connections`, `http`, `store`, `util`.

## Used by

The studio's add-on loader (named in `addon.json`), and `pixelstudios.ai.Models`.

## Tests

The `online_models` group.
