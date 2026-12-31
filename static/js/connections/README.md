# js/connections

- `site-cards.js`: Connections cards
- `usage-notes.js`: the Usage notes box of every connection's pop-up (sites, open APIs, models on this Mac, AI providers): `usageNotesBox(x)` and `usageNotesWire(root, x, save)`
- `watermark-areas.js`: where a site's watermark is
- `local-models.js`: the Locally hosted section of a Connections page: hands it to the locally hosted models add-on (`ADDONS["locally-hosted-models"]`), or shows it with "Locally hosted models cannot connect. Ask the administrator." and its own ＋ only on a page without ＋ Create
- `add-connection.js`: ＋ Create, one window with a tab for a website, an open API and the add-on's two for models on this computer; editing one of your websites or open APIs; `cnField`, the boxes these forms share
