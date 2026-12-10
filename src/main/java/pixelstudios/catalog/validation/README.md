# Checks of what is sent to the Catalog

Whether what a request sends can be kept; each gives the problem as the reply says it, or nothing.

## Classes

- `LibraryTabsValidator`: whether the tabs can be kept.
- `CropBoxValidator`: whether a picture can be cropped to a box.
- `PastedPictureValidator`: whether a picture pasted as SVG code can have its name.
- `ImageFitValidator`: whether a picture's fit can be kept.
- `VariantEditValidator`: whether a variant's new name, movements and details can be kept.
- `MovementValidator`: whether what is sent for a movement can be kept.
- `CardValidator`: whether a story's character, place or thing can be kept.
- `PoseJointsValidator`: whether a pose's joints can be kept.
- `AspectPositionsValidator`: whether a movable aspect's positions can be kept.

## Depends on

`catalog`, `catalog.api`, `util`.

## Used by

`catalog.service`.

## Tests

`src/test/java/pixelstudios/web/catalog/`.
