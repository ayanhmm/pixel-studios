# Paths and config files

Knows where the app's folders are and reads the config files (JSON): the studio's in `src/main/resources/configs/` (its
README says what is where), each add-on's in `<add-on>/resources/configs/`, the user's overrides in `user-data/configs/`
and, over all of them, the tests' folder (`PIXEL_STUDIOS_CONFIGS`). Everything is read once at start; a file that can't
be used stops the start, naming the file and the field. Every outside web address lives in a config file, never in code.

Since 2027-01-02 every config file is read through one `ConfigSource`: the registry at start, and the few readers that
ask later (`Config.map(owner, name, default)`). No code outside this package opens a file under a configs folder itself
(the layout guard checks it). Today the source is the JSON files (`JsonConfigSource`); the tests also use one kept in memory.

## Classes

- `Config`: the folders and the port (`app()`, `ud()`, `port()`…), and what the config files say (`get`, `BUILTIN_SITES`, `siteLimits`, `siteWatermarks`, `providers`).
- `ConfigRegistry`: loads every file once, the studio's first, then the add-ons' in folder order.
- `ConfigSource`, `ConfigEntry` (2027-01-02): where config entries come from, by owner (`""` the studio, or an add-on's folder) and name (`"features/feature-flags"`, no `.json`); one entry's name, value and where it came from.
- `JsonConfigSource`: the source over the JSON files, in today's order of folders (the shipped one, then user-data/configs/, then the tests' folder).
- `ConfigKinds`: which entries the page may see (`PAGE`) and which stay on the server (`SERVER`, the default). Today a label with one test.
- `ConfigFolder`: one configs folder with its overrides over it.
- `ConfigObject`: reads a JSON object field by field, with errors naming the file and field.
- `ConfigException`: a config file that can't be used.
- `SiteConfigReader`: a built-in site's file, with its default limit and watermarks.
- `Site`: a site's fields, as a map for a built-in one or one of the user's own.
- `SiteValidator`: whether a built-in site's file describes a usable site.
- `AddressConfigReader`: `server/server.json` (host, port, the per-minute limits and `maxBodyBytes` / `maxUploadBytes`) and `addresses.json`.
- `ProviderConfigReader`, `Provider`: the AI providers in `providers.json`.
- `AddOnFolders`: where the installed add-ons are, and which of them this run leaves out (server.json switches, Feature flags).
- `Limits` (2027-01-02): the limits the page and the server both check, from `configs/lists/limits.json`, each held to its highest allowed number; today's number when an entry is missing or wrong.
- `Fonts` (moved here from util, 2027-01-02): the fonts the studio draws text in, from `configs/lists/fonts.json` (the `drawn` ones), by where macOS or Windows keeps them; the usual one when a font isn't here.
- `ColourThemes` (2027-01-02): checks `configs/lists/colour-themes.json` at start and names a wrong theme in the log; only the page uses the themes.
- `FeatureFlags`: `configs/features/feature-flags.json` (an add-on marked false is off for good) and the person's own switches in `user-data/settings/feature-flags.json` (2026-12-21). Since 2026-12-24 also the built-in features (`BUILT_IN`, its `"features"` list; off unless named true), so far Developer tools.

## Depends on

`util`.

## Used by

`addons`, `ai`, `ai.service`, `app`, `bin.service`, `catalog`, `catalog.service`, `connections`, `connections.service`, `connections.validation`, `imports`, `projects`, `projects.service`, `projects.validation`, `scenes`, `store`, `store.backup`, `store.dao`, `templates`, `videos`, `videos.service`, `voices`, `web`. Many of the add-ons (`pixelstudios.addons.<name>`, in `user-additional-features/`).

## Tests

`ConfigSourceTest` in `src/test/java/pixelstudios/config/` (unit group): the files and a source kept in memory load the same registry. The config files are also exercised by `src/test/java/pixelstudios/web/basics/` (`StartTests`, groups `settings` and `security`: nothing marked `SERVER` is in /api/state) and the `sites` and `addons` groups.

This package is at the bottom: it may use only `util` and `http`.
