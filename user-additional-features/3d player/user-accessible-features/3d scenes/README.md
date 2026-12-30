# 3D scene maker

Workshop → 3D scenes: a town, your 3D characters in it with steps (walk, talk, wave, sit, point, jump, a feeling, a movement…), things that move by themselves, effects (fire, confetti…), and the camera's shots with cuts between them. Shown in the Video library (tab 3D scenes; kept as a picture that carries the scene), and used as a scene's background (a video's scene → **BG** → 3D scene). One 3D scene is one place; a video can use several.

| Part | What it is |
|---|---|
| `page/3d-scenes.js` | the Workshop page and the registration (`ADDONS["3d-scenes"]`: `build` opens the desk, `make` makes one from a plan) |
| `page/scene-desk.js` | the desk: the picture, ▶, the strip of shots, Undo and Redo, saving |
| `page/desk-town.js`, `desk-cast.js`, `desk-things.js`, `desk-camera.js`, `desk-voice.js` | its tabs |
| `page/desk-ready.js` | the Ready scenes tab: whole little scenes to start from, each a plan in words |
| `page/desk-movers.js` | a thing's own steps, inside the Things tab |
| `page/desk-effects.js` | the Effects tab |
| `page/desk-sounds.js` | (2026-12-28) the Sound box on each step and effect, the Sounds switch by ▶, and the desk's preview playing them with the voice |
| `page/voice-fit.js` | steps and shots stretched to a voice's own word times |
| `page/shot-checks.js` | shots that may look wrong, and the button that films them again |
| `page/desk-parts.js` | the ready towns, the plan from above, moving the camera by hand, small form pieces |
| `page/framing.js` | ready views (close-up, half, full…), worked out from where somebody stands and what is in the way |
| `page/scene-plan.js` | one made from a plan in words, without the desk (Auto-pilot) |
| `catalog/scene-catalog.json` | the words a plan may use (a page check keeps it equal to the page) |

It has no server part: the 3D player keeps and plays them (`3d player/page/stages/`, `POST /api/3d-player/stage`). The lands come from the Blocky and the smooth World maker; without one, its towns aren't offered.

**Light rays and wobble** (2026-12-27, off at first): Camera → film style has Light rays (a shot's `rays`); Things has Wobble (a thing's `wobble: {how, at | word}`), drawn by `3d player/page/stages/stage-props.js`.
**Corner shading** (2026-12-28, off at first): Camera → film style has Corner shading (a shot's `shade`: soft or strong), drawn by `3d player/page/stages/stage-lens.js` from the depth it already keeps.
**On a beat** (2026-12-30): beside each "Starts on the word" there is an "On a beat" choice, shown when the scenes that keep this background have named marks (a video cut to a song). A step, a thing's step, an effect, a shot or a wobble keeps `beat: "mark:<list>:<n|first|last>"` in place of a word; without the mark it follows the step before. The Voice tab ("Change it with this voice") brings the marks and the video's music from where the scene starts; a walk too long for the beat after it says "This walk needs 3 s, but the beat comes after 2 s." The player reads the core's marks only (`stage-data.js`: `st3Marks`, `st3CueAt`); checked by `test/frontend/st3_beats.js`.
