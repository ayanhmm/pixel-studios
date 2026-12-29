# Checks for the Catalog

Whether what a request sends can be kept. Each check gives the problem in the words of the reply, or nothing.

## Classes

- `LibraryTabsValidator`: the owner's tabs.
- `CropBoxValidator`, `PastedPictureValidator`, `ImageFitValidator`: cropping a picture, naming a pasted SVG, a picture's fit.
- `VariantEditValidator`: a variant's new name, movements and details.
- `MovementValidator`, `PoseJointsValidator`, `AspectPositionsValidator`: a movement, a pose's joints, a movable aspect's positions.
- `CardValidator`: a story's character, place or thing.
- `ItemDetailsValidator`: the name, description and tags of what a script or an agent adds (2026-12-28); asked by `web.HttpDoor`, never for the studio's own page.
- `SoundSuggestValidator`: a scene's spoken words, sent for Suggested sounds (2026-12-11).
- `MediaFindValidator`: a search of pictures or sounds: words, tags, kind, ids, sort, page and page size, each capped (2026-12-28).

## Depends on

`catalog`, `catalog.api`, `util`.

## Used by

`catalog.service`, `web`.

## Tests

Unit tests: `src/test/java/pixelstudios/catalog/validation/`. API tests: `src/test/java/pixelstudios/web/catalog/`.
