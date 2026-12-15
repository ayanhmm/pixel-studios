# Code review: Pixel Studios, whole codebase (2026-12-08)

## Outcome (2026-12-08, findings 1–6 fixed on the owner's word "Fix 1–6 first"; not committed, live studio not restarted)

| # | Fixed how | Test that fails on the old code |
|---|---|---|
| 1 | `Backup.java`: export follows every Catalog id a project or its videos name (scene voice, voice pieces, SFX, music, video cards, pictures; and ids those entries name) to its entry JSON and files; `audio`, `videos`, `image-library` added to ROOTS and REF_ROOTS; manifest `catalog_users` (id → projects); restore adds an entry only when it's missing and a chosen project uses it, loads it into the Catalog, rewrites the image index; result `added.catalog`. Sign-ins untouched. | `backup` (a voice and a sound effect: in the zip, deleted, back after import) |
| 2 | `rigSvg` (app.js) removes processing-instruction and comment nodes and turns CDATA into plain text before serialising; `Images.cleanSvg` strips every `<?…?>`, escapes CDATA content (a `<style>`'s rules stay), and drops handlers after whitespace or `/`. | `svg_images` (server) and `page_checks` (new selftest.js check with the PI payload: no `<img>`, nothing ran) |
| 3 | `Voice.java` make and attachOwn: the automatic length is `VoiceMore.chainEnd(clip) + 0.65` when the scene has voice pieces (exactly `dur + 0.8` as before when it has none). | `voice_more` (a new first voice with a piece after it) |
| 4 | `run.sh` compiles into `build/classes.new-<pid>`, then moves the old folder aside and the new one in (a failed javac leaves the old classes; checked on a copy); `PIXEL_STUDIOS_CLASSES` builds into / runs from another folder; `tests/api_test.py` sets it to a temp folder (app-copy groups keep their own). agents/api.md and main.md say to test on a copy. | none automatic: checked by hand on a copy (build, broken build keeps 130 classes and the stamp, rebuild) |
| 5 | Movement editor (app.js `wireMovesPanel`): typing in Note or moving Speed/Amount redraws only the cards (`drawCards`), never `.mv-sel`. | checked in the browser on a scratch studio: typed with a 1.5 s pause and stepped the slider by keyboard; focus and text kept |
| 6 | `Ideas.java`: removing a picture puts it into Recently deleted (bin kind `idea-picture`, meta idea + picture); `Bin.java` restores it into the idea (refused while the idea itself is deleted); confirm text and the bin's label updated. | `ideas` (lands in the bin, restores with its caption) |

Full suite on a copy afterwards: **113 passed, 0 failed, 1 part skipped** (3D builder). Docs: README (backups, Recently deleted, SVG), agents api.md and main.md, testing-and-running.md.

**Checked further (same day, owner: "whatever was not tested, test that"):**
- #3 on the voice-model path too: `local_models` now makes a scene's voice again with a voice piece after it (fails on the old Voice.java: 4.4 s instead of 6.1 s).
- #1 on real data: a scratch studio on a clone of user-data (no accounts, no models) backed up Words & Origins and Sallu Bhai (6 videos; 29 voices/sounds, 52 pictures, 1 Catalog video, no sign-ins); an empty scratch studio imported it (82 Catalog entries added), no scene's voice was missing, the voice piece's file was there, and Compile built two videos there: the same length and loudness as the same videos built in the first studio (20.07 s / −11.5 dB; 27.17 s / −6.6 dB).
- #4 under a running studio: a rebuild while it served (40 requests, all 200; `build/classes` never missing, the new build beside it until the swap), then routes it hadn't used yet answered 200; a broken build exited 1 with the 130 classes left and the studio still answering.
- #5 with the mouse: the Amount slider clicked and dragged; the same element and its focus after a second each time, its card updated.
- #6 in the page: removed through the idea's Remove button (the new confirm text), "💡 Idea picture" in Recently deleted, restored from there into its idea with its caption; refused ("restore the idea first") while the idea itself was deleted, then fine after the idea came back.
- Not done: the live studio wasn't restarted (the supervisor arranges it); a held-still mouse drag isn't possible with the browser tools (the element staying the same is what the old code broke).


### Findings 7–27 (first half of "Yes, fix 7–45", relayed by the supervisor; not committed, live studio not restarted)

| # | Fixed how | Checked by (fails on the old code unless said) |
|---|---|---|
| 7 | Bin instead of deleting: own sites (`Api.java` site DELETE → bin kind `site`; `Bin` restores into the custom sites, refused if one with that id exists; page confirm says so; ↶ of a site edit keeps its "Works on"), voice studio voices (`voice-preset`, restored into `voice-studio-voices.json`), watermark's replaced picture (`Images.toBin`), film editor ↺ Start over (`forgetReel` bins the edit list), 3D remake (`Player3dAddOn.dropReplaced` bins the old .glb/poster only after the new record is saved; a refused variant name deletes the uploaded file only if no picture uses it, `modelInUse`). | `rv7` (site and voice: in the bin, restored as they were). Watermark, film editor and 3D paths: by reading only (no test reaches them without the add-ons' render paths). |
| 8 | `Extras.setThumb` bins the old thumbnail (kind `thumbnail`) and the thumbnail routes answer `thumb_was`; the page's ↶ restores that bin item (or removes the thumbnail when there was none). | `rv8` |
| 9 | `Cards` video card DELETE answers `{ok, bin}` and records which scenes used it; restore brings the same card back and puts `bg.video` back on those scenes; the page's ↶ restores that bin id. | `rv9` |
| 10 | `Library.usesOf` (templates, blocks, projects, videos, scenes, other pictures' and variants' moves, movements): audio, image and variant DELETE answer 400 listing the users; `Templates.usesOfBlock` also checks a cast's `block`; `Movements` delete checks variants' own moves. A scene's own `voice` isn't counted (deleting it still marks the voice missing, as before). | `rv10` (sound, picture and variant refused while used, fine after) |
| 11 | `Cutout` (model, upload, cancel, waiting) and `Scores` re-read the item under the lock before saving; 409 "deleted meanwhile" and nothing written. | `rv11` (a slow stand-in model; the picture deleted during cut-out and during scoring) |
| 12 | Reel POST checks `captions` and `posted` before any change; projects layout checks every id first. | `rv12` |
| 13 | `FilmEditor.BUSY` (taken with `add`, removed only by its taker) guards export/save per video and project; `scenes()` shows its progress only when none is shown and removes only its own; temp files have random names. | Not reproducible on demand (the race needs an open during an export's first milliseconds); checked by reading. |
| 14 | `feClose` waits for a save that's still sending, saves again, and asks ("couldn't be saved. Close anyway?") before closing; opening another editor waits for that. | page check (selftest.js) with a stand-in server call |
| 15 | `frame()` reads the video's `post-production.json` for `video-<id>` spaces. | `rv15` |
| 16 | The copied pieces remember their editor; opening another editor clears them. | page check (selftest.js) |
| 17 | Export: 0.12 only when `round` is missing (0 % is square); inspector and preview cap each fade at half the piece. | `rv17` (export pixels); inspector cap and preview opacity checked in the browser on a scratch studio |
| 18 | `Media.shownDims` (width/height after the rotation tag) used for placing and cropping in the film editor. `Media.dims` itself is unchanged, so the studio's own clip sizes are as before. | `rv18` (a side-stored portrait clip cropped as shown) |
| 19 | `renderReel` compares the scene pieces before and after following the video (a scene remade, or taken out since the editor opened): 409 "The video changed since the editor opened … close the editor and open it again". | `rv19` |
| 20 | ＋ Another voice piece never picks a Catalog voice that belongs to a scene (`clip`/`reel` on it); otherwise an empty draft. | checked in the browser on a scratch studio (draft opened, nothing saved, with scene 1's voice in the Catalog) |
| 21 | `Voice.followers` / `remakeFollowers`: when a scene's pick changes, following "same" scenes whose resolved voice changed (and was made by a model) get Needs remake. `said()` is unchanged, so no old voice shows as stale. | `rv21` (stand-in voice model) |
| 22 | `VoiceMore.pruneTimes` drops times of pieces not in `voice_more` (on the Voice tab's save and the scene POST); the mix only uses pieces the scene has; Compile's refusal names "voice k of scene n" with advice that works; the Voice tab shows ⚠ Its audio is gone. | `rv22` (server); page check for the ⚠ |
| 23 | Voice studio: a `starting` flag ignores presses during the 3-2-1, and any old stream is stopped before a new one. | page check with a stand-in microphone (one stream opened, and let go) |
| 24 | `Import.Run.view`: while checking, a copy of the video with the file's video-level body applied (`Scenes.applyVideo`, `Templates.applyLists`); scene checks use it, and `Cards.own*`/`videoCard` take the project explicitly (the stand-in project in a project import). | `rv24` |
| 25 | `ImportIssues.slug` keeps letters of every script; `sameSlug` never matches two empty slugs; the site near-match skips empty names. | `rv25` |
| 26 | Video and project imports stop at 40 video cards with a note (`videos.max`, `project.videos.max`). | `rv26` |
| 27 | `POST /templates {from}` copies cast, sfx, elements, bg_motion, needs_own and instructions_own unless the body sends them. | `rv27` |

Each new test group was run on the code before these fixes (snapshot taken before the first edit): all 16 failed at the check named, and pass on the new code. The four new page checks fail on the old page files (checked on a scratch studio by swapping them in).

Existing tests changed because #10 now refuses deleting what's in use: `media` deletes its video before its sound, and `variants` first checks the refusal names the video, then deletes the video and the variant. The new groups run last, so the older-data check (`migration`) still runs first (with them first, a connections check had already refreshed the old account's name). Full suite on a copy (with these fixes, plus the second half's 28–32 code in progress): **129 passed, 0 failed, 1 part skipped** (the 3D builder: no MakeHuman data in the copy).



### Findings 28–45 (second half of "Yes, fix 7–45", relayed by the supervisor; not committed, live studio not restarted)

| # | Fixed how | Checked by (fails on the code before unless said) |
|---|---|---|
| 28 | Upload refused (409 "Cancel the schedule first") while `schedule.mode` is `studio` (owner's pick); `Scheduling.postDue` does nothing for a post already posted or uploading. | `rv28` |
| 29 | `Publish.save`: the worker re-checks the video under the lock before each save; a deleted video's record goes into its copy in Recently deleted (`Bin.binned`), never a new folder where it was. Deleting isn't blocked (owner's pick). | `rv29` (deleted during a slow stand-in upload, restored: the upload's end is on it) |
| 30 | A failed "YouTube makes it public later" upload has its schedule removed and the error says the time was cleared. | `rv30` |
| 31 | Instagram stats: each post's basic fetch on its own; a missing post gets `stats.problem` ("not found on Instagram (deleted?)"), the dashboard shows it; a sign-in problem still stops them all. | `rv31` |
| 32 | Drawing-desk pack shapes through `Images.cleanSvg`, viewBox only four numbers (else a problem line); 3D spec checked (`specError`: numbers, #rrggbb, no markup; old keys kept; all 41 real specs pass) and the slider value escaped; Lottie/Openverse numbers through `U.number` (Commons too, the same pattern). | `rv32` |
| 33 | `scopeSvgStyles`: each SVG `<style>` scoped under a class on its own `<svg>`, `#id` and `url(#id)` follow the new ids. | page check (two drawings with the same `.cls-1`, a gradient named in style text) |
| 34 | `PS3D.keyAt` follows the drawn rules (rest keys, the leaving key's ease, all seven curves); x/y take amount and mirror; `p3IsWalk` uses it (a legs `swing` step isn't a walk). The owner's 3D movements that change: *Jalwa collar step*, *Radhe throws the cigarette*, *Sultan wrestling step* (snap/overshoot eases). | `tests/p3_plan.js` (run by `addons_3d`; fails on the old ps3d) |
| 35 | `expand()` totals the packed size and refuses over 20 MB with a clear message; LocalModels refuses a request over 20 MB (413); upload answers a `warning`, shown when a model is added. | in `local_models` (a 16 MB random .glb) |
| 36 | `dispose()` frees geometries, textures and the context (`forceContextLoss`), once; `p3Read` disposes its stage; model files fetched once (last 6 kept). | by reading only (headless Chrome here can't show the context limit) |
| 37 | A failed full-copy fetch isn't retried for 8 s; the video page says "couldn't be loaded (…)" with ⟳ Retry. | page check (one fetch, not one per redraw) |
| 38 | Undo/redo from another page passes the whole address to `go`. | page check |
| 39 | `pvCards`: cards without local edits follow the voices as they are now; `dirty()` after drawing. | page check |
| 40 | The automatic crop uses a quiet fetch and a normal `refresh()`. | page check (no error, no forced redraw) |
| 41 | The new-movement form is wired on the box just drawn. | browser check on a scratch studio (form drawn three times, ＋ A step adds one) |
| 42 | `wireModalFrame`: Enter in a text or number input presses `modalSaveButton()` (nothing without one); boxes that handle Enter themselves are untouched (owner's pick). | page check |
| 43 | Writing desk: Shift+Tab moves focus; film editor: pieces focusable (Enter/Space select, ⇧ adds), focused sliders keep arrows and buttons Space/Enter; searchable dropdown: combobox, `aria-activedescendant`, `aria-selected`; focus outlines in the ⚙ menu, rich notes, tag boxes; light badges 5:1 (`--ok-ink` …), intro button 5:1; intro clips have controls and don't autoplay under reduced motion. | page check (dropdown ARIA, badge contrast); film editor keys in the browser on a scratch studio; desk, outlines and intro by reading |
| 44 | Every request but GET/HEAD runs on its own growing pool (`Main`), so long waits never take the 16 reading threads or block Save/Cancel; answers unchanged (owner's pick: a separate unbounded executor). | `rv44` (18 scorings waiting behind a slow one; a small change answers at once) |
| 45 | agents/api.md: account test/connect routes, no `clip.versions`, `format` change, build queue, replaced clip to Recently deleted, test port and time, `scheduled` state, upload refusal; rules.md rule 6; README's "Deleting can't be undone" line. | by reading |

Each new test (rv28–rv32, rv44, the `local_models` addition, 7 page checks, the p3_plan checks) was run on the code before these fixes (the snapshot after 7–27): all fail at the check named, and pass now. Docs: README (scheduling, 3D, film editor keys, a "Small things that changed after the code review" section), agents/api.md (a "fixes 28–45" section), rules.md.

Full suite on a copy after 28–45: **135 passed, 0 failed, 1 part skipped** (the 3D builder: no MakeHuman data in the copy).
### Findings 46–51 (on "commit existing changes, fix 46–51 too", relayed by the supervisor)

| # | Fixed how | Checked by (fails on the code before unless said) |
|---|---|---|
| 46 | app.js: Compile's Details keep their open state through redraws (one `toggle` listener); the writing desk's save clears its timer and drops an older draft; Replace all uses a function (no `$` patterns); a stalled Compile's Cancel marks only its own video; Save defaults keeps the emotion edits until it succeeds; animation hover uses a turn token; the crop picker's outside-click listener removes itself; Remove examples' ↶ keeps tags; "Same as …" escaped once; a refused left-menu move goes back; Escape closes ⋮ and the project picker; a new idea's previews are released; an idea opens only from its full copy; the site icon says nothing on a failed upload; `openSite` opens with `noopener` (Export & open: the tab first, closed if the export fails); guide contents escaped; scene instructions check the answer; Edit project ↶ restores fields it never had (as empty); Save as template removes the new template if a later step fails; Visibility list `role="group"`. ps3d.js: `cigWhere` rounds the key's deg once, so 2.5–2.99 no longer freezes. | page checks: Details stay open, no stale desk draft, Replace all `$`, "Same as" escaped once, refused move goes back, Escape closes ⋮, `openSite` without an opener; `tests/p3_plan.js` (cigarette deg 2.6). The rest by reading only. |
| 47 | Instagram's final publish step on a dropped connection: "It may already be up: look at the account on Instagram before posting it again." Lottie licence and file hosts and the four add-on pages' site links come from each add-on's settings.txt (`lottieSite`, `lottieLicence`, `lottieFileHosts`, `openverseSite`, `commonsSite`, `commonsVideosSite`) through `outLink`. `Net.fetchFile`: https only (or the API's own server), redirects followed by hand (at most 5) and each address checked: loopback, site-local, link-local and fc00::/7 refused; Lottie's still capped while it downloads. HyperFrames pinned to 0.9.102 with a package-lock.json made offline on a copy (no tokens). | `rv47` (drop → "may already be up"; redirect to localhost http → 400 https; to https://127.0.0.1 → 400 "this Mac"; same-server redirect works; no outside addresses left in the four pages or Lottie.java; HyperFrames pinned) |
| 48 | Builds: cancelling the video being built cancels it even when a queued copy was removed. Project import: videos matched by their place in the document (`videoAt`); an untitled video is named by that place too ("Video 4" for the 4th entry, was "Video 3" when an earlier one was left out; the golden answer updated). Import pop-up: 2 MB of text for a video, 8 MB for a project, checked before reading. 3D: a preview glb is copied for the model that uses it; old previews dropped at start and after each new one; an add refused because its model or variant is gone deletes its unused glb (a fixable refusal, no name or a bad poster, keeps it so the same upload can be sent again, as before). | `rv48` (cancel while queued again; "Video 2" title after a left-out entry; preview copied; an add refused for a gone model or variant removes the glb, a fixable one keeps it). Pop-up size and the day-old previews by reading only. |
| 49 | `frame` must be `fr-<8 hex>.png` (else 404); export, save and project export answer a `warning` naming left-out pieces, and the editor shows it. **Not done:** each piece is still its own ffmpeg input (sharing inputs through `split` makes ffmpeg hold decoded frames, worse on 8 GB). | `rv49` |
| 50 | Skipped parts (no Chrome, node, numpy, MakeHuman, add-on missing) are counted and listed as skipped, and the total says so; page_checks needs every check in selftest.js. New tests: reprocess, thumbnail upload/delete, film-editor progress (`rv50`), every start.sh on a copy, tool-only mode for each add-on with a page (`rv50_start`). 3D launch steps mention Pillow; README lines on word-timed mouths and voice → timing → render corrected. | `rv50`, `rv50_start` pass on the old code (they test routes that already worked); the skip count and the page_checks count fail on it. |
| 51 | Removed (grep across static/ and every add-on: no users): `samplesDialog`, `styleSamplesDialog`, `topicDialog`, `styleHeaderDialog`, `KIND_PAGE`. `navItem`'s `meta` and `sideGroup`'s `count` kept (public, documented) with a note. buildsPoll's local `sceneSig` is now `sceneJobs`. Stray doc comments moved to their code (Store `okId`, U `cut`, Progress `cancel`, Config `SITE_KEYS`) or removed (Backup's, two in app.js). Names cut with `U.head` (never mid-emoji) in 16 places in Videos, Clips, Ideas, Import, ProjectImport. **Left as they are:** the :9926 "dead statement" (nothing dead found there; the stray comments near it fixed), the repeats (unifying "how many things" changes Layers for older templates), the image-by-URL lookups and Main's upload route list (a refactor with no change for the owner). | `rv51` (an idea named 79 × "x" + 🐆 is "x…" in Recently deleted) |

rv47 uses an Openverse picture of its own in the stand-in (in the full suite an earlier group had put the shared one in use). Each new test (rv47, rv48, rv49, rv51, the new page checks, the p3_plan cigarette check) was run on the code before these fixes (17406cb): all fail, and pass now. rv32 (only reordered) and rv50/rv50_start (new tests of routes that already worked) pass on both. Full suite on a copy after 46–51: **141 passed, 0 failed, 1 part skipped** (the 3D builder: no MakeHuman data in the copy). **Not checked by a test or in a browser:** the #46 items listed as "by reading only", including Edit project ↶ sending empty values for fields the project never had; the import pop-up's size check; old 3D previews dropped after a day.

**Checked further (2026-12-08, owner: "for all the last 50 or so fixes, whatever is not tested test that"):** every fix above first checked only by reading now has a test, a page check or a browser check on a scratch studio.
- New tests: `rv_more` (#7 a watermark's replaced picture, the film editor's ↺ Start over and a remade 3D model go to Recently deleted and come back; #13 a second export or a 💾 Save while one exports is refused, and opening the editor meanwhile leaves its progress), `rv_previews` (#48 a day-old 3D builder preview goes at start, a newer one stays), `rv_intro` (#43 the welcome page's clips have controls; with reduced motion they don't loop or load ahead).
- New page checks (selftest.js): animation hover after leaving early, the crop picker's listener, an idea opened only from its full copy, Save as template undone when a later step fails, Captions → Export & open tab order, a new idea's previews let go, the import pop-up's size limit (#46, #48); Shift+Tab out of the writing desk, focus outlines in menus, rich notes and tag boxes (#43); a 3D model read for its poster loses its WebGL context (#36, real WebGL through SwiftShader: page_checks now runs Chrome with `--enable-unsafe-swiftshader` and passes an uploaded test model).
- On the code before each fix: every new page check fails (orig 17406cb for #46/#48, the snapshot before 28–45 for #36/#43), `rv_intro` fails before #43, `rv_more` fails before #7. **`rv_previews` passes on the old code too**: start-up already dropped day-old previews; what #48 added (dropping after each new preview) needs the MakeHuman data, so it's still checked by reading only.
- In the browser on a scratch studio (no real data): Edit project ↶ on a project that never had most fields (the name came back; the server takes the empty values as `null`; `yt_thumb` and `accounts` keep the form's defaults); a refused Save defaults keeps the emotion table's edit, a real one saves it; Remove examples then ↶ brings them back with their tags; guide contents show a heading's `<img …>` as words; a scene's "Instructions for this scene" says "Couldn't load the instructions." for a refused or empty answer and shows them otherwise; the Visibility list is a labelled group of tick boxes; Cancel on a stalled Compile never marks another video's Compile cancelled (the page re-points its Compile box to the video on screen right after, so the old slip was hard to reach); a failed site-icon upload leaves the pop-up open with no "New icon" message.
- Found and fixed while checking: the Visibility button still said `aria-haspopup="listbox"`; now `dialog`, matching its list (screen readers only).
- Still by reading: #45 (docs), and #49's ffmpeg inputs (left as they are).
- Full suite on a copy after these: **144 passed, 0 failed, 1 part skipped** (the 3D builder: no MakeHuman data in the copy).

## Summary
The studio is still in good shape where it matters most: the server only answers this Mac, checks every request's origin, saves files safely, keeps sign-ins sealed and out of plain backups, and builds every ffmpeg command without a shell. Since the last full review (2026-12-02) it has grown a lot (film editor, voice pieces, 3D, Staging), and most new problems are in that new work. Six findings matter most: **backups silently leave out every voice, sound and Catalog video**, so a restored video can't be compiled; **a crafted SVG picture can run code inside the studio page** (proved in Chrome); **making a scene's voice again cuts off its extra voice pieces**; **rebuilding while the studio runs pulls its code out from under it**; typing a movement's note loses focus; and removing a picture from an idea deletes it for good. Nothing here is losing data right now in normal use the way the 2026-12-02 example-project reset was, but finding 1 means the backups made so far would not bring voices back.

| Severity | Count |
|---|---|
| Critical | 0 |
| High | 6 |
| Medium | 39 |
| Low | 6 (each a group of small items) |

**Baseline:** `javac --release 21 -Xlint:all -Werror` over the core and every add-on: clean. `node --check` on app.js and every add-on page: clean. `python3 tests/api_test.py` on a scratch copy (run by the 3D characters session just before commit 4d3bf47): **113 passed, 0 failed, 1 part skipped** (the 3D builder: no MakeHuman data in the copy).
**Reviewed:** all of the studio's own code at commit 4d3bf47, about 52,000 lines in 143 files: the Java server (54 files, 16,800 lines), `static/app.js` (12,100 lines, 1.2 MB), `style.css`, `index.html`, `intro.html`, `selftest.js`, every add-on (film editor, voice studio, drawing desk, 3D player, 3D characters, publishing with YouTube and Instagram, watermarks, agent autopilot, open APIs), the bundled local-model hosts, run.sh and the start.sh files, the tests, README and the agents' docs. Dimensions: correctness and data safety, security, frontend (accessibility, UX, performance), design and repetition, consistency between page and server and between preview and export, tests and docs. Twelve reviewers read it in parallel (four on app.js, three on the core Java, three on the add-ons, one on tests and docs, one on consistency across files); the most serious findings were then re-checked in the code by the supervising session.
**Not reviewed:** `user-data/` (third-party model code, about 490,000 lines, and the owner's data); `vendor/` (three.js, lottie); about half of `tests/api_test.py`'s assertions were spot-checked, not read; README and api.md claims were spot-checked. Nothing was tried with a screen reader. No real render was made.
**Checked by hand:** the SVG code-injection (finding 2) and the SVG style leak (finding 33) were run in headless Chrome on scratch copies of `rigSvg`, with an SVG that passes the server's cleaner unchanged. Everything else was proved by reading the code paths end to end (marked Confirmed) or is marked Likely with the reason.

**Other review tools on this Mac:** this review used the `code-review-for-projects` skill (the only one that reviews a whole codebase). The built-in `/code-review` and `/security-review` look only at uncommitted changes, and there were none after commit 4d3bf47.

## Findings

### High

### 1. Backups leave out every voice, sound, music, Catalog video and Catalog image entry (High, Confirmed)
**Where:** `src/main/java/pixelstudios/Backup.java:57-60` (ROOTS, REF_ROOTS), `:248-255` (`refs`); the refusal it leads to is `Builds.java:86-95`.
**Problem:** a scene's voice lives in `media/audio/files/…`; `Layout.oldRel` turns that into `audio/…`, and `audio` (also `videos`, `image-library`) is in neither list, so those files and their JSON entries are never exported or restored.
**What goes wrong:** back up a project with media → bring it back on another Mac or a fresh user-data → Compile says "the voice recording for scene 1, scene 2… is missing". Every voice must be made again; music, sound effects and background videos are gone. The owner's backup of 2026-11-28 has nothing under media/audio or media/videos. README promises each project "comes with its videos and their files". The backup test never checks a voice.
**Fix:** follow audio, video and image ids (clip voice, voice_more, sfx, project/video music, video cards) to their entries and files; add `audio`, `videos`, `image-library` to both lists; load them on restore (only if missing). Add a voice to the backup test.

### 2. A crafted SVG picture runs code inside the studio page (High, Confirmed in Chrome)
**Where:** `static/app.js:9647-9650`, `:9669` (`rigSvg` cleans elements only, then serialises), `:9831` (`stage.innerHTML`); `Images.java:131`, `:135` (`cleanSvg` strips only `<?xml…?>`; its handler rule needs a space before `on`).
**Problem:** an XML processing instruction (`<?x …?>`) or a CDATA block isn't an element, so neither cleaner touches it; when the cleaned SVG is put back into the page as HTML, it turns into a real `<img onerror=…>`.
**What goes wrong:** an SVG from Commons or Openverse, an upload, or one written by an agent containing `<?x a="><img src=x/onerror=…>"?>` is used in any scene: when the preview draws, the script runs with the studio's full API (posting, deleting, exporting sign-ins).
**Evidence:** headless Chrome on the exact `rigSvg`: the `<img>` reached the page and its script ran (`work/rigtest2.html`, `work/payload.txt` in the review scratch folder).
**Fix:** in `rigSvg` remove every processing-instruction, comment and CDATA node before serialising (or insert parsed nodes with `importNode`); in `cleanSvg` strip all `<?…?>` and `<![CDATA[…]]>` and use `[\s/]on[a-z]+\s*=` for handlers.

### 3. Making a scene's first voice again shrinks the scene and cuts off its extra voice pieces (High, Confirmed)
**Where:** `Voice.java:435-438` (make) and `:510-513` (upload, recording, voice studio) vs `VoiceMore.java:105-107`; `Library.java:697-699` drops pieces past the end.
**Problem:** with voice pieces, the automatic length is the whole chain (+0.65 s); remaking or replacing the first voice resets it to the first voice alone (+0.8 s).
**What goes wrong:** a scene with a 4 s voice and two 3 s pieces is about 10.8 s long. Fix a word; Compile remakes the voice; the scene becomes 4.8 s and both pieces silently vanish from the video.
**Fix:** in both places use `VoiceMore.chainEnd(clip) + 0.65` (it equals the old value when there are no pieces).

### 4. Rebuilding deletes the code folder the running studio is using (High, Confirmed)
**Where:** `run.sh:35-41` (`rm -rf build/classes` then compile into it), `user-additional-features/addon-start.sh:9` (`run.sh --build-only`), `tests/api_test.py:37`, `:7423` and its sub-servers; agents told to run the tests in the real folder: `agents/api.md:15`, `agents/main.md:61`.
**Problem:** any rebuild empties and refills `build/classes` in place, while the live studio on 8765 still loads classes from it as it needs them.
**What goes wrong:** after a Java change, starting an add-on's `start.sh` (the owner does this for the voice studio) or running the tests in the real folder wipes the classes; the live studio then fails with errors on the next route it hadn't used yet, until restarted. If the compile fails, the folder is left empty. The only guard today is a note in testing-and-running.md that agents don't read.
**Fix:** compile into a temporary folder and swap it in with one `mv`; have the tests build into their own temp folder (the add-on test groups already do); say "copy first" in api.md and main.md until then.

### 5. Typing a movement's Note, or holding a Speed/Amount slider, loses focus after a third of a second (High, Confirmed)
**Where:** `static/app.js:3815-3822` (input handler → `draw()` after 350 ms), `:3731-3738` (`draw()` calls `drawSel()`, which rebuilds the fields).
**What goes wrong:** ✎ Edit → Movements, pick one, type a note and pause mid-word: the field is replaced, focus is lost, the next keys go nowhere. A slider drag ends after 0.35 s still; keyboard users can move a slider one step at a time.
**Fix:** on these inputs redraw only the cards (`.mv-left`), or skip the redraw while focus is inside `.mv-sel`.

### 6. Removing a picture from an idea deletes the file for good (High, Confirmed)
**Where:** `static/app.js:2213-2216`; `Ideas.java:167-169` → `Images.delete` → `U.deleteQuietly`.
**Problem:** deleting a whole idea sends its pictures to Recently deleted; removing one picture deletes it permanently, against "never delete for good" and api.md's "every delete moves the thing here". It isn't one of the exceptions decided on 2026-12-02.
**Fix:** use `Images.toBin` / `Bin.put` there, and say "It moves to Recently deleted" in the confirm.

### Medium: deleting, undo and data safety

### 7. Other places that still delete for good (Medium, Confirmed)
- **Your own website or open API** (Connections → Remove): `static/app.js:3925-3928`, `Api.java:433-440`. No bin, no undo. (Also: undoing an *edit* of a site drops its "Works on" setting, `app.js:3913`.)
- **A watermark's replaced picture:** `watermarks/server/WatermarksAddOn.java:113`, `:180` (`Images.delete`).
- **Film editor ↺ Start over:** `film editor/server/FilmEditor.java:496-505` deletes the edit list; the page ignores the `was` it returns.
- **One of "your voices" in the voice studio:** `voice studio/server/VoiceStudio.java:300-303`.
- **Remaking a 3D model** (Save changes in the builder, or a variant over an old one): `3d player/server/Player3dAddOn.java:151-155` deletes the old .glb and poster before the new record is saved; `:112` deletes the request's `file` when a variant name is refused, which an API call can point at another picture's model.
- **A video's thumbnail** when replaced (`Extras.java:29`), which can be the owner's upload; see 8.
**Fix:** route each through `Bin.put` / `Images.toBin` (a "site" and a "voice-preset" kind with restore cases); at `Player3dAddOn:112` delete only a file uploaded in that request.

### 8. Undoing a thumbnail change removes the thumbnail instead of bringing the old one back (Medium, Confirmed)
**Where:** `static/app.js:5029-5036` (the undo is always `DELETE …/thumbnail`); `Extras.java:27-29` (the old file is already deleted).
**What goes wrong:** a video has your uploaded thumbnail; you click "Use this frame" by mistake and press ↶: the video has no thumbnail and the upload is gone, while the note says "Undid".
**Fix:** keep the previous thumbnail in the bin and undo back to it (or record no undo step when one existed).

### 9. Undoing "remove video card" brings back a different card, and redo then fails (Medium, Confirmed)
**Where:** `static/app.js:6613`; `Cards.java:126-166`.
**What goes wrong:** remove "Clouds" (used by 3 scenes) and press ↶: a new "Clouds" with a new id comes back, none of the 3 scenes use it, the original is still in Recently deleted (restoring it makes two), and ↷ answers "Couldn't redo".
**Fix:** make the undo restore the bin entry the delete made.

### 10. Deleting a Catalog picture, sound, variant or Characters block checks nothing, then the templates and scenes using it can't be saved (Medium, Confirmed)
**Where:** no use check in `Library.java:456-458` (audio), `:565-571` (image), `Variants.java:203-212`; `Templates.java:755-764` misses a cast member's `block`; `Movements.java:338-339` misses variants' own moves. Refusals later: `Templates.java:861`, `:821`, `:263`, `:721`, `Variants.java:371-373`, `Library.java:587`, `:600`.
**What goes wrong:** delete a sound used in a template's SFX: every later save of that template (even renaming it) fails with "no sound '…' in Catalog → Audios". Delete a variant a scene switches to: that scene's Images and Layers saves fail.
**Fix:** refuse the delete while something uses it and list where (as blocks, templates and movements already do), or clean the references on delete.

### 11. Background removal and scoring write back a picture deleted meanwhile (Medium, Confirmed)
**Where:** `Cutout.java:38`, `:64-68`, `:96-104` → `Variants.java:148-151`; `Scores.java:40`, `:54`, `:80-86`. Same kind as 2026-12-02 #13; these two paths weren't covered.
**What goes wrong:** start Remove background (up to 3 min) and delete the picture: its file is written back, it returns at the next start, and restoring the binned copy is refused.
**Fix:** re-fetch the item under the lock before saving; if gone, answer 409.

### 12. A refused video edit still changes the video in memory, and the next save writes it (Medium, Confirmed)
**Where:** `Api.java:896-913` (reel POST applies changes before the `captions` and `posted` checks); `Api.java:546-553` (left-menu layout saves items one by one before an unknown id is refused).
**What goes wrong:** `POST /reels/<id> {voice_volume:150, captions:"auto"}` answers 400, yet the volume changed, the video is marked out of date, and the change is saved with the next edit.
**Fix:** run every check before the first change; for the layout, check all ids first.

### Medium: film editor

### 13. Opening the film editor during an export removes the busy guard, so two exports can corrupt the Final video (Medium, Confirmed)
**Where:** `film editor/server/FilmEditor.java:129`, `:148` (`scenes()` always removes `PROGRESS["reel:<id>"]`), called on open (`:397`) and Freeze frame (`:1143`); the export's guard is `:912`, `:942`.
**What goes wrong:** start ⬇ Export, close and reopen the editor: the progress disappears; Export again runs a second ffmpeg into the same `post-production.making.mp4`; the first renames it while the second writes, and the result is broken.
**Fix:** a separate per-video busy set taken with `putIfAbsent`; only remove the key you put; random temp names.

### 14. Closing the film editor during a save, or after a failed save, loses the last edits (Medium, Confirmed)
**Where:** `film editor/page/film-editor.js:103-109`, `:137-144`.
**What goes wrong:** change something while the autosave is still sending, then ✕: the second change is never sent. A refused save shows the error and the editor closes anyway.
**Fix:** in `feClose` wait for the running save, save again, and ask before closing if still unsaved.

### 15. ❄ Freeze frame never works on a file brought into a studio video (Medium, Confirmed)
**Where:** `FilmEditor.java:1140-1146` (an empty doc for studio videos), `:624-625`.
**What goes wrong:** Post production → 📁 Bring in a phone clip → Freeze frame: always "That piece's file isn't there."
**Fix:** read the video's `post-production.json` for `video-<id>` spaces.

### 16. Pasting a piece copied in another editor breaks every later save (Medium, Confirmed)
**Where:** `film-editor.js:93` (the copy survives closing), `:655-661`; `FilmEditor.java:562-563`.
**What goes wrong:** copy a brought-in clip in project A, paste in project B: every autosave fails with an error pop-up until that piece is found and deleted.
**Fix:** clear the copy when another editor opens, or refuse pieces from another space.

### 17. Preview and export disagree: Rounded at 0 %, fades (Medium, Confirmed)
**Where:** `FilmEditor.java:794` (`round > 0 ? round : 0.12`) vs `film-editor.js:1053` (`x.round ?? 0.12`); fades: export caps each at half the piece (`FilmEditor.java:678`, `:849`), the timeline drawing too (`film-editor.js:277`), the inspector allows the whole length (`:529`) and the preview doesn't cap (`:996`).
**What goes wrong:** Corners at 0 % look square in the preview and are 12 % rounded in the mp4. A 2 s piece with Fade in 2 s reaches full picture at 1 s in the export but is still fading at the end of the preview.
**Fix:** use 0.12 only when `round` is missing; cap fades at half the piece in the inspector and the preview.

### 18. Rotated phone videos are placed, cropped or shaped wrongly in the export (Medium, Likely)
**Where:** `FilmEditor.java:682`, `:758-763`; `Media.java:217-221` (ffprobe's width/height are before rotation; ffmpeg rotates the frames).
**Why likely:** an iPhone portrait clip is stored 1920×1080 with a rotation tag; the crop is built for the wrong size. Not run.
**Fix:** read the rotation in `Media.dims` and swap width and height for ±90°.

### 19. A scene changed while the editor is open: the export silently differs from the preview (Medium, Likely)
**Where:** `FilmEditor.java:140-141`, `:925` (`follow` notes thrown away).
**What goes wrong:** regenerate scene 3 in another tab, then Export: a different scene 3 with changed trims, no message; the open editor's next autosave writes the old lengths back.
**Fix:** return the notes, or refuse with "the video changed: reopen the editor".

### Medium: voices

### 20. "＋ Another voice piece" grabs another scene's narration and saves it at once (Medium, Confirmed)
**Where:** `static/app.js:7626-7630`; scene voices are Catalog audios of kind "voice" (`Voice.java:420-422`).
**What goes wrong:** in scene 3's Voice tab, ＋ Another voice piece adds scene 1's narration (or another video's) as piece 2 and saves; Compile mixes it in. README says it uses "an unused voiceover of yours, else an empty piece".
**Fix:** skip audios that belong to a scene or are used anywhere; or always start an empty draft row.

### 21. Scenes set to "same voice as the scene before" never get Needs remake when that voice changes (Medium, Confirmed)
**Where:** `Clips.java:192`, `:203`; `Voice.java:792-795` (`said` stores the literal pick `"same"`).
**What goes wrong:** scenes 2–4 follow scene 1; switch scene 1's voice and Compile: only scene 1 is remade, 2–4 keep the old narrator, no warning.
**Fix:** put the resolved voice id into `said()`, and re-check following "same" scenes when a pick changes.

### 22. Voice pieces: removed pieces still play in API builds, and a missing piece blocks the build with advice that doesn't help (Medium, Confirmed)
**Where:** `VoiceMore.java:104` and `Library.java:694-701` (old `voice_times` kept and mixed while any piece remains); `Builds.java:88-94` and `Model.java:133` (a missing piece is reported as "make its voice again").
**What goes wrong:** an agent swaps piece A for B and sends a bare build: A plays, B is silent. A binned piece makes every Compile end "Not built … scene 3 … Make its voice again", which changes nothing.
**Fix:** drop times whose audio left `voice_more`, ignore them in the mix; name the missing piece in the message and show it in the Voice tab.

### 23. Voice studio: pressing record again during the 3-2-1 leaves the microphone on (Medium, Likely)
**Where:** `voice studio/page/voice-studio.js:194-215`, `:246-250` (the "recording" flag is only set after the count-in; a second press opens a second microphone stream).
**What goes wrong:** press R twice: the take is mixed or broken, and the Mac's microphone light stays on after closing, until the page is reloaded.
**Fix:** a "starting" flag that ignores presses; stop any old stream before replacing it.

### Medium: import and templates

### 24. The import check reads the video as it is, but the import applies the file's own template, elements and videos first (Medium, Confirmed)
**Where:** `Import.java:413`, `:963`, `:1087`, `:1133-1138`, `:328-329`; `Cards.java:45-62` (use `Model.project(reel)`, so in a project check the stand-in project is not seen).
**What goes wrong:** a file with its own `elements` shows "isn't one of this video's ready elements → Add it" for every scene; choosing "Leave it out" is then ignored. With `setup.template`, the check calls settings "left out" that the import keeps.
**Fix:** check the scenes against a copy of the video with the file's video-level fields merged in; give `Cards.own*` the project explicitly.

### 25. Imports: names in Hindi (any non-Latin script) all match each other (Medium, Confirmed)
**Where:** `ImportIssues.java:65` (`slug` keeps only a-z0-9), `:76`; `Import.java:1261-1264`, `:1290-1291`; `ProjectImport.java:284`.
**What goes wrong:** today Catalog → Images has exactly one name with no Latin letters (`星宿（仏像図彙）`). Any imported scene naming a Hindi picture that isn't in the Catalog (e.g. "महल") silently gets that chart. Same for sounds once one has a Hindi name, and for templates.
**Fix:** compare slugs only when both are non-empty; better, keep letters of every script in the slug.

### 26. Imports don't cap the number of video cards, so the whole settings save (or the whole project) fails after a clean check (Medium, Confirmed)
**Where:** `Import.java:496-515`, `ProjectImport.java:373-383`; refused at `Videos.java:182`.
**What goes wrong:** a file with 41 video cards checks clean; on import the title, script, voices, elements and audio are all lost behind "Couldn't be saved: at most 40 videos"; a project with 41 makes nothing.
**Fix:** stop at 40 with a note, as for sounds.

### 27. Copying a template through the API (`POST /templates {from}`) drops its cast, SFX, elements, motion and instructions (Medium, Confirmed)
**Where:** `Templates.java:1110-1176`; agents are told to copy this way (`agents/templates.md:173`).
**What goes wrong:** an agent copies "Salt March · Marchers": the copy has no cast, no sounds, no background elements. The page's ⧉ Duplicate is fine.
**Fix:** copy every field the body leaves out from the source.

### Medium: publishing

### 28. Uploading a video that also has a studio schedule ends as "failed" and invites a second post (Medium, Confirmed)
**Where:** `publishing/server/Publish.java:61-63`, `Scheduling.java:60-64`, `Posts.java:85-90`; docs `agents/api.md:154`, `agents/rules.md:38`.
**What goes wrong:** scheduled for 18:00, uploaded by hand (or an agent) earlier: at 18:00 the schedule fires, is refused ("Already on X"), and overwrites the post's record with "error"; the dashboard shows Try again, which posts it twice.
**Fix:** refuse an upload while a studio schedule exists (or remove it), and never overwrite a posted/uploading record.

### 29. Deleting a video while it uploads leaves a ghost folder, blocks its restore and forgets the post (Medium, Confirmed)
**Where:** `Publish.java:80-121` (saves to the video found before the upload), `Api.java:927-934`, `Store.java:323`.
**What goes wrong:** delete during "uploading 40 %": each progress save recreates the folder outside the bin; restore is refused; once restored it looks unposted and can be posted again.
**Fix:** re-check the video under the lock before each save, or refuse to delete during an upload.

### 30. Retrying a failed "YouTube makes it public later" upload reuses the old time (Medium, Confirmed in code; YouTube's refusal Likely)
**Where:** `Publish.java:88-89`, `Scheduling.java:42-45`, `publishing/page/publishing.js:215-223`.
**What goes wrong:** retry next day: uploads private with a past publish time, which YouTube refuses; the page offers no Cancel for this mode.
**Fix:** clear that schedule when the upload fails, or ask on retry.

### 31. One deleted Instagram post stops stats for every post on that account (Medium, Confirmed in code)
**Where:** `instagram/server/Instagram.java:136-139` (only insights are caught).
**What goes wrong:** delete one reel on Instagram: every Refresh stats fails with "code 100 … does not exist" until "Deleted there?" is pressed on the right video. YouTube handles this.
**Fix:** catch per post, record the problem on that post, go on.

### Medium: security (more unchecked text into the page)

### 32. Three more places put unchecked text into the page (Medium, Confirmed)
- **Drawing desk packs:** `drawing desk/server/DrawingDeskAddOn.java:53-55` only checks the text looks like an SVG; `page/drawing-desk.js:183`, `:254`, `:579` put shapes and the `viewBox` into the page as-is. README invites sharing packs ("send its .json file"); a shared pack with an `onerror` runs script as soon as the desk opens.
- **3D builder:** `3d characters/page/3d-characters.js:35` (`value="${val(k, d)}"` not escaped); `Characters3dAddOn.java:109-122` stores any spec. A crafted spec runs script on the next ✎ Edit.
- **Open APIs:** numbers from Lottie and Openverse (`downloads`, `likes`, `width`) are passed through raw (`Lottie.java:77`, `OpenversePictures.java:30`) and put into the page unescaped (Low on its own: needs a compromised API).
**Fix:** run pack shapes through `Images.cleanSvg` and allow only numeric viewBoxes; `esc()` the slider value and accept only numbers/colours in specs; coerce API numbers with `U.num`.

### Medium: drawing and 3D

### 33. An SVG's own `<style>` leaks to the whole page: two characters swap colours, gradients vanish (Medium, Confirmed in Chrome)
**Where:** `static/app.js:9651-9657` (ids and `url(#…)` are rewritten in attributes only, not in `<style>` text).
**What goes wrong:** two Illustrator-exported characters both use `.cls-1`: one is drawn in the other's colours, in the preview and the built video; a gradient referenced from the style text paints nothing.
**Fix:** scope each `<style>`'s selectors and rewrite its `url(#…)` ids the same way.

### 34. A movement's keys play differently on a 3D character than on a drawn one (Medium, Confirmed)
**Where:** `3d player/page/ps3d.js:133-143`, `:515` vs `static/app.js:9718-9729`; rule in `Movements.java:82-86`.
**Problem:** 3D takes the ease from the key it goes *to* (drawn: from the key it leaves), knows only linear vs smooth (snap, back, in, out all play smooth), holds the first/last key instead of returning to rest, and ignores amount and mirror.
**What goes wrong:** "Strike" (snap) or "Anticipate" (back) on a 3D character loses its snap and overshoot. ps3d.js promises steps move a 3D character "the way they move a drawn one". (Also `3d-player.js:67-78` `p3IsWalk` has a third, drifted copy that treats a legs `swing` step as walking.)
**Fix:** make `keyAt` match the drawn rules (rest keys, `a.ease`, all seven eases, amount and mirror) and use it in `p3IsWalk`.

### 35. A scene with a large 3D model can't be rendered, and the error doesn't say why (Medium, Confirmed by the limits)
**Where:** `Player3dAddOn.java:31` (accepts 60 MB), `:162-191` (inlines every model, base64); `hyperframes-render/serve.js:69` (drops requests over 20 MB).
**What goes wrong:** a 25 MB .glb previews fine, but Make/Compile fails with "Connection reset".
**Fix:** total the size in `expand()` and refuse with a clear message; warn at import.

### 36. Every 3D preview opens a new graphics context that is never released (Medium, Likely)
**Where:** `ps3d.js:232`, `:563` (`dispose()` doesn't release the context); redrawn on each change from `app.js:5736`, `:9832`.
**Why likely:** after about 16 contexts Chrome reports "Too many active WebGL contexts"; dragging in the layer editor makes one per redraw; memory climbs on the 8 GB Mac. Not reproduced.
**Fix:** `renderer.forceContextLoss()` and dispose geometries and textures; cache the fetched model.

### Medium: page behaviour

### 37. If a video's full copy can't be fetched, the page fetches and redraws in an endless loop (Medium, Confirmed)
**Where:** `static/app.js:205-226` (`loadFull` clears its guard and redraws, which fetches again).
**What goes wrong:** the studio stops (or the Mac slept, or the video returns an error) while a video is open: the page fires failed requests and full redraws non-stop, burning CPU.
**Fix:** remember failures for a few seconds; show "Couldn't load it" with Retry.

### 38. Undoing a Connections change from another page never undoes; it only navigates (Medium, Confirmed)
**Where:** `static/app.js:258-261` keeps two parts of a three-part address (`/connections/video/generation`).
**What goes wrong:** change a site's limit, go Home, ⌘Z: opens Connections; ⌘Z again and again only navigates, and everything earlier in the undo list is unreachable.
**Fix:** pass the whole rest of the address to `go`.

### 39. Voice cards keep a copy from the first time they were drawn, and Save can write it back over newer voices (Medium, Confirmed)
**Where:** `static/app.js:1903-1984` (`PV_EDIT`, never compared with the project's voices; Save drawn disabled and `dirty()` not called).
**What goes wrong:** an agent adds voices to the project: the page keeps the old cards; saving any small change there writes the old list back and removes the agent's voices. After a redraw, an unsaved rename can't be saved.
**Fix:** drop the copy when the project's voices change and there are no local edits; call `dirty()` after drawing.

### 40. The automatic background crop redraws the page while you type (Medium, Likely)
**Where:** `static/app.js:2877` (uses `call`, which forces a redraw), `:83`, `:191`.
**What goes wrong:** a new see-through PNG arrives while you type in a field: the page redraws under you (cursor jumps, unsaved text in some fields is lost); a refused crop shows a red error for something you didn't do.
**Fix:** use a quiet request and a normal (not forced) refresh.

### 41. "＋ New movement" adds its listeners again on every redraw, so "＋ A step" adds two or three steps (Medium, Confirmed)
**Where:** `static/app.js:3757` (`wireMovementForm` on the same element each redraw), `:3682`.
**Fix:** wire the form on a fresh child element, or once.

### 42. Enter in a pop-up's text or number box presses Cancel (Medium, Likely)
**Where:** `static/app.js:11265` (Save as a template), `:10189` (blocks), `:11162` (scene template pop-up), `:11678` (Edit project), `:11794` (Storage): Cancel is the form's first submit button; line 8022 already works around this for one pane.
**What goes wrong:** in "Save as a template", accept the suggested name and press Enter: the pop-up closes, no template made, no message.
**Fix:** in `modal()`, make Enter in a text input press Save (or do nothing).

### Medium: accessibility

### 43. Keyboard and screen-reader barriers (Medium, Confirmed)
- **Writing desk traps the keyboard:** Tab and Shift+Tab both insert spaces (`static/app.js:6982`); only Esc (closes everything) gets out.
- **Film editor:** arrows and Space are taken from focused sliders and buttons; timeline pieces can't get focus, so a piece can't be selected without a mouse (`film-editor.js:1141`, `:1155-1180`, `:282`).
- **Searchable dropdown** (every select with more than 10 choices): the highlighted choice isn't announced (`static/app.js:3224-3266`: no `aria-activedescendant`, ids or `aria-selected`).
- **Focus invisible** in the ⚙ menu, rich-text notes and tag boxes (`style.css:85`, `:189`, `:1002`).
- **Contrast:** light-theme status badges 3.75–3.97:1 (`style.css:112-114`), intro "Start creating" button 2.67:1 (`intro.html:20`).
- **Intro page videos** start by themselves, loop, have no controls and ignore reduced motion (`intro.html:217-226`).
**Fix:** let Shift+Tab move focus in the desk; treat sliders and buttons as typing for arrows/Space and make pieces focusable; add the listbox ARIA; restore visible focus outlines; darken the badge and button colours; don't autoplay under reduced motion and add controls.

### Medium: server capacity

### 44. Long waits can use up all 16 request threads and freeze the studio (Medium, Likely)
**Where:** `Main.java:104` (16 threads); waits up to an hour at `Api.java:71` (`build?wait=1`), `LocalModels.java:541`, `:414-415`, `:222-231`.
**Why likely:** 16 queued ▶ renders or voice requests each hold a thread; then outline, Save and Cancel can't get one until renders finish. Not run.
**Fix:** answer long jobs at once with a queue position and let the page poll (as Compile does), or run those routes on a separate pool.

### Medium: docs

### 45. Agents' docs name routes that are gone and describe old behaviour; README contradicts itself on deleting (Medium, Confirmed)
- `agents/api.md:134`, `:139`: `POST /instagram/test`, `/youtube/test`, `/instagram/connect`, `/youtube/connect` don't exist any more (now `/accounts/<platform>/<id>/test` and `POST /accounts/…`).
- `api.md:91`, `:143`: clips "cropped into each format" (`clip.versions`) — removed; cropping is done at build. `:115` says build is "Synchronous" — it's queued. `:19` says a replaced clip video is deleted — it goes to Recently deleted. `:13` suggests port 8799, the test suite's own port. `:15` says the tests take about a minute (several minutes now).
- `README.md:90` "Deleting can't be undone…" vs `README.md:192` (Recently deleted).
**Fix:** correct those lines.

### Low (grouped)

### 46. Small page bugs (Low, Confirmed)
- Compile's Details list snaps shut at every step (`app.js:6047`, `:6072`, `:6270-6275`).
- Writing desk can save a stale draft after ⌘S (`:6968`, `:7001`).
- "Replace all" treats `$` in the replacement specially; "Replace" doesn't (`:7041`).
- Cancel on another video's stalled Compile shows "Cancelled" on the wrong video (`:7247`).
- A failed "Save defaults" drops the emotion-table changes (`:4670-4680`).
- An animation card stops animating on hover if left before it loaded (`:3864-3871`).
- Crop size picker adds a document listener on every render (`:4181`).
- Undo of "Remove examples" loses their tags (`:5122-5123`).
- Double escaping in "Same as …" options (`:4894-4909`).
- A refused left-menu move stays shown (`:741-750`).
- An idea opened from its short list copy can save cut notes over the full ones (`:2157`, `:2229-2232`).
- Site icon says "New icon" even when the upload failed (`:2371-2374`).
- ⋮ menu and project picker don't close with Escape (`:1082-1089`, `:2050-2066`).
- Unreleased picture previews in a new idea (`:2131-2147`).
- "Export & open the site" opens the site after a round trip, so it can be blocked (`:4986-4994`; also `:7757`); `openSite` lacks `noopener`.
- Guide contents put a heading's text back as HTML (`:11470`); scene instructions show "undefined" on an error (`:11225`); Edit project undo misses fields the project never had (`:11690`); Save as a template leaves the new template when the next step fails (`:11274-11281`); Visibility list uses `role="listbox"` around checkboxes (`:10945`).
- 3D: a cigarette key deg of 2.5–2.99 freezes the 3D player (`ps3d.js:298`, `:313`).

### 47. Smaller publishing and download items (Low, Confirmed unless noted)
- A network error at Instagram's final publish step says nothing about "it may already be up" (Likely; `Instagram.java:124`).
- Outside addresses in code, against the settings.txt rule: Lottie licence page and host (`Lottie.java:35`, `:62`), site links in `openverse-pictures.js:8`, `lottiefiles-animations.js:8`, `commons-pictures.js:8`, `commons-videos.js:6`.
- Open-API downloads accept plain http and follow redirects anywhere; Lottie reads the whole file before checking its size (`OpenverseSounds.java:94` and 3 more, `Openverse.java:21`, `Commons.java:32`, `Lottie.java:151-153`).
- The HyperFrames host's package isn't pinned and has no lock file (`hyperframes-render/package.json:13`).

### 48. Smaller server, import and 3D items (Low, Confirmed)
- Cancel on a video that is building and also queued again only removes the queued one; the build goes on while the page says Cancelled (`Builds.java:113-117`, `:188-194`).
- Project import: a non-object entry in `videos` shifts every later video's choices (`ProjectImport.java:141-150` vs `:222-233`).
- The import pop-up accepts 8 MB for a video file; the server refuses over 2 MB (`app.js:6351` vs `Import.java:35`).
- 3D builder previews pile up until a restart a day later, and a model may point at one that is then removed (`Characters3dAddOn.java:51-65`, `Player3dAddOn.java:89-90`); a failed add leaves the uploaded .glb behind (`Player3dAddOn.java:105`, `:116`).

### 49. Smaller film editor items (Low, Confirmed unless noted)
- Export silently leaves out pieces whose file is gone (`FilmEditor.java:633-647`).
- `POST film-editor/frame` takes an unchecked `{frame}` path (`:623`, `:1138-1153`): an API caller could make a still of any file on the Mac.
- Every piece is its own ffmpeg input, all open for the whole export: heavy with many pieces on 8 GB (Likely; `:676-677`, `:713`).

### 50. Tests and instructions (Low, Confirmed)
- Skipped checks (no Chrome, numpy or node) print PASS and aren't listed as skipped; the page check needs only 7 of its 16 results (`tests/api_test.py:5719-5733`, `:6600-6625`, `:7452`).
- No tests for: clip reprocess, thumbnail upload/delete, the film editor's progress route, the start.sh files, tool-only mode for any add-on but the voice studio.
- 3D characters' short launch steps leave out Pillow (`3d characters/user-standalone-launch-instructions.md:25`).
- README still says word-timed mouths and voice → timing → render "come later" (`README.md:654`, `:977`); they exist.

### 51. Maintainability (Low, Confirmed)
- Dead code: `samplesDialog`, `styleSamplesDialog`, `topicDialog`, `styleHeaderDialog`, `KIND_PAGE`, unused `navItem`/`sideGroup` parameters (`app.js:1756-1757`, `:2487`, `:674-705`); a dead statement (`:9926`).
- Repeats: the site-usage update ×3 (`:2313`, `:2359`, `:2365`); "how many things" worked out 6 times two ways (`:10272`, `:10381`, `:10402`, `:10423`, `:10894`, `:9193`), which already gives older templates 3 sample things in Layers; the image-by-URL lookup ×7 with 3 rules.
- A local `sceneSig` shadows the global one (`app.js:6297` vs `:6768`).
- Stray doc comments over the wrong code (`Store.java:97-101`, `U.java:87-88`, `Backup.java:516`, `Progress.java:167`, `Config.java:105-107`).
- Upload routes listed by hand in `Main.java:171-186`, apart from their handlers.
- Names still cut mid-emoji in 9 places (`Videos.java:129`, `Clips.java:135`, `Ideas.java:48`, `:142`, `Import.java:718`, `:996`, `:1219`, `ProjectImport.java:117`): a "?" at the end of a name, nothing breaks.

## Done well
- **The server's front door:** 127.0.0.1 only, Host checked first, Origin must match exactly (2026-12-02 #10 holds), JSON only as `application/json`, every served path kept inside its folder, SVGs served with a strict policy.
- **Secrets:** sign-ins written private and never versioned, tokens redacted from every error, backups hold them only sealed (AES-256-GCM, 210k rounds) and only by choice; YouTube sign-in uses PKCE and a one-time state.
- **No shell anywhere:** every ffmpeg, ffprobe, Python and model-host command is an argument list; user text reaches ffmpeg only through `textfile=` with expansion off.
- **Saves:** atomic with fsync, versions kept, deleted things not brought back by pending saves; builds plan under the lock, render outside it and check again after.
- **Fixes from 2026-12-02 hold:** template save all-or-nothing, movement and block deletes check uses, the 20a–h import fixes, card titles can't plant rules, local model hosts refuse other websites (all five, the Node one too).
- **Film editor:** shapes, crop, opacity, mute and hidden tracks match point for point between preview and export (apart from 17); overlaps are untangled on the server as well; save versions go to the bin and restore in order.
- **Escaping** is consistent across nearly all of app.js; links go through `safeHref`; number fields are clamped to the server's exact ranges.
- **Tests** use a temporary data folder, stand-ins for every outside service and their own ports; the 2026-12-02 fixed wait is gone.

## Checked and dropped
About 15 candidates were dropped after checking, among them: the server's SVG cleaner letting `<image/onerror>` through (the page re-parses as XML and strips it; the real hole is the processing instruction in 2), restore holding the lock (decided on purpose), `{folder}` unquoted in start commands (no bundled command uses it), card id clashes in ⇪ Add to project (no real path), Builds pop-up listeners stacking (each pop-up gets a fresh frame), background colours in inline styles (checked as `#rrggbb` on the server), and the 3D age rule (25 everywhere; consistent).
