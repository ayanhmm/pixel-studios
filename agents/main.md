# Pixel Studios: guide for AI agents (start here)

This folder is for AI coding agents (Claude Code and similar) that operate Pixel Studios for its owner. Humans should read `README.md`. This file is the entry: read it, then read **only the files your task needs** (the table below). `GET /api/docs/agents` returns the whole folder as one text (`{name, text, updated}`), this file first.

Pixel Studios is a local HTTP app (Java 21 standard library only, in `src/main/java/pixelstudios/`, plus ffmpeg; `run.sh` builds it into `build/` and starts it) at `http://127.0.0.1:8765`. It stores **projects** (one site from Connections, one shape, fixed prompt words, crop and formats, Instagram/YouTube text templates) and **reels** (videos: an ordered list of **clips**, or scenes the studio makes itself). It joins the clips into `final.mp4` and can publish to the owner's **Instagram** and **YouTube**.

**Since 2026-11-29:** scenes name **cards** (the video's or project's), not ticks: a scene's Images tab (`images.place / characters / things`) and BG tab (`bg.video`) take card ids. The Idea tab's "In this scene" (`image_refs`) is gone (still read as input and moved into `images`). Prefer a card with `gen` (Generate) to searching and saving pictures by hand; Compile makes what's missing first and never replaces a file the owner picked.

**Skills are creation style cards (2026-11-30).** The owner keeps reusable ways of making things (what other tools call *skills*: a visual style, a way to draw characters, a narration tone, a pacing rule) as **Creation style** cards under headers (User's instructions → Creation style), and each project picks one per header. When you work on a project, follow its picks (they're in its `project-instructions/<project id>.md`). When the owner asks you to "save this as a skill" or "remember this style", or you work out a way of making something that should be reused, **save it as a Creation style card** (`POST /api/styles {header, title, text, by: "<your name>"}`), not as a user instruction, a note or a file of your own, and say so. **Skills from outside** (GitHub, a skills site, a downloaded skill folder) are never installed as your own skills: find one (GitHub first), get the owner's approval, then write what you take as a Creation style card with its source (see [user-instructions.md](user-instructions.md) → Saving a skill). Rules (do / never do) stay **user instructions**; how a thing should look, sound or move is a **creation style**. See [user-instructions.md](user-instructions.md) → Creation style.

**Since 2026-11-30:** a project can have its own user instructions (`user-data/work/project-instructions/<project id>.md`): read them as well when you work on that project (see [user-instructions.md](user-instructions.md)). Rigged drawings are tagged `rigged` by the studio; a rigged picture may carry `moves` (how it moves in scenes, set by the owner; see **Rigged pictures** in media.md).

## Always, whatever the task

1. **Read the owner's own instructions first: [user-instructions.md](user-instructions.md).** It says what they are, where they are in `user-data/`, and how to follow them. They come before every default in this folder. **When this guide and the owner's instructions conflict, always follow the owner's instructions** (owner's ruling, 2026-11-30). That means their User's instructions, the project's own instructions and creation style, and what they tell you in the conversation, over anything in this folder. The guide's protective rules (posting, deleting, credentials, git) are the owner's own rules too ("Never post or delete without me", "Never handle my passwords"), so they hold until the owner allows that exact thing. For a project, that includes its **creation style** (the styles it picked: how its videos should look, sound and move).
2. **Know the safety rules: [rules.md](rules.md)** (what you may and may not automate; posting, credentials, deleting). Short, and it applies to every task.

## Then, by task

| Your task | Read |
|---|---|
| **Templates (very important): choosing one for each scene, the cast (who stands where and how each moves: enter, exit, paths, movements), changing a template for one scene, making your own, timing recipes and checks** | **[templates.md](templates.md)**, read it whole before making scenes from templates |
| Write video scripts for the owner to review (AI Scripts), scenes, voice & style | [scripts.md](scripts.md) |
| Make or change a whole video or project as one JSON document (follow its checklist **A complete video document**: a scene-by-scene `script`, voice `lines` with emotions in every scene, notes, sources); morphs; a scene's background (BG: picture, motion, video); Videos lists; Compile and the build queue | [video-json.md](video-json.md) |
| **Cards and Generate**: a video's or project's characters, places, things and video cards, which scenes name; getting their files from a prompt at Compile (✨ Generate: a search with its own options, scored, cut out); cards in a JSON document | [video-json.md](video-json.md) → *Cards and Generate*, routes in [api.md](api.md) |
| Add a site to Connections, its watermark; open APIs (Openverse, Wikimedia Commons, LottieFiles); generators vs renderers | [connections.md](connections.md) |
| Audio, images, videos and the library: uploading, details and aliases, tags, removing a background, accuracy scores, thumbnails, SVG and rigged characters, **reusing what's already there** | [media.md](media.md) |
| Voices, word timings, rendering scenes on this Mac, background removal, scoring; making every scene at once; adding a local model | [local-models.md](local-models.md) |
| Making a good short (what worked and what the owner disliked) | [lessons.md](lessons.md) |
| Starting the server, every API route, a batch-of-videos recipe | [api.md](api.md) |
| Where everything lives in `user-data/` | [data-layout.md](data-layout.md) |
| Suggesting instructions to the owner, or setting up a new owner | [sample-user-instructions.md](sample-user-instructions.md) |
| A project's creation style (styles it picked per header); **saving a skill** (a reusable way of making things) as a Creation style card; suggesting styles | [user-instructions.md](user-instructions.md) → Creation style; samples in [sample-creation-styles.md](sample-creation-styles.md) |
| Arranging where characters and things end up (Layers), a template's cast, ways in and out, paths | [video-json.md](video-json.md) → *Cast* and *Layers*; [scripts.md](scripts.md) → templates |

Changing the studio's own code (not making videos)? The developers' handover is `user-data/creation-context/README.md`; run `python3 tests/api_test.py` before any commit, and never push.
