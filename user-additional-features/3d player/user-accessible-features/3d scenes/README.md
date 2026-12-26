# 3D scene maker

Workshop → 3D scenes: a town, your 3D characters in it with steps (walk to a spot, talk, wave, nod, turn, a feeling, a movement), and the camera's shots with cuts between them. Saved to the library's Images, and used as a scene's background (Template editor → Backgrounds → This scene's → 3D scene). One 3D scene is one place; a video can use several.

| Part | What it is |
|---|---|
| `page/3d-scenes.js` | the Workshop page and the registration (`ADDONS["3d-scenes"]`: `build` opens the desk, `make` makes one from a plan) |
| `page/scene-desk.js` | the desk: the picture, ▶, the strip of shots, saving |
| `page/desk-town.js`, `desk-cast.js`, `desk-things.js`, `desk-camera.js`, `desk-voice.js` | its five tabs |
| `page/voice-fit.js` | steps and shots stretched to a voice's own word times |
| `page/shot-checks.js` | shots that may look wrong, and the button that films them again |
| `page/desk-parts.js` | the ready towns, the plan from above, moving the camera by hand, small form pieces |
| `page/framing.js` | ready views (close-up, half, full…), worked out from where somebody stands and what is in the way |
| `page/scene-plan.js` | one made from a plan in words, without the desk (Auto-pilot) |
| `catalog/scene-catalog.json` | the words a plan may use (a page check keeps it equal to the page) |

It has no server part: the 3D player keeps and plays them (`3d player/page/stages/`, `POST /api/3d-player/stage`). The lands come from the Blocky and the smooth World maker; without one, its towns aren't offered.
