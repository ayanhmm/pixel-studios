// The Prop maker's generator, run for real (called by src/test/run.sh): every recipe builds a valid .glb at its defaults, at its
// extremes and at random settings; the expression reader refuses what isn't arithmetic; a damaged recipe says what is wrong.
import fs from "fs"; import vm from "vm"; import path from "path"; import os from "os"; import assert from "assert"; import { fileURLToPath, pathToFileURL } from "url";
const here = path.dirname(fileURLToPath(import.meta.url)), mm = path.join(here, "../.."), player = path.join(mm, "../../page"), vendor = path.join(player, "vendor");
const ctx = { console, TextEncoder, TextDecoder, ADDONS: {} }; ctx.window = ctx; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(mm, "../../../..", "static/js/ui/setting-rows.js"), "utf8"), ctx, { filename: "setting-rows.js" });
vm.runInContext(fs.readFileSync(path.join(player, "glb-file.js"), "utf8"), ctx, { filename: "glb-file.js" });
vm.runInContext(fs.readFileSync(path.join(mm, "page/prop-engine.js"), "utf8"), ctx, { filename: "prop-engine.js" });
vm.runInContext("this.t = { p3pFromShapes, p3pBuild, p3pMesh, p3pExpr, p3pValues, P3P_MATERIALS }", ctx);
const { p3pBuild, p3pMesh, p3pExpr, p3pValues, P3P_MATERIALS } = ctx.t;
const recipes = fs.readdirSync(path.join(mm, "recipes")).filter((f) => f.endsWith(".json")).map((f) => [f, JSON.parse(fs.readFileSync(path.join(mm, "recipes", f), "utf8"))]);
assert(recipes.length >= 10, "ten props or more: " + recipes.length);
assert(new Set(recipes.map(([, r]) => r.id)).size === recipes.length && recipes.every(([f, r]) => f === r.id + ".json"), "one recipe per file, named by its id");

// a .glb is a real one: header, JSON, binary; every accessor inside its view; positions finite and inside the box it says
function check(glb, what, maxTriangles = 120000) {
  const dv = new DataView(glb);
  assert(dv.getUint32(0, true) === 0x46546c67 && dv.getUint32(4, true) === 2 && dv.getUint32(8, true) === glb.byteLength, what + ": header");
  const jl = dv.getUint32(12, true), json = JSON.parse(new TextDecoder().decode(new Uint8Array(glb, 20, jl)));
  const bin = 20 + jl + 8, binLen = dv.getUint32(20 + jl, true);
  assert(dv.getUint32(20 + jl + 4, true) === 0x004e4942 && bin + binLen === glb.byteLength && json.buffers[0].byteLength <= binLen, what + ": binary chunk");
  let tris = 0;
  for (const m of json.meshes) for (const p of m.primitives) {
    const pos = json.accessors[p.attributes.POSITION], nor = json.accessors[p.attributes.NORMAL], idx = json.accessors[p.indices];
    for (const a of [pos, nor, idx]) { const v = json.bufferViews[a.bufferView]; assert(v.byteOffset + v.byteLength <= json.buffers[0].byteLength && v.byteOffset % 4 === 0, what + ": view"); }
    const pv = json.bufferViews[pos.bufferView], iv = json.bufferViews[idx.bufferView];
    const P = new Float32Array(glb, bin + pv.byteOffset, pos.count * 3), I = new Uint32Array(glb, bin + iv.byteOffset, idx.count);
    assert(nor.count === pos.count && idx.count % 3 === 0 && I.every((i) => i < pos.count), what + ": indices");
    assert(P.every(Number.isFinite), what + ": finite positions");
    for (let i = 0; i < P.length; i++) assert(P[i] >= pos.min[i % 3] - 1e-5 && P[i] <= pos.max[i % 3] + 1e-5, what + ": bounds");
    assert(p.material >= 0 && p.material < json.materials.length, what + ": material");
    tris += idx.count / 3;
  }
  assert(tris > 20 && tris <= maxTriangles, what + ": " + tris + " triangles");
  return json;
}
let seed = 11; const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
const sizeOf = (g) => { const j = JSON.parse(new TextDecoder().decode(new Uint8Array(g, 20, new DataView(g).getUint32(12, true)))); const a = j.accessors.filter((x) => x.min); return [0, 1, 2].map((k) => Math.max(...a.map((x) => x.max[k])) - Math.min(...a.map((x) => x.min[k]))); };
for (const [f, r] of recipes) {
  check(p3pBuild(r, {}), r.id + " defaults");
  const num = r.params.filter((p) => p.type === "number");
  check(p3pBuild(r, Object.fromEntries(num.map((p) => [p.key, p.min]))), r.id + " minimum");
  check(p3pBuild(r, Object.fromEntries(num.map((p) => [p.key, p.max]))), r.id + " maximum");
  for (let i = 0; i < 20; i++) {
    const v = {}; for (const p of r.params) v[p.key] = p.type === "number" ? p.min + (p.max - p.min) * rnd() : p.type === "choice" ? p.options[Math.floor(rnd() * p.options.length)] : "#" + Math.floor(rnd() * 0xffffff).toString(16).padStart(6, "0");
    check(p3pBuild(r, v), r.id + " random " + JSON.stringify(v));
  }
  // the same values always give the same file, and a slider really changes the prop
  assert(Buffer.compare(Buffer.from(p3pBuild(r, {})), Buffer.from(p3pBuild(r, {}))) === 0, r.id + " is repeatable");
  const first = num[0]; if (first) assert(sizeOf(p3pBuild(r, { [first.key]: first.min })).join() !== sizeOf(p3pBuild(r, { [first.key]: first.max })).join() || num.length > 1, r.id + ": " + first.key + " changes it");
}
const sword = recipes.find(([, r]) => r.id === "sword")[1];
const short = sizeOf(p3pBuild(sword, { length: 0.5 }))[1], long = sizeOf(p3pBuild(sword, { length: 1.4 }))[1];
assert(Math.abs(long - short - 0.9) < 0.02, "the blade length slider sets the height: " + short + " " + long);
// wrong values are held to the sliders (and never reach an expression as text)
assert(p3pValues(sword, { length: 99, blade: "<script>", width: "x" }).length === 1.4 && p3pValues(sword, { blade: "<script>" }).blade === "steel" && p3pValues(sword, { width: "x" }).width === 0.07);
// expressions: arithmetic only
assert(p3pExpr("2+3*4", {}) === 14 && p3pExpr("-(1+2)^2", {}) === -9 && p3pExpr("max(1,a)*2", { a: 5 }) === 10 && Math.abs(p3pExpr("sin(30)", {}) - 0.5) < 1e-9 && p3pExpr(7, {}) === 7);
for (const bad of ["constructor", "a.b", "process.exit()", "1+", "(1", "1/0", "toString", "__proto__", "x y", "1;2", "`1`"]) assert.throws(() => p3pExpr(bad, { a: 1 }), /recipe expression|recipe uses/, "refused: " + bad);
// a damaged recipe says what is wrong, in words
const hurt = (patch, re) => assert.throws(() => p3pBuild({ ...sword, ...patch }, {}), re);
hurt({ parts: [{ shape: "teapot", mat: "blade" }] }, /shape the maker doesn't know/);
hurt({ parts: [{ shape: "box", size: [1, 1, 1], mat: "nothing" }] }, /material it doesn't have/);
hurt({ parts: [{ shape: "box", size: ["zzz", 1, 1], mat: "blade" }] }, /name it doesn't have/);
hurt({ parts: [{ shape: "extrude", outline: [[0, 0], [1, 1], [1, 0], [0, 1]], depth: 0.1, mat: "blade" }] }, /crosses itself/);
hurt({ parts: [{ shape: "sphere", r: 0.1, segs: 64, repeat: { count: 64 }, mat: "blade" }, { shape: "sphere", r: 0.1, segs: 64, repeat: { count: 64 }, mat: "blade" }] }, /too detailed/);
hurt({ parts: [] }, /makes nothing/);
// Draw a prop: a drawing of every shape becomes a recipe that builds, and its Size slider scales it
const shapes = ["box", "cylinder", "cone", "ball", "ring"].map((shape, i) => ({ shape, x: (i - 2) * 0.3, y: 0.3, z: 0, w: 0.25, h: 0.35, d: shape === "ring" ? 0.06 : 0.2, rx: 15, ry: 30, rz: -10, color: "#b8862f", finish: ["matte", "shiny", "metal", "glow", "matte"][i], hole: false }));
const drawn = ctx.t.p3pFromShapes(shapes, "Drawn thing");
check(p3pBuild(drawn, {}), "a drawn prop");
const one = ctx.t.p3pFromShapes([{ ...shapes[0], x: 0, rx: 0, ry: 0, rz: 0 }], "A box");
assert(sizeOf(p3pBuild(one, {})).every((v, i) => Math.abs(v - [0.25, 0.35, 0.2][i]) < 1e-4), "a drawn box has its size: " + sizeOf(p3pBuild(one, {})));
assert(Math.abs(sizeOf(p3pBuild(one, { size: 2 }))[1] - 0.7) < 1e-4, "Size scales it");
const ringSize = sizeOf(p3pBuild(ctx.t.p3pFromShapes([{ ...shapes[4], x: 0, rx: 0, ry: 0, rz: 0 }], "A ring"), {}));
assert(Math.abs(ringSize[2] - 0.06) < 0.004, "a ring is as deep as asked: " + ringSize);
// named parts: each name is a node of its own, tagged for movements; shapes with one name share it
const jsonOf = (g) => JSON.parse(new TextDecoder().decode(new Uint8Array(g, 20, new DataView(g).getUint32(12, true))));
const parted = p3pBuild(ctx.t.p3pFromShapes([{ ...shapes[0], part: "lid" }, { ...shapes[1], part: "lid" }, { ...shapes[2], part: "handle" }, shapes[3]], "Pot"), {});
check(parted, "a prop with named parts");
const nodes = jsonOf(parted).nodes;
assert.deepEqual(nodes.map((n) => n.extras?.psPart || "").sort(), ["", "handle", "lid"], "named parts: " + JSON.stringify(nodes));
assert(jsonOf(parted).meshes[nodes.findIndex((n) => n.name === "lid")].primitives.length >= 1);
// a part that turns around an edge says so on its node
const hinged = jsonOf(p3pBuild(ctx.t.p3pFromShapes([{ ...shapes[0], part: "door", pivot: "left" }, { ...shapes[1], part: "knob" }], "Door"), {})).nodes;
assert.deepEqual(hinged.map((n) => [n.extras.psPart, n.extras.psPivot || ""]), [["door", "left"], ["knob", ""]]);
// Rough (2026-12-27): off, a prop is byte for byte as before; on, it is still a valid prop, closed at its edges, the same each time
const plain = p3pBuild(recipes[0][1], {}), same = Buffer.from(p3pBuild(recipes[0][1], { rough: 0 })).equals(Buffer.from(plain));
assert(same, "rough 0 changes nothing");
// (2027-01-02) the 3D player's lists (its resources/configs/lists/3d-*.json), as the page gets them from /lists.js
ctx.LISTS = Object.fromEntries(fs.readdirSync(path.join(player, "../resources/configs/lists")).filter((f) => f.endsWith(".json")).map((f) => [f.slice(0, -5), JSON.parse(fs.readFileSync(path.join(player, "../resources/configs/lists", f), "utf8"))]));
for (const f of ["world-looks.js", "world-motion.js"]) vm.runInContext(fs.readFileSync(path.join(player, "worlds", f), "utf8"), ctx, { filename: f });
assert(Buffer.from(p3pBuild(recipes[0][1], {})).equals(Buffer.from(plain)), "with the 3D player's code loaded, still nothing changes at rough 0");
for (const [, r] of recipes.slice(0, 4)) {
  const a = p3pBuild(r, { rough: 0.6, bumps: 0.08 }), b = p3pBuild(r, { rough: 0.6, bumps: 0.08 });
  check(a, r.id + " rough"); assert(Buffer.from(a).equals(Buffer.from(b)), r.id + ": rough is the same each time"); assert(!Buffer.from(a).equals(Buffer.from(p3pBuild(r, {}))), r.id + ": rough changes the prop");
}
const box = p3pMesh(ctx.t.p3pFromShapes([{ shape: "box", w: 1, h: 1, d: 1, x: 0, y: 0.5, z: 0, rx: 0, ry: 0, rz: 0, color: "#888888", finish: "matte" }], "Box"), {});
vm.runInContext("this.t.p3pRoughen = p3pRoughen", ctx); ctx.t.p3pRoughen(box, { rough: 1, bumps: 0.1 });
const P = box.primitives[0].pos, I = box.primitives[0].idx, K = (v) => [0, 1, 2].map((a) => P[v * 3 + a].toFixed(5)).join(), edges = new Map();
for (let t = 0; t < I.length; t += 3) for (const [a, b] of [[0, 1], [1, 2], [2, 0]]) { const x = K(I[t + a]), y = K(I[t + b]), k = x < y ? x + "|" + y : y + "|" + x; edges.set(k, (edges.get(k) || 0) + 1); }
assert(I.length / 3 > 500 && [...edges.values()].every((c) => c === 2), "a rough box has enough corners and no gaps at its edges");
// Surface (2026-12-27): off, nothing changes; on, the file carries the shine, the corners' shading and the recipe
for (const f of ["surface-materials.js", "world-surface.js"]) vm.runInContext(fs.readFileSync(path.join(player, "worlds", f), "utf8"), ctx, { filename: f });
assert(Buffer.from(p3pBuild(recipes[0][1], {})).equals(Buffer.from(plain)), "with the Surface code loaded, a prop with no surface is byte for byte as before");
assert(Buffer.from(p3pBuild(recipes[0][1], { made: "none", worn: 0, dirty: 0 })).equals(Buffer.from(plain)), "Made of None changes nothing");
vm.runInContext("this.t.WD_PRESETS = WD_PRESETS; this.t.wdSurfaceParams = wdSurfaceParams", ctx);
assert.deepEqual(Object.keys(ctx.t.WD_PRESETS).sort(), Object.keys(ctx.t.P3P_MATERIALS).sort(), "the Surface section's simple materials are the prop maker's");
for (const [id, [, c, m, r]] of Object.entries(ctx.t.WD_PRESETS)) { assert.deepEqual([c, m, r], [...ctx.t.P3P_MATERIALS[id]], id + " is the same in both"); }
for (const made of ["paper", "card", "felt", "gold", "pb-copper"]) {
  const a = p3pBuild(recipes[0][1], { made, worn: 0.3 }), b = p3pBuild(recipes[0][1], { made, worn: 0.3 }), j = jsonOf(a);
  check(a, recipes[0][1].id + " " + made); assert(Buffer.from(a).equals(Buffer.from(b)), made + " is the same each time");
  assert.deepEqual(j.scenes[0].extras.psSurface, { made, worn: 0.3 }, made + ": the recipe is in the file");
  assert(j.meshes.every((m) => m.primitives.every((q) => q.attributes.COLOR_0 !== undefined)), made + ": every corner has its still shading");
}
const gold = jsonOf(p3pBuild(recipes[0][1], { made: "gold" })).materials.filter((m) => !m.emissiveFactor || m.emissiveFactor.every((v) => !v));
assert(gold.every((m) => m.pbrMetallicRoughness.metallicFactor > 0.9), "gold is metal");
assert(ctx.t.wdSurfaceParams([]).some((q) => q.key === "made" && q.sets), "the Made of list comes in groups");
console.log("prop maker ok:", recipes.map(([, r]) => r.id).join(", "));
