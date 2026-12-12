# Pixel Studios

A small website that runs only on your Mac. It brings your AI video sites (Kling, Seedance, PixVerse and 14 more, free or paid) into one place, and publishes the results to **Instagram Reels** and **YouTube** (Shorts and normal videos):

1. Write your idea once. Pixel Studios adds the project's fixed words around it, so every video in a project looks the same.
2. One click copies the full prompt and opens the video site. Paste it in, press Generate, then press Download.
3. Pixel Studios finds the new video by itself, checks which site it came from, and files it under that site and video. It cuts off the watermark strip and fits the clip to the project's shape: **vertical 9:16** (1080×1920) or **landscape 16:9** (1920×1080).
4. Join the clips into one video. Then, in **Dashboards**, upload it to Instagram and YouTube and follow its stats.

It's light: one small Java program (it keeps itself under 256 MB of memory and usually uses far less), plus ffmpeg for a few seconds while it crops or joins clips. On its own it installs nothing else and runs no AI on your Mac. If you choose, it can use free models you set up on this Mac in **Connections → Locally hosted**: voices (Goonj, Kokoro), word timing (Whisper), a picture model, background removal and a scene renderer (HyperFrames). Each one is optional and runs only while you use it.

---

## Start it

![The Home page](/guide/home.jpg)

Double-click **`start.command`** in Finder. The studio opens in your browser at **<http://pixelstudios.localhost:8765/>**. Any address ending in `.localhost` is your own Mac, so this needs no setup; `http://127.0.0.1:8765/` still works too. Pages have plain addresses you can bookmark: `/home`, `/inbox`, `/ideas`, `/all`, `/intro`, or a project and video (`/cinematic-nature/r-…`). The address and port are set in `src/main/resources/configs/server/server.json` (`host`, `port`).

Because the address changed (from `127.0.0.1`), the browser treats it as a new site: your theme and which boxes were open are asked for afresh once.
(The first time, macOS may block it: right-click → Open → Open.)

Or from Terminal:

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios" && ./run.sh --open
```

To stop it, close that Terminal window or press `Ctrl+C`.

**Needs:** Java 21 or newer and ffmpeg. Both are already on this Mac. Elsewhere, install a JDK 21 (for example `brew install openjdk@21`) and `brew install ffmpeg`.

The first start (and the first start after the Java code changes) builds the app into `build/`, which takes a few seconds. There's nothing else to install: no libraries, no Maven.

Open the studio in **the browser where you're signed in to the video sites**, so they open with your account.

---

## The left column

![The left menu: Resources holds Concepts, Connections, Captions & hashtags and Watermarks](/guide/left-menu.svg)

| Section | What's there |
|---|---|
| **Home** | The front page (it opens first, and the logo at the top leads back to it): what the studio does, a few counts, and how to get started. **Take the tour** (or the **←** at the top left of any page) opens the intro page, `/intro`: the features with short clips, and **Start creating**. |
| **Resources → Concepts** | One page with a menu at the top: **AI Scripts** (video scripts written by an AI agent, waiting for you to read, change and turn into videos) and the **Idea Board** (notes for later: a title, text, links and pictures; pin, colour-tag, search, turn one into a video). AI Scripts and User's instructions need the *agent autopilot* add-on. |
| **Resources → Connections** (it was called Catalog) | One page with a menu at the top: **Video** (the 17 built-in AI sites that make video from your words, plus your own), **Clipping** (sites that cut a long video into shorts), **Captions** (sites that caption a finished video), **Audio** (music and voice sites, and voice models on this Mac; your own audio files are in Catalog → Audios) , **Images** (image sites and image models on this Mac; your own pictures are in Catalog → Images) and **Scoring** (sites and models that score what a model made against what it was meant to show; listed only for now), and **AI agents** (the AI models Auto-pilot talks to; the *agent autopilot* add-on's). It opens on the part you used last. |
| **Resources → Branding** | One page with a menu at the top: **Hashtags** and **Captions** (texts you reuse) and **Watermarks** (your own). |
| **Resources → Catalog** | How scenes the studio makes look and move: templates, and the blocks they're made of; your audios, images and videos. Shared by every project. |
| **All generations** | Every video from every project, as cards in pages of 20 with a search: its thumbnail, where it is (script, in progress, built) and whether it's on Instagram and YouTube. Click a card to play it in the player on the right (or see that it isn't made yet); **✎** on a card edits the video and **📁** opens its project. |
| **Compiling** | The build queue as a page: the video (or single scene made on this Mac, marked 🎞 with its scene) building now (its progress bar and what it's doing) and each one waiting, with its place in line, its project, when it was asked, a link to its editor and **Cancel**. It stays current while it's open. |
| **Auto-pilot** | Chat with an AI model you connect (Connections → AI agents) and it makes things in the studio for you: writes video documents, makes videos and projects, builds them, with the tools you allow. See [Auto-pilot](#auto-pilot-chat-with-an-ai-model-that-makes-things). Needs the *agent autopilot* add-on. |
| **Projects** | Your projects. Each has one site, one shape and one look. Make new videos here. Projects without a folder sit at the top; the rest are grouped in **folders** (📁), which open and close like the groups. **Drag** a project to reorder it or to move it into a folder (drop it on the folder's name) or out of one (drop it among the top projects, or on *Drop here to take it out of its folder* at the bottom); drag a folder's name to reorder folders. Under the list, **＋** makes a new project and the **folder icon** a new folder; point at a folder's name for ✎ rename and × remove (its projects move to the top; nothing is deleted). You can also pick a folder in **Edit project → Folder**. Icon-only buttons show their name when you point at them. |
| **Dashboards → Instagram / YouTube** | Everything to do with that platform: an account menu at the top (as many accounts and channels as you like), connecting each one, what's ready to post, captions and titles, uploading, and stats. |
| **⚙ ▾ → How to use** (top right) | The guides, on a page of their own (no left menu): How to use (this guide), Connect Instagram, Clipping projects, Idea Board, AI Scripts and For AI agents (the `user-additional-features/agent autopilot/agents/` folder), switched with the row at the top, each as a header card and numbered chapters you open one at a time (a preview line under each title), with contents and search. **For AI agents** only hands the job over: a ready message for an AI agent such as Claude Code, **Copy this message** and **Copy the whole guide**. The guide itself is the `user-additional-features/agent autopilot/agents/` folder (the agent autopilot add-on): its `main.md` is the entry, and it points the agent to the one or two files its task needs (scripts, video JSON, connections, media, local models, the API…), plus the owner's instructions (`user-instructions.md` there) for every task. The **←** in the top bar takes you back to the page you were on. |

The **←** at the top left, before the app's name, goes back to the page you were on (like the browser's Back button). On the first page you open, it goes to the intro page.

Click a group's header (**Resources**, **Projects**, **Dashboards**) to fold it away or open it again. The studio remembers which ones you closed. A closed header still shows its count, and a small blue dot when the page you're on is inside it.

**Folders inside folders.** Project folders can hold folders of their own: a folder's **📁+** makes a folder inside it, and dragging a folder onto the **middle** of another puts it inside (onto its top or bottom edge puts it before or after). A folder shows how many projects are in it and in its sub-folders. Removing a folder moves what's in it (projects and folders) up one level; nothing is deleted. In **Edit project → Folder** and the project pickers a folder inside another reads *Space / Rockets*.

**☰** (top left, or `⌘\`) hides the whole left column to give the page more room, and brings it back. On a wide window the studio remembers your choice; on a narrow one the column floats over the page and closes by itself once you pick a page.

**Everything folds like a dropdown, and starts closed.** On most pages each box (**Videos in this project**, a project's crop, defaults and images, the groups in AI Scripts and the Idea Board, a scene's extra fields, guide chapters, and the groups in the left column) has an arrow in the accent colour: › closed, ⌄ open. Click the heading to open or fold it. What you open stays open while you're on the page; a new page starts with everything closed again.

**Videos load only when you ask.** Every video shows a **▶ Load video** button first, so opening a page never downloads a pile of videos. The last 6 you loaded stay loaded while you move around.

**Messages fade by themselves.** Error and warning boxes under the top bar disappear after about 8 seconds (they wait while your pointer is on them; ✕ closes one at once) and don't come back until something changes. Lasting problems stay visible where they matter: the left column says "⚠ reconnect needed" and the account's card shows it. Only "Pixel Studios isn't responding" stays until the studio answers again.

**⚙ ▾** (Settings, top right) is a small menu that shows just the names:
- **⚙ Site Settings…**: a pop-up with **Appearance** (◐ Auto follows your Mac's light or dark, the default; ☀ Light and ☾ Dark fix it; remembered in the browser), **Autosave** (Off, or after 30 s, 1 min (the default) or 5 min) and **Time precision** (0.1, 0.01 (the default) or 0.001 s).
- **Recently deleted…**: see **Recently deleted** below.
- **Storage…**: your data folder, the downloads inbox, extra folders to watch.
- **Export & import…**: a backup of your projects. See **Backups** below.

- **How to use**: opens this guide.

Point at anything in this menu to read what it does.

### Opening and closing everything

**⊟** in the top bar closes every section on the page you're on (cards, clips, guide parts); when everything is closed it shows **⊞**, which opens them all. The left menu isn't touched.

### Undo and redo

**↶** and **↷** next to **Save** (or **⌘Z** and **⇧⌘Z**) take back and redo your changes anywhere in the studio: renaming a video, its script, link or credit line, a clip's idea or description, moving a clip, adding a clip, starting a video or sending it back to script, making a video (while nothing has been downloaded for it), making or editing a project, its crop & formats, which accounts it posts to, moving projects and folders in the left menu, making, renaming or removing a folder, adding or editing your own site, editing, pinning or captioning an idea, and your custom sizes. Inside a text box ⌘Z first undoes the typing there, as usual.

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
  catalog/                         Catalog → Templates and Template blocks
      blocks/, templates/          your own blocks and templates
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

**App files** (not your data): `src/main/java/pixelstudios/` (the server, in Java), `run.sh` and `start.command` (build and start), `src/main/resources/templates/` (the built-in templates and blocks), `static/` (the page), `user-additional-features/` (the add-ons, publishing and watermarks among them), `src/main/resources/seed/` (the example projects and captions copied in on first start), `src/main/resources/configs/options/` (the lists of suggested settings), `src/main/python/model-hosts/` (the hosts for local models), `src/main/resources/configs/` (the settings and built-in sites), `src/test/` (the test suite), this README and `user-additional-features/agent autopilot/agents/main.md`. `build/` holds the compiled app and can always be deleted.

---


**Local models** live in `user-data/models/`, one folder each (see **Local models**). Their Connections entries are in `user-data/connections/local-models/`, with each one's log and last Test result. Backups don't include models: they're big, and you can download them again.
- **Anything V3** (anime pictures with Draw Things, offline; set up by the "script generation" session) is connected (2026-11-30): Connections → Image based → Generation, on this Mac (port 9106). ✨ Generate can use it as a picture model on this Mac. A picture takes about 45 s.

## Lists in pages, with a search

**One way everywhere (2026-12-01, a clean-up of repeated code):** every list with filters (All generations, the dashboards, ideas, scripts, the catalog…) has the same one-line bar (filter chips, project, sort, search) and the same numbered pages (20 a page; the dashboards used "Show more" before). Every picker (an image, a sound, a template, a card, a video) searches the same way, so "-word" and "not word" leave things out in all of them; a video card picks its video from a one-choice list. One sound plays at a time across the whole studio: starting one stops the other.

Long lists come as cards, **20 to a page**, with **← Previous**, **Page n of N** (type one and press **Go**), **Next →**, and a **search box**: images (names and tags), audio (scene voices included), Catalog → Templates and each tab of Template blocks (lists in the Catalog and your files also have a **🏷 Filter by tag**, see **Tags: filtering every list in the Catalog**), a project's videos, All generations, and Recently deleted. Searching or changing a filter goes back to page 1.

**Videos as cards with a player** (a project's **Videos in this project**, and **All generations**): each card shows the video's thumbnail (the YouTube thumbnail you chose, else a frame of the built video, else a placeholder picture). Click a card to play it in the **player** on the right (on a narrow window, above the list); a video not built yet says so there. Click it again, or **⏹ Stop**, to stop. Two small buttons on each card: **✎** edits the video, and **📁** (in All generations) opens its project. Posting is done in Dashboards.

## Small things that changed after the code review (2026-12-08, findings 46–51)

- **Compile's Details** stay open while the page redraws; the **writing desk** never brings back an old draft after ⌘S; **Replace all** puts in exactly what you typed (a `$` too); "Same as …" in a style's fields is no longer escaped twice; **Escape** closes a ⋮ menu; a refused move in the left menu goes back to where it was.
- **Websites open in their own tab** without a link back to the studio (Captions → *Export & open* opens the tab first and closes it if the export fails).
- **Open APIs' "see the site" links** (LottieFiles, Openverse, Wikimedia Commons) and LottieFiles' licence link and file hosts come from each add-on's own config files (`resources/configs/`), not the code.
- **Downloads from open APIs** (Openverse, Wikimedia Commons, LottieFiles) take only https addresses (or the API's own server) and never follow a redirect to this Mac or the home network.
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
- **Keyboard and screen readers:** Shift+Tab leaves the writing desk (Tab still types spaces); the long searchable dropdowns announce the highlighted choice; focus shows in the ⚙ menu, notes and tag boxes; light-theme status badges and the intro page's button are easier to read; the intro page's clips have controls and don't start by themselves when the Mac asks for reduced motion.

## Recently deleted: restore, or delete for good

Deleting something in the studio doesn't remove it from your Mac at once: it moves to **⚙ ▾ → 🗑 Recently deleted…**. That covers videos (with their clips and downloads), single scenes, projects, ideas, pictures, audio, watermarks, your templates and blocks, and User's instructions; also (2026-12-02) caption and hashtag cards, video cards, local model entries, a clip's video when you attach a new one, a captioned version, a card's picture when you give it a new one, a built-in movement's ways and a changed built-in movable part; and (2026-12-08) a picture you remove from an idea, which goes back into its idea when you restore it. Also (code review 2026-12-08 #7–#9): your own websites and open APIs (Connections → Remove), one of the voice studio's own voices, a video's replaced thumbnail (↶ after changing a thumbnail brings the old one back from here), a watermark's replaced picture, the film editor's edit list when you start over, and a 3D model's old .glb and poster when it's remade. A removed video card comes back with its id, and the scenes that had it as their background get it back. A replaced file comes back as a file in its folder: link it again by hand if you want it back in use.

- **↺ Restore** puts it back where it was. A video comes back into its project, and a scene back into its video at its old place. A video whose project is also deleted needs its project restored first.
- **✕ Delete for good** removes it from your Mac. This can't be undone.
- **Several at once:** tick them (or **All**; Shift-click ticks a range), then use **↺ Restore n** or **✕ Delete n for good**. Search and the kind filter narrow the list. Each deleted thing is a **card** (its kind, name, when it was deleted, its size), 20 to a page: click a card to tick it, or use its **⋮** for **↺ Restore** or **✕ Delete for good**.
- Nothing is removed by itself: what's here stays until you restore it or delete it for good. It's kept in `user-data/work/bin/`.
- **What's in use can't be deleted** (code review 2026-12-08 #10): a Catalog sound, picture or variant that a template, block, project, video, scene, another picture's movements or a movement uses is refused, and the message lists where it's used; take it off those first. (A scene's own voice isn't counted: deleting it marks the scene's voice missing, and Compile makes it again.) Characters blocks used by a template's or scene's cast, and movements used by a variant, are checked the same way.

## Backups

![⚙ ▾ → Export & import…](/guide/backup.jpg)

**⚙ ▾ → Export & import…** makes a backup zip in `user-data/work/exports/` (shown in Finder) and reads one back.

- **Export:** tick the projects (all, or some, grouped by folder). Each comes with its videos and their files, and (2026-12-08) with the Catalog things they use: every scene's voice and voice pieces, the sound effects, the music, and the Catalog videos and pictures its cards use. Untick **Videos and pictures too** for a small file with only the settings, scripts and texts. **The watermarks they use, your own sites, Captions & hashtags, your own templates and blocks, and your settings** come along unless you untick it.
- **Sign-ins of every connection** (your Instagram accounts, YouTube channels and the Google app) come along only if you tick it and choose a **passphrase** (at least 8 characters). They're sealed in the zip (AES-256), so the zip alone can't be read for them; keep the passphrase somewhere safe, as the studio can't get it back.
- **Import:** choose a backup. The studio shows what's in it first, and you tick what to add. It only **adds**: projects, videos, watermarks, sites, texts, voices, sounds, Catalog videos and pictures, and sign-ins already here are skipped, never replaced. Your settings and menu layout aren't changed; imported projects are added to the menu.
- **Export as one file** (2026-12-09): **⬇ Export as one file** beside a project's **Edit project**, and **⬇** on each video's card, make the same backup zip for just that project, or just that one video (with its project's own settings and pictures, so another Mac can make the project if it hasn't got it), named after it (`Pixel Studios – <name> <date>.zip`), with its pictures, voices, sounds and the Catalog things it uses, your templates and the watermarks it uses. Sign-ins never go in. Bring it back on the other Mac with **⚙ ▾ → Export & import → Import**: a project that's already there can still be ticked when the file has videos it lacks, and only those are added.

## Connections: sites, your files and local models

**Resources → Connections** (2026-11-29) has three tabs along the top, **Video based**, **Image based** and **Audio based**, and each has its sections as tabs under it, plain like a project's tabs (2026-11-30; they remember the one you last opened):

| Tab | Its sections | Address |
|---|---|---|
| **Video based** | **Generation** (AI sites that make video from your words, 17 built in, plus yours), **Clipping** (sites that cut a long video into shorts: see **Clipping projects**), **Renderers** (2026-11-30: tools that turn a described scene into a video: 13 built-in renderer websites and open APIs, such as Shotstack, Creatomate, JSON2Video, Remotion and Kapwing templates, plus **Locally hosted** renderers such as **HyperFrames**), **Scoring** (scorers for videos), **Background removal** (removers for videos: websites and open APIs that take a clip's background away) | `/connections/video/generation`, `…/video/clipping`, `…/video/renderers`, `…/video/scoring`, `…/video/background-removal` |
| **Image based** | **Generation** (sites and **Locally hosted** models that make pictures; your own pictures, Wikimedia Commons and LottieFiles are in Catalog → Images), **Scoring** (scorers for pictures), **Background removal** (removers for pictures, such as **Apple Vision** on this Mac) | `/connections/image/generation`, `…/image/scoring`, `…/image/background-removal` |
| **Audio based** | **Generation** (sites to find or make audio, and **Locally hosted** voices and music makers; your own audio files and Openverse are in Catalog → Audios), **Captions** (sites that caption a finished video, and **Locally hosted** word-timing models), **Scoring** (scorers for sounds, such as Audiobox Aesthetics) | `/connections/audio/generation`, `…/audio/captions`, `…/audio/scoring` |

**Generators and renderers are apart** (2026-11-30): a generator makes video from words (Kling, Veo…); a renderer turns a described scene (a template, a JSON timeline, HTML or code) into a video (HyperFrames on this Mac, which draws the studio's own scenes, and renderer websites such as Shotstack). Renderers have their own sub-tab; a project can still be made on one (Edit project → Video generation lists the generators, then **Renderer websites** and **On this Mac**). The built-in renderers are config files (`sites/render/`, see **Config files** below), each checked on its own pricing page on 2026-11-30, with their logos (from each site's own address; Leonardo, Rendi, Revideo and Motion Canvas show a letter where no usable logo was found).

Scoring and background removal are listed per kind of file: each scorer or remover **works on** pictures, videos or sounds (a built-in one by its config file, see below; your own one by **Works on** when you add it with **＋**; a locally hosted one by **Works on** in its form). Catalog → ✎ Edit only offers the ones for that kind of file: a picture's Accuracy score lists picture scorers, and Remove background lists picture removers. Older addresses (`/connections/video`, `/connections/scoring`, `/sites`…) still open the matching section. Each page has **Instructions ?** at the top (this guide), and **＋** to add your own website or open API (a **Type** choice).

Every site and every locally hosted model shows as a card: click one to open it in a pop-up (a site: its limit, usage and watermark areas; a local model: tabs along the top, **Overview** (start or stop it, its folder and languages), **Test**, **Log**, **Settings** (edit it, copy its folder's path, watermark areas for a renderer) and **Remove**).

Every page lists its sites in separate groups: **Your websites** (ones you added, kept in `user-data/connections/sites/`), **Built-in websites** (from the config files, below), **Open APIs** (free services the studio or a model can call, built in and your own) and **Locally hosted**. Click a site's card for its pop-up: notes, limit and how much is used, where its downloads are recognised from, the projects that use it, and its watermark areas and start/end marks. Built-in sites show their own logo where one could be had (a few block automated downloads, so they show their first letter; set your own icon by clicking the logo in its pop-up).

**Testing an open API:** an open API's pop-up has a **Test** section, like a local model's: **▶ Test** asks it a small question (its **Test address**, a short search) and shows whether it **works**, its answer code, how long it took, the kind and size of what came back, and the first few lines. Its card shows the last result (*✓ answered in 300 ms*, or *✕ didn't answer*). Only the result is kept. When you add your own open API, give it a **Test address** (optional; empty = its address).

**Locally hosted** lists tools and models running on your own Mac. The role you give one decides which page it's on: voices and music in **Audio based → Generation**, word timing in **Audio based → Captions**, image makers in **Image based → Generation**, renderers and the rest in **Video based → Generation**; scorers and background removers in the **Scoring** or **Background removal** section of what they **work on** (pictures when not said). Its title has its own **Instructions ?**, for the **Local models** guide.

**Scoring** collects the places that can judge a generation, for later: nothing is wired to projects or videos yet. Each built-in one says what it scores (**Images:** CLIPScore, VQAScore, ImageReward, PickScore, HPSv2; **Video:** the VBench leaderboard, VideoScore 2; **Audio:** Audiobox Aesthetics) and whether it was running when last checked (2026-11-28; many free demo pages on Hugging Face break now and then). **Open APIs:** a public Hugging Face Space (a Gradio app) also answers its own free API with no account: its page's **Use via API** link at the bottom lists the calls (for example with the `gradio_client` Python package); it's listed under **Open APIs** as **Hugging Face Spaces API**. Add your own with **＋**, or a scorer on this Mac under **Locally hosted** (role **Scorer**).

**Video based → Background removal** (`/connections/video/background-removal`) lists places that take a video's background away (checked 2026-11-29): websites **Kapwing**, **CapCut**, **VEED**, **Media.io**, **Cutout.pro**, **VideoBGRemover**, **FlexClip** and **Canva** (Pro; it replaced Unscreen, which shut down in December 2025), and open APIs on Hugging Face: **BiRefNet Video Background Removal** (MIT), **Remove Video Background (InSPyReNet)** and **MatAnyone** (non-commercial only). None is free and unlimited without a watermark: each is a trial, a short preview, a few credits, or paid. The studio lists them for now; it doesn't remove a catalog video's background itself yet.

**Image based → Background removal** (`/connections/image/background-removal`) lists the ways to cut a picture's subject out, so a photo works as a prop (things and characters need no background: see **Props need no background**):
- **On this Mac (best):** a **Background remover** under **Locally hosted**, such as **Apple Vision** (built into macOS 14 and later: nothing to download, about 0.4 s a picture, your pictures never leave the Mac). Its **Test** cuts a sample apple out and shows the result on a checkerboard. Setting it up: **Local models → Background remover: Apple Vision**.
- **Websites:** remove.bg, Photoroom, Clipdrop, Adobe Express, Pixlr, Erase.bg, Removal.ai, Fotor, Picsart, Canva (Pro), and a remover that runs in your own browser (the picture stays on your Mac). Most give a free smaller result and charge for full resolution; each card says.
- **Open APIs:** free Hugging Face Spaces running open models: **BiRefNet** (the most accurate, MIT), **Background Removal** (BiRefNet), **RemBG** (rembg's models), **BRIA RMBG 2.0** (very good, but non-commercial only: not for monetised videos) and **Video background removal**. Each has a **Test** (it checks the Space is running). They're free demos: they can be slow, busy or offline.

## Config files: Connections sites and outside addresses

Every address outside your Mac that the app uses is in a config file, never in the code. The studio's are in **`src/main/resources/configs/`** (its `README.md` says what is where): `server/server.json` (the host and port) and the **catalog of sites**, one file each, `sites/<category>/<id>.json`:

```json
{
  "id": "kling",
  "name": "Kling",
  "url": "https://app.klingai.com/global/",
  "freePlan": "About 66 free credits a day … watermark.",
  "plan": "free + paid",
  "order": 90,
  "kind": "video",
  "type": "website"
}
```

All the fields (download domains, an open API's Test address, the default limit and watermark areas, …) are explained in `sites/README.md` beside them. An add-on keeps its own in `<its folder>/resources/configs/`, e.g. the open APIs' cards and addresses, and Instagram's and YouTube's API and sign-in addresses in their publishing folders; the studio's wins over an add-on's. To change one without touching the app's files, copy it to the same path under `user-data/configs/` (an add-on's under `user-data/configs/addons/<its path>/`). Restart Pixel Studios after a change.

The built-in open APIs: Openverse (audio), Wikimedia Commons, LottieFiles and Openverse images (images), and the Hugging Face Spaces API (scoring); their files are in the **open apis** add-on.

The 17 built-in sites: Kling, Seedance (Dreamina), PixVerse, Hailuo (MiniMax), Google Flow (Veo), Google Vids, Wan (Alibaba), Vidu, Krea, Leonardo, Pika, Luma Dream Machine, Runway, Higgsfield, Grok Imagine, Meta AI, Hedra.

![Connections: one page, a menu at the top for its kinds](/guide/catalog.jpg)

![A site's pop-up: its limit, how much is used, and where its watermark is](/guide/site-popup.jpg)

**Connections** shows each site as a small card with its logo (kept with the app in `static/site-logos/`, or with its open API's folder), its plan and how much of its limit is used. Click a card to open the site in a pop-up: its notes, **Limit**, where downloads are recognised from, which projects use it, and its watermark marks. Click its icon to give it your own picture (**↺ icon** goes back to its logo; yours are kept in `user-data/connections/site-icons/`).

**Limits:** every site has a limit, like *6 a day* or *2 a week*, so you know when to stop and switch sites. Defaults are estimates from each free plan (`limits` in its config file); change one in the site's pop-up if you pay for more (**Use the default** goes back; 0 = no limit; yours are kept in `user-data/connections/site-settings/`). Everything that arrives from a site counts (videos, captioned versions, pictures); **− / +** correct the count for things made outside the studio, and **Already used … Set** sets it to a number you type (uses on another device, or before you started), so the limit counts them. The counts stay current by themselves: a download that arrives, or an hour or day going by, shows within half a minute, on the cards and in an open pop-up. Day and month counts start at midnight and on the 1st; hour and week counts are the last 60 minutes and 7 days. At the limit, its card turns red and **Copy prompt & open** asks before going on.

**Watermark marks:** each video site's pop-up shows where it puts its watermark on downloads, drawn on a picture: drag an area to move it and its corner to resize it, **+ Add an area**, × removes one. The tabs above the picture are the shapes: **All shapes** is used for every shape, and when a site puts its watermark elsewhere on, say, landscape downloads, pick **16:9** and press **Give this shape its own** to mark it there (a dot shows on that tab; **↺ Same as all shapes** forgets it). Crop boxes show the areas for the downloaded clip's shape; then **Save** (**Use the default** forgets yours). **When in the video** lists the parts of a site's videos with a mark on the whole picture: an intro logo, an end card, or a logo that flashes in the middle. Add one per time it shows (**+ Add a time**), each **from … to … s**, counted **from the start** or **before the end** (2 to 0 before the end = the last 2 s). New clips from that site are trimmed or cut there by default. Researched in November 2026: only CapCut has one (its Ending clip, about 2 s); for the others the mark is constant (cropped, not cut) or unknown, and each site's **?** says which.

**Adding your own site, free or paid:** **Connections → Video** (or **Clipping**) **→ ＋**, choose its **Type** (a website, or an open API) and its **kind**: video or clipping. Once saved it shows under **Your websites** (or **Open APIs**) on the page for its kind (a clipping site in Clipping), and the studio takes you there. Give it a name and the address of the page where you make videos, and choose its **plan** (free, free + paid, or paid). A paid site works exactly like a free one; you just pay on the site itself. It's saved in `user-data/connections/sites/`. The "extra download domains" box is only needed when a site serves its videos from a different domain than its address (see below). The free-plan notes come from late-2026 review sites; free plans change often, so check each site.

---

## Projects: one site, one shape, one look

Three examples come built in: Cinematic Nature (Kling), Anime Shorts (Seedance) and Funny Animals (PixVerse). A project holds:

- **Picture.** **Edit project → Choose a picture…** (or click the project's circle on its page). JPEG, PNG, HEIC from an iPhone, WebP or GIF; it's resized to 320 px and kept in `user-data/media/images/projects/`. It replaces the coloured dot in the left column. Without one, the project shows its first letter in its colour. Only project pictures are yours to set: the studio's own logo and the pictures for Home, All generations and the Idea Board are part of the app (in `static/`), not your data.
- **Task and site.** First choose the **task**, video generation (AI sites make video from your words) or video clipping (cut shorts out of long videos); then the **Site** list shows only the sites for that task.
- **Shape.** **Vertical 9:16** goes to Instagram Reels, and to YouTube as a Short (if 3 minutes or less) or a normal video (if longer). **Landscape 16:9** goes to YouTube as a normal video. Changing the shape applies when each video is built again.
- **Style words before and after every prompt.** Keep these the same and every video in the project shares a look. You only type the idea, like "a fox crossing a frozen river".
- **Crop & formats** (it was called "Watermark crop"). What to cut off each edge, so the site's watermark (often in a bottom corner) disappears. **Drag the box**: its edges and corners resize it, the middle moves it, and everything in red is cut off (the numbers beside it stay in step and can be typed too). **▶ Show a clip behind** loads one of the project's downloaded clips under the box so you can see where the watermark sits. Without **Lock shape** the box cuts at most 40% per edge, and the clip is then filled back out to the project's shape, so cut as little as you can.
  - **Lock shape** keeps the box in the version's shape (9:16, 16:9, 1:1 or 4:5) while you drag it, so exactly what you frame is what's kept and nothing more is cut when it's fitted.
  - **Versions, for posting in other shapes.** **+ Add another version** adds a crop for another place you post, with its own name, box and lock; up to 4. Pick what it's for: Instagram (Reel, Story, portrait or square post), YouTube (Short, video), TikTok, Facebook (Reel, feed post, square post), X, LinkedIn, Pinterest (pin 2:3, video), Snapchat, or a plain shape (9:16, 16:9, 1:1, 4:5, 2:3, 4:3). Its name follows the choice unless you typed your own. The choices sit in groups that open and close (Instagram, YouTube, TikTok, …, **Your sizes**, Plain shapes). At the end, **+ Add a custom size…** saves your own size (a name, and a width and height in pixels: even numbers from 64 to 4096) under **Your sizes**, for every project; **×** removes one from the list (versions already using it keep their size). A version in a custom size is made at exactly that size. **Build** also makes the finished video in each one: the video's page lists them under **Other versions** (Open ↗, ⬇ Export). Posting from the dashboards uses the main crop, the project's own shape. A version added after a video was built shows there as *Not made yet* until you **Rebuild**.
  - It's in **Edit project → Crop & formats**, and in its own folding box on the project's page, with **Save crop**.
  - **When cropping happens.** Clips are kept only as they were downloaded. The crop is applied when you press **Build**: every clip is cropped, fitted to the shape and joined in one go, straight from the originals, so no cropped copy of a clip is ever saved. A changed crop or shape therefore applies at the next Build (the page says when a video needs rebuilding).
  - **Where your watermarks sit in a template** (2026-12-04): a template of yours → **📐 Layers → Watermark** places them inside its scenes (position, size, see-through, in front of or behind characters; hide). A scene made with it has them drawn in, so Build doesn't stamp them again, and **Compile** makes it again after a watermark changes; in a video's other crop shapes they are cut with the picture. Templates that don't set it behave as before. Without the add-on the layer says watermarks cannot connect, and what was set is kept.
  - **Your own watermarks.** (The **watermarks add-on**: see **Add-ons**.) Under the crop boxes, **Your watermarks** stamps your own marks on the video at Build, after the crop. **+ Add a watermark…** adds one you made in **Resources → Watermarks** (grouped by its folders); add several if you like. Click a watermark (in the list or on the picture) to pick it: only the picked one shows its controls and can be dragged. Each starts at its own place for this shape; change its **Size**, **Opacity** and place (the nine arrows, or drag it on the picture) for this project only, and **↺** puts it back at its own place. × takes it off. They're drawn on the crop box as they will look.
  - **Watermark areas.** Where the project's site puts its watermark is shaded and marked “watermark” on every crop box, so you can see what to cut away. Set or correct them per site in **Connections → the site → Watermark areas**.
- **The New / Edit project box** is split into folding sections (Basics, Task and site, Crop & formats, Publish to, Instagram, YouTube), all closed at first; open the one you need. A required field in a closed section opens it when you press Save.
- **Instagram caption template** and **YouTube title, description, tags, visibility, category**, the **AI-content disclosure** and **made for kids**. `{title}` becomes the video's title and `{script}` its script. Each video starts from these; you can change any of them for one video in its dashboard.

> Some free plans' terms don't allow removing their watermark. Read the site's terms before you post cropped clips, especially if your page earns money.

---

## Clipping projects: shorts cut from long videos

A **clipping project** is built on a site from **Connections → Clipping** instead of an AI generator. Each of its videos is one short cut from **one long video**.

- **Making the project** (**+ New project**, or **Make a project** on a clipping site): instead of style words it asks for:
  - **Where the long videos come from**: a channel, playlist or collection link.
  - **Credit line**, for example `Footage: NASA (public domain)`. Put `{credit}` in the caption and YouTube description templates to add it to every post.
  - **Target length** of each short, in seconds.
- **Making a video** in it asks for the **long video's link**, its **credit line**, and the **moments to cut**, one per line. Write a timestamp when you know it (`about 12:30–13:05: the booster lands`), or describe the moment (`timestamp: find it — the crowd cheering`).
- Each moment becomes one clip. **Copy & open** copies the source link, the moment and the target length, and opens the clipping site. Paste the link there, make the clip, and download it: it's picked up and filed like any other download. If a site's downloads come from another address and stay *waiting*, use **📎** (add a file).
- The video's page shows the long video's link (with **Open ↗**) and its credit, both editable.

**Only clip what you're allowed to.** Reposting other people's videos (podcasts, TV, films, sports, music videos, creators' uploads) breaks copyright and the platforms' rules unless you have permission. Safe sources: your own videos, **public-domain** footage (most US government footage such as NASA's, public-domain films and newsreels on the Internet Archive), and **Creative Commons** licences that allow changes (CC BY, CC BY-SA; not "NoDerivatives", and be careful with "NonCommercial" on a monetised channel). Always credit the source. NASA also asks that its footage isn't used to suggest NASA endorses you.

**About the free plans:** every clipping site's free plan adds a watermark, limits quality, or keeps clips for only a few days, and their APIs are all paid, so the studio only opens them for you. A built-in clipping tool (captions, cuts, reframing on your Mac) is planned next; see `docs/research/clipping-tools.md`.

## Making a video

![How a video is made: you write, copy and generate; the studio picks it up, builds and posts](/guide/how-a-video-is-made.svg)

The video's page is laid out like an editor:

![The video page: script on the left, the monitor in the middle, the tabs on the right, the scenes along the bottom](/guide/video-editor.svg)

![The same page with a built video](/guide/video-editor.jpg)

- **Top bar:** ← back to the project, the **title** (click to edit), its phase, 📥 📂, **⤓ Import** and **⤒ Export** (below), 📝, and **🎬 Compile** (joins the ready scenes into the finished video, with their voices, music, crop and watermarks, through the **build queue**; it's what the guide calls **Build**), or **Start making clips** for a script.
- **The player's buttons** (under the video, beside ✂ crop and ⬇ export): **▶ Build this scene** (draws it from its template, pictures and words and makes it on this Mac; for scenes the studio makes), **📋 Copy scene instructions** (everything needed to make it, for an AI model or agent), **📎 Import a video file** (the clip's video from your Mac), **⑂ Split this scene** in two, **🗑 Delete this clip** (asks first in a pop-up; it goes to Recently deleted), and **⏱ Trim, speed & sound** (opens the clip's trim, speed, cuts and sound under the video). Then press **🎬 Compile**.
- **⧉ Duplicate this scene** (2026-11-30, among the player's buttons): a copy right after it with everything it shows: its idea, words, pictures, its template and that template's own settings for the scene, each character's and thing's size and place, layers, morphs, variants, SFX, elements, background, watermark choice and voice pick (2026-12-08: before, the scene's own template settings and cast were left out). Not copied: its made video, crop and trims, and its made voice. Its name is the first one's plus “(copy)”.
- **A scene's own template** (2026-11-30): **✎ Change the template for this scene only…** opens **the same editor as a template's page** (one shared editor, so the two never drift apart): its parts, **👥 Cast**, **📐 Layers** and **🔊 SFX** on the left, this scene's own pictures and words on the screen, the chosen part on the right. It starts as the template; whatever you change is for this scene only, and a part changed here says **this scene**. In a scene, 📐 Layers also has **👁** (hide a picture here), and 🔊 SFX can pin a sound to **any word of its narration**. **Save for this scene** keeps only what differs from the template (its parts and settings, its own cast, its own sounds, its layers); **↺ All as the template** undoes it all. The Scene tab says what was changed here.
- **Any number of characters and things** (2026-11-30): a template's Cast takes up to 20 characters and 30 things, and a scene's **Images** tab has **＋ Character** and **＋ Thing**: a scene may have more characters than its template shows (more than 3 are spread evenly and drawn a little smaller); place each in the Layers tab.
- **Left, the monitor:** the picked clip with its crop and the player's buttons (above), or the finished video. When the clip's scene has a voice, the voice plays with the video, in step (0.15 s after the clip's start, as at Build), pausing and jumping with it.
- **Right, the clip:** the picked scene ("Scene 2 of 5"), or the finished video: its name, ← → and state, and **tabs along the top**: **Idea** (with your note and who and what is in this scene), **Scene** (its narration, words on screen, camera, length, template: its **Template** list shows only this video's and its project's templates, and its **?** says to add more first in **Components → Templates** or on the project's page), **Images**, **🎙 Voice**, **Prompt that's copied** (scenes made on a site) and **Clip details** (how and when it was made, and where its video came from).
- **Below, the video's tabs** (2026-11-28; they were on the right and on the left):
  - **🎞 Scenes:** one card per clip in order, with a frame of its video, its length and a coloured edge for its state (green ready, amber waiting, red error). Click a card to work on it, **drag it** to change the order, **＋ Add clip** adds one, and **🎬 Final video** shows the finished video.
  - **📝 Script:** the script on a page of its own (and the long video's link and credit, for clipping), **⑂ Split into clips**, **⛶ Writing desk** and **Delete video**. A video that is only a script opens on this tab.
  - **✍️ Writing desk** (⛶): the script full screen, for writing by hand. A toolbar inserts **＋ Scene** (a scene heading where the cursor is; every scene is then numbered again in order), **VO:** (a voiceover line), **On-screen:** (big words), **Visual:** (what's shown in the scene; not spoken), **⏸ Pause** (`[pause 0.6]`), an **🎭 Emotion** at the start of a line (expressive voices) **--- Split** (where ⑂ Split into clips cuts the script into clips; it changes nothing else) and **😀 Emoji** (a small palette of common ones; ⌃⌘Space opens all of the Mac's). On the left, the **Scenes** outline: each scene with its words and about how many seconds it takes to say (a `# Notes` heading shows greyed as **Notes**, not spoken); click one to jump to it. At the top, the words, characters and about how long the whole script takes to say, as you type. Only what's spoken counts: scene headings, **On-screen:** and **Visual:** lines, `---` and everything under a `# Notes` heading (sources, credits) are left out. **🔍** (⌘F) finds and replaces, **A− A+** change the text size, **abc✓** turns spellcheck on or off (quieter for Hindi). The page is set in a clean font that suits Hindi and English, and each part has its own look: scene headings as headings, **VO:**, **On-screen:** and **Visual:** as small coloured labels (a Visual: line in italics) (on-screen words in a bold display face), emotions in italics, pauses as small grey tags and split lines as a dashed rule. That's only how it looks: the script itself stays plain text, so prompts get none of it. What you type is kept on this Mac until you save it, so closing by mistake loses nothing (it offers to bring it back); **⌘S** or **Save** saves it to the video. **↶ ↷** (or ⌘Z and ⇧⌘Z) undo and redo, typing and every button alike.
  - **Setup** (it was called Voice & style): **🎙 Voice** (language, voice, voice made, voice model), **Subtitles** (the narration shown on the video as it's spoken), and **Visuals** (template, camera, how scenes are made, the music's mood and the template's music (sound)), with one **Save**. Its **Template** list shows this project's own templates; under **Others**, **＋ Add custom template…** opens a pop-up of every template (with a search) to choose another for this video.
  - **Branding:** **Crop & watermark** (for the whole video: while it's open, the monitor shows the crop box), **Captions** and **YouTube thumbnail** (opening these two shows the finished video).
  - **Sub-tabs (2026-11-29):** the sections of the Setup, Branding, Components and Publish tabs (and of a project's tabs, like Default settings) are a row of small tabs at the top, like a scene's BG tab: click one to show it; the one you picked stays picked while you work.
  - **Components** (one sub-tab per part): **Templates** (the templates this video's scenes can use, next to the project's: **＋ Add templates** opens a pop-up with a tick for each, ✕ takes one off, then **Save**), **Videos** (videos from Catalog → Videos its scenes can play behind them in their BG tab, next to the project's: **＋ Add videos**, ✕, **Save**), **🎵 Background music** (one track that plays through the whole video, quietly in the background, looped if it's shorter: pick a track from your music, ▶ to listen, its volume (12% to start), fade in and fade out; mixed in when you compile the video), **Audio** (music and voiceovers) and **Images** (its characters, places and things: **＋ From your images** adds one of your images from Catalog → Images, its kind taken from its tags *character*, *place* or *thing*, else a thing; or add one by name and give it a picture).
    - **⇪ Add to project** (2026-12-08): on a video's own card (Images, Videos, BG Elements) the ⇪ button moves the card into the project's Components (it leaves the video's). It keeps its id, so this video's scenes go on using it; an image card's own picture moves into the project's folder. If the project already has a card of that name, it asks each time: **Use the project's** (this video's scenes switch to the project's card and the video's goes to Recently deleted) or **Keep both** (the moved one becomes *Name (2)*). Refused when the video keeps its own frozen copy of that kind.
  - **Publish.**

**When something doesn't work** (a save, an upload, a Compile): a red box near the top says what went wrong for 5 seconds (or until ×), and the alert bar keeps the recent ones.

**The Compiling page** has two parts (sub-tabs): **Ongoing** (what's building and waiting, with Cancel) and **Failed** (each compile that stopped since the studio started: the video, when, the step it stopped at, such as *Generate “Sea”* or *Compass: scene*, and the reason; **Open** goes to the video, **✕** takes it off the list).

**Compile makes what's missing first.** Before it joins the build queue, it first generates the cards the video needs (see **Cards**), then **🎬 Compile** checks every scene and, for the scenes the studio makes on this Mac (made *from a template*), makes what's missing or out of date: a **voice** for a scene with words and no voice, or whose words changed since its voice was made; then the **scene** itself, when it isn't made yet or what it's drawn from changed since (its pictures and their morphs, template, words, subtitles, length). Scenes that haven't changed are kept as they are. If something would be missing, it asks first and lists it (a scene with no template, pictures missing, a scene made on a video site that isn't downloaded yet: those are left out), with **Compile anyway** or **Cancel**. While it makes them, the final video shows **Getting ready: making scenes** with each step (*Making the voice of Clip 2 (2 of 5)…*, *Rendering Clip 3…*), and the Compiling page shows it too; **Cancel** stops after the voice or scene being made (what's made is kept). If one can't be made, it stops and says which. Scenes made before 2026-11-29 don't have a record of what they were made from, so the first Compile makes them once more (this is also what removes subtitles from scenes made before Subtitles was turned off). A page left open while the studio was updated says so at the top, with **Reload**.

**Compile and the build queue:** pressing **🎬 Compile** (once its scenes are ready) puts the video in the **build queue** and takes you to the **Final video** (right). One video is built at a time, in the order you pressed Compile, and **you can keep working while it builds** (editing, other videos, downloads arriving). While it waits, the Final video says so and its place (**Waiting in the build queue**, *2nd in line*). The **⏳** in the top bar appears while anything is building or waiting (*Building 1 · 2 waiting*): click it for the list, each with how far it is, a link to it and **Cancel**. **Cancel** (there or on the Final video) takes a waiting video out of line, or stops the one building; either way its finished video stays as it was. Pressing Compile again on a waiting video doesn't add it twice; on the one building, it's built again after (it may have changed). A video you edit while it builds still gets the new build, marked out of date (*compile again for the changes*). If the studio is stopped in the middle of a build, that build starts again first when the studio starts.

**One scene goes through the same queue** (2026-12-03): a scene made on this Mac (its **▶**, an agent's render request, or Compile's *making scenes*) takes its place in the build queue and waits its turn, so a scene is never rendered while a video is building (two heavy jobs at once on the Mac). Scenes go **ahead of waiting videos** (they're short and you're waiting on them): a scene starts as soon as the job under way finishes, which is never stopped for it. It shows on the Compiling page and in ⏳ as the video's name with **🎞 scene 3** (or the scene's name): *3rd in line* while it waits, then *making the scene* with a bar that follows the time it should take. **Cancel** takes a waiting scene out of line (it isn't made), and since 2026-12-08 also **stops a scene being made** at once: nothing is saved and its video stays as it was. The scene's own **Clip details** tab has the same **✕ Cancel build** while it waits or is made. A scene's place in line is dropped if the studio is stopped (no one is waiting for it any more): press ▶ again. The queue is a folder, one small file per waiting video: `user-data/work/builds/queued/`, moved to `building/` while it builds and deleted once it's finished.

Once its turn comes, the Final video shows a **progress bar** while it's made, with what it's doing now (for example *Scene 2 of 5: trimming, cropping, watermark and sound (9.5 of 37.3 s made)*) and how many steps are done. Open **Details** for every step: each scene (✓ done, … being made, ○ waiting, or – left out, with why: left out in the editor, or no video yet), **Sound and finishing** (the voices, music and background music mixed in; the file made ready to post), and each other format the project makes. If it stops, it says where and why.

**A new video from JSON:** the **New video** pop-up (＋ beside Edit project) has tabs along its top: **Set it up** (the form) and **Import from JSON**, which opens **Paste JSON**, **JSON file**, **Another video** (a copy of another video's setup, images and scenes) and **Format**. **Check** says what it will make (the new video, its scenes and images, its settings) and lists every problem with its fix, checked against this project; **Import** makes it and opens it. `"stage": "script"` in the JSON parks it as a script.

**What the import formats know** (2026-11-30): a **video document** can carry cards with ✨ Generate settings (`gen`), scenes naming cards by name or id, a background kept from the scene before (`bg.same`), and a scene's own template changes (`overrides` and `template_settings`, including its transition). A **project document**'s `project` can also have `audios` (its Components → Audio, by name or id) and `instructions` (its own user instructions: title, text, topic, on or off). Each import pop-up's **Format** tab lists every field with what it does.

**Cards to generate, in a document:** a video document's characters, places, things and video cards can carry their **✨ Generate** settings (`gen`), and its scenes can name those cards (by name, or by an id the document gives them) before they have a file: Compile then generates them first. Export keeps them (see `video-format.json`; its example has a card and a video card made this way). A project document's common cards can carry `gen` too.

**⤓ Import: a whole video from JSON.** The **⤓** in the top bar opens a pop-up with tabs along its top:
- **Paste JSON:** paste a video as JSON, for example one an AI agent wrote (give it the format: **Format** tab → **Copy the format**), or one you exported.
- **JSON file:** choose a `.json` file.
- **Another video:** load another video's setup, images and scenes (they go into this video's scenes in order).
- **Plain script:** paste a script; each paragraph (a blank line between) becomes a scene, spoken as its narration.
- **Format:** every field a video can have, its type and what it does (the same as `/video-format.json`), with **Copy the format** and **Copy an example**.

A scene in a document can have up to 20 characters and 30 things, its **layers** (`images.layers`: where each picture ends up, turned, see-through, in front or behind, hidden) and who speaks it (`voice_pick`: one of the project's voices by name, `same` for the scene before's, or empty for the default) (2026-11-30).

Choose how its **Scenes** go in (into this video's scenes in order, or by their id when it came from an export, and the rest added; or all added after this video's scenes), and whether to **remove this video's scenes the JSON doesn't have** (they go to Recently deleted). Then press **Check**: nothing changes yet. It says what will change (settings, images added or changed, scenes changed, new or removed), and lists **every problem** with what will be done about it, a choice where there's more than one: a picture that isn't in your images (pick the nearest one, add the image without a picture, or leave it out), a template or sound with a misspelt name (use the nearest one, or leave it out), a name in a scene that isn't one of the video's images (add it as a new one, or leave it out), more things or characters than a scene can have, a length or a field out of range, a part it doesn't know. Fields left out of the JSON stay as they are; a scene's **images**, when given, replace its pictures as a whole. Press **Import** to put it in; **↶ Undo** puts the video back as it was (images it added stay, as images of the video). A picture a scene uses that isn't one of the video's or project's images yet is added to the video's images, so its Images tab offers it.

**The check sees what the import will do** (code review 2026-12-08 #24–#26): a file's own video settings (its template, Components → Elements, video cards, voices) are put on a copy of the video before its scenes are checked, as the import puts them on first, so the check doesn't ask about elements or videos the file itself adds. Names in any script are compared by their own letters: a Hindi name no longer matches every other name without Latin letters. A file with more than 40 video cards keeps the first 40, with a note, and the rest of its settings (it used to lose them all).

**⤒ Export** gives the whole video as JSON (title, script, setup, templates, background music and audio, captions, crop and watermark, its images and every scene with all its fields), with **Copy** and **Download**. Pictures and sounds are named by their name (or their id when another has the same name). Import it into another video, keep it, or give it to an AI agent to change and give back.

**⑂ Split** (in the clip's panel) splits a scene into two clips: its idea is split at the sentence nearest the middle, you move text between the two boxes, and the second becomes a new clip right after it (its video, if any, stays with the first).

**Images: characters, places and things** (every video): **Components → Images** keeps a video's **characters, places and things** for continuity: each with a picture and a short description of how it looks. A project can keep **common** ones too (its page → **Images**, with **＋ From your images** too): every video in it shows them in Components → Images and can tick them on its clips, next to its own. (There's no 📖 Story button or story switch any more: every video works this way.) Each has three buttons: **📁** uploads a picture from your Mac, **🖼** opens your images in a pop-up to choose one (search, tag filter; ones tagged with its kind first), and **🎨** makes it on an image website from Connections: the prompt (from its name, description and the project's style words) is copied, the site opens, and the next picture you download from that site is used. On each clip, its **Images** tab (and **BG** for the place) picks who and what is in it, and their descriptions are added to its prompt, so they look the same in every clip. (The older **In this scene** ticks in the Idea tab are gone since 2026-11-29: what was ticked was moved into each scene's Images on start, where that scene had none of that kind yet.) Pictures are kept in the video's folder (`images/`); a project's common ones in `user-data/media/images/project-images/<project>/`.

![A video's images: its characters and places](/guide/editor-story.jpg)

![The crop box: what's kept, what's cut off, and where the watermarks are](/guide/crop-box.svg)

![The Crop & watermark tab: the box on the video, the controls beside it](/guide/editor-crop.jpg)

![Dragging the crop box on the video, then hiding it with 👁](/guide/crop-on-the-video.mp4)

**Crop & watermark on the video itself:** with **Branding → Crop & watermark** open, the monitor shows a clip of this video with the video's crop box, the site's watermark areas and your watermarks on it: drag the box, click a watermark to pick it and drag it. The tab holds only the controls (whose crop, the numbers, ⌖ Site's marks, your watermarks). **👁** at the top right of the monitor hides or shows everything drawn over the video, so you can watch it as it is; the choice is remembered.

**⑂ Split into clips** (above the script) splits the script into parts, one clip each: it starts at blank lines (or each sentence, for one paragraph), and you move the splits by putting a line with only `---` between parts. The parts become new clips after the ones there, or the ideas of the clips there in order (more are added if needed). The script itself stays as it is.

### Scenes and Voice & style (a video's Setup)

Getting videos ready to be made by the studio itself, with a voice and a template, alongside video sites:

- **Each scene** (a clip) has, in its Clip tab → **Scene**: the **narration** (the words spoken in it, in Hindi, English or Hinglish: Hindi in Devanagari, English in English letters), **on-screen text**, a **camera** move (slow push-in, pan left…), a **length** hint, and how it's **made**: on the project's video site (as now), from a template, as a custom scene written by Claude, or on another video site. Its characters, places and things are the **In this scene** buttons.
- **Each video** has a **Voice & style** tab: language, voice, words on the video (on or off), template, music mood, and the default maker and camera for its scenes. Anything left empty is the project's.
- **Each project** sets them for all its videos in **Default settings → Voice & style**. Anything that needn't be decided ahead can stay **None: decided when it's made** (language, voice, words on the video, template, music mood, camera): whatever makes the video then chooses. Scenes are made on the project's video site unless you choose otherwise.
- The camera move is also added to the prompt copied to a video site.
- The lists are suggestions; you can type your own voice, template, mood or camera move. Voices are made on this Mac by a voice model (Connections → Audio → Locally hosted), and scenes by the studio's own renderer (**▶ Generate on this Mac**): these settings are what they use.
- **AI Scripts** carry all of this: each scene with its narration, characters, places, things, text, camera, length and maker; the video's voice & style; and its characters, places and things with their descriptions. Open a script to change any of it. **Create** makes the video with it all: the characters, places and things become its images (names the project already has are used from there).

## Templates: how scenes the studio makes look and move

**Resources → Catalog** is shared by every project. Its menu along the top has four tabs: **Templates**, **Audios**, **Images** (they were Custom audios and Custom images) and **Videos** (backgrounds that move, below). **Templates** has four sub-tabs under it (2026-11-30): **Templates**, **Template blocks** (they were Motion Instructions), **Movements** and **Movable aspects**. **Template blocks** holds every **block**, with a tab along its top for each kind (**Layouts**, **Backgrounds**, **Characters**, **Things**, **Big text**, **Captions**, **Camera**, **Transitions** and **Sound**), like AI Scripts' folders per project: open a folder to see its blocks as cards, yours first. The pages are at `/catalog/templates`, `/catalog/motion-instructions`, `/catalog/audios`, `/catalog/images` and `/catalog/videos`; older links (`/templates/character`, `/templates/images`…) still open them.

- **A block** is a style and a move, never a picture. For example, a background block makes the place picture slowly zoom in or pan, and a character block slides a character in and lets it gently bob. The pictures come from each scene's characters, places and things. **Click a card** to play it in a sample scene in the **play area** on the right of the page (on a narrow window, at the top); click it again, or **⏹ Stop**, to stop it. Only one plays at a time, and nothing is built or played until you click. A card's **⋮** opens it to see or change it (**✎ Edit** / **👁 Open**), duplicates or deletes it. The cards themselves carry no previews, so the page stays light.
- **Built-in blocks and templates come with the studio** (the `src/main/resources/templates/` folder in the app, one file each) and can't be changed. **⧉ Duplicate** one to make your own, with its own settings (speed, colours, font, size, position, volume). Yours are kept in `user-data/catalog/`.
- **A block of your own** (2026-11-30): **＋** on a kind's tab of Template blocks makes a new block of that kind, starting from any of its blocks (or **⧉ Duplicate**). Besides its name, note and settings, a background, character, things, big text, camera or transition block of yours can have **a movement of its own**: CSS keyframes (presets: rise in, pop, swing, float, pulse, spin in, blur in, fade out, zoom out, shake, or your own; only transform, translate, rotate, scale, opacity and filter), how long it lasts, when it starts (after a few seconds, or timed to end with the scene), easing, and whether it loops. It plays in the preview as you change it, and runs on top of what the block does already, in every scene that uses it.
- **A template** picks one block from each kind, and can set those blocks' settings for itself, so the same "Slow zoom in" can be slow in one template and quick in another. Click a template to open it on its own page (redesigned 2026-11-30, laid out like the clips editor: **Parts** on the left, each with its block and badges for own settings, a block of yours or one with its own movement; the **stage** in the middle, playing **the whole template** or **the chosen part only**; and on the right tabs for **the part** (its blocks as cards to pick from, **Turn this part off**, **⧉ Make my own block from it**, **✎ Edit this block** for yours, **↺** its own settings, every setting of it for this template, and its instruction), **What it needs**, and **Note & instructions**). Its **Instructions** are exactly what a renderer or an AI model follows, each block's instruction with this template's values (for example "the place picture … scales smoothly from 100% to 112% of its size over 6 seconds, ease-in-out").
- **What it needs** is worked out from its blocks: how many characters (from its layout), a place picture (from its background), on-screen text (needed by "Text only" layouts, not shown by "No big text").
- **Setting What it needs yourself** (2026-11-30): on a template of yours, **What it needs** has a choice for each part: **Characters** (Auto, None, or 1 to 20), **A place picture** and **On-screen text** (Auto, needed, optional or not used). **Auto** keeps what its blocks say. What you set is what scenes are checked against, what agents read, and how many characters a scene draws. A built-in template shows it read-only (duplicate it to set your own).
- **The template page's bottom tabs** (2026-11-30): **What it needs**, **Note**, **Instructions** and **Used by** (the projects that use it, with links) are tabs along the bottom of the page, like a video's settings under the clips editor; the right side shows only the chosen part.
- **🎭 Staging: Cast, Layers and Element-wise in one part** (2026-12-08, latest; replaces the separate 👥 Cast and 📐 Layers parts below, whose settings repeated each other): the template editor's left has one **🎭 Staging** part with three tabs. **👥 Cast**: how many **Characters** and **Things**, and **Things not placed**. **📐 Layers**: where each one ends up and which is in front (drag on the screen, ↑ ↓, Across, Raised/Down, Height/Width, Turned, Seen), and, for a character or thing, **Visibility**: a button ("Shows 19 of 20 parts ▾") opening a searchable tick-list, 10 rows tall like the site's other long dropdowns, where unticking a part hides it there. **◎ Element-wise**: pick one in **Showing**, then two tabs, each setting in one place only: **⇄ Motion** (where it goes over time: *When it comes in, which way it looks* = Comes in after, Faces, Talks; *How it comes in and goes out*; *Moving across the frame*) and **↻ Moves** (✦ *Looks & moves* for a thing: what its body does: its usual way of moving (block), movements all through the scene, movements only while it comes in, goes out or moves across, and **⚡ Actions**). The old Where tab is gone: place, size, turn and see-through are in Layers. A scene's template pop-up has the same Staging part. Nothing saved changed: old templates and scenes play the same.
  - **Actions start at clearer moments** (2026-12-08): each action reads *Movement · **Starts** [moment] · plus [ ] s*, and the moments are grouped: **This character / This thing** first (**When its previous action ends** or **starts**, when it starts coming in, is fully in, starts or stops moving across, starts going out, its earlier actions' start and end), then **The scene**, **Its words**, then **Character 2**, **Thing 1**… each with its own moments and **when each of its actions starts or ends**, and variant changes. A new action after the first starts **when its previous action ends**. An action's end is when its movement has played once (its longest step, with delay and phase). SFX can follow an action's end too.
  - **Deleting a character or thing** (2026-12-08): in **📐 Layers**, each character and thing row has a **🗑** (big text, captions and the watermark don't). It asks first (*Delete Character 2? Its place, Visibility, motion, moves and actions go with it, and the characters after it move up one*), then takes it out: **👥 Cast**'s count goes down, **◎ Element-wise**'s Showing list, its tabs and Visibility follow, and the ones after it move up (Character 3 becomes Character 2, with everything set for it). Anything that started at a moment of the deleted one (another's action, a sound, the camera, a voice piece) now starts **when the scene starts**, its seconds kept, and the message says how many. **↶ Undo the delete** brings back the last one; nothing is kept until **Save** (closing without saving drops it all). In a scene's ✎ pop-up the scene's own pictures move up the same way; its 🖼 Picture tab is locked (🔒) until you save, since a picture changed there is saved at once. The studio checks again on every save, so nothing is ever left pointing at a character or thing that isn't there.
- **A scene's pictures and background live in its template pop-up** (2026-12-08): the clip editor's Images and BG tabs are now parts of the scene's ✎ template pop-up (Backgrounds → 🖼 This scene's; Staging → Element-wise → 🖼 Picture), for scenes made here from a template. Nothing stored changed. See *Where these are now* under Images in one scene.
- **3D movements play as on a drawn character** (code review 2026-12-08): keys that start after 0 start from rest and come back to the first at the end, each key's ease (steady, smooth, speeding up, slowing down, snap, overshoot, ease) takes it to the next, and **x** / **y** follow amount and mirror. Of your 3D movements, *Jalwa collar step*, *Radhe throws the cigarette* and *Sultan wrestling step* use snap or overshoot, so they now snap and overshoot. A legs "swing" step (sideways on a 3D character) no longer counts as walking.
- **Big 3D models:** a scene's renderer takes 20 MB in all. Adding a model that's too big for it says so (it still previews); making a scene with too much in it says why instead of "Connection reset".
- **Look round a 3D preview** (2026-12-10): every live 3D preview turns both ways, so you can see something from above or below too. See **3D objects** below.
- **3D makers** (2026-12-09; since 2026-12-10 reached from Catalog → Images → Add images → **Make a 3D model**, with **Draw a prop** to build one from basic shapes, and the **Pixel Studios 3D character maker** moved in beside them): add-ons that live inside the 3D player, in `user-additional-features/3d player/user-accessible-features/`, each its own folder with its own README, tests and licence note; take one away and only its buttons go. **🎞 Make a movement** (movement maker) makes walk, run, jump, dodge roll, crouch-walk, sword swing, hit reaction and idle breathing (BoneDry, MIT) and, since 2026-12-11, raise a hand, wave, point, nod or shake the head, clap, bow, sit down and stand up, turn, shrug, reach and pick up, or **Pose it yourself** (any body parts, a start and an end angle each) from sliders, tries it on one of your 3D characters, and saves it as an ordinary 3D movement; it also imports a rigged `.glb` clip and brings eight ready clips (`m3d-clip-…`). **🧱 Make a prop** (prop maker, our own code: sword, shield, bow, spear, mace, gada, wheel, pillar, throne, crown, lamp; a new prop is a new recipe file) saves a 3D thing. The optional **Sculta prop maker** (GPL-3.0, kept apart: goblet, cogwheel, arched window, trident, vase) adds a second engine to the same form; **if the studio is ever shared or sold, leave that folder out or share under the GPL with source**. See the 3D player's README.
- **Ornaments** (2026-12-11): put any of your saved 3D props on a 3D character. In the **3D character maker**, open the **Ornaments** tab, press **＋ Add ornament** and pick a prop. Choose where it goes (head, face, neck, chest, back, waist, wrist, hand or ankle, left or right where there are two): it starts there at a size that fits. Sliders move it, turn it and resize it, and the preview follows as you drag. A character can wear up to 12, each listed so you can change or remove it, and they move with the body in every video. The studio remembers where a prop sat, so adding the same prop to another character starts in the same place. If you change a prop later, open the character and press **Save changes** so it picks up the new one.
- **More voice pieces** (2026-12-08): a scene's **Voice** tab has **More voice pieces**: up to 5 other audios (Catalog → Audios, voiceovers first) after its voice. Each starts **when the one before ends** (plus a gap) or at a **moment of the scene** (a word, someone coming in, an action ending…, plus seconds). Write what it says and its words are timed once, so the captions show it and the talking mouth follows it; with nothing written only the mouth moves. The scene's automatic length grows to fit; Compile mixes them in. Scenes without pieces are as before; Duplicate and export/import carry them (export names the audio). **Each piece has the same three ways as the scene's own voice** (later 2026-12-08): **✨ Generate** (speaks its words with the scene's voice or another voice card of the project, on this Mac's voice model), **⬆ Upload** (a sound file from your Mac) and **🎙 Voiceover** (record it in the voice studio). Whatever it makes is kept in Catalog → Audios and becomes that piece; **＋ Another voice piece** adds a new one (an unused voiceover of yours, never another scene's voice or piece, else an empty piece to make with one of the three; code review 2026-12-08 #20). A piece whose audio is gone shows **⚠ Its audio is gone** in its row, and Compile names it ("voice 2 of scene 3") and says to give it another audio or take it off (#22). A piece taken off no longer plays from its old timing. **Tidier (later 2026-12-08, Ayan):** the Voice tab is one list: the scene's own voice is **1** (▶, its name and what it is, 🎙 edit in the studio, ⟳ time its words, Needs remake), the pieces after it are 2, 3…; each row's three ways open behind its **✎** (the scene's voice shows them while it has none), so there's no shared Generate / Upload / Voiceover row any more.
- **Named steps, one at a time** (2026-12-08): every step of a movement (Catalog → Movements, a picture's own movements, ways for kinds of picture) can have a **name** (optional, up to 40 characters, e.g. *wind up*). The steps show one at a time: a **Step** dropdown (searchable past 10) lists them as *1. wind up* or *2. arm-r · Swing*, with the count beside it; **＋ A step** adds one and shows it, deleting one shows the step before. Steps without a name play exactly as before. The movement editor now scrolls inside itself when it's taller than the window.
- **Cast: characters & things** (2026-11-30, latest): choose **how many characters** and **things**, and **Things not placed** (where a thing goes until you place it: corners, beside the character, one big, a row, spread out). There's no "all characters" or "all things" level any more: pick one in **Showing** and set everything for it. A **character**'s tabs: **⌖ Place** (across, raised, size, turned, seen, comes in after, faces the other way), **⇄ Coming in & out**, **↝ Moving across**, **▶ How it moves** (its own Characters block, as cards, and that block's settings for it) and **↻ Movements**. A **thing**'s: **⌖ Place** (across, down, size, turned, seen, comes in after), **⇄ Coming in & out**, **↝ Moving across** and **✦ How it looks & moves** (keeps moving: float, sway…; and its block's settings for it alone: how it comes in, how much it moves, a backing and its colour, how an animation plays). **📐 Layers** (in Showing) arranges them all at once.
- **Ways in, out and across** (2026-11-30, latest): **Comes in**: as its block does, already there, fade, pop, zoom, slide in from the left or right, drop in, rise in, spin in, **drop in and bounce, flip in, come into focus, swing in, grow in, wipe in**, with how long and **how it speeds up** (Smooth, Steady, Springy, Gentle, Snappy). **Goes out**: fade, shrink, slide out, fly out, drop out, spin away, **flip away, blur away, fall over and out, pop away, wipe away**, how many seconds before the end, how long, and how it speeds up. **Moving across**: a path (2 to 8 points, ready-made ones too) once, over and over, or there and back, how it speeds up, and **Faces the way it goes** (mirrored on each stretch that goes left; a picture is taken to face right). Each of the three can carry movements done only then.
- **Smooth movement** (2026-12-11): movements ease in and out, so characters and props no longer jump when one starts, ends or overlaps another. A path set to **Over and over** glides back to its start. Three things are still yours to set: give a character **one big movement at a time** (two on the same arms add up and tangle); keep a walking character's path height at **0** (more lifts it off the ground); and start a gesture **after** it has come in. A video made before today moves the old way until you press **▶ Generate on this Mac** on its scenes again.
- **📐 Layers** (a part on the template's left, under Cast; 2026-11-30): pick it and the template's own screen (where ▶ plays it) shows the scene with sample pictures, held when everyone is in and before anyone leaves. **Drag** a character or thing where it should end up; the right side lists them **front to back** (**↑ ↓**, **⤒ To front / ⤓ To back**) and, for the picked one, **Across**, **Raised** or **Down**, **Height / Width**, **Turned** and **Seen** (see-through), each "auto" until set, with **⇔ Centre** and **↺ Auto**; arrow keys nudge it (Shift: 5 at a time), **▶ Play** plays it. It's kept on each character and thing of the Cast (the same values as their Place tabs), so every scene made with the template follows it; **↺ All where their blocks put them** clears it. A thing its block finds no room for shows faded at the bottom, marked *no room yet*, until you drag it in; a thing placed by hand is always drawn where you put it.
- **🔊 SFX** (a part on the template's left, under Layers; 2026-11-30): sound effects, each **pinned to a moment** of the scene instead of a second: when it starts or ends, when its big text appears, when a character or thing **starts coming in, is in, starts going out, starts or stops moving across**, or on the first or last word. Each row: **When**, **After** (seconds after that moment, minus for before), **Sound** (from Catalog → Audios, sound effects listed first; **▶** listens) and **Volume**; **＋ A sound** adds one (up to 12). Every scene made with the template plays them, and they move with the scene when its voice makes it longer or shorter, so nothing is re-timed by hand. ▶ on the template's screen plays them with the preview. At **Compile**, the studio works out each scene's moments and mixes the sounds in at the build.
  - **Suggested sounds** (2026-12-11): in a scene's own template (**✎ Change the template for this scene only…** → 🔈 Sound → SFX), a box under the sounds lists the sound effects whose **trigger words** the scene says, in English or Hindi (Devanagari or Roman letters, so *conch*, *शंख* and *shankh* all count), each **on its word**: the word, when it's said (from the timing model, once the scene's voice is made), the sound and a level for a word (hits about 12 %, beds about 6 %, a conch about 15 %). **▶** listens; **＋ Add** pins it to that word (`word:<n>`) at that level. **Nothing is added until you press ＋ Add**, and the scene still needs Save. A sound already on that word isn't offered again; at most 3 at a word and 24 in a scene. Each sound effect's trigger words are in Catalog → Audios → **✎ Edit → Trigger words**: left empty, it uses the built-in words for what its name, aliases and tags say (a conch, bells, a war drum, wind, a chariot, arrows… 38 kinds, in `src/main/resources/configs/options/sound-triggers.json`); words of its own replace them.
- **Background elements** (2026-12-01): things moving in the background so it feels alive: birds flying across, clouds drifting, stars twinkling, the sun shining, leaves falling, bubbles rising, a balloon floating, trees swaying, a windmill turning, a fire flickering. **Catalog → Template blocks → 🕊 BG elements** holds the actions (only what a thing does, never its picture: 10 built in; **⧉ Duplicate** one to keep settings you like). In a template, **🏞 Background → Elements** (a tab beside Block and Settings) adds up to 8, laid out like the Cast: **Showing** picks one, **🖼 Picture** gives it a picture from Catalog → Images (search the grid), **▶ Action** chooses what it does and its settings (how many, size, where across and down, how fast, how much, which way…). They're part of the background: behind the characters and things, under its tint, blurred with a blurred background. One without a picture is left out of scenes (previews show a sample). A scene's template pop-up can give it its own elements (**↺ As the template** goes back).
  - **Different pictures in one sky** (2026-12-01): an element's copies share one picture, so for crows and sparrows add the same action twice, each with its own picture.
  - **Rigged elements move** (2026-12-01): when an element's picture is rigged (parts like wings, a tail, a spinning or glowing part), its parts move: its idle loops and its own Movements play, and **▶ Action → Its parts move** adds movements from Catalog → Templates → Movements (only the ones that move its parts are offered; speed and amount; up to 4), each copy a little out of step. A bird flying across can flap.
  - **Components → BG Elements** (2026-12-01; a project's page and a video's): ready background elements, each a picture with an action, its settings and a **name** (Crows, Night stars), shown as cards (picture, name, action, how many) with **✎** (change it), **⧉** (a copy: change the copy's picture for crows and sparrows) and **✕**. **＋ New element** and ✎ open a pop-up: name, picture (search your images), what it does and its settings, its parts' movements when the picture is rigged, and a preview on a sample scene that plays as you change it; saving the pop-up saves it. A video's tab also shows its project's (change those on the project's page). A project's are for all its videos, next to each video's own. They aren't shown by themselves: in a scene's template pop-up, **🏞 Background → Elements → ＋ A ready one** adds a copy (a template's page offers every project's). A scene's **BG** tab has them too: its **Elements** (its template's, or its own) with ✕ to take one off, **＋ Add an element** (only this video's and its project's ready ones) and **↺ As the template**; changing what one does or its picture stays in the template pop-up.
  - **In video and project documents** (2026-12-01): a video document has `elements` (its ready ones) and each scene its own `elements`; a project document has `project.elements`. Export writes them by name and Import reads them back.
- **The right side has tabs** (2026-11-30): pick a part on the left, and its tabs on the right are **Block** (its blocks as cards, edit or make your own, turn it off), **Settings** (every setting of it for this template, ↺ its own settings) and **Instruction** (what a renderer follows for it). The **Cast** has a tab for each character and one for **Things**.
- **✨ Its instructions** (the Instructions tab along the bottom): your own words for renderers and AI agents, given before the parts' own. **✨ Write them from the template** writes a full description from it (what it's for, what a scene needs, the cast and each thing, then every part with this template's values) that you can change; the parts' own instructions stay below.
- **Audios** and **Images** are your own files (the sites and local models that make audio and pictures are in Connections → Audio and Connections → Images). Add files there, or find free audio with **Openverse** (below). A **Sound** block can play one of your tracks (its **Track** setting; empty = one is picked by its mood), and a **background** block can show one of your pictures (its **Picture** setting; empty = the scene's place), for example a logo backdrop for a title card.
- **Things** decide how a scene's things (props and objects) look: **Small in the corners** (low left, low right, a third high right), **One big in the centre** (behind the characters; with characters it sits in the gap above their heads and shrinks to fit), **Beside the character** (on its open side), **A row by the text**, **Spread evenly** (up to 10 pictures, 5 to start, shared out evenly between the free bands of the frame, above and below the big text and the subtitles (measured line by line in their own fonts, so a short last line like an emoji doesn't take a whole band); the first is the main one, in the middle of the roomiest band at its full size; the others go to either side or into the other bands, at their size or a little smaller, but never under 60% of it or 16% of the frame's width (with more than 5, they may go down to 10% of the frame's width); never on the text, a character, the subtitles or each other; one that truly has no room is left out; for scenes that look empty), or **No things**. Settings: **How big** (% of the frame's width), **How many** (1 to 3; 1 to 5 for Spread evenly), the size of the others (**support**), **Comes in** (pop, slide, fade) and when. **Moves** keeps them alive once they're in: **auto** (each thing a different gentle movement), **float**, **sway**, **wiggle**, **breathe**, **spin**, **tilt** (a quick tail-wag rock), **pulse** (a heartbeat) or **still**, with **How much** (1 to 10). A thing drawn with named parts moves those too (see **Things that move** below).
- **A backing behind things** (opt-in; Things → **Behind each**): **none** (the default), a soft **glow**, or a rounded **card**, in the **Backing colour**, so dark pictures and animations show on dark backgrounds.
- **How animations play** (Things → **Animations play**): **loop** (the default), **once** (plays once and stops on its last frame), or **still** (holds its fullest moment). Animations that show next to nothing for a good part of their loop (they draw in, then vanish) are flagged **⚠ blank n% of its loop** in your images and when you save them: use once or still for those.
- **Every picture really is the size you set (auto-trim).** Many pictures have wide empty margins, so the same size used to make some look small. The studio measures where each picture's drawing actually is (for an animation, across its whole loop, so nothing is cut off as it moves) and fits that to the box instead. It's measured once, in the background (your things the first time you open Images, any other picture the first time a scene uses it), and kept with the image.
- The studio starts with 7 templates: **Story card**, **Two characters**, **Caption punch**, **Place reveal**, **Dramatic moment**, **Title / end card** and **Talking character** (a rigged SVG character talking with the narration).
- **Characters** has three blocks for **rigged SVG characters** (below): **Talking** (fades in, talks with the narration, blinks and nods), **Wave hello** (waves with its outer arm, then talks) and **Walk in** (walks in from the side with its legs and arms swinging, then talks). A picture character just fades or slides in with them.

### Tags: filtering every list in the Catalog

Every list in the Catalog (and Catalog → Images and Audio) is **one list of cards**, 20 to a page, with a search box and **🏷 Filter by tag** (a dropdown: pick a tag to see only those, **✕ Clear** to see all; it folds again after you pick). When there are more than a few tags, the row starts with **Find a tag**: type part of a tag and only the matching ones stay (Enter picks the only one left). The image picker's tag row has it too. There are no separate "Yours" / "Built in" or "Pictures" / "SVG" sections any more: those are tags.

- **Tags added by themselves:** *yours* or *built in* (templates and blocks); for templates, what they need (*no characters*, *1 character*, *2 characters*, *needs a place*, *needs words*); for images *picture*, *svg*, *animation* and *rigged*; for audio *music*, *sound effect*, *voiceover*, *scene voice*, *openverse* and *needs credit*.
- **Your own tags:** **⋮ → 🏷 Tags** on a template, a block (built-in ones too) or an audio file, and **✎** under an image. Up to 12 tags, each up to 30 characters. Tags on templates and blocks are kept in `user-data/catalog/tags.json`.
- **Template blocks** has a **tab along the top for each kind of block** (Layouts, Backgrounds, Characters, Things, Big text, Captions, Camera, Transitions, Sound) instead of folders; each tab has its own tag filter and search.
- **Scene voices** are in the same audio list, tagged *scene voice*: search a video's title to find its voices.
- **Online libraries:** **＋ Add** (images, audio or videos) → the **Online libraries** tab has a card for each free library (**Wikimedia Commons**, **Openverse**, **LottieFiles**); a card opens its search, **← All libraries** goes back, and what you save lands in the list behind it. The cards are the installed open API folders (see **Add-ons**).

### Images: pictures, SVG and code images, tags

**✎ Edit (pictures, sounds and videos).** Every card in Catalog → Images, Audios and Videos has one **✎ Edit** button (no ⋮ menu). Its pop-up has tabs along the top:
- **Details**: the name, a **description** (what it shows; it's what an accuracy score is judged against), its **source** (where it came from: uploaded, Wikimedia Commons, Openverse, LottieFiles, a site's name… a field of its own instead of a tag, so tags stay yours), **aliases** (other names to find it by, one per line; when you save something from a search, what you searched for becomes an alias by itself) and **tags**; for a sound its kind and note; the licence, the credit line (**Copy**) and its page; **Delete** (to Recently deleted).
- Choosing a tool in a list (Remove background, Accuracy score, Generate's **Get it with**, scorer and remover) shows its details under the list, as its card in Connections has them: where it runs (on this Mac, open API, website), its plan, its note, its limit, its last Test (or whether it's running), and links to it in Connections and to its page.
- When a connection's tool fails (Remove background, Accuracy score, Generate), the reason shows in a red box for 5 seconds and stays written under its button until you try again.
- **Remove background** (pictures): pick a remover from the **Remove it with** list (removers for pictures, from Connections → Image based → Background removal: on this Mac first, then open APIs, then websites; a line under it says what the chosen one does). One on this Mac (**Apple Vision**) does it at once; a website or open API opens in a new tab: remove the background there and download the result, and the studio picks it up from your Downloads (or **Add the result by hand…**). The result is kept as the picture's **variant “No background”** (since 2026-12-03; see **Variants** below), not as a picture of its own. A photo with no single clear subject (a street, a landscape, a sky, a texture) can't be cut out: Apple Vision says it found no single subject. Checked on 2026-11-29 against all 188 photos in the library: 119 were cut out cleanly and 69 had no subject found, nearly all scenes meant as backgrounds (sea, city, forests, skies). Trying again on a smaller or bordered copy didn't help (3 of 69), so the studio doesn't. For those, use a website remover, or keep the photo as a place.
- **Accuracy score**: how well it matches its name and description, judged by a scorer for that kind of file (Connections → Video, Image or Audio based → Scoring: a picture only lists picture scorers). A scorer on this Mac answers at once; for a website, **Copy name & description, open it** copies them and opens it (upload the file there), then paste what it said and **Keep this score**. Each score is kept with who gave it and when (the last 10).

**Variants** (2026-12-03): versions of the same picture, in **✎ Edit → Variants**, as cards. The **★ default** (give it a name: click its name and type) is how the picture is shown; the others are files of their own: a character's *Royal outfit* or *Battle armour*, a lamp *On* or *Off*, a place by *Day* or at *Night*, the picture with *No background* (Remove background keeps its result here). **＋ New variant**: type a name (or click a suggestion), then **🎨 Draw it** (the default opens on the drawing desk as a copy: change the outfit or the colours and **Save changes**), **⬆ Upload** a file, or **✂ No background**. On each card: **★** makes it the default, **🎨** changes its drawing, **🎞** its movements, **🗑** deletes it (to Recently deleted). A **rigged** picture's variants are SVGs with at least its parts, so its movements play on every one (a drawing that lacks parts is refused, naming them); a variant plays the picture's movements unless you give it its own in **Movements → For: “…” only**. A **card** (Components → Images, or the project's) shows one variant (**🎭** list on the card), and every scene uses it; a **scene** can show another (**Images → 🎭 Variant**, or **BG → Variant** for its place) and **＋ Change at a moment** to another one (the lamp goes out on a word, night falls at the end). Pictures that had a copy without a background (hidden, before) were moved into their picture's variants when the studio started. Scripts and agents name variants by name (the video format's `variant` on a card, `images.variants` in a scene). Each variant has its own **description** and **tags** (under its name on its card: what's different about it), so agents can pick the right one. A place with moving parts keeps moving after it switches (the switched-to drawing plays its own movements, else the picture's), and a scene's background element can belong to one variant of the place: **BG → Elements → With the place: Only “Night”** shows stars only while the place is at night. Each change can **Cut**, **Fade** (the two cross over, e.g. 1.5 s) or **Flash** (a burst of light: a transformation). The scene's Images tab has **🌗 The whole scene → ＋ Everything changes at a moment**: everything with a variant of that name (e.g. Night) changes at once. A change is also a **moment**: sounds, camera moves and actions can be pinned to it (*Variant changes* in their When lists). And a picture **carries its variant across the cut**: if the scene before ended at Night with the same card, this one starts at Night (its 🎭 Variant tab says so; pick another to change it).

**Which way pictures face, and who talks** (2026-12-03): nothing is turned by its place any more (the second character used to be mirrored by itself). Each character and thing **Faces** left, right or as drawn: in its template's Cast, or for one scene in its Images tab (Faces, and Talks for a character). A picture says which way it's drawn in ✎ Edit → Details → **Drawn looking** (left or right; not said = right), so "faces left" means left. Who **talks**: the characters you say; when none is said, the first one talks. Your videos were written out when the studio started, so none of them turned.

**Hidden.** Any picture, sound or video can be hidden: tick **Hidden** in its ✎ Edit → Details (untick to show it again). Hidden ones are left out of lists and pickers; what already uses one keeps it. **Show hidden** (beside the search, in Images, Audios and Videos) shows them too, marked *hidden*. A picture without its background, made from another, starts hidden (marked *hidden · no background*, on a checkerboard), so lists show only the main picture. Searching looks through names, descriptions, aliases, sources and tags.

**Choosing a picture without its background.** Where you pick a picture for a project, a video or a scene, **Without its background** (ticked at first for characters and things) uses its copy without one. If there's none yet, a pop-up asks how to remove it (the same choices as above), or **Use it with its background**.

**Tabs of your own** (2026-11-30): Catalog → Images opens on **All images** (and Audios on **All audio**, Videos on **All videos**, with tabs of their own the same way; an audio tab can also pick a kind: music, sound effects or voiceovers). **＋ Tab** beside it makes a tab of your own, with a name and what it shows: tags (all of them, or **any of these**), words (in names, descriptions, aliases and sources) and a kind (pictures, SVG drawings, animations). A tab is a filter on top of All images, so a new image that matches shows up in it by itself. **✎** beside the open tab changes or removes it (your images stay as they are). Tabs are kept in `user-data/media/image-tabs.json`.

**Leaving things out** (2026-11-30): every **🏷 Filter by tag** has **⊘** beside each tag: it leaves out everything with that tag (for example *not rigged* in images, *not voiceover* in audio); the summary shows "not …", and **✕ Clear** brings all back. In any search box, **-word**, **!word** or **not word** leaves out what has that word (for example "banana not wikimedia"); the image picker's search too.

**Long dropdowns search** (2026-11-30): pressing any dropdown with more than 10 choices (it shows 10 at a time; the rest scroll) (the character to play movements on, your images, sounds, blocks…) opens its list with a **search box on top**, shown only while it's open: type to narrow it, ↑ ↓ to move, Enter to pick, Esc to close. The project picker has a search too when there are more than 10 projects, and every menu is at most 10 rows tall.

**＋ Add images** (2026-11-30) is the one button for adding: a pop-up with a tab for each way, **Upload files** (pictures or SVG files), **Make an SVG** (build or draw a character, a scene or an object, or paste SVG code), **Wikimedia Commons**, **Openverse** and **LottieFiles**. Catalog → Audios has **＋ Add audio** (**Upload files**, with what they are, and **Openverse**) and Catalog → Videos **＋ Add videos** (**Upload files**, with the quality and the part to keep, and **Wikimedia Commons**). The pop-up opens on the tab you used last.

**Drawing a character, a scene or an object** (Make an SVG → Draw…, 2026-11-30) has tabs: **Drawing desk** (the board, ready-made shapes and layers), **Movements** (characters and objects: what the parts drawn so far can do, picked from the Movements catalog, with the player; ＋ New movement goes into the catalog first) and **Details** (name, tags, description, the preview, and which parts move). **＋ A movable part** under the layers adds a part from **Movable aspects** that's tagged for this kind of drawing (a tail, wings, ears…; a part with positions gets a layer each): only parts listed there can be added. On a character they go behind the body. The movements chosen are saved with the drawing.

**Rigged drawings are tagged "rigged"** (2026-11-30): an SVG drawing with named parts (`ps-head`, `ps-arm-l`…) gets the tag *rigged* when it's added. You can take the tag off. Adding *rigged* to a picture by hand checks its drawing again: with named parts it becomes rigged; without, a small error says so (rig it first). Filter by it, or make a **Rigged** tab.

**Movements** (2026-11-30). **Catalog → Templates → Movements** keeps one shared set of movements for rigged pictures, as cards (name, description, tags) with a play area on the right: pick a card to play it on a sample character or one of your rigged pictures, talking, waving, walking in or standing still. When the picture you pick has variants (a drawing's or a 3D character's), a second list beside it picks which variant it plays on. The first six are drawn by the studio itself (**Talk** with the words, **Blink**, **Nod while talking**, **Wave hello**, **Walk in**, **Idle loops** of tails and wings); the others are made of **steps**: a named part and a move (**swing**, **nod**, **bob**, **pulse**, **spin**, **blink**, **glow**, **shake**), with amount, speed and **mirror** (for the second of a pair). Several steps make a **complex movement** (several parts at once, or one part that swings and pulses together; for example **Excited** or **Shiver**). **＋** makes a new one and it plays as you change it; built-in ones can be duplicated to change.

**Turning about an axis** (2026-12-09). A **Spin** or **Keys** step on the whole character (part `whole` or `body`) has an **Axis**: **Round** (about its own up line: a 3D character really turns round; a drawn one does a *coin turn*, squashed to its edge and coming back mirrored, and if its picture has variants named **Side…** and **Back…** they show at the quarter turns), **Forward / back** (it tips towards you or away: 3D characters only) or **Sideways** (it tips over to a side). **Once round** on a spin turns it 360° one time; **Hold at the last key** on keys turns it to an angle and keeps it there. Keys' **Start from…** has *Turn round slowly* and *Turn to face right and hold*. Both players use the same eases.

**Poses** (2026-12-09). **Catalog → Templates → 🧍 Poses**: ready poses as one-click picks (Sit, Run, Point, Pray, Fight stance, Arms up, Hands on hips; the 3D player adds the same for 3D characters). A pose is only the angles its parts are held at (arm-l, forearm-r, leg-l, head, whole…; 3D also swing and twist), so one pose fits every jointed character, and parts a picture hasn't got stay as drawn. ＋ makes your own, ⧉ Duplicate copies one, 🗑 Delete moves yours to Recently deleted (not while a picture, template or scene uses it). Pick one in a picture's **✎ Edit → Movements → 🧍 Pose**, or for one character in a template's or scene's cast (its pop-up's movements section → 🧍 Pose; the character's pose wins over its picture's). Movements still play over a pose.

**Ways for kinds of picture** (2026-11-30): a movement is like a parent, and kinds of picture can do it their own way: under **Ways for kinds of picture**, each way is for pictures tagged with all of its tags (for example *animal*, or *bird*), with its own steps (and when). A picture tagged that way does the movement its kind's way; others do it the movement's own way. Built-in movements can have ways too (an animal's **Walk in** with four legs), set with **Save the ways**. **▶** plays a way on its own.

**A picture's own way** (an override): in ✎ Edit → Movements, any movement on a picture (the built-in actions too) has **Its own way**: tick it and its steps start as the way it's done now, to change freely (any parts, any moves, several at once), under that movement's name. Untick it and the catalog's way (or its kind's) is used again. Order: the picture's own way, then its kind's way, then the movement's own.

**Movable aspects** (Catalog → Templates → Movable aspects, 2026-11-30): every named part a rigged drawing can have, so drawings and movements use the same names: **Head**, **Eyes**, **Mouth** (positions: closed and open), **Arm, left/right**, **Leg, left/right**, **Tail**, **Wings**, **Ears**, **Fin**, **Petals**, **Leaves**, a **Spinning part**, **Glow** and **Flame**. Each has its id (its group in an SVG is `ps-<id>`, or `ps-<id>-<position>`), a description, tags saying what can have it (**character**, **place**, **thing**), where it turns from, and its positions (a layer each). **＋** adds your own (a trunk, antennae…). The **?** explains it. Places don't move in scenes yet: their parts are kept for later. **Every part can be changed** (2026-11-30), the built-in ones too: its name, description, what can have it, where it turns from and its positions; a changed built-in part is marked *changed* and **↺ As built** puts it back. In the drawing board, **＋ A movable part** has a search. A part's **positions** are listed with labelled columns: **Id** (its layer in the drawing, `ps-<part>-<id>`), **Name**, and below them **when it shows**.

**A rigged picture's Movements** (✎ Edit → Movements): its movements as cards on the left (the built-in actions its parts allow, then the ones added from the catalog), and on the right the player and the chosen card's settings. **The player plays the card you chose, on its own** (2026-11-30), in the scene that shows it (Wave hello waving, Walk in walking in, the others talking), and plays again as you change it; **↻** plays it again. The chosen card's settings are on or off, speed, amount, the arm that waves, when (as the movement says, always, while talking, when not talking) and a note on how it should look (agents read it). Only movements from the catalog can be added (**＋ Add a movement**); **＋ New movement** makes one in the catalog first (it plays as you make it), then adds it here. **Save movements** applies them to every scene, preview and render that uses the picture.

**Speeds: any, slower too** (2026-12-01): every export's speed is a button; pressed, it shows presets (0.5× to 3×) and a slider for any speed from 0.25× to 3× (sound kept in step, pitch kept). The clip editor's player has the same picker (▶ 1×) for how fast the preview plays, its voice with it; only the preview changes, and the choice is kept on this Mac.

**Guides** (2026-12-01): Concepts → User's instructions has a third tab, **📘 Guides**, beside Global Instructions and Creation style: how-to knowledge for every project (how to draw and rig a jointed character, an animal's moving parts…), each with a topic, a **Read it when…** line and its full text. Agents see the list with when to read each (in user-instructions.md) and open the full text (user-data/work/guides.md) only when a task needs it. Global Instructions are rules that always apply; Creation styles are tastes a project picks one of per header; Guides are knowledge every project can use.

**Needs remake** (2026-12-01): a scene that already has a voice keeps it at Compile (and when every scene is made) unless its Voice tab's **Needs remake** is ticked. It ticks itself when what the scene says changes (words, lines, emotion, speed, pause or voice) and unticks whenever the voice is made again, whichever way; untick it to keep the old voice. If the words changed and it isn't ticked, the video's ⚠ says so. A voice whose recording is gone (Recently deleted, or its file missing) is made again at Compile, and so is a scene whose made video is gone; a build refuses rather than come out silent.

**"Same voice as the scene before"** (code review 2026-12-08 #21): when a scene's voice pick changes, the scenes right after it that speak with "the same voice as the scene before" get **Needs remake** too (when their voice was made by a model), so Compile makes them again with the new voice.

**Timeline tab and a tidier top bar; cast in 3 tabs** (2026-12-01): the video editor's Scenes tab is now **Timeline**, and its header has the downloads folder (📥), the video's folder (📂) and Back to script only (📝), moved from the top bar. In the template editor's 👥 Cast, a character or thing has 3 tabs: **⌖ Where** (Place, Visibility), **⇄ Motion** (Coming in & out, Moving across) and **↻ Moves** (How it moves, Movements, Actions; for things ✦ Looks & moves), each part a collapsible section that stays open while you work.

**Hide parts of a cast member** (2026-12-01; since 2026-12-08 in 🎭 Staging → 📐 Layers → pick it → **Visibility**): in the template editor → 👥 Cast → a character or thing → **👁 Visibility**, untick any part of its picture (legs, shins, an arm, a held item, the tail…) to hide it in that place, whatever its movements do; a part inside it goes too. In a scene's template pop-up it lists that scene's own picture's parts. A rider in a chariot shows no legs below it.

**Clips editor (was the Video desk): warnings, template, clip details** (2026-12-01): Compile no longer stops to ask about problems; the video's **⚠ (count)** beside Import and Export lists them in a folder per scene, and inside one per kind of warning (scenes left out or made without something, pictures or elements that aren't the video's or project's, overlaps, a camera moment that wasn't there). **🧩** right of Export opens the picked scene's template (Templates desk) in one click. **Copy scene instructions** and **Export this clip** (with its speed) are in the clip's **Clip details** tab.

**Fully off screen** (2026-12-01): a path's points, where a cast member or layer sits across (x), and a thing's height (y) may be -150 to 250 % of the frame, so even a picture as wide as the frame (a chariot) can come in from, and go out to, fully outside.

**Only the video's or project's own** (2026-12-01): a scene shows only pictures that are its video's or project's cards (or a Catalog picture one of them uses), background videos that are their video cards, and background elements that are their ready ones (Components → BG Elements) or its template's. Anything else isn't shown and isn't counted as missing; saving it through the API is refused; a JSON import asks to add it to the video (the default) or leave it out. In a scene's BG → Elements only ready ones can be added (⚠ marks one that isn't). The owner's User's instructions say so for agents ("Scenes only use the video's and project's own").

**Background elements go on across a cut** (2026-12-01): when the scene before has an element with the same picture card and action (drift, fly, twinkle…), it carries on from where it was: clouds keep drifting, birds keep flying, lights keep their timing, with the same spread. Each element chooses in BG → Elements → **Across cuts**: when the place carries on (default), at any cut, or start fresh. One only the new scene has starts at the cut.

**Assign movement** (2026-12-01): in a picture's Movements, ＋ Assign movement lists only the catalog's movements whose every part is in the picture (the steps it would use for a picture with its tags). The others are under ＋ New movement → *Start from a movement made for other parts*: pick one to copy its steps, then point them at this picture's parts.

**Scenes that move** (2026-12-01): a rigged picture added to a scene (★ Your SVGs: a bird, a city with window lights) comes in as a **moving element** (e1, e2…) with its movements. The scene desk's **Movements** tab has **🧩 Elements** (each element's own movements, always on: turn off, speed, amount, add more) and **🎬 Scene timeline** (combine them: each entry an element's movement from a time or after another ends, for some seconds or till the end; ▶ plays it). Saved, the scene keeps them, and when it's a video's place (background) it's drawn live, so its birds flap and its lights flicker behind the characters. **＋ → Build from skeleton → Build a scene**: a sky and the ground to start, then add items (clouds, the sun, hills, houses, trees, your own pictures) and drag them into place; its elements' movements are set up the same way. On the drawing desk, **Edit selected layer** (bottom row) lets only the layer you draw on be touched, and **Other layers** shows, dims or hides the rest.

**Drawing desk** (2026-12-01): **↓ / ↑** send a shape back or bring it forward one step in its layer (⤒ still brings it to the front); **Ready-made shapes** and **Layer you draw on** are dropdowns (each layer with its count of shapes); **Reorder layers** (collapsible) lets you drag layer names up (front) or down (back). A character is saved in that order too (so an animal can have its far legs behind the body and a tail in front); held items stay in their arm and face parts in the head, in their own order there. **🪣 Fill** recolours the one piece you click (Shift-click: its line), only on the layer you're on, so ready-made shapes can be restyled piece by piece. The object and character desks' Ready-made shapes also have **Animal wings, torsos, heads, tails and legs** (from the crow, sparrow, parrot, pigeon, kite, dog, cow, goat and cat; now the drawing desk's `animals pack`): each goes on the layer you're on.

**Templates desk and Clips editor** (2026-12-01; the Video desk was renamed **Clips editor** on 2026-12-08, since a video's editor is where its clips are made): the template editor is the **Templates desk** and a video's editor the **Clips editor**, each named in its top bar. In the Templates desk the left list is **Template blocks**: only each part's heading, with the block it uses on hover. **"<part> only"** under the screen now plays just that part (every other part turned off: a still background and standing characters, no text, captions, camera move or music), where before it looked the same as the whole template. A project's heading and the dashboards' headings have a soft blue tint, and the other pages' tab bars (Resources, Branding…) a violet one, so they stand apart from the page. Hashtag sets and captions (Resources → Branding) take **tags** like other cards, with a filter by tag (always shown on those pages).

**The camera on a moment** (2026-12-01): a push-in, pull-out, pan, zoom on a face or shake can start at a moment of the scene (a word, a character's action, a path's end…) plus some seconds, instead of fixed seconds, so it lands on the word or the hit however long the real voice turns out. In a template's (or scene's) Camera → Settings: **Starts** (At its seconds, or a moment) and **After the moment**. If the moment isn't in the scene, it uses its seconds and the scene's page says so.

**Characters go on across a cut** (2026-12-01): when the next scene has the same character card (and, by default, keeps the place), its looping moves carry on from where they were, with no still second and no snap at the cut. Each character chooses in the clip editor → Images → its **Across cuts** tab: when the place carries on (default), at any cut, or start fresh. A character with no way in starts its loops at once. The clip editor's **Images** now shows one character or thing at a time (**Showing**), with its tabs: Picture, Look and Across cuts (things: Picture and Look).

**Change a drawing after it's made** (2026-12-01; moved 2026-12-03): ✎ Edit on an SVG in Catalog → Images → **Variants**: 🎨 on the ★ default card opens the picture itself (🙂 adds expressions, ↶ undoes the last change). **🎨** puts it back on the desk as drawn (a character's parts on their layers, its joints kept); **Save changes** gives the same picture the new drawing, and **Undo the last change** puts the one before back. **＋ Add expressions** gives a character its eyebrow, eye and mouth expressions in one go (a skeleton-built one), or opens the desk on Expressions for a face drawn another way.

**Faces that change** (2026-12-01): eyebrows (raised, angry, worried), eyes (wide, narrowed, happy, closed, looking left or right) and mouths (smile, grin, laugh, angry, shout, surprised, frown) are positions of their part (Catalog → Templates → Movable aspects). A movement's **Show a position** step shows one for a while; ready ones: Laugh, Smile, Angry, Shout, Surprised, Worried and Wince (face). Give a character one as an action at a moment of the scene. Characters built from a skeleton have them all; on the drawing board, **Expressions** adds eyebrow, eye and mouth sets.

**Stuck compiles fail by themselves** (2026-12-01): a build that makes no progress for 5 minutes is stopped (the old video stays); a video getting ready with nothing moving for 15 minutes, or left stalled (its page closed) and not resumed for 15 minutes, fails. Compiling → Failed shows it with a **stuck** badge and where it stopped; Compile again to retry (what was made is kept).

**Pictures measured and cropped; overlaps checked** (2026-12-01): every picture in Catalog → Images is measured once in the background (where its drawing is, its feet line, and for a rigged character how far its moving parts reach: a sword swung overhead). A see-through SVG or PNG with empty margins is cropped to its drawing (the original is kept in `user-data/media/images/originals/`); rigged characters, places, backgrounds and components (clothes, hats, beards) aren't. Videos already made keep their own copies. The JSON import check and 🎬 Compile report characters (and things placed by hand) whose bodies cover each other (a sword swung across someone doesn't count), with a fix: move them apart (kept inside the frame; when there's no room, make them smaller is offered first), make them smaller, or keep it (mark a meant overlap **overlap_ok** on the cast member or layer). Subtitles and big text are always drawn above the cast.

**Making an SVG image** (＋ → Build an SVG, 2026-12-01): three ways. **🦴 Build from skeleton**: **Build a simple character** (arms and legs swing as one piece each) or **Build a jointed character (elbows & knees)** (upper arm + forearm, thigh + shin, each bending at its joint, with how bent they stand). Both have skin, hair, clothes and extras, and **Right hand holds** / **Left hand holds** (each hand its own): a ready-made item (sword, talwar, lathi, staff, spear, flag, book, diya, torch, flower) or one of your images (put into the drawing itself; at most 1.5 MB, SVGs work best), with its size and turn. **✏️ Draw from scratch**: a character, a scene or an object on the drawing desk; a character has a **Held item** layer for each hand (each moves with its arm; ready-made held items for either hand among its shapes). **</> Paste SVG code**. What a character holds is its part **held** (right hand, `ps-held`) and **held-l** (left hand, `ps-held-l`), each inside its hand, so movements can move them too. The left hand mirrors a ready-made item, so it points away from the body.

**Jointed characters** (2026-12-01): a movement's step can be **Keys (your own beats)**: keys at points of its cycle, each turning the part (up to ±360°) and moving it across and down, easing into the next (smooth, steady, speeding up, slowing down, snap, overshoot), with **Start from…** ready ones (Strike, Overhead swing, Anticipate, Knee bend, Thigh swing, Step dip, Recoil). Any step has **Phase** (how far behind in its cycle: a knee a quarter behind its thigh) and **Delay**; part **whole** moves the whole picture (a dip on each step). **Plays: Over and over / Once** (under When): once plays each step one cycle and then rests (a picture's own Movements can choose differently). A template's cast member has **⚡ Actions**: a movement played once at a moment (a word, someone coming in, or another's action, for a reaction), plus or minus seconds; SFX can follow an action.

**Keys for a 3D character** (2026-12-03): a 3D movement's keys also have **swing** (forward and back: minus brings an arm or leg towards you, plus leans the spine or head towards you) and **twist** (about the part's own length: a head looks left or right). **turn** tilts in the screen's plane (on **body** it turns the character round); **x** and **y** move only **body** and **whole**. There is no depth (z): the 3D player looks straight at a character without perspective, so nearer or farther wouldn't show.

**Ready 3D movements** (with the 3D player): walking and running side on, turning, bowing, cheering, jumping, sitting; nodding yes, shaking the head, tilting it, looking around, looking down; smiling, surprised, angry and worried faces; explaining with the hands, hands on hips, thinking, namaste, clapping, raising a hand, saluting, shrugging; punching, kicking, crouching, kneeling, dancing; fingers, toes, wink, eyebrow, pout; and spin, bob, pulse and shake for 3D things. **Pec bounce**, **Pelvic bounce** and **Pretty walk** play only on a character built with **3D characters** aged 25 or more: on a younger one, or a downloaded model (whose age the studio can't know), nothing of them plays and a picture doesn't offer them. The arm poses were fitted to built characters; on a model whose arms rest differently (straight out, say) hands may land a little off. Any of them can be changed with **⧉ Duplicate to change** (a movement can have up to 24 steps). **Walking in:** a character walks in with the ordinary walk unless one of its movements is itself a walk (both legs stepping in turn); a kick, a kneel or another movement of the legs waits until it has arrived.

**Sounds on movements** (2026-12-01): every movement in ✎ Edit → Movements (the built-in actions and the ones from the catalog, also in the drawing desk's Movements tab) has **🔊 Sounds**: up to 4, each a sound from Catalog → Audios played **when the movement starts**, **each time it repeats** (a footstep on each step, a flap on each wingbeat; **Plays 1 in** 2 or 3 for fewer) or **when it ends**, **After** some seconds (or before, below 0), at its own **Volume**. Scenes time them as they draw the movement, so they follow the scene: previews play them, and Compile mixes them in with the template's SFX (at most 36 movement sounds a scene). A card with sounds says 🔊 and how many.

**Catalog → Images** (the same library as **Catalog → Images**) is one list; its tags *picture*, *svg* and *animation* tell the three kinds apart:

- **Pictures**: photos and images you upload (**Add pictures or SVG files…**), or thumbnails you kept.
- **SVG and code images**: drawings made in code. Add an `.svg` file the same way, or press **＋** (Make an SVG image) → **Paste SVG code** (its **🦴 Make it move (rig)** step turns a drawn character into a rigged one: point each part, head, eyes, mouths, arms, legs, at a layer of the drawing): from a design app (Figma, Inkscape, Illustrator: Export → SVG), from an AI agent, or written by hand. The dialog shows how it looks while you paste. They stay sharp at any size. Anything in an SVG that could run (scripts, click handlers, `javascript:` and outside links, embedded pages) is taken out when it's saved, and SVGs are served with a no-scripts rule.
- **Animations**: ones saved from LottieFiles (below); point at one to play it.

**Pages of 20.** The list shows 20 images at a time, with a page bar above and below them: **← Previous**, **Page [n] of N** (type a page number and press Enter or **Go**), **Next →**, and which ones you're seeing, like *41–60 of 112*. Only that page's pictures are loaded; going to another page lets them go, so the library stays light however big it gets. The tag filter starts each section again at page 1.

**Pages everywhere.** The same page bar comes with every long list: **Your audio** (Catalog → Audios), **Templates** and each tab of **Template blocks**: 20 cards a page. A new tag, search or order starts again at page 1.

**Tags.** Every image can have tags (up to 12, each up to 30 characters), shown as chips under it; **✎** changes them. In the tag editor, type any tag and press **Enter** (or a comma), click a suggestion to add it, × takes one off, and Backspace in an empty box takes off the last. Suggestions include *character, place, thing, person, kid, elder, animal, vehicle, building, nature, city, village, space, sky, sea, night, day, indoor, outdoor, science, food, prop, background, rigged*, and you can use any word. **🏷 Filter by tag** above the images is folded into one line showing the tag in use (or *All*) and how many have it: click it to open the list of tags, pick one and it folds again; **✕ Clear** shows everything again. A new image gets the tag you're filtering by.

> **Where these are now (2026-12-08):** for a scene the studio makes from a template, the clip editor's **Images** and **BG** tabs moved into its **✎ template pop-up**: the background is **Backgrounds → 🖼 This scene's** (Picture, Video, Same as the scene before, its look and variant; the whole scene's variant changes too), and each character's or thing's picture is **🎭 Staging → Element-wise → 🖼 Picture** (Picture, Variant, Look, Across cuts). The Scene tab has **🏞 Background…** and **🖼 Pictures…** to open them there. They're saved at once, as before (the rest of the pop-up waits for its Save), and stored the same way, so older scenes play the same. A scene made at a site keeps both tabs in the clip editor (its pictures go into the prompt). A chooser opened from the pop-up (a picture, its variants) brings you back to the pop-up with what you hadn't saved yet.

**Images in one scene:** a video's clip has an **Images** tab: pick the scene's **characters** (as many as its template shows; the first one speaks) and its **things** (three slots, five with **Spread evenly**; **＋ Thing** adds another, up to ten: more than the template's Things block shows are spread out over the free space instead, smaller, as best they fit, and one that truly has no room is left out), each a button with its picture that opens a pop-up of **only this video's and its project's images** (the ones added in Components → Images or on the project's page from your images; ones tagged *place*, *character* or *thing* first; **As ticked in Idea** clears it), with a small picture beside each. A **?** beside each says to add more in Components (or on the project's page) first. They're used for that scene only, instead of the ones ticked in its Idea tab; **✕ Clear pictures** clears the pictures chosen for the scene, so it goes back to the ones ticked in Idea. Things are drawn the way the template's **Things** block says (size, place, how many, how they move). Beside each thing is its **size in this scene only** (50% to 200%; 100% = as the template says), for when one should stand out: the banana bigger than the atom next to it. It works with the things ticked in Idea too. The template check and **Copy scene instructions** use them too.

**A scene's background: the BG tab.** A clip's **BG** tab (beside Images) sets what's behind the scene: **Picture** (a place card) or **Video** (a video card); see **Cards** below.
- **Same as the scene before** (2026-11-30): the BG tab's third choice keeps the background of the scene before (its picture or video, look and motion; through a chain of such scenes too). The background goes on from where it was, and the transition between the two moves only the people, things and words.
- **The transition into the next scene** is the template's (its Transitions part). To change it for one scene, use **✎ Change the template for this scene only…** (below); the separate Transition tab is gone (2026-11-30).
- **✎ Change the template for this scene only…** (the Scene tab, 2026-11-30) opens a pop-up: the template's parts on the left (marked *this scene* where changed), this scene playing in the middle, and the chosen part on the right: **The template's** block or any other, its settings for this scene, **↺ This part as the template**, and **↺ All as the template**; **Save for this scene** keeps it.
- **Picture**: the scene's place, from this video's and its project's images (**None** for no place), with **◐** for its morph, and **Motion on top**: subtle movement drawn over it with CSS, nothing downloaded and nothing on disk. Pick one or more (up to 6 at once) from 15: **Drifting light particles**, **Slow-moving clouds**, **Parallax drift** (the picture drifts slowly one way while the people and things move a little the other way, for depth), **Falling snow**, **Gentle rain**, **Fireflies**, **Soft bokeh lights**, **Twinkling stars**, **Dust in a light beam**, **Sun rays**, **Drifting mist**, **Falling leaves**, **Rising bubbles**, **Sparkles** and **Warm light leak**. Click one again to take it off; **None** clears them. One or two that fit the topic look best.
- **Video**: one of **this video's and its project's videos** (Components → Videos, or the project's Default settings → Videos; they come from Catalog → Videos), shown as stills to pick from. **Starts at** sets how many seconds into it the scene begins; it plays muted and loops for the scene's length. **◐** gives it a morph like a picture's (a **Readable background** darkens and softens it so the words stand out). **✕ No video** goes back to the picture.


The scene is made with it the next time it's made (Compile makes changed scenes again). When the renderer makes a scene with a video background, the studio cuts the part it needs (from its start, looped to the scene's length) and hands it to the renderer as a file.

**Cards: what scenes name** (2026-11-29). A project and a video keep **cards**: their characters, places and things (**Images**) and their **Videos**. Each card has a name and a description, and its file: a picture or a video picked from the Catalog, uploaded, or **generated** from a prompt. A scene's **Images** and **BG** tabs pick **cards** (the video's own and its project's), not files, so a scene can name a card before it has its file, and one card (and one generation) serves every scene and every video of the project that names it.

- **Where:** a video's **Components → Images** and **Components → Videos**; a project's page → **Images &amp; videos** (sub-tabs **Images** and **Videos**). Add a card with just a name (**Add**), then give it its file: 🖼 one of your images, 📁 upload, 🎨 an image website, 🎬 one of your videos, or **✨ Generate**.
- **✨ Generate** (on a card): write what you want and choose **Get it with**: a search (**Wikimedia Commons** or **Openverse images**; **LottieFiles** for characters and things; **Wikimedia Commons videos** for a video card), whose results are tried in order (a long prompt that finds nothing is searched again with fewer words), or a **picture model on this Mac** (role Image maker), asked again for each try. Websites aren't offered: they need you in their page. Under **Get it with**, the search's own **options** show, as in its search pop-up: for Wikimedia Commons the **kind of file** (photo, PNG, SVG drawing), shape, licence, quality, smallest width and height, leave out diagrams, background-less only; for Openverse its category, shape, size and see-through; for LottieFiles its order, largest file and smallest frame rate; for Commons videos its shape, licence, quality kept (480p at first), and the start and length kept (0 s and 30 s). **Score it** (a scorer on this Mac) keeps only a result at or above your score; **Tries** (2 to start, at most 5); **If none passes**: **Use the last one** or **Stop the compile**; for characters and things, **Remove its background** with a remover on this Mac. **Save** keeps the settings; **Save &amp; generate now** does it at once. The card shows **✨ to generate** or **✨ generated**.
- What it gets is kept in the Catalog like any saved file: named as downloaded, its **source** and licence (where it came from is its source, never a tag), the prompt as its **description** and an alias, the tags **auto generated** and the card's kind (a cut-out is tagged only *no background*, its remover in its source). A video is kept at 480p and at most 30 seconds. The card is then linked to it.
- **Compile** (and making every scene at once, `?make=all`) first generates every card the video needs that has no file yet, or whose generate settings changed since it made the card's current file. A picture or video you picked or uploaded yourself is kept: it's never replaced by a generation (press **Generate now** to replace it on purpose): the video's own, and the project's ones its scenes name. Each shows as a step (*Generate “Sea”*) before the scenes; if one fails (and it's set to **Stop the compile**, or a search finds nothing), Compile stops there, early, and says why. What's generated stays on its card for later videos. Its check before compiling ("Compile with something missing?") doesn't count a card with Generate settings as missing. When a search site says "too many searches", the studio waits a minute and asks again (twice at most) instead of failing the card.

**Taking a thing out:** **✕** beside a thing in the Images tab (a template scene: delete it in its ✎ pop-up → 🎭 Staging → 📐 Layers → 🗑, which also moves up what's after it and fixes moments that named it) takes it out of the scene (its size, morph and generate settings go with it; the things after it move up).

**Morphs: how a picture looks in a scene.** Beside each of a scene's own pictures in its **Images** tab (and the background in its **BG** tab), **◐** opens its **morph** (closed until you open it; a picture with one shows a small badge, like *readable background* or *darkened · soft*). It changes how the picture looks in this scene only, while the scene is drawn: nothing is copied, and it works with the background's zoom and pan. Quick **presets**: **Readable background** (darker and a little soft, so text reads well over a photo), **Calm**, **Pop**, **Tinted**, **Black & white**, **None**. Or set each: **Brighten / darken**, **Soften** (blur), **Colour** (saturation), **Contrast**, **Black & white**, a **Tint** in a colour you pick, **Flip** (mirror it, so it faces the other way), and for the place **Dark edges** (a vignette that pulls the eye to the middle) and its **Focus** (which part of a wide or tall photo stays in the frame). The preview beside the sliders changes as you move them; **Reset** clears it, **Save** keeps it. Changing a picture keeps its slot's morph. The scene is made with it the next time it's made (Compile makes changed scenes again).

### Videos: backgrounds that move

**Catalog → Videos** keeps short videos to play behind scenes. It's laid out like Catalog → Images: one list of cards (each shows its still and plays while the pointer is on it, with its length, quality, size and where it came from), a search box, **🏷 Filter by tag**, names you can change, tags (✎) and ✕ to remove (it asks first if a project, video or scene uses it; removed ones go to Recently deleted).
- **New videos come in at** a **quality** you choose: **Original**, **1080p**, **720p** (good for most), **480p** (enough for a background that's darkened or blurred) or **360p** (smallest): the short side at most that many pixels. A background is usually darkened or softened anyway, so a lower quality looks the same in the scene and takes far less space. **From … s, keep … s** keeps only part of it (empty = all of it). Videos are kept as MP4 **without sound** (backgrounds play muted).
- **Add video files…** adds MP4, MOV, WebM or M4V files from your Mac at that quality (converting can take a minute).
- **＋ Add videos → Online libraries → Wikimedia Commons** searches Commons' free videos (time-lapses, clouds, the sea, space, cities, old films): each result shows its length, size, licence and the sizes Commons has ready. **Save at** picks the quality; Commons keeps smaller copies of every video, and the studio downloads the smallest one that's still good enough (a 98 MB 1080p clip saved at 480p, keeping 8 seconds, came in as a 0.6 MB file in about 4 seconds). Only free-to-use licences (CC0, public domain, CC BY; share-alike only when you choose it, and saving one asks first), with the credit line kept and the tag *wikimedia commons*.

**Using them:** a project's **Default settings → Videos** and a video's **Components → Videos** list the videos they use (**＋ Add videos** opens a pop-up with a tick for each, ✕ takes one off). A scene's **BG** tab offers only those, so each project keeps its own set.

**Using them in a video:** each character, place or thing in a video's **Components → Images** (or a project's **Images** tab) has **🖼**, which opens your images in a pop-up with the ones tagged with its kind first (*character*, *place*, *thing*); **＋ From your images** adds a new one straight from them. The picture is copied into the video's (or project's) images, and a rigged SVG stays rigged. A template's background block can also show one of your images (its **Picture** setting).

**Wikimedia Commons** (**Catalog → Images → ＋ Add images → Online libraries → Wikimedia Commons**): search the free media library behind Wikipedia (over 100 million files) and **Save** what you need into your images. Filters:
- **Kind of file:** SVG drawings (the default), PNG pictures, photos (JPEG), or any picture.
- **Shape:** any, **tall** (fits 9:16 backgrounds), wide or square-ish.
- **Licence:** only free-to-use ones are ever shown, and the **Licence** list narrows them: **Free to use** (CC0, public domain and CC BY; the default), **No credit needed** (CC0 and public domain), **CC0 only**, **Public domain only**, **CC BY only** (credit the author), **Share-alike only** (CC BY-SA, marked; saving one asks first), or **All free, with share-alike**. **Logos too** also shows files that look like a brand's **logo** (a logo can be a trademark even when the file is free), marked; saving one asks first. Files Commons marks as trademarked are never shown.
- **Tags for what you save:** set tags once (for example *place, night*) and every file you save gets them, plus **wikimedia commons** (where it came from).
- **More filters** (closed at first): **Quality** (quality images, or featured pictures: the very best), **At least** this many pixels wide or high (**Background preset**: a tall photo at least 1900 px high, quality images), a **Category** (and its sub-categories), what it **Shows** (type a name and press **Find**, then pick the one you mean from Wikidata's list; it's never picked for you, because its matches are loose), and **Leave out** diagrams, maps, charts and logos (on by default) or other words. Point at a result's name for its description and categories.
- **Saving keeps it:** a WebP or GIF without a background is kept as a PNG (others become JPEGs), so it stays without a background.
- **For props: Background-less only** (in More filters): only pictures without a background, to use as a scene's thing or character: SVG drawings, and PNGs whose edges are see-through. Each picture is checked once (the search is slower the first time) and the answer kept. Results show **no background** or **has background** when it's known.

An SVG is saved as its **code** (cleaned like any other: no scripts, event handlers, outside links or processing instructions, 2026-12-08), never as a picture of it, so it stays sharp, shows in **SVG and code images**, and a drawn character can be rigged. Each saved file keeps its licence, author, **credit line** and source page. The thumbnails come straight from Wikimedia while you search.

**Openverse: free photos and illustrations** (**Catalog → Images → ＋ Add images → Online libraries → Openverse**): search hundreds of millions of openly licensed pictures (Flickr, museums, Wikimedia and more). Filters: the **kind** (photos, illustrations, artwork), the **shape** (tall fits 9:16 backgrounds), the **size**, **All licences**, and under **More filters** the file type and which sources to use or leave out. Only CC0, Public Domain and CC BY are shown unless you tick All licences. **Save** puts it in your images with its licence, credit and tags (plus **openverse**); **more like this** under a result finds similar ones. **More filters** also has **Background-less only (for props)**, as Commons does (pick PNG or SVG as the file type for more of them); results show **no background** or **has background**. Your saved pictures remember it too: choosing a picture with a background for a scene's thing or character marks it **has background** in the picker (it would show as a box).

**LottieFiles: free animations** (**Catalog → Images → ＋ Add images → Online libraries → LottieFiles**): search thousands of small vector animations made by real animators (a walking elephant, a spinning planet, a launching rocket) and **Save** what you need. Each result shows as a moving preview, with its size, its creator and how often it's been downloaded.
- **Sort:** best match (the default), most downloaded or most liked. Search is fuzzy, so only the first results are usually on-topic: one animal or object per search works best.
- **Left out unless you ask:** **user-interface animations** (loaders, spinners, buttons, progress bars; tick **UI animations too**), animations that look like a **brand, logo or famous character** (tick **Brands too**; they're marked and saving one asks first, because a file is only as safe as whoever uploaded it), and files over 3 MB.
- **Tags for what you save:** like Commons; everything also gets **lottiefiles** and **animated**.
- **More filters** (closed at first): the largest **File size** (smaller ones load and render faster), **Smoothness** (frames a second) and one **Animator**'s work only, for one style (or **only theirs** under a result). LottieFiles' search takes only words, so the studio works these out from the results. Each result shows its size, frame rate, downloads, likes and animator.
- **What's kept:** a picture (its still, so it works anywhere a picture does: pickers, thumbnails, a video's images) plus its animation file, with its creator, licence and **credit line**. They show in their own **Animations** section of your images; point at one to play it.
- **In a scene:** use it as a **thing**, and it plays, in the ▶ previews and in videos made on this Mac (the renderer draws every frame at its exact time). The Things block's size, place, entrance and **Moves** apply to it as to any thing. Many animations paint their own white or coloured background: the studio hides any shape that fills the whole frame, so the animal or object sits on your scene.
- **Licence:** free LottieFiles animations use the **Lottie Simple License**: free in your videos, including monetised ones, and free to change; credit isn't required (the credit line is kept anyway, and it's kind to use it). The animator still owns it: you can't sell the animation itself as your own. Animations that need picture files kept outside them are refused.
- The animations play with **lottie-web**'s light player, kept inside the app (`static/vendor/lottie/`), which never runs code from an animation file.

**One index of every image.** The studio keeps **`user-data/media/image-index.json`** up to date: every image with its name, kind (SVG or picture), tags, rig, file, licence and credit, in one file. AI agents read it first and use an image that's already here instead of searching online or making a new one.

**Demo catalog on this Mac.** Your images include 23 SVG examples, all in `user-data/media/images/library/` (your data, not the app's):
- **Characters** (rigged; tags *character, person, rigged*, plus *kid*, *elder*, *science* or *space*): Aarav (boy, blue t-shirt), Meera (girl, yellow kurta), Dadi (grandmother, saree), Dadaji (grandfather, kurta), Astronaut, Scientist (lab coat).
- **Places** (540×960, full-frame backgrounds; tags *place, background*, plus where): Moonlit sea, Beach at low tide, Village at dusk, City street, Classroom, Outer space, Forest, Mountains at sunrise.
- **Things** (tags *thing*, plus what): Moon, Rocket, Telescope, Book, Diya lamp, Tree, Earth, Light bulb, Moon mirror and laser.

**＋ → Draw a character / Draw a scene / Draw an object** opens a drawing board, with a faint guide you can hide:

**★ Your SVGs** (2026-11-30, among the ready-made shapes' groups) lists your own SVG images (search them) to **reuse what's already made**: click one to add it. Drawing a character, a rigged one's parts (ps-head, ps-arm-l, ps-eyes…) go onto the layers of the same name (the rest onto Body); anything else comes in as one shape on the layer you're on, sized to fit, to move, resize, flip or recolour. Save components on their own (a hat, clothes, a weapon) so they can be added here later.
- **Ready-made shapes** to start from, by category (click one to add it to its layer, then move, resize, flip or recolour it):
  - **Character:** faces (round, oval, square, long, pointed chin), hair (short, spiky, side part, long, bob, braid, ponytail, bun, curly, bald on top, cap), eyes (dots, shiny, big, happy, sleepy), closed mouths (smile, straight, grin, smirk), open mouths for talking (open, big open, small o), face details (eyebrows, cross eyebrows, nose, button nose, round or square glasses, moustache, beard, bindi, rosy cheeks, freckles), bodies (t-shirt, kurta, dress, lab coat, hoodie, robot), both arms (short or long sleeves, bare, robot) and both legs (trousers, shorts, boots, robot).
  - **Scene** (a 9:16 place): skies (day, sunset, night, a room's wall), sun, moon, cloud and birds, far away (mountains, hills, city skyline, the sea), the middle (tree, pine trees, house, hut, palm tree, street lamp), ground and water (grass, sand, sea, road, floor) and in front (bushes, flowers, fence, rocks).
  - **Object** (a thing, 200 × 200): shapes (circle, square, triangle, star, heart, speech bubble, arrow) and things (ball, book, gift box, cup, apple, flower, key, bottle, light bulb).
- **Layers:** a character's layers are its body parts (Hair behind, Leg left and right, Body, Arm left and right, Head and hair, Face details, Eyes, Mouth closed, Mouth open): whatever is on a layer moves as that part (🦴 marks the ones that move), and the open mouth only shows while talking (and while you draw on its layer). A scene's layers go from the back: Sky, Far away, Middle, Ground and water, In front. An object's: Behind, Main, Details, In front.
- **Tools:** ↖ select and drag (Delete removes, arrow keys nudge, Shift for bigger steps); **↶ undo** and **↷ redo** (⌘Z, ⌘⇧Z or ⌘Y; click the drawing first), ◯ ellipse, ▭ rectangle, ▢ rounded box, ✎ freehand pen, ╱ line; fill colour, line colour and line width; for the selected shape **−/＋** smaller or bigger, **⇆** flip, ⧉ duplicate, ⤒ bring to front, 🗑 remove, and for a character **⇋ copy to the other side** (a left arm becomes the right arm, mirrored). A new colour changes the selected shape (for a ready-made one, its main colour).
- **Start from a built character** puts the quick builder's shapes on the right layers, to change from there.
- **The preview** shows a character waving and talking, a scene being revealed as a place, and an object on its own. **Add to my images** saves it as SVG code: a character rigged (each layer becomes its part, turning where it joins the body), a scene tagged *place, background*, an object tagged *thing*.

**＋ → Build a character** is the quick way: a ready body (always the same shape and pose) where your choices swap the colours, hair, clothes and extras. It makes a rigged character without drawing: choose its skin, hair (short, long, braid, bun, curly, bald on top), hair colour, clothes (t-shirt, kurta, lab coat, top with a vest, saree drape, space suit) and their colours, and extras (shorts, glasses, bindi, moustache, beard). The preview beside the choices shows it waving and talking as it would in a scene. **Add to my images** keeps it in SVG and code images, tagged *character, person, rigged* (change the tags if you like).

### 3D objects: make them, look round them, move them

These need the **3D player** add-on (and the makers inside it).

**Make one:** **Catalog → Images → Add images → Make a 3D model**. Each step has **← Back**.

| Choose | Then | What you get |
|---|---|---|
| **Build from skeleton** | **Build a prop** | a ready prop (sword, shield, crown, lamp, pillar, throne…) that you change with sliders and colours |
| | **Build a character** | a person: body, face, skin, hair, clothes |
| **Draw from scratch** | **Draw a prop** | your own prop from boxes, cylinders, cones, balls and rings; **Sculta** can also cut one shape out of the others. Save it as a 3D thing, or as a recipe that then appears under Build a prop |
| **Make a 3D movement** | **Build from skeleton** | from sliders: raise a hand, wave, point, nod, clap, bow, sit, turn, shrug, pick something up, walk, run, jump, fight and more, or **Pose it yourself**: pick body parts and say where each starts and ends |
| | **Import a clip file** | a movement from a `.glb` file with the bone names the dialog lists |

A `.glb` you already have goes in with **Add images → Upload files → Choose 3D models**.

**Moving parts of a drawn prop:**
1. In **Draw a prop**, give a shape a **Part name** (*lid*, *door*, *handle*). Shapes with the same name make one part.
2. Choose what it **Turns around**: its middle, or its top, bottom, left or right edge, like a hinge.
3. In **Catalog → Templates → Movements → ＋ Add a movement**, choose **3D objects**, and move the part by its name. A lid hinged at its left or right edge opens with **turn** (a minus value turns the other way); a door hinged at its left edge opens with **twist**.

**Looking round a preview:** drag with one finger to turn it (across, or up and down to see it from above or below), or use the **Horizontal** and **Vertical** sliders under it. Swipe with two fingers, or hold Shift and drag, to move it. Pinch, or use a mouse wheel, to come closer. Double-click puts it back. The **?** on the preview says the same. This only changes the preview.

**The angle scenes use:** ✎ Edit → **🧊 View angle**, set Horizontal and Vertical, and save.

**Ask an AI agent:** it can make props and movements (Auto-pilot asks you first, as your permissions say) and look at a 3D object from any side before using it.

### SVG characters: rigged, so they talk, blink, wave and walk

A **rigged** SVG character is an SVG drawing whose moving parts are groups with these ids. The studio finds them (its card says *🦴 rigged: talks, blinks…*) and moves them in scenes made on this Mac; any part can be left out:

| Part id | What it does | Turns around |
|---|---|---|
| `ps-head` | nods a little while talking | its bottom (the neck) |
| `ps-eyes` (or `ps-eye-l` and `ps-eye-r`) | blinks every few seconds | its centre |
| `ps-mouth-closed` | shown when it isn't speaking | |
| `ps-mouth-open` | swapped with the closed mouth through each spoken word; give it `style="opacity:0"` so it's hidden in a still picture | |
| `ps-mouth-a` … `ps-mouth-h`, `ps-mouth-x` | **lip sync** (optional): one mouth for each kind of sound, shown in time with the voice; hide them like the open mouth | |
| `ps-arm-l`, `ps-arm-r` | wave, and swing while walking | its top (the shoulder) |
| `ps-leg-l`, `ps-leg-r` | swing while walking | its top (the hip) |

`-l` is the part on the **left of the picture**. To turn a part around another point, add `data-pivot="x y"` in the SVG's own units (for example `<g id="ps-arm-r" data-pivot="145 162">`). Draw the character standing, facing the viewer, with its feet at the bottom of the drawing; a tall shape works best (the demo ones are `viewBox="0 0 200 400"`). Ids inside are renamed when it's put in a scene, so two characters (or the same one twice) never mix.

### Things that move: whole, or by their parts

Every thing in a scene can keep moving after it comes in: the Things block's **Moves** setting (above) moves the whole picture, for any picture, SVG or not.

An SVG thing can also have **moving parts**, like a rigged character: groups with these ids. Then a bird's tail wags and its wings flap, a fan spins, a lamp's flame flickers. Any part can be left out, and parts move together with the **Moves** setting:

| Part id | What it does | Turns around |
|---|---|---|
| `ps-tail` | wags | its left edge (draw the tail on the left, or give a pivot) |
| `ps-wing-l`, `ps-wing-r` | flap together | the edge nearest the body |
| `ps-head` | tilts now and then | its bottom |
| `ps-eyes` (or `ps-eye-l`, `ps-eye-r`) | blink | its centre |
| `ps-ear-l`, `ps-ear-r` | twitch | its bottom |
| `ps-leg-l`, `ps-leg-r` | paddle, taking turns | its top |
| `ps-fin` | sways | its left edge |
| `ps-petals`, `ps-leaves` | open a little, rustle | their bottom |
| `ps-spin` | turns round and round (a wheel, fan, propeller, planet's ring) | its centre |
| `ps-glow` | glows brighter and dimmer | |
| `ps-flame` | flickers | its centre |

Add `data-pivot="x y"` (in the SVG's own units) to turn a part around another point; that's best for tails and wings. Draw it as it's seen in the scene (side-on for animals), filling its square. It's worth it for things that come back often, like a project's mascot animal; most things are fine with **Moves** alone. The sample bird (`static/template-samples/thing-bird.svg`) shows how.

**The first character in a scene speaks.** Its mouth moves through each word of the scene's narration (spread over the scene for now; with word timings from a timing model, it will follow the voice). The second character of a two-character layout is drawn mirrored, facing the first.

**Lip sync** (2026-12-11, off unless you turn it on): with a timed voice, a talking character's mouth takes the shape of each sound instead of only opening and closing. The studio works out the sounds of each word itself (English from the CMU pronouncing dictionary that ships with it; Hindi in Devanagari or in Latin letters by its spelling), turns them into nine mouth shapes, and keeps them in a small file beside the voice's audio (`<audio>.mouth.json`), so Compile reuses them. The nine shapes follow Rhubarb Lip Sync's naming:

| Shape | Layer | Mouth | Sounds |
|---|---|---|---|
| A | `ps-mouth-a` | lips pressed together | M, B, P |
| B | `ps-mouth-b` | a little open, teeth together | K, S, T, EE and most consonants |
| C | `ps-mouth-c` | open | EH, AE (bed, cat) |
| D | `ps-mouth-d` | wide open | AA (father) |
| E | `ps-mouth-e` | a little rounded | AO, ER (thought, bird) |
| F | `ps-mouth-f` | puckered | OO, W |
| G | `ps-mouth-g` | upper teeth on the lower lip | F, V |
| H | `ps-mouth-h` | tongue up behind the teeth | L |
| X | `ps-mouth-x` | at rest | the pauses between words |

- **Drawn characters:** draw the mouth's lip-sync positions (Catalog → Templates → Movable aspects → Mouth: *Lip sync A* to *Lip sync X*) as layers inside `ps-head`. With lip sync on, a character with at least one of A to H speaks with them; a shape it hasn't got is shown by the nearest one it has (C for D, B for G…), then by the open or closed mouth. A character with none keeps the open-and-closed mouth. These layers stay hidden whenever it isn't speaking with them (with lip sync off, a drawing that has them but no `ps-mouth-open` opens and closes with them).
- **3D characters:** the mouth opens as wide as each shape and rounds its lips for E and F (with a pucker shape such as `mouthPucker`, `viseme_O` or `viseme_U`, or the studio's own `f-mouth-pursing`). A model with only a mouth-open shape still opens and closes in time with the sounds.
- **Turning it on:** it's off by default, for 2D and 3D characters alike. A template's cast (**Lip sync: On**) turns it on for a character in every scene made from it; a scene's Pictures tab (**Lip sync**: As its cast says, On, Off) turns it on or off for one character in that scene. Off, its mouth only opens and closes.
- Words not timed (no timing model) keep the old open-and-closed mouth.

**Making your own:**
1. **In the studio:** Catalog → Images → **＋** → **Build a character** (quick) or **Draw a character** (from scratch), above.
2. **In a design app:** draw the character in layers, name the layers (groups) `ps-head`, `ps-eyes`, `ps-mouth-closed`, `ps-mouth-open`, `ps-arm-l`, `ps-arm-r`, `ps-leg-l`, `ps-leg-r`, export as SVG with layer names as ids, and add the file in **Catalog → Images**. Tag it *character*.
3. **Ask an AI agent:** paste this into Claude Code, with your description:
   > Read user-additional-features/agent autopilot/agents/main.md in the Pixel Studios folder, then user-additional-features/agent autopilot/agents/media.md, the part "SVG characters". Draw a rigged SVG character for Pixel Studios: <who: age, clothes, colours, hair>. Follow the rig exactly (ids ps-head, ps-eyes, ps-mouth-closed, ps-mouth-open with opacity 0, ps-arm-l, ps-arm-r, ps-leg-l, ps-leg-r, with data-pivot), viewBox 0 0 200 400, flat colours, no scripts or outside links. Add it with POST /api/images/code, tagged character, person, rigged.
4. **Copy a demo one:** open its file in `user-data/media/images/library/`, change the colours or shapes, and add it again with **＋ SVG code**.

**🦴 means rigged:** the character's parts are named, so scenes can move them (a skeleton). Its card says what it can do (talks, blinks, waves, walks, nods). Make any drawn character rigged in **＋ → Paste SVG code → 🦴 Make it move (rig)**, or build one with **＋ → Build a character**.

**Trying one:** pick the character in the scene's **Images** tab (or give a character in Components → Images the picture with **🖼**), pick the **Talking character** template (or a template with the Talking, Wave hello or Walk in block) for the scene, and press **▶ Generate on this Mac**. The ▶ previews on Catalog → Templates use two rigged sample characters, so they show the talking too.

**Using them:**

- **A project** picks the templates it uses and its default (its page → Default settings → Voice & style), so its videos keep one look.
- **A video** can choose another default, tick more templates for itself, and choose its own **music** (a Sound block) over the template's (its **Voice & style** tab).
- **A scene** can pick its own template and change it just for that scene (Clip tab → Scene → **Change the template for this scene only**): swap a block (for example the camera "Zoom on face" for the dramatic line), and change any block's settings (a slower zoom, another caption colour). **Save for this scene** keeps them; **↺ The template's settings** goes back. **▶** plays the scene's version, and **Instructions for this scene** shows exactly what a renderer would be given: the frame, the scene's words and pictures, and each part with this scene's values.
- **Each scene is checked against its template:** "needs 2 characters, has 1", "needs a place", "needs on-screen text", or "Krishna has no picture yet". **AI Scripts** shows the same check for each scene before you create the video.
- A template in use can't be deleted; neither can a block one of your templates uses.

![Resources → Templates](/guide/templates.jpg)

![A template on its own page: its blocks, the template playing, what it needs](/guide/template-editor.jpg)

![⑂ Split into clips: the script's parts become clips on the scene board](/guide/split-script.mp4)

1. Pick a project → **＋** (beside **Edit project**) for a **New video**. Type a title, an optional **script** (voiceover, on-screen text, notes), and one clip idea per line (most videos are 3–6 clips of 5 seconds). Then either:
   - **Create & start making clips**, or
   - **Save script for later**: keeps the title, script and clip ideas and starts nothing. Open it any time and press **Start making clips** (or **Back to script only** to park it again).
2. On a clip, click **Copy prompt & open Kling** (or whichever site). The site opens in a new tab with the full prompt on your clipboard.
3. On the site: paste (`⌘V`), choose the project's shape (9:16 or 16:9) if it has the option, generate, then **download** the video.
4. Back in the studio, the clip changes from *waiting* → *processing* → *ready* on its own.
   - You can start several clips at once.
   - Downloaded the video some other way? Use **or add a file…** on the clip (it copies the file in).
   - **↑ ↓** change the clip order.
5. When the clips are ready, click **Build**. Each clip is cropped and fitted to the project's shape and they're joined in order into `final.mp4`, in one go (plus the project's other formats). If you change clips or the crop afterwards, the page tells you to rebuild. While a scene is still being made (rendered on this Mac, or its video still being read), Build says which one and waits for you to press it again, instead of making a video without it.

**Resources → Branding → Watermarks** (the **watermarks add-on**: see **Add-ons**) is where watermarks are made, edited and sorted. Each is a **card** with its preview; the bar above filters them (text, pictures, waiting), searches and sorts. **Click a card** to edit it on **a page of its own**, laid out like the video editor: what it is on the left, a large canvas in the middle (the shapes above it), and where it sits on the right; **Save watermark** keeps it, and changes not saved yet wait while you look elsewhere. **✨ Make on a site** describes a logo and has an image site from Connections draw it: the prompt is copied, the site opens, and the first picture you download from it becomes the watermark (white made see-through if ticked). **Drag** a watermark onto a folder to move it in, or onto the list to take it out. **＋** opens the editor for a new one: a **picture** (a PNG with a see-through background works best; kept in `user-data/branding/watermarks/pictures/`, apart from Catalog → Images) or a line of **text** with a **font** (the Mac's own fonts), **colour** and **style** (shadow, outline, dark box or plain), with a live preview. **Where it sits** sets its default place, size and opacity for every video shape: pick a shape (9:16, 4:5, 1:1, 16:9, 2:3, 4:3) to see it there, and tick **Only for this shape** to give that shape its own place. Folders (the folder button; rename or remove on hover) group them; each watermark's folder menu moves it.

![A watermark's own page: what it is, a large canvas, where it sits](/guide/watermark-editor.jpg)

**One crop and watermark for the whole video.** The card **Crop & watermark for this video** sets them for this video only: choose **One crop for every clip of this video** and drag the box, so all its clips are cut to the same size, and pick its own watermark (or **None**). Both start as the project's (**The project's crop**, **Same as the project**).

**A clip's own crop and watermark.** Each clip's preview shows the video as it was downloaded, with what the crop cuts off **greyed out**, the site's watermark areas marked, and your watermark drawn on it. Press **✎ Crop & mark** under it to drag the box for that clip alone (edges and corners resize, the middle moves) and to give it its own watermark (or none), then **Save**; **Reset** puts it back on the video's. The most specific one wins: a clip's own, else the video's, else the project's. Undo works for all of them.

**🎞 Post production (2026-12-08, the film editor add-on).** Click a video's **🎬 Final video** card, then **🎞 Post production**: a video editor opens, laid out as Compile joins the video. Each scene is a piece on the **Video** track (the **Overlay** track above it is for pictures and clips drawn on top: higher tracks cover lower ones), and each scene's voice, each sound effect and the music are pieces on the **Voices**, **Sound effects** and **Music** tracks. Drag a piece to move it (a voice can run past its scene's cut into the next), drag its edges to trim it, drag the dots at its top corners to fade it, and press **S** to split it at the playhead (linked pieces split together; ⌥-drag moves a copy). **🔊 Detach sound** (right-click a scene) gives a scene's own sound a piece of its own, to start it before the cut or carry it on after. A piece's settings (on the right) have its volume, speed, fades, loop and fit; ❄ Freeze frame makes a still on the nearest free track above. Tracks can be renamed, hidden, muted, locked, and **⤵ ducked** (music goes quieter under voices). The bin on the left has the scenes, files you bring in from your Mac, and your Catalog's sounds, pictures and videos: drag one onto a track. ⌘Z undoes; ⌨ lists the keys. **⬇ Export** makes the edit the video's Final video, the one that's posted; the compiled one is kept, and **↩ Use the compiled one** (on the Final video card, or in the editor) switches back. The scenes themselves never change: the edit is a list of its own (`post-production.json` in the video's folder). A scene changed later keeps its place and trims where they fit (⚠). Compiling again makes the compiled video the Final video again, and the edit waits, out of date, for its next export. A scene added to the video later is pointed out once (add it from 🎬 Scenes). **Later on 2026-12-08:** every voice is in the editor (each scene's own and its voice pieces, a voice added later put in once; the bin's **🎙 Voices** lists them all, ⚠ marking one that starts outside its scene, which Compile leaves out); **never two pieces at once on one track** (trims stop at the next piece; a piece dropped where another is makes room: in before it on its first half, after it on its second half, the pieces from there on move later, linked ones and ⛓ sync-locked tracks with them, ⌘Z puts them back); a picture or clip can be **placed, sized, cropped and cut into a shape** (rounded, circle, heart, star, diamond) on the preview; **track functions** (🎧 solo; in a track's ⋯ menu: volume, opacity, colour, height, select all / after the playhead, ⛓ sync lock, move, duplicate, delete with its pieces; drag ⠿ to move a track); and **💾 Save** keeps the edit as a video of its own (a version), listed on the video's timeline under **🎞 Post production video**, after the Final video card (open, show in Finder, delete into Recently deleted). Only the project's main shape is edited; other shapes stay as compiled (the Final video card says so). A captioned version remembers which Final video it was made from: switching between the edited and the compiled one puts it out of date, and switching back makes it current again. Files brought into a video's edit and its stills go into Recently deleted and into a project backup with the video; a video's JSON export doesn't carry the edit. Without the film editor add-on, the button (and the switch) show a pop-up saying to contact the app administrator, and a video already using its edit keeps it.

**Safer post production** (code review 2026-12-08 #13–#19): one export or save at a time per video (opening the editor no longer clears that guard; each export writes its own temp file); ✕ waits for a save that's still sending, sends what changed meanwhile, and asks before closing if it couldn't be saved; ❄ Freeze frame works on a file brought into a studio video; a piece copied in another editor isn't pasted here (its files are that editor's); Corners at 0 % are square in the export as in the preview, and a fade is at most half its piece in the inspector, the preview and the export alike; a phone video stored on its side is placed and cropped as it's shown; and ⬇ Export says so when a scene was remade or taken out while the editor was open ("close the editor and open it again") instead of exporting something other than the preview.

**With the keyboard** (code review 2026-12-08 #43): Tab reaches each piece on the timeline, and Enter or Space selects it (⇧ adds it to the selection); a focused slider keeps its arrow keys and a focused button its Space and Enter (they no longer move the playhead or play).

**Keeping a copy without posting.** **⬇ Export a copy** (under the finished video), **⬇ Export** next to each other format, and **⬇ Export** under each clip (that clip cropped and fitted on its own) save a copy in `user-data/work/exports/` and show it in Finder. Copies are named after the video and never replace an earlier copy ("… (2).mp4").
**Faster copies** (2026-12-01): each ⬇ has a speed menu beside it (**1×** as built, 1.25×, 1.5×, 1.75×, 2×, 2.5×, 3×). A faster copy plays that much faster, its sound too at the same pitch, and is named with its speed ("… (1.5x).mp4"). The video itself stays as built. The menus follow the last speed you picked.
6. The video's page shows where it can go. Press **Open Instagram dashboard** or **Open YouTube dashboard** to post it.

### Where downloads go, and how the studio knows which site they're from

**Set your browser to download into the studio's inbox, `user-data/downloads/`.** In Chrome: Settings → Downloads → Location → Change… (**Settings → Storage… → Copy path** gives you the full path). Or turn on "Ask where to save each file" and pick that folder. You can add other folders to watch in **Settings → Storage…**.

**Each video is matched to its site.** Your Mac tags every downloaded file with where it came from (Finder → Get Info → "Where from"). When a new video lands in the inbox:

1. The studio reads that tag and finds the **waiting clip whose site it is**. A Kling download goes to the Kling clip even if a PixVerse clip has been waiting longer.
2. It moves the original to **`user-data/downloads/<site>/<video>/`**, and the clip shows *✓ Downloaded from Kling (app.klingai.com)*.
3. A video from a site **no waiting clip uses** (say a Canva export) is **left alone** in the inbox.
4. A video **with no tag** (rare) goes to the oldest waiting clip, marked *Source unknown, check it's the right video*. Turn that off in **Settings → Storage…** to make the studio skip untagged videos.

It only looks while a clip is *waiting*, only at video files (`.mp4 .mov .webm .m4v`) that appeared after you clicked *Copy prompt & open*, and never inside subfolders. If a site's downloads stay *waiting*, its videos probably come from another domain: check "Where from" in Get Info and add that domain to the site.

**Tip:** for voiceover, music or on-screen captions, open `final.mp4` in the free CapCut app first, then add the edited file back to a clip.

---

## AI Scripts: scripts from an AI agent

> **Needs the *agent autopilot* add-on** (`user-additional-features/agent autopilot/`). Without it, this page says **"Agent autopilot cannot connect"**, with what an agent can do with it (write scripts, make and change videos and projects, look after the library, plan, render, publish when asked) and **Ask the administrator**; what you saved stays in `user-data/`.

![AI Scripts: copy the message, your agent writes, you review and create](/guide/ai-scripts.svg)

![AI Scripts: a card per script, grouped by project](/guide/ai-scripts.jpg)

![Opening a script from its card](/guide/ai-scripts.mp4)

Let an AI agent (such as Claude Code) write scripts, then decide yourself which become videos.

1. Open **Resources → Concepts → AI Scripts**. Press **＋** (**Ask an AI agent for scripts**), pick the project and how many scripts you want, press **Copy message**, and paste it to your agent. It tells the agent where the rules are (`user-additional-features/agent autopilot/agents/main.md`) and to only write into the inbox.
2. Press **⟳ Refresh** on AI Scripts to see the agent's scripts (the page doesn't look for them by itself), one card each: title, script, clip ideas, Instagram caption and YouTube text, plus the agent's **notes** (sources, doubts, questions). The left menu shows how many are waiting.
3. Read and change anything. Pick a **Project** if the agent didn't (or named one you don't have). **Save changes** keeps your edits in the script's file for later.
4. Then:
   - **Create & start making clips**: makes the video and starts it, like *Create & start making clips* in a project.
   - **Save as script for later**: makes a script-only video you can start later.
   - **Set aside**: you don't want it. Nothing is deleted: it moves to `user-data/work/agent-scripts/discarded/`.

   Made videos open straight away. The caption and YouTube text go to every account the project posts to (you can still change them per account in the dashboards). Used scripts move to `user-data/work/agent-scripts/done/`.

Nothing is created or posted until you press one of the Create buttons. An agent can also drop script files into `user-data/work/agent-scripts/` while the studio is closed; they'll be waiting next time.

## Auto-pilot: chat with an AI model that makes things

> **Needs the *agent autopilot* add-on** (`user-additional-features/agent autopilot/`). Without it the page says **"Agent autopilot cannot connect"**.

Tell an AI model what you want ("Write a 30-second video about why cats purr for Funny Animals, then build it") and it does the work in the studio, step by step, while you watch. It uses the same guides an AI agent such as Claude Code reads, and your User's instructions. **What it's told:** your User's instructions and Auto-pilot's Rules in every chat; a project's own instructions and Creation style picks whenever it opens or writes for that project (they win for that project); your own guides (Story writing and the rest) as a **list only**: it, or the model writing a video document, asks for a guide when the task needs one, and the chat says which guides were read.

**1. Connect a model: Connections → AI agents.** Press a provider (the list comes from the add-on's `resources/configs/providers.json`: Groq, Google AI Studio (Gemini), OpenRouter, Mistral, Cerebras, Anthropic, OpenAI, and on this Mac FreeLLMAPI, Ollama, LM Studio) or **Other** (any OpenAI-style address). In its pop-up:
- **Details:** name, API style (openai, anthropic or gemini), plan (free, free + paid, paid; an address on this Mac is always *local* and never paid), the address, and **your key**. Paste the key yourself: it's kept on this Mac only (in the add-on's `user-data/autopilot/keys.json`, readable by you alone), sent only to that provider, and never shown again (not in the page, the chats or any log). **Remove key** forgets it.
- **Models:** **Fetch the list** asks the provider which models it has and lists the ones not added yet: tick some and **Add ticked**, or **Add all** (type in the filter first, e.g. *gemini*, to add all of those). Press **Save** to keep them. For each model tick **Tools** (it can call tools: needed to talk and plan) and **Sees** (it can look at pictures), and give its context size, requests per day and prices if you know them. **Off** keeps a model without using it. Each column has a **?** saying what it does.
- **Test:** asks one model to reply "OK" and shows how fast it answered.

The cards show whether a key is saved, the last test and how many requests went to each today.

**2. Open Auto-pilot** (left menu, under Compiling). Chats are down the left (each has its own address, `/autopilot/<chat>`), the chat is in the middle, settings on the right.
- **The list of chats:** 📌 pinned ones first, then by day (Today, Yesterday, Last 7 days…). **Search chats** looks in their names and in everything said or done in them, and shows the words it found. **Rename** a chat by double-clicking it (or F2); Enter saves, Esc doesn't. **Delete** a chat with the Delete key or a right-click on it (it asks first). Double-click a chat's title to rename it. **This chat** (side panel) has **Rename**, **📌 Pin** (a pinned chat stays at the top and can't be deleted until you unpin it), **Export** and **Delete chat**. What you've typed and not sent stays with each chat (a *draft* mark in the list), in this browser.
- Type and press **Enter** (Shift+Enter for a new line). Each thing it does shows as one line (✓ or ✕); click a line for the details. Its answers say which model wrote them; ⧉ on a message copies it, and **↓ Newest** (or *New messages*) appears when you've scrolled up. Type **/** for your **saved prompts** (see Rules & prompts): `/short topic=cats` fills the prompt's `{topic}`, and it asks for any fill-in you didn't give.
- **Approval cards:** anything set to *Ask me* stops and asks: **Allow once**, **For this chat** or **Deny**. Deleting needs you to **hold** the button. **What it will run with** shows the tool's real values: change any of them before you allow it (it runs with yours, and Auto-pilot is told what you changed). With **Deny** you can write **why not**; Auto-pilot is told and follows it. The card asking to use a paid model says what that answer may cost (when the model's price is set). A desktop notice tells you when a chat waits for you while the tab is in the background (allow notices once when asked).
- **Stop** stops after the step under way; **Continue** goes on after a stop, a step limit or a model running out.
- **Builds** (making a video's voices, generated cards and scenes, then compiling) and **saving a 3D character** run in a studio page, like **▶ Make all**. An open tab that has shown Auto-pilot takes them one at a time and reports back to the chat. When none is open, the studio opens Google Chrome by itself, hidden, does them, and closes it two minutes after the last one: you only chat (**⚙ Settings → Jobs → Open a hidden page by itself** turns this off).

**3. The side panel** (this chat, and today's usage) **and ⚙ Settings** (a pop-up from the button next to the Auto-pilot heading, with what every chat shares: Jobs, Permissions, Rules & prompts, Caps; each change is saved as you make it):
- **This chat:** the model, tokens and money used, drafts, builds, and what it made or changed (with links). **Revert** puts it back: videos and projects it made go to Recently deleted, and videos it changed get their earlier version back. Also **Rename**, **Export** (the chat as a Markdown file: what was said, each step, the questions and answers, what it made) and **Delete chat** (what it made stays).
- **⚙ Settings → Rules & prompts:** **Rules for every chat** are told to every model in every chat, and to the one writing video documents (for example “Videos are 30 seconds. Front views.”), as well as your studio's own instructions; kept as `rules.md`. **Saved prompts:** a name and a text with `{fill-ins}`, used as `/name` in the chat box.
- **⚙ Settings → Jobs:** which models do each job, in order: **Talking and planning**, **Writing video documents**, **Reading and checking**, **Looking at pictures**, **Summarising**. When a model runs out of requests or tokens (or is too small, or can't use tools or see) the next takes over, and the chat says so ("Switched from … to …: limit reached"). So does an answer that's no use: empty, a tool call that can't be read, or no video document when one was asked for. A model that hit a limit rests (2 min, then 10 min, 1 h, a day if it keeps happening, or as long as the provider says). An empty job uses Talking and planning's list, else models on this Mac, then free ones, then paid ones.
- **⚙ Settings → Permissions:** for each group of tools **Allowed**, **Ask me** or **Never** (and a tool on its own if you like: **As its group** means that tool follows its group's setting). Every group and every tool has a **?** saying what it does. Groups that aren't installed in your studio (each group is a folder of the add-on) are listed under **Not available**: contact the app administrator to get them. The groups cover everything the site does: *Reading the studio*, *Reading the guides*, *Looking at pictures*, *Writing and checking video documents*, *Creating and changing videos and projects*, *Scenes and video settings*, *Pictures and cards* (Openverse and Commons too), *Drawing pictures* (SVG with movable parts, variants, crops, the drawing desk's shapes), *Templates and blocks*, *Movements and movable parts*, *Voices and the voice studio*, *Sounds and music*, *Film editor*, *Watermarks*, *3D characters*, *Ideas* (all Allowed at first), *Building videos*, *Models on this Mac*, *Changing your instructions, styles and guides*, *Deleting* (to Recently deleted; these four Ask me at first) and *Publishing* (Never at first). *Settings, sign-ins and backups* stay yours (Not available). With every group on, a model is offered over 100 tools: a small model with a short context does better with groups it doesn't need set to **Never** (they're then not offered at all). **Pause Auto-pilot** stops every tool in every chat. **Paid models:** Allowed, Ask me (a card before the first paid answer in a chat) or Never. Also the most steps for one message (30) and switches for one call (6).
- **What the models know:** the writing model gets the studio's resources in short lines (templates and blocks, the project's voice cards and cards, voice emotions, movements, movable aspects, Catalog pictures, sounds, background videos, watermarks, generators, models on this Mac) and is told to use them all for a complete video, naming only those ids; it may ask for the format guides (templates.md, media.md, local-models.md…) and your own guides before writing. The chat model can read the same list (*studio_resources*).
- **Usage:** today's tokens and money, each model's requests ("3 of 6 today"), which models are resting and until when, and when one will run out at today's pace. **⚙ Settings → Caps** (0 = none; *⚙ Caps…* under Usage opens it): tokens per chat and per day, money per chat and per day. A token cap stops the chat and says which. A **money cap** leaves paid models out: free models and ones on this Mac go on (the chat says so), and it stops only if none of them can answer. The top of the page and This chat show what's used against the caps ("$0.40 of $2.00").

**On its own:** `user-additional-features/agent autopilot/start.sh` runs a private studio of its own (the add-on's `user-data/`, port 8771) and opens just the Auto-pilot page; your main studio isn't touched (see the add-on's `user-standalone-launch-instructions.md`).

Chats, settings, usage and keys are in `user-additional-features/agent autopilot/user-data/autopilot/` (deleted chats in its `chats/deleted/`).

## Default settings in a project

A project's page has tabs along its top: **Videos** (its videos, with the player), **Default settings**, **Branding** (crop, formats and watermarks), **Components** (sub-tabs **Images**, **Videos** and **Audio**; 2026-11-30) and **User instructions**. Its **Components → Audio** lists the sounds from Catalog → Audios this project uses (**＋ From your audio**, ▶ to listen, ✕ to take one off): **Default settings → Sound** lists them first for its music in turn. Switching tabs keeps anything not saved yet. Its top card shows its name with **＋** (a new video) and **Edit project**; open it for the description and a short list: **Made by** (its site, or *On this Mac, by* a local renderer, with its plan or note), **Shape**, **Publishes to**, and for a clipping project where its long videos come from and its credit and length (else **Every prompt**, the words added to each prompt).

**🎙 Voice studio, and a scene's voice three ways (2026-12-02):**
- A scene's **Voice** tab has three ways, as its BG tab has Picture / Video: **✨ Generate** (a voice model, as before), **⬆ Upload** (a voice file from your Mac becomes the scene's voice) and **🎙 Voiceover** (the voice studio). The voice it has shows above them, with ▶, wherever it came from.
- **The voice studio** (a scene's Voice → Voiceover, or Catalog → Audios → ＋ Add audio → 🎙 Voice studio): press the red button (or R) to record a take, with a 3-2-1 count-in, a level meter (red when it's too loud), pause, and your words scrolling as you speak. Takes and clips (a file, or any of your audio) play top to bottom: drag ⠿ to reorder, set where each starts and ends, a gap after it and its volume; click a waveform to listen from there. **✨ Clean**: cut the silence at the ends, remove rumble, remove background noise (light or strong), noise gate, de-ess, even out loud and soft words, level the loudness (or ✨ Make it clean for all the usual ones). **🎭 Voice**: a **Voice** dropdown (Natural, Deeper, Higher, Narrator, Giant, Chipmunk, Radio, Telephone, Robot, Cave, Autotune, then your own voices with ★; see *Picking a voice* below), pitch, speed, bass, treble, echo, sounds like. Opened on its own, it also has a **📜 Lyrics** box (see *Lyrics* below). **🔊 Sound effects** at moments. **🎚 Finish**: fades and loudness. ▶ Hear the result, then 💾 Save. ↶ ↷ (⌘Z) undo inside the studio. It's all done on this Mac with ffmpeg (no model): light on memory.
- **Kept like the generated voices:** an uploaded or recorded voice is in Catalog → Audios as a voiceover, tagged “uploaded voice” or “user recording” (generated ones are now tagged “generated voice”), and when it's a scene's voice its words are timed by the project's word timing (Default settings → Captions → Word timing for subtitles).
- **Each take has its own settings** (second pass, same day): click a take (or its ✨ 🎭 button) and the Clean and Voice tabs below are that take's ("Settings for Take 2"); ⧉ Same for every take copies them to all. A new take starts with the picked take's. Sound effects and Finish are for the whole voice.
- **Edit any voice in the studio:** Catalog → Audios → 🎙 Studio on any sound (a voiceover made in the studio opens with its takes and settings; saved as a new voiceover, the original stays), and a scene's Voice tab → 🎙 Edit in studio on whatever voice it has, generated ones too (saved as the scene's voice; the one before goes to Recently deleted).
- **Effects on voice cards:** every voice card (the project's Default settings → Voice, and a video's Setup → Voice) has 🎛 Effects: the studio's Clean and Voice settings, put on every voice that card makes right after it's made. Agents can set them in scripts (`effects` on a card; a video document's own `voices`).
- **Errors:** every error box and alert has ⧉ Copy: the whole error (what it said, the request, the studio's answer, the page and time), to paste into a chat.
- **🎵 Autotune** (a take's Voice tab): Off, Soft (natural, glides) or Hard (snaps to each note), with the key and major/minor found from the take itself ("find it", the default: the result says which key it found), or a key and scale you pick, or Chromatic (every note). Each moment moves to the nearest allowed note, so the voice still goes up and down. Light: the pitch is found every 20 ms and moved with ffmpeg.
- **Subtitles and your own voice:** an uploaded or recorded voice's subtitles are the scene's narration, each word at the moment you say it (the project's word timing listens to the voice and follows your pauses). If the voice says other words, its Voice tab says so and shows what it heard: **Use what it says as the narration…** (correct it first), or change the narration and press **⟳ Time its words**. Changing the narration never makes a model remake your own voice. (Voices uploaded or recorded before 2 December had wrong subtitle timings from a bug: they were taken off at start; ⟳ Time its words fixes them.)
- **✂ Split a take in two:** click its waveform where it should be cut (an orange line), then ✂; without a line it's cut in the middle.
- **Opened again as it was:** a saved voice keeps its takes and settings, so the studio (a scene's Voice → Voiceover → Open it again) shows them again to change.
- **Picking a voice, and your own voices** (2026-12-08): a take's **🎭 Voice** tab picks its voice from a **Voice** dropdown (the ready-made ones, then yours with ★; type to search when it's long). Moving a slider shows *Your own settings*. **＋ Save as my voice** keeps the take's Voice **and** Clean settings under a name of yours (type it, Enter); pick one of yours and **💾 Update it** (give it the take's settings as they are now), **✎ Rename** or **🗑 Delete** it (it asks first). Yours are in the same dropdown in every voice card's 🎛 Effects. Picking one copies its settings, so changing or deleting it later doesn't change takes or cards already set.
- **Lyrics** (2026-12-08): when the studio isn't opened from a scene (on its own with `start.sh`, or Catalog → Audios → 🎙 Voice studio), its **📜 Lyrics** box is yours to type or paste into: the words scroll while you record, and they're saved with the voice, each word timed (by the word-timing model when there is one, else spread over where you speak). 🎙 Edit opens the voice with them, and the studio's own page shows them under each voice.
- **Layers:** drag a row (⠿) up or down to reorder; the big text and the captions can be dragged on the screen too (or set Across and Down), as pictures can.

**Studio changes of 2026-12-02 (eight asked together):**
- **A video's own voices:** a video's Setup → Voice has voice cards too, as a project's Default settings → Voice does. Its scenes pick from the video's and the project's (Scene → Voice → Speaks with); a scene without a pick speaks with the video's ★ default, else the project's. The project's are listed under the video's.
- **Word timing (Whisper) in a project's Captions:** Default settings → Captions → *Word timing for subtitles* picks the word-timing model (Connections → Audio based → Captions; Whisper) that times each new voice, so the studio's own subtitles and the mouths follow the real words; *None* spreads the words evenly. (The caption site above it is something else: a site that captions the finished video.)
- **BG Elements:** Components → Elements is now called **BG Elements** (a project's page and a video's).
- **Custom template:** a scene that changed its template for itself shows *Custom template: <the template's name>* in Scene → Template, with **?** and **＋**. ＋ saves the scene's version as a template of its own (name, description, tags; its cast with each one's place from Layers, sounds, background elements and motion on top), and can make it this scene's template (its own changes cleared) and one of the video's templates. ↶ takes it back.
- **SFX is in Sound:** in the template editor (a template's page and a scene's template pop-up) SFX is a tab of 🔈 Sound, not a part of its own.
- **Text and captions in Layers:** 📐 Layers lists the big text and the captions with the pictures: ↑ ↓ (or To front / To back) puts them in front of or behind any picture, 👁 hides them in a scene. Put behind a picture, they're drawn with the pictures, so they move with the camera.
- **Motion on top is the template's:** a scene's BG tab no longer has the motion buttons: it's in the template editor → Backgrounds → *Motion on top* (a template's scenes all get it). The BG tab (a template scene: its ✎ pop-up → Backgrounds → 🖼 This scene's, since 2026-12-08) shows what a scene has, and ✎ Change opens its template pop-up there to change it for that scene only (None works too).
- **Custom layout:** Layouts has *Custom: as the cast*: as many characters as the cast has, each where you put it (Cast, Layers), none turned round by itself.

**Voice volume and loudness** (Default settings → Voice, and a video's Setup → Voice; 2026-12-02): how loud the scenes' voices are in the finished video (100 % as made, up to 300 %), and whether the finished sound is levelled to about -16 LUFS, as most reels are. Sound effects and music keep their own volumes; a limiter stops the loudest moments from clipping. Changing either means building the video again.

**A project's voices** (Default settings → Voice, 2026-11-30): besides the project's language, voice and voice model, **Voices of this project** keeps named voices as cards (**＋ A voice**): each has a name (Narrator, Kid, Guruji…), its **model** (any voice model in Connections, or the project's), its **voice** (a menu of that model's own voices: the card's model, else the project's, else the first voice model; changing the model clears a voice it doesn't have), how it's **made** (plain or expressive), its **speed**, its **language** and a note on who it is (agents read it). **★** marks the default: scenes without a pick speak with it. **Save voices** keeps them. In a scene's **Voice** tab, **Speaks with** picks one, or **Same as the scene before** (follows back, so a run of scenes keeps one voice and changes together); the **?** explains it. After changing it, make the voice again.

**Default settings** sets what each new video starts with; every video (and clip) can still change its own on its page. Its sections: **Cuts**, **Sound**, **Captions**, **Voice** (language, voice, voice made, voice model, and the emotion table), **Style** (subtitles, template, camera, how scenes are made, music mood, and **Templates this project uses**: the chosen ones, each with ✕ to take it off, and **＋ Add templates**, a pop-up with a tick for each template and a search) and **Thumbnails**.

**Changing a project changes its new videos only.** The videos it already has keep the settings they were made with (shape, crop, watermark, formats, cuts, sound, captions, voice & style, templates, prompt words, the thumbnail template and the posting texts), and the studio says how many kept theirs. To change one of them, change it on that video's page. (What isn't kept: the project's name, folder, picture, common images and the accounts its videos may post to.)

The defaults:
- **Cuts**: the parts cut out of every new clip when its video arrives (several allowed, from the start or before the end). They start as the site's timed marks in Connections (**↺** goes back to them).
- **Sound**: 🎬 **the clips' own sound only**, 🎵 **music instead** (new clips start with 🔇 on), or 🎶 **music over the clips' sound**. Tick tracks from **Catalog → Audios**: they're **given out in turn** to new videos (round robin: 1st video the 1st track, 2nd the 2nd, …), with a volume, fades and 🔁 loop. Or choose an audio site to **make one for each video** (a link on each video's Sound). A video follows the project's sound until you change its own.
- **Captions**: the caption site already chosen on each video's **Captions**.
- **Thumbnails**: the project's **template** with each video's title, **pictures from Catalog → Images given out in turn**, or none (YouTube picks).
- **Crop & watermark** come from the project too, as before. A **new project's crop starts by cutting away its site's watermark areas** from Connections; **⌖ Site's marks** in any crop box does that again.

Explanations sit behind **?** buttons: point at one to read it, click it to keep it open. All folding sections start closed, and close again when you change page or reload; groups in the left menu stay as you left them until a reload, so the menu doesn't fold away under your click.

**Collapsible sections look different by what they are:** page sections are cards with a blue arrow; settings groups (project settings, defaults) are panels with a blue stripe; folders (watermark folders, inbox groups) are folder tabs; small extras (the copied prompt, more details) are dotted links with ＋ / −; guide chapters are numbered.

**New project** asks first what the project does (**Video generation** or **Video clipping**; point at one to read about it) and its site (icons; point at one for its plan, notes and limit), then only its **basics** (name, topic, folder, description, picture). It starts vertical; the shape, prompt words, crop, watermarks and publishing are set afterwards in **Edit project**.

**A whole new project from JSON:** the **New project** pop-up has tabs along its top: **Set it up** (the form above) and **Import from JSON**, which opens its own tabs: **Paste JSON**, **JSON file** and **Format** (every field of a project, and of each video in it, with what it does; **Copy the format** and **Copy an example**, to give an AI agent). One document holds the project's settings (`project`: its name and site, which are needed, and anything New project and Edit project set: shape, style words, voice, subtitles, templates, captions, thumbnails, YouTube settings, accounts…; also its **voices** (named voices, which its scenes pick by name in `voice_pick`), its **creation style** (`styles`: a style of yours per header by its title, or `{title, text}` for a new one, added to your Creation style) and its own **instructions**), its common **images** (characters, places and things with their pictures from your images) and its **videos**, each in the video format (title, script, setup, images, every scene; `stage: "script"` to park one). Press **Check**: nothing is made yet. It says what it will make (the project, how many images, videos and scenes) and lists every problem with its fix, as a video's import does: a site or template with a misspelt name (the nearest is offered), a picture not in your images, a setting out of range (left out), a part it doesn't know. Then **Import** makes the project, its images and each video with its scenes, and opens the project. The format: `/project-format.json`.

### Lists as cards, and ＋ for new things

**Videos in this project** shows each video as a card (a frame of it, its clips and where it's posted), with the same filters as All generations, a search box and a sort menu.

![A project's videos as cards, with filters, search and sort](/guide/project-videos.jpg)

**AI Scripts** shows each script as a card in its project's group (filter: with clip ideas, with notes, no project, can't be read; search; sort): click one to open it in a pop-up. The **Idea Board** is laid out the same way: ideas as cards in their project's group (pinned first), with filters (pinned, with pictures, made into videos, not used yet), search and sort; click one to open it, ☆ pins it, and its **⋮** menu has Open, Make a video and Delete. **All generations** has a search box too.

**Making something new is a ＋ button**, not a box on the page: a new video (beside Edit project), a new idea (Idea Board), asking an agent for scripts (AI Scripts), a caption or hashtag set, a watermark. Each opens a pop-up (the watermark, its page).

![Making a new video: ＋ beside Edit project, then its title and clip ideas](/guide/new-video.mp4)

Hover labels and **?** explanations show over pop-ups too. Every pop-up has **×** at the top right. Closing one that has changes not saved yet (×, Esc or Cancel) asks first: **Save**, **Don't save** or **Keep editing**. Folding a section with changes not saved (a project's crop or defaults, say) asks the same.

**Resources** in the left menu holds **Concepts** (AI Scripts and the Idea Board), the **Connections**, **Branding** (Hashtags, Captions and Watermarks) and the **Catalog** (templates and Template blocks; it was called Templates). AI Scripts groups scripts by the project they're for. Every project picker (Idea Board, inbox, All generations) lists projects outside folders first, then one folding group per folder.

Icon buttons (📥 downloads folder, 📝 back to script, ⇤ ⇥ start/end here, 📋 copy the time, ✂ crop & watermark, ↺ reset, ⬇ export, 📂 show in Finder, 📎 add a file, 🗑 delete, 🔁 loop) show their name when you point at them.

**📎 (add a file)** on a clip takes that clip's video from a file on your Mac. Use it when a download wasn't picked up by itself (it came from another address, or you saved it somewhere else), when you made or edited the clip in another app, or for footage you filmed yourself.

## Editing before the clips are joined

A clip's **Trim, speed & sound** opens under the player with **⏱**:

- **✂ Cut a part** takes parts out. The first press cuts every time the site's watermark shows that isn't cut yet (the project's **Defaults → Cuts**); after that, each press adds one second from where the clip's player is. Set its from/to; × keeps it again. Several cuts are allowed.
- **Names:** every clip has a name of its own from when it's made ("Clip 4": the next free number), and **moving clips never renames them** (2026-12-08; before, an unnamed clip was labelled by its place, so reordering changed its label). Double-click a clip's name to rename it; Enter keeps it, Esc doesn't, empty gives it a "Clip <n>" name again. Clips made before 2026-12-08 without a name kept the label they showed then.
- **Time precision:** ⚙ ▾ → **Site Settings** → **Time precision** sets how exact times are, everywhere they're shown, typed or copied (📋): 0.1, 0.01 (the default) or 0.001 s.
- **Start / End**: where the clip starts and ends, in seconds. End starts as the clip's full length, which is read when the video arrives and saved with the clip (older clips get theirs read the next time they're opened). **⇤ / ⇥** take the time from the player, and **📋** shows the player's time as it plays and copies it to the millisecond (0.001 s), to paste into Start or End.
- **Speed** 0.5× to 2×, **🔊/🔇** mutes its sound, and **🎬/🚫** leaves it out (it stays in the list but isn't joined). These are toggles: lit up when on.
- Drag a clip's card on the scene board to change the order.

Nothing is cut or copied: it's all applied when you press **Build** (and to exported clips). Undo works for every change. New clips from a site with a start or end mark (Connections) come already trimmed by that much.

## Scheduling posts

In the dashboards, **⏰ Schedule…** next to Upload picks a day and time.
- **Instagram:** its API can't schedule, so Pixel Studios uploads it at that time. Keep the studio running (and the Mac awake). If the studio wasn't running then, nothing is posted later by surprise: once it's more than 15 minutes late it's marked **missed**, and you upload it or schedule it again.
- **YouTube:** choose either the same (Pixel Studios uploads it then), or **Upload now as private; YouTube makes it public then**, which works even with the Mac off.
- A scheduled video shows **scheduled** with its time and a **Cancel** link. Build it before the time, or it won't go out. **Upload** is refused while the studio is to post it at a set time (it would go out twice): cancel the schedule first.
- If **Upload now as private; YouTube makes it public then** fails, its time is cleared and the error says so: upload it again to post it now, or schedule it again.
- **Refresh stats** on Instagram: a post deleted there shows *not found on Instagram (deleted?)* under its video; the others' numbers still come in.
- Scheduling needs the **publishing add-on** (see **Add-ons**). A post scheduled earlier that comes due without it (or without that platform's folder) isn't dropped quietly: it's marked **failed** with *Publishing cannot connect. Ask the administrator.*, an alert says so, and the video's **Publish** tab shows it.

## YouTube thumbnails

**One setting decides (2026-12-01):** what a video without a thumbnail of its own gets is set in one place, the project's **Default settings → Thumbnails** (the project's template with the title, pictures given in turn, or none). Edit project's YouTube section keeps the template picture and says which mode is on, with **Change it**. (The old "Use it for every video…" box is gone; projects that had it off on the template read as "none".)


Under the finished video, **YouTube thumbnail** sets the picture YouTube shows (preparing it needs no add-on; sending it is the YouTube publishing folder's):
- **🖼 From your images…**: opens your pictures in a pop-up (search and tag filter) to pick one from **Catalog → Images** (upload your own there, or make one on an image site, download it and add it). **Make one on an image site ↗** goes there.
- **Keep in Images** saves the thumbnail you made (a frame, the template with the title) in Catalog → Images, to use again.
- **A frame of the video**: slide to the moment (with the video loaded, it follows) and **Use this frame**.
- **Upload a picture…** of your own.
- **Use the project's template**: in **Edit project → YouTube → Thumbnail template**, choose one picture for the whole project, the title's colour and place (top, middle or bottom). Each video's **title is written over it**. With **Use it for every video…** ticked, videos without their own thumbnail get one made from it when they're uploaded.

It's sent right after the video. YouTube takes custom thumbnails only from **verified** channels (YouTube Studio → Settings → Channel → Feature eligibility), and Shorts mostly ignore them. If YouTube refuses, the video is still posted and the dashboard says why.

## Scene voices, plain or expressive

A scene the studio makes can have its **voice made on this Mac** by any voice model in **Connections → Audio → Locally hosted** (goonj, Kokoro, or one you add later). On a video's clip, open **🎙 Voice** and press **🎙 Make the voice** (**Make it again** replaces it; the old one moves to Recently deleted). The voice goes into **Catalog → Audios** under **Scene voices**, in a folder for its video. At **Build**, each scene's voice is mixed into the finished video by itself, from its scene's start to its end, in the scenes' current order (music stays as it is; a voice you also added by hand as a sound isn't added twice). Making the voice also sets the scene's **Length** to the voice plus 0.8 s, unless you set a length yourself. If you also have a word-timing model (whisper.cpp), the voice's words are timed too (the words shown are always your narration as written; whisper only says when each is spoken), so a talking character's mouth follows them and the scene lasts as long as the voice.

How it's spoken is set in the project's **Voice & style** (or a video's **Setup → 🎙 Voice**):
- **Voice made → Expressive** (**new projects start with it**, since 2026-11-28; projects made before keep what they had). Then:
  - **Line by line:** the narration is spoken one line at a time (each line break and each sentence), or the scene's own **Lines**.
  - **Emotions:** each line has an emotion (neutral, happy, excited, curious, calm, sad, serious, dramatic, whisper, angry, or your own) and an **intensity** (0 to 1, how strongly). An emotion's **speed** is sent to the voice model; its **pitch**, **volume** and **reverb** are put on afterwards by the studio.
  - **Pauses:** each emotion has a pause after its line, a line or scene can set its own **pause after**, and you can write `[pause 0.6]` anywhere in the words for a 0.6 s pause.
  - **Joining:** the lines are joined into one voice, and the words are timed as above.
- **Voice made → Plain** (what older projects use, and what an empty setting means): the narration is read in one go.
- **Voice model:** which model speaks (empty = the first voice model in Connections).

On each scene (🎙 Voice, when the voice is Expressive): **Emotion**, **Intensity**, **Speed** (× normal), **Pause after**, and **Lines**: one line each, like `(excited 0.8) Banana थोड़ा सा radioactive होता है! [pause 0.6]` then `(calm) लेकिन डरने की कोई बात नहीं।`. Empty Lines = the narration, a line per sentence.

**The emotion table** (Edit project → Voice & style → **Emotion table**): every emotion's speed (× normal), pitch (semitones), volume (dB), reverb (0 to 1) and pause after (seconds). Change any number, add your own emotions, or go back to **↺ The studio's table**. It's the project's own, used only by expressive voices.

## Sound: music and voiceovers

**Catalog → Audios** keeps your **music and voiceovers** (**Add audio files…**: MP3, M4A, WAV, AAC, OGG or FLAC, in `user-data/media/audio/`), each with a name and a note for its licence (the small buttons at the bottom of a sound's card open it in the voice studio, change what it was made from, or edit its details; hold the pointer over one to see which), and lists sites to find or make them (free music libraries, AI music, AI voices), with what their free plans allow. A track only plays when you press play.

On a video's page, **Final video → Sound** mixes them in when it's built:
- **The clips' own sound**: 0% (silent) to 200%.
- **+ Add a sound** (up to 8, for music, voiceovers and effects) opens your audio in a pop-up as cards (▶ to listen first, filter music, voiceovers or effects). Each sound is then a card: **▶** plays it, **Change** picks another, × removes it, and below are its **volume**, **plays from … to …** (seconds into the video; empty to = until the end), its **fade in** and **fade out**, **from** where in the track, and **Loop** (for music shorter than the video).
- The sound fades out over the last second. **Save**, then **Build**.

**Licences matter:** free AI music (Suno's free plan, ElevenLabs' free plan) is non-commercial; YouTube Audio Library music is safest for Shorts; Pixabay tracks can draw a Content ID claim you dispute with its licence. The notes on each site say which.

## Local models: tools and models on your own Mac

Pixel Studios comes with **no models**. You add the ones you want, and they run on your Mac only (at `127.0.0.1`). The studio doesn't know any particular model. It knows **roles** and what each role's address answers, so any model that answers the same way can be plugged in, and swapped later without changing the app.

**Models set up on this Mac** (all free, all running locally):

| Model | Role | What it is | Folder |
|---|---|---|---|
| **goonj-1-82M** | Voice | Kokoro-82M fine-tuned for Hindi, Indian English and Hinglish, 15 voices (BH-Builds, Apache 2.0). PyTorch on the CPU. | `user-data/models/goonj-voice/` (about 1.4 GB) |
| **Kokoro-82M** (ONNX int8) | Voice | A small, fast voice, best in English, with four Hindi voices (hexgrad, Apache 2.0), run with onnxruntime and espeak-ng. | `user-data/models/kokoro-voice/` (about 300 MB) |
| **whisper.cpp** + the *base* model | Word timing | Finds when each word is said, for captions and sound cues (ggml-org, MIT). Built from source with Metal. | `user-data/models/whisper-timing/` (about 250 MB) |
| **HyperFrames** + its headless Chrome | Renderer | Turns an HTML scene into an MP4 (HeyGen, Apache 2.0). Needs Node 22+ and ffmpeg. | `user-data/models/hyperframes-render/` (about 340 MB) |
| **Anything V3** (Draw Things build) | Image maker | Anime-style pictures from words (Stable Diffusion 1.5), run with **draw-things-cli** on the M1, offline. About 30–45 s a picture. | `user-data/models/anything-v3/` (about 3.5 GB) |

The macOS voices (Lekha for Hindi; Rishi, Aman and Tara for Indian English) are also free and already on a Mac. They'd need a small host, like the others, to be added.

### Roles and what they answer

Every model is reached at `http://127.0.0.1:<its port>` and answers the same way for its role:

| Role | Address | Gets | Gives back |
|---|---|---|---|
| All | `GET /health` | | `200` and `{"ok": true, …}` once it's ready |
| **Voice** | `POST /speak` | JSON `{"text", "language": "hi" \| "en" \| "hinglish" \| "auto", "voice", "speed": 0.5–2}` | the audio (`audio/wav` or `audio/mpeg`) |
| **Word timing** | `POST /timings` | the audio as the body, header `X-Language` | JSON `{"words": [{"word", "start", "end"}], "text"}`, times in seconds |
| **Renderer** | `POST /render` | JSON `{"html", "width", "height", "fps", "duration", "files"?}`: the scene's HTML and CSS animations; `files` names videos it plays (`{"bg-0.mp4": "/path/on/this/Mac.mp4"}`), to copy next to it | the video (`video/mp4`) |
| **Background remover** | `POST /cutout` (`?crop=1` trims to the subject) | the picture's bytes as the body (JPEG, PNG, HEIC, WebP…) | a PNG of the subject on a see-through background (`image/png`); `422` when it finds no subject |
| **Image maker** | `POST /generate` | JSON `{"prompt", "width", "height"}` | a picture (`image/png`), or JSON `{"images": [base64 PNG, …]}` (the first is used); Generate uses it |
| Music maker, Other | `GET /health` | | for later roles; added and checked the same way |

A model can also be a **web page** of its own (for example a local image tool with its own screen). Then the studio starts it, and **Open ↗** opens its page.

### A model's folder

Each model lives in **its own folder**, normally inside `user-data/models/`, with everything it needs:

```
user-data/models/goonj-voice/
  pixel-host.json   ← describes it to the studio
  serve.py          ← the small host: loads the model, answers its role's address
  model/            ← the model's files
  .venv/            ← its own Python packages (so models never clash)
```

`pixel-host.json`:

```json
{
  "name": "goonj voice (Hindi, Indian English, Hinglish)",
  "role": "voice",
  "type": "service",
  "start": "./.venv/bin/python serve.py --port {port}",
  "port": 9103,
  "health": "/health",
  "idle_minutes": 10,
  "start_timeout": 180,
  "languages": ["hi", "en", "hinglish"],
  "voices": ["hi_meera", "en_priya"],
  "note": "Anything you want to remember about it"
}
```

| Field | Meaning |
|---|---|
| `role` | `voice`, `timing`, `render`, `image`, `music` or `other` |
| `type` | `service` (answers the role's address) or `page` (has a web page; add `"page_path": "/"`) |
| `start` | The command that starts it, run inside its folder. `{port}` is replaced with its port, and `{folder}` with its folder (also in `$PS_FOLDER`), which works inside quotes too, as in `"{folder}/venv/bin/python" serve.py`. Leave it empty if you start it yourself. |
| `port` | Its port on `127.0.0.1` (1024–65535), fixed and yours to choose. If something else is using it, the card says so: change it here. |
| `health` | The address that says it's ready, usually `/health` |
| `idle_minutes` | Stop it after this long unused (0 = never) |
| `start_timeout` | How long to wait for it to be ready, in seconds (big models take a while to load) |
| `languages`, `voices` | What it offers, shown in Connections and in Try (voices) |

**Rules for a host:** listen only on `127.0.0.1`, on the port it's given; answer `/health` quickly once it's ready; stop cleanly when told to; keep its packages inside its own folder; do one job at a time if it's heavy.

### Adding one

1. Put the model and its host in a folder (see the step-by-step setups below).
2. **Connections → Locally hosted → ＋** on the page for its role (voices and music in **Audio**, word timings in **Captions**, renderers in **Video**, image makers in **Images**). Its **Role** decides that page.
3. Type the folder (a name inside `user-data/models/`, or a full path), or press **📂 Choose…** to pick it in a Finder window. **Autofill** reads the folder's `pixel-host.json` and fills in the fields (name, role, port, start command, voices…); choosing a folder that has one fills them in straight away. Or fill them in yourself. **Start time limit** (with its **?**) is how long the studio waits for it to be ready after starting it. Press **Add**.
4. Press **Test**. The studio starts it if needed and tries a tiny sample: a voice says a line (**Try** lets you pick the text, language and voice), word timing times a short recording, a renderer renders a 2-second scene. The result plays on the card.

**On the card:** its status (stopped, starting, running, working, problem), **▶ Start** / **⏹ Stop**, **Test**, **Open ↗** for pages. Its **⋮** menu has Edit, Show its folder, Its log (what it printed: useful when it won't start) and Remove from Connections (its folder stays). The studio stops each model it started after its idle minutes, and all of them when the studio quits.

**Safety:** the studio only connects to `127.0.0.1`, and only runs start commands you saved. It never writes into a model's folder. Only add commands you trust.

**A renderer's watermark areas and times:** a local renderer's card has **⋮ → 🔲 Watermark areas & times**, the same editor as a video site's: if its videos carry a mark (a logo, an intro or an end card), set where and when, and new projects made on it start with a crop that cuts the areas away, and the marked parts of each clip are trimmed.

**Choosing them elsewhere:** a renderer can be a **new project's site** (Video generation → *On this Mac*, after the online sites) and can make single scenes (**Scene → Made → Another video site or model…**). Voices from voice models are offered in **Voice & style → Voice**. Where the next step is *opening a site* (caption sites, “make one on” audio and image sites), only online sites and local tools of the **web page** kind are listed: a voice or word-timing service has no page to open. **In a video's Clip tab**, a scene made on this Mac shows **Copy scene instructions** (the frame, its words, its images and its template's instructions, ready for an AI model or agent) instead of *Copy prompt & open*, and says which model makes it. A model a project uses can't be removed, or have its role changed, until that project uses something else.

**Generate on this Mac:** in a video's **Clip** tab, a scene made on this Mac (its project's site is a local renderer, or **Scene → Made** names one, or the studio makes it) has **▶ Generate on this Mac**. The studio draws the scene from its **template** (with this scene's own settings), its **place and character pictures** (the ones picked in its Images tab, else the ones ticked in Idea) and its **words** (on-screen text, and the narration as captions), then sends it to the renderer, which makes the clip's video at the project's size. A 5-second 1080×1920 scene takes about 15 seconds with HyperFrames. The clip then works like any downloaded one: crop, trim, Build. The ▶ previews on Catalog → Templates and in **Scene → Change the template… → Settings for this scene** are drawn the same way, so what you see there is what's made. **Not in it yet:** a voice (the narration is shown, not spoken) and real word timings (the captions are spread evenly over the scene); those come next. A scene needs a template; one without its pictures is made with that part left empty (it asks first).

**What a renderer gets** (for anyone writing a host for the `render` role): one piece of HTML that fills its frame (`position:absolute; inset:0`), with every movement as a **CSS animation** timed from 0 s and **no scripts**, so frame N looks the same every time it's drawn. Sizes are in `cqh`/`%` of the frame; pictures are inside it as `data:` addresses. The host sizes it to `width` × `height` and records `duration` seconds at `fps`.

**Together:** **Compile** uses them in turn for each scene that needs it: its voice, then its word timings (for the subtitles and the talking mouths), then its render; then it joins the scenes.

### Setting up common models, step by step

These are the exact steps used to set up the six models on this Mac. The small host for each one (the file that loads the model and answers the studio) **comes with the app**, in `src/main/python/model-hosts/<name>/`. The steps copy it into the model's own folder, install its packages there, download the model, check it by hand, and add it to Connections.

**Before you start (once):**

```bash
xcode-select --install
```

```bash
brew install ffmpeg cmake node
```

- **Apple's command-line tools** (git and the C/C++ compiler), **ffmpeg**, **cmake** (to build whisper) and **Node 22 or newer** (for HyperFrames; `node -v` shows yours). Node from nvm works too.
- **Python 3.11** from [python.org](https://www.python.org/downloads/macos/) for the two voices (tested with 3.11; `python3.11 --version` shows yours).
- **Google Chrome** in Applications, for HyperFrames.
- **Disk space**: about 1.4 GB for goonj, 300 MB for Kokoro, 250 MB for whisper and 340 MB for HyperFrames, plus a little while installing. `df -h ~` shows what's free.

Every block below starts from the **Pixel Studios folder** in Terminal:

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios"
```

#### Voice: Kokoro-82M, ONNX (light, port 9101)

A small, fast voice (hexgrad, Apache 2.0). Best in English; it has four Hindi voices (`hf_alpha`, `hf_beta`, `hm_omega`, `hm_psi`). espeak-ng comes inside its packages.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/kokoro-voice/model && cp src/main/python/model-hosts/kokoro-voice/* user-data/models/kokoro-voice/ && cd user-data/models/kokoro-voice
```

2. Install its packages inside the folder (about 2 minutes):

```bash
python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

3. Download the model (about 90 MB) and its voices (about 27 MB):

```bash
curl -L -o model/kokoro-v1.0.int8.onnx https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/kokoro-v1.0.int8.onnx
```

```bash
curl -L -o model/voices-v1.0.bin https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/voices-v1.0.bin
```

4. Check it by hand: start it, wait until it's ready, say a line, play it, stop it:

```bash
.venv/bin/python serve.py --port 9101 & until curl -sf http://127.0.0.1:9101/health; do sleep 2; done; echo
curl -s -o test.wav -H 'Content-Type: application/json' -d '{"text": "नमस्ते दोस्तों", "language": "hi", "voice": "hf_alpha"}' http://127.0.0.1:9101/speak && afplay test.wav
kill $!; rm test.wav
```

5. Add it: **Connections → Audio → Locally hosted → ＋**, type `kokoro-voice` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add** and **Test**.

#### Voice: goonj-1-82M (Hindi, Indian English, Hinglish; port 9103)

Kokoro-82M fine-tuned for Hindi, Indian English and Hinglish, with 15 voices (BH-Builds, Apache 2.0). It runs PyTorch on the CPU, so it's bigger and slower to load (about 10 to 30 seconds) than Kokoro, but sounds more natural in Hindi. Its host reads Devanagari as Hindi, English letters as English, and romanised Hindi words from the model's own word list as Hindi.

**With Pixel Studios' expressive voices (new projects use them):** goonj works with every voice feature of the studio, because they're all done by the studio itself, not the model: it speaks a scene **line by line** (one `/speak` per line), sends each line's **speed** from its emotion (goonj's host already accepts `speed`), and then adds the emotion's **pitch, volume and reverb** with ffmpeg, the **pauses** (each emotion's pause after, a line's own, and `[pause 0.6]` markers), and **joins** the lines into one voice, timed by whisper as before. New projects are already **Expressive**; pick **Voice model → goonj** in a project's Voice & style (or an older project's **Voice made → Expressive**) to use it (see **Scene voices, plain or expressive**).

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/goonj-voice && cp src/main/python/model-hosts/goonj-voice/* user-data/models/goonj-voice/ && cd user-data/models/goonj-voice
```

2. Install its packages inside the folder (about 1.2 GB, 5 minutes; includes PyTorch and spaCy's small English model):

```bash
python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

3. Download the model, its settings, its word list and its voices (about 330 MB):

```bash
.venv/bin/python -c "from huggingface_hub import snapshot_download; snapshot_download('BH-Builds/goonj-1-82M', local_dir='model', allow_patterns=['kokoro_hindi_final.pth', 'config.json', 'hinglish_lexicon.py', 'voices/*'])"
```

4. Check it by hand:

```bash
.venv/bin/python serve.py --port 9103 & until curl -sf http://127.0.0.1:9103/health; do sleep 2; done; echo
curl -s -o test.wav -H 'Content-Type: application/json' -d '{"text": "नमस्ते दोस्तों, aaj hum ek nayi kahani sunenge.", "language": "hinglish", "voice": "hi_meera"}' http://127.0.0.1:9103/speak && afplay test.wav
kill $!; rm test.wav
```

5. Add it: **Connections → Audio → Locally hosted → ＋**, type `goonj-voice` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

The model's own `kokoro_generate.py` doesn't run as published (it imports a file that isn't in its repository), so the host does that part itself.

#### Word timing: whisper.cpp with the *base* model (port 9102)

Finds when each word is said, for captions and sound cues (ggml-org, MIT). It's built from source for your Mac, with Metal. Its host uses only Python's standard library and ffmpeg, so it needs no packages.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/whisper-timing/models && cp src/main/python/model-hosts/whisper-timing/* user-data/models/whisper-timing/ && cd user-data/models/whisper-timing
```

2. Get the source and build the `whisper-cli` program (about 3 minutes):

```bash
git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git src
```

```bash
cmake -S src -B build -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_CXX_FLAGS="-isystem $(xcrun --show-sdk-path)/usr/include/c++/v1"
```

```bash
cmake --build build -j 4 --config Release --target whisper-cli
```

The `-isystem` part is needed on Macs where the command-line tools don't find the C++ headers (the build stops with `'array' file not found`).

3. Download the *base* model (148 MB):

```bash
curl -L -o models/ggml-base.bin https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin
```

4. Check it by hand with the studio's own sample recording:

```bash
python3 serve.py --port 9102 & until curl -sf http://127.0.0.1:9102/health; do sleep 1; done; echo
curl -s --data-binary @../../../src/main/python/model-hosts/samples/hello.wav -H 'X-Language: en' http://127.0.0.1:9102/timings
kill $!
```

It answers with each word and when it starts and ends, in seconds.

5. Add it: **Connections → Captions → Locally hosted → ＋**, type `whisper-timing` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

**For Hindi:** the base model gets English right but writes Hindi in Urdu script (the timings are still right). The *small* model (466 MB) writes Devanagari. Download it next to the base one and point `MODEL` near the top of `serve.py` at it:

```bash
curl -L -o models/ggml-small.bin https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin
```

#### Renderer: HyperFrames (port 9104)

Turns a scene's HTML and CSS animation into an MP4 (HeyGen, Apache 2.0). It starts through `start.sh`, which finds Node 22+ and ffmpeg on your PATH, in Homebrew or in nvm, so it also starts when the studio was opened from Finder.

1. Make its folder and copy its host:

```bash
mkdir -p user-data/models/hyperframes-render && cp src/main/python/model-hosts/hyperframes-render/* user-data/models/hyperframes-render/ && cd user-data/models/hyperframes-render && chmod +x start.sh
```

2. Install HyperFrames inside the folder (about 2 minutes):

```bash
npm install
```

3. Check its setup (it lists anything missing):

```bash
node_modules/.bin/hyperframes doctor
```

HyperFrames can also download its own headless Chrome (`HYPERFRAMES_CACHE_DIR="$PWD/cache" node_modules/.bin/hyperframes browser ensure`, about 150 MB). On this Mac that one never answered its pages, so the host uses Google Chrome when it's installed; set `HYPERFRAMES_BROWSER_PATH` to choose another browser.

4. Check it by hand: render a 2-second scene and play it:

```bash
./start.sh --port 9104 & until curl -sf http://127.0.0.1:9104/health; do sleep 1; done; echo
curl -s -o test.mp4 -H 'Content-Type: application/json' -d '{"html": "<div style=\"width:100%;height:100%;background:linear-gradient(#123,#456)\"></div>", "width": 540, "height": 960, "fps": 30, "duration": 2}' http://127.0.0.1:9104/render && open test.mp4
kill $!
```

A scene that plays a video (a background video from its BG tab) sends it as a file: the request also has `"files": {"bg-0.mp4": "/path/on/this/Mac.mp4"}`, and the host copies each one next to the scene before rendering, so `<video src="bg-0.mp4">` finds it (a video can't be put inside the HTML as a picture can). A host copied before 2026-11-29 doesn't know `files`: copy `serve.js` again (step 1) and restart it.

5. Add it: **Connections → Video based → Renderers → Locally hosted → ＋**, type `hyperframes-render` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

#### Background remover: Apple Vision (built into macOS; port 9105)

Apple's **Vision** framework (the same AI as **Copy Subject** and **Remove Background** in Photos and Preview) cuts the subject out of a picture. It's part of macOS 14 and later, so there's **no model to download**: it runs on the M1's Neural Engine, uses about 40–70 MB of memory and takes about 0.4 s a picture (the first one after a restart about 5 s, while macOS loads it). The host is a small Swift program (`cutout.swift`, built into `bin/cutout`) and a tiny server (`serve.py`, built-in Python only).

1. Copy the host into place:

```bash
mkdir -p user-data/models/apple-vision-cutout && cp src/main/python/model-hosts/apple-vision-cutout/* user-data/models/apple-vision-cutout/ && cd user-data/models/apple-vision-cutout
```

2. Build the program (needs the Command Line Tools, from **Before you start**):

```bash
./build.sh
```

3. Check it by hand: cut out the sample apple and look at the result:

```bash
python3 serve.py --port 9105 & until curl -sf http://127.0.0.1:9105/health; do sleep 1; done; echo
curl -s -o cutout.png --data-binary @../../../src/main/python/model-hosts/samples/cutout-sample.jpg http://127.0.0.1:9105/cutout && open cutout.png
kill $!
```

4. Add it: **Connections → Background removal → Locally hosted → ＋**, type `apple-vision-cutout` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

Works best on one clear subject (a person, an animal, an object, food). A picture with no clear subject gets *no subject found*. If it cuts too much or too little, try a website from Background removal, or rembg (`pip install "rembg[cli]"`; about 170 MB for its isnet model) as a host of your own.

#### Image maker: Anything V3 with draw-things-cli (port 9106)

**Anything V3** is an anime-style Stable Diffusion 1.5 model. Here it runs with **draw-things-cli**, the command-line version of the Draw Things app (GPL-3.0, from Homebrew), which is built for Apple chips: about 30 s for 512×512 and 45 s for 512×640 on an 8 GB M1, one picture at a time. The model files are in Draw Things' own format (SQLite files named `.ckpt`), so **only Draw Things can read them** (the CLI or the app), not ComfyUI or diffusers. The host is one file, `serve.py` (built-in Python only), which calls the CLI. It comes with the app, in `src/main/python/model-hosts/anything-v3/`.

What the host does on every picture:
- Runs `draw-things-cli generate` with `--local --offline --no-download-missing`, so it never uses Draw Things' cloud or a remote server and never downloads. `--models-dir` is its own folder, so it doesn't need the Draw Things app.
- Uses the settings that worked for this model in Dream of Power: DPM++ 2M Karras (sampler `0`), seed mode Scale Alike (`2`), clip skip `2`, 20 steps, CFG 7.
- Rounds the size to multiples of 64, with the longest side at most 768 (fits in 8 GB). A 16:9 640×360 comes back as 640×384.
- Adds `masterpiece, best quality` to the front of the prompt and plain quality words to the negative prompt (the CLI can't load embeddings such as EasyNegative).
- **Always keeps pictures clean**: this model drifts toward revealing outfits, so `(sfw:1.2), fully clothed` goes into every prompt and `nsfw, nude, cleavage, … suggestive` into every negative prompt, even when a request brings its own.
- Finds the CLI at `DRAW_THINGS_CLI`, then `/opt/homebrew/bin`, then `/usr/local/bin`, then PATH.

It answers the **Image maker** role: `POST /generate {"prompt", "width", "height"}` gives back `image/png`, with headers `X-Seed` and `X-Size`. It also takes `negative`, `seed`, `steps` (4–40) and `cfg` (1–15). `GET /health` says `"cli": false` when draw-things-cli is missing.

1. Install draw-things-cli (about 160 MB):

```bash
brew install draw-things-cli
```

2. Copy the host into place:

```bash
mkdir -p user-data/models/anything-v3 && cp src/main/python/model-hosts/anything-v3/* user-data/models/anything-v3/ && cd user-data/models/anything-v3
```

3. Download the model and what it needs (about 3.5 GB, the only step that goes online). Skip this if you copied the `.ckpt` files too:

```bash
draw-things-cli models ensure --models-dir "$PWD" --model anything_v3_f16.ckpt
```

This brings `anything_v3_f16.ckpt` with its text encoder (`anything_v3_clip_vit_l14_f16.ckpt`) and VAE (`anything_v3_vae_f16.ckpt`). The two IP-Adapter files in this Mac's folder (`ip_adapter_plus_sd_v1.x_open_clip_h14_f16.ckpt`, `open_clip_vit_h14_vision_model_f16.ckpt`, about 1.4 GB) are for drawing from a reference picture; the host doesn't use them.

4. Check it by hand: draw one picture and look at it:

```bash
python3 serve.py --port 9106 & until curl -sf http://127.0.0.1:9106/health; do sleep 1; done; echo
curl -s -o test.png -X POST http://127.0.0.1:9106/generate -H 'Content-Type: application/json' -d '{"prompt":"a cheerful cartoon banana character waving, simple background","width":512,"height":512,"seed":42}' && open test.png
kill $!
```

5. Add it: **Connections → Image based → Generation → Locally hosted → ＋**, type `anything-v3` (or **📂 Choose…** it in Finder), press **Autofill**, then **Add**, **Test**.

Prompts work best as short comma-separated tags (`1girl, smiling, school uniform, simple background`); `simple background` gives a plain background, and `(tag:1.2)` makes a tag stronger. It draws anime-style pictures, not photos: use it for characters and illustrations, and photos from Commons or Openverse for real places.

#### If a step goes wrong

| What you see | What to do |
|---|---|
| `python3.11: command not found` | Install Python 3.11 from python.org (or use another 3.10–3.12 you have, the same way). |
| `pip` fails on `torch` | Your Python is too new for PyTorch. Use Python 3.11. |
| `'array' file not found` while building whisper | Use the `cmake -S src …` line above exactly, with the `-isystem` part. |
| The `until curl …` line never ends | The host stopped: run its start line without `&` to see what it printed. |
| `Address already in use` | Something else has that port: change `port` in its `pixel-host.json` (and on the card). |
| `./build.sh`: `xcrun: error` or `swiftc` not found | Install the Command Line Tools: `xcode-select --install`. |
| Apple Vision says *no subject found* | The picture has no clear subject (a landscape, a texture): use it as a place, or a website remover. |
| HyperFrames hangs on render | Install Google Chrome, or set `HYPERFRAMES_BROWSER_PATH` to a Chrome-based browser. |

### Adding your own model

Make a folder in `user-data/models/`, put the model in it, and write a host that answers its role's address. The hosts in `src/main/python/model-hosts/` are short, complete examples to copy: Python with only the standard library (`whisper-timing/serve.py`), Python with the model's packages (`kokoro-voice/serve.py`), and Node (`hyperframes-render/serve.js`).

Or ask an AI agent. Paste this into Claude Code, with your folder and role:

> Read user-additional-features/agent autopilot/agents/main.md in the Pixel Studios folder, then user-additional-features/agent autopilot/agents/local-models.md. Make a Pixel Studios host for the model in `user-data/models/<folder>/` with the role `<voice | timing | render>`: write `serve.py` (or `serve.js`) and `pixel-host.json` in that folder only, install its packages inside the folder, and test the address yourself. Don't add it to Connections; I'll do that.

Then add it in Connections and press **Test**.

### Moving models to another Mac

Copy `user-data/models/` (and `user-data/connections/local-models/`, which holds Connections cards) into the other Mac's `user-data/`. Cards keep their folder as a name inside `user-data/models/`, so they find them wherever Pixel Studios is. Tested by copying all four to another folder and starting each with no shell PATH, an empty home folder and no internet: all four worked.

They work there as copied when the other Mac has:

| Needs | Why |
|---|---|
| **Apple Silicon** (M1 or newer) and **macOS 26** or newer | whisper-cli was built here for this Mac; HyperFrames' image package and the Python packages are Apple Silicon builds |
| **Python 3.11 from python.org** (`/Library/Frameworks/Python.framework/Versions/3.11`) | goonj's and Kokoro's `.venv` point to it. A different Python, or none: rebuild the venv inside the folder (below) |
| **Node 22+** and **ffmpeg** | HyperFrames; whisper uses ffmpeg too (Homebrew or nvm are found automatically) |
| **Google Chrome** in Applications | HyperFrames' renderer (its own downloaded Chrome hangs on this Mac) |
| **draw-things-cli** (`brew install draw-things-cli`) | Anything V3; its model files only work with Draw Things |

**Rebuilding a Python model's packages** (if the other Mac has a different Python), inside its folder:

```bash
rm -rf .venv && python3.11 -m venv .venv && .venv/bin/pip install -r requirements.txt
```

Each Python model folder has a `requirements.txt` with the exact versions used here. For whisper on an older macOS or an Intel Mac, rebuild `build/` with the cmake lines above; for HyperFrames on another kind of Mac, run `npm install` again in its folder.

**Note on goonj:** its phoneme tool (espeak-ng) can't read its data from a folder path longer than about 160 characters. When the folder is deeper than that, the host copies that data (19 MB) to the system's temporary folder once and uses it from there.

**When something goes wrong:**
- **"It stopped while starting"**: the card shows the last lines it printed (**⋮ → Its log** has more). Usually a missing package, or a path in `pixel-host.json`.
- **"Port … is in use by something else"**: another program has that port. Change `port` in `pixel-host.json` and on the card (**⋮ → Edit**).
- **"folder missing"**: the folder was moved or deleted. Edit the card's folder.
- **Too slow or out of memory**: on an 8 GB Mac, run one big model at a time (the studio tests one at a time), and prefer small or quantised models.

## Openverse: free music and sounds

**Your audio** (in Catalog → Audios) shows each file as a card (scene voices made for videos too, tagged *scene voice*), **← All folders** to go back): **▶** plays it (one at a time: its file is loaded only when you press ▶, and let go again when it ends or another one starts), with its kind, length and licence; the bar filters (music, sound effects, voiceovers, from Openverse, needing a credit), searches and sorts; **＋** adds files; **⋮** renames it, changes its kind or note, copies its credit, opens its source, or deletes it.

**Catalog → Audios → ＋ Add audio → Online libraries → Openverse** is WordPress's free search of over 800,000 openly licensed audio files (music, sound effects, ambience). No account, and no limit in the studio (Openverse itself allows a limited number of searches an hour). Openverse is also a card in Catalog → Audios. Under **More filters**: where it comes from (Jamendo for music, Freesound for sound effects, or Wikimedia), sources to leave out, the file type, and only licences that allow commercial use and changes. Results show their genres and tags; **more like this** finds similar ones.

- Type what you want (for example *temple bells*, *calm flute*, *whoosh*), choose **Music** or **Sound effects** and a length, and press **Search**. **▶** plays a result (streamed from its source only when you press it).
- **Save** puts it in your audio with its **licence**, **creator**, **source** link and **credit line** kept beside it. Saving the same file twice doesn't make a copy.
- **Licences:** by default only **CC0**, **Public Domain** and **CC BY** are shown: they allow monetised videos and changes (trimming, looping, lowering it under a voice). CC BY needs a credit: **📋 Copy credit** on the file, then paste it into the caption or description. Tick **All licences** to also see ones with limits (non-commercial, no changes, share-alike): they're marked ⚠, and saving one asks first.
- Openverse asks you to double-check each licence on the source page (**source ↗**). Some openly licensed tracks are wrongly registered in YouTube's Content ID, so for monetised videos CC0 is safest.
- The search goes from the studio to Openverse's address in `open apis/user-accessible-apis/openverse api/resources/configs/addresses.json` (`openverseApi`); the page never talks to Openverse.

## Captions: a captioned version

**Connections → Captions** lists sites that add animated captions to a finished video (CapCut, VEED, Kapwing, Captions, Zubtitle, …), with their free-plan limits and watermarks. On a video's page, **Final video → Captions**:
1. Pick a site and press **Export & open the site**: a copy of the finished video is saved (and shown in Finder) and the site opens.
2. Upload the copy there, add captions, and download the result. It's **picked up by itself** (the download is matched to the caption site, like clips are), or use **or add the captioned file yourself…**.
3. The captioned version is then **the one posted** (untick **Post the captioned version** to post the plain one). If you rebuild the video, the captioned version is out of date and isn't posted until you caption the new build.


### No captions

A video's **Captions** tab has a **Captions** menu: **Same as the project**, **No captions** (the plain video is posted, even if a captioned version was made) or **Caption it on a site**. A project's default is in its page → **Default settings → Captions**, where **No captions** is one of the choices.

## Hashtags and captions

In **Resources → Branding**: **Hashtags** and **Captions** are two tabs of their own (the menu at the top), next to **Watermarks**.

![Captions & hashtags as cards, each with a ⋮ menu](/guide/captions-hashtags.jpg)

**Captions & hashtags** in the left menu keeps texts you reuse: **hashtag sets** and **captions or lines** (a sign-off, a call to follow). Each is a card; **＋** adds one (name, kind and text, with a count of characters and hashtags), and its **⋮** menu has **Copy**, **Edit** and **Delete**. The bar filters, searches and sorts them. The studio starts with a few **examples** (marked *example*); **Remove examples** takes them all away, and they don't come back. Every caption, description and tags box in the studio (dashboards and Edit project) has **＃ Insert ▾**, which adds one where the cursor is; in a tags box, a hashtag set is added as plain comma-separated tags. Kept in `user-data/branding/library/`.

## User's instructions: your own rules for AI agents

> **Needs the *agent autopilot* add-on** (`user-additional-features/agent autopilot/`). Without it, this page says **"Agent autopilot cannot connect"**, with what an agent can do with it (write scripts, make and change videos and projects, look after the library, plan, render, publish when asked) and **Ask the administrator**; what you saved stays in `user-data/`. A project's **User instructions** tab and the buttons that copy a message for an agent say the same.

It has two tabs (2026-11-30): **🧭 Global Instructions** (the rules below, each on or off) and **🎨 Creation style** (styles a project picks from; see the end of this section).

**Resources → Concepts → User's instructions** keeps your own custom instructions for AI agents (Claude Code or any other) that you connect to the studio: how you like scripts written, projects set up and videos made. They're **cards**, grouped by topic (Language & voice, Tools & models, Pictures & media, Scripts & style, Projects & videos, Posting & safety, Other, and your own), like the Idea Board. Every topic starts closed: click one to open it.

- **Your own topics** work like folders: **📁+** (next to ＋) makes one, for example *Mythology videos* or *Thumbnails*; it shows even while empty. Hover a topic of yours for **＋** (a new instruction in it), **✎** rename (its instructions follow) and **✕** remove (its instructions move to *Other*; nothing is deleted). In an instruction's **Topic** list, **＋ New topic…** makes one on the spot.

- **＋ From samples** lists sample instructions that have worked well (picked from the ones made for this studio, written for anyone): tick the ones you want and they become your own cards, on, to change as you like. Ones you already have are marked. They live in `user-additional-features/agent autopilot/agents/sample-user-instructions.md`.
- **Turn a card on or off** with its switch: on, agents follow it; off, they ignore it (it stays, dimmed, for later). The tab shows how many are on.
- **＋** adds a card: a title, the instruction in plain words (one rule per card is easiest to turn on and off), its topic, and whether it's on. Click a card to edit it; its **⋮** menu duplicates or deletes it. Search, the All / On / Off filter and the sort work as on the Idea Board.
- **How agents get them:** the studio keeps **`user-data/work/user-instructions.md`** up to date with the cards that are on, grouped by topic. The message **＋ → Ask an AI agent** gives an agent (in AI Scripts) and the one in **How to use → For AI agents** both tell it to read that file and follow every rule in it. They come before agents/main.md's defaults but never above its safety rules (passwords, posting, deleting, git).
- **Suggested by Claude:** the studio started with 18 cards written from what you've asked for so far (Hinglish narration by default, local and free tools first, reusing images before getting new ones, free licences only, short 9:16 videos, sourced facts, no posting or deleting without you…). They're all on: turn off what you don't want. Cards an agent suggests say *suggested by* and its name.
- **A project's own instructions** (2026-11-30): a project's page has a **User instructions** tab: cards like these, for that project only (for example "Narration in English only for this project"). Agents read them together with yours; where the two differ, the project's wins for that project. They're cards like the others (one file each in `user-data/work/instructions/`, marked with the project) and are kept as **`user-data/work/project-instructions/<project id>.md`**, beside `user-instructions.md`. They don't show in Concepts → User's instructions.

### Creation style: styles kept like skills, picked per project

**User's instructions → 🎨 Creation style** (2026-11-30) is a library of the ways you like videos made, written once and picked per project. It works like Global Instructions (folders of cards, search, ⋮ to edit, duplicate or delete, **＋ From samples**), but a style has no on/off: it counts only where a project picks it.

- **Headers** are the folders: Visual style, Character design, Colour & light, Places & backgrounds, Camera & framing, Animation & motion, Narration & tone, Story & script, Music & sound, Pacing & editing, Text & captions, Thumbnails & covers. **📁+** adds your own (for example *Lettering*); yours can be renamed (projects' picks follow) or removed once empty.
- **A style** is a title and how it's done, written like a skill: what it looks or sounds like, what to do and what never to do (as long as it needs: no length limit since 2026-12-01; the same for User's instructions). **＋ From samples** offers about 30 to start from (`user-additional-features/agent autopilot/agents/sample-creation-styles.md`).
- **A project picks them** on its page → **User instructions → 🎨 Creation style**: one style per header, or *None: the agent chooses*; **＋** beside a header writes a new style for it. Saved at once.
- **Skills are saved here:** ask an AI agent to "save this as a skill" (or it works out a way of making something worth reusing) and it saves it as a style card under the right header (its name shows as *from Claude*), and picks it for the project when it's for one. Rules (do this, never that) stay in Global Instructions; pictures and drawn components are images.
- **How agents get them:** a project's picks, with each style's full text, are in `user-data/work/project-instructions/<project id>.md` (with its own instructions); the whole library is in `user-data/work/creation-styles.md`. Deleting a style takes it off the projects that picked it (it goes to Recently deleted).

## Idea Board

![The Idea Board: cards grouped by project, pinned ones first](/guide/idea-board.jpg)

**Idea Board** (just under All generations) is a place for things you might make later.

- **Write an idea** in the box at the top: an optional title, notes (links become clickable), a colour, and optionally the project it's for. **Add pictures** with the button, by **dropping** them on the box, or by **pasting** a screenshot (⌘V). Press **Save idea**. The box keeps what you typed if the page refreshes.
- **Fonts and formatting** in the notes: the bar above the notes has **Font** (Sans-serif, Serif, Typewriter, Monospace, Handwriting, Marker, Display, Rounded, Elegant), **Size** (Small to Giant), **B** bold, **I** italic, **U** underline, **S** strike-through, **A** text colour, **ab** highlight, bullet and numbered lists, **🔗** link, and **Tx** to clear formatting. Select words, then press a button. **With nothing selected, Font and Size change the whole note.** ⌘B, ⌘I and ⌘U work too. Pasted text keeps the words but drops the source's formatting. The fonts are ones built into macOS, so nothing is downloaded.
- **Each idea is a card** showing its pictures (click one to see it large, with ← →), its notes, its project and date. **☆/★ pins** it to the top.
- **Edit** changes the title, notes, colour, project and pin, adds pictures, gives them captions or removes them.
- **Make a video** creates a **script-only** video in a project you pick: the idea's title becomes the video's title and its notes become the script. You can add clip ideas there too. Nothing is generated until you press **Start making clips** on the video. The card then links to the videos made from it.
- **Find ideas** with the search box (titles, notes and captions), the filters (Pinned, With pictures, Made into videos, Not used yet), a project, and the sort (recently changed, newest, oldest, title).

Pictures are shrunk to at most 1600 px (never enlarged) and kept in `user-data/media/images/ideas/`. HEIC from an iPhone works too. Deleting an idea deletes its pictures; videos made from it stay.

---

## Dashboards

Each platform has its own dashboard. **All publishing happens there.** (They're the **publishing add-on**, one folder per platform: see **Add-ons**.)

**How to:** to post a video, 1. add the account (**Dashboards → Instagram** or **YouTube → ＋ Add**), 2. tick it in the project (**Edit project → Publish to**), 3. build the video, 4. in the dashboard press **Upload**, or **⏰ Schedule…**. Posted it yourself instead? **Mark as posted** (this works without the add-on too).

- **Account menu** at the top: one button per Instagram account or YouTube channel (a dot shows its state: green connected, amber token expiring, red needs reconnecting, grey not connected), plus **＋ Add account / ＋ Add channel**, and for YouTube **⚙ Google app**. Pick an account and the rest of the page is about that account.
- **The account's card**: which projects publish to it (tick or untick them right there), its name in the studio, and (folded) its token or sign-in, **Test** and **Remove**.
- **Totals** for everything posted to that account (views, likes, comments, and for Instagram also reach, shares and saves) and **Refresh stats** for all of it.
- **The list**, with filters: *To post* (built and allowed there), *Posted*, *Uploading*, *Failed*, *Not built yet*, *Not suitable* (for example a landscape video on Instagram), *All*. You can filter by project and sort by newest, recently posted, most views, likes or comments, or title.
- **On each video:** its state; **Edit caption** (Instagram) or **Edit title, description and settings** (YouTube), starting from the project's templates, with **Reset to the project's template**; **Upload to Instagram/YouTube**, or **Try again** after a failure; **Build** if it isn't built; **Stats** and **View on …** once posted; and **Deleted there? Allow posting again** if you removed the post on the platform.
- **Mark as posted / Mark as not posted** (2026-11-30): posted a video there yourself? **Mark as posted** (with its link, if you like) records it, so it isn't offered for upload there again. A post marked by mistake (or deleted there) is put back with **Mark as not posted**. A video's **Publish** tab has the same buttons per account, and **Posted by hand → Mark as posted…** for a post made another way (another app, account or site, with where and a link): lists, filters and counts treat the video as posted.

Stats are fetched when you press the button, not automatically, and kept in the video's `publish/<platform>/<account>.json`.

### Several accounts, and which videos go where

- Add **as many Instagram accounts and YouTube channels as you like**, each from its dashboard's **＋ Add** button.
- Each **project** chooses where its videos may go: **Edit project → Publish to** has a checkbox per account (or tick projects on the account's card in the dashboard). **A video can only be uploaded to the accounts its project is ticked for**; others refuse.
- The first account you add on a platform is ticked for every project that has none yet. Later ones you tick yourself.
- Captions, titles and settings can differ per account: each account's list has its own **Edit caption / Edit title…** on every video.
- The video page and All generations show every account a video goes to, with its state; click one to open it in its dashboard.
- Removing an account unticks it everywhere; videos already posted there stay posted (and stay listed under that account until you remove them).

---

## Connect Instagram (about 15 minutes per account)

Instagram only lets outside apps post to **Business or Creator** accounts. That's free; switch in the Instagram app under Settings → Account type and tools. You do this setup yourself. Pixel Studios never asks for your Instagram password.

**The full step-by-step guide is in the studio under ⚙ ▾ → How to use → Connect Instagram** (the same text is in `user-additional-features/publishing/user-accessible-dashboards/instagram/docs/CONNECT-INSTAGRAM.md`), with what to do when a step looks different or fails. In short:

1. Make the Instagram account a **Creator** or **Business** account, and **link it to a Facebook Page** (Page → Settings → Linked accounts → Instagram).
2. Register as a Meta developer and **create an app** (use case **Other**, type **Business**; not "Manage messaging & content on Instagram").
3. In the **Graph API Explorer**, generate a token with `instagram_basic`, `instagram_content_publish`, `pages_show_list`, `pages_read_engagement` and `instagram_manage_insights`, ticking your Page and Instagram account.
4. Run `me/accounts?fields=name,instagram_business_account{id,username}` and copy the `id` inside `instagram_business_account` (it usually starts with **1784**). That's your **Instagram user ID**. Not the Page's own `id`, and not your Facebook user ID: the studio tells you if you did, and saves nothing until the ID and token work.
5. **Extend** the token to about 60 days in the **Access Token Debugger**.
6. In Pixel Studios: **Dashboards → Instagram → ＋ Add account** → name (optional), user ID, long token → **Add & test**.

For another account, link it to a Page and repeat steps 3–6 for it (the same Meta app can be used) and add it the same way. Each token is kept only in its `user-data/accounts/instagram/<account>.json`, readable only by your Mac user, and never shown on the page again. Replace each about every 60 days (paste the new one on the account's card → **Save & test**).

**Rules Instagram sets (checked against Meta's docs, 26 Nov 2026):**
- Up to 100 API posts per account in 24 hours (one part of Meta's docs still says 50, so stay under 50).
- Reels must be 3 seconds to 15 minutes and at most 300 MB. The studio checks this before uploading.
- Landscape videos aren't offered for Reels; send those to YouTube.
- It uses **Instagram API with Facebook Login** (`graph.facebook.com` and `rupload.facebook.com`), the only kind that can upload a video straight from your Mac.
- Upload steps: create a Reels container, send the file, check its status every 30 seconds for up to 5 minutes as Meta asks, then publish.
- **API version:** `graphVersion` in the Instagram publishing folder's `resources/configs/addresses.json` is `v26.0`. Meta switches off each version about two years after release. Raise it once a year; the changelog link is beside it.

---

## Connect YouTube (about 15 minutes once, then a minute per channel)

YouTube uploads go through Google's official YouTube Data API. You make a free "app" in Google Cloud that only you use, and sign in to it once. Pixel Studios never sees your Google password: you sign in on Google's own page.

1. Go to <https://console.cloud.google.com>, sign in with the Google account that owns your channel, and **create a project** (any name).
2. **APIs & Services → Library**: search for **YouTube Data API v3** and press **Enable**.
3. **APIs & Services → OAuth consent screen** (also called *Google Auth Platform*): choose **External**, fill in the app name and your email, and add yourself under **Test users**.
4. **Publish the app** (*Audience → Publish app*, or *Publishing status → In production*). **This matters:** while it stays in *Testing*, Google ends the sign-in every 7 days. Once published, Google shows "Google hasn't verified this app" when you sign in. That's expected for an app only you use: click **Advanced → Go to (your app)**.
5. **APIs & Services → Credentials → Create credentials → OAuth client ID → Application type: Desktop app**. Copy the **Client ID** and **Client secret**.
6. In Pixel Studios: **Dashboards → YouTube → ＋ Add channel** (the first time it asks for the **Google app**: paste both) → **Sign in with Google**. A Google tab opens: choose the account (or brand account) that owns the channel and allow. You come back to the studio, which says "connected to (your channel)".

**More channels:** **＋ Add channel** again and choose the other channel's account. All channels share the one Google app (and its 100 uploads a day); add each Google account under **Test users** while the app is in Testing. A channel is added only once Google's sign-in has worked and said which channel it is, so a cancelled or failed sign-in leaves nothing behind. Signing in to a channel that's already here just refreshes it. Reconnecting a channel's card with a *different* channel is refused (nothing changes): use **＋ Add channel** for that one. The Google app's secret is kept in `user-data/youtube-client.json` and each channel's sign-in in `user-data/accounts/youtube/<channel>.json`, readable only by your Mac user. **Remove channel** revokes its sign-in at Google and deletes it here.

**What YouTube does with your videos (checked against Google's docs, 26 Nov 2026):**
- **Shorts or normal video:** YouTube decides this from the video itself. A square or vertical video **up to 3 minutes** becomes a **Short**; wider (16:9) or longer videos are **normal videos**. The dashboard shows which one each video will be.
- **Visibility:** public, unlisted or private, set per project and per video. Google's docs say videos uploaded from unverified apps are not forced to private.
- **AI disclosure:** "Disclose as altered or synthetic content" is on by default. YouTube asks creators to disclose realistic AI-made content (for example realistic people, places or events that didn't happen). Turn it off for clearly unrealistic content such as cartoons.
- **Made for kids:** off by default. Turn it on if a project's videos are made for children.
- **Limits:** 100 uploads a day per Google Cloud project. Titles up to 100 characters, descriptions up to 5,000 bytes, tags up to 500 characters in total. `<` and `>` are removed, as YouTube requires. Videos over 15 minutes need a verified YouTube account.
- **Upload method:** resumable upload in 8 MB pieces. If the connection drops or YouTube has a hiccup, the studio asks YouTube how much arrived and carries on from there.

---

## Open APIs: free services the studio uses

The studio searches these free, open services for you, with no account, no key and no cost. Thanks to the people who run them, and to everyone who shares their work there.

| Service | What it gives you | Where in the studio | Its address (in its folder's `resources/configs/addresses.json`) | Licences you'll see |
|---|---|---|---|---|
| **[Wikimedia Commons](https://commons.wikimedia.org)** (Wikimedia Foundation) | Over 100 million free pictures, photos and SVG drawings: the library behind Wikipedia | Catalog → Images → ＋ Add → Online libraries | `commonsApi` (wikimedia commons api) | CC0, public domain, CC BY (and CC BY-SA when you ask) |
| **[Wikimedia Commons videos](https://commons.wikimedia.org/wiki/Category:Videos)** | Free videos (time-lapses, nature, space, cities, old films), saved at the quality you choose | Catalog → Videos → ＋ Add → Online libraries | `commonsApi` (wikimedia commons api) | CC0, public domain, CC BY (and CC BY-SA when you ask) |
| **[Openverse](https://openverse.org)** (WordPress) | Over 800,000 openly licensed music tracks, sound effects and ambience | Catalog → Audios → ＋ Add → Online libraries | `openverseApi` (openverse api) | CC0, public domain, CC BY (others when you ask) |
| **[LottieFiles](https://lottiefiles.com)** | Thousands of free vector animations made by animators | Catalog → Images → ＋ Add → Online libraries | `lottieApi` (lottiefiles api) | Lottie Simple License |
| **[Openverse images](https://openverse.org)** (WordPress) | Hundreds of millions of openly licensed photos and illustrations | Catalog → Images → ＋ Add → Online libraries | `openverseApi` (openverse api) | CC0, public domain, CC BY (others when you ask) |

They're also listed in **Connections → Video**, **Connections → Audio** and **Connections → Images** under **Open APIs**, with the **Hugging Face Spaces API** in **Connections → Scoring**. The other built-in open APIs are there too: background removal (BiRefNet, RemBG and others) and renderers (Shotstack, Remotion and others). All of them, libraries or not, are folders in `user-additional-features/open apis/` that you can take out (see **Add-ons**); the **+** beside the **?** on those lists says whom to ask for more.

**How to use them:**
1. Open the search box (each starts closed), type one or two words (*tiger*, *temple bells*, *moon*), and use the filters beside it.
2. **Save** what you like: it goes into your images or audio with its licence, creator, source page and credit line. Saving the same file twice doesn't make a copy.
3. Use it like any of your files: in a video's images, a scene, a thumbnail or a video's sound.
4. **Credit:** where a licence asks for it (CC BY), copy the credit line into the caption or description. Even where it isn't needed (CC0, Lottie), crediting is kind.

**How the studio talks to them:** your Mac's studio sends the searches and downloads (the page itself never does), only when you press Search or Save. Results show their previews straight from the service. Each service allows only so many searches in a while; if one says "too many", wait a minute. Their addresses live in the config files of their own folders only, so a moved service can be fixed there without changing the app.

**Free tools inside the app** (not online services; credited here too): **lottie-web** by Airbnb (MIT licence) plays the animations; **HyperFrames** by HeyGen (Apache 2.0) turns scenes into video on this Mac (see **Local models**).

## Tested how

Instagram and YouTube uploads, sign-in and stats were tested against stand-in servers that behave the way Meta's and Google's docs describe. That included an upload interrupted halfway, which resumed, and a forged sign-in link, which was refused. **They have not yet been tried with your real accounts.** Your first real post on each is the real test: if it fails, the video's row in the dashboard says why.

---

## Why it can't use the sites' "free API" or your cookies

The video sites' pages talk to private servers that only answer your logged-in browser. Pasting your cookies into Pixel Studios would hand it a full login to your account (anyone who copies that file can use your account), and the sites also check that requests come from their own page and a real browser. Getting around that means defeating their bot protection, which breaks their terms; accounts get banned and lose their free credits, and it breaks whenever the site changes. So Pixel Studios only uses the sites the normal way, in your browser, plus Instagram's and YouTube's official APIs.

## When something expires or fails

Problems show as **boxes under the top bar**, on every page. They stay until you close them (✕) or the problem is fixed:

| Box | What it means | What to do |
|---|---|---|
| ⛔ **Instagram / YouTube needs reconnecting** | The sign-in expired or was removed (Instagram tokens last about 60 days; a password change or removed access ends them sooner; YouTube sign-ins end after 7 days while your Google Cloud app is in *Testing*). Uploading and stats are paused, so nothing half-posts. | **Reconnect** opens the dashboard's connection box. Paste a new Instagram token, or press *Sign in with Google*. **Check again** re-tests the sign-in. |
| ⚠ **Your Instagram token is N days old** | It stops working at about 60 days. Shown from day 50. | **Renew token**: make a new one (Connect Instagram, steps 3 and 5) and paste it in. |
| ⛔ **Pixel Studios isn't responding** | The studio stopped, or the Mac was asleep. Changes can't be saved meanwhile. | Start it again with `start.command`; the box goes away by itself. |
| ⛔ *anything else* (an upload refused, a bad file…) | The action didn't happen; the box says why. Repeats are counted (×2). | Fix what it says and try again. |

The studio checks both sign-ins about 20 seconds after it starts and every 6 hours after, and also every time an upload or a stats fetch fails. So an expired sign-in usually shows up **before** you try to post. The dashboards show it too: the connection badge turns red ("needs reconnecting"), and the left column says "⚠ reconnect needed".

**Video site logins expire too** (Kling, PixVerse…). The studio can't see those, but if a clip has waited **15 minutes or more** for its download, the clip shows how long it has waited. It also suggests signing in on the site again, checking that the browser saves into the studio's downloads folder, or adding the file by hand.

---

## Problems

| Problem | Fix |
|---|---|
| Clip stays *waiting* | Is the browser saving into `user-data/downloads/`? The file must end in `.mp4`, `.mov`, `.webm` or `.m4v`. If the video sits in the inbox untouched, it came from a domain the site doesn't list: check Get Info → "Where from" and add it as an extra download domain. Or use **or add a file…**. |
| "Couldn't copy" | Click the grey prompt text, then copy it (it selects in one click). |
| The site didn't open | Your browser blocked the pop-up. Allow pop-ups for `pixelstudios.localhost`. |
| Watermark still visible | Drag the crop box further in on the project's page (or **✎ Crop** on that clip), save, then **Rebuild**. Correct the site's **Watermark areas** in Connections so the box shows where it is. |
| "Instagram API 400: (code 190) …" | The token expired or was revoked. Make a new one (Connect Instagram, steps 3 and 5). |
| "Instagram API …: (code 10)" or "(code 200)" | A permission is missing. Generate the token again and tick all the permissions. |
| YouTube: "sign-in has expired" every week | Your Google Cloud app is still in *Testing*. Publish it (Connect YouTube, step 4), then sign in again. |
| YouTube: "redirect_uri_mismatch" | The client isn't a **Desktop app** client. Make a new one of that type (step 5). |
| YouTube: "access_denied" or "unverified app" | Sign in with the account you added as a test user, and click **Advanced → Go to (your app)**. |
| YouTube: "quotaExceeded" | You've used today's 100 uploads. It resets at midnight Pacific time. |
| A site is missing or moved | Edit its file in `src/main/resources/configs/sites/` and restart. |
| Page won't load | Is the Terminal window still open? Start it again with `start.command`. |
| Nothing starts, or "Operation not permitted" | macOS may ask whether Terminal (or java) may use files in your Desktop folder. Click **Allow**, or turn it on in System Settings → Privacy & Security → Files and Folders. |
| "javac: command not found" or Java errors on start | Install a JDK 21 or newer (`brew install openjdk@21`), then start again. |

Only this Mac can reach the studio: it listens on `127.0.0.1` and answers only to its own names (`pixelstudios.localhost`, `localhost`, `127.0.0.1`). Requests from other websites are refused. The page can play your videos, but never reads your settings or connection files.

## Add-ons (2026-12-03)

Bigger tools that not every owner needs are **add-ons**: folders in **`Pixel Studios/user-additional-features/`**. The
studio reads them when it starts: a folder that's there is used; one that isn't leaves the studio without that tool, and
its buttons, its page and its API answer say: **"Contact the app administrator to get it."** (To install one: put its
folder back directly in `user-additional-features/`, then restart with `./run.sh`, which builds it.)
Both start out installed.

**Publishing** (`publishing/`) is an add-on too, with no window of its own: `publishing/` holds what every platform needs
(uploading, scheduling, stats, accounts, sign-in checks, the dashboards), and in `publishing/user-accessible-dashboards/`
is one folder per platform (`youtube/`, `instagram/`) with its code, its addresses (`resources/configs/`), its pages and, for
Instagram, the Connect Instagram guide. Without `publishing/` the **Dashboards** menu entries stay and open to
**"Publishing cannot connect. Ask the administrator."**, the posting places on a video, a project, Edit project and AI
Scripts say the same, and scheduling is refused (a schedule made earlier is marked failed with those words when its time
comes). With one platform's folder missing, only that platform's places say it. Either way **Mark as posted** and
preparing a thumbnail keep working, what was posted stays on **All generations** and each video's **Publish** tab, and
your sign-ins stay in `user-data/accounts/` and `user-data/youtube-client.json`, untouched, for when the folder is back.
See `publishing/README.md`.

**Watermarks** (`watermarks/`) is your own watermarks, an add-on too. Without it **Resources → Branding → Watermarks**
stays and opens to **"Watermarks cannot connect. Ask the administrator."**, and the **Your watermarks** panels say the
same while cropping beside them keeps working. Your saved watermarks and every project's, video's and clip's choice of
them are kept as they are. A video set to carry watermarks **is still built, without them**, and says **This build has
no watermark** on its page, by its final video and where it's posted from, until it's rebuilt with them or set to carry
none; a copy of such a video or clip says so too. A watermark waiting for a picture from your downloads keeps waiting.
When the folder is back, those videos need a rebuild before they're posted or exported. See `watermarks/README.md`.

**How to remove or put back watermarks:** stop the studio, move `user-additional-features/watermarks/` out of there, or
back into that exact place, then start with `./run.sh`.

**How to remove or put back publishing (or one platform):** stop the studio, move `user-additional-features/publishing/`
(or `publishing/user-accessible-dashboards/<platform>/`) out of there, or back into that exact place, then start with
`./run.sh`.

| Add-on | Folder | What it adds | On its own |
|---|---|---|---|
| 🎙 **Voice studio** | `voice studio/` | recording voiceovers, editing any voice, lyrics kept and timed with a voice, your own named voices (2026-12-08), a voice card's 🎛 Effects (without it, a card keeps its effects but they aren't put on its voices: the card and the scene's voice say so) | `./start.sh` in its folder (the studio on the voice studio's own `user-data/`, only its page, port 8791) |
| 🎨 **Drawing desk** | `drawing desk/` | ＋ Make an SVG (skeleton builders, draw a character / scene / object), Edit → Drawing desk, expressions, 🎨 Draw it for variants, its page `/addon/drawing-desk` | `./start.sh` in its folder (the studio on the desk's own `user-data/`, only the desk, port 8792) |
| 🧊 **3D player** | `3d player/` | 3D characters (.glb) as pictures that play in scenes: **Catalog → Images → Add images → Upload files → Choose 3D models**, ✎ Edit → Movements, moved by the same movements (head, arms, forearms, legs, shins), talking and blinking with their face shapes, rendered into the video; its page `/addon/3d-player` | `./start.sh` in its folder (port 8793) |
| 🧍 **3D characters** | `3d player/user-accessible-features/3d characters/` | **Catalog → Images → Add images → Make a 3D model → Build a character** (or `/addon/3d-characters`): body, 260 shape sliders, skin, eyes, hair, clothes and pieces; saved as a 3D model (needs the 3D player and Python 3 with numpy); ✎ Edit reopens it | `./start.sh` in its folder (port 8787) |
| 🎞 **Film editor** | `film editor/` | **post production** (2026-12-08): a video's **🎬 Final video → 🎞 Post production** opens a timeline editor with its scenes, voices, sound effects and music as pieces to trim, split, move (a voice can run on into the next scene), fade, speed up, turn up or down; ⬇ Export makes the edit the Final video (the compiled one is kept); its page `/addon/film-editor` edits any files in projects of its own | `./start.sh` in its folder (the studio on the film editor's own `user-data/`, only its page, port 8790) |

The five share `user-additional-features/addon-start.sh` (each folder's `start.sh` calls it).

**Agent autopilot** (`agent autopilot/`) holds the instructions an AI agent needs to operate the studio
(`agents/`, start at `main.md`) and the whole script inbox agents hand scripts into: its server (`server/`) and the AI Scripts screen (`page/`). Without it, AI Scripts, User's instructions, a project's User instructions and the
buttons that copy a message for an agent say **"Agent autopilot cannot connect"**, with what an agent can do with it (write scripts, make and change videos and projects, look after the library, plan, render, publish when asked) and **Ask the administrator** (the buttons in a short line).

**Cover maker** (`cover maker/`, 2026-12-09) makes a video's YouTube thumbnail (1280×720) from its own frames, characters and title, laid out by a **cover template** (built in: Big title, Hero and title, Face-off, Bottom band, The whole cast; ＋ Save as my template keeps your own in `user-data/cover-maker/templates/`). Its second way, **🎬 From a scene template**, makes the cover from a still of one of the video's scenes, drawn by the studio's own scene drawing at a moment you pick (the whole scene with blurred sides for a vertical video, or filling the cover), the title on top. Open it from a video's **Branding → YouTube thumbnail → 🎨 Cover maker…**; **Use as the thumbnail** saves it as the video's thumbnail, and ↶ undo brings the old one back. Without the folder the button only says who to ask. On its own: `./start.sh` in its folder (port 8788), making a cover from pictures on this Mac and downloading it. See its README.

**Open APIs** (the free online libraries, and the open APIs Connections lists for scoring, background removal and rendering) are add-ons too, all in **`user-additional-features/open apis/`**, with no
window of their own. `open apis/` holds what every one needs (the search box); in `user-accessible-apis/` is one folder
per API (`wikimedia commons api/`, `openverse api/`, `lottiefiles api/`, `hugging face spaces api/`, `renderer apis/`) with what that API needs, and in its
`user-accessible-api-functionalities/` one folder per thing it gives (`pictures/`, `videos/`, `sounds/`, `animations/`).
All of theirs is in there: code, styles, web addresses and Connections cards (`resources/configs/`) and logos. Take out an API or
one functionality and its card under **Online libraries**, its **Generate** choice and its Connections card are gone;
files already saved from it stay (saved animations still play). A folder only loads from its proper place; put
elsewhere it's ignored. See `open apis/README.md`.

Each folder has its own `README.md`, an `addon.json` (its id, name, server class, page scripts and styles), its page
files (`page/`), and its server code (`server/`, built with the studio). An add-on's page can also
open inside the studio at `/addon/<id>`. What an add-on keeps when used on its own is in that add-on's own **`user-data/`**
folder (like the studio's): yours, and not part of the project's history. It keeps only what that tool uses (settings, and the
media and versions of what you save): start.sh starts the studio with `PIXEL_STUDIOS_TOOL=<id>`, which skips the
example projects, captions, guides, instructions and the studio's own jobs.

**Add → Online libraries** (2026-12-03): in ＋ Add images / audio / videos, the online libraries (open APIs)
are one tab with a card each (images: Wikimedia Commons, Openverse, LottieFiles; audio: Openverse; videos: Wikimedia
Commons); a card opens that library's search, and **← All libraries** goes back. The cards are the installed folders of
`open apis/`; the **+** beside the **?** says whom to ask for more.

**The drawing desk's ready-made shapes** (2026-12-03) are packs in its folder: `drawing desk/user-readymade-shapes/<pack
name>.json` (one file per pack, each shape's SVG inside it), read each time the desk opens, in the studio or with its start.sh. It comes
with a characters, a backgrounds, an objects and an animals pack; add your own (a Mughal era pack, a mythology pack) the
same way (the **?** beside *Ready-made shapes* on the desk says how). The desk's README says how a pack is written. All the
drawing and building code, and its styles, are in the desk's folder; the studio keeps only what plays, moves and stores
pictures (Movements, variants, scenes).

**Cover maker sizes and design** (2026-12-09): any cover size (presets or custom), drag and drop with undo, a variant and pose per character, the design kept on the video as its `cover` field (import/export, copy, backup, agents' docs), and Resources → Branding → 🖼 Thumbnails for the cover templates (shows who to ask without the add-on).

**More covers per video** (2026-12-09): the cover maker keeps a Main cover and up to 10 named extra covers on a video (`cover`, `covers`); Branding → YouTube thumbnail shows each and uses one as the thumbnail.

**Character sheet** (2026-12-09): 🎭 Sheet on a jointed character's default variant card adds its expressions if missing (movable face parts), makes a Side view variant, and shows Happy, Sad, Angry and the side view as a sheet, so a cast looks the same in every video.

**🎼 Music beds** (2026-12-09, voice studio add-on): quiet music made on this Mac by code from a mood, key, tempo, length, instruments and a seed (same settings, same track); ▶ Hear it, 💾 Save to Catalog → Audios (kind music, its settings kept). From the voice studio page, Catalog → Audios → ＋ Add audio → 🎼 Music bed, or 🎼 Bed on a bed's card. A synthesiser: best at drone and pad beds.

**🔊 Sound effects from recipes** (2026-12-09, voice studio add-on): build a whoosh, bell, drum hit… from layers of tone and noise (pitch, glide, shape, filter, echo, repeat), start from a ready one, ▶ Hear it, 💾 Save to Catalog → Audios (kind effect, its recipe kept). Settings only, never pasted code. From the voice studio page, Catalog → Audios → ＋ Add audio → 🔊 Sound effect, or 🔊 Recipe on a card.

**📝 Sounds from text** (2026-12-09, voice studio add-on): retro effects written in the existing sfxr / jsfxr format (a JSON of named numbers): paste one or 🎲 draw a coin, laser, explosion, power-up, hit, jump or blip; ▶ Hear it, 💾 Save to Catalog → Audios. Parameters only, checked, never run as code.

**🎵 ABC tunes in music beds** (2026-12-09, voice studio add-on): write a melody in ABC notation (the standard text format); its chord symbols drive the pad and bass. **Thumbnail maker:** each character can be turned by an angle (-180 to 180°), and a character's settings are one form at a time chosen from a menu.

## Licence

Pixel Studios is under the [Apache License 2.0](LICENSE). Bundled third-party files keep their own licences, listed in
[NOTICE](NOTICE).
