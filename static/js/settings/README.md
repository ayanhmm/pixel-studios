# js/settings

- `menu.js`: settings menu, Recently deleted, backup, preferences
- `site-settings.js`: the ⚙ Site Settings pop-up: its categories (`SS_GROUPS`, `SS_LOOK`) and settings (`SITE_SETTINGS`)
- `setting-pictures.js`: a small picture for each choice about looks (`SS_PICS`); a setting named there shows its choices as tiles (2026-12-26)
- `menu-settings.js`: Site Settings → Page menus, an On | Off for every Filters, Sort and Contents option (2026-12-21)
- `feature-flags.js`: Site Settings → Developer tools → Feature flags, an On | Off for every add-on and the features inside them, read from and saved through `/api/feature-flags` (applies at the next start) (2026-12-21)
- `colour-themes.js`: the colour themes (2026-12-30): the ready ones, the tokens worked out from three colours a side, the contrast checks and the nearest readable colour, keeping them in prefs and putting the picked one on the page (`ctApply`; the small script in `index.html` and `intro.html` does the first paint)
- `colour-themes-panel.js`: Site Settings → Appearance → Colours, under Light or dark: the ready themes as pictures, Make your own, More colours, the checks, a live preview, and the changes as undo steps (2026-12-30)
