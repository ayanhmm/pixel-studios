// The 3D player's rules, run for real (called by src/test/run.sh with the studio's movements as JSON): who is grown up, what a
// character's plan plays and sounds, and when walking in still walks.
"use strict";
const fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const movements = JSON.parse(fs.readFileSync(process.argv[2], "utf8"));
const ctx = { console, ADDONS: {}, S: { images: [] }, document: { addEventListener() {} },
  typeFits: () => true, moveSteps: (m) => { const x = movements.find((y) => y.id === m.movement); return x && { steps: x.steps, when: x.when, once: x.once }; } };
ctx.window = ctx;
vm.createContext(ctx);
for (const f of [...["three-loader", "skeleton-names", "face-and-keys", "wearables", "model", "orbit", "scene-driver"].map((p) => `runtime/${p}.js`), "3d-player.js"]) vm.runInContext(fs.readFileSync(path.join(__dirname, "../../page", f), "utf8"), ctx, { filename: f });
vm.runInContext("this.t = { p3Plan, p3IsWalk, p3Grown, p3Soft, PS3D }", ctx);
const { p3Plan, p3IsWalk, p3Grown, p3Soft, PS3D } = ctx.t, of = (id) => movements.find((m) => m.id === id);

const built = (sliders, maker = "3d-characters") => ({ pixelstudios: { maker, spec: { sliders } } });
assert(PS3D.grownUp(built({ age: 25 })) && PS3D.grownUp(built({ age: 60 })) && PS3D.grownUp(built({})));   // (no age said: built at 25)
for (const who of [built({ age: 24 }), built({ age: 18 }), built({ age: 17 }), built({ age: 9 }), built({ age: 1 }), built({ age: 30 }, "someone else"), {}, undefined]) assert(!PS3D.grownUp(who), JSON.stringify(who));
ctx.S.images = [{ model: "a.glb", character_spec: { sliders: { age: 30 } }, variants: [{ model: "kid.glb", character_spec: { sliders: { age: 8 } } }] }, { model: "b.glb" }];
assert(p3Grown("a.glb") && !p3Grown("kid.glb") && !p3Grown("b.glb") && !p3Grown("unknown.glb"));

for (const id of ["m3d-walk-pretty", "m3d-walk-right", "m3d-run-left"]) assert(p3IsWalk(of(id).steps), id + " is a walk");
for (const id of ["m3d-dance", "m3d-punch", "m3d-cheer", "m3d-jump", "m3d-crouch", "m3d-kneel", "m3d-kick", "m3d-sit", "m3d-pelvic", "m3d-bow", "m3d-side-right"]) assert(!p3IsWalk(of(id).steps), id + " isn't a walk");

const way = (id, grown, extra = {}) => p3Plan({ mv: { moves: { walk: { sfx: ["step"] } }, custom: [{ movement: id, sfx: ["mine"], ...extra }] }, said: [], x: 50, i: 0, start: 0, delay: 1, enter: 3, walk: true, motion: "walk-in", grown });
const builtIn = (p) => p.steps.filter((s) => s.part === "whole" && s.kind === "bob" && s.end === 4), heard = (p) => p.sounds.map((s) => s[0][0]).sort().join();
for (const id of ["m3d-punch", "m3d-cheer", "m3d-kick", "m3d-kneel"]) assert(builtIn(way(id, true)).length === 1, id + ": it still walks in");
assert(way("m3d-kick", true).steps.filter((s) => s.once).every((s) => s.start === 4), "a kick waits until it has walked in");
assert(way("m3d-punch", true).steps.filter((s) => s.part === "arm-r" && s.end !== 4).every((s) => s.start === 0), "arms need not wait");
assert(builtIn(way("m3d-walk-right", true)).length === 0 && heard(way("m3d-walk-right", true)) === "mine");
const adult = way("m3d-walk-pretty", true), child = way("m3d-walk-pretty", false);
assert(builtIn(adult).length === 0 && heard(adult) === "mine", heard(adult));
assert(builtIn(child).length === 1 && builtIn(child)[0].otherwise && heard(child) === "step", "a child walks in the ordinary way, without the other's sound: " + heard(child));
assert(child.steps.filter((s) => s.part === "breast-r").every((s) => s.grown) && child.steps.filter((s) => s.part === "leg-l" && !s.end).every((s) => s.grown), "the whole movement is marked");
assert(builtIn(way("m3d-walk-right", true, { from: 9, to: 12 })).length === 1, "a walk set for later doesn't replace the way in");
// a key that leaves a value out is at 0 there (the form leaves zeros out)
const keys = [{ at: 0 }, { at: 0.5, deg: 30, ease: "linear" }, { at: 1, ease: "linear" }];
assert(PS3D.keyAt(keys, 0, "deg") === 0 && Math.abs(PS3D.keyAt(keys, 0.25, "deg") - 15) < 1e-9 && PS3D.keyAt(keys, 1, "deg") === 0);
assert(PS3D.GROWN.test("cigarette") && p3Soft([{ part: "arm-r" }, { part: "cigarette" }]), "a cigarette is for grown-ups only");
// (code review 2026-12-08 #34) keys play as on a drawn character: from rest before the first key, back to the first after
// the last, each key's own ease to the next (all seven), and a legs "swing" step (sideways in 3D) isn't a walk
assert(PS3D.keyAt([{ at: 0.5, deg: 20 }, { at: 0.8, deg: 20 }], 0, "deg") === 0 && PS3D.keyAt([{ at: 0.5, deg: 20 }, { at: 0.8, deg: 20 }], 1, "deg") === 0, "starts and ends at rest");
assert(PS3D.keyAt([{ at: 0, ease: "in" }, { at: 1, deg: 10 }], 0.5, "deg") < 4, "speeding up: slow at first (the key it leaves says how)");
assert(Math.max(...Array.from({ length: 50 }, (_, i) => PS3D.keyAt([{ at: 0, ease: "back" }, { at: 1, deg: 10 }], i / 50, "deg"))) > 10.5, "overshoot goes past");
assert(Math.abs(PS3D.keyAt([{ at: 0, ease: "snap" }, { at: 1, deg: 10 }], 0.2, "deg") - PS3D.keyAt([{ at: 0 }, { at: 1, deg: 10 }], 0.2, "deg")) > 0.3, "snap isn't smooth");
assert(!p3IsWalk([{ part: "leg-l", kind: "swing" }, { part: "leg-r", kind: "swing", mirror: true }]), "legs swinging sideways isn't walking");
// (code review 2026-12-08 #46) a cigarette key of 2.5 to 2.99 is drawn as thrown, and its throw is found (it froze the player)
assert(typeof PS3D.cigThrown === "function" && PS3D.cigWhere({ deg: 2.7 }) === 3 && PS3D.cigThrown([{ at: 0, deg: 1 }, { at: 0.4, deg: 2 }, { at: 0.6, deg: 2.7 }])?.at === 0.6, "a throw at deg 2.7");
assert(PS3D.cigWhere({ deg: 2.4 }) === 2 && PS3D.cigWhere({}) === 0 && PS3D.cigThrown([{ at: 0, deg: 2.4 }]) === undefined, "2.4 is still in the fingers");
// (2026-12-12, owner: lip sync on by default) a character's words keep their mouth shapes unless its lip sync is set off
const talk = (extra) => p3Plan({ mv: { moves: {} }, said: [{ start: 1, end: 2, mouth: [{ at: 0, shape: "D" }, { at: 0.3, shape: "X" }] }], speaks: true, x: 50, i: 0, start: 0, delay: 0, enter: 0, ...extra });
assert(talk({}).said[0].mouth?.length === 2 && talk({ lipsync: true }).said[0].mouth?.length === 2, "lip sync is on when not said");
assert(talk({ lipsync: false }).said.length === 1 && !("mouth" in talk({ lipsync: false }).said[0]), "lip sync off: the mouth only opens and shuts");

// (2026-12-12) a model with no mouth-open shape opens its jaw bone about a hinge worked out from the bone itself, so a jaw
// pointing forward, down, or along a rig's own odd axes all open downwards (or forward), never sideways or up
(async () => {
  const os = require("os"), tmp = fs.mkdtempSync(path.join(os.tmpdir(), "p3-three-"));
  fs.copyFileSync(path.join(__dirname, "../../page/vendor/three.module.js"), path.join(tmp, "three.mjs"));
  const THREE = await import(require("url").pathToFileURL(path.join(tmp, "three.mjs")).href);
  const rig = (tipAt, rootTurn) => {
    const root = new THREE.Bone(), jaw = new THREE.Bone(), tip = new THREE.Bone();
    if (rootTurn) root.quaternion.setFromEuler(new THREE.Euler(...rootTurn));
    root.add(jaw); jaw.position.set(0, 1.6, 0.05); jaw.add(tip);
    jaw.updateWorldMatrix(true, false);
    tip.position.copy(jaw.worldToLocal(new THREE.Vector3(0, 1.6, 0.05).add(new THREE.Vector3(...tipAt))));
    return { root, jaw, tip };
  };
  const opened = ({ jaw, tip }, deg) => {
    const hinge = PS3D.jawHinge(THREE, jaw), before = tip.getWorldPosition(new THREE.Vector3());
    const parentQ = jaw.parent.getWorldQuaternion(new THREE.Quaternion()), ax = hinge.clone().applyQuaternion(parentQ.invert());
    jaw.quaternion.premultiply(new THREE.Quaternion().setFromAxisAngle(ax, deg * Math.PI / 180));
    jaw.updateWorldMatrix(true, true);
    return tip.getWorldPosition(new THREE.Vector3()).sub(before);
  };
  for (const [tipAt, turn, name] of [[[0, 0, 0.1], null, "forward"], [[0, -0.1, 0.02], null, "down"], [[0, 0, 0.1], [0.4, 1.2, -0.7], "under a turned parent"], [[0.02, -0.03, 0.09], [0, -1.57, 0], "slanted"]]) {
    const d = opened(rig(tipAt, turn), 14), flat = Math.abs(tipAt[1]) < 0.8 * Math.hypot(...tipAt);
    assert(flat ? d.y < -0.01 : d.z > 0.005, `a jaw pointing ${name} opens the right way: ${d.toArray().map((v) => v.toFixed(3))}`);
    assert(Math.abs(d.x) < 0.01, `a jaw pointing ${name} doesn't swing sideways`);
  }
  fs.rmSync(tmp, { recursive: true, force: true });
  console.log("3D player rules ok");
})().catch((e) => { console.error(e); process.exit(1); });

