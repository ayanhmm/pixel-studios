# Auto-pilot: reading the studio

Auto-pilot's "Reading the studio" tools: projects, videos, the Catalog (by words and tags: `search_catalog`, `catalog_tags`), everything in the studio in one search (`search_studio`, through the add-on's AutopilotStudioSearch: 2026-12-16), the best match for one card searched several ways at once (`pick_best_match`: 2026-12-21), the studio's resources, how builds are going, and waiting for page jobs. Changes nothing.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotReadingTools`: its tools (`AutopilotTools.Part`).
- `AutopilotMeaningSearch`: search_catalog by meaning, through the studio's own Catalog search (by words when that can't).
- `AutopilotAccuracyAdvice` (2026-12-17): each search_catalog hit's accuracy and, with the owner's setting on, use / review / left out (make a new one).
- `AutopilotConnectionNotes` (2026-12-27): connection_notes: the usage notes of sites, open APIs, models on this computer and AI providers; what each voice sounds like.

## Depends on

The add-on's `api`, `chat`, `dao`, `tools` packages; the studio's `addons`, `config`, `http`, `store`, `util`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`, `AutopilotFixes.java`, `AutopilotMaking.java`, `AutopilotRouteToolsTests.java`, `AutopilotTests.java`.
