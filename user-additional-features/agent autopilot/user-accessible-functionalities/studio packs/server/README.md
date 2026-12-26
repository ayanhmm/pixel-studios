# Auto-pilot: studio packs

- `AutopilotPackTools`: its two tools, `list_studio_packs` (in the group Reading the studio) and `import_studio_pack` (in a group of its own, Ask me at first).

Making (or importing) is a page job (`tools.PageJobKind`; the page's side is `page/page-jobs.js`): an open Auto-pilot page does it with the add-on's own code. Over MCP the lists work; a page job answers with what to ask the owner.

A folder taken away takes its tools with it. Without the add-on it works through (`needs()`), its tools aren't offered.

## What importing may change

Agent instructions, guides, creation styles and workflows are words that later chats follow, so they come only when the call names their kind, and agent instructions arrive switched off.

## Tests

In the add-on's `test/`: `AutopilotCatalog.java`.
