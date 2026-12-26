// The movement maker's own kinds, run for real (called by src/test/run.sh, group movement_maker): raise a hand, wave, point,
// nod or shake, clap, bow, sit, turn, shrug, reach and pose it yourself. Every setting must give an ordinary 3D movement the
// studio takes, that starts at rest and ends at rest or holds, and bends the right way (the signs were checked on a built
// character by drawing it).
import fs from "fs"; import path from "path"; import vm from "vm"; import assert from "assert"; import { fileURLToPath } from "url";
const here = path.dirname(fileURLToPath(import.meta.url)), page = path.join(here, "../../page");
const ctx = { console }; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(page, "../../../../..", "static/js/ui/setting-rows.js"), "utf8"), ctx, { filename: "setting-rows.js" });
vm.runInContext(fs.readFileSync(path.join(page, "../../../page/key-moments.js"), "utf8"), ctx, { filename: "key-moments.js" });
for (const f of ["gesture-poses", "gesture-kinds", "pose-yourself"]) vm.runInContext(fs.readFileSync(path.join(page, `${f}.js`), "utf8"), ctx, { filename: `${f}.js` });
vm.runInContext("this.t = { P3G_KINDS, P3P_PARTS, p3gMake, p3gValues, p3pClean }", ctx);
const { P3G_KINDS, P3P_PARTS, p3gMake, p3gValues, p3pClean } = ctx.t;
const plain = (x) => JSON.parse(JSON.stringify(x));
const make = (kind, values, has) => plain(p3gMake(kind, values, has));

assert.deepStrictEqual(Object.keys(P3G_KINDS), ["raise", "wave", "point", "nod", "clap", "bow", "sit", "turn", "shrug", "reach", "pose"], "the eleven kinds");
const SOME = [{ part: "arm-l", deg: [40, 180] }, { part: "body", deg: [0, 360], y: [0, 20] }, { part: "head", twist: [-30, 30] }];

/** What the studio's server takes (Movements.stepsError), and nothing that jumps by itself. */
function valid(m, what) {
  assert(m.steps.length >= 1 && m.steps.length <= 24, what + ": " + m.steps.length + " steps");
  for (const s of m.steps) {
    const w = what + " " + s.part;
    assert(/^[a-z][a-z0-9-]{0,30}$/.test(s.part) && s.kind === "keys" && s.duration >= 0.1 && s.duration <= 20, w + " " + s.duration);
    assert(Object.keys(s).every((k) => ["part", "kind", "duration", "keys", "hold"].includes(k)), w);
    assert(s.keys.length >= 2 && s.keys.length <= 16, w + ": " + s.keys.length + " keys");
    assert(s.keys[0].at === 0 && s.keys.at(-1).at === 1, w + " covers its whole time");
    let last = -1;
    for (const k of s.keys) {
      assert(k.at > last, w + " keys in order"); last = k.at;
      assert(Object.keys(k).every((f) => ["at", "deg", "swing", "twist", "x", "y", "ease"].includes(f)), w);
      for (const f of ["deg", "swing", "twist"]) assert(k[f] === undefined || Math.abs(k[f]) <= 360, w + " " + f + " " + k[f]);
      for (const f of ["x", "y"]) assert(k[f] === undefined || Math.abs(k[f]) <= 100, w + " " + f);
    }
    const rest = (k) => ["deg", "swing", "twist", "x", "y"].every((f) => !k[f]);
    assert(!!s.hold === m.held, w + " held");
    if (!m.loops) assert(rest(s.keys[0]), w + " starts at rest");
    if (!m.loops && !m.held) assert(rest(s.keys.at(-1)), w + " comes back to rest");
    if (m.loops) assert(["deg", "swing", "twist", "x", "y"].every((f) => (s.keys[0][f] || 0) === (s.keys.at(-1)[f] || 0)), w + " loops without a seam");
  }
}
let made = 0;
for (const [kind, t] of Object.entries(P3G_KINDS)) {
  const variants = [{}];
  for (const p of t.params) variants.push(...(p.options ? p.options.map((o) => ({ [p.key]: o })) : [{ [p.key]: p.min }, { [p.key]: p.max }]));
  for (const v of variants) { valid(make(kind, kind === "pose" ? { ...v, parts: SOME } : v), kind + " " + JSON.stringify(v)); made++; }
}

const step = (m, part) => m.steps.find((s) => s.part === part);
const most = (m, part, f) => (step(m, part)?.keys || []).reduce((a, k) => (Math.abs(k[f] || 0) > Math.abs(a) ? k[f] : a), 0);
const parts = (m) => m.steps.map((s) => s.part);
// raise: its right hand is on the screen's left ("-l"); the arm goes up forwards (swing minus); keep it up holds
let m = make("raise", { hand: "right" });
assert(parts(m).every((p) => p.endsWith("-l")) && most(m, "arm-l", "swing") < -100 && !m.held, JSON.stringify(parts(m)));
assert(parts(make("raise", { hand: "left" })).every((p) => p.endsWith("-r")) && parts(make("raise", { hand: "both" })).length === 6);
m = make("raise", { then: "keep" });
assert(m.held && m.steps.every((s) => s.hold) && m.steps.find((s) => s.part === "arm-l").keys.at(-1).swing < -100, "kept up");
assert(Math.abs(most(make("raise", { high: 0 }), "arm-l", "swing")) < 20, "low stays low");
// wave: as many waves as asked, faster is shorter
const turns = (n) => step(make("wave", { times: n }), "forearm-l").keys.length;
assert(turns(6) - turns(1) === 10 && make("wave", { speed: 2 }).seconds < make("wave", { speed: 0.5 }).seconds);
// point: the screen's side chooses the arm; the index finger stays straight while the others curl
m = make("point", { way: "left" });
assert(parts(m).includes("arm-l") && !parts(m).includes("arm-r") && most(m, "middle-l", "deg") > 60 && !parts(m).includes("index-l"), parts(m).join());
assert(parts(make("point", { way: "right" })).includes("arm-r") && most(make("point", { way: "forward" }), "arm-l", "swing") < -40 && most(make("point", { way: "up" }), "arm-l", "swing") < -150);
// a model without finger bones: those steps are left out
assert(!parts(make("point", {}, ["arm-r", "forearm-r", "hand-r"])).some((p) => /middle|thumb/.test(p)));
// nod goes down (plus), a shake goes both ways
assert(most(make("nod", { far: 25 }), "head", "swing") === 25);
const t = step(make("nod", { which: "shake", far: 30 }), "head").keys.map((k) => k.twist || 0);
assert(Math.min(...t) === -30 && Math.max(...t) === 30);
// clap: both arms, mirrored, as many claps as asked
m = make("clap", { claps: 6 });
assert(parts(m).length === 6 && step(m, "arm-l").keys.length === 15 && step(m, "arm-l").keys[3].deg === -step(m, "arm-r").keys[3].deg);
// bow: forward from the waist, as deep as asked, the arms left hanging
m = make("bow", { depth: 60 });
assert(most(m, "spine", "swing") === 60 && most(m, "arm-l", "swing") < 0);
// sit: thighs forward, knees bent, feet flat, the body down; a lower seat sits lower
m = make("sit", {});
assert(most(m, "leg-l", "swing") < -70 && most(m, "shin-r", "swing") > 70 && most(m, "body", "y") > 18, JSON.stringify(m.steps[0]));
assert(most(make("sit", { height: 0 }), "body", "y") > most(make("sit", { height: 100 }), "body", "y") + 10);
assert(make("sit", { then: "keep" }).held && make("sit", { stay: 6 }).seconds > make("sit", { stay: 1 }).seconds);
// turn: to the angle, and stays unless told to come back; never faster than a turn a second
m = make("turn", { angle: -135 });
assert(m.held && step(m, "body").keys.at(-1).deg === -135);
assert(!make("turn", { then: "back" }).held && make("turn", { angle: 360, time: 0.3 }).seconds >= 1);
assert.throws(() => make("turn", { angle: 0 }), /other than 0/);
assert(Math.abs(most(make("shrug", { size: 1.3 }), "forearm-r", "swing")) > Math.abs(most(make("shrug", { size: 0.3 }), "forearm-r", "swing")));
// reach: low bends the knees, middle and high don't; the hand closes, and stays closed when it keeps hold
assert(parts(make("reach", { level: "low" })).includes("shin-l") && !parts(make("reach", { level: "high" })).includes("shin-l"));
assert(make("reach", {}).held && most(make("reach", {}), "index-l", "deg") > 50 && !make("reach", { then: "back" }).held);

// pose it yourself: only real parts and their own axes, numbers held in range, nothing from a made-up key
const c = plain(p3pClean([{ part: "arm-r", deg: [-999, "x"], x: [5, 5] }, { part: "__proto__" }, { part: "constructor" }, { part: "arm-r" }, { part: "tail" }]));
assert.deepStrictEqual(c, [{ part: "arm-r", deg: [-180, 0], swing: [0, 0], twist: [0, 0] }]);
assert(p3pClean(Object.keys(P3P_PARTS).map((part) => ({ part }))).length === 12, "at most twelve parts");
assert.throws(() => make("pose", {}), /Add a body part/);
assert.throws(() => make("pose", { parts: [{ part: "head" }] }), /Add a body part/);
m = make("pose", { parts: [{ part: "forearm-l", swing: [-20, -90] }], length: 2, then: "keep" });
assert(m.held && step(m, "forearm-l").keys.map((k) => k.swing || 0).join() === "0,-20,-90" && m.seconds === 2.5, JSON.stringify(m));
m = make("pose", { parts: [{ part: "forearm-l", swing: [-20, -90] }], then: "loop" });
assert(m.loops && step(m, "forearm-l").keys.map((k) => k.swing).join() === "-20,-90,-20");
// values: numbers held to the slider, choices to their list
assert.deepStrictEqual(plain(p3gValues("wave", { hand: "evil", speed: 99, times: "x" })), { hand: "right", speed: 2, times: 3 });
assert.throws(() => p3gValues("fly", {}), /Unknown kind/);
console.log("gestures ok:", made, "movements made");
