# Auto-pilot: running tools

What a tool is, which tools a chat is offered, and what the tool groups share. Each group of tools is a folder under `../../user-accessible-functionalities/`.

## Classes

- `AutopilotTools`: the tool types (`Part`, `Tool`, `RouteTool`, `Out`) and what every group uses: calling the studio's own API, cutting long answers into parts.
- `PageJobKind`: every kind of work an open page does for a tool (its words, what it saves), and `ask`, the answer that asks for one. The page's side is `page/page-jobs.js` (`JOBS`); a unit test keeps the two the same.
- `WorldChoices`: checks and lists what a 3D world may hold, for the smooth and the blocky maker alike.
- `AutopilotContext`: what a running tool can ask of its chat.
- `AutopilotToolOffering`: which tools exist and which a chat is offered (`load_tools`).
- `AutopilotAddOnNeeds`: which tools and groups work through another add-on (the drawing desk, voice studio, film editor, watermarks, the 3D add-ons, Openverse, Commons, local models, publishing), so they leave the offer while it is off or missing (2026-12-16).
- `AutopilotRouteTools`: tools that are one studio route.
- `AutopilotCardIds`: card ids for lookups (search_catalog, open_video, open_project) and for change_scene, which turns a name or Catalog picture in a scene's images into the video's card id.
- `AutopilotResources`: guides and studio resources as text for a model.
- `AutopilotResources.guides()`: (2026-12-27) the owner's guides, then those in `resources/guides/` the owner has none of.
- `AutopilotSteps`: (2026-12-17) building a video step by step: the stages (setup, audio, scenes, check; their rules in `agents/steps/`), and what a video has so far after each step (cards, voices, credit, scenes, warnings, the story so far). Served at `GET /api/docs/agents/steps…` and by step_guide.
- `AutopilotStudioSearch`: the studio's one search (`GET /search`) as short lines for a model: search_studio and the writing model's need_search (2026-12-16).
- `AutopilotWarnings`: the video's warnings (from the studio's `GET /api/reels/<id>/warnings`) as short lines after a tool saves or edits a video: only the scenes that changed and the whole video's, MUST FIX for what is left out.
  Also how many are MUST FIX and all of them as lines, for `build_video` (only a MUST FIX one that the build doesn't make itself holds it) and `AutopilotFinalCheck`.
- `AutopilotDocumentFixes`: checks and repairs of a video document a model wrote.
- `AutopilotStoryFaults`: what makes a new draft a weak video (too long, one background throughout, an empty last scene, scenes where nothing happens), for the one rewrite.
- `AutopilotStillScenes`: (2026-12-24) scenes where people only stand and talk, and one gesture used in three scenes or more. A warning only: it goes with a draft's faults and a video's warnings, and holds nothing back.
- `AutopilotCatalogMatch`: whole-word and tag matching for Catalog searches (plurals, stop words, scores).
- `AutopilotVariantFollowUp`: after a picture's drawing changes, the variants still to change, and one reminder.
- `PicturesOn`: what a model may say about pictures on a 3D thing or a land, for every tool that takes them.
- `AutopilotFinalCheck`: what a chat drew and changed for this message, checked before it says done (one reminder): drawings it never looked at, videos left with a MUST FIX warning.

## Depends on

`llm`, `dao`, `api`; the studio's `addons`, `catalog`, `config`, `http`, `instructions`, `store`, `store.dao`, `templates.api`, `util`, `videos.api`, `web`.

## Used by

`chat`, `service`, and every tool group.

## Tests

`test/AutopilotRouteToolsTests.java` (`cardIds`), `test/AutopilotCatalog.java`, `test/AutopilotFixes.java`, `test/AutopilotMissingGroupTests.java`.
