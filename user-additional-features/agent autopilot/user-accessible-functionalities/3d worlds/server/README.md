# Auto-pilot: 3D worlds

- `AutopilotWorld3dTools`: its two tools, `list_3d_world_options` (read from the World maker's `catalog/world-catalog.json`) and `make_3d_world`; the choices are checked by `tools.WorldChoices`, the same as a blocky world's.

Making (or importing) is a page job (`tools.PageJobKind`; the page's side is `page/page-jobs.js`): an open Auto-pilot page does it with the add-on's own code. Over MCP the lists work; a page job answers with what to ask the owner.

A folder taken away takes its tools with it. Without the add-on it works through (`needs()`), its tools aren't offered.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
