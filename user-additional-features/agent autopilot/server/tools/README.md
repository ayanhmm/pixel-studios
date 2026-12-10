# Auto-pilot: running tools

What a tool is, which tools a chat is offered, and what the tool groups share. Each group of tools is a folder under `../../user-accessible-functionalities/`.

## Classes

- `ApTools`: the tool types (`Part`, `Tool`, `RouteTool`, `Out`) and what every group uses: calling the studio's own API, cutting long answers into parts.
- `ApCtx`: what a running tool can ask of its chat.
- `ApToolOffering`: which tools exist and which a chat is offered (`load_tools`).
- `ApRouteTools`: tools that are one studio route.
- `ApResources`: guides and studio resources as text for a model.
- `ApDocFixes`: checks and repairs of a video document a model wrote.

## Depends on

`llm`, `dao`, `api`; the studio's `addons`, `catalog`, `http`, `instructions`, `store`, `store.dao`, `util`, `web`.

## Used by

`chat`, `service`, and every tool group.

## Tests

`test/AutopilotRouteTools.java`, `test/AutopilotCatalog.java`, `test/AutopilotMissingGroupTests.java`.
