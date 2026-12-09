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
  return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength);
}

let p3sRecipes = null;
async function p3sLoadRecipes() {
  if (p3sRecipes) return p3sRecipes;
  const r = await fetch("/api/sculta-prop-maker/recipes");
  if (!r.ok) throw new Error("The Sculta recipes couldn't be loaded.");
  p3sRecipes = (await r.json()).recipes || [];
  return p3sRecipes;
}
if (typeof ADDONS !== "undefined" && ADDONS["3d-player"]?.propEngines) {
  ADDONS["3d-player"].propEngines.push({ id: "sculta", label: "Sculta", recipes: p3sLoadRecipes, build: (recipe, values) => p3sBuild(recipe, values) });
}
