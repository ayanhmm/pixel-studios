# Interfaces of the Catalog

What can be asked of the Catalog, and the records of what is sent to change it.

## Classes

- Pictures: `ImageService` (add, delete), `ImageDetailsService` (what is kept about one), `ImageDrawingService` (change its drawing), `CropBox` (the part to keep).
- Variants: `VariantService`, `VariantAddService`, `VariantEditService`.
- Sounds and videos: `AudioService`, `CatalogVideoService`.
- Moving drawings: `MovementService`, `PoseService`, `AspectService`.
- Cards: `CardLibraryService` (one library of cards in folders), `StoryService` (a story's characters, places and things), `VideoCardService` (video cards).
- Tabs: `LibraryTabsService`, `LibraryTab` (one of the owner's tabs beside "All …").
- `CatalogFiles`: where entries, sounds and pictures are on disk, for other features.
- `CatalogKeys`: names of the saved and sent fields only `catalog` uses.

## Depends on

`http`, `util`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`app`, `bin.service`, `catalog`, `catalog.service`, `catalog.validation`, `voices`, `web`. Add-ons: `addons.openapis`, `addons.player3d`.

## Tests

No tests of its own (interfaces and records). Covered by `src/test/java/pixelstudios/web/catalog/` and the unit tests in `src/test/java/pixelstudios/catalog/validation/`.
