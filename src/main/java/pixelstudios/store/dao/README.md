# Where each saved thing is

Each class says where one kind of thing is saved. Only these classes (and `store` itself) know the folders and file names under `user-data/`; everything else asks them.

Each one belongs to a feature, named below: only that feature, `app` and `store` may use it (the `layout_guard` test checks this). Other features ask through the owner's `api`. `UserData`, `AddOnDao` and `EntryFolder` are everyone's.

## Classes

- `ProjectDao` (`projects`): projects, and the left menu's folders.
- `VideoDao` (`videos`): videos, their scenes, downloads, exports, the build queue, thumbnails and the caption library.
- `CatalogDao` (`catalog`): Catalog entries, picture and sound files, watermarks.
- `TemplateDao` (`templates`): scene templates, blocks and their tags.
- `SiteDao` (`connections`): sites and what is kept about them.
- `IdeaDao` (`ai`): ideas.
- `ModelDao` (`ai`): models on this Mac.
- `SettingsDao` (`web`): the studio's settings, and the log's folder (`user-data/logs/`).
- `UserData`: the `user-data` folder, the settings folder in it, and paths written from it.
- `AddOnDao`: an add-on's own folder.
- `EntryFolder`: the shape of a folder that keeps one JSON file per id (`dir()`, `file(id)`); the DAOs above expose theirs (`CatalogDao.VIDEOS`, `IdeaDao.IDEAS`…), with the same paths as their older methods.
- `MediaListDao` (`catalog`): every picture or every sound, newest first, for the search (2026-12-28).
- `BinDao` (`bin`): what is in Recently deleted, and where it goes back to.
- `QueueDao` (`queues`): the waiting lines of work, one per connection, a small file per job (2026-12-29).

## Depends on

`config`, `store`, `util`.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `instructions.service`, `projects`, `projects.service`, `queues`, `store.backup`, `templates`, `videos`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

Unit tests: `src/test/java/pixelstudios/store/dao/`. API tests: `src/test/java/pixelstudios/web/basics/` (`LayoutVersionsTests`).

The `layout_guard` test fails if code outside `store` works out a storage path itself.
