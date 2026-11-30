# Lessons from making videos

Part of the Pixel Studios guide for AI agents. Start at [main.md](main.md); always follow the owner's instructions first ([user-instructions.md](user-instructions.md)).

## Lessons from making videos (2026-11-28)

Learned while making real videos with the studio; follow them so the owner doesn't have to point them out again.

**Pictures in a scene**
- **Making scenes again (`?make=all&again=1`):** a clip's `edit.end` that was its old video's whole length follows the new video's length (fixed 2026-11-29; before that, a remade, longer clip was cut short at Build). A trim the owner chose (an end shorter than the old length) stays: after remaking a scene with a new length, check `edit` and, if the whole clip should play, send `POST /reels/<rid>/clips/<cid> {edit: null}` (the whole clip again).
- **Scenes that look empty:** use the Things block **Spread evenly** (`things-spread`, up to 10 pictures, its How many is 5 to start) and give the scene 4–5 pictures (`clip.images.things`, at most 10; more than a Things block shows are spread out instead, smaller, as best they fit; one with no room at all is left out). The editor's Images tab offers only the video's and project's images (add more in Components or on the project's page first): entries in `reel.images` / `project.images` whose picture came from your images carry `library` (that image's id, set by `POST …/images/<id>/image?from_image=<imageId>`), and `clip.images` holds those ids. A video's own templates are `reel.templates` (Components → Templates); a scene's template list shows only the project's and the video's. Put the most important picture **first**: it's the main one, drawn biggest and centred.
- **Switching a template's Things slot** to another block: reset that slot's settings (`template_settings` / the template's `settings.things`) or set `count`; old values (a hero's `count: 1`) carry over and quietly limit the pictures.
- **The owner dislikes tiny, emoji-sized pictures in corners**, everything bunched at the top or bottom, and pictures overlapping the text, a face or each other. Spread evenly avoids these; check the frames anyway.
- **Pick pictures that look right at any size:** transparent PNGs, SVGs or LottieFiles animations. A picture with a solid background (a white card) is shown whole, card and all. An SVG with no moving parts, or an animation, that draws outside its own frame is clipped to it, so only part of it shows: choose another (for example "DNA double helix" from Wikimedia does this). An animation whose drawing is small inside its frame (thin dots) looks small even at a fair size.
- **Measure before judging:** sizes are auto-trimmed to each picture's drawing (`fit`); `fit.blank` ≥ 0.25 means an animation shows next to nothing for a quarter of its loop (use `plays: once` or `still`).

**Voices and words**
- Make voices with `POST .../voice` (or `?make=all`), not `/speak` yourself. Build mixes them in at their scenes and each scene's length follows its voice: never add voice tracks or set lengths by hand for that (since 2026-11-28; before that, voices had to be added as tracks). `clip.voice.words` are the **script's own words**; whisper only times them (it writes Hinglish in Urdu script or misspelt). Never put whisper's own text into subtitles. Voices made before 2026-11-28 may still hold whisper's text: make them again.
- New projects are **Expressive**; write short lines with fitting emotions and `[pause 0.6]` where a breath helps. **Write `lines` with emotions in every scene of every script, even when the project is Plain** (the owner reads them in the Voice tab and expects them; 2026-11-29), and make a video document's `script` the scene-by-scene script (see **A complete video document** in [video-json.md](video-json.md)), never only notes. Don't change a project's `voice_style` or emotion table unless asked.

**Making and building**
- Make all of a video's scenes with **`/<project>/<video>?make=all`** (see **Making every scene at once** in [local-models.md](local-models.md)), then Build. Build answers 409 while a scene is still being made: wait and build again; never build around a missing scene.
- After a change to the studio's code, a **re-render** is enough: scenes and voices already made are kept (`again=1` remakes them).
- **Check the frames** after building (a contact sheet of a few seconds into each scene): text readable, nothing overlapping, pictures evenly spread, the main picture biggest.

**Working with the owner and other sessions**
- The owner reviews before anything is committed; never commit, push or post unless the owner says so in their own words.
- To test on real data, make a throwaway video ("TEST … (delete me)"), check it, then delete it and its voice (they go to Recently deleted) and say so. Never change the owner's real videos to test.
- When the studio itself needs changing (a bug, a new block), send the session that maintains the studio a clear report: what you saw, where (file and lines if you know), and what you'd expect; then re-render when it says the fix is live.
- Names in the studio (2026-11-29, layout 3): **Connections** (`/connections/video`, `/connections/clipping`, `/connections/captions`, `/connections/audio`, `/connections/images`, `/connections/scoring`: your websites, built-in websites, open APIs, locally hosted), **Catalog** (`/catalog/templates`, `/catalog/motion-instructions`, `/catalog/audios`, `/catalog/images`; tags and a tag filter on every list), and a video's editor: the monitor and the picked clip's panel on top, and the video's tabs below: **Scenes, Script, Setup, Branding, Components** (Templates, Background music, Audio, Images), **Publish**. The clip's scene voice plays with its preview. Older page addresses (`/sites`, `/templates/images`…) still open. The screen, the API and the folders now use the same names (see **Data layout** in [data-layout.md](data-layout.md)).

**Cards, not copies (2026-11-29).** The owner wants one generation reused everywhere: make a character, place, thing or background a card once (on the project when several videos share it), name it from every scene, and let Compile generate what's missing. Two controls choosing the same thing confused them ("In this scene" and the Images tab), so the Images tab is the only one now. A generated file never overwrites one they picked.

