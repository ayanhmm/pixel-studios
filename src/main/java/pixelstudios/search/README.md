# Searching everything the studio holds

The one search across every kind of thing the studio holds (2026-12-16, owner): the Catalog's pictures, sounds and videos, projects, videos in projects, movements, poses, movable aspects, templates and their blocks, your instructions, creation styles and guides, and whatever the installed add-ons offer (the drawing desk's ready-made shapes). Auto-pilot and the AI agents search here instead of being given whole lists.

## Classes

- `SearchSources`: every source (`addons.IndexSource`): the studio's own, then the add-ons' (`AddOns.Indexable`). Each says which fields of an item can be read, and gives its items as they are now.
- `Search`: a search of some sources. The ones the semantic index reads (the owner's choice in Connections → AI agents → Semantic index) are searched by meaning; the others, and all of them without an embedder, by words. Each result says how it was found.

The Catalog's own search (`catalog.CatalogSearch`, `GET /api/catalog/search`) is unchanged and still answers the Catalog's search box.

## Depends on

`addons`, `catalog`, `instructions`, `store`, `templates`, `util`, `search.api`.

## Used by

`web` (`SearchRoutes`: `GET /api/search`, `GET /api/search/sources`). The semantic search add-on reads the sources through `SearchSources`.

## Tests

API tests: `src/test/java/pixelstudios/web/catalog/` (`SearchSourcesChecks`).
