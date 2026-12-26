# The look and the shell

The owner's test for any screen: does it suit **a person who makes videos** (or whatever the app is for), not a programmer? "this current ui is more centric for a coder like me rather than some designer who creates videos" (2026-12-17). Pictures, plain words, calm surfaces, few lines and boxes.

## The shell, on every page
```
┌──────┬──────────────────────────────────────────────┐
│ Home │ ←  Page name   ?        search · page actions│  top bar
│ Main │ ( ● )( ● )( ● Tab name )( ● )                │  pinned tabs
│ pages├──────────────────────────────────────────────┤
│  ⋮   │ [Search…]            Filters Sort Contents ＋│  one toolbar row
│      │ cards, or the editor, using the full width   │
│ Save │                                              │
│  ⚙   │                                              │
└──────┴──────────────────────────────────────────────┘
```
"similar to pixel studios, i want the ui to be of form side menu bar + top menu bar" (2026-12-24, asked again for another app). Use it in every new one.

### Left menu
- A narrow rail: **an outline symbol with a short word under it**. Home first; Save and Settings side by side at the bottom, symbols only.
- Few entries, one or two words each. A group opens a small menu beside the rail with its pages; no nested menus on the page itself.
- **A group with many tools opens a page, not a drop-down** (2026-12-25, for Workshop): every tool as a card with its options, and a second side column beside the rail that stays while you move between them and rests as a strip of symbols that opens by itself on hover, over the page ("open and close itself when the cursor hovers over it", 2026-12-25; a button for it was turned down). Closely related makers share one entry and are its tabs ("a single option for basic 3d art"); a tool's page has its Overview (what was made) and its desk or makers as tabs. Tabs never lead to another tool. Only Workshop has this column; the smaller groups keep their drop-down menus (his choice, 2026-12-25).
- Names only: no counts, hints or summaries.
- Symbols are one family: thin, one colour, taking the accent colour when open. Expressive enough to tell apart; two entries never share one. Offer a sheet of choices when unsure.
- Group by what the user is doing. Here: Videos, Concepts, Prompts, Branding, Catalog, Library, Connections, Workshop.

### Top bar
- **Only the last name**: "Captions", not "Branding → Captions". If that is unclear alone, name the page better ("Image library", "Audio connections").
- The page's `?` sits beside the name: a short description, then a link to the page's guide.
- Back is a symbol and goes to the previous page, like the browser's.
- A setting or button belongs here only if it acts on the whole page. One line, never overflowing at 1024 px.

### Pinned tabs under it
- Tabs of the page you are on. Not repeated in the left menu or on the page.
- **A coloured disc with a solid white picture that slides open to its name** on hover; the open tab stays open. Each tab has its own picture. Thin line pictures with a floating label were turned down.
- The user can choose: Opening symbols, Symbols with names, or Names only. (`static/js/ui/tab-symbols.js`)
- Each tab has its own address.

### The toolbar row
- One row: search on the left; Filters, Sort, Contents and Create on the right. No heading card, no description, no second row of chips.
- Same place and look on every list page. Pages of one kind look alike.

## Use the space
- Remove what the shell already shows: the page title, the item's name, a duplicate Back.
- When a heading moves away, redesign what is left; don't leave a gap ("the ui void left by moving the headers").
- Use the full width. In an editor, give freed space to the preview and the settings.
- Nothing cropped, nothing under a scrollbar, no sideways scrolling. Menus stay inside the window and move with the thing they belong to.

## Colour and themes
- Light, dark, or the same as the computer; remembered. Every screen is checked in both.
- All colours are variables in one file (`static/styles/shell/themes-and-basics.css`): background, panel, line, text, muted text, accent, ok, warn, bad.
- Dark is near-black blue-grey with a blue accent; light is soft and warm-grey. A faint violet and orange glow over a light dot grid behind everything, never behind reading text.
- Colour means something: state, group, the open item. No rainbow text or rainbow bullets.
- Tint a main heading or tab row only lightly, and check it in both themes.

## Text boxes
"The only thing is that they are big, so they are cluttering the screen" (2026-12-24). So boxes are light: a faint fill for dropdowns, a dotted underline for text, a full box only when you point or type. Four styles to choose from (Quiet mix by default, Classic, Plain until hover, Side bar). Search boxes keep their normal look.

## Icons and pictures
- **No emojis in the names of sections, tabs or pages**: "looks childish". Not as menu icons either.
- Every menu entry, tab, catalog item and connection has a picture. Real logos for real websites, shipped with the app.
- Pictures the user adds are user data; the app's own icons are not.
- Empty pictures show a soft placeholder with a little design, never plain black, and neighbours differ.
- When asked for a logo or icon, show ten or so choices and refine the chosen one.

## Size and type
- System font, 14 px body, smaller muted text for secondary words. Few font sizes.
- Small controls. Symbols of one row are the same size.
- A narrow side panel stacks its fields; never more than two or three inputs in one row.

## Reduce, then arrange
For any page: list what is on it, remove what is shown elsewhere, move words behind `?`, move rare actions into Details or Settings, group the rest into at most about three tabs, then arrange. Most rounds of "this looks bad" were fixed by removing things, not by adding style.

### Side menus and folder pages (2026-12-26)
- A maker's sections are a **side menu: a symbol with its name under it**, "similar to what we have in templates editor". Not a row of tabs along the top.
- What is edited comes first at full width; the settings of the picked part are **below it**, not squeezed beside it (workflow diagram).
- Cards kept in folders: folders on the left, cards in sight at once. Never a page of closed folder bars.
- A section on a section has a slightly brighter outline than the page's own sections.
