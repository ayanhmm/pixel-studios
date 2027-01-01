# The files on disk

Loads and saves everything in `user-data/` as small JSON files (one per thing, with earlier versions kept), and keeps it in memory while the studio runs.

## Classes

- `Store`: the loaded data and the lock that guards it (not the ideas since 2027-01-02: `ai.api.IdeaStore` keeps them). Its maps are read-only views; they are changed with its methods (`putReel`, `removeReel`, …), under the lock.
- `StoreLoader`, `StoreSaves`, `StoreFiles`, `StoreChanges`: loading at start, saving projects, videos and clips, reading and writing JSON files, the change counter and autosave.
- `Layout`: where each kind of thing lives inside `user-data/`.
- `Records`: small questions about saved projects and videos.
- `Accounts`: Instagram accounts and YouTube channels (private files).
- `SiteData`, `TemplateData`: site and template information that several packages read.
- `StudioSettings`: the general settings, typed.
- `ClipNames`: keeps each clip's name from changing when clips are reordered.
- `Bin`: the files of Recently deleted.
- `ChangedItems`: the search's to-do list (`user-data/settings/search-to-do.txt`): every save, delete, restore and
  Recently deleted action that goes through `StoreChanges.touch` or `StoreFiles.forget` adds `<source>/<id>` (or
  `<source>/*` for whole lists), whether or not search by meaning is on. Add-ons that save elsewhere call `noteItem` or
  `noteList`; a backup brought back calls `noteEverything`. Knows nothing of any add-on.
- `ReadCounter`: how many files the store has read (the disk_reads test).

## Depends on

`addons`, `config`, `util`.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `connections.validation`, `imports`, `imports.service`, `instructions`, `instructions.service`, `projects`, `projects.service`, `projects.validation`, `scenes`, `scenes.validation`, `store.backup`, `store.dao`, `templates`, `templates.service`, `videos`, `videos.service`, `videos.validation`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`ChangedItemsTest` (unit group; `store.dao` has more). API tests: `src/test/java/pixelstudios/web/basics/` (`LayoutVersionsTests`, `SavingOutlineTests`, `StartTests`).

Sub-packages: `dao` (where each saved thing is) and `backup`.
