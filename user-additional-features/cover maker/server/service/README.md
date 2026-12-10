# Cover maker: what is done

The cover templates, and a video's covers as a video document writes them.

## Classes

- `CoverTemplateServiceImpl`: listing, adding, changing and removing templates.
- `BuiltinCovers`: the built-in templates.
- `VideoCoverDocument`: picture ids to names and scene ids to numbers, and back.

## Depends on

`api`, `dao`, `validation`, and the studio's `catalog`, `store`, `http`, `util`.

## Used by

`CoverMakerAddOn`.

## Tests

`cover maker/test/java/unit/` (`CoverTemplatesTest`) and `cover maker/test/`.
