# Basics: start, the left column, your data, backups

## Start it

![The Home page](../../static/graphics/guide/home.jpg)

Double-click **`start.command`** in Finder. The studio opens in your browser at **<http://pixelstudios.localhost:8765/>**. Any address ending in `.localhost` is your own Mac, so this needs no setup; `http://127.0.0.1:8765/` still works too. Pages have plain addresses you can bookmark: `/home`, `/inbox`, `/ideas`, `/all`, `/intro`, or a project and video (`/cinematic-nature/r-…`). The address and port are set in `src/main/resources/configs/server/server.json` (`host`, `port`).

**Short addresses by id (2026-12-21).** Everything made from now on (a picture, a sound, a video, a template, a project…) gets an id of its kind and 16 hex digits, like `img-3f9a0c1b7e2d4a56`, and addresses name it by that id, never by its name: a new project is at `/proj-…` (its videos at `/proj-…/r-…`), and a pop-up opened from a card adds `?popup=edit~img-…` (what was pressed, then the id). Picked tags go in the address by their ids too (`?filters=tags:tag-…`). Things made before keep their shorter ids, and addresses saved before, with names, still open.

Because the address changed (from `127.0.0.1`), the browser treats it as a new site: your theme and which boxes were open are asked for afresh once.
(The first time, macOS may block it: right-click → Open → Open.)

Or from Terminal:

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios" && ./run.sh --open
```

To stop it, close that Terminal window or press `Ctrl+C`.

**Needs:** Java 21 or newer and ffmpeg. Both are already on this Mac. Elsewhere, install a JDK 21 (for example `brew install openjdk@21`) and `brew install ffmpeg`. Your ffmpeg should be built with **drawtext**, **rubberband** and **libwebp**; the studio names any that are missing when it starts, and the rest of it works without them.

**On Windows (2026-12-24)** everything is the same, with these differences:

- **Start it** with a double-click on **`start.bat`**, or `run.bat --open` in a command window. An add-on on its own starts with the `start.bat` in its folder.
- **Install** Java and ffmpeg with `winget install EclipseAdoptium.Temurin.21.JDK` and `winget install ffmpeg`, then open a new window.
- **Shortcuts** use Ctrl for ⌘, Shift for ⇧ and Alt for ⌥; the pages show them that way.
- **Google Chrome** is used where the studio draws pages by itself, or Microsoft Edge when Chrome isn't there.
- **Text watermarks** offer Windows' own fonts. DIN Condensed and Chalkduster are Apple's and aren't offered.
- **Local models**: two of them use other programs on Windows. See **Local models → On Windows**.
- **SVG pictures shown to a model** need `rsvg-convert` (librsvg) on the PATH.

The first start (and the first start after the Java code changes) builds the app into `build/`, which takes a few seconds. There's nothing else to install: no libraries, no Maven.

Open the studio in **the browser where you're signed in to the video sites**, so they open with your account.

---

## The left column

![The left menu: Resources holds Concepts, Connections, Captions & hashtags and Watermarks](../../static/graphics/guide/left-menu.svg)

| Section | What's there |
|---|---|
| **Home** (no left-menu entry: click the **Pixel Studios** logo at the top) | The front page (it opens first): what the studio does, a few counts, and how to get started. **Take the tour** (or the **←** at the top left of any page) opens the intro page, `/intro`: the features with short clips, and **Start creating**. |
| **Resources → Concepts** | One page with a menu at the top: **AI Scripts** (video scripts written by an AI agent, waiting for you to read, change and turn into videos) and the **Idea Board** (notes for later: a title, text, links and pictures; pin, colour-tag, search, turn one into a video). AI Scripts and User's instructions need the *agent autopilot* add-on. |
| **Connections** (it was called Catalog; a picture in the left menu, above Library) | One page with a menu at the top: **Video** (the 17 built-in AI sites that make video from your words, plus your own), **Clipping** (sites that cut a long video into shorts), **Captions** (sites that caption a finished video), **Audio** (music and voice sites, and voice models on this Mac; your own audio files are in Catalog → Audios) , **Images** (image sites and image models on this Mac; your own pictures are in Catalog → Images) and **Scoring** (sites and models that score what a model made against what it was meant to show; listed only for now), and **AI agents** (the AI models Auto-pilot talks to, the *agent autopilot* add-on's; and **Semantic index**, the *semantic search* add-on's search by meaning). It opens on the part you used last. |
| **Resources → Branding** | One page with a menu at the top: **Hashtags** and **Captions** (texts you reuse) and **Watermarks** (your own). |
| **Catalog** (a word near the bottom, above **Workshop**, since 2026-12-27) | How scenes the studio makes look and move: templates, and the blocks they're made of; your audios, images and videos. Shared by every project. |
| **All generations** | Every video from every project, as cards in pages of 20 with a search: its thumbnail, where it is (script, in progress, built) and whether it's on Instagram and YouTube. Click a card to play it in the player on the right (or see that it isn't made yet); **✎** on a card edits the video and **📁** opens its project. |
| **Compiling** | The build queue as a page: the video (or single scene made on this Mac, with the scene's name) building now (its progress bar and what it's doing) and each one waiting, with its place in line, its project, when it was asked, a link to its editor and **Cancel**. It stays current while it's open. |
| **Auto-pilot** | Chat with an AI model you connect (Connections → AI agents) and it makes things in the studio for you: writes video documents, makes videos and projects, builds them, with the tools you allow. See [Auto-pilot](06-ai-scripts-and-auto-pilot.md#auto-pilot-chat-with-an-ai-model-that-makes-things). Needs the *agent autopilot* add-on. |
| **Projects** | Your projects. Each has one site, one shape and one look. Make new videos here. Projects without a folder sit at the top; the rest are grouped in **folders** (📁), which open and close like the groups. **Drag** a project to reorder it or to move it into a folder (drop it on the folder's name) or out of one (drop it among the top projects, or on *Drop here to take it out of its folder* at the bottom); drag a folder's name to reorder folders. Under the list, **＋** makes a new project and the **folder icon** a new folder; point at a folder's name for ✎ rename and × remove (its projects move to the top; nothing is deleted). You can also pick a folder in **Edit project → Folder**. Icon-only buttons show their name when you point at them. |
| **Dashboards → Instagram / YouTube** | Everything to do with that platform: an account menu at the top (as many accounts and channels as you like), connecting each one, what's ready to post, captions and titles, uploading, and stats. |
| **⚙ ▾ → How to use** (top right) | The guides, on a page of their own (no left menu): How to use (this guide), Connect Instagram, Clipping projects, Idea Board, AI Scripts and For AI agents (the `user-additional-features/agent autopilot/agents/` folder), switched with the row at the top, each as a header card and numbered chapters you open one at a time (a preview line under each title), with contents and search. **For AI agents** only hands the job over: a ready message for an AI agent such as Claude Code, **Copy this message** and **Copy the whole guide**. The guide itself is the `user-additional-features/agent autopilot/agents/` folder (the agent autopilot add-on): its `main.md` is the entry, and it points the agent to the one or two files its task needs (scripts, video JSON, connections, media, local models, the API…), plus the owner's instructions (`user-instructions.md` there) for every task. The **←** in the top bar takes you back to the page you were on. |

The **←** at the top left, before the app's name, goes back to the page you were on (like the browser's Back button). On the first page you open, it goes to the intro page.

Click a group's header (**Resources**, **Projects**, **Dashboards**) to fold it away or open it again. The studio remembers which ones you closed. A closed header still shows its count, and a small blue dot when the page you're on is inside it.

**Folders inside folders.** Project folders can hold folders of their own: (since 2026-12-21) the small **New folder** button beside **Create** has an **Inside** choice that makes a folder inside another, and the **Rename folder** and **Delete folder** buttons beside it rename or remove one (the folder rows no longer carry these buttons). Dragging a folder onto the **middle** of another puts it inside (onto its top or bottom edge puts it before or after), and dropping it on the strip at the bottom takes it back to the top level; a folder can't be dropped into itself or into one of its own folders. A folder shows how many projects are in it and in its sub-folders. Removing a folder moves what's in it (projects and folders) up one level; nothing is deleted. In **Edit project → Folder** and the project pickers a folder inside another reads *Space / Rockets*.

**☰** (top left, or `⌘\`) hides the whole left column to give the page more room, and brings it back. On a wide window the studio remembers your choice; on a narrow one the column floats over the page and closes by itself once you pick a page.

**Everything folds like a dropdown, and starts closed.** On most pages each box (**Videos in this project**, a project's crop, defaults and images, the groups in AI Scripts and the Idea Board, a scene's extra fields, guide chapters, and the groups in the left column) has an arrow in the accent colour: › closed, ⌄ open. Click the heading to open or fold it. What you open stays open while you're on the page; a new page starts with everything closed again.

**Videos load only when you ask.** Every video shows a **▶ Load video** button first, so opening a page never downloads a pile of videos. The last 6 you loaded stay loaded while you move around.

**Messages fade by themselves.** Error and warning boxes under the top bar disappear after about 8 seconds (they wait while your pointer is on them; ✕ closes one at once) and don't come back until something changes. Lasting problems stay visible where they matter: the left column says "⚠ reconnect needed" and the account's card shows it. Only "Pixel Studios isn't responding" stays until the studio answers again.

**⚙ ▾** (Settings, top right) is a small menu that shows just the names:
- **⚙ Site Settings…** (or ⌘⇧S, which also closes it; over a Workshop tool it opens above it, and what you were making is there when you close it): a pop-up with a search box and the categories on the left, each with its symbol and its pages under it, and the open page on the right with a line saying what it is for. Choices about looks (light or dark, text boxes, top tabs) show a small picture of each option (2026-12-26). Everything that is only on or off is a slider: green is on (2026-12-27). The search finds settings, pages and shortcuts. The categories: Appearance (light or dark, text boxes, top tabs, time precision, and whether the **?** buttons and hover labels show), Saving (autosave, and where your data and downloads live), Auto-pilot (its chat box and, in sub-sections, its Jobs, Permissions, Rules & prompts and Caps), Developer tools (Dev test studio, with test cases for the studio, 2026-12-27; and since 2026-12-24: Alt+Shift+click names what you click, Copy page state, Show errors on screen; only when the administrator allows it, see guide 14), Storage, and **Shortcuts** (every keyboard shortcut; press **?** on any page to open it): click ＋ Add key and press the keys to give a shortcut another or an extra key, ✕ removes one, ↺ puts the original back. Older description of the first rows: a pop-up with **Appearance** (◐ Auto follows your Mac's light or dark, the default; ☀ Light and ☾ Dark fix it; remembered in the browser), **Autosave** (Off, or after 30 s, 1 min (the default) or 5 min) and **Time precision** (0.1, 0.01 (the default) or 0.001 s), and **Storage** (**Open Storage…**: your data folder, the downloads inbox, extra folders to watch).
- **Colours** (2026-12-30; Site Settings → Appearance, right under Light or dark): the studio's colours. Pick a ready theme from its small picture (**Default**, **Forest**, **Sunset**, **Plum**, **Plain grey**; each has a light and a dark side, and Light or dark still picks the side). Open **Make your own** to pick a main colour, a background and the text colour; everything else is worked out from those three, and **More colours** (folded) lets you set the panels, lines, quieter text and a second colour yourself. Switch between **Light side** and **Dark side** to set both, and the preview shows the result before you save. If text would be hard to read (it needs 4.5 to 1 against what is behind it, and the main colour 3 to 1), a warning says so with a **Use the nearest readable colour** button. Success, warnings and errors always stay green, amber and red. Name it, **Save and use**, **Duplicate** or **Delete** it; **Back to default** puts the original colours back. Every change can be undone with ⌘Z. A theme changes the studio only, never how a video looks. Kept in this browser (a standalone add-on page on its own port keeps its own).
- **Top tabs** (2026-12-25; Site Settings → Appearance): how the row of tabs under a page's name looks. **Opening symbols** (the default): round symbols that slide open to their name when you point at them. **Symbols with names**: the name is always under its symbol. **Names only**: the original row of words. Kept in this browser.
- **Text boxes** (2026-12-24; Site Settings → Appearance): how the boxes you type in look on every page. **Quiet mix** is the default: dropdowns have a faint fill, text boxes a dotted underline, and a box shows when you point at one. The others are **Classic** (the original), **Plain until hover** and **Side bar**. Kept in this browser; search boxes never change.
- **Tick boxes** and **On/off sliders** (2026-12-27; Site Settings → Appearance): three looks each, picked from small pictures. Tick boxes: **Plain** (the browser's own, the default), **Soft square** or **Round tick**. Sliders: **Filled** (green, the default), **Slim** (a thin line with a big knob) or **With a mark** (a tick when on, a cross when off). A slider turns one thing on or off; a tick box picks things from a list. Kept in this browser.
- **Recently deleted…**: see **Recently deleted** below.
- **Export & import…**: a backup of your projects. See **Backups** below.

- **How to use**: opens this guide.

Point at anything in this menu to read what it does.

### Opening and closing everything

**⌘K** (Ctrl+K off a Mac; 2026-12-18), or **Settings → Go to…**, opens a box to jump anywhere: type a few letters of a page (Global instructions, Voice studio, Audio connections…), a project, a video or an action (Site Settings, Recently deleted, Create on this page, any shortcut's action), then ↑ ↓ and Enter. A Workshop add-on that isn't installed is listed too and says to contact the administrator. Its keys can be changed in Site Settings → Shortcuts. (2026-12-21) Clicking a section's name folds it open or shut (kept in this browser), and the ☆ on a row (or Alt+P on the lit row) pins it: pinned rows come first, in **Pinned**, every time the box opens. Typing still searches every section, folded or not.

**⌘K finds help answers too** (2026-12-31). Once you type something, a **Help** group shows last: the five "?" answers that match best, then **Show all N help answers**. Pick one and the answer opens inside the ⌘K box. **Back** goes back to the list with your words still typed. **Take me there** opens the place and lights up its **?**; for a place inside a video it uses the video you have open, and with none open it says in words where to go. **Read the guide** opens the part of this guide it comes from. The search is plain words, needs no network and keeps nothing; Help rows are never pinned.

**The ? box** (2026-12-31). Every **?** on the site opens the same kind of box: a **bold first line** that says what the thing is or does, up to three short points, and **More** (closed until you press it) with the rest, sometimes with a link to the guide. Point at a **?** to open it, click to keep it open, and press Esc or click elsewhere to close it (the focus goes back to the **?**). You can move the pointer into the box to read it or press **More**, and it stays; with the keyboard, Tab to **More** and press Enter. The box always stays on the screen, and a long one scrolls.

**⌘⇧E** closes every section on the page you're on (cards, clips, guide parts); when everything is closed it opens them all. A note says which it did. The left menu isn't touched.

### Undo and redo

**⌘Z** and **⇧⌘Z** (there are no buttons for them in the top bar) take back and redo your changes anywhere in the studio: renaming a video, its script, link or credit line, a clip's idea or description, moving a clip, adding a clip, starting a video or sending it back to script, making a video (while nothing has been downloaded for it), making or editing a project, its crop & formats, which accounts it posts to, moving projects and folders in the left menu, making, renaming or removing a folder, adding or editing your own site, editing, pinning or captioning an idea, and your custom sizes. Inside a text box ⌘Z first undoes the typing there, as usual.

- **Every undo and redo says what it did** in a small box at the bottom left, for example "↶ Undid: Renamed “Snow leopards” to “Snow leopards at dawn”". Point at ↶ or ↷ to see what it would do.
- **It never changes something out of sight.** If the change is on another page, the first press takes you there and says what it would do; press again to do it.
- **Deleting isn't an undo step** (videos, scenes, projects, ideas, pictures, sites…): the studio asks first, and what's deleted goes to **Recently deleted** (⚙ ▾), from where it's restored (see **Recently deleted** below). Uploads, posts, builds and exports can't be undone.
- The history is kept while the page is open (the last 100 steps) and starts empty when you reload.

### Saving

Small edits don't go to disk straight away: typing a video's title or script, a clip idea, a caption or YouTube title in a dashboard, pinning an idea, a picture caption, moving or adding a clip, ticking which accounts a project publishes to. The studio uses them at once, but saves them together, so the files and their kept versions aren't rewritten on every keystroke.

- **Save** (top right, or `⌘S`) shows how many changes are waiting, for example **Save (3)**, and turns into **Saved** once they're on disk.
- **Autosave** saves by itself once the oldest waiting change is that old. Turn it off in **⚙ ▾ → Autosave** if you'd rather only save by hand.
- **Real actions save everything first**: *Create & start making clips*, *Save script for later*, *Save idea*, saving a project or site, building, uploading, importing a clip, deleting anything.
- Stopping the studio normally (Ctrl+C, or closing its Terminal window) saves what's waiting. Only a crash or a forced quit loses unsaved edits.
- Downloads being picked up, uploads, sign-ins and stats are always saved straight away.

### Loading

The page doesn't load everything at once. It keeps a short outline (titles, states, counts) and asks the studio every 2 seconds only *what changed*. The answer is tiny when nothing did. A video's clips, script and captions load when you open it (or open its **Edit** box in a dashboard), and an idea's full notes load when you press **Show all**. Searching the Idea Board searches the full notes. Long lists show 50 videos with **Show more**, and video previews load only when they scroll into view. The page checks less often after 5 idle minutes, and not at all while its tab is hidden.

---

## Where your data lives

**Everything you make is kept in one folder, `user-data/`, and nowhere else.** The rest of this folder is the app. Back up or move `user-data/` and you have moved all your work. Delete it and the studio starts fresh with the example projects.

Inside it, things are grouped into a few folders, and each thing has its own small file:

```
user-data/
  settings/                        your choices
      settings.json                which folders to pick up downloads from, and other settings
      project-layout.json          how projects are grouped in the left menu
      layout.json                  a small marker: which folder layout this is ({"layout": 3})
  work/                            what you make
      projects/<project>.json      one file per project
      reels/<title>--<id>/         one folder per video
          reel.json                title, project, stage, clip order, build details
          script.md                its script (voiceover, on-screen text, notes), plain text
          clips/<clip>.json        one file per clip: its idea, status and which videos belong to it
          images/                  the pictures of its characters, places and things
          final.mp4                the finished video: every clip cropped, fitted and joined
          final--<format>.mp4      the same video in each of the project's other formats
      builds/queued/<video>.json   the build queue: one file per video waiting to be built (who, when asked);
                                   <video>--<clip>.json for one scene waiting to be made on this Mac
      builds/building/<video>.json the one being built (deleted once it's done; found again after a restart)
          publish/instagram/<account>.json   per Instagram account: its caption, upload state, link and stats
          publish/youtube/<channel>.json     per YouTube channel: title, description, tags, visibility, upload state, link, stats
      ideas/<idea>.json            one file per idea on the Idea Board
      agent-scripts/               scripts AI agents hand you (done/ and discarded/ inside)
      exports/                     exported clips and backups
      bin/<id>/                    Recently deleted: what you deleted, until you restore it or delete it for good
  branding/                        Branding in the left menu
      library/<item>.json          your captions and hashtags
      watermarks/<mark>.json       one file per watermark (pictures/ inside)
      watermark-folders.json       how watermarks are sorted into folders
  media/                           your files
      audio/<id>.json, audio/files/   music and voiceovers (Catalog → Audios)
      image-library/<id>.json      pictures in Catalog → Images
      videos/<id>.json, videos/files/   videos in Catalog → Videos (each MP4 with a still beside it)
      images/                      projects/ (pictures, 320 px), ideas/ (at most 1600 px), thumbs/, library/, project-images/<project>/ (a project's common images), lottie/ (saved animations) (never versioned)
  connections/                     Connections
      sites/<site>.json            one file per website or open API you added yourself
      site-marks/, site-settings/, site-usage/, site-icons/   watermark areas, start/end marks, settings, counts and icons per site
      local-models/<id>.json       locally hosted entries, with logs/ and tests/ (their last Test results)
  catalog/                         Catalog → Templates and the block pages
      blocks/, templates/          your own blocks and templates
      deliveries/                  your own dialogue deliveries
      voice-samples/               voice samples, their recordings in files/
      tags.json                    your tags on templates and blocks
  models/<name>/                   local models, one folder each (see Local models)
  downloads/                       inbox: set your browser to download here (see below)
  downloads/<site>/<title>--<id>/  the original downloads, by site, then by video
      <video title> - clip <n>.mp4   (renamed when picked up; the site's own file name is kept in the clip's record)
  accounts/instagram/<account>.json   one file per Instagram account: user ID, token, name (readable only by you, never versioned)
  accounts/youtube/<channel>.json     one file per YouTube channel: its sign-in, channel, name (readable only by you, never versioned)
  youtube-client.json              the Google Cloud app every channel signs in through (readable only by you, never versioned)
  versions/<file path>/<time>.json the last 20 earlier versions of every file above (not the connection files)
```

**Older user-data folders** (everything at the top: `projects/`, `reels/`, `images/`, `settings.json`…) are moved into these folders the first time the studio starts, and the paths saved inside their files are updated with them. Backups made before the move can still be brought back. `downloads/` stays where it was, so your browser's download folder keeps working.

**Layout 3 (2026-11-29): the same names everywhere.** The screen, the files and the folders now use the same names. On start, the studio moves the old folders by itself: `catalog/` (sites, marks, settings, usage, icons, local models) becomes `connections/`, `templates/` becomes `catalog/`, a video's `story/` folder becomes `images/`, and `media/images/story/` becomes `media/images/project-images/`. Files keep their names; only the folders change, and the paths saved inside records are updated with them. `settings/layout.json` says the move is done. Older names still work: old page addresses open the new pages, older records and backups are renamed when they're read.

- Every JSON file carries `"_v"` (format version) and `"_at"` (when it was written). Ids are random (`r-3f9a2c`, `c-k3f9q2`), so names never clash.
- Saving writes only the file that changed, and the old copy goes to `versions/` first. Get a version back by copying it over the file while the studio is stopped.
- A video's folders are named after its title when it is made, and keep that name even if you rename it.
- `.gitignore` keeps `user-data/` out of git.

**App files** (not your data): `src/main/java/pixelstudios/` (the server, in Java), `run.sh` and `start.command` (build and start), `src/main/resources/templates/` (the built-in templates and blocks), `static/` (the page), `user-additional-features/` (the add-ons, publishing and watermarks among them), `src/main/resources/seed/` (the example projects and captions copied in on first start), `src/main/resources/configs/options/` (the lists of suggested settings), `user-additional-features/locally hosted models/user-accessible-models/` (the hosts for local models, in that add-on), `src/main/resources/configs/` (the settings and built-in sites), `src/test/` (the test suite), this README and `user-additional-features/agent autopilot/agents/main.md`. `build/` holds the compiled app and can always be deleted.

---


**Local models** live in `user-data/models/`, one folder each (see **Local models**). Their Connections entries are in `user-data/connections/local-models/`, with each one's log and last Test result. Backups don't include models: they're big, and you can download them again.
- **Anything V3** (anime pictures with Draw Things, offline; set up by the "script generation" session) is connected (2026-11-30): Connections → Image based → Generation, on this Mac (port 9106). ✨ Generate can use it as a picture model on this Mac. A picture takes about 45 s.

## Lists in pages, with a search

**One way everywhere (2026-12-01, a clean-up of repeated code):** every list with filters (All generations, the dashboards, ideas, scripts, the catalog…) has the same one-line bar (filter chips, project, sort, search) and the same numbered pages (20 a page; the dashboards used "Show more" before). Every picker (an image, a sound, a template, a card, a video) searches the same way, so "-word" and "not word" leave things out in all of them; a video card picks its video from a one-choice list. One sound plays at a time across the whole studio: starting one stops the other.

Long lists come as cards, **20 to a page**, with **← Previous**, **Page n of N** (type one and press **Go**), **Next →**, and a **search box**: images (names and tags), audio (scene voices included), every page of the Catalog (lists in the Catalog and your files also have a **🏷 Filter by tag**, see **Tags: filtering every list in the Catalog**), a project's videos, All generations, and Recently deleted. Searching or changing a filter goes back to page 1.

**The tabs under the top bar are symbols (2026-12-25):** on every page with such a row (Videos, a project, a video, Connections, Auto-pilot, the Workshop's tools, the template editor, Studio packs and these guides), each tab is a round coloured symbol. Point at one and it opens to show its name; move away and it closes. The tab you are on stays open. With the keyboard, Tab to a symbol opens it too. Prefer the names always showing? Pick another look in **Site Settings → Appearance → Top tabs**.

**The row above a list (2026-12-18):** the search box first, then **Filters**, **Sort** and **Contents**, with **Create** on the right of the row and, on Projects, **New folder** as a small icon button right of it. A page with its folders or topics in a column on the left (Prompts, Watermarks) has **＋ New topic**, **＋ New header** or **＋ New folder** as the last button of that column (2026-12-27). **Back with a pop-up open** closes the pop-up and leaves you on the page (2026-12-27); with changes not saved it asks first, like Esc. Every page with Filters has a Sort (name A to Z or Z to A, newest or oldest; each page remembers its own). In the Filters pop-up, every filter that is on glows (like Semantic search), the badge counts them, and **Remove all filters** at the bottom turns them all off. **Contents** picks what each card shows (for example a movement's description, tags, movable parts, steps, who made it, 2D or 3D); the name always shows. Since 2026-12-19 **Contents** also has **Preview** on cards that show a picture or a player (images, videos, watermarks, a project's videos and All generations; untick it for a list of names) and **Created time** on every list (off until you tick it). The video cards of **All generations** and of a project's page have their own Contents too (preview, project, clips, status, buttons, created time). The count says "N results" on every page. A page with a row of tabs at its top (Image connections, All generations, the Connections pages) keeps that row pinned under the top bar as you scroll. Since 2026-12-19 (fifth round): a menu in Filters (Show, Status, Project, Size, Tag…) is a row like the other filters, its name and what it's set to, with its list opening under it (and a search box when it's long); All generations' **Project** menu works again; **Remove all filters** turns every filter off, one after the other; **Created** filters by when things were made (Any time, Today, Last 7 days, Last 30 days, Last 12 months, or Between dates) on every list whose things have a date; lists of videos and workflows call their state filter **Status** (Workflows has one for how the last run ended); and every Filters, Sort and Contents pop-up shows about 7 rows at a time, the rest scroll. A connections page's header names its area and task (Image generation connections, Video clipping connections…). Pointing at a **?** shows its words after a moment (clicking keeps them open). In **Site Settings**, an on/off setting (Workflows, Auto-rank, Semantic index…) is an **On | Off** choice like Hover labels' Show | Hide.

**Tags a tool gives by itself (2026-12-27).** In the Workshop, the tools' **Details** show from the start the tags the studio adds: first the general one, then the exact one. A blocky movement has *3d*, *blocky 3d*, *blocky movement*, *made* and its kind (*walk*); a drawing *2d* and *drawn*; a music bed *music bed*, its mood and *music*. They follow what you make, can't be taken off there, and stand before the tags you type. Things saved earlier keep the tags they had.

**The Catalog's sections (2026-12-27)** are pages in a second column beside the left menu, not a choice in Filters; see [the Catalog](05a-catalog-templates.md). A page with nothing to filter by has no Filters button. In the Library, your collections are still in Filters.

**Contents everywhere (2026-12-24):** every page that has Filters and Sort has Contents too (the Prompts pages, the idea board, Thumbnails, Smart overlays and Motion effects included). A page with a card list marks it `data-ct-page` and registers its parts with `cardFields`. The Page menus panel's reset button is **Restore defaults**.

**More filters, orders and card parts (2026-12-21):** **⚙ ▾ → Site Settings → Page menus** has an On | Off for every option of the **Filters**, **Sort** and **Contents** menus. The options the menus always had start on; the extra ones start off: filters for has tags, number of tags, description, name starts with, length, kind, shape, last changed, picture, made by and file size; orders for name A to Z and Z to A, newest, oldest, changed most recently, longest, shortest, most tags, largest file and shortest name; and card parts for id, last changed, file size, picture size and number of words. Each extra option shows on a page only when its things have what it uses (a length, tags…), and what you pick is kept per page. An extra filter or order turned off stops applying; a filter the menu always had stays in the menu while it is on, so you can still turn it off; turning a Contents part off takes it out of the menu (the cards keep it as you last ticked it). The **?** beside each heading says the same.

**Videos as cards with a player** (a project's **Videos in this project**, and **All generations**): each card shows the video's thumbnail (the YouTube thumbnail you chose, else a frame of the built video, else a placeholder picture). Click a card to play it in the **player** on the right (on a narrow window, above the list); a video not built yet says so there. Click it again, or **⏹ Stop**, to stop. Two small buttons on each card: **✎** edits the video, and **📁** (in All generations) opens its project. Posting is done in Dashboards.

## Small things that changed after the code review (2026-12-08, findings 46–51)

- **Compile's Details** stay open while the page redraws; the **writing desk** never brings back an old draft after ⌘S; **Replace all** puts in exactly what you typed (a `$` too); "Same as …" in a style's fields is no longer escaped twice; **Escape** closes a ⋮ menu; a refused move in the left menu goes back to where it was.
- **Websites open in their own tab** without a link back to the studio (Captions → *Export & open* opens the tab first and closes it if the export fails).
- **Open APIs' "see the site" links** (LottieFiles, Openverse, Wikimedia Commons) and LottieFiles' licence link and file hosts come from each add-on's own config files (`resources/configs/`), not the code.
- **Downloads from open APIs** (Openverse, Wikimedia Commons, LottieFiles, NASA) take only https addresses (or the API's own server) and never follow a redirect to this Mac or the home network.
- **Instagram**: when the connection drops while the post is being published, the error says it may already be up, so look on Instagram before posting again.
- **Builds**: cancelling a video that was queued again stops it. **Project import**: when an entry in `videos` is left out, the later videos keep their own choices, and an untitled one is named by its place in the file (the 4th entry is "Video 4", as the import's notes call it). **3D**: a refused picture removes the .glb it brought; old previews go after a day.
- **Film editor**: a frame name must be a real frame; export and save say which pieces were left out (⚠ "Left out 1 piece …").
- **Import** checks a file's size before reading it (videos 2 MB of text, projects 8 MB).
- **Names cut to length** (idea names in Recently deleted, imported names, copied scene names, downloaded video titles) never end half-way through an emoji.
- **HyperFrames** (the HTML renderer) is pinned to version 0.9.102 with a lock file, so a reinstall gets the same version.

## Small things that changed after the code review (2026-12-08, findings 28–45)

- **Enter in a pop-up's text or number box presses Save** (it used to press the first button, often Cancel). Boxes that use Enter themselves (tags, names that keep their pop-up open) are as before.
- **A video that can't be loaded** (the studio stopped, the Mac slept) says *couldn't be loaded* with **⟳ Retry**, instead of asking again and again in the background.
- **↶ Undo from another page** now goes to the very page of the change (a Connections sub-page too), and the next ↶ undoes it.
- **Voice cards** (a project's or video's Voices) show voices added meanwhile (by an agent, say) when you haven't changed the cards; your unsaved changes stay, and **Save voices** stays available after the page is drawn again.
- **A see-through picture's automatic crop** no longer redraws the page while you type, and shows no error when it can't crop.
- **＋ New movement → ＋ A step** adds one step (it added two or three after the form had been drawn a few times).
- **An SVG's own style** stays in that drawing: two characters exported with the same class names keep their own colours, and a gradient named in the style is found.
- **Shared drawing-desk packs** are cleaned like any SVG (no scripts, handlers or outside links; a viewBox is four numbers, else the problem is listed). A 3D character's spec takes only numbers for sliders and #rrggbb colours, and no markup. Numbers from LottieFiles, Openverse and Wikimedia Commons that aren't numbers are left out.
- **3D previews** let go of their graphics as soon as they close (Chrome keeps only about 16 at once), and a model's file is fetched once for the previews that redraw it.
- **Many waiting requests** (builds with wait, scenes rendering, voices or scores waiting their turn) no longer take every request thread: Save, Cancel and the page's own reading always get one.
- **Keyboard and screen readers:** Shift+Tab leaves the writing desk (Tab still types spaces); the long searchable dropdowns announce the highlighted choice; focus shows in the ⚙ menu, notes and tag boxes; light-theme status badges and the intro page's button are easier to read; the intro page's clips have controls and don't start by themselves when the Mac asks for reduced motion. With reduced motion on, the studio's own buttons and menus stop moving, but your scenes still play their movements in every preview.

## Recently deleted: restore, or delete for good

Deleting something in the studio doesn't remove it from your Mac at once: it moves to **⚙ ▾ → 🗑 Recently deleted…**. That covers videos (with their clips and downloads), single scenes, projects, ideas, pictures, audio, watermarks, your templates and blocks, and User's instructions; also (2026-12-02) caption and hashtag cards, video cards, local model entries, a clip's video when you attach a new one, a captioned version, a card's picture when you give it a new one, a built-in movement's ways and a changed built-in movable part; and (2026-12-08) a picture you remove from an idea, which goes back into its idea when you restore it. Also (code review 2026-12-08 #7–#9): your own websites and open APIs (Connections → Remove), one of the voice studio's own voices, a video's replaced thumbnail (↶ after changing a thumbnail brings the old one back from here), a watermark's replaced picture, the film editor's edit list when you start over, and a 3D model's old .glb and poster when it's remade. A removed video card comes back with its id, and the scenes that had it as their background get it back. A replaced file comes back as a file in its folder: link it again by hand if you want it back in use.

- **↺ Restore** puts it back where it was. A video comes back into its project, and a scene back into its video at its old place. A video whose project is also deleted needs its project restored first.
- **✕ Delete for good** removes it from your Mac. This can't be undone.
- **Several at once:** tick them (or **All**; Shift-click ticks a range), then use **↺ Restore n** or **✕ Delete n for good**. Search and the kind filter narrow the list. Each deleted thing is a **card** (its kind, name, when it was deleted, its size), 20 to a page: click a card to tick it, or use its **⋮** for **↺ Restore** or **✕ Delete for good**.
- Nothing is removed by itself: what's here stays until you restore it or delete it for good. It's kept in `user-data/work/bin/`.
- **What's in use can't be deleted** (code review 2026-12-08 #10): a Catalog sound, picture or variant that a template, block, project, video, scene, another picture's movements or a movement uses is refused, and the message lists where it's used; take it off those first. (A scene's own voice isn't counted: deleting it marks the scene's voice missing, and Compile makes it again.) Characters blocks used by a template's or scene's cast, and movements used by a variant, are checked the same way.

## Backups

![⚙ ▾ → Export & import…](../../static/graphics/guide/backup.jpg)

**⚙ ▾ → Export & import…** makes a backup zip in `user-data/work/exports/` (shown in Finder) and reads one back.

- **Export:** tick the projects (all, or some, grouped by folder). Each comes with its videos and their files, and (2026-12-08) with the Catalog things they use: every scene's voice and voice pieces, the sound effects, the music, and the Catalog videos and pictures its cards use. Untick **Videos and pictures too** for a small file with only the settings, scripts and texts. **The watermarks they use, your own sites, Captions & hashtags, your own templates and blocks, and your settings** come along unless you untick it.
- **Sign-ins of every connection** (your Instagram accounts, YouTube channels and the Google app) come along only if you tick it and choose a **passphrase** (at least 8 characters). They're sealed in the zip (AES-256), so the zip alone can't be read for them; keep the passphrase somewhere safe, as the studio can't get it back.
- **Import:** choose a backup. The studio shows what's in it first, and you tick what to add. It only **adds**: projects, videos, watermarks, sites, texts, voices, sounds, Catalog videos and pictures, and sign-ins already here are skipped, never replaced. Your settings and menu layout aren't changed; imported projects are added to the menu.
- **Export as one file** (2026-12-09): **⬇ Export as one file** beside a project's **Edit project**, and **⬇** on each video's card, make the same backup zip for just that project, or just that one video (with its project's own settings and pictures, so another Mac can make the project if it hasn't got it), named after it (`Pixel Studios – <name> <date>.zip`), with its pictures, voices, sounds and the Catalog things it uses, your templates and the watermarks it uses. Sign-ins never go in. Bring it back on the other Mac with **⚙ ▾ → Export & import → Import**: a project that's already there can still be ticked when the file has videos it lacks, and only those are added.

## Small fixes across the studio (2026-12-17)

- **The ? in the top bar** now says something on every page: what the page is for, or (on a Connections page) what the connection does and where its steps are.
- **＋ New video on Home** asks which project the video is for when you have more than one (the one you used last comes first). It used to open the first project in the list.
- **Search boxes** keep the cursor where it was while the list below changes: typing a space no longer moves it to the end.
- **Closing a pop-up stops its sound**: a sound or video playing in a pop-up (Catalog → Audios, for one) stops when the pop-up closes.
- **The blurred background** is now measured against the picture's width, so it looks the same on tall, wide and square videos. It used to be several times stronger than the setting said (about 6 times on a tall video). A video already made with a blurred background looks softer the next time its scenes are made; raise **Blur** in its 🏞 Background settings if you liked it stronger.
- **Pages that stay in view while you scroll** (the play area in Catalog → Templates, the Templates desk's parts and stage, the movement and cover maker panels) now stop below the top bar, and an empty heading line left over above some pages is gone.
