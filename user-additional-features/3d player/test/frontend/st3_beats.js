// "On a beat" in 3D, run for real (2026-12-30; called by Addons3dTests): a step, a thing's step, an effect, a shot and a wobble start on one of the scene's
// named marks (the core's, static/js/scene-render/time-marks.js), a beat the scene doesn't have leaves it to follow the one before, a scene made before
// beats existed plays exactly as it did, the voice tab brings a video's marks and its music from where it is then, and a walk that can't make its beat
// says so. Made-up scenes only; nothing here names whatever wrote the marks.
"use strict";
const fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const root = path.join(__dirname, "../../../.."), files = ["static/js/scene-render/context.js", "static/js/scene-render/time-marks.js",
  ...["stage-data", "stage-actors", "stage-effects", "stage-sounds"].map((f) => `user-additional-features/3d player/page/stages/${f}.js`), "user-additional-features/3d player/user-accessible-features/3d scenes/page/voice-fit.js"];
const ctx = { console, WD_LIGHTS: {}, WD_FLIGHTS: { orbit: "Slow orbit" }, wdModern: (w) => w, moveSteps: () => null, p3Action: () => [], poImageUrl: () => "", esc: (s) => String(s), sc3Secs: (s) => `${Math.round(s * 10) / 10} s`,
  sceneSecs: (c) => Number(c.length) || 5, audUrl: (a) => `/user-data/${a.file}`,
  S: { audio: [{ id: "a-song", kind: "music", file: "audio/song.mp3" }, { id: "a-pop", kind: "effect" }, { id: "a-voice", kind: "voice" }], images: [{ id: "i-hero", model: "m/hero.glb", name: "Hero", tags: [] }, { id: "i-box", model: "m/box.glb", name: "Box" }] } };
vm.createContext(ctx);
for (const f of files) vm.runInContext(fs.readFileSync(path.join(root, f), "utf8"), ctx, { filename: f });
vm.runInContext("this.t = { st3Play, st3Clean, st3Sounds, st3CueOf, sc3VoiceOf, sc3BeatWarnings, sc3Fit }", ctx);
const { st3Play, st3Clean, st3Sounds, st3CueOf, sc3VoiceOf, sc3BeatWarnings } = ctx.t, same = (a, b, why) => assert.strictEqual(JSON.stringify(a), JSON.stringify(b), why), near = (a, b, why) => assert(Math.abs(a - b) < 0.02, `${why}: ${a} is not ${b}`);
const marks = { beats: { label: "Beats", times: [0.5, 1, 1.5, 2, 2.5] }, "strong-beats": { label: "Strong beats", times: [0.5, 2.5] } };
const cam = { pos: [10, 5, 30], look: [10, 1, 10], fov: 40 };
const scene = { world: {}, cast: [{ image: "i-hero", x: 10, z: 10, steps: [{ do: "wave", secs: 1 }, { do: "nod", secs: 1, beat: "mark:beats:3" }, { do: "wave", secs: 1, beat: "mark:beats:9" }] }],
  props: [{ image: "i-box", x: 4, z: 4, wobble: { how: "gentle", beat: "mark:strong-beats:last" }, steps: [{ do: "spin", secs: 1, beat: "mark:beats:first" }] }],
  effects: [{ kind: "fire", x: 5, z: 5, beat: "mark:beats:last" }], shots: [{ secs: 1, from: cam }, { secs: 1, from: cam, beat: "mark:strong-beats:1" }] };

// kept as sent, and a beat wins over a word (the desk keeps one of the two); anything that isn't a mark is left out
same(st3CueOf({ beat: "mark:beats:2", word: "hi" }, "hi"), { beat: "mark:beats:2" }, "a beat wins");
same(st3CueOf({ beat: "beats:2" }, "hi"), { word: "hi" }, "a beat that isn't a mark is left out");
const clean = st3Clean(scene);
assert(clean.cast[0].steps[1].beat === "mark:beats:3" && clean.props[0].steps[0].beat === "mark:beats:first" && clean.props[0].wobble.beat === "mark:strong-beats:last" && clean.effects[0].beat === "mark:beats:last" && clean.shots[1].beat === "mark:strong-beats:1", JSON.stringify(clean));
same(st3Clean(clean), clean, "cleaning twice changes nothing");

// played with the marks: each starts on its beat; the player gets plain times and no beat
const play = st3Play(scene, { marks });
near(play.cast[0].steps[1].at, 2, "the nod starts on beat 4"); assert(!("at" in play.cast[0].steps[2]), "a beat the scene doesn't have: it follows the one before");
near(play.props[0].steps[0].at, 0.5, "the spin on the first beat"); near(play.props[0].wobble.at, 2.5, "the wobble on the last strong beat");
near(play.effects[0].at, 2.5, "the fire on the last beat"); near(play.shots[1].at, 2.5, "the cut on strong beat 2");
assert(!JSON.stringify(play).includes("mark:"), "the player sees times only");
// without marks (a template, or the marks gone): everything follows the one before, as a word that isn't said does
const bare = st3Play(scene);
assert(!("at" in bare.cast[0].steps[1]) && !("at" in bare.shots[1]) && bare.props[0].wobble.at === 0, JSON.stringify(bare.cast[0].steps));
// a scene made before beats existed plays exactly as before, marks or not
const old = { world: {}, cast: [{ image: "i-hero", x: 10, z: 10, steps: [{ do: "wave", secs: 1 }, { do: "nod", secs: 1, word: "hello" }] }], shots: [{ secs: 1, from: cam }] };
same(st3Play(old, { said: [{ word: "hello", start: 1.2, end: 1.6 }], marks }), st3Play(old, { said: [{ word: "hello", start: 1.2, end: 1.6 }] }), "an old scene is untouched by marks");

// its sounds follow the beat too
const heard = st3Sounds({ ...scene, sounds: true, cast: [{ image: "i-hero", x: 10, z: 10, steps: [{ do: "wait", secs: 0.2 }, { do: "wave", secs: 1, beat: "mark:beats:2", sound: { audio: "a-pop" } }] }], props: [], effects: [] }, { marks });
assert(heard.length === 1, JSON.stringify(heard)); near(heard[0].at, 1.5, "the wave's sound on beat 3");

// the voice tab: a video's marks over the scenes that keep the background, in their seconds, and its music from where it is then
const r = { clips: [{ id: "s1", length: 4 }, { id: "s2", length: 3, voice: { words: [{ word: "go", start: 0.2, end: 0.5 }], file: "v/2.mp3" }, time_marks: { beats: { label: "Beats", times: [0, 1, 2] } } },
  { id: "s3", length: 3, bg: { same: true }, time_marks: { beats: { label: "Beats", times: [0.5, 1.5] } } }, { id: "s4", length: 2 }],
  audio: { tracks: [{ id: "a-song", start: 0, offset: 0.25 }, { id: "a-voice" }, { id: "a-pop", start: 1 }] } };
const v = sc3VoiceOf(r, r.clips[1]);
same(v.marks.beats.times, [0, 1, 2, 3.5, 4.5], "marks of both scenes, in the 3D scene's seconds"); near(v.length, 6, "two scenes long");
const song = v.voices.find((x) => x.url.endsWith("song.mp3"));
assert(song && song.at === 0 && Math.abs(song.skip - 4.25) < 0.01 && v.voices.length === 2, JSON.stringify(v.voices));   // 4 s of the video gone, from 0.25 s into the song; voices and sound effects aren't music

// a walk that can't make the beat after it says so
const stage = { plans: new Map([["c1", { steps: [{ t0: 0, t1: 2 }, { t0: 2, t1: 3 }], walks: [{ i: 0, walk: { secs: 3 } }] }]]) };
same(sc3BeatWarnings(stage, { cast: [{ id: "c1", steps: [{ do: "walk", x: 1, z: 1 }, { do: "wave", secs: 1, beat: "mark:beats:3" }] }] }, marks).map((w) => [w.i, w.text]), [[0, "This walk needs 3 s, but the beat comes after 2 s."]], "the walk is too long");
const short = { plans: new Map([["c1", { steps: [{ t0: 0, t1: 2 }, { t0: 2, t1: 3 }], walks: [{ i: 0, walk: { secs: 2 } }] }]]) };
same(sc3BeatWarnings(short, { cast: [{ id: "c1", steps: [{ do: "walk", x: 1, z: 1 }, { do: "wave", secs: 1, beat: "mark:beats:5" }] }] }, marks), [], "a walk that fits says nothing");
console.log("st3_beats: all passed");
