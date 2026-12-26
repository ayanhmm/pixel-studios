# Auto-pilot: covers

- `AutopilotCoverTools`: its two tools, `list_cover_templates` and `make_cover` (a template, a background, characters and a title, saved with the tag thumbnail).

Making (or importing) is a page job (`tools.PageJobKind`; the page's side is `page/page-jobs.js`): an open Auto-pilot page does it with the add-on's own code. Over MCP the lists work; a page job answers with what to ask the owner.

A folder taken away takes its tools with it. Without the add-on it works through (`needs()`), its tools aren't offered.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
