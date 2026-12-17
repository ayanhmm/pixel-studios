# Step 3 of 4: Scenes, one at a time

Add the scenes in story order, **one per call**, and read the answer before the next. The answer to this step's route carries the story so far (the last scenes' narration) so the next scene follows on from it.

## Adding one scene

- **Append import (best):** `POST /api/reels/<rid>/import {doc: {scenes: [one scene]}, mode: "append", apply: true}` (check first with `apply: false`: it lists issues and their default fixes). The scene is written as in a whole document ([video-json.md](../video-json.md) → *A complete video document*).
- **Or one route:** `POST /api/reels/<rid>/clips {prompt}`, then change it (`POST …/clips/<cid>` with narration, on-screen text, template, images, cast, sfx). Auto-pilot: `add_scene`, then `change_scene`.

## Each scene has

1. `prompt` (what's shown) and `description` (the scene's job: "Hook: the claim in two seconds").
2. `lines`: the narration in short lines `{text, emotion, intensity 0–1, speed, pause_after}`, and `narration` = the lines joined.
3. `template` that fits it, with its changes only where the scene needs them ([templates.md](../templates.md)).
4. `images`: place, characters, things, **by card id** from step 1 (the step's answer lists them).
5. `cast`: one entry per character, in the same order; only the one speaking `talks`; the others react (a pose, a nod); `moves` from the movements list.
6. `sfx` from step 2 where a sound helps; `voice_pick` when the project has several voices.

## Keep it a story

- Read the story so far first. The new scene follows the last one: no repeated line, no jump the viewer can't follow.
- The first scene hooks in two seconds; the last one ends on the point, not a summary of everything.
- After each scene, read its warnings (in the answer, or `GET /api/reels/<rid>/warnings`) and fix a MUST FIX one before the next scene.

## Done when

Every scene of the story is in. Then ask `steps/check`.
