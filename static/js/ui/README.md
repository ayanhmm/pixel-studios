# js/ui

- `folding.js`: folding cards
- `tooltips.js`: hover labels
- `video-loading.js`: videos load when asked
- `alerts.js`: error boxes
- `rich-text.js`: fonts in notes
- `page-access.js`: the skip link, a name for every open pop-up, the tab's title
- `page-help.js`: what the top bar's ? says on pages with no ? of their own (2026-12-17)
- `card-contents.js`: the Contents menu beside Filters and Sort: which fields a page's cards show (`prefs.cardFields`; the name always shows) (2026-12-18)
- `command-palette.js`: ⌘K (Ctrl+K) opens a box to jump to any page, project, video or action; lists what the rail, its menus and the shortcuts offer (2026-12-18)
- `workshop-sections.js`: on a Workshop page the top buttons become section tabs pinned under the top bar, and the windows they open show in a section of the page instead of as pop-ups (`modal()` asks `workshopInline()`) (2026-12-18)
- `workshop-cards.js`: (2026-12-19) a Workshop page's list of what you made as cards, like the Catalog: a search box, a Show menu when the list holds kinds, Sort (newest, oldest, name) and its own Contents list (preview, created time). The add-on draws each card; `workshopCards(key, items, {card, fields, filters, wide})` adds the bar and the grid.
