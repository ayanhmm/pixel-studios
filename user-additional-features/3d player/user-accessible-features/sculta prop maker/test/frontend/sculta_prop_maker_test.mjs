// The Sculta prop maker, run for real with the bundled Sculta wasm (called by src/test/run.sh): each recipe makes a valid .glb at its
// defaults, extremes and random settings; the script is only ever made from the recipe's own text and held numbers.
import fs from "fs"; import vm from "vm"; import path from "path"; import os from "os"; import assert from "assert"; import { fileURLToPath, pathToFileURL } from "url";
const here = path.dirname(fileURLToPath(import.meta.url)), dir = path.join(here, "../..");
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "sculta-"));
fs.copyFileSync(path.join(dir, "sculta/edge.js"), path.join(tmp, "edge.mjs"));   // (the studio serves it as .js; node wants .mjs)
const mod = await import(pathToFileURL(path.join(tmp, "edge.mjs"))), wasm = new Uint8Array(fs.readFileSync(path.join(dir, "sculta/sculta.wasm")));
const ctx = { console, ADDONS: {}, TextEncoder, TextDecoder, ArrayBuffer, Uint8Array, DataView }; ctx.window = ctx; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(dir, "../../../..", "static/js/ui/setting-rows.js"), "utf8"), ctx, { filename: "setting-rows.js" });
vm.runInContext(fs.readFileSync(path.join(dir, "../../page/glb-file.js"), "utf8"), ctx, { filename: "glb-file.js" });
vm.runInContext(fs.readFileSync(path.join(dir, "page/sculta-engine.js"), "utf8"), ctx, { filename: "sculta-engine.js" });
vm.runInContext("this.t = { p3sFromShapes, p3sBuild, p3sScript, p3sValues }", ctx);
const { p3sBuild, p3sScript, p3sValues } = ctx.t, engine = { mod, wasm };
const recipes = fs.readdirSync(path.join(dir, "recipes")).filter((f) => f.endsWith(".json")).map((f) => [f, JSON.parse(fs.readFileSync(path.join(dir, "recipes", f), "utf8"))]);
assert(recipes.length >= 5 && new Set(recipes.map(([, r]) => r.id)).size === recipes.length && recipes.every(([f, r]) => f === r.id + ".json"));
const valid = (g, what) => {
  assert(g instanceof ArrayBuffer && g.byteLength > 500, what + ": a file");
  const dv = new DataView(g);
  assert(dv.getUint32(0, true) === 0x46546c67 && dv.getUint32(4, true) === 2 && dv.getUint32(8, true) === g.byteLength, what + ": a .glb");
  const json = JSON.parse(new TextDecoder().decode(new Uint8Array(g, 20, dv.getUint32(12, true))));
  assert(json.meshes?.length && json.accessors?.length && json.materials?.length, what + ": has a mesh");
  return json;
};
let seed = 5; const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
for (const [, r] of recipes) {
  valid(await p3sBuild(r, {}, engine), r.id + " defaults");
  const num = r.params.filter((p) => p.type === "number");
  valid(await p3sBuild(r, Object.fromEntries(num.map((p) => [p.key, p.min])), engine), r.id + " minimum");
  valid(await p3sBuild(r, Object.fromEntries(num.map((p) => [p.key, p.max])), engine), r.id + " maximum");
  for (let i = 0; i < 12; i++) {
    const v = {}; for (const p of r.params) v[p.key] = p.type === "number" ? p.min + (p.max - p.min) * rnd() : p.type === "choice" ? p.options[Math.floor(rnd() * p.options.length)] : "#336699";
    valid(await p3sBuild(r, v, engine), r.id + " random " + JSON.stringify(v));
  }
}
// the script comes from the recipe's text with the held values only
const gob = recipes.find(([, r]) => r.id === "goblet")[1];
const code = p3sScript(gob, { height: 99, bowl: "evil); del(x", metal: "silver\n cut(" });
assert(/shell\(/.test(code) && !/evil|del\(x|cut\(/.test(code), code);
assert(p3sValues(gob, { height: 99 }).height === 0.5 && p3sValues(gob, { metal: "x" }).metal === "gold");
const cog = recipes.find(([, r]) => r.id === "cogwheel")[1];
assert(p3sValues(cog, { teeth: 11.6 }).teeth === 12 && /gear\(12,/.test(p3sScript(cog, { teeth: 11.6 })), "the teeth are whole");
const bad = (patch, re) => assert.throws(() => p3sScript({ ...gob, ...patch }, {}), re);
bad({ script: ["x = box({nothing},1,1)"] }, /slider it doesn't have/);
bad({ params: gob.params.map((p) => (p.key === "metal" ? { ...p, map: { gold: "1); cut(box(1,1,1" } } : p)) }, /no colour/);
await assert.rejects(() => p3sBuild({ ...gob, script: ["a = box(1,1"] }, {}, engine), /Sculta couldn't make that/);
await assert.rejects(() => p3sBuild({ ...gob, script: ["a = 1"] }, {}, engine), /Sculta/);
// Draw a prop: every shape, and a shape cut out of another
const shapes = ["box", "cylinder", "cone", "ball", "ring"].map((shape, i) => ({ shape, x: (i - 2) * 0.3, y: 0.3, z: 0, w: 0.25, h: 0.35, d: shape === "ring" ? 0.06 : 0.2, rx: 15, ry: 30, rz: -10, color: "#b8862f", finish: ["matte", "shiny", "metal", "glow", "matte"][i], hole: false }));
valid(await p3sBuild(ctx.t.p3sFromShapes(shapes, "Drawn thing"), {}, engine), "a drawn prop");
const solid = { ...shapes[0], x: 0, y: 0.3, w: 0.5, h: 0.5, d: 0.5, rx: 0, ry: 0, rz: 0 }, hole = { ...shapes[3], x: 0, y: 0.45, z: 0.2, w: 0.3, h: 0.3, d: 0.3, hole: true };
const whole = await p3sBuild(ctx.t.p3sFromShapes([solid], "Block"), {}, engine), cutOut = await p3sBuild(ctx.t.p3sFromShapes([solid, hole], "Block with a hole"), {}, engine);
valid(cutOut, "a drawn prop with a hole");
assert(cutOut.byteLength > whole.byteLength, "the hole changes the block");
valid(await p3sBuild(ctx.t.p3sFromShapes(shapes, "Big"), { size: 3 }, engine), "a drawn prop, bigger");
// named parts: the nodes Sculta makes for them are tagged, and the file is still a good .glb
const parted = await p3sBuild(ctx.t.p3sFromShapes([{ ...shapes[0], part: "lid" }, { ...shapes[1], part: "lid" }, { ...shapes[2], part: "handle" }, shapes[3]], "Pot"), {}, engine);
assert.deepEqual(valid(parted, "a prop with named parts").nodes.map((n) => n.extras?.psPart || ""), ["lid", "lid", "handle", ""]);
const hinged = valid(await p3sBuild(ctx.t.p3sFromShapes([{ ...shapes[0], part: "door", pivot: "left" }, { ...shapes[1], part: "knob" }], "Door"), {}, engine), "a hinged part").nodes;
assert.deepEqual(hinged.map((n) => [n.extras.psPart, n.extras.psPivot || ""]), [["door", "left"], ["knob", ""]]);
fs.rmSync(tmp, { recursive: true });
console.log("sculta prop maker ok:", recipes.map(([, r]) => r.id).join(", "));
