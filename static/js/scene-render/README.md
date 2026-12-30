# js/scene-render

- `context.js`: a scene's data and motion
- `timing.js`: a member that comes in, goes out or moves off at a moment (a word, an action), and parts of its picture that go or come at one
- `background.js`: background, place, elements
- `characters.js`: switching pictures, characters
- `lip-sync.js`: a talking mouth shaped to each sound (lip sync): `lipSyncAnims` for a drawing's own lip-sync mouths, `lipFallbackAnims` for default shapes made from its open or rest mouth
- `things.js`: things
- `text-and-camera.js`: text, captions, camera
- `html.js`: the scene's CSS and HTML; `SCENE_PART_CLASSES` names its parts for add-ons, and `sceneHtml` takes an add-on's look (a class, CSS on the pictures, a layer above them; 2026-12-27)
- `frame-steps.js`: (2026-12-27) moving in steps of 10 or 15 pictures a second: `frameSteps` snaps an animation's time and keyframes to that grid; an add-on asks for it with `sceneFrames` (`context.js`), captions stay smooth
- `time-marks.js`: (2026-12-30) a scene's named marks (`time_marks`, lists of times an add-on wrote, like a song's beats) as moments `mark:<name>:<n|first|last>` in `ctx.EV`; the moment groups add-ons offer to every menu of moments (`ADDONS[id].momentGroups(marks)`, only `mark:` moments taken); the moments a scene uses that its marks don't have (named in the video's Alerts)
- `blend.js`: no jumps where a movement starts, ends or loops (the 3D player's twin is `PS3D.blend`)
- `moves.js`: movements and poses
