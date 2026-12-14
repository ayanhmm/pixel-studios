# Java packages: regrouping plan (2026-12-10, not started, waiting for the owner's yes)

The owner: "the java backend is still mostly not properly organised in packages, look into that; also check if similar issue is present elsewhere in the codebase".

## What I found

| Part | Folders | Java packages | Problem |
|---|---|---|---|
| Core server `src/main/java/pixelstudios/` | 93 files in one folder, plus util, config, instructions, store/backup (13 files) | 93 files in `pixelstudios` | Not grouped by use at all. The tidy-up split big files but left them side by side. |
| Add-ons `user-additional-features/*/server/` | 93 files, in good use-case folders (film editor/server/export, agent autopilot/server/chat…) | **All 93 say `package pixelstudios;`** | The folders look organised, but Java sees one flat package shared with the core. Any add-on can reach any core detail, so add-ons aren't really separate. |
| Java tests `tests/` | areas/…, helpers, runner | `areas.addons`, `helpers`, `runner.map`… | Fine. Only two loose tool files sit at the top: `tests/MapTracer.java` and `tests/p3_plan.js`. |
| Page scripts `static/js/` | 19 folders by use | n/a | Fine. |
| Styles `static/styles/` | 9 flat files | n/a | Named by what happened to fit together when split ("tabs-voice-reviews", "ideas-and-common", "crop-and-defaults"), not by use. Small issue. |

File sizes are all within the rule (largest core file 463 lines; add-on `MusicBeds.java` 469).

## Proposed core packages (one folder each, README in each)

- `pixelstudios.app`: Main, StudioRoutes, Api, ApiState, Watcher
- `pixelstudios.store` (+ existing `store.backup`): Store, StoreChanges, StoreFiles, StoreLoader, StoreSaves, Bin
- `pixelstudios.projects`: ProjectRoutes, ProjectChecks, ProjectVoices, ToProject
- `pixelstudios.imports`: Import, ImportExport, ImportFiles, ImportFileSteps, ImportIssues, ImportPictureSteps, ImportRefs, ImportRun, ImportSceneRefSteps, ImportSceneSteps, ImportSoundSteps, ImportVideoSteps, ProjectImport
- `pixelstudios.templates`: Templates, TemplateRoutes, TemplateLayerChecks, TemplateMembers, TemplateNeeds, TemplateScene, TemplateSettingsChecks, TemplateSpec
- `pixelstudios.scenes`: Scenes, SceneElementFields, SceneRenderer, Layout, Overlaps, Facing, Aspects, Transparency, Cutout
- `pixelstudios.videos`: Videos, Builder, BuildPlan, Builds, Progress, Captions, AudioMix, Clips, ClipNames, ReelRoutes
- `pixelstudios.voices`: Voice, VoiceEffects, VoiceLines, VoiceMaker, VoiceMore, VoiceRetime, VoiceTiming, OwnVoice, SpeechAlign
- `pixelstudios.catalog`: Media, MediaDetails, MediaStore, MediaRoutes, Images, Cards, CardLibrary, Library, LibraryRigs, Variants, Poses, Movements, SavedAnimations, Brand
- `pixelstudios.ai`: Generate, Model, ModelRunner, ModelTests, LocalModels, Ideas, Story, Reviews, Scores
- `pixelstudios.connections`: Accounts, Posts, Sites, SiteRoutes
- `pixelstudios.addons`: AddOns, Extras (the add-on loader and the interfaces add-ons implement)

Exact homes are checked against who-calls-whom before each move; a file that mostly serves another group goes there.

## Proposed add-on packages

Each add-on gets its own package under `pixelstudios.addons.<name>`, e.g. `pixelstudios.addons.filmeditor.export`, `pixelstudios.addons.autopilot.chat`, `pixelstudios.addons.openapis.openverse.pictures`. The `"server"` class name in each addon.json changes to match. Add-ons may use only the core's public parts; the core reaches add-ons only through the interfaces in `pixelstudios.addons` (as it already does, e.g. `Watermarks`, `Platform`).

## Cost and risk

- Java needs `public` on every class and method used across packages. 67 of the 93 core classes are package-private today, so this is mostly adding `public` and imports, with no behaviour change.
- The per-method test map is keyed by class names, so it is rebuilt after the move.
- Runtime class loading by name (`Class.forName` from addon.json) means a wrong name only fails when the add-on loads: every add-on is loaded in the check after each batch.

## Order (batches, each checked with a -Werror compile, the full test suite, and an add-on load check on a scratch copy)

1. Wait until the Java tests are finished and are the main suite, so they prove nothing changed.
2. Pause the other sessions' code changes (as in the tidy-up).
3. Core, one package per batch, smallest-risk first (connections, voices, templates, imports, scenes, videos, catalog, ai, projects, store, app).
4. Add-ons, one add-on per batch, with its addon.json.
5. Styles renamed/split by use; move `tests/MapTracer.java` and `tests/p3_plan.js` into `tests/runner/` and `tests/helpers/`.
6. Live restart, browser check, handover and preferences notes. Commits only when the owner asks.

## Done 2026-12-10
All of it, with `Layout` → store; `Model`, `Media`, `Extras` → videos; `Aspects`, `Cutout` → catalog. 161 test groups pass. Not committed yet.
