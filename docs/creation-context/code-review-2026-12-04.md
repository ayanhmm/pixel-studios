# Code review: Pixel Studios, uncommitted 3D changes (2026-12-04)

## Outcome (2026-12-04)
The owner: "skip 1, fix all others". **Fixed:** 2–9, and one more found while checking 2: the 3D player skipped a key value that was left out instead of taking it as 0, so a 3D movement made or duplicated in the form could stand still or move differently. **Skipped:** 1 (the age limit stays 18).

## Summary
The uncommitted work (swing and twist in the form, 25 new 3D movements, the grown-up parts rule, the rebuilt pretty walk and the preview loop) passes every test, but has two problems worth fixing before a commit: the age limit lets through a body that is still half child-shaped, and two of the new movements can't be duplicated. The preview change made for the pretty walk also broke two kinds of preview. Nothing here loses or damages data.

| Severity | Count |
|---|---|
| Critical | 0 |
| High | 2 |
| Medium | 4 |
| Low | 3 |

**Baseline:** `python3 tests/api_test.py` on a copy: 102 of 102 pass.
**Reviewed:** the uncommitted changes since `c664e83`: `3d player/server/Player3dMovements.java`, `3d player/page/ps3d.js` and `3d-player.js` (changed parts), `static/app.js` and `style.css` (changed parts), the new test lines and doc lines. Reviewed by the author of the changes; no second reader. **Not reviewed:** the rest of the studio; a rendered video; downloaded models (only made-up part lists).
**Checked by hand:** on a scratch studio: duplicating all 49 3D movements through the API; the player's step plan for the preview and walk-in cases below.

## Findings

### 1. At 18 the body is still half child-shaped, yet the grown-up movements play (High, Confirmed by the code)
**Where:** `3d player/page/ps3d.js:128`; `3d characters/tools/make-body.py:87`, `:99-104`
**Problem:** the rule allows age 18 and up, but the builder only reaches the fully adult body shape at age 25.
**What goes wrong:** a character built at 18 is shaped as 50% MakeHuman "child" (age 11) and 50% "young" (25); at 21 still 29% child. Pec bounce, pelvic bounce and pretty walk play on it.
**Evidence:** `AGES = [(1, "baby"), (11, "child"), (25, "young"), (90, "old")]`, blended linearly.
**Fix:** require age 25 or more (the builder's default), in the player, the menus, the test and the docs. The owner's four characters (25, 28, 34, 59) still qualify.

### 2. Pretty walk and Crouch can't be duplicated (High, Confirmed)
**Where:** `3d player/server/Player3dMovements.java:180`, `:196` (`prettyWalk()`); `src/main/java/pixelstudios/Movements.java:235`
**Problem:** a movement of your own may have 12 steps at most; these have 13 and 19.
**What goes wrong:** ⧉ Duplicate to change → Add to the catalog answers "steps must be a list of 1 to 12 {part, kind}". The How to tells people to change a built-in this way.
**Evidence:** all 49 3D movements duplicated through the API: 47 saved, these 2 refused.
**Fix:** raise the limit to 24 (server, docs, test).

### 3. Walking in with a movement that touches the body: the character slides in (Medium, Confirmed)
**Where:** `3d player/page/3d-player.js:76`
**Problem:** any movement with a "body" step counts as "its own walk", so the built-in walk is dropped.
**What goes wrong:** a cast member with Punch or Cheer glides in with no leg movement; with Dance, Crouch, Kneel or Kick the legs do that movement instead of walking. (Cheer and Jump did this before; the new movements add more cases.)
**Evidence:** the plan for a walk-in has no built-in walk for dance, punch, crouch, kneel, kick, cheer; punch and cheer have no leg steps at all.
**Fix:** mark the movements that really are walks (walk, run, pretty walk) and drop the built-in walk only for those.

### 4. Preview: "When not talking" movements never show (Medium, Confirmed; introduced with the preview loop change)
**Where:** `3d player/page/3d-player.js:137-141`
**Problem:** the talking now repeats for 450 rounds, so "after the talking" starts about an hour in.
**What goes wrong:** set a movement to When not talking: the preview never plays it. The step's start was 3599 s.
**Fix:** plan "still" movements against the first round of talking, and start the preview over when one is present.

### 5. Preview: a movement with a time window shows only once (Medium, Confirmed; same change)
**Where:** `3d player/page/3d-player.js:141`
**Problem:** the preview starts over only when something ends before 7 s.
**What goes wrong:** a movement from 1 s to 9 s plays once and the preview then shows nothing of it again.
**Fix:** start over after the latest window ends (its end plus a second, at least 8 s).

### 6. The new face movements can't be added to some downloaded models that could play them (Medium, Confirmed)
**Where:** `3d player/server/Player3dMovements.java:158-166`; `3d-player.js:107` (`p3Parts`)
**Problem:** each face movement also lists small face shapes only built characters have, and adding from the catalog requires every listed part.
**What goes wrong:** a model with its own smile / blink shapes is not offered Smile, Angry, Surprised or Worried, though the description says such a face is enough.
**Fix:** ignore `f-` parts when deciding whether a movement fits, if it also has a part the picture does have.

### 7. A drawn (2D) movement's part list now suggests 3D-only parts (Low, Confirmed)
**Where:** `static/app.js:3924` (`moveWords`)
**Problem:** the suggestions include every part of both types.
**What goes wrong:** typing a part for a drawn movement offers 51 face-shape, toe, chest, seat and pelvis names that do nothing there.
**Fix:** offer only the parts of the movement's own type.

### 8. Sounds ignore what actually moves (Low, Confirmed by the code)
**Where:** `3d player/page/3d-player.js:73`, `:76`, `:89`
**Problem:** sounds are planned whether or not the player will skip the steps.
**What goes wrong:** a child assigned a grown-up movement by a template's cast stays still but its sound plays; an adult doing the pretty walk as the way in also plays the built-in walk's sounds.
**Fix:** pass the model's age to the plan and leave out the sounds of skipped steps.

### 9. The age rule has no real test (Low, Confirmed)
**Where:** `tests/api_test.py` (the 3D player checks)
**Problem:** the test only looks for text inside `ps3d.js`.
**What goes wrong:** a change could break the rule while the text stays and all tests pass. It was checked by hand on a child build.
**Fix:** run `PS3D.grownUp` and the planning function against child and adult specs in a small script test (Node is available), skipped if absent.

## Done well
- The age rule is enforced where frames are drawn, so previews, scenes and renders all obey it, and menus agree.
- Whole-movement skipping, with the ordinary walk kept for a child's walk-in.
- The pretty walk is built from whole waves, so its loop has no seam by construction.

## Checked and dropped
2 candidates: swing / twist values surviving a change of a new draft from 3D to 2D (no way found for it to matter); new built-in names clashing with the owner's own 37 movements (none clash).
