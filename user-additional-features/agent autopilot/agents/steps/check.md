# Step 4 of 4: Check, then compile

## Before compiling

1. **Warnings.** `GET /api/reels/<rid>/warnings`: fix every `must_fix` one (a scene left out, a card with no picture). The others are notes: fix what you can.
2. **Read it through.** `GET /api/reels/<rid>/export` is the whole video as one document: read the narration in order once. Fix a scene that repeats or jumps.
3. **Cover.** `cover` (the video's shape) and one or two `covers`, the main characters by picture name, a title of at most 6 words ([video-json.md](../video-json.md) → covers).
4. **Credit.** Every sound with a licence, creator or credit line is named in the video's credit.

## Compile

Auto-pilot: `build_video` (a page makes the voices and scenes, then the build queue compiles it). Another agent asks the owner to press Compile on the video's page. Then wait: `GET /api/reels/<rid>/progress` (Auto-pilot: `build_status`) until it says done. Don't ask again and again: when the answer is the same twice, wait longer or tell the owner where it stands.

## After compiling

Measure it before you say it's done (Auto-pilot: `check_built_video`; or `POST /api/reels/<rid>/final-checks?wait=1`): length against the project's target, loudness and peak, each scene's length, blank-looking scenes, sounds the credit doesn't name. Quote those numbers in your report to the owner, and fix what they show before calling it good.
