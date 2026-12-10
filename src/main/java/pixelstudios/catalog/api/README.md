# Interfaces and request records of the Catalog

What can be asked of the Catalog, and what is sent to change it.

## Classes

- `LibraryTab`: one of the owner's tabs beside "All …".
- `CropBox`: the part of a picture to keep.
- `LibraryTabsService`: the owner's tabs.
- `AudioService`: the sounds.
- `ImageService`: adding and deleting pictures.
- `ImageDetailsService`: what is kept about a picture.
- `ImageDrawingService`: changing a picture's drawing.
- `VariantService`: a picture's variants, the default one, deleting one.
- `VariantAddService`: adding a variant.
- `VariantEditService`: changing a variant.
- `MovementService`: the movements.
- `StoryService`: a story's characters, places and things.
- `VideoCardService`: a project's and a video's video cards.
- `CatalogVideoService`: the videos.
- `PoseService`: the poses.
- `AspectService`: the movable aspects.
- `CardLibraryService`: one library of cards in folders.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`catalog.service` (which does the work), `catalog.validation`, and the Catalog's routes in `web`.

## Tests

`src/test/java/pixelstudios/web/catalog/`.
