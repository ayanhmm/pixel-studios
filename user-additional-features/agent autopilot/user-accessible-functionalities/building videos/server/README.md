# Auto-pilot: building videos

Auto-pilot's "Building videos" tools: build a video (a page job; held back while its warnings say pictures are missing or a scene is left out, unless `anyway`), save a copy of a built video, render one scene, cancel a build, and (2026-12-17) measure a compiled video (`check_built_video`).

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotBuildTools`: its tools are studio routes (`AutopilotTools.RoutePart`), and check_built_video. (2026-12-29) `picture_queues`: the card pictures waiting in each connection's line. (2027-01-01) `voices_plan`, `make_all_voices`, `voices_progress`: Make all voices, over the voice queue. An agent puts all of a video's voices in line with one call and checks progress; it doesn't make them one by one.
- `AutopilotBuiltVideoCheck`: check_built_video (2026-12-17): the studio's final checks of the compiled video plus ffmpeg's measurements, as facts with numbers (length against the project's target, loudness and peak, scene lengths, blank-looking scenes, the sounds the credit doesn't name, voices); no model judges it. With `look`, three pictures of each scene go to the Looking at pictures model.

## Depends on

The add-on's `tools` and `llm` packages; the studio's `http`, `util`, `store` (the video's files), ffmpeg.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotBuild.java`, `AutopilotLimits.java`, `AutopilotEfficiency.java`.
