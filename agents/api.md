# Running the studio and the API

Part of the Pixel Studios guide for AI agents. Start at [main.md](main.md); always follow the owner's instructions first ([user-instructions.md](user-instructions.md)).

## Starting the server

```bash
cd ~/Desktop/"Dream of Power/Pixel Studios" && ./run.sh      # builds if the Java code changed; port from settings.txt (8765)
```

Run it in the background, and check it's up with `curl -s http://127.0.0.1:8765/api/state`. The owner opens it at `http://pixelstudios.localhost:8765/` (same server; it answers only to `pixelstudios.localhost`, `localhost` and `127.0.0.1`, set by `host` in `settings.txt`).
For tests, point it at a throwaway data folder and port so you never touch the owner's data:
`PIXEL_STUDIOS_DATA=/tmp/rs-test PIXEL_STUDIOS_PORT=8799 ./run.sh`.

**Changing the code:** run `python3 tests/api_test.py` before every commit. It starts the studio on a throwaway folder with stand-in Instagram and Google servers and checks every feature through the API (about a minute). Never push the repository anywhere.

**Rule for the left menu:** every entry in it has a logo. `navItem(id, label, meta, active, logo)` takes the logo as its last argument and logs an error without one. Use `appIcon("<name>")` for the app's own pages (a new SVG in `static/icons/`, part of the website, never in `user-data/`), `avatar(project)` for projects (the only pictures the owner sets), and `platformIcon(platform)` for dashboards.

**Rule for files:** a file is named once, when it's saved (a download is filed as `<video title> - clip <n>.<ext>`, a video's folder as `<title>--<id>`), and **never renamed or moved afterwards**. When a title changes, clips are reordered or a project changes site, only the JSON changes: records hold each file's path (`clip.original`, `reel.final`, `project.picture`), and the code always follows those paths instead of rebuilding names. Replacing a clip's video stores a new file (and deletes the old one); it doesn't rename.

## API

Base URL: `http://127.0.0.1:8765/api`. Request bodies are JSON (`Content-Type: application/json`) unless noted. Errors return `{"error": "..."}` with a 4xx/5xx status. `<platform>` is `instagram` or `youtube`.

| Method & path | Body | Does |
|---|---|---|
| `GET /state` | | Everything in full: `sites`, `projects`, `reels` (newest first), `ideas`, `accounts` (`{instagram: [...], youtube: [...]}`, no secrets), `youtube_client` (`{has_client}`), `config` (includes `unsaved`, `saved_at`, `autosave`). Use this. |
| `GET /outline?since=<rev>` | | What the page polls. Returns `{same: true, rev}` when nothing changed since `rev`; otherwise `rev`, `full`, `reel_ids` (all, in order), `reels` (only the changed ones unless `full`; light: clips as `{id, status}`, no `script` but `has_script`, publish records without `details` except YouTube `privacy`), light `ideas` (`text` cut to 280 characters, no `html`, `more: true` when there's more) and the rest as in `/state`. |
| `GET /reels/<rid>` | | One video in full (as in `/state`) |
| `GET /ideas/<iid>` | | One idea in full |
| `GET /ideas?q=<words>` | | `{ids}` of ideas whose title, notes or picture captions contain the words |
| `POST /save` | | Write every held-back page edit now. Returns `{saved, saved_at}`. |
| `POST /agent-scripts` | a script (see **Writing scripts for the owner to review** in [scripts.md](scripts.md)) | Put a script in the inbox. Returns it with its file `name`. |
| `GET /agent-scripts` | | `{scripts, folder}`: what's waiting. Each has `name`, `ok` (false with `error` for an unreadable file) and the fields. |
| `POST /agent-scripts/<name>`, `POST /agent-scripts/<name>/create`, `DELETE /agent-scripts/<name>` | | The owner's review: save changes, make it a video (`{project_id, stage}`), or set it aside. **Not for agents** unless the owner says so. |
| `POST /reels/import` | `{project_id, doc, apply?, choices?}` | A whole new video in a project from one video document: checked (`{summary, issues}`), or made with `apply: true` (`{reel, summary, issues}`). |
| `POST /projects/import` | `{doc, apply?, choices?}` | A whole new project from one document (settings, images, videos): checked (`{summary, issues}`), or made with `apply: true`. Format: `/project-format.json`. |
| `GET /reels/<rid>/export` | — | The whole video as one JSON document (see **A whole video as JSON** in [video-json.md](video-json.md); the format: `/video-format.json`). |
| `POST /reels/<rid>/import` | `{doc, apply?, mode?: "update" \| "append", remove_extra?, choices?}` | Checks a video document (`apply` false: `{summary, issues}`), or imports it (`apply: true`). |
| `GET /reels/<rid>/progress` | — | How its build is going or went: `{state: idle \| queued \| running \| done \| failed \| cancelled, percent, now, position?, steps}`. |
| `GET /builds` | — | The build queue: `{jobs: [{video, title, requested, state: building \| queued \| preparing \| stalled, position, percent?, now?}]}` (preparing and stalled: getting ready in a page, not in line yet). |
| `DELETE /builds/<rid>` | — | Cancels at any stage: a waiting build, the one building (the old video stays), or one getting ready or stalled (its page stops; that run can't join the line after). |
| `POST /reels/<rid>/progress` | `{state: preparing \| beat \| cancelled \| failed, run, now?, percent?, steps?, error?}` | The page's Compile run (2026-12-01): what it's doing, and `beat` every 5 s; quiet for a minute → `stalled`. The answer is the progress (`cancelled` tells the page to stop). `POST /reels/<rid>/build {run}` refuses a run that was cancelled (409). |
| `POST /sites` | `{id?, name, url, note?, plan?: "free" \| "free + paid" \| "paid", domains?: "a.com, b.net", kind?: "video" \| "clipping" \| "captions" \| "audio" \| "images" \| "scoring", type?: "website" \| "api", test?: "https://…"}` | Add or edit one of the owner's own sites (`test`: an open API's Test address). Every site in `/state` has `kind` and `type`: video sites make video from words; clipping sites (`clippingsite =` lines in settings.txt) cut long videos into shorts; `type: "api"` is an open API. |
| `POST /sites/<id>/test` | — | An open API's Test: asks its Test address (`test`, else its address; with `test_body`, a POST) and keeps the result as `last_test` `{at, ok, status, ms, type, bytes, address, preview, error?}`. A website has none (400). |
| `POST /watermarks` | `{id?, name, kind: "picture" \| "text", text?, color?: "#rrggbb", font?, style?: "shadow" \| "outline" \| "box" \| "plain", folder?, place?: {x, y, size, opacity}, places?: {vertical\|portrait\|square\|landscape\|pin\|classic: {x, y, size, opacity}}}` | Save one of the owner's own watermarks (`user-data/branding/watermarks/<id>.json`); listed in `/state` → `watermarks` (with `file` for a picture), with `watermark_fonts` ([{id, name}]) and `watermark_folders`. `place` is where it sits by default; `places` overrides it for a shape. |
| `POST /watermarks/<id>/image` | raw picture bytes, header `X-Filename` | Its picture (PNG keeps transparency; `user-data/branding/watermarks/pictures/`) |
| `POST /watermarks/<id>/await` | `{site: <image site id>, see_through?: bool}` | The next picture downloaded from that site becomes its picture (white made see-through). `POST /watermarks/<id>/cancel` stops waiting. While waiting it has `waiting: {site, since}`. |
| `POST /sites/<id>/limit` | `{count, per: "hour" \| "day" \| "week" \| "month"}` or `{reset: true}` | The owner's own limit for a site (0 = none). Sites in `/state` have `limit`, `limit_default`, `limit_own`, `used` (in the current period), `icon` and `icon_own`. Defaults are in `defaults/site-limits.json`. |
| `POST /sites/<id>/usage` | `{add: 1 \| -1}` or `{set: n}` | Correct the count (made outside the studio), or set how many were used in the current period. Arrivals from the site count by themselves. |
| `POST /sites/<id>/icon` | raw picture, header `X-Filename` | The owner's own icon for a site; `DELETE` goes back to its logo (`static/site-logos/<id>.png`). |
| `POST /api/videos/upload`, `POST /api/videos/commons`, `POST\|DELETE /api/videos/<id>` | see **Videos** in [video-json.md](video-json.md) | Catalog → Videos: short videos for scene backgrounds, kept at a chosen quality without sound. |
| `POST /reels/<rid>/images` | `{id?, kind: "character" \| "place" \| "thing", name, notes}` | A video's character, place or thing (`reel.images`: `[{id, kind, name, notes, image, library?}]`, `library` = the Catalog → Images id the picture came from). Every video works this way (there's no `story` switch any more). `DELETE /reels/<rid>/images/<sid>`; `POST …/images/<sid>/image` (raw picture, or `?from_image=<imageId>`); `POST …/images/<sid>/await {site}` waits for a picture from an image site (returns the `prompt` to paste); `POST …/images/<sid>/cancel`. A clip's `images` (place, characters, things: card ids) adds their descriptions to its prompt. The old `/story` addresses still work. |
| `POST /reels/<rid>/images {id, gen}` (or `/projects/<pid>/images`) | `gen: {prompt, via, options?, tries?, on_fail?, score?, cutout?}` or `null` | A card's **Generate** settings: its picture got from a prompt at Compile. `via` and the source's `options` come from `/state` → `generators` (`[{id, name, medium, kind, options: [{key, label, type, choices?, default}]}]`). Checked (400 with the reason). Cards carry `gen_due` (true when it has no picture, or when its settings changed since it made the current one; a picture the owner picked is never due). |
| `POST /reels/<rid>/images/<id>/generate` (or `/projects/<pid>/…`, `…/videos/<id>/generate`) | — | Generate now: `{id, name, card, passed, attempts: [{score?, ok}]}`; 422 when none passed and `on_fail` is `fail`. |
| `POST /reels/<rid>/videos` (or `/projects/<pid>/videos`) | `{id?, name, notes?, video?, gen?}` | A **video card** (`videos: [{id "v-…", name, notes, video, gen?}]`); a scene's `bg.video` names it. `DELETE …/videos/<id>`. |
| `GET /reels/<rid>` → `gen_due` | — | The cards this video needs made (its own, and its project's that its scenes name): `[{owner, list, id, name}]`. Compile generates them first, as steps, and stops early when one fails. |
| `POST /images/<id> {moves}` | see **Rigged pictures** in [media.md](media.md) | A rigged picture's Movements (`null` clears). |
| `POST /images/tabs`, `/audio/tabs`, `/videos/tabs` | `{tabs: [{id?, name, tags?, any?, q?, kind?}]}` (kind: picture \| svg \| lottie for images, music \| effect \| voice for audio) | Catalog tabs (all of them, replaced); `/state` → `image_tabs`, `audio_tabs`, `video_tabs`. |
| `GET /movements`; `POST /movements`; `DELETE /movements/<id>` | `{id?, from?, name, description?, tags?, steps: [{part, kind, amount?, speed?, mirror?}], when?}` | Catalog → Templates → Movements (see **Rigged pictures** in [media.md](media.md)). |
| `POST /templates/blocks {…, custom}` | `{keyframes, duration, delay?, easing?, loop?, at?: start \| end}` or `null` | A block of the owner's with a movement of its own (background, character, things, big text, camera, transition). |
| `POST /projects {id, audios}` | `[audio ids]` | Components → Audio: the sounds a project uses. |
| `GET /aspects`; `POST /aspects`; `DELETE /aspects/<id>` | `{id, name, description?, tags (character / place / thing), pivot?, positions?: [{id, name, note?}]}` | Catalog → Templates → Movable aspects: the named parts drawings can have. |
| `POST /movements {id, variants}` | `[{tags, steps, when?}]` | A movement's ways for kinds of picture (built-in movements accept only this). |
| `POST /templates {id, cast}` | `{characters?: [{x, lift, size, flip, delay, block, settings, moves, enter, exit, path, rotate, opacity, z}] (0–20), things?: {count, size, max, items: [{x, y, size, move, delay, enter, exit, path, flip, rotate, opacity, z, settings}] (0–30)}}` or `null` | A template's cast: who stands where and how each one moves. Every field and range: **[templates.md](templates.md) §4**. |
| `POST /templates {id, needs_own}` | `{characters?: 0–20, place?, text?: required \| optional \| none}` (`{}` = from its blocks) | A template's What it needs, set by the owner; `needs` is the result. |
| `GET /reels/<rid>/clips/<cid>/template-spec` | — | Exactly what the scene's template will draw: frame, template, `needs`, `template_notes`, `cast`, effective `slots` and the scene's pictures (see [templates.md](templates.md) §2). |
| `POST /templates {id, instructions_own}` | text or `null` | The owner's own words for a template (shown first in its `instructions`, and as `template_notes` in a scene's spec). |
| `POST /reels/<rid> {posted}` | `{where?, url?}` or `null` | Marked as posted by hand (another app or account); counts as posted. |
| `POST /reels/<rid>/publish/<platform>/<account>/mark` | `{posted: true, url?}` or `{posted: false}` | Marked as posted there by hand (`manual: true`), or not posted. |
| `GET /instructions?project=<pid>` | — | A project's own user instructions: `{instructions, enabled_text, file}` (`file` = `work/project-instructions/<pid>.md`; it also holds the project's **Creation style** picks). |
| `GET /styles` | — | Creation style (the owner's skills): `{styles: [{id "cs-…", header, title, text, by, created, updated}], headers, file}` (`file` = `work/creation-styles.md`). Also in `/state` → `styles`, `style_headers`. |
| `POST /styles` | `{header, title, text, by?}` | Save a style (a skill) under a header; `by`: your name when you write one. `POST /styles/<id>` changes one (its header can't change while a project picks it); `DELETE /styles/<id>` (projects that picked it lose that pick; Recently deleted). |
| `POST /styles/headers` | `{name}` | A header of the owner's own (`…/headers/rename {from, to}`: projects' picks follow; `…/headers/remove {name}`: only when empty). The 12 built-in headers stay. |
| `GET /styles/samples` | — | Sample styles (`agents/sample-creation-styles.md`): `[{header, title, text, have}]`. |
| `POST /projects {id, styles}` | `{header: style id}` | A project's creation style, one per header (`{}` = none). Agents follow the picks. |
| `POST /templates {id, sfx}` | `[{audio, when, offset?, volume?}]` | A template's sound effects pinned to moments (templates.md §4b). A scene's own: `POST /reels/<rid>/clips/<cid> {sfx}` (`null` = the template's), and its own cast: `{cast}`. |
| `POST /reels/<rid>/sfx-times` | `{clips: {<cid>: [{audio, at, volume?}]}}` | When each scene's SFX play, in seconds into the scene (the page sends it at Compile; `[]` clears one). The build mixes them in at each scene's place. |
| `POST /projects/<pid>/images` | as `POST /reels/<rid>/images` | A project's common characters, places and things (`project.images`, pictures in `user-data/media/images/project-images/<pid>/`), with the same `DELETE …/images/<sid>`, `…/image`, `…/await`, `…/cancel`. Every video in the project can name them in a clip's `image_refs`, next to its own. |
| `POST /watermarks/folders` | `{name, from?}` | Add a watermark folder, or rename `from` (its watermarks move with it). `DELETE /watermarks/folders/<name>` removes it (its watermarks stay, outside folders). |
| `DELETE /watermarks/<id>` | | Delete it (new builds leave it off) |
| `POST /sites/<id>/watermarks` | `{areas: [{label?, x, y, w, h}]}` (% of the picture, at most 6) or `{reset: true}` | Where that site puts its watermark (owner's own areas, kept in `user-data/connections/site-marks/<id>.json`). Sites in `/state` have `watermarks` (own or default), `watermarks_own`, `watermarks_default`, `watermarks_note`; defaults come from `defaults/watermarks.json`. |
| `POST /sites/<id>/watermarks` | `{shape: "vertical" \| "landscape" \| "square" \| "portrait" \| "pin" \| "classic", areas}` or `{shape, same: true}` | Where the site puts its watermark on downloads of that shape, when it's elsewhere than on the others (`same` forgets it). Sites in `/state` have `watermarks_by_shape: {shape: areas}`. A new project's crop uses the areas for its shape. |
| `POST /templates/tags` | `{id: <template or block id>, tags: [..] or "a, b"}` | The owner's own tags on a template or block (built-in ones too; at most 12, each at most 30 characters; empty = none), kept in `user-data/catalog/tags.json`; `/state` → `templates.templates[].tags` and `templates.blocks[].tags`. Tag only when the owner asks. |
| `POST /templates/blocks` | `{from: <block id>, name, note?, values?}` or `{id, name?, note?, values?}` | Make your own block as a copy of another (built-in or yours) with its own setting values, or change one of yours. Built-in blocks (`templates/blocks.json`) can't be changed. `DELETE /templates/blocks/<id>` (refused while a template, a video's sound or a scene uses it). |
| `POST /templates` | `{from?: <template id>, name, note?, slots: {layout, background, character, things, big_text, captions, camera, transition, sound: <block id or name>}, settings?: {slot: {key: value}}}` or `{id, …}` | Make or change one of your templates (unique name; every slot a block of its kind; settings only for keys its blocks have). Built-in templates (`templates/templates.json`) can't be changed. `DELETE /templates/<id>` (refused while a project, video or scene uses it). `/state` → `templates: {kinds, blocks, templates}`; each template has `needs`, each block its `settings` (with defaults), `builtin`, and for yours `base`. Clips show `template_effective`, `sound_effective` and `template_check` (what's missing). Leave templates to the owner unless asked. Every block has an `instruction` (what a renderer follows, with `{setting}` placeholders) and every template an `instructions` text with its values filled in. A clip may have `template_settings: {slot: {setting: value}}` (its own values for its template's blocks; `{}` takes them away), and `GET /reels/<rid>/clips/<cid>/template-spec` returns everything needed to make that scene: `frame` (width, height, fps), `scene` (visual, narration, on-screen text, characters, places, things with their pictures, language, voice), `template`, `needs`, `check`, `slots` (each block, its values and filled instruction) and one `instructions` text. Settings of type `image` and `audio` (a background's `picture`, a sound's `track`) take an id from `/state` → `images` / `audio`, or `""`. |
| `GET /openverse/search?q=&category=music\|sound_effect&length=short\|medium\|long&all=1&page=` | | (length: short under 30 s, medium 30 s–2 min, long over 2 min; mapped to Openverse's own groups since 2026-12-01) Search Openverse's openly licensed audio (through the studio; address `openverseApi` in settings.txt). Only CC0, PDM and CC BY unless `all=1`. Results: `{id, title, creator, license, license_version, license_url, landing, preview, duration (s), category, attribution, safe, warning}`. |
| `POST /openverse/save` | `{id, kind?: "music" \| "effect" \| "voice", allow?: true}` | Save that Openverse file into Catalog → Audios with `source: "openverse"`, `license`, `creator`, `landing`, `credit`. A licence with limits (NC/ND/SA) is refused unless `allow: true`: only with the owner's say. Saving it twice returns the existing entry. |
| `DELETE /sites/<id>` | | Remove an own site (refused while a project uses it) |
| `POST /projects` | `{id?, name, topic, description?, folder?, source_url?, credit?, clip_length?, site, format: "vertical" \| "landscape", prompt_prefix, prompt_suffix, color, crop:{top,bottom,left,right,lock?}, brand?: {marks: [{mark, x?, y?, size?, opacity?}, … up to 6]} | {off: true}, times?: [{from, to, end}] (parts cut out of each new clip, in seconds; end = counted back from the end; a new project gets its site's timed marks; the older trim?: {start, end} still works), audio?: {mode: "clips" | "music" | "mix", pool: [audio ids given out in turn to new videos], volume, fade_in, fade_out, loop, site}, caption_site?, thumb_mode?: "template" | "pool" | "none", thumb_pool?: [image ids], crops?: [{id?, name, shape: "vertical" | "landscape" | "square" | "portrait" | "pin" (2:3) | "classic" (4:3) | "custom" (with width, height), preset?: "ig-post-square" | "yt-video" | … (which platform it's for; a label only), lock?, top, bottom, left, right}], caption_template, yt_title_template, yt_description_template, yt_tags, yt_privacy, yt_category, yt_made_for_kids, yt_synthetic, accounts: {instagram: [aid], youtube: [aid]}, language?, voice?, subtitles?, template?, music_mood?, maker?, camera?}` (the last ones: what its videos get by default, see **Voice & style** in [scripts.md](scripts.md); a new project gets `voice_style: "expressive"` unless you send another) | Create, or update when `id` matches. Changing `format` re-crops every clip of the project. Templates use `{title}` and `{script}`. Crops are % cut from each edge of the downloaded video (0–90, at least 10% kept per axis). `crops` are up to 4 extra **versions**: every clip is also cropped into each (`clip.versions.<id>.file`) and Build also makes the finished video in each (`final_versions`); posting uses the main crop and `format`. `lock` only tells the page to keep the box in that shape. |
| `POST /projects/layout` | `{folders: [names in order; a folder inside another is a path, "Parent/Child"], items: [{id, folder}] in order}` | The left menu's layout (the owner's drag and drop): project order, each project's folder (`""` = top), and folders in order, empty ones too. Rename a folder by sending its projects with the new name; remove one by leaving it out. Kept in `user-data/settings/project-layout.json`; `/state` lists `projects` in this order and `folders` in theirs. Leave it to the owner unless asked. |
| `DELETE /projects/<pid>` | | Only works when the project has no videos (its picture is deleted too) |
| `GET /bin` | | Recently deleted: `{items: [{id, kind, name, deleted, files, meta, bytes}], bytes, folder}`. Every delete in the API moves the thing here (kinds: `video`, `clip`, `project`, `idea`, `image`, `audio`, `watermark`, `template`, `block`, `instruction`, `style`, `guide`, `movement`, `aspect`, `card`; since 2026-12-02 also `library` (caption/hashtag card), `video-card`, `local-model`, and `file`: a replaced clip video, captioned version or card picture). |
| `POST /bin/restore` | `{ids: [...]}` | Put them back where they were (a project before its videos, a video before its scenes). Refused for one whose project or video is deleted, or whose place is taken. Returns `{done: [ids], failed: [{id, name, error}]}`. |
| `POST /bin/delete` | `{ids: [...]}` | Delete them for good from the Mac; can't be undone (Rule 10). Same answer. |
| `POST /projects/<pid>/picture` | raw image bytes, header `X-Filename: name.jpg` | Set the project's picture (resized to 320 px into `media/images/projects/`; the old one is deleted). Field `picture` = path inside `user-data/`, served at `/user-data/<picture>`. |
| `DELETE /projects/<pid>/picture` | | Remove it |
| `POST /reels` | `{project_id, title, prompts:[...], script?, stage?: "making" \| "script", source_url?, credit?, language?, voice?, subtitles?, template?, music_mood?, maker?, camera?, images?}` | Create a video, one clip per prompt (a line of text, or a scene object as in **Scenes** in [scripts.md](scripts.md); their `characters`/`places`/`things` become the clips' `images`). The older `story_items` still works. In a **clipping project** each prompt is a *moment to cut* (`"about 12:30–13:05: …"`, or `"timestamp: find it — …"`; never invent timestamps), `source_url` is the long video's page and `credit` its credit line. Only use sources the owner may reuse (their own, public domain, or Creative Commons allowing changes) and credit them. Videos in `/state` have `kind` (`generation` or `clipping`). |
| `POST /reels/<rid>` | `{title?, script?, stage?, crop?, brand?, language?, voice?, subtitles?, template?, music_mood?, maker?, camera?}` (null = the project's) | Edit. `stage: "making"` starts a script-only video. `crop` is one crop for every clip of this video and `brand` its own watermark setting (`null` = the project's again); both apply at the next build. |
| `DELETE /reels/<rid>` | | Delete it, its folder and its downloads (posts stay on the platforms) |
| `POST /reels/<rid>/order` | `{clip_ids:[...]}` | Reorder (must list every clip once) |
| `POST /reels/<rid>/clips` | `{prompt}` | Add a clip at the end |
| `POST /reels/<rid>/clips/<cid>` | `{prompt?, crop?, brand?, description?, name?, narration?, on_screen_text?, camera?, length?, maker?}` (null or "" takes a scene field away) | Edit. `name` is the clip's own name (empty = "Clip <n>"). A crop or watermark setting here overrides the video's and the project's (`null` goes back); it applies at the next build. A **watermark setting** is `{marks: [{mark: <watermark id>, x?, y? (its centre, % of the finished picture), size? (picture: % of width; text: height in % of the picture), opacity? (0-100)}, …]}` (up to 6, stamped in order; what's left out comes from the watermark's own `places`/`place` for the video's shape), or `{off: true}` for none. The older single `{mark, x, y, size, opacity}` still works. The most specific wins: clip, else video, else project. `description` is a note for the owner, never part of the prompt. |
| `DELETE /reels/<rid>/clips/<cid>` | | Remove the clip and its videos |
| `POST /reels/<rid>/clips/<cid>/await` | | Mark *waiting*: the next new inbox video from this clip's site goes to it |
| `POST /reels/<rid>/clips/<cid>/cancel` | | Stop waiting |
| `POST /reels/<rid>/clips/<cid>/import` | `{path, move?:false}` | Use a video already on disk (copied unless `move: true`) |
| `POST /reels/<rid>/clips/<cid>/upload` | raw bytes, header `X-Filename: name.mp4` | Upload a video |
| `POST /reels/<rid>/clips/<cid>/reprocess` | | Read the clip's video again (length and size) |
| `POST /reels/<rid>/build` | `?wait=1` (optional) | Puts the video in the **build queue** and answers at once `{queued, position, already, building}` (with `?wait=1`: waits and answers the built video). Refused at once (409, naming the scenes) while a scene is still being made (`rendering`, or `status: processing`), 400 with no ready scene. When its turn comes: Crop every **ready** clip (its own `crop`, else the project's), fit it to the project's shape and join them in order into `final.mp4`, in one ffmpeg run from the originals; the same for each of the project's `crops` formats (`final--<id>.mp4`). Clips are never cropped or copied before this. Synchronous. |
| `POST /reels/<rid>/export` | `{what: "final" \| "<format id>" \| "clip:<cid>", speed?: 1 \| 1.25 \| 1.5 \| 1.75 \| 2 \| 2.5 \| 3, quiet?: true}` | Save a copy (with `speed`, played that much faster, sound at the same pitch, named "… (1.5x).mp4") in `user-data/work/exports/` (readable name, never replacing one) and show it in Finder (not with `quiet`). The finished video must be built and current; a clip is cropped and fitted on the way out. Returns `{file, name}`. |
| `POST /backup/export` | `{projects: [ids] \| "all", media?: true, extras?: true, connections?: false, passphrase?, reveal?: false}` | Back up projects as one zip in `user-data/work/exports/` (`Pixel Studios backup <date> <time>.zip`, never replacing one): `backup.json` (the manifest), each project with all its videos (clips, finished videos, scripts, pictures), and with `extras` the watermarks they use, watermark folders, the owner's own sites, site marks and settings, site icons, the caption & hashtag library, `project-layout.json` and `settings.json`. `media: false` leaves out video, audio and picture files. `connections: true` (needs a `passphrase` of 8+ characters) adds every Instagram/YouTube sign-in and the Google app, sealed with AES-256-GCM; **owner only: agents never back up or bring back sign-ins (Rule 2).** `reveal: true` shows it in Finder. Returns `{file, name, size, projects, videos, connections}`. |
| `POST /backup/inspect` | raw zip bytes, header `X-Filename` | Read a backup without changing anything: `{token, made, projects: [{id, name, exists}], videos, media, extras, connections, connections_count}`. The file waits an hour under `exports/.incoming/` for the import. |
| `POST /backup/import` | `{token, projects?: [ids] (default all), extras?: true, connections?: false, passphrase?}` | Bring a backup back. Only adds: projects, videos, watermarks, sites and library items already here (same id) are skipped and listed, `settings.json` and `project-layout.json` are never replaced (imported projects are added to the menu order). Sign-ins only with `connections: true` and the right passphrase (owner only, Rule 2), and only accounts not here yet. Returns `{added: {projects, videos, watermarks, sites, library, connections}, skipped: [{kind, id}]}`. |
| `POST /reels/<rid>/publish/instagram/<aid>` | `{caption?}` or `{reset: true}` | Set this video's Instagram caption (else the project's template) |
| `POST /reels/<rid>/publish/youtube/<aid>` | `{title?, description?, tags?: "a, b", privacy?: "public" \| "unlisted" \| "private", category?: "22", made_for_kids?, synthetic?}` or `{reset: true}` | Set this video's YouTube details |
| `POST /reels/<rid>/publish/<platform>/<aid>/upload` | | Start uploading to that account in the background; poll `GET /state`. Refused unless the video's project is linked to the account. |
| `POST /reels/<rid>/publish/<platform>/<aid>/stats` | | Fetch this video's numbers there |
| `POST /reels/<rid>/publish/<platform>/<aid>/forget` | | Forget a post the owner deleted on the platform, so it can be posted again (ask first) |
| `POST /publish/<platform>/stats`, `POST /publish/<platform>/<aid>/stats` | | Fetch stats for everything posted to every account (or one). Returns `{updated, errors}`. |
| `POST /reels/<rid>/reveal` | `{what: "final" \| "downloads" \| "reel"}` | Open it in Finder (for the human) |
| `POST /ideas` | `{title?, text?, html?, color?: "#rrggbb", pinned?, project_id?, expect_pictures?}` | Add an idea to the Idea Board (needs a title, text, or `expect_pictures: true` before uploading pictures) |
| `POST /ideas/<iid>` | same fields | Edit |
| `DELETE /ideas/<iid>` | | Delete it and its pictures (videos made from it stay) |
| `POST /ideas/<iid>/images` | raw image bytes, header `X-Filename` | Add a picture (at most 20; shrunk to 1600 px) |
| `POST /ideas/<iid>/images/<pid>` / `DELETE` | `{caption}` | Caption or remove a picture |
| `POST /ideas/<iid>/to-video` | `{project_id?, prompts?:[...]}` | Make a **script-only** video from the idea (title = idea title, script = its text); the idea's `videos` lists it |
| `POST /settings` | `{watch_folders?:[...], accept_unknown_source?, ffmpeg_threads?, autosave?: seconds (0 = off, at most 3600), custom_sizes?: [{id?, name, width, height}]}` | General settings. `custom_sizes` are the owner's own sizes for crop versions (even, 64–4096 px), shown in `/state` → `config.custom_sizes`. A version in one has `shape: "custom"`, `width`, `height` and `preset: "c-<size id>"`. |
| `POST /instagram/test`, `POST /youtube/test` | | Check the connection: `{username}` / `{channel_title}` |
| `POST /accounts/<platform>/<aid>/test` | | Check one account's sign-in |
| `POST /accounts/<platform>/<aid>` | `{name}` | Rename an account (adding accounts, tokens and sign-ins are for the owner) |
| `POST /connections/check` | | Test every account's sign-in now. Returns `{result: {<account id>: …}, accounts}`; each result is `ok`, `expired`, `not connected` or `unreachable: …`. |

Connecting (`/instagram/connect`, `/youtube/client`, `/youtube/connect`) and disconnecting are for the owner, in the dashboards.

**Idea fields (`/state` → `ideas`, pinned first, then most recently changed):** `id`, `title`, `text` (plain; always present, used for search and scripts), `html` (formatted notes with fonts, sizes, colours; optional, filtered to a safe set of tags and styles when shown; send only `text` to replace it with plain text), `color`, `pinned`, `project_id`, `images` (`[{id, file, caption}]`, `file` served at `/user-data/<file>`), `videos` (reel ids made from it), `created`, `updated`.

**Video (reel) fields in `/state`:** `setup` (the voice & style that applies: its own, else the project's, else the default; it was `scene_settings`), `images` (its characters, places and things), `id`, `project_id`, `title`, `script`, `stage`, `format` (the project's shape), `phase` (`script`, `in progress`, `ready` = built and current), `clips`, `downloads_folder`, `final_file`, `final_format`, `final_duration`, `final_stale`, `final_versions` (`[{id, name, shape, file, built, duration}]`: the finished video in the project's other crop versions), `versions_missing` (names of versions not built yet: re-crop, then rebuild), and `publish`:

```
publish.instagram.<account-id> = { account, linked, state, why_not, details: {caption}, status, error, media_id, permalink, posted_at,
                      stats: {views, reach, likes, comments, shares, saved, ig_reels_avg_watch_time (ms), fetched, insights_error?} }
publish.youtube.<account-id>   = { account, linked, state, why_not, kind: "short" | "video", details: {title, description, tags, privacy, category, made_for_kids, synthetic},
                      status, error, video_id, url, posted_at, stats: {views, likes, comments, privacy, upload_status, problem, fetched} }
```

**Expired sign-ins:** `accounts.<platform>[i].problem` is `{kind: "expired", message, detail, at}` when a sign-in expired or was removed (found by the checks 20 s after start and every 6 h, `POST /connections/check`, or a failed upload/stats call); otherwise `null`. While it's set, uploads answer **409** "needs reconnecting" and nothing is sent. **Don't try to fix it yourself:** tell the owner to reconnect in the dashboard (the problem clears by itself on the next working call). Instagram accounts also have `token_age_days` and `expires_soon` (true from 50 days; tokens last about 60): pass that warning on.

**`state`:** `not linked` (the project no longer publishes to that account), `not ready` (not built, or clips changed), `ready`, `not suitable` (see `why_not`), `uploading` (`status` shows the step, for YouTube with a %), `failed` (see `error`), `posted`.
**YouTube `kind`:** `short` when the built video is vertical and at most 180 s, otherwise `video`. YouTube decides this itself from the file; there is no flag to send.
**Clip fields:** `id`, `prompt`, `full_prompt` (what gets pasted), the scene's own `narration`, `on_screen_text`, `camera`, `length`, `maker` (when set), `maker_effective` and `camera_effective` (its own, else the video's, else the project's), `images` (`{place, characters, things, thing_sizes, morphs}`: its cards or pictures; their descriptions go into `full_prompt`. `image_refs` sent in is moved into `images` where that kind is empty, then dropped), `bg` (`{video, start, motion}`: its BG tab), `status` (`new` → `waiting` → `processing` → `ready`, or `error`), `original`, `file` (playable URL path of the original), `width`, `height`, `crop` (its own, if set), `duration`, `source_site`, `source_url`, `source_page`, `source_manual`.

Videos are served at `http://127.0.0.1:8765/<file>` (for example `/user-data/work/reels/…/final.mp4`). Only videos inside `work/reels/` and `downloads/` are served, never JSON.

## Recipe: a batch of videos

```bash
B=http://127.0.0.1:8765/api

# 1. Create a video in a project, with 4 clip ideas (ideas only, no style words)
curl -s -X POST $B/reels -H 'Content-Type: application/json' \
  -d '{"project_id":"cinematic-nature","title":"Snow leopard at dawn","script":"Hook: snow leopards can't roar.","prompts":["snow leopard stalking along a rocky ridge","close-up of its pale eyes","it leaps toward the camera","it disappears into falling snow"]}'

# 2. Give the human each clip's full_prompt, one list per site. Mark the clips waiting first, in order:
curl -s -X POST $B/reels/<rid>/clips/<cid>/await      # once per clip

# 3. Poll until every clip is ready, then build
curl -s -X POST $B/reels/<rid>/build

# 4. Optionally tailor the text per platform
curl -s -X POST $B/reels/<rid>/publish/youtube/<yt-account-id> -H 'Content-Type: application/json' -d '{"title":"Snow leopards can’t roar","privacy":"unlisted"}'

# 5. Upload only if allowed (Rules 1 and 6 in [rules.md](rules.md)), then poll publish.<platform>.state until posted / failed
# (only to accounts the video's project is linked to: its publish.<platform> lists them)
curl -s -X POST $B/reels/<rid>/publish/youtube/<yt-account-id>/upload
curl -s -X POST $B/reels/<rid>/publish/instagram/<ig-account-id>/upload
```

**Tips:** write clip ideas as one concrete visible action each (subject + action + setting), about 5 seconds long. Keep the same subject wording across a video's clips so the character stays recognisable. Use different projects for different topics instead of mixing sites inside one video. Vertical videos over 3 minutes go to YouTube as normal videos, not Shorts.

**Failed compiles** (the Compiling page's Failed part): `GET /api/builds` → `failed: [{video, title, project, at, error, step, steps}]` (since the studio started); `DELETE /api/builds/failed/<rid>` forgets one. When the page's Compile stops it posts `POST /reels/<rid>/progress {state: "failed", error, steps}`, so the step it stopped at is kept.

**Limits the normal routes enforce (2026-12-01; the import checks the same):** a project's name ≤ 80 and its text settings ≤ 5,000 characters; a video's title 1–200 (blank refused on update) and script ≤ 100,000; a scene's name ≤ 60, prompt/visual ≤ 2,000, description ≤ 500; a catalog item's name ≤ 80 when renamed; tags: at most 12, each ≤ 30. A project's `thumb_mode` (template | pool | none) alone decides a video's default thumbnail; `yt_thumb.auto` follows it.

**2026-12-01:** a template and a scene take **`elements`** (background elements: see templates.md 4c; `bg_element` blocks are a kind, not a slot). An image's `moves` actions and movements take **`sfx`** (templates.md 4d). `POST /reels/<id>/sfx-times` takes up to 48 sounds a scene (the template's and its pictures' movements').

**2026-12-01 (later):** a project and a video take **`elements`** (Components → Elements: named ready background elements, at most 40; templates.md 4c); every element (template, scene, ready) may have **`moves`** [{movement, speed?, amount?}] for a rigged picture. Video documents carry `elements` (the video's) and `scenes[].elements`; project documents `project.elements`. A BG elements block used by a project's or video's elements can't be deleted.

**2026-12-01 (movements):** a step may be `kind: "keys"` with `keys` [{at, deg?, x?, y?, ease?}] and `duration`; any step may have `phase` (0–0.95) and `delay` (s); `part: "whole"` moves the whole picture. A cast member may have `actions` [{move, when, offset?}] (≤ 6); SFX `when` may be `action:characters.<n>.<k>` / `action:things.<n>.<k>`. See templates.md 4e.
**2026-12-01 (later):** a movement may have `once: true` (each step plays one cycle, then rests); a picture's `moves.custom[n].once` (true or false) overrides it.

**2026-12-01 (overlaps and crops):** `POST /api/images/<id>/crop {x, y, w, h}` (parts of the picture; Catalog → Images, see-through SVG or PNG, not rigged, not a place, background or component; the original kept in `media/images/originals/`). An image's `fit` may have `reach` {x, y, w, h} (rigged: as far as its moving parts go). Cast members and layers may have `overlap_ok: true`. Import checks report `scenes[i].overlap[k]` issues (choices `apart`, `smaller`, `keep`).

**2026-12-01 (overlap fixes):** overlaps compare bodies (`fit`), not `fit.reach`; `apart` keeps both inside the frame (no room: `smaller` is the default); a check-only import of a document that adds images measures their pictures. Rigged pictures re-measured with `fit.v` 6.

**2026-12-01 (stuck compiles):** progress and `GET /api/builds` → `failed[]` may have `stuck: true` (failed by the studio: no progress for 5 min while building, 15 min while getting ready, or stalled 15 min). Limits: env `PIXEL_STUDIOS_BUILD_STUCK_MS`, `PIXEL_STUDIOS_PREP_STUCK_MS`, `PIXEL_STUDIOS_STALLED_FAIL_MS`.

**2026-12-01 (faces):** movement steps may be `{part, kind: "show", position, duration?}` (position: lower-case letters and digits; only with show). Aspects may have up to 12 positions; built-in `eyes` (open, wide, narrow, happy, closed, left, right), new `brows` (rest, raised, angry, worried), `mouth` (closed, open, smile, grin, laugh, angry, shout, surprised, frown). Built-in movements `m-face-laugh`, `m-face-smile`, `m-face-angry`, `m-face-shout`, `m-face-surprised`, `m-face-worried`, `m-face-wince`.

**2026-12-01 (drawing desk edits):** `POST /api/images/<id>/svg {svg}` replaces a library SVG's drawing (new file; the one before in `media/images/originals/`; `edited {previous, at, times}`; rig read again; `fit`, `cropped` dropped), `{undo: true}` puts the one before back. 400 for a non-SVG or a picture outside Catalog → Images, or no earlier drawing.

**2026-12-01 (loops across a cut):** a scene's `images.layers["characters.<n>"]` may have `carry`: place (default), any or never (characters only).

**2026-12-01 (camera on a moment):** a moving camera block's settings (template `settings.camera` / scene `template_settings.camera`) also take `when` (a moment like an SFX's; "" = its seconds) and `offset` (-5–30 s). `POST /api/reels/<id>/sfx-times` also takes `camera_notes: {clip id: "" | text}` (the page: the camera's moment wasn't there); kept as the clip's `camera_note`.

**2026-12-01 (library tags):** `POST /api/library` also takes `tags` (list or comma-separated; at most 12 of 30 characters, lower-cased); left out on an edit keeps them, `[]` clears them.

**2026-12-01 (scenes that move):** rigged part names may have digits (`ps-e1-wing-l`); a picture's `moves.custom` entries may have `element` (e1…e99), `from`/`to` (0–600 s, to > from) and `after` (0–59); at most 60 custom moves.

**2026-12-01 (element carry):** a scene's or template's `elements[n]` may have `carry`: place (default, not kept), any or never.

**2026-12-01 (only the video's or project's own):** `POST /api/reels/<id>/clips/<cid>` refuses (400) `images` naming a picture that isn't a card of the video or project (nor a Catalog picture one of them uses), a `bg.video` that isn't one of their video cards (or a Catalog video one uses), and `elements` that aren't their ready ones (Components → Elements, same action and picture) or the template's. Imports ask instead (add / skip); the import summary counts `videos_added` and `elements_added` too.

**2026-12-01 (Needs remake):** a clip's `voice_remake` (true/false; `POST /api/reels/<id>/clips/<cid>`). Compile and making every scene (`?make=all`) only make a new voice for a scene that has one when it's true ; it's set by itself when an edit changes what the scene says (narration, lines, emotion, intensity, speed, pause_after or voice_pick) unless that edit sends `voice_remake` itself, and any new voice (`POST …/clips/<cid>/voice`) clears it. Send `voice_remake: false` with an edit to keep the old voice.

**2026-12-01 (missing recordings):** a clip (as answered) has `voice_missing: true` when its voice's recording isn't in the audio library or its file is gone, and `file_missing: true` when its video file is gone. Compile and `?make=all` make such a voice (and a template scene whose video is gone) again; a build refuses (400 "Not built: …") while a ready scene's voice recording or video file is missing, instead of building it silent or without it.

**2026-12-01 (guides):** `GET /api/guides` → {guides, topics, file}; `POST /api/guides {id?, title, text, when?, group?, by?}`, `POST /api/guides/<id>`, `DELETE /api/guides/<id>` (to Recently deleted); topics as for instructions (`/api/guides/topics`). /state has `guides` and `guide_topics`.

**2026-12-01 (export speed):** `POST /api/reels/<id>/export {what, speed}`: speed is any number 0.25–3 (was 1, 1.25 … 3); slower than 0.5 the sound is slowed in steps.

**2026-12-02 (voice and the built video):** making a scene's voice (`POST /api/reels/<id>/clips/<cid>/voice`) marks a built video `final_stale` (voices are mixed in at Build): Compile again to hear the new voice in the finished video.

**2026-12-02 (requests):** a request body must be sent with `Content-Type: application/json` (else 415; uploads keep their own type). Project and site ids are letters, digits, - and _ only.

**2026-12-02 (voice volume, loudness):** two more video settings, given by the project and changed per video (`POST /api/projects {id, voice_volume, loudness}`, `POST /api/reels/<rid> {voice_volume, loudness}`; null = the project's): `voice_volume` 50–300 (%, default 100: how loud the scenes' voices are mixed at Build; sound effects and music keep their own volumes) and `loudness` `off` (default) or `normal` (the finished sound levelled to about -16 LUFS). Every mixed build ends with a limiter at -1 dB, so a raised voice can't clip. Changing either marks a built video out of date.

**2026-12-02:** an Instagram account's `ig_user_id` must be digits (400 otherwise). Publishing errors never carry a token.

**2026-12-02:** `GET /api/watcher` → `{scans}`: how many download-folder scans have finished since the start (for tests).
