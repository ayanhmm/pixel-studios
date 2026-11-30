# Pixel Studios: guide for AI agents (start here)

This folder is for AI coding agents (Claude Code and similar) that operate Pixel Studios for its owner. Humans should read `README.md`. This file is the entry: read it, then read **only the files your task needs** (the table below). `GET /api/docs/agents` returns the whole folder as one text (`{name, text, updated}`), this file first.

Pixel Studios is a local HTTP app (Java 21 standard library only, in `src/main/java/pixelstudios/`, plus ffmpeg; `run.sh` builds it into `build/` and starts it) at `http://127.0.0.1:8765`. It stores **projects** (one site from Connections, one shape, fixed prompt words, crop and formats, Instagram/YouTube text templates) and **reels** (videos: an ordered list of **clips**, or scenes the studio makes itself). It joins the clips into `final.mp4` and can publish to the owner's **Instagram** and **YouTube**.

**Since 2026-11-29:** scenes name **cards** (the video's or project's), not ticks: a scene's Images tab (`images.place / characters / things`) and BG tab (`bg.video`) take card ids. The Idea tab's "In this scene" (`image_refs`) is gone (still read as input and moved into `images`). Prefer a card with `gen` (Generate) to searching and saving pictures by hand; Compile makes what's missing first and never replaces a file the owner picked.

**Since 2026-11-30:** a project can have its own user instructions (`user-data/work/project-instructions/<project id>.md`): read them as well when you work on that project (see [user-instructions.md](user-instructions.md)). Rigged drawings are tagged `rigged` by the studio; a rigged picture may carry `moves` (how it moves in scenes, set by the owner; see **Rigged pictures** in media.md).

## Always, whatever the task

1. **Read the owner's own instructions first: [user-instructions.md](user-instructions.md).** It says what they are, where they are in `user-data/`, and how to follow them. They come before every default in this folder (never above the safety rules).
2. **Know the safety rules: [rules.md](rules.md)** (what you may and may not automate; posting, credentials, deleting). Short, and it applies to every task.

## Then, by task

| Your task | Read |
|---|---|
| Write video scripts for the owner to review (AI Scripts), scenes, voice & style, templates | [scripts.md](scripts.md) |
| Make or change a whole video or project as one JSON document (follow its checklist **A complete video document**: a scene-by-scene `script`, voice `lines` with emotions in every scene, notes, sources); morphs; a scene's background (BG: picture, motion, video); Videos lists; Compile and the build queue | [video-json.md](video-json.md) |
| **Cards and Generate**: a video's or project's characters, places, things and video cards, which scenes name; getting their files from a prompt at Compile (✨ Generate: a search with its own options, scored, cut out); cards in a JSON document | [video-json.md](video-json.md) → *Cards and Generate*, routes in [api.md](api.md) |
| Add a site to Connections, its watermark; open APIs (Openverse, Wikimedia Commons, LottieFiles); generators vs renderers | [connections.md](connections.md) |
| Audio, images, videos and the library: uploading, details and aliases, tags, removing a background, accuracy scores, thumbnails, SVG and rigged characters, **reusing what's already there** | [media.md](media.md) |
| Voices, word timings, rendering scenes on this Mac, background removal, scoring; making every scene at once; adding a local model | [local-models.md](local-models.md) |
| Making a good short (what worked and what the owner disliked) | [lessons.md](lessons.md) |
| Starting the server, every API route, a batch-of-videos recipe | [api.md](api.md) |
| Where everything lives in `user-data/` | [data-layout.md](data-layout.md) |
| Suggesting instructions to the owner, or setting up a new owner | [sample-user-instructions.md](sample-user-instructions.md) |

Changing the studio's own code (not making videos)? The developers' handover is `user-data/creation-context/README.md`; run `python3 tests/api_test.py` before any commit, and never push.
