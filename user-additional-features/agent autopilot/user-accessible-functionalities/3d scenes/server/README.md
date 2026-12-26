# Auto-pilot: 3D scenes

- `AutopilotScene3dTools`: its two tools, `list_3d_scene_options` (read from the 3D scene maker's `catalog/scene-catalog.json`) and `make_3d_scene`, which checks a plan in words (a town, a cast with steps, things that may move by themselves, effects, shots and how they are filmed).

Making is a page job (`tools.PageJobKind` "scene3d"; the page's side is `page/page-jobs.js`): an open Auto-pilot page does it with the maker's own `make` (`3d scenes/page/scene-plan.js`), which finds free ground and works out the cameras. Over MCP the list works; a page job answers with what to ask the owner.

A folder taken away takes its tools with it. Without the 3D scene maker (`needs()`), its tools aren't offered.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
