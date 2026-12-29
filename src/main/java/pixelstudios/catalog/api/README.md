# Interfaces of the Catalog

What can be asked of the Catalog, and the records of what is sent to change it.

## Classes

- Pictures: `ImageService` (add, delete), `ImageDetailsService` (what is kept about one), `ImageDrawingService` (change its drawing), `CropBox` (the part to keep).
- Variants: `VariantService`, `VariantAddService`, `VariantEditService`.
- Sounds and videos: `AudioService`, `CatalogVideoService`.
- Ways of saying a line: `DeliveryService`.
- Search: `MediaFindService`, `MediaFind` (one paged search of pictures or sounds by words, tags, kind, ids and sort; 40 at a time) (2026-12-28).
- Moving drawings: `MovementService`, `PoseService`, `AspectService`.
- Cards: `CardLibraryService` (one library of cards in folders), `StoryService` (a story's characters, places and things), `VideoCardService` (video cards).
- Tabs: `LibraryTabsService`, `LibraryTab` (one of the owner's tabs beside "All …").
- `CatalogFiles`: where entries, sounds and pictures are on disk, for other features.
- `CardGeneration`: a card's "get its file from a prompt" settings, as the Catalog needs them; `ai` answers it (`ai.CardGenerationImpl`), set through `catalog.CatalogNeeds`.
- `VideoFolders`: where videos keep their pictures, as the Catalog needs it; `videos` answers it (`videos.VideoFilesImpl`), set in `app.FeatureWiring`.
- `CatalogKeys`: names of the saved and sent fields only `catalog` uses.

## Depends on

`http`, `util`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`ai`, `app`, `bin.service`, `catalog`, `catalog.service`, `catalog.validation`, `videos`, `voices`, `web`. Add-ons: `addons.openapis`, `addons.player3d`.

## Tests

No tests of its own (interfaces and records). Covered by `src/test/java/pixelstudios/web/catalog/` and the unit tests in `src/test/java/pixelstudios/catalog/validation/`.
