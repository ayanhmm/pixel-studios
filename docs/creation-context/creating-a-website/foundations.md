# Foundations: what every app stands on

## Free and private
- Free to build and free to run. No paid API, service or hosting is ever needed. If a free way exists, use it and don't lead with a paid one.
- One exception so far: a paid AI key the user adds themselves, inside Auto-pilot, behind caps and a "Never" switch.
- No accounts, tracking, analytics or ads. The makers never receive the user's data.
- Outside sites only through official ways: their API, or opening the site and letting the user click. No browser robots, no private APIs, no pasted cookies.
- Keep a list of outside services with what each gives, its licence and its limits.

## The user's data
- **Everything of the user's sits in a folder named `user-data`**, also inside an add-on or helper tool (`<add-on>/user-data/`). "i like all user data in folders named /user-data" (2026-12-02). Never `work/`, `recordings/` or the app's own folders.
- `user-data/` is git-ignored from the first commit. Tests never touch it.
- Plain JSON, **one small file per thing**, plus the media file it names. Readable, easy to back up, and a save writes only what changed.
- Group it by what it is: `settings`, `work`, `branding`, `media`, `catalog`, `connections`. Send every path through one place in the code.
- **One name everywhere:** what the screen calls a thing is its name in the API, the stored fields and the folder.
- A file is named once and never renamed. Renaming a thing changes its record, not its file. Give downloads a readable name when they arrive.
- Things the app ships (icons, built-in templates, examples) are **not** user data. Things the user adds are.
- What an agent proposes for the user's own work waits in a folder of its own until they accept it.
- Ids, not names, link things together, so a rename breaks nothing.

## Saving
- A visible Save button; ⌘S. "give a save button on screen so user can save according to his choice" (2026-11-21).
- Autosave is a setting (Off, 30 s, 1 min, 5 min after the last change), and a failed one shows a warning. It never saves while a pop-up is open.
- A cloud symbol shows the state: a tick when saved, **the same cloud with a cross** when not. No text under it; the details are in the hover label.
- Closing, reloading or leaving with unsaved work asks Save, Don't save or Keep editing. So do pop-ups.
- Many small changes become one save, not many requests.
- Write to a temporary file, then swap it in. Keep earlier versions.
- If two people or programs can change the same file, stamp each file, compare before writing, and merge line by line with yours, theirs and the result side by side.

## Nothing is lost
- Undo and redo for the whole app (⌘Z, ⇧⌘Z), saying what was undone.
- Deleting moves a thing to **Recently deleted**, where it can be restored or deleted for good, several at once.
- Deleting something in use **warns and says where**, then lets the user decide. What used it falls back to "none".
- **New defaults apply to new things only.** Changing a project's settings never changes what was already made from them.
- **Old data always opens.** Keep old fields, addresses and ids working, or migrate them once at start. "from now, we will also focus of keeping our code backward compatible" (2026-12-16).

## Memory and speed
- Load a thing when it is opened, let it go when it hasn't been used for a while.
- A list page loads outlines only. Pages of 20. Sound and video load when ▶ is pressed, one at a time.
- Don't read a big file on every request: keep an index, and a test that counts disk reads.
- Nothing slow (network, ffmpeg, a model) may hold the app's lock.
- Measure before a big change and compare after it.

## The stack
- **Backend: Java 21 with no libraries**: the JDK's HTTP server, a small JSON class, `javac` from `run.sh`. The owner looks for backend work, so clean Java matters to him.
- **Pages: plain HTML, CSS and JavaScript.** No framework, no build step. Split into proper pages and scripts by area, never one giant file.
- ffmpeg for sound and video. Helper programs in other languages live under `src/main/<language>/`.
- Storage is files. When a list grows too big for one file, SQLite is the next step; keep storage behind DAO classes so it can change.
- An address people can read: `http://<app>.localhost:<port>`. Pick a port no other app of his uses.
- Ask before adding any library. Prefer writing a simple thing ourselves.

## Windows as well as the Mac
- "all the features on this website should also be able to work on Windows with full capability" (2026-12-24).
- Everything that differs lives in a few small classes (`util/Computer`, `ProgramFinder`, `Desktop`, `PrivateFile`). Other code never checks the system itself.
- Every start script has a `.bat` twin. Anything only a Mac has gets another way on Windows.
- Pages are written once; words such as "Finder" and ⌘ are changed while serving.
- Test on a real Windows machine (GitHub has free ones) before saying it works. Watch for paths in ffmpeg filters, spaces in folder names and file locks.

## Safety
- The server listens on `127.0.0.1` only and checks the **Host and Origin** of every request (`src/main/java/pixelstudios/web/HttpDoor.java`), so another website can't call it.
- One door for all requests, with input checks, size limits, rate limits and one shape for errors.
- A limit that may stop real work (a 30-minute tool, a 32 MB body) **warns and offers choices** rather than refusing.
- Keys and tokens: entered by the user, stored in owner-only files, never shown again, never logged, never in exports unless sealed with a passphrase.
- Pasted SVG or code is cleaned and served without scripts. Files get plain ids; paths from a request are never trusted.
- Downloads refuse private network addresses and have a size limit.

## Other people's work
- Check the licence at its source, not in a summary. MIT and Apache may be bundled with their notice. **GPL only as a separate optional add-on** in its own folder.
- Only CC0, public domain and CC BY media by default. Keep licence, creator and source with each file; one click copies the credit.
- Credit on screen where the borrowed work is used, and in `NOTICE`. "can we also add similar credits if we use some other application's code" (2026-12-10).
- Don't copy a brand's designs or name. Our blocky characters are our own design for that reason.
