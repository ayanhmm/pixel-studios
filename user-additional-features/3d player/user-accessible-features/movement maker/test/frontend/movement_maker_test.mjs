// The 3D player's movement-clip importer, run for real (called by src/test/run.sh): the BoneDry walk fixture is fitted on a small
// MakeHuman-named skeleton and must come out as a valid keys movement; bad files must be refused in plain words.
import fs from "fs"; import path from "path"; import os from "os"; import vm from "vm"; import assert from "assert"; import { fileURLToPath, pathToFileURL } from "url";
const here = path.dirname(fileURLToPath(import.meta.url)), mm = path.join(here, "../.."), page = path.join(mm, "page"), player = path.join(mm, "../../page"), vendor = path.join(player, "vendor");
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "clipimp-"));
const three = path.join(tmp, "three.mjs"), bgu = path.join(tmp, "bgu.mjs"), gltf = path.join(tmp, "gltf.mjs");
fs.copyFileSync(path.join(vendor, "three.module.js"), three);
fs.writeFileSync(bgu, fs.readFileSync(path.join(vendor, "BufferGeometryUtils.js"), "utf8").replace(/from 'three'/g, `from '${pathToFileURL(three)}'`));
fs.writeFileSync(gltf, fs.readFileSync(path.join(vendor, "GLTFLoader.js"), "utf8").replace(/from 'three'/g, `from '${pathToFileURL(three)}'`).replace("'./BufferGeometryUtils.js'", `'${pathToFileURL(bgu)}'`));
const THREE = await import(pathToFileURL(three)), { GLTFLoader } = await import(pathToFileURL(gltf));
const ctx = { console, ADDONS: {}, S: { images: [] }, document: { addEventListener() {} } }; ctx.window = ctx; vm.createContext(ctx);
ctx.TextEncoder = TextEncoder; ctx.TextDecoder = TextDecoder; ctx.WebAssembly = WebAssembly;
for (const f of [...["three-loader", "skeleton-names", "face-and-keys", "wearables", "model", "orbit", "scene-driver"].map((p) => path.join(player, "runtime", `${p}.js`)), path.join(page, "clip-retarget.js"), path.join(page, "bonedry-web.js")]) vm.runInContext(fs.readFileSync(f, "utf8"), ctx, { filename: path.basename(f) });
vm.runInContext("this.t = { PS3D, p3cRetarget, p3cRigOf, P3C_RIGS, p3bEngine, p3bScript, p3bMake, P3B_TYPES }", ctx);
const { PS3D, p3cRetarget, p3cRigOf, P3C_RIGS, p3bEngine, p3bScript, p3bMake, P3B_TYPES } = ctx.t;
PS3D.lib = async () => ({ THREE, GLTFLoader }); PS3D.fetchSrcs = async () => ({});

// a small character with MakeHuman's bone names (metres, facing +z, the body's left on +x)
const V = THREE.Vector3, bones = {}, add = (name, parent, x, y, z) => { const b = new THREE.Bone(); b.name = name; b.userData.name = name; b.position.set(x, y, z); (parent ? bones[parent] : root).add(b); bones[name] = b; return b; };
const root = new THREE.Group(); add("root", null, 0, 1, 0); add("spine05", "root", 0, 0.1, 0); add("neck01", "spine05", 0, 0.5, 0); add("head", "neck01", 0, 0.1, 0);
for (const [s, x] of [["L", 1], ["R", -1]]) {
  add(`upperarm01.${s}`, "spine05", 0.2 * x, 0.42, 0); add(`lowerarm01.${s}`, `upperarm01.${s}`, 0.3 * x, 0, 0); add(`wrist.${s}`, `lowerarm01.${s}`, 0.25 * x, 0, 0);
  add(`upperleg01.${s}`, "root", 0.09 * x, -0.05, 0); add(`lowerleg01.${s}`, `upperleg01.${s}`, 0, -0.42, 0); add(`foot.${s}`, `lowerleg01.${s}`, 0, -0.4, 0); add(`toe2-1.${s}`, `foot.${s}`, 0, -0.05, 0.15);
}
root.updateMatrixWorld(true);
const joints = PS3D.mapSkeleton(Object.values(bones));
assert(joints["leg-l"] === bones["upperleg01.R"] && joints["forearm-r"] === bones["lowerarm01.L"], "the joints are by the screen's side");
const dst = { joints, root, info: { height: 1.7 } };
const walk = fs.readFileSync(path.join(here, "../resources/walkcape.glb")), ab = walk.buffer.slice(walk.byteOffset, walk.byteOffset + walk.byteLength);

const r = await p3cRetarget(ab, dst, {});
assert(r.report.rig === "BoneDry" && r.loops && r.duration > 0.1 && r.report.worstSolveDeg < 0.5, JSON.stringify(r.report));
const parts = r.steps.map((s) => s.part);
for (const p of ["leg-l", "leg-r", "shin-l", "shin-r", "arm-l", "arm-r", "foot-l", "foot-r", "body"]) assert(parts.includes(p), "moves " + p + ": " + parts);
for (const s of r.steps) {
  assert(s.kind === "keys" && s.keys.length >= 2 && s.keys.length <= 16 && s.duration === r.duration && s.once === undefined, s.part);
  let last = -1;
  for (const k of s.keys) {
    assert(k.at > last && k.at <= 1, s.part + " keys go in order"); last = k.at;
    for (const f of ["deg", "swing", "twist"]) assert(k[f] === undefined || Math.abs(k[f]) <= 360, s.part + " " + f);
    assert(k.y === undefined || Math.abs(k.y) <= 100);
  }
  assert(s.keys[0].at === 0 && s.keys.at(-1).at === 1, s.part + " covers the whole cycle");
}
const swing = (p) => { const v = r.steps.find((s) => s.part === p).keys.map((k) => k.swing || 0); return Math.max(...v) - Math.min(...v); };
assert(swing("leg-l") > 15 && swing("leg-r") > 15, "the legs really step");
const a = r.steps.find((s) => s.part === "leg-l").keys.map((k) => k.swing || 0), b = r.steps.find((s) => s.part === "leg-r").keys.map((k) => k.swing || 0);
assert(Math.max(...a) > 0 && Math.min(...a) < 0 && Math.max(...b) > 0, "forward and back");
// once: a clip can be told to play once
const once = await p3cRetarget(ab, dst, { once: true });
assert(once.loops === false && once.steps.every((s) => s.once === undefined));   // (once is the movement's, not a keys step's)

// refusals, in plain words
const refuse = async (buf, re, what) => { try { await p3cRetarget(buf, dst, {}); } catch (e) { assert(re.test(e.message), what + ": " + e.message); return; } throw new Error(what + " was not refused"); };
await refuse(new ArrayBuffer(0), /empty/, "empty file");
await refuse(new ArrayBuffer(9 * 1048576), /at most 8 MB/, "a big file");
await refuse(new Uint8Array(100).buffer, /couldn't be read/, "junk");
const noSkel = Buffer.from(JSON.stringify({ asset: { version: "2.0" }, scenes: [{ nodes: [0] }], scene: 0, nodes: [{ name: "thing" }] }));
const pad = (n) => (4 - (n % 4)) % 4, json = Buffer.concat([noSkel, Buffer.alloc(pad(noSkel.length), 0x20)]);
const head = Buffer.alloc(20); head.writeUInt32LE(0x46546c67, 0); head.writeUInt32LE(2, 4); head.writeUInt32LE(20 + json.length, 8); head.writeUInt32LE(json.length, 12); head.writeUInt32LE(0x4e4f534a, 16);
const glbNoSkel = Buffer.concat([head, json]);
await refuse(glbNoSkel.buffer.slice(glbNoSkel.byteOffset, glbNoSkel.byteOffset + glbNoSkel.length), /no skeleton/, "a file with no skeleton");
const odd = new THREE.Group(); for (const n of ["hips", "spine", "head"]) { const x = new THREE.Bone(); x.name = n; odd.add(x); }
const found = p3cRigOf(odd); assert(found.error && found.error.missing.includes("thigh_L"), "an unknown rig says what it lacks");
assert(P3C_RIGS.bonedry.bones.pelvis === "pelvis" && Object.keys(P3C_RIGS.bonedry.bones).length === 12);

// ---- the maker: every kind of movement is made by BoneDry's wasm from its sliders, and fits the character
const eng = await p3bEngine(fs.readFileSync(path.join(mm, "wasm/bonedry.wasm")));
assert(Object.keys(P3B_TYPES).length === 8, "eight kinds");
const sc = p3bScript("walk", { stride: 99, speed: "x" });   // a number out of range is held to it, a wrong one takes the default
assert(/stride=1\.4/.test(sc) && /speed=1\.2/.test(sc) && !/[;`$]/.test(sc), sc);
assert(/dir=\(0,-1,0\)/.test(p3bScript("hit", { dir: "right" })) && /dir=\(-1,0,0\)/.test(p3bScript("hit", { dir: "evil); drop()" })), "a direction is one of the four");
let bad = false; try { p3bScript("fly", {}); } catch (e) { bad = /Unknown kind/.test(e.message); } assert(bad, "an unknown kind is refused");
for (const [kind, t] of Object.entries(P3B_TYPES)) {
  const glb = await p3bMake(kind, {}, eng);
  assert(new Uint8Array(glb, 0, 4).join() === "103,108,84,70", kind + " is a .glb");
  const m = await p3cRetarget(glb, dst, { once: t.once });
  assert(m.steps.length >= 6 && m.report.worstSolveDeg < 0.5 && m.loops === !t.once, kind + " " + JSON.stringify(m.report));
}
const slow = await p3cRetarget(await p3bMake("walk", { stride: 0.3, speed: 0.5 }, eng), dst, {}), fast = await p3cRetarget(await p3bMake("walk", { stride: 1.4, speed: 2.5 }, eng), dst, {});
const legSwing = (x) => { const v = x.steps.find((s) => s.part === "leg-l").keys.map((k) => k.swing || 0); return Math.max(...v) - Math.min(...v); };
assert(legSwing(fast) > legSwing(slow) + 5, "a longer stride swings the legs further: " + legSwing(slow) + " vs " + legSwing(fast));
const short = await p3cRetarget(await p3bMake("jump", { length: 0.5 }, eng), dst, { once: true }), long = await p3cRetarget(await p3bMake("jump", { length: 2 }, eng), dst, { once: true });
assert(long.duration > short.duration * 2, "the length slider sets how long a jump lasts");
// the starter pack file
const pack = JSON.parse(fs.readFileSync(path.join(mm, "clips/starter-clips.json"), "utf8")).movements;
assert(pack.length === 8 && pack.every((c) => c.id.startsWith("m3d-clip-") && c.steps.every((x) => x.kind === "keys" && x.keys.length >= 2 && x.keys.length <= 16)), "eight starter clips");
fs.rmSync(tmp, { recursive: true });
console.log("clip import ok:", r.report.keys, "keys on", r.report.parts, "parts");
