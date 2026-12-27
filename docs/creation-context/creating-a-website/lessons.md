# Lessons: turned down, went wrong, replaced

Read this before you suggest or design something. Left: what was tried or offered. Right: what he wants.

## Looks
| Tried | Now |
|---|---|
| Rainbow text and bullets on the front page | One calm gradient on the title only |
| Emojis in section names and menus | Drawn icons, one family |
| New logos with too many colours, thin or vague icons | Outline icons that show what they mean; offer choices |
| Changing the Save symbol when unsaved | The same cloud, with a cross |
| Text under the Save and Settings symbols | Symbols only |
| Heading and description as a card on every page | Name in the top bar, words behind `?`, one toolbar row |
| Moving headings and leaving the rest as it was | Redesign what remains |
| Pinned tabs as thin pictures with a floating label | Coloured symbols that open to the name |
| One new look for everybody | A choice of looks, the old one included |
| Big bordered text boxes | Light ones |
| A blue tint on every heading | A tint only where it helps |

## Layout
| Tried | Now |
|---|---|
| Long menus on the left with nested groups | A narrow rail with small pop-out menus |
| Projects and dashboards as dropdowns in the menu | A page of their own |
| Settings folded inside a menu | One Site Settings window |
| ⋮ menus on cards | One ✎ Edit |
| ⋮ inside pop-ups | Tabs along the top |
| A stack of collapsibles in an editor | Sub-tabs |
| A row of tabs for every character | A dropdown or a narrow column, then tabs |
| A preview player on every card | One shared play area |
| A whole library listed in a form | A picker |
| An inline editor with its own Save among cards | Cards, and a pop-up to edit |
| Sections "Yours" and "Built in" | Tags |
| Search as you type on big lists | Search on Enter |
| Instructions written on pages | The shared `?` |
| Four buttons for four speeds | One line that opens a menu |
| Two folding sections for one thing (marks and their maker) | One section |

## Behaviour
| Tried | Now |
|---|---|
| Saving by itself all the time | Save button; autosave is a choice |
| Flipping the second character by itself | Visible fields; nothing hidden |
| Refusing to delete a thing in use | Warn, then let him decide |
| Refusing big imports or long installs | Warn, with choices |
| Warnings that stop Compile | A ⚠ count |
| Checking a folder every two seconds | A Refresh button |
| Seconds for everything timed | Words and actions, seconds as fallback |
| Low limits (3 characters, 6,000 letters) | High ones, only for speed |
| Old voice kept when the words changed | Marked for remaking by itself, with a warning |
| "Contact… put this folder in…" with paths | "Contact the app administrator to get it." |

## Code
| Tried | Now |
|---|---|
| One 6,000-line page script, 700 KB template | Small files by area |
| `settings.txt` | One JSON per thing |
| Two copies of an editor or of `?` | One source, with a guard test |
| Short class names | Full words |
| All routes in one shared package | A package per feature |
| Finding an add-on wherever its folder is | One proper place |
| Add-ons reaching into each other | Only through the app |
| Python tests | Java; the old ones are kept in `archive/` |
| Full tests after each change | Changed parts; everything before a push |

## Turned down, don't offer again
- Browser robots, private APIs, pasted cookies.
- Wrapping Pixel Studios as a Mac app.
- A light and dark switch on the story app's public pages.
- Mixing a template's sound block into builds.
- Deleting `archive/`.
- Using the ideas of a product on hold: ask [../pending.md](../pending.md) first.

## Mistakes to avoid
- **Fixing the two pages he named.** If the fault can be elsewhere, look everywhere: "make sure to do this for all pages".
- **Copying a feature where it makes no sense.** He called the watermark option on caption sites a silly mistake.
- **Saying it works after reading code.** Voice studio, first version: "lots of things seem to be broken". Click it.
- **Passing the check, failing the eye.** Videos passed every rule and were "the worse thing i have ever seen": characters overlapped, stood still, or glided.
- **Tabs that switch between tools.** Turned down, and so was having no tabs at all: a tool's tabs are its own Overview, desk and makers; the tools themselves are in the side column (2026-12-25).
- **A pop-out menu inside a layered bar.** Its own z-index counts only inside that bar, so a new column covered it. After adding any fixed or sticky part, open every menu beside it (2026-12-25).
- **Hiding a problem with style.** Clutter needs fewer things, not nicer boxes.
- **Making him find things.** He couldn't find new features ("where have you added…?"). Say where, with the click path, and put them where he looks.
- **Losing a feature while moving it.** Compare the list of controls before and after.
- **Doing the agent's job by hand and calling it the app's.** Say who did what.
- **Rewriting a file while reading it.** One script emptied a history file. Append, or write a new file and swap.
- **Trusting a tool's summary of a licence.** One said MIT; it was GPL.
- **Styling `display` on something that can be `hidden`.** It comes back into view. One global rule fixes it.
- **Closing a file chooser closed the window.** `<input type=file>` sends `cancel`, which travels up to a dialog listening for Esc. Check `e.target`.
- **One shared frame for every pop-up.** Settings opened from the menu wiped what was being made. A window from outside needs a frame of its own above.
- **Shared listeners on a shared pop-up.** The second opening ran everything twice.
- **Menus that work in one browser.** Safari clips and focuses differently.
- **Tidying a page after it is drawn must happen before the screen is painted** (2026-12-26): in a MutationObserver's callback, not in a timer after it. A timer shows the untidied page for a moment at every redraw. Measure it frame by frame.
- **No styles on a bare tag such as `aside`** (2026-12-26): every later one inherits them; the left menu's style covered the workflow board. Name the thing.
- **What can't be changed says so where you try to change it**, with the way out as a button (2026-12-26).
- **Code called by an observer writes only what differs** (2026-12-27): putting a row where it already is, or writing the same number, counts as a change and calls it again, for ever. Nothing is seen but the computer works all the time.
- **Follow the test steps once before trusting them** (2026-12-27): the first run found several cases with unclear words and one real fault nobody had noticed.
- **A helper that sends and also redraws** (2026-12-26): used from code that runs while drawing, it never ends, and the page flickers. Keep "send" and "draw again" apart, redraw only after a change, and have a check that leaves each page alone and counts how often it is drawn.

## What he said was good
The opening symbols and the choice of looks; Connections' cards; tags as a dropdown; the Staging and film editor drop-down menus; "the left menu and the top menu … look kind of really good" (2026-12-17). When in doubt, start from those.
