# Code review: Pixel Studios (2026-12-02)

## Summary

The studio is in good shape for a single-person, local tool. It builds cleanly with warnings treated as errors, every one of its 85 test groups passes, and many things are done carefully: the server only listens on this Mac, files are saved safely, deletions mostly go to Recently deleted, and text is escaped almost everywhere. But the review found one problem that is **losing your data right now**: every time the studio starts, it resets the three example projects (Anime shorts, Cinematic nature, Funny animals) to their original settings, wiping your changes to them. There are also a handful of serious risks: a way for crafted data (from an agent or an imported video file) to run code inside the studio page, a voice that can end up speaking old words without warning, undo jamming, Compile getting stuck after an error, and slow jobs freezing the whole studio. None of these are hard to fix. With findings 1–8 fixed it is fit for everyday use as it is used today.

| Severity | Count |
|---|---|
| Critical | 1 |
| High | 7 |
| Medium | 22 |
| Low | 8 |

**Baseline:** `javac --release 21 -Xlint:all -Werror` (as `run.sh` builds): clean. `python3 tests/api_test.py`: **85 of 85 groups pass** (about 3½ minutes).
**Reviewed:** all of the studio's own code: the Java server (16,300 lines, 60 files), the page `static/app.js` (13,100 lines), `style.css`, `index.html`, the bundled local-model host scripts (`defaults/local-model-hosts/`), the tests, README, the agents' docs and the two import formats. Dimensions: correctness and data safety, security and privacy, frontend (accessibility, UX, performance), design and repetition, consistency between server and page, tests and docs. Eight reviewers read it in parallel; every finding was then re-checked against the code.
**Not reviewed:** `user-data/models/` (third-party speech model code, about 500,000 lines, not yours); the page's lines 3500–3770 and 8800–10040 were only skimmed. Nothing was tested with a screen reader or in Safari.
**Checked by hand (on a scratch copy of your data, port 8790, never the real studio):** finding 1 (edited an example project, restarted: the edit was gone); 2 (a crafted colour broke out of the page's markup and created a real element); 4 (a refused template save renamed the template anyway); 10 (a request from another local port was accepted, one from an outside website refused); 12 (a site id `../../proof-site` wrote a file outside its folder); 16 (an emoji cut at 60 characters makes Java refuse the file path); 20e (a valid thing size gives a false warning); 23 (a guide title with a line break planted a fake rule in the agents' instructions file). Proof files were removed afterwards.

## Fixed (2026-12-02)
The owner asked for 1–8. All eight are fixed and not committed; `python3 tests/api_test.py`: **87 of 87 groups pass** (two new
groups: `review_fixes` for 2, 4 and 8, `examples_kept` for 1, which fails with the old check and passes with the fix).
- **1:** `Store.seedDefaults` puts the example projects in once (settings flag `project_examples`), only into an empty
  `work/projects/`. **38 done too (2026-12-02):** more was lost than the report said: the resets began around
  2026-11-28, so besides the styles (11-30) and elements (12-01) each project had lost its folder, Instagram account,
  picture and YouTube settings (Cinematic nature also its description, clip length, category and thumbnail style). All
  brought back through the live studio from the last saved version before the resets (11-27), the styles from 11-30 and
  the elements from 12-01. Fields the studio added later (format, YouTube defaults) were left as they are now.
- **2:** `Templates.kindValuesError`: a character's and a thing's own settings are checked against the Characters / Things
  block that has that setting (colour `#rrggbb`, numbers in range, choices from the list). The page keeps only colour
  characters in a thing's backing colour. Saved data scanned first: nothing of yours is refused.
- **3:** `Voice.make` reads the words and their signature under the lock before speaking, stamps the voice with those,
  and keeps Needs remake on when the words changed while it was being made. (Not testable without a voice model; read.)
- **4:** the template save builds the new version on a copy and only puts it in place when every check passed.
- **5:** `act()` records no step when nothing can undo it; adding, copying, making and renaming folders of instructions,
  styles and guides now have real undos (delete the new card, rename back, remove the new folder). Removing a folder is
  still not undoable (not recorded). Page only: checked by reading, not in a browser.
- **6:** `compileVideo` wraps the run (`compileSteps`): any error ends it as failed with the reason, and reading the video
  checks the answer. Page only: checked by reading, not in a browser.
- **7:** export at a speed (`Clips.export`), Back up (`Backup.export`, the file list gathered under the lock, sealing and
  zipping outside) and the backup check (inspect) run outside the lock; the downloads watcher scans the folders and reads
  "where from" outside it, then attaches under it with the waits read again. **Bring back (restore) still holds the
  lock on purpose:** it rewrites the studio's data, so other edits wait for it.
- **8:** into Recently deleted: a clip's replaced video (the new one is brought in first), captioned versions, caption and
  hashtag cards (kind `library`), local model entries (`local-model`), video cards (`video-card`; scenes using one as
  their background stop naming it), a card's replaced picture (`file`, via `Images.toBin`), a built-in movement's ways
  (`movement`), a changed built-in movable part put back (`aspect`). The Recently deleted page labels the new kinds.
  Other `Images.delete` calls (thumbnails, site icons, watermark pictures replaced) still delete: binning them would fill
  Recently deleted with automatic replacements.

### Fixed: 9–16 (2026-12-02)
The owner: "fix 9–16 from the review". Not committed; `python3 tests/api_test.py`: **89 of 89 groups pass** (new:
`review_fixes_2` for 9, 10, 12, 16; `damaged_scene` for 15).
- **9:** `U.webUrl` keeps only http(s) addresses from Openverse (landing, licence, creator) and Commons (landing, licence);
  the page's `safeHref()` is used for all 17 links built from data (only http(s), mailto, /…, #…; else "#").
- **10:** `Main.localOnly` compares the Origin's scheme, name **and port** with the studio's; a request body must be sent
  as `application/json` (else 415; uploads are unchanged).
- **11:** all six bundled hosts (shipped copies in `defaults/local-model-hosts/` and the installed ones in
  `user-data/models/`) answer only when the Host is `127.0.0.1:<port>` or `localhost:<port>` and there is no Origin.
  Checked by hand on a copy of the cutout host (studio request 200; web page, rebinding name, page POST 403). A host
  already running keeps the old code until it stops (idle) and starts again.
- **12:** `Store.okId` (letters, digits, - and _): project and site ids are refused at their routes, ids in a backup's list
  too, and `Store.projectPath`/`customSitePath` refuse anything else whoever asks. All real ids pass.
- **13:** voices, renders, clip processing and generated cards find their scene or card again by id before saving
  (`Store.sceneNow`); deleted meanwhile → nothing saved (409; a generated file stays in the Catalog). Not tested (timing).
- **14:** a generated card's signature is that of the settings the run used. Not tested (timing).
- **15:** a scene file that can't be read comes back from its latest readable version (`Store.latestVersion`); with none,
  its id stays in the video's order (`damaged_clips`) and the server log says so. Saves are flushed to disk before the
  rename. Bring back copies each file beside it and moves it into place. Backup uses the studio's own `Store.readReel`
  (its drifted copy is gone).
- **16:** `U.head` never cuts half an emoji; used by `U.cut`, Voice's cut and every cut that makes a file name (clip
  videos, voices, readable names, originals, Commons and generated names).

### Fixed: 17–24 (2026-12-02)
The owner: "fix 17–24 from the review". Not committed. New test group `review_fixes_3` (17, 19, 20 a/b/d/e/h, 21, 22, 23).
`golden_f2`'s answers captured again with the owner's yes, in a full run (they depend on the groups before them): the
changes are the intended ones ("at most 30", the new 200-scene wording, a 4th named character kept). **90 of 90 pass.**
Found on the way: saved versions of one second were ordered by their random suffix, so fix 15's "latest version" could
pick an older one (the `damaged_scene` test failed once); versions are now ordered by stamp, then by when their
content was written (`Store.VERSION_ORDER`), for picking and for pruning.
- **17:** the page claims a Compile before its first request (a double press can't start two); the studio refuses a
  second getting-ready run while the video is queued, building, or got ready by a page that's still there
  (`Progress.takenByOther`, 409; a stalled run can still be resumed).
- **18:** Make every scene doesn't skip a scene that has words and no voice yet when a voice model can speak it.
- **19:** `static/video-format.json` layers: one rule for `characters.<n>` (x −150…250, y −30…60, size 5…150, carry) and
  one for `things.<n>` (x and y −150…250, size 2…150), both with overlap_ok; stale comments fixed; the test compares the
  format's limits with the server's.
- **20:** a) a scene id named twice goes to the next scene with a note; b) named characters and things are added to the
  scene's, up to 20 and 30 (was 3 and 10, and none when it had any); c) a project file's common pictures stop at 40 in
  the check too, and styles, instructions and pictures that fail to save are reported; d) a second video card of one name
  is left out, and video cards keep the 60/1,000-character limits; e) thing sizes compared as numbers, up to 30; f) a
  scene's elements are checked against its own template when it has one; g) a project file's crops are checked by the
  project save's own check; h) appending counts the video's scenes toward 200, a list cut short never removes scenes,
  and adding scenes any other way stops at 200.
- **21:** a scene's block picture settings must be the video's or project's own pictures (`Templates.ownImagesError`);
  the import asks add or leave out; the scene editor's picture menu lists only the video's and project's pictures.
  Templates themselves aren't held to it (decided 2026-12-01).
- **22:** a movement used by a template, a project's or video's elements, or a scene's cast or elements can't be deleted
  (`Movements.names`).
- **23:** a card's title, "read it when", "by" and folder can't contain a line break. None of the 99 cards had one.
- **24:** transparency checks read each picture as it arrives and stop at 3 MB (thumbnail) or 6 MB (file).

### Fixed: 25–32 (2026-12-02)
The owner: "fix 25–32 from the review". Commit 97a95fd. Full suite 90/90; the page fixes checked in a scratch studio.
- **25:** left-menu entries can be reached with Tab and opened with Enter or Space (`role="link"`, the open one
  `aria-current`); anything acting as a button or link (cards) opens with Enter or Space; a button showing only a sign
  (↶, ⇆, a picture) is named by its tooltip, and a label is tied to the control after it, wherever the page draws them
  (`a11y()` in the page's MutationObserver; 25 of a project pop-up's 27 labels, the other two head button rows); the
  alerts bar is drawn again only when what it shows changed.
- **26:** "Create & start making clips", "Save as script for later" and "Set aside" are plain buttons: cancelling or a
  missing project no longer closes the AI Scripts pop-up.
- **27:** the template editor keeps a change at once and draws its preview 200 ms after the last one (also a block's
  own editor).
- **28:** the drawing desk writes its SVG as XML (`XMLSerializer`), so a non-breaking space stays a character, not
  `&nbsp;`.
- **29:** Google sign-in, a local model's page and a cutout site open a tab during the click (`tabNow()`), then point it
  at the address; a tab opened after the studio's answer was a pop-up Safari blocks.
- **30:** ＋ A voice is hidden at 12 project voices, with a note.
- **31:** an Instagram user id must be digits (on save, and before any request); every publishing error has tokens,
  secrets and codes cut out (`Net.redact`, in `PubError`). The token still goes in the address (not moved to a header:
  that can't be tried without a real account).
- **32:** a scene's element ids are read only when they look like `e12` (others stay plain drawing); its Movements tab
  escapes them.

### Fixed: 33–37 (2026-12-02)
The owner: "fix all remaining from the review". Commit 1d31955. Full suite 92/92 (new groups `review_fixes_4`, `page_checks`).
Every finding of this review is now fixed.
- **33:** an upload that breaks off removes its part at once, and parts left by a stop are cleared at start; JSON nested
  over 200 deep is "Bad JSON" (was a crash); a Recently deleted restore is all or nothing (a failed move puts the moved
  files back, so it can be tried again); a free file name handed out is kept for the run (two saves of one name get two
  files); file names keep combining marks (Devanagari vowel signs; also Commons' category words); the renderer host takes
  its one render at once (two requests together both got in), in both copies of `serve.js`.
- **34:** the desk says when the drawing saved but its details or movements didn't (and keeps the pop-up); a caption's
  undo goes back one edit; Refresh stats comes back after a failure; the four light-only colours apply in Auto on a light
  Mac; the cast's Across slider starts where the character is drawn (`castXs`, shared with the scene); cast timings are
  held to the limits the studio accepts (`boxNum`).
- **35:** one capped download (`Net.copyCapped`) and one error answer (`Net.saveFailed`) for Commons, Openverse (2),
  Videos, Generate and Lottie (Openverse's audio now answers 400 for a wrong request, as the others); the two route
  copies that never ran are gone and the wrong comments fixed; `tplPreview`'s unused still branch removed; the Compile
  comment about voice remakes corrected. (`Backup.loadReel` was already gone with #15.)
- **36:** README: the studio runs no AI by itself; the locally hosted models are optional.
- **37:** `static/selftest.js`, loaded with `?selftest=1`: the page checks itself in headless Chrome (group `page_checks`;
  skipped without Chrome): menu keyboard, cast places, number limits, names and labels, undo steps, every template
  drawing a scene, SVG as XML. The watcher test waits for three finished scans (`GET /api/watcher` → `{scans}`) instead
  of 6 s.

## Findings

### 1. Every start resets the three example projects, wiping your changes (Critical, Confirmed)
**Where:** `src/main/java/pixelstudios/Store.java:526` and `:546-550` (run from `Main.java:50`)
**Problem:** the "first run" check looks for projects in the old folder `user-data/projects/`, which the move to `work/projects/` removed, so it always finds none and writes the shipped example projects over yours on every start.
**What goes wrong:** you add styles, elements or a folder to "Anime shorts", "Cinematic nature" or "Funny animals"; the next restart (which happens after most changes) puts them back as shipped. A deleted example project comes back on every start, and its Recently deleted copy can then never be restored ("Something new is already where it was").
**Evidence:** proved on scratch (edit, restart, edit gone). In your real data, `work/projects/anime-shorts.json` is identical to `defaults/projects/anime-shorts.json`, while its saved versions show your changes being wiped: `versions/work/projects/anime-shorts.json/20261201-191937-81b9.json` had your elements ("Flock of sparrows"…), `20261130-202110-66c4.json` had your styles. Those versions are still there, so the lost settings can be brought back.
**Fix:** check `Layout.dir("projects")` instead, or better, seed the examples once behind a settings flag (as `library_examples` already does). Then restore the three projects from their last good version.

### 2. Unchecked per-character and per-thing settings let crafted data run code in the studio page (High, Confirmed)
**Where:** `Templates.java:269` (a thing's own `settings`: only the key names are checked), `Templates.java:245` (a character's own `settings`: not checked at all); `static/app.js:10641`, `:10646-10647` (the colour goes into a style attribute unescaped), `:11144` (`stage.innerHTML = html`)
**Problem:** `cast.things.items[n].settings.backing_colour` (and `backing`, `amount`, and a cast character's block settings) are saved exactly as sent and pasted into the scene's HTML without escaping, unlike the same settings on the template itself, which must be a `#rrggbb` colour.
**What goes wrong:** a template, scene or imported video file carrying `backing_colour: 'red"><img src=x onerror=…>'` runs that script in the studio page the next time the scene is previewed or rendered. From there it can call every studio API, including posting to your Instagram or YouTube. Out-of-range values also break scenes (`blink: 0` strobes; a negative `amount` spins a thing in 0.01 s).
**Evidence:** proved on scratch: the server accepted a colour containing markup (200), and `sceneDoc()` with a crafted colour produced a real injected element in the page.
**Fix:** in `castError`, check each per-thing and per-character setting with `valuesError` against its block (colour `#rrggbb`, numbers in range, choices from the list); in the page, filter the colour as `glow` already is (`app.js:10413`).

### 3. A voice made from old words is marked as matching the new words (High, Confirmed)
**Where:** `Voice.java:331` (the words are read before the slow model call), `:397` (`said` is taken from the clip as it is at the end), `:399` (Needs remake cleared)
**Problem:** if the scene's words change while its voice is being made, the finished voice (of the old words) is stamped as matching the new ones, and Needs remake is switched off.
**What goes wrong:** Compile starts making scene 3's voice; you fix a word in scene 3 meanwhile (Needs remake ticks itself). The voice finishes with the old words, clears the tick, and Compile builds the video with the old words, with no warning.
**Evidence:** read in the code (the snapshot at 331 is outside the lock; 397/399 run at the end).
**Fix:** compute `said` from the words actually spoken (the snapshot), and keep Needs remake on when the clip's words no longer match it.

### 4. A template save that's refused still changes the template (High, Confirmed)
**Where:** `Templates.java:992-1026`
**Problem:** the name, note, slots and settings are written into the live template before the cast, sound and element checks; a later check that fails returns an error but leaves the half-made change in place.
**What goes wrong:** an agent's or the editor's save is refused (say, a cast value out of range), yet the template now has the new name and parts everywhere in the studio, and the next successful save writes them to disk.
**Evidence:** proved on scratch: a save refused with 400 still renamed the template.
**Fix:** build the new version on a copy, run every check, then swap it in.

### 5. Some undo steps can't be undone, and they jam ↶ for everything before them (High, Confirmed)
**Where:** `static/app.js:179-183` (`act` always records a step), `:197-204` (`stepHistory` calls `back` without checking it); steps with no undo: `:2068`, `:2089`, `:2115`, `:2116`, `:2139` (adding, copying, making, renaming and removing topics of Instructions, Creation styles and Guides)
**Problem:** these actions record an undo step with nothing to undo it, so ⌘Z fails on them every time and never gets past them.
**What goes wrong:** you change a crop, then add an instruction or ⧉ Duplicate one, then press ⌘Z: "Couldn't undo…", and the crop change (and everything older) can no longer be undone.
**Evidence:** read in the code.
**Fix:** give these a real undo (delete the new card, rename back), or don't record a step when there's no undo.

### 6. An error during Compile leaves the page stuck "getting it ready" (High, Confirmed)
**Where:** `static/app.js:7898` onwards (`compileVideo` has no error handling; its `fresh()` doesn't check the answer); compare `makeAllScenes` (`:8616-8658`), which does
**Problem:** if anything fails part-way (the studio restarts, a request fails), the run is never ended: the page keeps telling the studio it's preparing, Compile stays disabled, and pressing it again says "already getting it ready".
**What goes wrong:** the studio is restarted during a Compile (which happens often). The video's progress shows "preparing" for ever and only reloading the page gets out of it.
**Evidence:** read in the code (no `try` in the function).
**Fix:** wrap the body in try/catch that ends the run as failed with the error; check the answer in `fresh()`.

### 7. Slow work holds the studio's single lock, freezing everything (High, Confirmed)
**Where:** Back up and Bring back (`Backup.java:168-183`, `:383`, with 210,000-round password hashing), export at a speed (`Clips.java:94-96`, `:116`), all reached through `Api.java:78` → `locked()`; also the downloads watcher (`Watcher.java:100` runs `xattr`, `plutil`, ffprobe and file moves under the lock)
**Problem:** the project's own rule is that slow work runs outside `Store.LOCK`, but these copy gigabytes or run ffmpeg while holding it.
**What goes wrong:** a full backup with media, or exporting a 60-second video at 1.5×, freezes the page, every save, agents' calls and build progress until it finishes.
**Evidence:** read in the code (these routes are only reached inside `synchronized (Store.LOCK)`).
**Fix:** as `build?wait=1` already does: gather paths under the lock, do the copying or ffmpeg outside it, and take the lock again only to update and answer.

### 8. Several deletions are permanent, against "never delete for good" (High, Confirmed)
**Where:** a clip's old video when a new one is attached (`Media.java:224-226`, deleted **before** the new one is copied), a captioned version (`Library.java:718`, `:752`), caption and hashtag cards (`Extras.java:308-313`), local model entries with their start command (`LocalModels.java:179-186`), video cards (`Cards.java:127-131`, which also leaves scenes pointing at the missing card), a card's previous picture (`Story.java:218`), movement "ways" (`Movements.java:208`), edited movable aspects (`Aspects.java:136`)
**Problem:** these files are deleted outright instead of going to Recently deleted.
**What goes wrong:** attaching the wrong video to a clip, or a failed copy (full disk), loses your original upload for good; deleting a caption card or a video card can't be undone; after a video card is deleted, saving the BG of a scene that used it fails.
**Evidence:** read in the code (none call `Bin.put`).
**Fix:** send each through `Bin.put` (copy the new video first, then bin the old one), and clear `bg.video` in scenes when a video card goes.

### 9. Links from Openverse and Commons go into the page without checking they're web links (Medium, Confirmed)
**Where:** `Openverse.java:110-126`, `Commons.java:80-81` pass `foreign_landing_url`, `license_url` and `creator_url` through as received; `static/app.js:3176`, `:3267`, `:3270`, `:3336`, `:3340`, `:3409`, `:3464`, `:3105`, `:9726`, `:9774`, `:9778` put them in `href`
**Problem:** a `javascript:` address from someone who controls a picture's listing becomes a clickable "source ↗" or licence badge that runs code in the studio.
**What goes wrong:** you click the licence badge of a search result whose licence link was crafted; it runs with full access to the studio's API.
**Fix:** on the server keep only `http(s)://` addresses (blank the rest); in the page use one `safeHref()` helper.

### 10. Pages from any other local port are trusted as the studio itself (Medium, Confirmed)
**Where:** `Main.java:209-211`, `:226-231` (`U.hostOf` drops the port, so `http://localhost:9999` counts as ours), `Main.java:156` (`ctype.contains("json")` also accepts `text/plain;x=json`, which browsers send without asking)
**Problem:** any web page served from this Mac on another port (a local model's own web page, a developer server) can call every studio API.
**What goes wrong:** such a page adds a "local model" whose start command is a shell command; when you press Start or Test it runs (`LocalModels.java:290`). It could equally edit or post.
**Evidence:** proved on scratch: a request with `Origin: http://localhost:9999` was accepted; `Origin: http://evil.example` was refused.
**Fix:** compare the whole origin, port included, with the studio's own; require exactly `application/json`.

### 11. The bundled local model hosts accept requests from any web page (Medium, Likely)
**Where:** `defaults/local-model-hosts/hyperframes-render/serve.js:52-85`; `kokoro-voice/serve.py:82,105`; `goonj-voice/serve.py:148,171`; `whisper-timing/serve.py:67-70`; `apple-vision-cutout/serve.py:62-67`; `anything-v3/serve.py:160-161`
**Problem:** none checks the `Host` or `Origin` header, and they parse any body; the renderer will also copy any `.mp4` path on the Mac into a scene.
**What goes wrong:** while the renderer runs, a hostile website can start long renders or voice jobs (tying up the 8 GB Mac), and with a DNS-rebinding trick could read a re-render of one of your private videos.
**Why "Likely":** reasoned from the code; newer browsers ask before a site reaches local addresses, which lowers but doesn't remove the risk.
**Fix:** refuse any request whose `Host` isn't `127.0.0.1:<port>`/`localhost:<port>` or that has an `Origin`; require `Content-Type: application/json`.

### 12. Ids from requests are used as file paths without a check (Medium, Confirmed)
**Where:** site ids `Api.java:494` → `:511` → `Store.java:96`; project ids `Api.java:761` → `Store.java:95`; project ids from a backup's list `Backup.java:399-402`
**Problem:** an id like `../../settings/settings` points outside its folder.
**What goes wrong:** a mistaken or crafted API call or backup file overwrites `settings/settings.json` or writes outside `user-data/`.
**Evidence:** proved on scratch: a site id `../../proof-site` wrote `user-data/proof-site.json`.
**Fix:** accept only ids matching one pattern (e.g. `[a-z0-9][a-z0-9-]{0,60}`), as `Accounts.validId` already does.

### 13. Long jobs save back to videos, scenes or projects deleted while they ran (Medium, Confirmed)
**Where:** `Voice.java:378-406`, `Media.java:279-330` (`processWorker`), `Media.java:218-240` via `LocalModels.java:550` (renders up to 15 minutes), `Generate.java:314-320`
**Problem:** they keep the objects from before the slow work and save them again without checking they still exist.
**What goes wrong:** you delete a video while one of its voices or renders is being made; its files are written back, the video reappears with one scene on the next start, and restoring the real copy from Recently deleted is refused ("Something new is already where it was"). The same for a project deleted while a card generates.
**Fix:** after taking the lock again, look the video, scene or card up by id; if it's gone, discard (or bin) the result instead of saving.

### 14. A generated picture is marked as made from settings changed during the run (Medium, Confirmed)
**Where:** `Generate.java:314` (`sig(s)` is taken from the card's settings at the end, not the settings actually used)
**What goes wrong:** you change a card's prompt during a long scored run; the old picture is stamped with the new prompt's signature, so Compile never makes it again.
**Fix:** use the signature of the settings the run used (`sig(spec)`).

### 15. A damaged scene file is silently dropped, and the next save removes it from the video (Medium, Confirmed)
**Where:** `Store.java:412-415` (a clip file that can't be read is skipped), `:513-515` (the next save rewrites the scene order without it), `:196-203` (`readJson` returns nothing on a bad file, with no message); `Backup.java:500-503` the same. Related: saves aren't flushed to disk before the rename (`Store.java:291-300`, Likely), and a failed Bring back leaves half-copied files that later imports never replace (`Backup.java:381-383`).
**What goes wrong:** a scene file is damaged (a power cut just after a save, a typo in a hand edit); the scene disappears without a word, and after any edit the video forgets it even if the file is fixed.
**Fix:** keep the scene's id in the order (as an "error" scene), say so, and fall back to its latest saved version; flush before the rename; copy backups to `.part` and move into place.

### 16. A long title with an emoji at character 60 breaks every file the video makes (Medium, Confirmed)
**Where:** `Media.java:247`, `Library.java:331`, `Voice.java:180`, `Media.java:223` (`substring` cuts in the middle of an emoji)
**What goes wrong:** a title like "Snow leopard at dawn in the high Himalaya, the hunt begins 🐆 part 2": uploads, renders, voices and exports for that video all fail with "Malformed input".
**Evidence:** proved: Java refuses the path for 59 letters plus 🐆 cut at 60.
**Fix:** one helper that cuts on whole characters (`offsetByCodePoints`), used in these four places.

### 17. Two Compile runs can start for one video, and Compile during a build mixes up its progress (Medium, Confirmed)
**Where:** `static/app.js:7899-7904` (the "already getting it ready" guard is set only after a request, and "Resume here" isn't disabled when pressed); `Progress.java:76-93`, `:138`; `static/app.js:7900` (blocks a second Compile only while "preparing", not while building)
**What goes wrong:** a quick double-press of Resume runs two Compiles that render and voice the same scenes at once; pressing Compile while the video is building replaces the build's progress, and a stuck build is then never stopped.
**Fix:** set the guard before the first request and disable the button; refuse "preparing" while that video is queued or building.

### 18. "Make every scene" skips scenes that still need their first voice (Medium, Confirmed)
**Where:** `static/app.js:8633` versus Compile's rule at `:7931`
**What goes wrong:** scenes made before a voice model was added are reported "already made" by `?make=all` with no voice, while Compile would voice them.
**Fix:** don't skip a scene that has words, no voice and a voice model available.

### 19. The video format file's layer rules are out of date (Medium, Confirmed)
**Where:** `static/video-format.json` (scenes → images → layers: `x` −20…120, `y` −30…120, `overlap_ok` and `carry` not allowed); server `Templates.java:289`, `:566-571`; stale comment `Templates.java:555-556` ("x?: 0–100")
**Problem:** the schema contradicts both the server and its own description (updated to −150…250 on 2026-12-01; the rules under it were not).
**What goes wrong:** an agent checking its file against the format rejects valid off-screen layers or `carry`, and passes a character height (`y` = 100) that the import then refuses.
**Fix:** correct the numbers and allowed keys; add a test comparing the format's limits with the server's.

### 20. JSON imports: the check and the result disagree in several places (Medium, Confirmed)
Each is a case where the import's check says one thing and the import does another:
- **a.** Two scenes with the same id in update mode: the second overwrites the first, and the final scene order is refused (`Import.java:661-667`, `:647`, `:677-681`).
- **b.** Naming characters in a scene (`characters: [...]`) keeps only 3 (things: 10), and none if the scene already has characters (`Story.java:71-72`; limits are now 20 and 30).
- **c.** A project file with more than 40 common pictures passes the check; the extras are dropped silently on import, and failed instructions and styles aren't reported (`ProjectImport.java:96-103`, `:176-199`).
- **d.** Two video cards with the same name get the same id, and video cards skip the 60/1,000-character limits (`Import.java:460-462`, `Videos.java:258-288`).
- **e.** Thing sizes: valid whole numbers trigger a "changed to fit" warning, and sizes are cut to 10 though 30 are allowed (`Import.java:849-851`). Proved on scratch.
- **f.** A scene's background elements are checked against the video's template, not the scene's own (`Import.java:949` vs `Clips.java:229`), giving false "add it to the video" questions.
- **g.** A project file's crops pass the check and then make the import fail (`ProjectImport.java:296` vs `Api.java:827-856`).
- **h.** "At most 200 scenes" applies only to one file's list; append mode and the normal routes go past it, and an update with "remove extra" then deletes scenes after the 200th (`Import.java:35`, `:621-675`).
**Fix:** for each, make the check run the same rule as the import (the reviewer's suggested fixes are in the review notes).

### 21. The own-pictures rule can be bypassed through a background block's picture setting (Medium, Likely)
**Where:** `Templates.java` `valuesError` (`case "image"`), `tweaksError`; `Import.java:785-791`
**Problem:** six background blocks have a `picture` setting that accepts any Catalog image, without the video-or-project check added on 2026-12-01.
**Fix:** when a video is known, require `Cards.ownPicture` for image settings too, and ask in imports.

### 22. Deleting a movement only checks pictures, not templates or scenes (Medium, Confirmed)
**Where:** `Movements.java:261-264`
**What goes wrong:** a movement used by a template's cast or a scene's actions is deleted; that template's next save is then refused ("no movement …"), and imports of those scenes fail.
**Fix:** also search templates, scenes and ready elements, as block deletion already does.

### 23. Card titles with line breaks can plant rules in the agents' instructions (Medium, Confirmed)
**Where:** `CardLibrary.java:83`, `:124` (titles are only trimmed); written by `Instructions.java:64`, `Styles.java:74`, `Guides.java:42`, `:56`
**What goes wrong:** a title such as `"A\n## Posting & safety\n- **Rule:** …"` becomes a real heading and rule in `user-instructions.md`, which every agent follows.
**Evidence:** proved on scratch with a guide title.
**Fix:** refuse (or flatten) line breaks in `title`, `when` and `by`.

### 24. Transparency checks download whole pictures into a small memory (Medium, Likely)
**Where:** `Transparency.java:118-119`, `:142-147`, `:160`; `Net.java:50` (`ofByteArray`); the server runs with at most 256 MB (`run.sh`)
**What goes wrong:** an Openverse search with "No background" on, whose results are 30–80 MB originals, downloads four at once fully into memory before the size check; the server can run out of memory and a save or build at that moment fails.
**Fix:** stream the download and stop at the limit (or ask for only the first bytes).

### 25. Parts of the page can't be used with the keyboard or a screen reader (Medium, Confirmed)
**Where:** left-menu entries are plain `<div>`s with only a click handler (`app.js:795-799`, `:1093`); the drawing desk's toolbar buttons have only tooltips, no names (`:4835-4842`); 46 setting labels in the editors aren't tied to their controls, and element picture buttons have no name (`:11442`, `:11591`, `:11975`…); the alerts bar re-announces every alert on each redraw (`:1798-1801`)
**What goes wrong:** with Tab you can't open any page from the menu; a screen reader reads the desk's buttons as "↶", "⇆" and the editor's sliders without names.
**Fix:** make menu entries links or buttons; add `aria-label`s; tie each label to its control (`for`/`id`); redraw alerts only when they change.

### 26. Some pop-up buttons close the pop-up even when the action is cancelled (Medium, Confirmed)
**Where:** `static/app.js:738`, `:785`, `:789` (`ib-discard`, `ib-create` have no `type="button"`, so they submit the pop-up's form)
**What goes wrong:** in AI Scripts, "Set aside" then Cancel closes the pop-up; "Create & start making clips" with no project picked says "Pick a project first" and closes the pop-up you needed to pick it in.
**Fix:** add `type="button"` to these buttons.

### 27. Every slider movement in the template editor rebuilds the whole scene (Medium, Likely)
**Where:** `static/app.js:11913-11921`, `:12031-12049`, `:11498` (no pause before redrawing, unlike the cast panel's 250 ms)
**What goes wrong:** with many things, "Spread evenly", or rigged elements, dragging a slider stutters badly.
**Fix:** wait about 200 ms after the last change before redrawing, as the cast panel does.

### 28. The drawing desk can save an SVG that won't open (Medium, Likely)
**Where:** `static/app.js:5389` (`outerHTML` writes a non-breaking space as `&nbsp;`, which SVG files don't allow)
**What goes wrong:** a picture name with a non-breaking space, or an imported design with one in its text: after Save, the picture shows as broken everywhere and the desk can't reopen it (the previous drawing is recoverable with Undo).
**Fix:** serialise with `XMLSerializer` instead of `outerHTML`.

### 29. Google sign-in and model pages open after a server round-trip, so browsers may block them (Medium, Likely)
**Where:** `static/app.js:1512-1514`, `:1530-1535`, `:2997`
**What goes wrong:** in Safari, "Sign in with Google" is blocked as a pop-up, while the message still says "finish signing in in the new tab".
**Fix:** open the tab during the click, then point it at the address when it arrives.

### 30. The page lets you add a 13th project voice, which the server refuses (Medium, Confirmed)
**Where:** `static/app.js:2322`, `:2346` vs `Voice.java:187`
**What goes wrong:** Save voices fails with a technical message and the edits stay unsaved.
**Fix:** hide ＋ A voice at 12, as crops and sounds already do.

### 31. An Instagram id that isn't a number can echo your token in an error (Low, Likely)
**Where:** `Instagram.java:52`; `Net.java:54-55`; `Api.java:139`, `:160`
**Fix:** accept only digits for the Instagram user id; send tokens in a header rather than the address.

### 32. Scene element ids from a file go into the page unescaped (Low, Likely)
**Where:** `static/app.js:4885`, `:4892` (`data-el` values in the scene Movements tab)
**Fix:** `esc()` them, and accept only ids like `e12` when a scene is opened.

### 33. Small robustness gaps in the server (Low, Confirmed)
Interrupted uploads leave hidden `.incoming-*.part` files in downloads/ (`Main.java:150-170`); very deeply nested JSON crashes a request (`Json.java:39-49`, no depth limit); a Recently deleted restore that fails half-way can't be retried (`Bin.java:84`, `:96-101`); two catalog saves with the same name can share one file (`Videos.java:81`, `Library.java:334`); Devanagari file names lose their vowel signs in `source_name` (`Media.java:222`); the renderer host can start two renders at once (`serve.js:55`, `:68`).

### 34. Small page bugs (Low, Confirmed)
The desk's details and movements save can fail silently after the drawing saved (`app.js:4957`, `:4965`); undoing a second caption edit goes back to the first (`:2577-2578`); "Refresh stats" stays on "Fetching…" after a failure (`:1440-1444`); in Auto theme on a light Mac four light-only colour rules don't apply (`style.css:687`, `:1317`, `:1802`, `:1807`); the cast's "Across" slider starts at a different place from where the character is drawn (`app.js:11590` vs `:10199`); cast timing fields accept values the server then refuses (`:11688-11694`, `:11762-11764`).

### 35. Repetition and dead code (Low, Confirmed)
The capped-download loop is written 5 times and the error-handling block 5 times, already drifting (`Generate.java:380`, `Commons.java:252`, `:275`, `Openverse.java:200`, `:221`, `:281`, `:317`, `Videos.java:187`, `:209`, `Lottie.java:199`); `Backup.loadReel` copies `Store.readReel` and has drifted (`Backup.java:492-520`); two routes are listed twice and the copies never run (`Api.java:113`, `:118`), with wrong comments at `Api.java:116`, `:479`, `Main.java:72`; an unused branch in `tplPreview` (`app.js:11146`, `:11151-11152`); a stale comment about voice remakes (`app.js:7874`).

### 36. The README says no AI runs on your Mac (Low, Confirmed)
**Where:** `README.md:10` ("doesn't … run any AI on your Mac") contradicts the README's own local voices, picture model and renderer.
**Fix:** say what can run locally, and that it's optional.

### 37. Tests: the page has none, and one test proves a negative with a fixed wait (Low, Confirmed)
The 85 groups cover the server's routes well, but the 13,100-line page (scene drawing, Compile, undo, the desk) has no automated tests, which is how findings 5, 6, 17 and 18 got through. `tests/api_test.py:832-835` waits a fixed 6 s to prove the watcher *didn't* pick a file up, so it can pass without testing anything on a busy Mac.
**Fix:** start a small page test (for example a few `sceneDoc`/undo checks run in a headless browser); replace the fixed wait with a "watcher has scanned" counter.

### 38. The three example projects' lost settings need restoring (Low, follow-up to 1)
Once finding 1 is fixed, restore "Anime shorts", "Cinematic nature" and "Funny animals" from their last good version in `user-data/versions/work/projects/` (for Anime shorts: `20261201-191937-81b9.json` has the elements).

## Bigger structure (observations, not urgent)
- **One check, two places.** Most limits are written once on the server and again in the page (and a third time in the format files). They agree today (the cross-check found only findings 19 and 30), but each change has to remember all three. Serving the limits from the server (for example in `/api/state`) and generating the format file's numbers from the same constants would remove a class of drift.
- **Slow work and the lock.** Findings 3, 7 and 13 have one root: work taken out of the lock keeps old objects and saves them back later. A small helper ("run this slowly, then re-find these by id and apply") used by voices, renders, generation, exports and backups would fix them together.

## Done well
- The server listens only on 127.0.0.1, checks the Host header against DNS rebinding, refuses `Origin: null` and outside sites, and serves user files only from allow-listed folders with a strict policy on SVGs.
- Saves are atomic (temp file then rename), versioned, and private files are written 0600 and never versioned; sign-ins are never sent to the page, and backups seal them with AES-GCM.
- Almost every piece of text put into the page goes through `esc()`; rich-text notes go through a proper sanitiser; drawings are cleaned of scripts and handlers on both server and page.
- ffmpeg is always called with argument lists, so names with spaces or Devanagari are safe; the build queue survives restarts and keeps the old video when a build fails.
- JSON imports go through the studio's own routes, so they get the same checks as the editor, and every problem becomes a choice the owner sees first.
- Limits are named constants, the 85 test groups cover nearly every route, and the build treats warnings as errors.

## Checked and dropped
About 15 candidates were dropped or merged: duplicates reached from two files (the dead routes, permanent deletes, lock holding), a claim that the drawing cleaner can be beaten with an encoded tab (not proven), `javascript:` in the docs renderer (the docs are the app's own files), symlinks inside user-data (only the owner can make them), and HTTP range parsing (a malformed range only gives a 500).
