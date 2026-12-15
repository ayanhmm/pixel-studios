# Reorganise Pixel Studios: the plan (2026-12-10)

**Status: approved by the owner 2026-12-10, in progress** (see "As decided" below, which replaces the Java tree in section 1 and decisions 1, 2, 9 in section 4). Rules: `app creation via claude/skills/organise-codebase/SKILL.md`.

The owner: "lets tidy up the codebase now, make sure all the frontend and backend classes/codes are properly organised in directories based on their use cases … i donot prefer very large files … do the same for all the addons codes aswell."

**Where it stands today:** 44 files over 300 lines or 40 KB, 25 over the 500-line / 40 KB limit. `static/app.js` is 12,616 lines. All 56 core Java classes are in one package. Baseline: **160 test groups pass, 1 part skipped** (no MakeHuman data on a scratch copy).

**Nothing the user sees changes:** no renamed features, routes, stored fields or files in user-data.

## As decided (owner, 2026-12-10)

- Java: "bit of both, whatever is suited wherever". Real sub-packages only where an area is cohesive and needs little made public; everything else stays in `pixelstudios`, split into small classes there.
- app.js: ordered plain scripts. Add-ons stay in package `pixelstudios`. CSS cut in today's order. Names as proposed.
- One local commit now and one after each batch; never pushed. Other sessions pause code changes. No live restart until the end.

| Java package | Classes | Made public (about) | Why |
|---|---|---|---|
| `pixelstudios.util` | U, Json, Net, Fonts | 15 | everyone uses them, they use nothing else |
| `pixelstudios.config` | Config | 4 | already public, stands alone |
| `pixelstudios.instructions` | Instructions, Styles, Guides | 22 | one feature, uses almost nothing of the rest |
| `pixelstudios.store.backup` | Backup, split into 5 | 23 | one feature with one way in (its routes) |
| `pixelstudios` (stays) | everything else | 0 | api, videos, catalog, templates, voices, builds, imports, store… call each other's internals: as folders they would need 36 to 155 members public **each** |

(Counts are of `Class.member` uses found in the source; the compiler has the last word.)

## 1. Target tree: the core

```
src/main/java/pixelstudios/
  Main.java                 stays here (run.sh, start.sh and add-ons name pixelstudios.Main)
  api/                      Api (dispatch), ReelRoutes, ProjectRoutes, SiteRoutes, StudioRoutes, StateView
    utils/                  Req, Resp, shared route argument checks
  config/                   Config
  util/                     U, Json, Net, Fonts
  store/                    Store, StoreFiles, StoreLoader, StoreSaves, ChangeLog, Layout, Bin
    backup/                 BackupRoutes, BackupExport, BackupInspect, BackupRestore, BackupZip
  addons/                   AddOns (the loader and the interfaces add-ons implement)
    interfaces/             OpenApi, Platform and the other contracts now inside AddOns
  projects/                 ProjectChecks, project defaults
  videos/                   Model, Clips, ClipNames, ToProject, Cards, Story, Reviews, Watcher, Captions
  scenes/                   Scenes, Facing, Overlaps
  builds/                   BuildQueue, Builder, BuildPlan, Progress, Media, AudioMix
  voices/                   VoiceMaker, VoiceLines, VoiceTiming, ProjectVoices, OwnVoice, SpeechAlign, VoiceRetime, VoiceMore, VoiceEffects
    validation/             VoiceChecks
  templates/                TemplateStore, TemplateNeeds, TemplateSpec, TemplateRoutes, SceneFields, Movements, Poses, Aspects
    validation/             TemplateLayerChecks, TemplateSettingsChecks, SceneElementFields, ElementUnpoint
  imports/                  VideoImportRoutes, ImportRun, VideoSetupImport, SceneImport, …, ProjectImport, ImportIssues
    export/                 VideoExport
    helpers/                ImportNames, ImportMedia
  catalog/                  Library, MediaStore, MediaRoutes, MediaDetails, RigAndMoves, CardLibrary, Images, Videos,
                            Variants, Transparency, Cutout, Scores, Generate, SavedAnimations, Ideas
  connections/              Sites, LocalModels, ModelRunner, ModelTests, SceneRenderer
  instructions/             Instructions, Styles, Guides
  publishing/               Accounts, Posts, Brand, Extras   (what the core keeps with or without the add-ons)

static/
  index.html, intro.html, logo.svg, *.json, brand/, icons/, guide/, site-logos/, vendor/, template-samples/   unchanged
  js/                       ordered plain scripts, listed in index.html; main.js last
    core/  state/  ui/  nav/  dialogs/  settings/
    pages/  catalog/  connections/  instructions/  branding/  movements/
    videos/ (videos/page/)  editors/  builds/  imports/
    scene-render/  templates-ui/  template-editor/
  styles/                   9 files, linked in today's order
  selftest/                 index.js (the runner) + one file of checks per area

tests/
  api_test.py               still the one command: starts the server, picks groups, reports (≈300 lines)
  helpers/                  server.py, calls.py, media.py, fakes/ (Instagram, Google, Commons, Openverse, Lottie)
  areas/<area>/test_*.py    basics, projects, videos, builds, voices, scenes, templates, imports, catalog, connections,
                            instructions, publishing, backup, addons/<add-on>, review_fixes
  order.py                  the run order, written out (some groups depend on earlier ones)
  testmap.py, make_test_map.py, MapTracer.java, test-map*.json
```

Every new folder gets a README.md of two to six lines.

## 2. Target tree: each add-on

Each keeps `addon.json`, `README.md`, `server/`, `page/` in the same place. Only the insides change. `addon.json`'s `scripts` / `styles` lists name the new page files in order.

```
film editor/
  server/  FilmEditorAddOn, FilmRoutes; reel/ (ReelDocument, ReelOpenSave); validation/ (DocCheck);
           export/ (ExportJob, Placement, Export); projects/ (OwnProjects, FilmFiles)
  page/    state, open-save, timeline/, bin, inspector, editing/, playing/, keys, export-page

voice studio/
  server/  VoiceStudioAddOn, VoiceStudio (routes + takes), RenderChain, MyVoices, Autotune;
           music/ (MusicBeds → MusicBeds + Instruments, AbcNotation); effects/ (SoundRecipes, SfxrSounds)
  page/    studio/ (open, takes, recording, polish, save), effects-dialog, music-beds, sound-recipes, sfxr

drawing desk/
  server/  DrawingDeskAddOn → DrawingDeskAddOn + ShapePacks + ComposeFromShapes
  page/    character-builder/, board/ (open, core, tools, export, tabs), dialogs, edit-panel, character-sheet

cover maker/
  server/  CoverMakerAddOn (282 l: stays)
  page/    layout, sizes, poses, editor, video-dialog, templates-page, covers

3d player/
  server/  Player3dAddOn; Player3dMovements → the movement list + its data
  page/    3d-player.js, look.js, prop-form.js, prop-draw.js; runtime/ (three-loader, skeleton-names, face-shapes,
           model, animate, orbit, page-previews, scene-driver)
  user-accessible-features/
    3d characters/        tools/body/ (make-body.py split into shape, skin, hair, write)
    movement maker/       all files under 300 lines: unchanged
    prop maker/           unchanged
    sculta prop maker/    unchanged; sculta/ is Sculta's own GPL code and is not ours to split

publishing/               all under 360 lines: server/ gains accounts/ and schedule/ folders only if wanted; platforms unchanged
watermarks/
  page/    watermarks.js (433 l) → list, editor
  server/  unchanged
open apis/                unchanged (already one folder per API and per thing it gives)

agent autopilot/          PLANNED HERE, MOVED BY THE AUTO-PILOT SESSION
  server/  chat/ (ChatFiles, OwnerActions, ModelLoop, WriteDocument, Spending, Turn, PageJobs)
           tools/ (ToolTypes, RouteTools, ToolOffering, ToolRunner, ArgumentFixes, StudioResources)
           llm/ (ApLlm, ApRouter)   data/ (ApData)   scripts/ (AgentScripts, AgentGuide)
  page/    chat, page, chat-list, saved-prompts, side-panel, page-jobs, connections, pinned-chat, ai-scripts
  agents/, user-accessible-functionalities/   unchanged (already one folder per tool group)
```

## 3. Move table: every over-limit file

Line numbers are today's. Sizes are measured. Boundaries may shift by a few lines so a function is never cut.

### `static/app.js` (12,615 lines, 1239 KB) → 77 files

Plain scripts in this order in `index.html`, so every function stays global as today.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–126 | `js/core/dom.js` | shared helpers every script uses | 126 l, 10 KB |
| 127–225 | `js/core/addons.js` | ADDONS, loading add-ons | 99 l, 7 KB |
| 226–272 | `js/state/outline.js` | full copies, saving | 47 l, 2 KB |
| 273–392 | `js/state/undo.js` | undo and redo | 120 l, 7 KB |
| 393–561 | `js/core/router.js` | page routing and render() | 169 l, 10 KB |
| 562–604 | `js/pages/home.js` | Home | 43 l, 2 KB |
| 605–684 | `js/ui/folding.js` | folding cards | 80 l, 4 KB |
| 685–777 | `js/pages/agent-slots.js` | what agent autopilot plugs into | 93 l, 8 KB |
| 778–917 | `js/nav/left-menu.js` | left menu, drag and drop | 140 l, 8 KB |
| 918–1023 | `js/ui/tooltips.js` | hover labels | 106 l, 8 KB |
| 1024–1107 | `js/ui/video-loading.js` | videos load when asked | 84 l, 4 KB |
| 1108–1282 | `js/pages/all-generations.js` | All generations | 175 l, 13 KB |
| 1283–1357 | `js/pages/compiling.js` | Compiling | 75 l, 7 KB |
| 1358–1468 | `js/ui/alerts.js` | error boxes | 111 l, 7 KB |
| 1469–1584 | `js/ui/rich-text.js` | fonts in notes | 116 l, 7 KB |
| 1585–1822 | `js/instructions/card-library.js` | instruction cards and folders | 238 l, 26 KB |
| 1823–1954 | `js/instructions/project-components.js` | a project's cards and sounds | 132 l, 14 KB |
| 1955–2075 | `js/instructions/project-voices.js` | a project's voices and instructions | 121 l, 13 KB |
| 2076–2337 | `js/pages/idea-board.js` | Idea Board | 262 l, 19 KB |
| 2338–2453 | `js/connections/site-cards.js` | Connections cards | 116 l, 12 KB |
| 2454–2601 | `js/connections/watermark-areas.js` | where a site's watermark is | 148 l, 15 KB |
| 2602–2775 | `js/connections/local-models.js` | models on this Mac | 174 l, 19 KB |
| 2776–2910 | `js/catalog/audios.js` | Catalog → Audios | 135 l, 14 KB |
| 2911–3151 | `js/catalog/picture-trim.js` | auto-trim | 241 l, 18 KB |
| 3152–3280 | `js/dialogs/pickers.js` | pickers and tag editor | 129 l, 12 KB |
| 3281–3631 | `js/catalog/images.js` | searchable dropdowns and Catalog → Images (split in two at the boundary) | 351 l, 35 KB |
| 3632–3839 | `js/movements/movements-catalog.js` | Movements | 208 l, 28 KB |
| 3840–4062 | `js/movements/picture-movements.js` | ✎ Edit → Movements | 223 l, 25 KB |
| 4063–4193 | `js/branding/watermark-pages.js` | project head, watermark and thumbnail pages | 131 l, 12 KB |
| 4194–4411 | `js/editors/crop.js` | crop editor and versions | 218 l, 13 KB |
| 4412–4591 | `js/pages/project.js` | a project's page, new video | 180 l, 16 KB |
| 4592–4693 | `js/videos/reel-head.js` | a video's basics, defaults | 102 l, 8 KB |
| 4694–4902 | `js/videos/music.js` | music settings and sound | 209 l, 21 KB |
| 4903–5095 | `js/videos/voice-style.js` | Voice & style | 193 l, 23 KB |
| 5096–5246 | `js/videos/captions.js` | captions, help, timed marks | 151 l, 15 KB |
| 5247–5337 | `js/videos/caption-library.js` | reused captions and hashtags | 91 l, 8 KB |
| 5338–5458 | `js/videos/clip-trim.js` | trims before joining | 121 l, 11 KB |
| 5459–5621 | `js/editors/morphs.js` | morphs | 163 l, 17 KB |
| 5622–5797 | `js/editors/scene-voice.js` | expressive voices | 176 l, 23 KB |
| 5798–6084 | `js/editors/scene-pictures.js` | a scene's pictures and layers | 287 l, 38 KB |
| 6085–6240 | `js/videos/reviews.js` | Reviews | 156 l, 16 KB |
| 6241–6398 | `js/builds/compile.js` | Compile | 158 l, 11 KB |
| 6399–6608 | `js/builds/overlaps.js` | overlaps, build queue | 210 l, 18 KB |
| 6609–6803 | `js/imports/import-dialog.js` | export and import from JSON | 195 l, 18 KB |
| 6804–6944 | `js/videos/final-and-post.js` | final video and posting info | 141 l, 17 KB |
| 6945–7163 | `js/videos/split-and-scenes.js` | cards panel, split script, make scenes | 219 l, 18 KB |
| 7164–7343 | `js/editors/writing-desk.js` | the writing desk | 180 l, 18 KB |
| 7344–7522 | `js/videos/page/reel-page.js` | the video page's HTML | 179 l, 22 KB |
| 7523–7704 | `js/videos/page/reel-wiring.js` | its buttons | 182 l, 13 KB |
| 7705–7897 | `js/videos/page/clip-wiring.js` | a clip's edits and pictures | 193 l, 19 KB |
| 7898–8101 | `js/videos/page/clip-voice.js` | voice, making, crop | 204 l, 18 KB |
| 8102–8199 | `js/videos/page/cards.js` | cards, template list | 98 l, 8 KB |
| 8200–8376 | `js/dialogs/edit-item.js` | ✎ Edit pop-up and variants tab | 177 l, 22 KB |
| 8377–8510 | `js/dialogs/cutout-and-score.js` | remove background, accuracy score | 134 l, 12 KB |
| 8511–8599 | `js/catalog/videos.js` | Catalog → Videos, cards | 89 l, 9 KB |
| 8600–8786 | `js/editors/variants.js` | variants | 187 l, 18 KB |
| 8787–8991 | `js/editors/scene-background.js` | a scene's BG tab | 205 l, 24 KB |
| 8992–9132 | `js/scene-render/context.js` | a scene's data and motion | 141 l, 14 KB |
| 9133–9309 | `js/scene-render/background.js` | background, place, elements | 177 l, 19 KB |
| 9310–9494 | `js/scene-render/characters.js` | switching pictures, characters | 185 l, 19 KB |
| 9495–9647 | `js/scene-render/things.js` | things | 153 l, 14 KB |
| 9648–9884 | `js/scene-render/text-and-camera.js` | text, captions, camera | 237 l, 18 KB |
| 9885–10012 | `js/scene-render/html.js` | the scene's CSS and HTML | 128 l, 10 KB |
| 10013–10224 | `js/scene-render/moves.js` | movements and poses | 212 l, 17 KB |
| 10225–10295 | `js/templates-ui/preview.js` | previews | 71 l, 7 KB |
| 10296–10511 | `js/templates-ui/movement-pages.js` | aspects, movements, poses pages | 216 l, 30 KB |
| 10512–10684 | `js/templates-ui/templates-list.js` | templates and blocks | 173 l, 19 KB |
| 10685–10879 | `js/templates-ui/template-page.js` | one template's page | 195 l, 31 KB |
| 10880–11064 | `js/templates-ui/template-page-wiring.js` | its buttons and saving | 185 l, 18 KB |
| 11065–11241 | `js/template-editor/grid.js` | the editor | 177 l, 23 KB |
| 11242–11373 | `js/template-editor/elements.js` | background motion, elements | 132 l, 17 KB |
| 11374–11507 | `js/template-editor/sound-effects.js` | moments and sound effects | 134 l, 16 KB |
| 11508–11781 | `js/template-editor/save.js` | template page, save a scene as one | 274 l, 28 KB |
| 11782–12018 | `js/pages/guides.js` | the guides, tab bars | 237 l, 16 KB |
| 12019–12310 | `js/dialogs/modal.js` | pop-ups | 292 l, 22 KB |
| 12311–12528 | `js/settings/menu.js` | settings menu, Recently deleted, backup, preferences | 218 l, 20 KB |
| 12529–12615 | `js/main.js` | save/autosave, left menu fold, and the start-up calls | 87 l, 4 KB |

### `static/style.css` (1,849 lines, 143 KB) → 9 files

Contiguous pieces linked in today's order, so the cascade is identical. Names describe each piece's main content.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–166 | `styles/base.css` | themes, layout, top bar | 166 l, 13 KB |
| 167–367 | `styles/ideas-and-common.css` | Idea Board, marks, hover labels | 201 l, 14 KB |
| 368–565 | `styles/crop-and-defaults.css` | crop, watermark, defaults | 198 l, 14 KB |
| 566–785 | `styles/editor.css` | collapsibles, the video editor | 220 l, 18 KB |
| 786–1052 | `styles/catalog.css` | Catalog, forms, previews | 267 l, 19 KB |
| 1053–1267 | `styles/pickers-and-desk.css` | bin, search, writing desk | 215 l, 16 KB |
| 1268–1455 | `styles/popups-and-guides.css` | pop-ups, build queue, guides | 188 l, 15 KB |
| 1456–1706 | `styles/cards-and-movements.css` | cards, movements, template editor | 251 l, 20 KB |
| 1707–1849 | `styles/tabs-voice-reviews.css` | tab bars, warnings, Voice tab, reviews | 143 l, 11 KB |

### `tests/api_test.py` (10,079 lines, 929 KB) → about 40 files

| Part | Goes to |
|---|---|
| lines 1–505: server start, calls, helpers, fake sites | `tests/helpers/` |
| the 160 test groups | `tests/areas/<area>/test_*.py`, each file under 500 lines, group names unchanged |
| `GROUPS` assignments (lines 8828–9794) | `tests/order.py` |
| `main()` | stays in `tests/api_test.py` |

### `static/selftest.js` (717 lines) → `static/selftest/index.js` + one file per area, the same checks and count.

### `src/main/java/pixelstudios/Import.java` (1,375 lines, 97 KB) → 10 files

`Import.Run` holds the state; the new classes take it as a parameter.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–74 | `imports/VideoImportRoutes` | entry and routes | 74 l, 4 KB |
| 75–221 | `imports/export/VideoExport` | a video as JSON | 147 l, 10 KB |
| 222–284 | `imports/helpers/ImportNames` | names to ids | 63 l, 4 KB |
| 285–425 | `imports/ImportRun` | one import: state and steps | 141 l, 9 KB |
| 426–640 | `imports/VideoSetupImport` | video fields, voices, cards, music | 215 l, 13 KB |
| 641–791 | `imports/ImageImport` | pictures and variants | 151 l, 10 KB |
| 792–951 | `imports/SceneImport` | scenes | 160 l, 12 KB |
| 952–1147 | `imports/SceneRefsImport` | a scene's template, cards, pictures | 196 l, 15 KB |
| 1148–1284 | `imports/SceneSoundImport` | sounds and voice | 137 l, 10 KB |
| 1285–1375 | `imports/helpers/ImportMedia` | fetching pictures and audio, new video | 91 l, 6 KB |

### `src/main/java/pixelstudios/Templates.java` (1,203 lines, 95 KB) → 9 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–187 | `templates/TemplateStore` | load, list, tags | 187 l, 11 KB |
| 188–425 | `templates/TemplateNeeds` | names, what a template needs | 238 l, 20 KB |
| 426–509 | `templates/TemplateSpec` | instructions text | 84 l, 6 KB |
| 510–694 | `templates/validation/TemplateLayerChecks` | pictures, layers | 185 l, 15 KB |
| 695–773 | `templates/validation/TemplateSettingsChecks` | settings, uses | 79 l, 5 KB |
| 774–934 | `templates/validation/SceneElementFields` | elements | 161 l, 13 KB |
| 935–1007 | `templates/validation/ElementUnpoint` | deleting a member | 73 l, 5 KB |
| 1008–1051 | `templates/SceneFields` | a scene's fields | 44 l, 3 KB |
| 1052–1203 | `templates/TemplateRoutes` | routes | 152 l, 12 KB |

### `src/main/java/pixelstudios/Api.java` (959 lines, 65 KB) → 7 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–121 | `api/Api` | dispatch | 121 l, 8 KB |
| 122–263 | `api/StateView` | state and outline | 142 l, 8 KB |
| 264–353 | `api/StudioRoutes` | routes with no network | 90 l, 5 KB |
| 354–472 | `api/SiteRoutes` | the owner's sites | 119 l, 8 KB |
| 473–534 | `projects/ProjectChecks` | project checks | 62 l, 4 KB |
| 535–830 | `api/ProjectRoutes` | projects, new and edit | 296 l, 19 KB |
| 831–959 | `api/ReelRoutes` | videos and clips | 129 l, 9 KB |

### `src/main/java/pixelstudios/Library.java` (897 lines, 63 KB) → 7 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–57 | `catalog/Library` | lists | 57 l, 2 KB |
| 58–191 | `catalog/RigAndMoves` | rigs, movements | 134 l, 11 KB |
| 192–313 | `catalog/MediaDetails` | tabs, descriptions, edits | 122 l, 8 KB |
| 314–440 | `catalog/MediaStore` | saving files, uses | 127 l, 8 KB |
| 441–622 | `catalog/MediaRoutes` | /api/audio, /api/images | 182 l, 14 KB |
| 623–822 | `builds/AudioMix` | a video's audio tracks | 200 l, 13 KB |
| 823–897 | `videos/Captions` | captioned version | 75 l, 4 KB |

### `src/main/java/pixelstudios/Voice.java` (823 lines, 55 KB) → 8 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–115 | `voices/validation/VoiceChecks` | what's sent | 115 l, 6 KB |
| 116–182 | `voices/VoiceLines` | lines to speak | 67 l, 4 KB |
| 183–261 | `voices/ProjectVoices` | a project's voices | 79 l, 5 KB |
| 262–328 | `voices/VoiceTiming` | word timing | 67 l, 4 KB |
| 329–486 | `voices/VoiceMaker` | making a voice | 158 l, 12 KB |
| 487–593 | `voices/OwnVoice` | the owner's recording | 107 l, 7 KB |
| 594–702 | `voices/SpeechAlign` | matching words to speech | 109 l, 6 KB |
| 703–823 | `voices/VoiceRetime` | retime, upload | 121 l, 7 KB |

### `src/main/java/pixelstudios/LocalModels.java` (716 lines, 50 KB) → 4 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–247 | `connections/LocalModels` | the entries and routes | 247 l, 16 KB |
| 248–358 | `connections/ModelRunner` | start, stop, health | 111 l, 7 KB |
| 359–489 | `connections/ModelTests` | Test button | 131 l, 9 KB |
| 490–716 | `connections/SceneRenderer` | making a scene | 227 l, 17 KB |

### `src/main/java/pixelstudios/Backup.java` (661 lines, 40 KB) → 5 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–80 | `store/backup/BackupRoutes` | routes | 80 l, 3 KB |
| 81–330 | `store/backup/BackupExport` | export | 250 l, 15 KB |
| 331–381 | `store/backup/BackupInspect` | look before import | 51 l, 3 KB |
| 382–611 | `store/backup/BackupRestore` | import | 230 l, 15 KB |
| 612–661 | `store/backup/BackupZip` | zip helpers | 50 l, 2 KB |

### `src/main/java/pixelstudios/Store.java` (608 lines, 34 KB) → 5 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–130 | `store/Store` | paths, the model; stays the entry everyone calls | 130 l, 8 KB |
| 131–208 | `store/ChangeLog` | change counter, autosave | 78 l, 4 KB |
| 209–354 | `store/StoreFiles` | reading and writing | 146 l, 7 KB |
| 355–544 | `store/StoreLoader` | loading | 190 l, 10 KB |
| 545–608 | `store/StoreSaves` | saving | 64 l, 4 KB |

### `src/main/java/pixelstudios/Builds.java` (531 lines, 34 KB) → 3 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–253 | `builds/BuildQueue` | asking and the line | 253 l, 16 KB |
| 254–453 | `builds/Builder` | the builder | 200 l, 12 KB |
| 454–531 | `builds/BuildPlan` | steps, files | 78 l, 5 KB |

### `user-additional-features/film editor/server/FilmEditor.java` (1,215 lines, 84 KB) → 9 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–104 | `server/FilmRoutes` | routes | 104 l, 7 KB |
| 105–399 | `server/reel/ReelDocument` | scenes and voices into a timeline | 295 l, 19 KB |
| 400–528 | `server/reel/ReelOpenSave` | open, save | 129 l, 8 KB |
| 529–630 | `server/validation/DocCheck` | checks | 102 l, 8 KB |
| 631–772 | `server/export/ExportJob` | what to render | 142 l, 11 KB |
| 773–891 | `server/export/Placement` | pieces on the frame, sound | 119 l, 8 KB |
| 892–1061 | `server/export/Export` | ffmpeg, versions | 170 l, 10 KB |
| 1062–1160 | `server/projects/OwnProjects` | its own projects | 99 l, 5 KB |
| 1161–1215 | `server/projects/FilmFiles` | uploads, stills | 55 l, 4 KB |

### `user-additional-features/film editor/page/film-editor.js` (1,301 lines, 104 KB) → 12 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–50 | `page/state.js` | state, helpers | 50 l, 4 KB |
| 51–163 | `page/open-save.js` | open, close, undo, save | 113 l, 6 KB |
| 164–349 | `page/timeline/draw.js` | layout, drawing, zoom | 186 l, 16 KB |
| 350–422 | `page/bin.js` | the files bin | 73 l, 6 KB |
| 423–549 | `page/inspector.js` | settings of the piece | 127 l, 14 KB |
| 550–707 | `page/editing/pieces.js` | split, delete, copy | 158 l, 11 KB |
| 708–828 | `page/timeline/pointer.js` | select, move, trim | 121 l, 7 KB |
| 829–957 | `page/timeline/tracks.js` | track menu | 129 l, 11 KB |
| 958–1039 | `page/playing/play.js` | playback | 82 l, 4 KB |
| 1040–1150 | `page/playing/stage-handles.js` | drag on the preview | 111 l, 8 KB |
| 1151–1220 | `page/keys.js` | keys | 70 l, 5 KB |
| 1221–1301 | `page/export-page.js` | export, own page | 81 l, 6 KB |

### `user-additional-features/drawing desk/page/drawing-desk.js` (1,192 lines, 123 KB) → 7 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–157 | `page/character-builder/parts.js` | rig parts, faces, builder SVG | 157 l, 20 KB |
| 158–410 | `page/board/open.js` | the board | 253 l, 29 KB |
| 411–616 | `page/board/core.js` | board core, presets | 206 l, 19 KB |
| 617–827 | `page/board/tools.js` | tools, selection, layers | 211 l, 17 KB |
| 828–915 | `page/board/export.js` | export, tabs | 88 l, 10 KB |
| 916–1038 | `page/dialogs.js` | new SVG, builder, paste code | 123 l, 12 KB |
| 1039–1192 | `page/edit-and-sheet.js` | edit panel, character sheet | 154 l, 13 KB |

### `user-additional-features/voice studio/page/voice-studio.js` (825 lines, 87 KB) → 9 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–118 | `page/studio/open.js` | the studio | 118 l, 14 KB |
| 119–183 | `page/studio/takes.js` | waveforms, takes | 65 l, 5 KB |
| 184–270 | `page/studio/recording.js` | recording | 87 l, 6 KB |
| 271–344 | `page/studio/polish.js` | tabs | 74 l, 11 KB |
| 345–484 | `page/studio/wiring.js` | buttons | 140 l, 12 KB |
| 485–546 | `page/studio/save.js` | hear, save, effects dialog | 62 l, 5 KB |
| 547–639 | `page/music-beds.js` | music beds | 93 l, 10 KB |
| 640–732 | `page/sound-recipes.js` | recipes | 93 l, 10 KB |
| 733–825 | `page/sfxr.js` | sfxr | 93 l, 11 KB |

### `user-additional-features/voice studio/server/VoiceStudio.java` (561 lines, 35 KB) → 4 files

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–162 | `server/VoiceStudio` | routes, takes | 162 l, 9 KB |
| 163–287 | `server/RenderChain` | ffmpeg filters | 125 l, 8 KB |
| 288–408 | `server/MyVoices` | own voices, effects | 121 l, 8 KB |
| 409–561 | `server/Autotune` | autotune | 153 l, 8 KB |

### `user-additional-features/cover maker/page/cover-maker.js` (814 lines, 72 KB) → 7 files

It's wrapped in one function today: the pieces share a `CM` object instead.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–106 | `page/layout.js` | state, drawing | 106 l, 9 KB |
| 107–170 | `page/sizes.js` | sizes | 64 l, 5 KB |
| 171–236 | `page/poses.js` | posed characters | 66 l, 4 KB |
| 237–434 | `page/editor.js` | the editor | 198 l, 16 KB |
| 435–625 | `page/video-dialog.js` | a video's pop-up | 191 l, 19 KB |
| 626–747 | `page/templates-page.js` | Thumbnails page | 122 l, 10 KB |
| 748–814 | `page/covers.js` | a video's covers | 67 l, 6 KB |

### `user-additional-features/3d player/page/ps3d.js` (777 lines, 59 KB) → 6 files

**Riskiest add-on file:** the renderer copies this script into every 3D scene, so the server must join the parts in order, and `look.html` loads it too.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–35 | `page/runtime/three-loader.js` | three.js from text | 35 l, 2 KB |
| 36–99 | `page/runtime/skeleton-names.js` | bones, fingers | 64 l, 4 KB |
| 100–170 | `page/runtime/face-shapes.js` | face shapes | 71 l, 4 KB |
| 171–648 | `page/runtime/model.js` | one model on a canvas (split again into load, pose, draw) | 478 l, 39 KB |
| 649–732 | `page/runtime/orbit.js` | turning by hand | 84 l, 6 KB |
| 733–777 | `page/runtime/scene-driver.js` | previews, rendering | 45 l, 2 KB |

### `user-additional-features/agent autopilot/page/autopilot.js` (908 lines, 89 KB) → 8 files

For the Auto-pilot session.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–70 | `page/chat.js` | state, the chat | 70 l, 5 KB |
| 71–130 | `page/page.js` | the page | 60 l, 5 KB |
| 131–288 | `page/chat-list.js` | chat list | 158 l, 14 KB |
| 289–349 | `page/saved-prompts.js` | prompts | 61 l, 4 KB |
| 350–569 | `page/side-panel.js` | side panel | 220 l, 24 KB |
| 570–676 | `page/page-jobs.js` | builds | 107 l, 7 KB |
| 677–798 | `page/connections.js` | AI agents | 122 l, 18 KB |
| 799–908 | `page/pinned-chat.js` | pinned chat | 110 l, 10 KB |

### `user-additional-features/agent autopilot/server/ApChat.java` (795 lines, 60 KB) → 7 files

For the Auto-pilot session.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–144 | `server/chat/ChatFiles` | files, list | 144 l, 7 KB |
| 145–235 | `server/chat/OwnerActions` | send, stop, answer | 91 l, 5 KB |
| 236–347 | `server/chat/ModelLoop` | the loop | 112 l, 9 KB |
| 348–484 | `server/chat/WriteDocument` | writing a document | 137 l, 15 KB |
| 485–537 | `server/chat/Spending` | cost caps | 53 l, 3 KB |
| 538–709 | `server/chat/Turn` | one turn | 172 l, 11 KB |
| 710–795 | `server/chat/PageJobs` | builds, revert | 86 l, 6 KB |

### `user-additional-features/agent autopilot/server/ApTools.java` (685 lines, 51 KB) → 6 files

For the Auto-pilot session.

| Now (lines) | New file | What goes there | Size |
|---|---|---|---|
| 1–110 | `server/tools/ToolTypes` | groups, tools | 110 l, 9 KB |
| 111–281 | `server/tools/RouteTools` | details, route tools | 171 l, 14 KB |
| 282–401 | `server/tools/ToolOffering` | what's offered | 120 l, 6 KB |
| 402–473 | `server/tools/ToolRunner` | running | 72 l, 4 KB |
| 474–567 | `server/tools/ArgumentFixes` | fixing arguments | 94 l, 6 KB |
| 568–685 | `server/tools/StudioResources` | resources, guides | 118 l, 9 KB |

### The other over-limit file
`3d characters/tools/make-body.py` (598 lines) → `tools/body/` (shape, skin, hair, writing the .glb), keeping `make-body.py` as the command. `sculta/edge.js` (564) is Sculta's own code: left as it is.

### The 300–500 line files ("warn")
MusicBeds, Variants, ProjectImport, watermarks.js, Generate, AddOns, Media, Movements, AbcNotation, Clips, YouTube, publishing.js, SfxrSounds, ApLlm, Main, testmap.py, DrawingDeskAddOn, ApRouter, Player3dMovements. Under the hard limit; split each only where there's a clean second job, in its area's batch.

## 4. Risks and decisions for the owner

| # | Question | What was found | Recommendation |
|---|---|---|---|
| 1 | **Java packages make a lot public.** OK? | About **445 of 886** package-level members, in **55 of 56** classes, are used from another package (or an add-on). | Accept it: make public only what the compiler asks for. Folders are for finding code; this is one app, not a library. The other choice is splitting files but keeping one package: less churn, but no folders. |
| 2 | **Add-on packages** | 72 add-on Java files say `package pixelstudios;`. Once the core moves, each needs imports. `addon.json` names its class (`pixelstudios.XAddOn`). | Keep add-ons in package `pixelstudios` and only add imports. Their folders organise them; `addon.json` doesn't change. |
| 3 | **Removing an add-on must still compile** | Already true and tested (`addons`, `publishing_addon`, `watermarks_addon`, `autopilot_missing_group`). The core loads add-ons by name only. | Run those groups after every Java batch. No core file may import an add-on class. |
| 4 | **app.js: plain scripts or ES modules?** | One global scope today; add-ons call app.js functions freely; 83 statements run at load time. | **Ordered plain scripts** now. A load-time call may only use what's in earlier files, so start-up calls move to `main.js`. Modules would mean rewriting every add-on: not part of a tidy-up. |
| 5 | **CSS order** | Later rules override earlier ones. | Cut into contiguous pieces in today's order; don't regroup rules by screen in this pass. |
| 6 | **Tests read the source** | 106 places read files as text (about 40 name a page script). `Api.pageVersion` uses app.js's date to offer "reload". | First batch: one test helper that reads "all page scripts in index.html's order"; `pageVersion` takes the newest file under static/. |
| 7 | **Test order and test map** | Some groups only pass in the usual order (`media_details`, `openverse`, `migration` failed in another order today). The map and `make_test_map.py` name files and classes; `MapTracer.java` assumes one package. | Keep the order written out; fix the tracer for sub-packages; rebuild the map after each batch. Fixing the order dependence is a later task. |
| 8 | **Docs naming paths** | `architecture.md`, `testing-and-running.md`, `status.md`, README.md, `agents/main.md`, the 3D player README. | Update in each batch. Old code reviews and history stay as written. |
| 9 | **Other sessions editing the same files** | Several sessions work on this code. | Others pause Pixel Studios code changes while a batch runs. Commit after each batch if the owner agrees (his rule: only when he says), so a bad one is easy to undo. |
| 10 | **Names** | New folder and file names above are proposals. | the owner can change any. |

## 5. Batch order (smallest risk first)

After **every** batch: build with warnings as errors, **160 groups pass, 1 part skipped**, test map rebuilt, studio started on a scratch copy and the touched screens clicked through.

| Batch | What | Why here | Hold |
|---|---|---|---|
| 0 | Baseline run; test helper for page scripts; `pageVersion` fix | makes the rest safe | 160 / 1 skipped |
| 1 | Split the tests and selftest.js | no app code touched | 160 / 1, same group names, same selftest check count |
| 2 | Split style.css | pure cut, same order; compare screenshots | 160 / 1 |
| 3 | Add-on page scripts: voice studio, cover maker, film editor, drawing desk | one add-on at a time | 160 / 1 |
| 4 | Add-on Java: film editor, voice studio, drawing desk; make-body.py | contained | 160 / 1 |
| 5 | Core Java: split the big classes, still one package (Builds → Store → Backup → LocalModels → Voice → Library → Api → Templates → Import) | no visibility changes yet | 160 / 1 after each class |
| 6 | Core Java: move into packages (move + imports + `public` only) | one mechanical step, easy to check | 160 / 1 |
| 7 | app.js into scripts, in 4 parts: helpers and state → pages and Connections → video page and editors → scene rendering and templates | biggest | 160 / 1 after each part; rendered scenes' HTML identical before and after |
| 8 | ps3d.js | renderer depends on it | 160 / 1; a 3D scene renders the same |
| 9 | Agent autopilot (the Auto-pilot session) | after the core has settled | 160 / 1 |
| 10 | Folder READMEs, handover, final full run | | 160 / 1; no file over 500 lines or 40 KB (except vendor and Sculta) |

## 6. Later, queued (not part of the tidy-up): the tests in Java

**Done 2026-12-10** (see testing-and-running.md).

The owner (2026-12-10, relayed by the research session): "queue java tests after the tidy-up - but donot delete the current tests, move them into a new folder /tests/depricated-python-based inside the same folder" (later: spell it **deprecated**). Start only after the last tidy-up batch is committed.

- Rewrite the API tests in Java with no libraries: the JDK's HttpClient for calls, HttpServer for the stand-in sites, and a small runner of our own with groups, `--changed` and the full suite when due.
- Mirror the `tests/areas/` layout in Java.
- Go area by area; each area is proved by running the Python and Java versions against the same studio build before moving on.
- Then move the Python tests, unchanged, into `tests/deprecated-python-based/` (his folder name). Never delete them.
- The test map, the docs and the handover follow.

## Exempt from the size rule (2026-12-10)
Vendored third-party code is left as it came: `vendor/` folders and `3d player/user-accessible-features/sculta prop maker/sculta/` (GPL, pinned version; `edge.js` is 564 lines).
