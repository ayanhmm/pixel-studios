# Data layout

Part of the Pixel Studios guide for AI agents. Start at [main.md](main.md); always follow the owner's instructions first ([user-instructions.md](user-instructions.md)).

## Data layout (`user-data/`)

Grouped into folders (since 2026-11-27; an older flat `user-data/` is moved into these on start, stored paths with it).

**Layout 3 (2026-11-29): the same names on the screen, in the API and in the folders.** Done by itself on start: `catalog/{sites, site-marks, site-settings, site-usage, site-icons, local-models}` moved to `connections/`, `templates/` (blocks/, templates/, tags.json) moved to `catalog/`, a video's `work/reels/<video>/story/` became `images/`, and `media/images/story/<project>/` became `media/images/project-images/<project>/`. Files keep their names; only folders moved, and the paths stored in records were updated. `settings/layout.json` is `{"layout": 3}`. Fields were renamed too: `story_items` → `images`, a clip's `story_refs` → `image_refs` and `pictures` → `images`, a reel's `scene_settings` → `setup`; site kinds `generation` → `video`, `caption` → `captions`, `image` → `images`. Older records are renamed on start, and older names in requests (`story_items`, `story_refs`, a clip's `pictures`, the `/story` routes) are still accepted, but write the new ones.

```
settings/settings.json, settings/project-layout.json (menu order of projects and folders), settings/layout.json (`{"layout": 3}`)
accounts/<platform>/<account-id>.json, youtube-client.json (private: never read them)
work/projects/<project-id>.json
work/reels/<title>--<id>/reel.json, script.md, clips/<clip-id>.json, images/ (its characters', places' and things' pictures), final.mp4, final--<format id>.mp4,
                    publish/<platform>/<account-id>.json   (one record per account the video goes to),
                    post-production.json, post-production.mp4, post-production/ (2026-12-08, the film editor add-on: the edit list, its export, each scene's piece), post-production-saves/<name>-<hex>.mp4 (later 2026-12-08: 💾 saved versions, listed in reel.json `post_saves: [{id, name, file, duration, built}]`, newest first; deleted ones go to the bin as kind `post-save`)
film-editor/<project id "fp-…">/project.json, media/, frames/, exports/   (2026-12-08: the film editor's own projects; video-<rid>/ holds what's brought into a video's edit)
                    (video-<rid>/ moves to Recently deleted with its video and is in its project backups; reel.captioned.from = "final|final_built" it was made from)
work/ideas/<idea-id>.json   (the Idea Board)
work/agent-scripts/<name>.json   (scripts from AI agents, waiting for review; done/ and discarded/ after)
work/instructions/<id>.json, work/instruction-topics.json, work/user-instructions.md   (User's instructions → Global Instructions: one card per file; the .md holds the ones that are on)
work/project-instructions/<project-id>.md   (a project's own instructions that are on, and its Creation style picks with their full text; written by the studio)
work/styles/<cs-id>.json, work/style-headers.json, work/creation-styles.md   (User's instructions → Creation style: the owner's skills, one card per file; the .md lists them all)
work/bin/<id>/item.json, files/   (Recently deleted: each deleted thing's files at their old paths, until restored or deleted for good)
work/exports/   (copies you exported: finished videos, formats, single cropped clips, and backups "Pixel Studios backup <date> <time>.zip"; never overwritten; work/exports/.incoming/ holds a backup being brought back, for an hour)
branding/library/<id>.json (captions and hashtags), branding/watermarks/<id>.json (+ pictures/), branding/watermark-folders.json (made and stamped by the watermarks add-on; loaded and backed up by the studio)
media/audio/<id>.json, media/audio/files/   (Catalog → Audios; files from Openverse also have source, openverse_id, license, license_url, creator, landing, credit)
media/image-library/<id>.json   (Catalog → Images)
media/images/projects/ (project pictures), media/images/ideas/, media/images/thumbs/, media/images/library/, media/images/project-images/<project-id>/ (a project's common images), media/images/lottie/ (animation files of saved LottieFiles animations)
creation-context/README.md   (the developers' handover: what was built and why, status, rules; for people and agents changing the studio's code, not for making videos)
connections/sites/<site-id>.json   (the owner's own websites and open APIs)   connections/site-marks/<site-id>.json (where a site puts its watermark)   connections/site-settings/, connections/site-usage/, connections/site-icons/
connections/local-models/<id>.json, connections/local-models/logs/, connections/local-models/tests/   (Connections → Locally hosted entries, what their hosts printed, Test results)
catalog/blocks/<kind>/<id>.json, catalog/templates/<id>.json, catalog/tags.json   (Catalog → Templates and Template blocks: the owner's own blocks, templates and tags; built-in ones are in the app's src/main/resources/templates/ folder, one file each)
models/<name>/   (the owner's local models, one folder each: model files, own packages, host, pixel-host.json; never write here unless asked)
downloads/ (inbox: the browser saves here)   downloads/<site-id>/<title>--<id>/<video title> - clip <n>.<ext>   (the clip's source_name keeps the site's file name)
versions/<path>/<time>.json   (last 20 earlier versions of each file)
```

Every JSON file has `_v` (format version, now 1) and `_at` (write time). `reel.json` holds `clip_order`. Paths stored in files are relative to `user-data/`.
