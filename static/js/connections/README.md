# js/connections

- `site-cards.js`: Connections cards
- `usage-notes.js`: the Usage notes box of every connection's pop-up (sites, open APIs, models on this Mac, AI providers): `usageNotesBox(x)` and `usageNotesWire(root, x, save)`
- `watermark-areas.js`: where a site's watermark is
- `connection-page.js`: the one page every Connections tab is drawn by, `connPage({ kind, create, sections… })`: heading, ＋ Create, each section's title and cards, Locally hosted. `renderSites` is the tabs of websites and open APIs. A new tab (an add-on's too) gives its sections to `connPage`, never draws its own page; what its cards open is its own
- `agent-tabs.js`: AI agents → Providers (the sections are the agent autopilot add-on's) and Semantic index; what they say without their add-on
- `local-models.js`: the Locally hosted section of a Connections page: hands it to the locally hosted models add-on (`ADDONS["locally-hosted-models"]`), or shows it with "Locally hosted models cannot connect. Ask the administrator."
- `online-models.js`: the Online models heading on the Agents tab and the section on a Connections page: hands them to the online models add-on (`ADDONS["online-models"]`)
- `add-connection.js`: ＋ Create, one window with a tab for a website, an open API and the add-on's two for models on this computer; editing one of your websites or open APIs; `cnField`, the boxes these forms share
