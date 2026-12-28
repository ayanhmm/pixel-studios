// A 3D scene's sounds, run for real (2026-12-28; called by Addons3dTests): when each step's, thing's and effect's sound plays, how long, which loop,
// that a scene made before sounds existed stays quiet, and that a step left as it is plays its movement's own sounds. Made-up pictures and sounds only.
"use strict";
const fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const root = path.join(__dirname, "../../../.."), files = ["static/js/scene-render/context.js", ...["stage-data", "stage-actors", "stage-effects", "stage-sounds"].map((f) => `user-additional-features/3d player/page/stages/${f}.js`)];
const ctx = { console, WD_LIGHTS: {}, wdModern: (w) => w, moveSteps: (m) => (m.movement === "m-dance" ? { steps: [{ duration: 2 }] } : null),
  S: { audio: [{ id: "a-step", name: "TEST footstep", kind: "effect" }, { id: "a-fire", name: "TEST fire crackle", kind: "effect", tags: ["fire"] }, { id: "a-pop", name: "TEST pop", kind: "effect" }, { id: "a-voice", name: "TEST footstep voice", kind: "voice" }],
    images: [{ id: "i-hero", tags: [], moves: { moves: { walk: { sfx: [{ audio: "a-step", when: "each" }] }, wave: { sfx: [{ audio: "a-pop", when: "start" }] } }, custom: [{ movement: "m-dance", sfx: [{ audio: "a-pop", when: "each", every: 1 }] }] } }] } };
vm.createContext(ctx);
for (const f of files) vm.runInContext(fs.readFileSync(path.join(root, f), "utf8"), ctx, { filename: f });
vm.runInContext("this.t = { st3Sounds, st3Clean, st3SoundHints, st3SoundOf }", ctx);
const { st3Sounds, st3Clean, st3SoundHints, st3SoundOf } = ctx.t, same = (a, b, why) => assert.strictEqual(JSON.stringify(a), JSON.stringify(b), why), near = (a, b, why) => assert(Math.abs(a - b) < 0.02, `${why}: ${a} is not ${b}`);
const scene = (more = {}) => ({ world: {}, cast: [{ image: "i-hero", x: 10, z: 10, steps: [] }], shots: [], sounds: true, ...more });
const castOf = (steps, more) => scene({ cast: [{ image: "i-hero", x: 10, z: 10, steps }], ...more });

// a scene made before sounds existed (no "sounds") stays quiet, even with sounds chosen on its steps, and st3Clean doesn't add the switch
const old = { world: {}, cast: [{ image: "i-hero", x: 10, z: 10, steps: [{ do: "wave", sound: { audio: "a-pop" } }] }], shots: [] };
same(st3Sounds(old), [], "an old scene is quiet");
assert(!("sounds" in st3Clean(old)) && !("sound" in st3Clean({ ...old, cast: [{ image: "i-hero", steps: [{ do: "wave" }] }] }).cast[0].steps[0]), "nothing is added to an old scene");
same(st3Clean(old).cast[0].steps[0].sound, { audio: "a-pop" }, "a chosen sound is kept");
assert(st3SoundOf("none") === "none" && st3SoundOf({ audio: "<b>" }) === undefined && st3SoundOf({ audio: "a-pop", volume: 900 }).volume === 300, "a sound is checked");

// a wave left as it is plays its movement's own sound once, at its start; a wave set to "none" plays nothing
let got = st3Sounds(castOf([{ do: "wait", secs: 1 }, { do: "wave" }]));
assert(got.length === 1 && got[0].audio === "a-pop", JSON.stringify(got)); near(got[0].at, 1, "the wave's sound comes when it starts");
same(st3Sounds(castOf([{ do: "wave", sound: "none" }])), [], "none is silent");

// a walk left as it is: its picture's footstep on each step (0.55 s a step), all through the walk (12 blocks at 2.4 a second + 0.25 s = 5.25 s)
got = st3Sounds(castOf([{ do: "walk", x: 22, z: 10 }]));
assert(got.length === Math.floor(5.25 / 0.55) && got.every((x) => x.audio === "a-step"), `${got.length} footsteps`); near(got[1].at, 0.55, "the second footstep");
// the same walk with a chosen sound: one loop for the whole walk, not a copy on each step
got = st3Sounds(castOf([{ do: "walk", x: 22, z: 10, sound: { audio: "a-fire", volume: 50 } }]));
assert(got.length === 1 && got[0].loop && got[0].volume === 50, JSON.stringify(got)); near(got[0].secs, 5.25, "it loops as long as the walk");

// "Do a movement": the movement's own sounds (each time it repeats: 2 s each, for the 6 s it lasts), or another sound instead, played once
got = st3Sounds(castOf([{ do: "move", movement: "m-dance", secs: 6 }]));
same(got.map((x) => x.at), [0, 2, 4], JSON.stringify(got));
got = st3Sounds(castOf([{ do: "move", movement: "m-dance", secs: 6, sound: { audio: "a-pop" } }]));
assert(got.length === 1 && !got[0].loop && got[0].secs === 6, JSON.stringify(got));
// a built-in step with no movement of its own: quiet unless a sound is chosen (it plays once, cut at its end but never under a second)
same(st3Sounds(castOf([{ do: "jump" }])), [], "a jump is quiet");
got = st3Sounds(castOf([{ do: "jump", sound: { audio: "a-pop" } }])); near(got[0].secs, 1, "a short step's sound lasts at least a second");

// fire: one loop from its start to its end; one that lasts to the end of the scene loops until then; a burst plays once
got = st3Sounds(scene({ effects: [{ kind: "fire", x: 5, z: 5, start: 2, secs: 4, sound: { audio: "a-fire" } }] }), { D: 10 });
assert(got.length === 1 && got[0].loop, JSON.stringify(got)); near(got[0].at, 2, "fire starts"); near(got[0].secs, 4, "fire lasts");
got = st3Sounds(scene({ effects: [{ kind: "fire", x: 5, z: 5, start: 1, sound: { audio: "a-fire" } }] }), { D: 8 }); near(got[0].secs, 7, "fire to the end");
got = st3Sounds(scene({ effects: [{ kind: "burst", x: 5, z: 5, start: 1, sound: { audio: "a-pop" } }] }), { D: 8 }); assert(!got[0].loop, "a burst plays once");
// a thing that goes somewhere loops while it goes (10 blocks at 2.4 + 0.3 s)
got = st3Sounds(scene({ props: [{ image: "i-cart", x: 0, z: 0, steps: [{ do: "go", x: 10, z: 0, sound: { audio: "a-fire" } }] }] }));
assert(got[0].loop, JSON.stringify(got)); near(got[0].secs, 10 / 2.4 + 0.3, "it loops while it goes");

// on a word: when it is said
got = st3Sounds(castOf([{ do: "wave", word: "hello", sound: { audio: "a-pop" } }]), { said: [{ word: "Say", start: 0.2, end: 0.5 }, { word: "hello", start: 1.4, end: 1.9 }] }); near(got[0].at, 1.4, "on its word");
// a background kept from the scene before (from): what was gone is left out, and a loop playing then goes on from where it was
got = st3Sounds(scene({ effects: [{ kind: "fire", x: 5, z: 5, start: 1, secs: 6, sound: { audio: "a-fire" } }, { kind: "burst", x: 5, z: 5, start: 0.5, sound: { audio: "a-pop" } }] }), { from: 3, D: 10 });
assert(got.length === 1 && got[0].at === 0, JSON.stringify(got)); near(got[0].skip, 2, "the fire was 2 s in"); near(got[0].secs, 4, "and has 4 s left");
// a sound that isn't in the library is left out
same(st3Sounds(castOf([{ do: "jump", sound: { audio: "a-gone" } }])), []);
// suggestions: only sounds (never a voice), best first, and nothing is picked for you
const hints = st3SoundHints("fire").map((a) => a.id), steps = st3SoundHints("walk").map((a) => a.id);
assert(hints[0] === "a-fire" && steps.includes("a-step") && !steps.includes("a-voice"), `${hints} / ${steps}`);
assert(!("sound" in st3Clean(castOf([{ do: "walk", x: 2, z: 2 }])).cast[0].steps[0]), "a new walk keeps its movement's sound (no sound chosen)");
console.log("3D scene sounds: all good");
