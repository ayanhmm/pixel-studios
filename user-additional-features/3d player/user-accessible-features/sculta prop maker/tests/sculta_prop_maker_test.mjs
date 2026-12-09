// The Sculta prop maker, run for real with the bundled Sculta wasm (called by api_test.py): each recipe makes a valid .glb at its
// defaults, extremes and random settings; the script is only ever made from the recipe's own text and held numbers.
import fs from "fs"; import vm from "vm"; import path from "path"; import os from "os"; import assert from "assert"; import { fileURLToPath, pathToFileURL } from "url";
const here = path.dirname(fileURLToPath(import.meta.url)), dir = path.join(here, "..");
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "sculta-"));
fs.copyFileSync(path.join(dir, "sculta/edge.js"), path.join(tmp, "edge.mjs"));   // (the studio serves it as .js; node wants .mjs)
const mod = await import(pathToFileURL(path.join(tmp, "edge.mjs"))), wasm = new Uint8Array(fs.readFileSync(path.join(dir, "sculta/sculta.wasm")));
const ctx = { console, ADDONS: {} }; ctx.window = ctx; vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(dir, "page/sculta-engine.js"), "utf8"), ctx, { filename: "sculta-engine.js" });
vm.runInContext("this.t = { p3sBuild, p3sScript, p3sValues }", ctx);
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
fs.rmSync(tmp, { recursive: true });
console.log("sculta prop maker ok:", recipes.map(([, r]) => r.id).join(", "));
