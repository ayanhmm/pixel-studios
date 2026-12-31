# shell

The studio's frame, on every page: themes, the top bar, the left menu, collapsibles, alerts and tab bars.

Files: `themes-and-basics.css`, `top-bar.css`, `left-menu-groups.css`, `alerts-and-brand.css`, `folding-and-saving.css`, `left-menu-folders.css`, `collapsibles.css`, `tab-bars-and-warnings.css`, `small-screens-and-access.css` (24 px targets, the skip link, less motion, the top bar on a phone), `rail.css` (the left rail), `tab-symbols.css` (the pinned tabs as symbols that slide open to their names; the guides' row too), `palette-and-workshop.css` (the ⌘K box to jump to any page or action; Workshop pages' section tabs and on-page windows), `long-lists.css` (lists that can grow show 10 rows at a time with a thin scroll bar; the search box above such a list), `dev-tools.css` (Developer tools: the Alt+Shift+click name label, the Inspecting badge, the page errors bubble and its list; 2026-12-24).

`workshop.css`: the second side column with the Workshop's tools, and the Workshop page's cards (2026-12-25).

`section-shading.css` (2026-12-26): the soft shading of sections on every page. A new kind of section is added to its lists; the shades themselves are the `--sec-…` variables in `themes-and-basics.css`, one set for each theme.

`cards-keep-their-width.css` (2026-12-30): a card's contents never wider than the card. A new card that is a grid is added to its list, or says its own columns.

`ticks-and-sliders.css` (2026-12-27): tick boxes and on/off sliders, with the looks picked in Site Settings → Appearance (`data-ticks`, `data-sliders` on `<html>`).
