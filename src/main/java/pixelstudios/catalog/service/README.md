# The Catalog's services

The work behind the Catalog's pictures, sounds, videos, variants, movements, poses, movable aspects and cards: what each request to change them does.

## Classes

- `LibraryTabsServiceImpl`: the owner's tabs beside "All …".
- `AudioServiceImpl`: uploading, changing and deleting sounds.
- `ImageServiceImpl`: adding pictures (a file, or SVG code) and deleting them.
- `ImageDetailsServiceImpl`: a picture's name, details, fit, tags and Movements.
- `ImageDrawingServiceImpl`: changing a picture's drawing, or cropping it.
- `VariantServiceImpl`: finding a picture's variants, making one the default, deleting one.
- `VariantAddServiceImpl`: a new variant, from SVG code or a file.
- `VariantEditServiceImpl`: changing a variant.
- `MovementServiceImpl`: listing, saving and deleting movements.
- `StoryServiceImpl`: a story's characters, places and things, and their pictures.
- `VideoCardServiceImpl`: adding, changing and deleting video cards.
- `CatalogVideoServiceImpl`: uploading, changing and deleting videos.
- `PoseServiceImpl`: listing, saving and deleting poses.
- `AspectServiceImpl`: listing, saving and deleting movable aspects.
- `CardLibraryServiceImpl`: one library's cards and folders (one is made for each of the three libraries of User's instructions).

## Depends on

`catalog`, `catalog.api`, `catalog.validation`, `store`, `store.dao`, `config`, `http`, `util`.

## Used by

`app.Main`, which hands them to the routes in `web` (they know only the interfaces in `catalog.api`).

## Tests

`src/test/java/pixelstudios/web/catalog/`.
