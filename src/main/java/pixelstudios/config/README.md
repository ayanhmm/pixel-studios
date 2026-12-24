# Paths and config files

Knows where the app's folders are and reads the config files (JSON): the studio's in `src/main/resources/configs/` (its
README says what is where), each add-on's in `<add-on>/resources/configs/`, the user's overrides in `user-data/configs/`
and, over all of them, the tests' folder (`PIXEL_STUDIOS_CONFIGS`). Everything is read once at start; a file that can't
be used stops the start, naming the file and the field. Every outside web address lives in a config file, never in code.

## Classes

- `Config`: the folders and the port (`app()`, `ud()`, `port()`…), and what the config files say (`get`, `BUILTIN_SITES`, `siteLimits`, `siteWatermarks`, `providers`).
- `ConfigRegistry`: loads every file once, the studio's first, then the add-ons' in folder order.
- `ConfigFolder`: one configs folder with its overrides over it.
- `ConfigObject`: reads a JSON object field by field, with errors naming the file and field.
- `ConfigException`: a config file that can't be used.
- `SiteConfigReader`: a built-in site's file, with its default limit and watermarks.
- `Site`: a site's fields, as a map for a built-in one or one of the user's own.
- `SiteValidator`: whether a built-in site's file describes a usable site.
- `AddressConfigReader`: `server/server.json` (host, port, the per-minute limits and `maxBodyBytes` / `maxUploadBytes`) and `addresses.json`.
- `ProviderConfigReader`, `Provider`: the AI providers in `providers.json`.
- `AddOnFolders`: where the installed add-ons are, and which of them this run leaves out (server.json switches, Feature flags).
- `FeatureFlags`: `configs/features/feature-flags.json` (an add-on marked false is off for good) and the person's own switches in `user-data/settings/feature-flags.json` (2026-12-21). Since 2026-12-24 also the built-in features (`BUILT_IN`, its `"features"` list; off unless named true), so far Developer tools.

## Depends on

`util`.

## Used by

`addons`, `ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `connections.validation`, `imports`, `projects`, `projects.service`, `projects.validation`, `scenes`, `store`, `store.backup`, `store.dao`, `templates`, `videos`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

No tests of its own. The config files are exercised by `src/test/java/pixelstudios/web/basics/` (`StartTests`, group `settings`) and the `sites` and `addons` groups.

This package is at the bottom: it may use only `util` and `http`.
