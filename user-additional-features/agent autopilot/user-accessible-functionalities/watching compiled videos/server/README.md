# Auto-pilot: watching compiled videos

Auto-pilot's `review_video` tool (group "Looking at pictures and videos", 2026-12-14). After a Compile it gathers:

- the studio's checks of the compiled video that need no model (`POST /reels/<id>/final-checks?wait=1`): loudness, voice over music, dead air, black or still picture;
- the warnings the video page listed after the build (words cut off or too small, captions over faces, overlaps), which the page sends with its build report;
- three pictures from each scene (`GET /reels/<id>/final-frames`), shown to the "Looking at pictures" model with the scene's narration, on-screen text and timed voice words, for a verdict per scene.

It changes nothing. It counts its reviews per owner message and stops at Settings → Reviews after a Compile (at least one when Auto-pilot is asked directly), so a fix-and-compile loop always ends.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotVideoReview`: its tool (`AutopilotTools.Part`).

## Depends on

The add-on's `api`, `dao`, `llm`, `tools` packages; the studio's `addons`, `http`, `util`, and its routes `reels/<id>`, `final-checks`, `final-frames`.

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

In the add-on's `test/`: `AutopilotReviewTests.java`.
