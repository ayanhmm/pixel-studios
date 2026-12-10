# Where each saved thing is

Only these classes (and `store` itself) know the folders and file names under `user-data/`. Everything else asks them.

## Classes

- `ProjectDao`: projects, and the left menu's folders.
- `VideoDao`: videos, their scenes, downloads, exports and the build queue.
- `CatalogDao`: Catalog entries, picture and sound files, watermarks, the caption library.
- `TemplateDao`: scene templates, blocks and their tags.
- `SiteDao`: sites and what is kept about them.
- `IdeaDao`: ideas.
- `ModelDao`: models on this Mac.
- `SettingsDao`: the studio's settings.
- `UserData`: the user-data folder, and paths written from it.
- `AddOnDao`: an add-on's own folder.
- `BinDao`: what is in Recently deleted, and where it goes back to.

## Depends on

`store`, `config`.

## Used by

Every package that reads or writes a file in `user-data/`, and add-ons. The `layout_guard` test fails if one of them works out a path itself.

## Tests

`src/test/java/pixelstudios/web/basics/` (the layout groups).
