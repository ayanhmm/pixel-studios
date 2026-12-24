# Step 4 of 4: Check, then compile

## Before compiling

1. **Warnings.** `GET /api/reels/<rid>/warnings`: fix every `must_fix` one (a scene left out, a card with no picture). The others are notes: fix what you can. Auto-pilot's own tools add one kind, `Nothing happens` (2026-12-24): people only stand and talk in that scene, or one gesture is used in three scenes or more. Give the scene an action, unless the stillness is meant. `Cut off by the frame` (2026-12-24, in the page's ⚠ Warnings and Auto-pilot's review): a head, hand or held thing is outside the picture at that second, camera zoom included.
2. **Read it through.** `GET /api/reels/<rid>/export` is the whole video as one document: read the narration in order once. Fix a scene that repeats or jumps.
3. **Cover.** `cover` (the video's shape) and one or two `covers`, the main characters by picture name, a title of at most 6 words ([video-json.md](../video-json.md) → covers).
4. **Credit.** Every sound with a licence, creator or credit line is named in the video's credit.

## Compile

Auto-pilot: `build_video` (a page makes the voices and scenes, then the build queue compiles it). Another agent asks the owner to press Compile on the video's page. **Not** `POST /api/reels/<rid>/build`: that only joins scenes already drawn, so an edited scene stays as it was. Compile (and `?make=all`) redraws only what changed, movements included; don't add `&again=1`, which makes every scene again. Then wait: `GET /api/reels/<rid>/progress` (Auto-pilot: `build_status`) until it says done. Don't ask again and again: when the answer is the same twice, wait longer or tell the owner where it stands.

## After compiling

**Look at it.** `GET /api/reels/<rid>/final-frames?at=1,2,3,4&height=320` is one picture of the compiled video at those seconds, side by side (up to what the route allows; ask again for later seconds). Take one a second and check that somebody's pose changes from one to the next, that no head, hand or held thing is cut off, and that feet stand on the ground.

Measure it before you say it's done (Auto-pilot: `check_built_video`; or `POST /api/reels/<rid>/final-checks?wait=1`): length against the project's target, loudness and peak, each scene's length, blank-looking scenes, sounds the credit doesn't name. Quote those numbers in your report to the owner, and fix what they show before calling it good.
