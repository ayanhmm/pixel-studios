// Test part of the `explainer_blocks` group: node explainer_blocks.mjs
// The add-on's page code (timing, drawing, the six blocks) and the studio's hook for add-on layers
// (static/js/scene-render/context.js), run for real in node: each block draws from the scene's time alone (the same
// scene twice is the same text), adds its own moments, takes its moment from the scene's words, keeps to its box and
// escapes what it shows; a scene without blocks, or without the add-on, is drawn as before.
import fs from "fs"; import vm from "vm"; import path from "path"; import assert from "assert"; import { fileURLToPath } from "url";

const here = path.dirname(fileURLToPath(import.meta.url)), addon = path.join(here, "../.."), root = path.join(addon, "../.."), studio = path.join(root, "static/js");
const blocksDir = path.join(addon, "user-accessible-functionalities");
const dirs = (only) => fs.readdirSync(blocksDir).filter((d) => fs.statSync(path.join(blocksDir, d)).isDirectory() && (!only || only.includes(d))).sort();
const load = (ctx, f) => vm.runInContext(fs.readFileSync(f, "utf8"), ctx, { filename: f });
// (2027-01-02) The studio's list of add-ons as the page gets it (AddOnData.out): each block's id, name, what it does, order and
// the name its card has where that differs, from its addon.json: where the blocks' names and order come from now.
const listed = (only) => dirs(only).map((d) => JSON.parse(fs.readFileSync(path.join(blocksDir, d, "addon.json"), "utf8")))
  .map((m) => ({ id: m.id, name: m.name, what: m.what, ...(Number.isFinite(m.order) ? { order: m.order } : {}), ...(m.block_name ? { block_name: m.block_name } : {}) }));
function page(withAddOn, only) {
  const c = { console, Intl, Math, JSON, Number, String, Object, Array, Set, Map, Promise, isFinite, setTimeout: () => 0, fetch: async () => ({ ok: false }), S: { addons: withAddOn ? listed(only) : [], videos: [] }, ADDONS: {} };
  vm.createContext(c);
  load(c, path.join(studio, "scene-render/context.js"));
  if (withAddOn) {
    for (const f of JSON.parse(fs.readFileSync(path.join(addon, "addon.json"), "utf8")).scripts) load(c, path.join(addon, f));
    for (const d of dirs(only)) for (const f of JSON.parse(fs.readFileSync(path.join(blocksDir, d, "addon.json"), "utf8")).scripts) load(c, path.join(blocksDir, d, f));
  }
  return new Proxy(c, { get: (t, k) => (typeof k === "string" && /^[A-Za-z_$][\w$]*$/.test(k) ? vm.runInContext(k, t) : t[k]) });
}
// A scene's drawing context, the parts the blocks use (as sceneCtx makes them).
function ctxOf(items, { D = 8, words = 6 } = {}) {
  const EV = { start: 0, end: D };
  for (let n = 0; n < words; n++) EV[`word:${n}`] = 0.5 + n * 0.6;
  const ctx = { id: "psT", D, kf: [], EV, settings: { explainers: items }, opts: {}, fontCss: () => "font-family:'X';font-weight:700" };
  ctx.at = (when, off) => { const t = EV[when]; return Number.isFinite(t) ? Math.max(0, t + (Number(off) || 0)) : null; };
  return ctx;
}
const P = page(true);
const draw = (items, o) => { const ctx = ctxOf(items, o); const html = P.sceneAddOnLayers(ctx); return { html, kf: ctx.kf.join("\n"), EV: JSON.parse(JSON.stringify(ctx.EV)) }; };

// ---- the six blocks are there, in order, and each sample draws
const ids = JSON.parse(JSON.stringify(P.XB_BLOCKS.map((b) => b.id)));
assert.deepStrictEqual(ids, ["quiz", "timeline", "chart", "comic-panels", "map", "manim-clips"], "the six blocks, in their order");
assert.deepStrictEqual(JSON.parse(JSON.stringify(P.XB_BLOCKS.map((b) => b.name))), ["Quiz", "Timeline", "Chart", "Comic panels", "Map", "Manim clip"],
  "(2027-01-02) their names from their addon.json, as they were (the Manim card's own name)");
for (const b of P.XB_BLOCKS) {
  if (!b.sample) continue;
  const one = draw([{ block: b.id, data: b.sample }]), two = draw([{ block: b.id, data: b.sample }]);
  assert(one.html.includes(`xb-${b.id}`) && one.html.length > 200, b.id + ": drawn");
  assert.strictEqual(one.html + one.kf, two.html + two.kf, b.id + ": the same scene twice is the same");
  assert(!/<script|on\w+=/i.test(one.html), b.id + ": no scripts");
  assert(!/NaN|undefined|Infinity/.test(one.html + one.kf), b.id + ": no broken numbers");
  for (const m of one.kf.matchAll(/@keyframes ([\w-]+)\{/g)) assert(m[1].startsWith("psT-xb-"), b.id + ": its keyframes are named after the scene: " + m[1]);
}

// ---- moments: each block's own, and a block timed to a word
const quiz = draw([{ block: "quiz", when: "word:2", offset: 0.5, data: { question: "2 + 2?", options: ["3", "4"], answer: 1, think: 2 } }]);
assert.strictEqual(quiz.EV["quiz:0:in"], 1.7 + 0.5, "the quiz comes at word 2 + 0.5 s");
assert(quiz.EV["quiz:0:reveal"] > quiz.EV["quiz:0:in"] + 2, "the answer after the countdown");
assert(Number.isFinite(quiz.EV["quiz:0:option:1"]), "each option's moment");
const late = draw([{ block: "quiz", data: { question: "Q", options: ["a", "b"], answer: 0, think: 1, reveal: { when: "word:5" } } }]);
assert.strictEqual(late.EV["quiz:0:reveal"], 0.5 + 5 * 0.6, "the answer shown at a word of its own");
const tl = draw([{ block: "timeline", data: { points: [{ date: "1900", label: "a" }, { date: "1950", label: "b" }, { date: "2000", label: "c", when: "word:5" }] } }]);
assert(tl.EV["timeline:0:point:0"] < tl.EV["timeline:0:point:1"] && tl.EV["timeline:0:point:2"] === 3.5, "a timeline's points in order, one at its word");
const ch = draw([{ block: "chart", data: { kind: "number", values: [{ label: "people", value: 1400000000 }], grouping: "indian", suffix: "+" } }]);
assert(ch.html.includes("1,40,00,00,000+"), "a counted number ends at its value, grouped the Indian way");
assert(Number.isFinite(ch.EV["chart:0:value:0"]), "the number's moment");
const bars = draw([{ block: "chart", data: { kind: "bar", values: [{ label: "A", value: 1 }, { label: "B", value: 3 }] } }]);
assert(bars.EV["chart:0:value:1"] > bars.EV["chart:0:value:0"], "bars grow one after another");
const comic = draw([{ block: "comic-panels", data: { camera: true, panels: [{ bubble: "<b>Hi</b> & bye", caption: "x" }, { bubble: "Two" }] } }]);
assert(comic.html.includes("&lt;b&gt;Hi&lt;/b&gt; &amp; bye") && !comic.html.includes("<b>Hi"), "what a block shows is escaped");
assert(Number.isFinite(comic.EV["comic-panels:0:panel:1"]), "each panel's moment");
const map = draw([{ block: "map", data: { route: true, pins: [{ label: "Delhi", lat: 28.6, lon: 77.2 }, { label: "Mumbai", lat: 19.1, lon: 72.9 }] } }]);
assert(map.html.includes("Delhi") && map.html.includes("<svg") && Number.isFinite(map.EV["map:0:pin:1"]), "a map with its pins");
// outlines (as read from a GeoJSON file) drawn as land
P.XB_GEO.rings.india = P.xbGeoRingsOf({ type: "FeatureCollection", features: [{ type: "Feature", geometry: { type: "Polygon", coordinates: [[[68, 8], [97, 8], [97, 35], [68, 35], [68, 8]]] } }] });
const land = draw([{ block: "map", data: { outline: "india", pins: [{ label: "Delhi", lat: 28.6, lon: 77.2 }] } }]);
assert(/<path d="M-?[\d.]+ -?[\d.]+L[^"]+Z" fill="#efe6cf"/.test(land.html) && !map.html.includes("#efe6cf"), "a map's land from its outlines");
const clip = draw([{ block: "manim-clips", data: { url: "/user-data/media/videos/files/m.mp4", duration: 3, width: 1280, height: 720 } }]);
assert(clip.html.includes('src="/user-data/media/videos/files/m.mp4#t=0"') && /data-duration="3"/.test(clip.html), "a Manim clip plays its Catalog video for its length");
assert(!clip.html.includes("autoplay"), "…and plays only by the renderer's clock in a made scene");
assert.strictEqual(draw([{ block: "manim-clips", data: {} }]).html, "", "a Manim block with no clip draws nothing");

// ---- a block's box: placed, timed, gone at its length
const placed = draw([{ block: "chart", length: 3, place: { x: 30, y: 70, w: 40 }, data: { kind: "number", values: [{ value: 5 }] } }]);
assert(/left:30%;top:70%;width:40%/.test(placed.html) && placed.EV["chart:0:out"] === 3, "placed where asked, out at its length");
const three = draw(Array.from({ length: 5 }, () => ({ block: "chart", data: { kind: "number", values: [{ value: 1 }] } })));
assert.strictEqual((three.html.match(/class="xb xb-chart"/g) || []).length, 3, "at most 3 blocks a scene");
assert.strictEqual(draw([{ block: "nope", data: {} }, { block: "quiz", data: { question: "Q", options: ["a", "b"] } }]).html.includes("xb-quiz"), true, "an unknown block is left out, the rest drawn");

// ---- without blocks, or without the add-on: as before
assert.strictEqual(draw([]).html, "", "no blocks: nothing");
const none = ctxOf([]); P.sceneAddOnLayers(none); assert.strictEqual(none.kf.length, 0, "no blocks: no keyframes");
const bare = page(false), bctx = ctxOf([{ block: "quiz", data: { question: "Q", options: ["a", "b"] } }]);
assert.strictEqual(bare.sceneAddOnLayers(bctx), "", "without the add-on: nothing");
// one block's folder alone: the others are simply not there
const onlyQuiz = page(true, ["quiz"]);
assert.deepStrictEqual(JSON.parse(JSON.stringify(onlyQuiz.XB_BLOCKS.map((b) => b.id))), ["quiz"], "only the quiz folder: only the quiz");
const oc = ctxOf([{ block: "map", data: { pins: [{ lat: 1, lon: 1 }] } }, { block: "quiz", data: { question: "Q", options: ["a", "b"] } }]);
const oh = onlyQuiz.sceneAddOnLayers(oc);
assert(oh.includes("xb-quiz") && !oh.includes("xb-map"), "a block whose folder isn't there is left out");
// ---- (2026-12-28) Look: every part's colour and size. Each part a block lists changes what is drawn, the server knows the
// same names, and only what was changed counts
{
  const java = fs.readFileSync(path.join(addon, "server/validation/OverlayLook.java"), "utf8"), named = (map, id) => { const at = java.indexOf(`Map<String, List<String>> ${map}`), line = java.slice(at).split("\n").find((l) => l.includes(`"${id}", List.of(`)); return [...line.slice(line.indexOf("List.of(")).matchAll(/"([\w]+)"/g)].map((m) => m[1]); };
  P.XB_GEO.rings.World = P.xbGeoRingsOf(JSON.parse(fs.readFileSync(path.join(blocksDir, "map/resources/outlines/World.geojson"), "utf8")));
  const samples = { chart: [{}, { kind: "line" }, { kind: "number" }], quiz: [{}], timeline: [{}], "comic-panels": [{}], map: [{}], "manim-clips": [{ url: "/x.mp4", duration: 3 }] };
  for (const b of P.XB_BLOCKS) {
    const seen = { COLOURS: new Set(), SIZES: new Set() };
    for (const more of samples[b.id]) {
      const data = { ...(b.sample || {}), ...more }, lk = P.xbLook(b, data, {}), at = (look) => { const o = draw([{ block: b.id, data, look }]); return o.html + o.kf; }, plain = at({ theme: "dark" });
      assert.strictEqual(plain, at({ theme: "dark", colours: {}, sizes: {} }), b.id + ": nothing changed, nothing different");
      for (const [k, name] of lk.colours) { seen.COLOURS.add(k.replace(/_\d$/, "_")); assert(name && at({ theme: "dark", colours: { [k]: "#12ab9f" } }).replace(/18,171,159/g, "#12ab9f").includes("#12ab9f"), `${b.id}: the colour “${k}” is drawn`); }
      for (const [k, name, lo, hi] of lk.sizes) { seen.SIZES.add(k); for (const v of [lo, hi]) { const o = at({ theme: "dark", sizes: { [k]: v } }); assert(!/NaN|undefined|Infinity/.test(o), `${b.id}: ${k} at ${v}: no broken numbers`); }
        assert(name && at({ theme: "dark", sizes: { [k]: lo } }) !== at({ theme: "dark", sizes: { [k]: hi } }), `${b.id}: the size “${k}” changes it`); }
      assert(!at({ theme: "dark", colours: { nothing: "red" }, sizes: { nothing: 3, height: "x" } }).includes("NaN"), b.id + ": a part it doesn't have is passed over");
    }
    const own = b.panel === false ? [] : ["panel"], ownS = b.panel === false ? [] : ["solid", "corners", "padding"];
    assert.deepStrictEqual([...seen.COLOURS].sort(), [...own, ...named("COLOURS", b.id)].sort(), b.id + ": the server knows its colours");
    assert.deepStrictEqual([...seen.SIZES].sort(), [...ownS, ...named("SIZES", b.id)].sort(), b.id + ": the server knows its sizes");
  }
  assert.strictEqual(P.xbHex("rgba(255,255,255,.5)", "#000000"), "#808080", "a see-through colour as it looks on the panel");
}
// (2026-12-28) a map: the built-in world has its land where it is, and can be drawn without borders
{
  const world = P.xbGeoRingsOf(JSON.parse(fs.readFileSync(path.join(blocksDir, "map/resources/outlines/World.geojson"), "utf8")));
  const on = (lon, lat) => world.filter((r) => r.reduce((c, [x, y], k) => { const [u, v] = r[(k + r.length - 1) % r.length]; return (y > lat) !== (v > lat) && lon < ((u - x) * (lat - y)) / (v - y) + x ? !c : c; }, false)).length;
  for (const [n, lon, lat] of [["Delhi", 77.21, 28.61], ["Paris", 2.35, 48.85], ["Nairobi", 36.82, -1.29], ["Brasilia", -47.9, -15.8], ["Denver", -105, 39.7], ["Alice Springs", 133.9, -23.7]]) assert(on(lon, lat) > 0, n + " is on land");
  for (const [n, lon, lat] of [["mid Atlantic", -35, 30], ["Bay of Bengal", 88, 14], ["Pacific", -140, 0]]) assert.strictEqual(on(lon, lat), 0, n + " is sea");
  P.XB_GEO.rings.World = world;
  const d = P.xbBlock("map").sample, one = draw([{ block: "map", data: d }]).html, two = draw([{ block: "map", data: { ...d, borders: true } }]).html;
  assert(one.split("<path").length === two.split("<path").length + 1 && one !== two, "without borders the coast is a line of its own under the land");
  assert(draw([{ block: "map", data: d, look: { sizes: { coast: 300 } } }]).html !== one, "the coast's thickness");
}

console.log("smart overlays: ok");
