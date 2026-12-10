# Paths and settings

Knows where the app's folders are and reads `settings.txt`. Every outside web address lives in `settings.txt`, never in code.

## Classes

- `Config`: the folders, and the values read from `settings.txt`.
- `AddOnFolders`: where the installed add-ons are.

## Depends on

`util`.

## Used by

`addons`, `ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `connections.validation`, `imports`, `projects`, `projects.service`, `projects.validation`, `scenes`, `store`, `store.backup`, `store.dao`, `templates`, `videos`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

No tests of its own. Settings are exercised by `src/test/java/pixelstudios/web/basics/` (`StartTests`, group `settings`).

This package is at the bottom: it may use only `util` and `http`.
