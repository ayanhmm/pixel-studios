# js/dev

Site Settings → Developer tools → Develop app (2026-12-24, owner): built into the studio, not an add-on. The administrator allows it with
`"features": {"developer-tools": true}` in `configs/features/feature-flags.json` (shipped false); then each of the three tools
has its own On / Off, all off at first. A tool that is off adds no listener and keeps nothing.

- `element-names.js`: Alt+Shift+click names what you click: `devNameOf` (page > section > element, `data-name` beats the guess,
  "(2 of 3)" when names repeat), `devSelectorOf`, `devPromptOf` (Copy as a prompt), and the label shown at the click
- `page-state.js`: Copy page state: `devPageStateText`, and the last 10 requests kept in memory through `callWatch` (core/dom.js)
- `errors-on-screen.js`: Show errors on screen: the bubble with a count and the list, fed by page errors, failed promises and
  `showErrorWatch` (ui/alerts.js)
- `dev-tools.js`: the switches (prefs.devTools), their shortcuts, the Developer tools category and the "Inspecting" badge

Depends on: core/dom.js (`call`, `copyText`, `onTop`), ui/alerts.js (`showError`), settings/ (Site Settings, shortcuts).
Used by: core/addons.js calls `devToolsApply()` after each refresh, so the tools follow the flag the studio sends.
