// 3D words: the five 3D fonts (2026-12-26, owner: "create 4-5 3d fonts which can be used to insert 3d words in a 3d video"). w3Build makes a .glb of some words: they stand on the ground, face the
// front, and carry what they were made from (extras.words), so they can be opened and changed again. What can be chosen is in catalog/word-fonts.json. Names start with w3.

const W3_LETTERS = { blocks: `600 100px "Avenir Next", "Segoe UI", "Helvetica Neue", Arial, sans-serif`, bubble: `700 100px "Arial Rounded MT Bold", ui-rounded, "Hiragino Maru Gothic ProN", "Trebuchet MS", sans-serif`, carved: `700 100px Georgia, "Times New Roman", serif`, neon: `600 100px "Avenir Next", "Segoe UI", "Trebuchet MS", sans-serif`, title: `400 100px Impact, "Arial Black", "Haettenschweiler", sans-serif` };
const W3_BOARDS = { wood: ["#8a5a33", 0, 0.9], dark: ["#1b1d24", 0, 0.8], white: ["#f3f1ea", 0, 0.8] }, W3_FINISH = { matte: [0, 0.85], shiny: [0, 0.22], metal: [0.35, 0.3], glow: [0, 0.6] };
const w3Shade = (hex, k) => `#${[1, 3, 5].map((i) => Math.max(0, Math.min(255, Math.round(parseInt(hex.slice(i, i + 2), 16) * k))).toString(16).padStart(2, "0")).join("")}`;

/** The letters as solids, a capital 1 high, in heaps by material: Map name → {heap, colour, finish}. Everything is around x 0; z 0 is the middle of their thickness. */
function w3Heaps(THREE, font, v, lines) {
  const heaps = new Map(), heap = (name, colour, finish = v.finish) => { if (!heaps.has(name)) heaps.set(name, { ...w3Heap(), colour, finish }); return heaps.get(name); }, D = v.depth / v.size, css = W3_LETTERS[font];
  if (font === "blocks") {
    const { rows, high } = w3Squares(lines, css), c = 1 / high, wide = rows[0].length, on = (x, y) => !!rows[y]?.[x], shades = [1, 0.9, 1.08].map((k, i) => [heap(`cube ${i}`, w3Shade(v.colour, k)), heap(`side ${i}`, w3Shade(v.side, k))]);
    rows.forEach((r, y) => r.forEach((full, x) => { if (!full) return; const [front, side] = shades[(x * 7 + y * 13 + x * y) % 3], a = [(x - wide / 2) * c, -(y + 1) * c, -D / 2], b = [a[0] + c, a[1] + c, D / 2]; w3Box(front, a, b, [1, 1, 0, 0, 0, 0]); w3Box(side, a, b, [0, 0, !on(x + 1, y), !on(x - 1, y), !on(x, y - 1), !on(x, y + 1)]); }));
    return heaps;
  }
  const ink = w3Ink(lines, css, { bubble: 8, neon: 2 }[font] || 0), k = 1 / ink.cap, off = { bubble: 0.5, neon: 0.4 }[font] || 0.3, loops = w3Edges(ink).map((l) => w3Simple(l, off).map(([x, y]) => [(x - ink.W / 2) * k, y * k])).filter((l) => l.length > 2 && Math.abs(w3Area(l)) > 2e-4);
  if (font === "neon") { const thick = Math.max(0.018, Math.min(0.05, D * 0.35)); loops.forEach((l) => w3Tube(l, thick, heap("tube", v.colour))); return heaps; }
  const front = heap("front", v.colour), side = heap("side", v.side), z = D / 2, up = Math.SQRT1_2;
  const band = { bubble: () => { const b = 0.075, h = Math.min(z, 0.16), arc = [0, 1, 2, 3].map((i) => { const a = i / 3 * Math.PI / 2; return { inset: b * (1 - Math.sin(a)), z: z - h * (1 - Math.cos(a)), n: [Math.sin(a), Math.cos(a)], heap: front }; }); arc[3].heap = side; return [...arc, ...arc.slice(0, 3).reverse().map((p) => ({ ...p, z: -p.z, n: [p.n[0], -p.n[1]], heap: side }))]; },
    carved: () => { const b = 0.036, h = Math.min(z, 0.07); return [{ inset: b, z, n: [up, up], flat: true, heap: front }, { inset: 0, z: z - h, n: [1, 0], flat: true, heap: side }, { inset: 0, z: -z, n: [1, 0] }]; },
    title: () => [{ inset: 0.012, z, n: [up, up], flat: true, heap: front }, { inset: 0, z: z - 0.012, n: [1, 0], flat: true, heap: side }, { inset: 0, z: -z, n: [1, 0] }] }[font]();
  if (font === "bubble") band.splice(4, 0, { inset: 0, z: -(z - Math.min(z, 0.16)), n: [1, 0], heap: side });
  for (const letter of w3Letters(loops)) w3Solid(THREE, letter, band, { front, back: side });
  return heaps;
}
/** Words as a .glb (an ArrayBuffer). font: one of the catalog's; values: whole ones (heldValues). */
async function w3Build(font, values) {
  const { THREE } = await PS3D.lib(await PS3D.fetchSrcs()), lines = String(values.text || "").split("\n").map((l) => l.trim()).filter(Boolean); if (!lines.length) throw new Error("Write the words first.");
  const heaps = w3Heaps(THREE, font, values, lines), rough = w3Roughen(heaps, values), lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity]; for (const h of heaps.values()) for (let i = 0; i < h.pos.length; i++) { const a = i % 3, x = h.pos[i]; if (x < lo[a]) lo[a] = x; if (x > hi[a]) hi[a] = x; }
  if (!Number.isFinite(lo[0])) throw new Error("These words have no letters that can be drawn.");
  if (values.board !== "none") { const [colour] = W3_BOARDS[values.board], b = { ...w3Heap(), colour, finish: "matte" }, m = 0.22; w3Box(b, [lo[0] - m, lo[1] - m, lo[2] - 0.1], [hi[0] + m, hi[1] + m, lo[2] - (font === "neon" ? 0.02 : 0)]); heaps.set("board", b); lo[1] -= m; lo[2] -= 0.1; }
  const surface = w3Dress(heaps, values), skip = (k) => (k === "rough" || k === "bumps" ? !(values.rough > 0) : ["made", "worn", "dirty", "glow"].includes(k) && !surface?.[k]);
  const kept = Object.fromEntries(Object.entries(values).filter(([k]) => !skip(k)));   // words made before Rough and Surface are kept the same
  return w3File(heaps, values, [-(lo[0] + hi[0]) / 2, -lo[1], -(lo[2] + hi[2]) / 2], { font, values: kept }, surface);
}
/** Rough (2026-12-27): small bumps on the letters (not on glowing ones or the board), values.bumps wide in blocks of a scene. Off at 0. */
function w3Roughen(heaps, values) {
  const rough = Math.max(0, Math.min(1, Number(values.rough) || 0)); if (!rough || typeof wdRough !== "function") return;
  const size = Math.max(0.02, Math.min(1, Number(values.bumps) || 0.15)) / Math.max(0.1, values.size || 1);
  for (const h of heaps.values()) { if (h.finish === "glow" || !h.pos.length) continue;
    const r = wdRough(h.pos, h.nor, null, rough * size * 0.35, size, 50, 60000), pos = [], nor = [];
    for (const i of r.idx) { pos.push(r.pos[i * 3], r.pos[i * 3 + 1], r.pos[i * 3 + 2]); nor.push(r.nor[i * 3], r.nor[i * 3 + 1], r.nor[i * 3 + 2]); }
    h.pos = pos; h.nor = nor; }
}
/** The Surface section (world-surface.js, 2026-12-27): what the letters are made of (not glowing ones or the board), and their corners' still shading.
 *  Returns {made, worn, dirty, glow} for the file, or null when none is set (the words are then as before). */
function w3Dress(heaps, values) {
  const s = typeof wdSurfaceOf === "function" ? wdSurfaceOf(values) : null; if (!s) return null;
  const made = wdMadeOf(s.made, (typeof S !== "undefined" && S?.images) || []), all = [...heaps.entries()].filter(([n, h]) => n !== "board" && h.finish !== "glow" && h.pos.length);
  const pos = new Float32Array(all.reduce((t, [, h]) => t + h.pos.length, 0)), nor = new Float32Array(pos.length); let at = 0;
  for (const [, h] of all) { pos.set(h.pos, at); nor.set(h.nor, at); at += h.pos.length; }
  const shade = wdCorners(pos, nor); at = 0;
  for (const [, h] of all) { h.shade = shade.slice(at / 3, at / 3 + h.pos.length / 3); at += h.pos.length;
    if (made) { if (made.color && !made.maps) h.colour = made.color; h.made = [made.color && !made.maps ? made.metal : W3_FINISH[h.finish][0], made.rough]; } }
  return s;
}
/** Soft shading for every corner, so letters look solid in a land that has no lights: lightest on top and in front, darker at the sides and below. Glowing ones have none. */
function w3Shading({ nor, finish, shade }) { const out = new Float32Array(nor.length); for (let i = 0; i < nor.length; i += 3) out[i] = out[i + 1] = out[i + 2] = finish === "glow" ? 1 : Math.min(1, 0.72 + 0.16 * nor[i + 1] + 0.28 * Math.max(0, nor[i + 2]) - 0.06 * nor[i]) * (shade ? shade[i / 3] : 1); return out; }
function w3File(heaps, values, shift, words, surface) {
  const json = { asset: { version: "2.0", generator: "Pixel Studios 3D words" }, scene: 0, scenes: [{ nodes: [0], ...(surface ? { extras: { psSurface: surface } } : {}) }], nodes: [{ mesh: 0, name: "words" }], meshes: [{ primitives: [] }], materials: [], accessors: [], bufferViews: [], extras: { words } }, parts = []; let size = 0;
  const put = (arr, more) => { json.bufferViews.push({ buffer: 0, byteOffset: size, byteLength: arr.byteLength, target: 34962 }); parts.push(new Uint8Array(arr.buffer)); size += arr.byteLength; return json.accessors.push({ bufferView: json.bufferViews.length - 1, componentType: 5126, count: arr.length / 3, type: "VEC3", ...more }) - 1; }, line = (hex) => [1, 3, 5].map((i) => (parseInt(hex.slice(i, i + 2), 16) / 255) ** 2.2);
  for (const [name, h] of heaps) { if (!h.pos.length) continue; const pos = new Float32Array(h.pos.length), min = [Infinity, Infinity, Infinity], max = [-Infinity, -Infinity, -Infinity]; for (let i = 0; i < pos.length; i++) { const a = i % 3; pos[i] = (h.pos[i] + shift[a]) * values.size; min[a] = Math.min(min[a], pos[i]); max[a] = Math.max(max[a], pos[i]); }
    const [metallicFactor, roughnessFactor] = h.made || W3_FINISH[h.finish], c = line(h.colour); json.materials.push({ name, pbrMetallicRoughness: { baseColorFactor: [...c, 1], metallicFactor, roughnessFactor }, ...(h.finish === "glow" ? { extras: { glow: true } } : {}), emissiveFactor: c.map((x) => x * (h.finish === "glow" ? 0.85 : 0.14)) });
    json.meshes[0].primitives.push({ attributes: { POSITION: put(pos, { min, max }), NORMAL: put(new Float32Array(h.nor)), COLOR_0: put(w3Shading(h)) }, material: json.materials.length - 1 }); }
  const bin = new Uint8Array(size); let at = 0; for (const p of parts) { bin.set(p, at); at += p.length; } return p3GlbFile(json, bin);
}
