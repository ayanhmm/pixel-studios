# The Catalog

What videos are made from: pictures, sounds, videos, cards, movements, poses and watermarks.

## Classes

- Pictures: `Images`, `Variants` (versions of one picture), `VariantsFromCutouts` (turns old cut-outs into variants, once), `Transparency` (does a picture have a background).
- Sounds and videos: `Library` (the owner's audio, and what is added to a finished video), `MediaStore` (saving files, where they are used), `MediaDetails` (tabs, descriptions, edits), `Videos`, `SoundMoments`, `SoundTriggers` (sound effects' trigger words, and the effects a scene's spoken words suggest).
- Cards: `Cards`, `CardNames` (a card's name read as its id in a scene's Images, and the "use s-xxx" hint), `CardLibrary` (cards in named folders), `Story` (a story's characters, places and things), `CatalogFill` (what a card takes from a Catalog item: Add from catalog).
- Moving drawings: `LibraryRigs`, `Movements`, `BuiltinMovements`, `Poses`, `Aspects` (the named parts a drawing can have), `SavedAnimations`.
- `Brand`: the owner's own watermarks.
- `CatalogFilesImpl`: where the Catalog's files are, for other features (`api.CatalogFiles`).
- `CatalogNeeds`: what the Catalog needs from other packages; `app.Main` fills it in.
- `CatalogSearch`: one search of the pictures, sounds and videos for the Catalog box and Auto-pilot: by meaning when the semantic search add-on has an embedder, by words otherwise.

## Depends on

`addons`, `catalog.api`, `config`, `store`, `store.dao`, `util`.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `catalog.service`, `catalog.validation`, `connections.service`, `imports`, `instructions`, `projects`, `projects.service`, `projects.validation`, `scenes`, `scenes.validation`, `templates`, `templates.service`, `templates.validation`, `videos`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

Unit tests: `src/test/java/pixelstudios/catalog/` and its `validation/`. API tests: `src/test/java/pixelstudios/web/catalog/`. Movements and poses are also tested in `src/test/java/pixelstudios/web/templates/`, watermarks in `src/test/java/pixelstudios/web/publishing/` (`BrandTests`).

Sub-packages: `api` (interfaces), `service` (the work behind the routes), `validation` (checks of what is sent).
