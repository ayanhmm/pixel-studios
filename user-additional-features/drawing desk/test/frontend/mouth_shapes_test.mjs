// Test part of the `addons` group (MouthShapesChecks): node mouth_shapes_test.mjs
// The nine mouth shapes drawn from a mouth (page/mouth-shapes/mouth-geometry.js, pure functions), the "Mouth shapes" group of
// ready-made shapes, and that the page loads and wires the new button. Exits 1 with what failed.
import fs from "fs"; import path from "path"; import assert from "assert"; import { createRequire } from "module"; import { fileURLToPath } from "url";

const here = path.dirname(fileURLToPath(import.meta.url)), desk = path.join(here, "../.."), G = createRequire(import.meta.url)(path.join(desk, "page/mouth-shapes/mouth-geometry.js"));
const LAYERS = ["mouth-a", "mouth-b", "mouth-c", "mouth-d", "mouth-e", "mouth-f", "mouth-g", "mouth-h", "mouth-x"];
let n = 0;
const t = (name, fn) => { try { fn(); n++; } catch (e) { console.error("FAILED: " + name + "\n  " + (e.message || e)); process.exitCode = 1; } };
const house = [{ role: "closed", box: { x: 89, y: 119, w: 22, h: 4.5 }, paints: [{ fill: "none", stroke: "rgb(43, 29, 20)", strokeWidth: 3, area: 99 }] },
  { role: "open", box: { x: 91, y: 113.5, w: 18, h: 15 }, paints: [{ fill: "rgb(94, 26, 26)", stroke: "none", strokeWidth: 0, area: 140 }, { fill: "rgb(228, 106, 106)", stroke: "none", strokeWidth: 0, area: 40 }] }];
const nums = (svg) => [...svg.matchAll(/ (?:d|points)="([^"]*)"/g)].flatMap((m) => m[1].match(/-?[\d.]+/g).map(Number));
const xs = (svg) => { const v = [...svg.matchAll(/ d="([^"]*)"/g)].flatMap((m) => [...m[1].matchAll(/(-?[\d.]+) (-?[\d.]+)/g)].map((p) => +p[1])); return Math.max(...v) - Math.min(...v); };

t("describe reads the colours, line and place of the house mouth", () => {
  const d = G.describe(house);
  assert.deepStrictEqual([d.ink, d.sw, d.inside, d.tongue, d.w, d.rest, d.outline], ["#2b1d14", 3, "#5e1a1a", "#e46a6a", 22, true, false]);
  assert.ok(Math.abs(d.cx - 100) < 0.01 && Math.abs(d.cy - 121.25) < 0.5, `${d.cx},${d.cy}`);
});
t("describe has nothing to read from no mouth", () => { assert.strictEqual(G.describe([]), null); assert.strictEqual(G.describe(null), null); assert.strictEqual(G.describe([{ role: "open", box: { x: 0, y: 0, w: 0, h: 0 }, paints: [] }]), null); });
t("colours are read as the browser reports them", () => {
  assert.deepStrictEqual(["#abc", "rgb(1, 2, 3)", "rgba(1, 2, 3, 0)", "none", "#A1B2C3", "white"].map(G.hex), ["#aabbcc", "#010203", null, null, "#a1b2c3", "#ffffff"]);
});
t("a mouth drawn as one plain fill makes a darker inside and a lighter tongue of it", () => {
  const d = G.describe([{ role: "other", box: { x: 80, y: 100, w: 30, h: 10 }, paints: [{ fill: "#c0392b", area: 100 }] }]);
  assert.strictEqual(d.sw, 0); assert.strictEqual(d.ink, "#c0392b");
  assert.ok(G.luma(d.inside) < G.luma("#c0392b") && G.luma(d.tongue) > G.luma("#c0392b"), JSON.stringify(d));
});

const set = G.shapes(G.describe(house));
t("nine shapes, one per layer, in the order A to H then X", () => {
  assert.deepStrictEqual(set.map((s) => s.layer), LAYERS); assert.deepStrictEqual(set.map((s) => s.letter), "ABCDEFGHX".split(""));
  set.forEach((s) => { assert.ok(s.svg.startsWith("<"), s.layer); assert.ok(!/NaN|undefined|Infinity/.test(s.svg), s.layer + " " + s.svg); assert.ok(s.name && s.hint, s.layer); });
});
t("every shape stays near its mouth", () => {
  const d = G.describe(house);
  set.forEach((s) => nums(s.svg).forEach((v, i) => { const x = i % 2 === 0; assert.ok(x ? Math.abs(v - d.cx) <= d.w * 0.6 : Math.abs(v - d.cy) <= d.w * 0.7, `${s.layer}: ${v}`); }));
});
t("the shapes use the mouth's own colours and line width", () => {
  const all = (l) => set.find((s) => s.layer === l).svg;
  assert.ok(all("mouth-a").includes('stroke="#2b1d14"') && all("mouth-a").includes('stroke-width="3"') && all("mouth-a").includes('fill="none"'));
  ["mouth-c", "mouth-d", "mouth-e", "mouth-h"].forEach((l) => assert.ok(all(l).includes('fill="#5e1a1a"') && all(l).includes('fill="#e46a6a"'), l));
  ["mouth-b", "mouth-d", "mouth-g", "mouth-h"].forEach((l) => assert.ok(all(l).includes('fill="#ffffff"'), l + " shows teeth"));
  assert.ok(!all("mouth-c").includes("stroke="), "no outline when the drawn open mouth has none");
});
t("a different mouth gives different colours, a different size a different scale", () => {
  const red = G.describe([{ role: "closed", box: { x: 60, y: 100, w: 44, h: 8 }, paints: [{ fill: "none", stroke: "#7a1f2b", strokeWidth: 5 }] }]), big = G.shapes(red), a = big.find((s) => s.layer === "mouth-a").svg;
  assert.ok(a.includes('stroke="#7a1f2b"') && a.includes('stroke-width="5"'), a);
  assert.ok(Math.abs(xs(a) / xs(set.find((s) => s.layer === "mouth-a").svg) - 2) < 0.05, "twice as wide a mouth, twice as wide a shape");
  assert.ok(big.every((s) => s.svg.includes("#7a1f2b") || s.svg.includes("#5e1a1a")));
});
t("the shapes differ: only A is a flat line, D is the tallest open mouth, F the smallest", () => {
  const h = (l) => { const ys = [...set.find((s) => s.layer === l).svg.matchAll(/ d="([^"]*)"/g)].flatMap((m) => [...m[1].matchAll(/(-?[\d.]+) (-?[\d.]+)/g)].map((p) => +p[2])); return Math.max(...ys) - Math.min(...ys); };
  assert.ok(h("mouth-a") < 3 && h("mouth-d") > h("mouth-c") && h("mouth-c") > h("mouth-e") && h("mouth-d") > 15);
  assert.strictEqual(new Set(set.map((s) => s.svg)).size, 9);
});
t("frame shows a mouth with room around it", () => { const f = G.frame({ cx: 100, cy: 121, w: 22 }).split(" ").map(Number); assert.ok(f[0] < 89 && f[0] + f[2] > 111 && f[1] < 113 && f[1] + f[3] > 134, f.join(" ")); });

// the ready-made shapes: a group "Mouth shapes" in the characters pack
// (2026-12-16) a pack is a folder: pack.json lists the groups, each group's folder holds one file per shape (in "order")
const packDir = path.join(desk, "user-readymade-shapes/characters"), readJson = (...f) => JSON.parse(fs.readFileSync(path.join(packDir, ...f), "utf8"));
const pack = readJson("pack.json"), cat = pack.categories.find((c) => c.name === "Mouth shapes");
if (cat) cat.shapes = fs.readdirSync(path.join(packDir, cat.folder)).filter((f) => f.endsWith(".json")).map((f) => readJson(cat.folder, f)).sort((a, b) => (a.order ?? 1000) - (b.order ?? 1000));
t("the characters pack has a Mouth shapes group: all nine at once, then each", () => {
  assert.ok(cat, "no group"); assert.strictEqual(cat.shapes.length, 10); assert.ok(/^All nine/.test(cat.shapes[0].name));
  assert.deepStrictEqual(cat.shapes.slice(1).map((s) => s.name[0]), "ABCDEFGHX".split(""));
  assert.ok(pack.categories.findIndex((c) => c.name === "Mouth shapes") > pack.categories.findIndex((c) => c.name === "Mouths (open, talking)"), "beside the other mouths");
});
const groups = (svg) => [...svg.matchAll(/<g data-desk-layer="([^"]+)">/g)].map((m) => m[1]);
t("each shape draws on its own lip-sync layer; all nine puts X first so it's the one showing", () => {
  assert.deepStrictEqual(groups(cat.shapes[0].svg).sort(), [...LAYERS].sort()); assert.strictEqual(groups(cat.shapes[0].svg)[0], "mouth-x");
  cat.shapes.slice(1).forEach((s, i) => assert.deepStrictEqual(groups(s.svg), [LAYERS[i]], s.name));
  cat.shapes.forEach((s) => { assert.ok(!/NaN|undefined/.test(s.svg), s.name); assert.ok(new RegExp(`viewBox="${cat.viewBox}"`).test(s.svg), s.name); });
});

// the page: the scripts are loaded and the button is on the board
const addon = JSON.parse(fs.readFileSync(path.join(desk, "addon.json"), "utf8")), read = (f) => fs.readFileSync(path.join(desk, f), "utf8");
t("addon.json loads the geometry and the board part, and the desk wires them", () => {
  assert.ok(addon.scripts.includes("page/mouth-shapes/mouth-geometry.js") && addon.scripts.includes("page/mouth-shapes/make-mouths.js"));
  const open = read("page/board/open.js");
  assert.ok(open.includes("Make all mouth shapes from this mouth") && open.includes("dc-mouth-make") && open.includes("dcMouths(b);"), "the button");
  assert.ok(/<details class="dc-mouths"/.test(open) && !/dc-mouths"[^>]* open/.test(open), "closed at first");
  const mk = read("page/mouth-shapes/make-mouths.js");
  assert.ok(mk.includes("pushUndo()") && mk.includes("confirm(") && !/fetch\(/.test(mk), "undo, confirm, no network");
  assert.ok(!/\.remove\(\)|removeChild/.test(mk), "never deletes the user's own layers");
});
console.log(`${n} mouth shape checks passed`);
