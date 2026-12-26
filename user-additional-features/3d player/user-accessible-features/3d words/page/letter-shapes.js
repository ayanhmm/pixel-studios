// 3D words: letters as outlines (2026-12-26). Words are drawn on a canvas with the computer's own letters (so Hindi and every other script work) and the edge of the ink is followed; nothing is
// read from a font file. Then helpers that turn outlines into a solid: triangles with their normals. No link to the page. Names start with w3.

/** Words drawn large. font: a CSS font at 100px; grow: how much fatter (px at 100; letters that stand apart get that much more room). → {ink (0..255 each), W, H, cap (a capital's height), px sizes}. */
function w3Ink(lines, font, grow = 0, px = 120) {
  const cv = document.createElement("canvas"), g = cv.getContext("2d", { willReadFrequently: true }), k = px / 100, set = () => { g.font = font.replace("100px", `${px}px`); g.textAlign = "center"; g.textBaseline = "alphabetic"; g.lineJoin = g.lineCap = "round"; g.lineWidth = grow * k; if (grow && lines.every((l) => /^[\x20-\u024f’]*$/.test(l))) g.letterSpacing = `${grow * k}px`; }; set();
  const m = lines.map((l) => g.measureText(l)), up = Math.max(...m.map((x) => x.actualBoundingBoxAscent)), down = Math.max(...m.map((x) => x.actualBoundingBoxDescent)), cap = g.measureText("H").actualBoundingBoxAscent + grow * k, pad = Math.ceil(grow * k + 4), step = Math.max((up + down) * 1.12, cap * 1.35) + grow * k;
  cv.width = Math.ceil(Math.max(...m.map((x) => Math.max(x.width, x.actualBoundingBoxLeft + x.actualBoundingBoxRight)))) + pad * 2; cv.height = Math.ceil(up + down + step * (lines.length - 1)) + pad * 2; set();
  lines.forEach((l, i) => { const y = pad + up + step * i; g.fillText(l, cv.width / 2, y); if (grow) g.strokeText(l, cv.width / 2, y); });
  const d = g.getImageData(0, 0, cv.width, cv.height).data, ink = new Uint8Array(cv.width * cv.height); for (let i = 0; i < ink.length; i++) ink[i] = d[i * 4 + 3];
  return { ink, W: cv.width, H: cv.height, cap };
}
/** The edges of the ink, as closed lines of [x, y] (y up): the outside of a letter goes against the clock, a hole with it. */
function w3Edges({ ink, W, H }) {
  const next = new Map(), at = (x, y) => ink[y * W + x], T = (x, y) => 2 * (y * W + x), L = (x, y) => 2 * (y * W + x) + 1, B = (x, y) => T(x, y + 1), R = (x, y) => L(x + 1, y);
  const WAYS = { 1: [[L, T]], 2: [[T, R]], 4: [[R, B]], 8: [[B, L]], 3: [[L, R]], 6: [[T, B]], 12: [[R, L]], 9: [[B, T]], 14: [[T, L]], 13: [[R, T]], 11: [[B, R]], 7: [[L, B]], 5: [[L, T], [R, B]], 10: [[T, R], [B, L]] };
  for (let y = 0; y < H - 1; y++) for (let x = 0; x < W - 1; x++) { const c = (at(x, y) > 127) | (at(x + 1, y) > 127) << 1 | (at(x + 1, y + 1) > 127) << 2 | (at(x, y + 1) > 127) << 3; for (const [a, b] of WAYS[c] || []) next.set(a(x, y), b(x, y)); }
  const point = (id) => { const i = id >> 1, x = i % W, y = (i - x) / W, a = ink[i], b = id & 1 ? ink[i + W] : ink[i + 1], t = (127.5 - a) / (b - a || 1); return id & 1 ? [x, -(y + t)] : [x + t, -y]; }, loops = [];
  for (const start of [...next.keys()]) { if (!next.has(start)) continue; const loop = []; let id = start; while (next.has(id)) { const to = next.get(id); next.delete(id); loop.push(point(id)); id = to; } if (loop.length > 5) loops.push(loop); }
  return loops;
}
/** A closed line with only the points it needs (none further than off from the line). */
function w3Simple(loop, off) {
  const n = loop.length, far = (a, b) => { let best = 0, at = -1; const [x0, y0] = loop[a % n], [x1, y1] = loop[b % n], dx = x1 - x0, dy = y1 - y0, l = Math.hypot(dx, dy); for (let i = a + 1; i < b; i++) { const [x, y] = loop[i % n], d = l < 1e-9 ? Math.hypot(x - x0, y - y0) : Math.abs((x - x0) * dy - (y - y0) * dx) / l; if (d > best) { best = d; at = i; } } return [best, at]; };
  let a = 0; for (let i = 1; i < n; i++) if (loop[i][0] < loop[a][0]) a = i;   // from its leftmost point: a corner or the turn of a curve
  const keep = [a], walk = (i, j) => { const [d, m] = far(i, j); if (d > off && m > 0) { walk(i, m); keep.push(m); walk(m, j); } }; const mid = a + Math.max(1, far(a, a + n)[1] - a); walk(a, mid); keep.push(mid); walk(mid, a + n);
  return keep.map((i) => loop[i % n]);
}
const w3Area = (l) => l.reduce((s, [x, y], i) => { const [u, v] = l[(i + 1) % l.length]; return s + x * v - u * y; }, 0) / 2;
const w3In = ([x, y], l) => { let c = false; for (let i = 0, j = l.length - 1; i < l.length; j = i++) if ((l[i][1] > y) !== (l[j][1] > y) && x < (l[j][0] - l[i][0]) * (y - l[i][1]) / (l[j][1] - l[i][1]) + l[i][0]) c = !c; return c; };
/** Outlines sorted into letters: [{out, holes}]. */
function w3Letters(loops) {
  const outs = loops.filter((l) => w3Area(l) > 0).map((out) => ({ out, holes: [], size: w3Area(out) }));
  for (const h of loops.filter((l) => w3Area(l) < 0)) outs.filter((o) => w3In(h[0], o.out)).sort((a, b) => a.size - b.size)[0]?.holes.push(h); return outs;
}
/** For each point of a line: the way out of the letter, for both of its sides (the same way where the line bends gently), and where it moves to when the letter shrinks. */
function w3Ways(l) {
  const n = l.length, out = l.map(([x, y], i) => { const [u, v] = l[(i + 1) % n], d = Math.hypot(u - x, v - y) || 1; return [(v - y) / d, -(u - x) / d]; });
  return l.map((_, i) => { const a = out[(i + n - 1) % n], b = out[i], dot = a[0] * b[0] + a[1] * b[1], k = Math.min(1 / Math.max(0.15, 1 + dot), 1.6), move = [(a[0] + b[0]) * k, (a[1] + b[1]) * k], q = Math.hypot(a[0] + b[0], a[1] + b[1]) || 1, soft = dot > 0.72, mean = [(a[0] + b[0]) / q, (a[1] + b[1]) / q]; return { move, from: soft ? mean : b, till: soft ? mean : a }; });
}
/** A heap of triangles: pos and nor, three numbers a corner. */
const w3Heap = () => { const pos = [], nor = []; return { pos, nor, tri(a, b, c, na, nb = na, nc = na) { pos.push(...a, ...b, ...c); nor.push(...na, ...nb, ...nc); }, quad(a, b, c, d, na, nb = na, nc = na, nd = na) { this.tri(a, b, c, na, nb, nc); this.tri(a, c, d, na, nc, nd); } }; };
/** A letter made solid. profile: from its front to its back, [{inset (how much smaller there), z, n: [outward, forward] (the way the surface faces), heap (where the band after it goes)}]; caps: {front, back} heaps. */
function w3Solid(THREE, { out, holes }, profile, caps) {
  const lines = [out, ...holes].map((l) => ({ l, ways: w3Ways(l) })), put = ({ l, ways }, i, p) => [l[i][0] - ways[i].move[0] * p.inset, l[i][1] - ways[i].move[1] * p.inset, p.z];
  for (const line of lines) for (let i = 0; i < line.l.length; i++) { const j = (i + 1) % line.l.length, a = line.ways[i].from, b = line.ways[j].till;
    for (let k = 0; k + 1 < profile.length; k++) { const p = profile[k], q = profile[k + 1]; if (!p.heap) continue; const face = (w, s) => [w[0] * s[0], w[1] * s[0], s[1]], s0 = p.n, s1 = p.flat ? p.n : q.n; p.heap.quad(put(line, i, p), put(line, i, q), put(line, j, q), put(line, j, p), face(a, s0), face(a, s1), face(b, s1), face(b, s0)); } }
  // the flat faces: cut into triangles as the letter's own outline is (a shrunk one may cross itself where letters touch), then moved to where the face is
  const flat = lines.map((x) => x.l.map((p) => new THREE.Vector2(...p))), all = flat.flat(), faces = THREE.ShapeUtils.triangulateShape(flat[0], flat.slice(1)).map(([a, b, c]) => ((all[b].x - all[a].x) * (all[c].y - all[a].y) - (all[b].y - all[a].y) * (all[c].x - all[a].x) < 0 ? [a, c, b] : [a, b, c]));
  for (const [p, heap, way] of [[profile[0], caps.front, 1], [profile.at(-1), caps.back, -1]]) { const at = lines.flatMap((x) => x.l.map((_, i) => put(x, i, p))); for (const [a, b, c] of faces) heap.tri(at[a], at[way > 0 ? b : c], at[way > 0 ? c : b], [0, 0, way]); }
}
/** A tube along a closed line. */
function w3Tube(l, thick, heap, z = 0, around = 8) {
  const ways = w3Ways(l), ring = (i, w) => Array.from({ length: around }, (_, k) => { const a = k / around * 2 * Math.PI, c = Math.cos(a), s = Math.sin(a); return { at: [l[i][0] + ways[i].move[0] * c * thick, l[i][1] + ways[i].move[1] * c * thick, z + s * thick], n: [w[0] * c, w[1] * c, s] }; });
  for (let i = 0; i < l.length; i++) { const j = (i + 1) % l.length, a = ring(i, ways[i].from), b = ring(j, ways[j].till); for (let k = 0; k < around; k++) { const m = (k + 1) % around; heap.quad(a[k].at, b[k].at, b[m].at, a[m].at, a[k].n, b[k].n, b[m].n, a[m].n); } }
}
/** A box from corner a to corner b. */
function w3Box(heap, a, b, sides = null) {
  const [x, y, z] = a, [X, Y, Z] = b, F = [[[x, y, Z], [X, y, Z], [X, Y, Z], [x, Y, Z], [0, 0, 1]], [[X, y, z], [x, y, z], [x, Y, z], [X, Y, z], [0, 0, -1]], [[X, y, Z], [X, y, z], [X, Y, z], [X, Y, Z], [1, 0, 0]], [[x, y, z], [x, y, Z], [x, Y, Z], [x, Y, z], [-1, 0, 0]], [[x, Y, Z], [X, Y, Z], [X, Y, z], [x, Y, z], [0, 1, 0]], [[x, y, z], [X, y, z], [X, y, Z], [x, y, Z], [0, -1, 0]]];
  F.forEach(([p, q, r, s, n], i) => { if (!sides || sides[i]) heap.quad(p, q, r, s, n); });
}
