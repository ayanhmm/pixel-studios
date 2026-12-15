# Auto-pilot: running tools

What a tool is, which tools a chat is offered, and what the tool groups share. Each group of tools is a folder under `../../user-accessible-functionalities/`.

## Classes

- `ApTools`: the tool types (`Part`, `Tool`, `RouteTool`, `Out`) and what every group uses: calling the studio's own API, cutting long answers into parts.
- `ApCtx`: what a running tool can ask of its chat.
- `ApToolOffering`: which tools exist and which a chat is offered (`load_tools`).
- `ApRouteTools`: tools that are one studio route.
- `ApCardIds`: card ids for lookups (search_catalog, open_video, open_project) and for change_scene, which turns a name or Catalog picture in a scene's images into the video's card id.
- `ApResources`: guides and studio resources as text for a model.
- `ApWarnings`: the video's warnings (from the studio's `GET /api/reels/<id>/warnings`) as short lines after a tool saves or edits a video: only the scenes that changed and the whole video's, MUST FIX for what is left out.
- `ApDocFixes`: checks and repairs of a video document a model wrote.

## Depends on

`llm`, `dao`, `api`; the studio's `addons`, `catalog`, `http`, `instructions`, `store`, `store.dao`, `util`, `web`.

## Used by

`chat`, `service`, and every tool group.

## Tests

`test/AutopilotRouteTools.java` (`cardIds`), `test/AutopilotCatalog.java`, `test/AutopilotMissingGroupTests.java`.
