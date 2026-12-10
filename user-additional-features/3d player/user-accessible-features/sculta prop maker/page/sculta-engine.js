// Sculta prop maker (2026-12-09): props made with Sculta (sculta-3d 0.4.6, GPL-3.0-or-later, https://github.com/wrong-nebula/sculta),
// a small solid-modelling engine run in the page as WebAssembly. Its files are in this add-on's sculta/ folder (edge.js is its
// lib/edge.mjs under another name so the studio serves it as a script; sculta.wasm and LICENSE unchanged). THIS FILE AND THIS FOLDER ARE
// THE ONLY PLACE SCULTA IS USED: nothing outside this folder imports it, and the studio's core and other add-ons never touch it.
// Its licence is the GPL: see README.md here before this folder goes anywhere else.
// A recipe (recipes/*.json, one per prop) has sliders and a script with {slider} placeholders; the script is made from the slider
// values (numbers held to their range, choices to the recipe's own list) and Sculta builds the .glb. Nobody types a script.
// Names start with p3s.

const P3S_BASE = "/addons/sculta-prop-maker/sculta/";

/** The values a recipe will use: its defaults, then the given ones, each number held to its range, each choice to its options, each colour #rrggbb. */
function p3sValues(recipe, given = {}) {
  const out = {};
  for (const p of recipe.params || []) {
    const v = given[p.key];
    if (p.type === "number") { const n = Number(v); out[p.key] = Number.isFinite(n) ? Math.max(p.min, Math.min(p.max, p.integer ? Math.round(n) : n)) : p.def; }
    else if (p.type === "choice") out[p.key] = p.options.includes(v) ? v : p.def;
    else if (p.type === "color") out[p.key] = /^#[0-9a-f]{6}$/i.test(String(v)) ? String(v).toLowerCase() : p.def;
    else throw new Error("A recipe slider has a kind the maker doesn't know: " + p.type);
  }
  return out;
}

/** The Sculta script of a recipe with the values. Every placeholder must be a slider of the recipe, and a choice gives the recipe's own text for it. */
function p3sScript(recipe, given) {
  const vals = p3sValues(recipe, given), byKey = Object.fromEntries((recipe.params || []).map((p) => [p.key, p]));
  const text = (key) => {
    const p = byKey[key];
    if (!p) throw new Error("A recipe script uses a slider it doesn't have: " + key);
    const v = vals[key];
    if (p.type === "number") return String(Math.round(v * 100000) / 100000);
    if (p.type === "color") return [1, 3, 5].map((i) => (Math.round(parseInt(v.slice(i, i + 2), 16) / 255 * 1000) / 1000)).join(",");
    const m = p.map?.[v];
    if (typeof m !== "string" || !/^[-0-9.,\s]+$/.test(m)) throw new Error("A recipe choice has no colour for " + String(v).slice(0, 20));
    return m;
  };
  return (recipe.script || []).map((line) => String(line).replace(/\{([A-Za-z][A-Za-z0-9]*)\}/g, (_, k) => text(k))).join("\n");
}

let p3sLoading = null;
/** Sculta's engine from the page's own files (fetched once). */
function p3sPageEngine() {
  return (p3sLoading ||= (async () => {
    const [mod, wasm] = await Promise.all([import(P3S_BASE + "edge.js"), fetch(P3S_BASE + "sculta.wasm").then((r) => { if (!r.ok) throw new Error("Sculta's wasm file couldn't be loaded (" + r.status + ")"); return r.arrayBuffer(); })]);
    return { mod, wasm: new Uint8Array(wasm) };
  })().catch((e) => { p3sLoading = null; throw e; }));
}

/** The recipe's prop as a .glb (an ArrayBuffer). engine: {mod, wasm} (the page's own when left out; a test gives its own). */
async function p3sBuild(recipe, values, engine) {
  const eng = engine || (await p3sPageEngine());
  const code = p3sScript(recipe, values);
  let bytes;
  try { bytes = await eng.mod.exportMesh(code, "glb", { scene: true, strict: true, wasm: eng.wasm }); }
  catch (e) { throw new Error("Sculta couldn't make that: " + String(e?.message || e).replace(/^ERR:\s*/, "").slice(0, 200)); }
  if (!bytes?.length || String.fromCharCode(...bytes.slice(0, 4)) !== "glTF") throw new Error("Sculta made no model.");
  return p3sTagParts(bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength), recipe.named, recipe.pivots);
}

/** Marks the .glb's nodes that are named parts (Sculta names each node after its script line: s1, s2…), so movements can turn them. */
function p3sTagParts(glb, named, pivots = {}) {
  if (!named || !Object.keys(named).length) return glb;
  const dv = new DataView(glb), len = dv.getUint32(12, true), json = JSON.parse(new TextDecoder().decode(new Uint8Array(glb, 20, len)));
  for (const node of json.nodes || []) { const n = Object.hasOwn(named, node.name) ? named[node.name] : ""; if (/^[a-z][a-z0-9-]{0,30}$/.test(n)) node.extras = { ...(node.extras || {}), psPart: n, ...(["top", "bottom", "left", "right"].includes(pivots?.[n]) ? { psPivot: pivots[n] } : {}) }; }
  let js = new TextEncoder().encode(JSON.stringify(json));
  const pad = (4 - (js.length % 4)) % 4; if (pad) { const j2 = new Uint8Array(js.length + pad).fill(0x20); j2.set(js); js = j2; }
  const rest = new Uint8Array(glb, 20 + len), out = new Uint8Array(20 + js.length + rest.length), o = new DataView(out.buffer);
  o.setUint32(0, 0x46546c67, true); o.setUint32(4, 2, true); o.setUint32(8, out.length, true); o.setUint32(12, js.length, true); o.setUint32(16, 0x4e4f534a, true);
  out.set(js, 20); out.set(rest, 20 + js.length);
  return out.buffer;
}

let p3sRecipes = null;
async function p3sLoadRecipes() {
  if (p3sRecipes) return p3sRecipes;
  const r = await fetch("/api/sculta-prop-maker/recipes");
  if (!r.ok) throw new Error("The Sculta recipes couldn't be loaded.");
  p3sRecipes = (await r.json()).recipes || [];
  return p3sRecipes;
}
/** A drawing (the Draw a prop form's shapes) as a recipe with one slider, Size. A shape marked "hole" is cut out of every other.
 *  The drawing's y is up and z comes forward; Sculta's z is up and -y comes forward. */
function p3sFromShapes(shapes, name) {
  const n = (v) => Math.round((Number(v) || 0) * 1000) / 1000, S = (v) => `${n(v)}*{size}`;
  const finish = { matte: [0, 0.85], shiny: [0.1, 0.25], metal: [0.9, 0.35], glow: [0, 0.4] };
  const body = (s) => {
    const solid = { box: "box(1,1,1)", cylinder: "cyl(0.5,1)", cone: "cone(0.5,0.001,1)", ball: "sphere(0.5)", ring: "torus(0.4,0.1) | rot(90,0,0)" }[s.shape];
    if (!solid) throw new Error("That shape isn't known: " + s.shape);
    const depth = s.shape === "ring" ? s.d * 5 : s.d;
    return `${solid} | scale(${S(s.w)},${S(depth)},${S(s.h)}) | rot(${n(s.rx)},${n(-s.rz)},${n(s.ry)}) | move(${S(s.x)},${S(-s.z)},${S(s.y)})`;
  };
  const holes = shapes.filter((s) => s.hole);
  const named = Object.fromEntries(shapes.filter((s) => !s.hole).map((s, i) => [`s${i + 1}`, s.part || ""]).filter(([, p]) => p));
  const pivots = Object.fromEntries(shapes.filter((s) => !s.hole && s.part && s.pivot).map((s) => [s.part, s.pivot]));
  const script = shapes.filter((s) => !s.hole).map((s, i) => {
    const [metal, rough] = finish[s.finish] || finish.matte, c = /^#[0-9a-f]{6}$/i.test(s.color) ? s.color : "#888888";
    const rgb = [1, 3, 5].map((k) => n(parseInt(c.slice(k, k + 2), 16) / 255)).join(",");
    return `s${i + 1} = ${body(s)}${holes.map((h) => ` | cut(${body(h)})`).join("")} | mat("m${i + 1}", color=(${rgb}), metallic=${metal}, roughness=${rough})`;
  });
  return { id: "drawn", name: String(name).slice(0, 40), what: "Drawn from scratch.", params: [{ key: "size", label: "Size", type: "number", min: 0.25, max: 3, step: 0.05, def: 1 }], script, named, pivots };
}
async function p3sSave(recipe) {
  const kept = await p3dSaveRecipe("/api/sculta-prop-maker/recipes", recipe);
  p3sRecipes = null;
  return kept;
}
if (typeof ADDONS !== "undefined" && ADDONS["3d-player"]?.propEngines) {
  ADDONS["3d-player"].propEngines.push({ id: "sculta", label: "Sculta", credit: "Based on Sculta by wrong-nebula (GPL-3.0).", recipes: p3sLoadRecipes, build: (recipe, values) => p3sBuild(recipe, values), fromShapes: p3sFromShapes, save: p3sSave, holes: true });
}
