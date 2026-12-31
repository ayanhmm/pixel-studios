# Styles

One folder per use. `index.html` and `intro.html` link the files in one fixed order, and a later file wins over an earlier one,
so a new rule goes in the file that already styles that thing; a new file gets its link in both pages.

- `shell/`: The studio's frame, on every page: themes, the top bar, the left menu, collapsibles, alerts and tab bars.
- `pages/`: Pages that are not editors: Home, instructions, lists shown as cards.
- `ideas/`: The Idea Board.
- `projects/`: Making a project, and a project's defaults, voices and creation style.
- `video-editor/`: A video's page: clips, the monitor, its tabs, layers, voice and variants.
- `catalog/`: The Catalog: sites, images, sounds, videos, cards and previews.
- `templates/`: The template editor and what it uses: movements, cast, sounds, elements.
- `watermarks/`: Crop boxes and the owner's watermarks.
- `writing/`: The writing desk and the cards for models on this Mac.
- `building/`: Compiling a video, the build queue, and import checks.
- `guides/`: The guide pages.
- `connections/`: Connections → ＋ Create and its forms.
- `popups/`: Pop-ups shared by several pages.
- `reviews/`: Review notes on a video.

## Colours

Every colour comes from a token on `:root` in `shell/themes-and-basics.css`, so the light theme can redefine it. Two rules
keep both themes readable (review 2026-12-23, after measuring every page in both):

- **Ink on a coloured background takes the matching token, not a hard-coded one.** `--accent` is light in the dark theme
  and dark in the light one, so `color: #fff` on `background: var(--accent)` came out at 2.4:1 in the dark theme. Use
  `var(--on-accent)`, which is set per theme for exactly this.
- **A surface that stays the same in both themes needs ink that stays the same too.** `--stage` (the video stage) and
  `--pv-art` (the preview boxes) are dark in both, so the light theme's `--text` and `--muted` painted dark on near-black
  there. Use `--on-stage` / `--on-stage-muted`, which are set once alongside `--stage`.

A colour written as a hex literal is only right where it sits on something that never changes: white on a saturated
badge, or ink on `--stage`. Everything else goes through a token.

### The colour variables (2026-12-30)

All on `:root` in `shell/themes-and-basics.css`, redefined for the light theme there. A colour theme (Site Settings →
Appearance → Colours, `static/js/settings/colour-themes.js`) sets the ones marked *theme* for both sides; the rest stay.

| Variable | What it is for |
|---|---|
| `--bg`, `--panel`, `--panel2` | *theme*: the page, a panel, a card on a panel |
| `--line` | *theme*: lines between things and box edges |
| `--text`, `--muted` | *theme*: text, quieter text |
| `--accent`, `--on-accent`, `--accent-two`, `--accent-wash` | *theme*: the main colour, text on it, the second colour, a faint wash of the main colour |
| `--ok`, `--warn`, `--bad` and their `-bg`, `-ink`, `--bad-line` | *theme*: success, warning, error (always green, amber and red) |
| `--crop-bg`, `--glow3`, `--topbar`, `--paper`, `--desk-paper`, `--sec-1` to `--sec-3`, `--sec-table`, `--sec-line` | *theme*: behind a crop, the top glow, the top bar, a page of paper, the drawing desk's page, the folded sections' fills and lines |
| `--tint-1` to `--tint-4`, `--wash-1` to `--wash-4` | soft grey fills that read on both themes, faintest first |
| `--stage`, `--on-stage`, `--on-stage-muted` | the video stage: dark in both themes, and its text (`--pv-art` is set per preview box in `catalog/video-placeholders.css`) |
| `--mark`, `--over-picture`, `--behind-video`, `--no-fill`, `--dots`, `--glow1`, `--glow2`, `--sec-shadow` | highlights, text over pictures, empty fills, the page's pattern and glows |
| `--rv-open`, `--rv-picked`, `--rv-picked-ink`, `--rv-done` | review notes' states |
| `--symbol-top`, `--symbol-bottom`, `--no-face` | the tab symbols' shading, a missing face |
| `--size-*`, `--round-*` | text sizes and corner roundness (not colours) |

**Colours written by hand are counted** (`layout_guard`, `FixedColours`): a folder may not get more than it had after
step 8. A new part takes a variable; a colour that really must stay the same (a picture, a shadow) goes in with a lower
count somewhere else, or with the number raised and a line saying why.
