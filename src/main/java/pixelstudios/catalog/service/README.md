# The services of the Catalog

What each request to change the Catalog does.

## Classes

- `ImageServiceImpl`: adding pictures (a file or SVG code) and deleting them.
- `ImageDetailsServiceImpl`: a picture's name, details, fit, tags and movements.
- `ImageDrawingServiceImpl`: changing a picture's drawing, or cropping it.
- `VariantServiceImpl`: finding variants, choosing the default, deleting one.
- `VariantAddServiceImpl`, `VariantEditServiceImpl`: adding and changing a variant.
- `AudioServiceImpl`, `CatalogVideoServiceImpl`: uploading, changing and deleting sounds and videos.
- `DeliveryServiceImpl`: listing, saving and deleting dialogue deliveries.
- `MediaFindServiceImpl`: one paged search of pictures or sounds, its words read as the page reads them (2026-12-28).
- `MovementServiceImpl`, `PoseServiceImpl`, `AspectServiceImpl`: listing, saving and deleting movements, poses and movable aspects.
- `StoryServiceImpl`: a story's characters, places and things, and their pictures.
- `VideoCardServiceImpl`: adding, changing and deleting video cards.
- `CardLibraryServiceImpl`: one library's cards and folders (one is made for each of the three libraries of User's instructions).
- `LibraryTabsServiceImpl`: the owner's tabs beside "All …".

## Depends on

`catalog`, `catalog.api`, `catalog.validation`, `config`, `http`, `lipsync`, `store`, `store.dao`, `util`.

## Used by

`app`. `app.Main` hands them to the routes in `web`, which know only the interfaces in `catalog.api`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/catalog/`.
