// Test part of the `ornaments` group: node ornament_follow.mjs <character.glb> <how many ornaments>
// The character is loaded with the player's own three.js, its joints found by the player's own bone names, and each joint
// turned the way a movement turns it: every ornament must go with its body part (and stay put when the other side moves).
import fs from "fs"; import os from "os"; import vm from "vm"; import path from "path"; import assert from "assert"; import { fileURLToPath, pathToFileURL } from "url";

const here = path.dirname(fileURLToPath(import.meta.url)), page = path.join(here, "../../page"), [file, count] = process.argv.slice(2);
const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ps-orn-"));
const lib = (name, out, swaps = []) => { let s = fs.readFileSync(path.join(page, "vendor", name), "utf8"); for (const [a, b] of swaps) s = s.replaceAll(a, b); fs.writeFileSync(path.join(dir, out), s); };
lib("three.module.js", "three.mjs");
lib("BufferGeometryUtils.js", "bgu.mjs", [["from 'three'", "from './three.mjs'"]]);
lib("GLTFLoader.js", "gltf.mjs", [["from 'three'", "from './three.mjs'"], ["'./BufferGeometryUtils.js'", "'./bgu.mjs'"]]);
const THREE = await import(pathToFileURL(path.join(dir, "three.mjs")));
const { GLTFLoader } = await import(pathToFileURL(path.join(dir, "gltf.mjs")));
const ctx = { window: {} }; ctx.window.PS3D = {}; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(page, "runtime/skeleton-names.js"), "utf8"), ctx);

// the model without its pictures (node can't decode them; they have nothing to do with where things are)
const raw = fs.readFileSync(file), len = raw.readUInt32LE(12), doc = JSON.parse(raw.subarray(20, 20 + len));
for (const k of ["images", "textures", "samplers", "materials"]) delete doc[k];
for (const m of doc.meshes || []) for (const p of m.primitives) delete p.material;
let text = Buffer.from(JSON.stringify(doc)); text = Buffer.concat([text, Buffer.alloc((4 - text.length % 4) % 4, 32)]);
const rest = raw.subarray(20 + len), head = Buffer.alloc(20);
head.write("glTF", 0); head.writeUInt32LE(2, 4); head.writeUInt32LE(20 + text.length + rest.length, 8); head.writeUInt32LE(text.length, 12); head.write("JSON", 16);
const glb = Buffer.concat([head, text, rest]);
const gltf = await new Promise((ok, no) => new GLTFLoader().parse(glb.buffer.slice(glb.byteOffset, glb.byteOffset + glb.length), "", ok, no));
fs.rmSync(dir, { recursive: true, force: true });

const root = gltf.scene, bones = [], worn = [];
root.traverse((o) => { if (o.userData.psOrnament) worn.push(o); });
// (a stick figure without a skin has no THREE.Bone: every node with a bone's name stands in)
root.traverse((o) => { let under = o; while (under && !under.userData.psOrnament && !/^ornament/.test(under.name)) under = under.parent; if (!under && o.userData.name) bones.push(o); });
const joints = ctx.window.PS3D.mapSkeleton(bones), spec = doc.extras.pixelstudios.spec.ornaments;
assert.strictEqual(worn.length, Number(count), "every ornament is in the model");
const JOINT = { head: "head", face: "head", neck: "neck", chest: "spine", back: "spine", waist: "spine", wrist: "forearm", hand: "hand", ankle: "shin" };
const world = (o) => { root.updateMatrixWorld(true); return o.matrixWorld.clone(); };
const apart = (a, b) => Math.max(...a.elements.map((v, i) => Math.abs(v - b.elements[i])));

for (const o of worn) {
  const info = o.userData.psOrnament, mine = spec[info.i], sided = ["wrist", "hand", "ankle"].includes(info.at), side = mine.side === "l" ? "l" : "r";
  // (at the neck a ring goes round the neck; a pendant hangs from the top of the back, so it rests on the chest)
  const part = info.at === "neck" && info.bone.startsWith("spine") ? "spine" : JOINT[info.at];
  const joint = joints[sided ? `${part}-${side}` : part], what = `${info.at}${sided ? " " + side : ""}`;
  assert(joint, what + ": the player knows that joint");
  assert.strictEqual(o.parent.userData.name, info.bone, what + ": it hangs on its bone");
  const was = world(o), stuck = world(joint).invert().multiply(was), turned = joint.quaternion.clone();
  joint.quaternion.multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler(0.7, 0.3, 0.9)));
  const now = world(o);
  assert(apart(now, was) > 0.01, what + ": it moves when that part moves");
  assert(apart(world(joint).invert().multiply(now), stuck) < 1e-5, what + ": and stays where it was on it");
  joint.quaternion.copy(turned);
  if (sided) {
    const other = joints[`${JOINT[info.at]}-${side === "l" ? "r" : "l"}`], q = other.quaternion.clone(), still = world(o);
    other.quaternion.multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler(0.7, 0.3, 0.9)));
    assert(apart(world(o), still) < 1e-9, what + ": the other side doesn't move it");
    other.quaternion.copy(q);
    // "l" is the one on the left of the screen
    const x = new THREE.Vector3().setFromMatrixPosition(world(o)).x;
    assert(side === "l" ? x < 0 : x > 0, `${what}: on the screen's ${side === "l" ? "left" : "right"} (x ${x.toFixed(2)})`);
  }
}
console.log(`ornaments follow their bones: ${worn.length}`);
