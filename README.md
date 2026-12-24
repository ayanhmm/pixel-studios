# Pixel Studios

[![Tests](https://github.com/ayanhmm/pixel-studios/actions/workflows/tests.yml/badge.svg?branch=master)](https://github.com/ayanhmm/pixel-studios/actions/workflows/tests.yml)

A small website that runs only on your own computer (a Mac or a Windows PC). It brings your AI video sites (Kling, Seedance, PixVerse and 14 more, free or paid) into one place, and publishes the results to **Instagram Reels** and **YouTube** (Shorts and normal videos):

1. Write your idea once. Pixel Studios adds the project's fixed words around it, so every video in a project looks the same.
2. One click copies the full prompt and opens the video site. Paste it in, press Generate, then press Download.
3. Pixel Studios finds the new video by itself, checks which site it came from, and files it under that site and video. It cuts off the watermark strip and fits the clip to the project's shape: **vertical 9:16** (1080×1920) or **landscape 16:9** (1920×1080).
4. Join the clips into one video. Then, in **Dashboards**, upload it to Instagram and YouTube and follow its stats.

It's light: one small Java program (it keeps itself under 256 MB of memory and usually uses far less), plus ffmpeg for a few seconds while it crops or joins clips. On its own it installs nothing else and runs no AI on your Mac. If you choose, it can use free models you set up on this Mac in **Connections → Locally hosted**: voices (Goonj, Kokoro), word timing (Whisper), a picture model, background removal and a scene renderer (HyperFrames). Each one is optional and runs only while you use it.

---

## Install and run

**Needs:** Java 21 or newer and ffmpeg. On a Mac: `brew install openjdk@21 ffmpeg`. Nothing else: no libraries, no Maven.

Your ffmpeg needs three parts the studio uses: **drawtext** (thumbnails and watermark text), **rubberband** (changing a voice's pitch or speed) and **libwebp** (see-through pictures saved as WebP). Homebrew's own build often has none of them; the studio says which are missing when it starts, and everything else works without them. A build with all three:

```bash
brew tap homebrew-ffmpeg/ffmpeg && brew install homebrew-ffmpeg/ffmpeg/ffmpeg --with-librubberband --with-libwebp
```

Double-click **`start.command`** in Finder, or from Terminal in this folder:

```bash
./run.sh --open
```

### On Windows

**Needs:** a JDK 21 or newer and ffmpeg. In PowerShell:

```powershell
winget install EclipseAdoptium.Temurin.21.JDK
```

```powershell
winget install ffmpeg
```

Close that window (a new one finds what was installed), then double-click **`start.bat`** in the Pixel Studios folder, or run `run.bat --open`. That ffmpeg has all three parts. To stop the studio, close its window.

If you get the studio with Git, let Windows take long file names first: `git config --global core.longpaths true`.

### Either way

The studio opens in your browser at <http://pixelstudios.localhost:8765/>. The first start builds the app into `build/`, which takes a few seconds. To stop it, close its window or press `Ctrl+C`. More in [Basics](docs/guide/01-basics.md#start-it).

## Guides

The full guide is in [docs/guide/](docs/guide/). The studio shows all of it in the app under **⚙ ▾ → How to use**.

- [Basics](docs/guide/01-basics.md): start it, the left column, where your data lives, Recently deleted, backups.
- [Connections](docs/guide/02-connections.md): video, clipping and caption sites, your files, config files.
- [Projects](docs/guide/03-projects.md): one site, one shape, one look; clipping projects.
- [Making a video](docs/guide/04-making-a-video.md): scenes, voice and style, crop and watermarks.
- [Catalog: templates](docs/guide/05a-catalog-templates.md): how scenes look and move; tags.
- [Catalog: images](docs/guide/05b-catalog-images.md): pictures, SVG and code images.
- [Catalog: videos, 3D and characters](docs/guide/05c-catalog-videos-3d-characters.md): moving backgrounds, 3D objects, rigged SVG characters, and how to draw their mouth shapes for lip sync.
- [Catalog: movements and downloads](docs/guide/05d-catalog-movements-downloads.md): things that move; where downloads go.
- [AI Scripts and Auto-pilot](docs/guide/06-ai-scripts-and-auto-pilot.md): scripts from AI agents; chatting with a model that makes things; **workflows**, chains of Auto-pilot steps with a diagram, checked outputs and run history (opt-in, 2026-12-19); an **MCP server** so Claude Code or Claude Desktop on this computer can use Auto-pilot's tools (opt-in, 2026-12-24).
- [Project defaults, editing and sound](docs/guide/07-video-settings.md): defaults, editing, scheduling, thumbnails, scene voices, music, checking the finished video.
- [Local models](docs/guide/08-local-models.md): tools and models on your own Mac, step by step (the locally hosted models add-on; its full chapter is `user-additional-features/locally hosted models/guide/08-local-models.md`).
- [Openverse, captions and hashtags](docs/guide/09-openverse-captions-hashtags.md).
- [Your instructions and the Idea Board](docs/guide/10-instructions-and-ideas.md): rules for AI agents, creation styles, ideas.
- [Publishing](docs/guide/11-publishing.md): Dashboards, connecting Instagram and YouTube.
- [Open APIs](docs/guide/12-open-apis.md): the free services the studio uses.
- [Problems](docs/guide/13-problems.md): how it was tested, why it can't use the sites' free APIs, when something fails.
- [Add-ons](docs/guide/14-add-ons.md): what they are and how to make one; explainer blocks (quizzes, timelines, charts, comic panels, maps, Manim clips) and their one-time setup.

## Contributing

- **Build:** `./run.sh --build-only` builds with every warning treated as an error.
- **Tests:** `src/test/run.sh` runs them all; `src/test/run.sh unit` runs one group. The 3D model checks need `python3 -m pip install numpy`; without it they are listed as skipped. See [src/test/README.md](src/test/README.md). GitHub runs them on Linux for every pull request and every push to `master` (the badge above); parts that need a Mac are listed as skipped there.
- **How the code is laid out:** [src/main/java/pixelstudios/README.md](src/main/java/pixelstudios/README.md). Every source folder has a `README.md` saying what is in it, and the `layout_guard` test checks the rules (one-way dependencies, each feature owns its data, files under 500 lines).
- **How it got here and why:** [docs/](docs/README.md), starting with [docs/creation-context/](docs/creation-context/README.md).
- **Guides:** when a change alters what someone sees or does in the studio, update the matching file in [docs/guide/](docs/guide/).
- **Your own data** lives in `user-data/`, which is never committed. Never put keys, tokens or passwords in the repository.

## Licence

Pixel Studios is under the [Apache License 2.0](LICENSE). Bundled third-party files keep their own licences, listed in [NOTICE](NOTICE). One optional add-on (the Sculta prop maker, inside the 3D player) is GPL-3.0 and is kept apart: see [NOTICE](NOTICE) before sharing the whole folder.
