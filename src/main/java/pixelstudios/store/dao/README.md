# Where each saved thing is

Each class says where one kind of thing is saved. Only these classes (and `store` itself) know the folders and file names under `user-data/`; everything else asks them.

## Classes

- `ProjectDao`: projects, and the left menu's folders.
- `VideoDao`: videos, their scenes, downloads, exports and the build queue.
- `CatalogDao`: Catalog entries, picture and sound files, watermarks, the caption library.
- `TemplateDao`: scene templates, blocks and their tags.
- `SiteDao`: sites and what is kept about them.
- `IdeaDao`: ideas.
- `ModelDao`: models on this Mac.
- `SettingsDao`: the studio's settings.
- `UserData`: the `user-data` folder, and paths written from it.
- `AddOnDao`: an add-on's own folder.
- `BinDao`: what is in Recently deleted, and where it goes back to.

## Depends on

`config`, `store`.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `instructions.service`, `projects`, `projects.service`, `templates`, `videos`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

Unit tests: `src/test/java/pixelstudios/store/dao/`. API tests: `src/test/java/pixelstudios/web/basics/` (`LayoutVersionsTests`).

The `layout_guard` test fails if code outside `store` works out a storage path itself.
