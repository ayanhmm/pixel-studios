# When strangers will open it

From the owner's story-planning app, which has a page anyone can visit. Pixel Studios runs only on its user's computer, but its intro page follows the same ideas.

## Front page
- It should be "eye catching to users" with "descriptions and screenshots of all the good features" (2026-11-18).
- Dark background with soft violet and blue glows; a pale version for light mode. A few faint coloured curves behind, never crossing text.
- The app's icon, its name, one sentence on what it is for, and **one action button that says what the person will do**: "Start writing", not "Open the app".
- Near the top: free, no account, private. The privacy words link to the privacy page.
- Real screenshots and short clips of each main feature, made with demo data. Remove one when the feature changes or it is no longer used.
- Same icon everywhere, made from one source.

## Start page (choose a project)
- Same look as the front page, with a way back to it.
- Cards with name, counts and last change. **Reads only a small summary**, never the whole project.
- Secondary actions (add a folder, import) are small links.

## Privacy page
- Short and plain: what is stored, where, what leaves the computer (ideally nothing), how to delete it.
- If it signs in to the user's own cloud storage, ask for the smallest permission and say what it can see.

## Addresses
- Real words: `/choose-story`, `/features`, `/privacy`. No file names, no `#` where a page will do.
- Proper pages and API routes. He first wanted one JavaScript page and later said "we no longer want that" (2026-12-24): "make sure this java website is properly divided into pages and apis".
- Back, Forward and Reload work on every view.

## Storage choices
- A folder on the user's computer, or their own cloud drive. Several folders allowed, add and remove.
- Say plainly which browsers can do it, and what to do in the others.

## Hosting
- Free static hosting if it can run without a server. Before hosting, tell him what others can see: all page code is public, so nothing secret goes into it.
- If the Java server is hosted one day: a sign-in at the request door, stricter rate limits, storage per user. The code is ready for that ([code-and-layout.md](code-and-layout.md)); don't build it before it's needed.
- Every outside address (sign-in id, feedback form, contact) comes from config.

## Feedback
- A small rating and comment form that costs nothing and needs no account. Its address is in config. Say that what is typed there is sent.

## Phone and small windows
- Public pages work at 375 px with no sideways scrolling. The app itself fits from 1024 px.

## The repository
- A front-page README with what it is, pictures, how to start it on Mac and Windows, licence and thanks. Details go into `docs/guide/`.
- Public from the first push means clean from the first commit: no names, keys, user data or computer paths, also in old commits.
- `LICENSE` and `NOTICE` list borrowed work.
