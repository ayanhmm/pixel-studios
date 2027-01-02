# The Catalog

What videos are made from: pictures, sounds, videos, cards, movements, poses and watermarks.

## Classes

- Pictures: `Images`, `Variants` (versions of one picture), `VariantParts` (the moving parts a variant lacks, in words: it is saved with this warning, 2026-12-29), `VariantsFromCutouts` (turns old cut-outs into variants, once), `Transparency` (does a picture have a background).
- Sounds and videos: `Library` (the owner's audio, and what is added to a finished video), `MediaStore` (saving files, where they are used), `MediaDetails` (tabs, descriptions, edits), `Videos`, `SoundMoments`, `SoundTriggers` (sound effects' trigger words, and the effects a scene's spoken words suggest), `SoundCues` (2027-01-02: the words that bring them, as cards: the studio's in configs/catalog/sound-cues/, the person's own over them).
- Ways of saying a line: `Deliveries` (Catalog → Audio → Dialogue delivery: the built-in ones, the owner's own, and what a project or video changes).
- `VoiceSamples`: Catalog → Audio → Voice samples: recordings of one person with a description, their variants, and what a voice card takes from them (2026-12-31).
- Cards: `Cards`, `CardNames` (a card's name read as its id in a scene's Images, and the "use s-xxx" hint), `CardLibrary` (cards in named folders), `Story` (a story's characters, places and things), `CatalogFill` (what a card takes from a Catalog item: Add from catalog).
- Moving drawings: `LibraryRigs`, `Movements`, `Poses`, `Aspects` (the named parts a drawing can have), `SavedAnimations`.
- `Brand`: the owner's own watermarks.
- `CatalogFilesImpl`: where the Catalog's files are, for other features (`api.CatalogFiles`).
- `CatalogNeeds`: what the Catalog needs from other packages; `app.Main` fills it in.
- `CatalogSearch`: one search of the pictures, sounds and videos for the Catalog box and Auto-pilot: by meaning when the semantic search add-on has an embedder, by words otherwise; (2026-12-17) a `Filter` by accuracy and source tags, and each result's variants.
- `MediaFindText`: what a picture or a sound says, as one lower-case text, read exactly as the Library page reads it, for the paged search (2026-12-28).
- `Accuracy` (2026-12-17): one 0 to 100 value from an item's accuracy scores, the average or a small formula (parsed, never run); the page's `static/js/catalog/accuracy.js` does the same sums.
- `Sources` (2026-12-17): source tags in general names, several per item; an older single `source` counts as one.

## Depends on

`addons`, `catalog.api`, `config`, `store`, `store.dao`, `util`.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `catalog.service`, `catalog.validation`, `connections.service`, `imports`, `instructions`, `projects`, `projects.service`, `projects.validation`, `scenes`, `scenes.validation`, `templates`, `templates.service`, `templates.validation`, `videos`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

Unit tests: `src/test/java/pixelstudios/catalog/` and its `validation/`. API tests: `src/test/java/pixelstudios/web/catalog/`. Movements and poses are also tested in `src/test/java/pixelstudios/web/templates/`, watermarks in `src/test/java/pixelstudios/web/publishing/` (`BrandTests`).

Sub-packages: `api` (interfaces), `service` (the work behind the routes), `validation` (checks of what is sent).
- `DrawingCheck` (2026-12-24): reads an SVG and says when it would show as black shapes (its colours are in attributes no browser knows, or it has none); kept per file until the file changes
- `ImageWarnings`: what is wrong with a picture (missing file; drawn black; a rigged picture missing eyes, a mouth, a head, or a variant missing parts), shown on its card and with a video's warnings; `CatalogSearch.sortResults` sorts search results like the pages' Sort (2026-12-18)
- `Alerts`: which alerts of an item the owner turned off, and the owner's own (the field `alerts`); sorts what was found into on and off (2026-12-29)
- `PageMenus` (2027-01-02): checks the Filters, Sort and Contents menus' list (`configs/lists/page-menus.json`) at start and names a wrong entry in the log
- `CardFolders` (2027-01-02): the built-in folders of the card libraries under Concepts (Global Instructions' and Guides' topics, Creation style's headers), read from `configs/lists/card-folders.json`, which the page reads too; `CardLibrary.builtin()` asks it
- `SourceList` (2027-01-02): where a Catalog item came from, read from `configs/lists/sources.json` with each online library's own entries; `Sources`, `MediaDetails` and `ItemDetailsValidator` ask it, and the page reads the same list

The built-in movements, poses, parts and dialogue deliveries are files (2027-01-02), one per card, in
`src/main/resources/configs/catalog/<kind>/`, read once at start by `config/CardFiles` (through the storage layer) and
given here by `Config.builtinCards(kind)`. The code keeps what each card does and its checks; a card that fails them is
left out and named in the log.
