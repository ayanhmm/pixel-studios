# The Catalog's services

The work behind the Catalog's pictures, sounds, variants and movements: what each request to change them does.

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

## Depends on

`catalog`, `catalog.api`, `catalog.validation`, `store`, `store.dao`, `config`, `http`, `util`.

## Used by

`app.Main`, which hands them to `web.MediaRoutes`, `web.VariantRoutes` and `web.MovementRoutes` (they know only the
interfaces in `catalog.api`).

## Tests

`src/test/java/pixelstudios/web/catalog/`.
