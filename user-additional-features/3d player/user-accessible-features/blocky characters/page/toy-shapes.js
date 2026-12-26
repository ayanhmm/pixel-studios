// Toy-style characters: the shapes they are built from (2026-12-26). Smooth, rounded pieces instead of pixel cubes. Everything is a "column":
// rings of points one above the other, wound round the piece the way its picture is (its right side, front, left side, back). Pixels as in
// blocky-models.js (32 tall is 1.8 m), Y up, facing +z. A mesh is {pos, nor, uv, jnt, wgt, idx}. Our own code, no third-party parts. Names start with ty.

const TY_R = 4.35, TY_RAD = Math.PI / 180;   // the head's radius
const tyMesh = () => ({ pos: [], nor: [], uv: [], jnt: [], wgt: [], idx: [] });
const tySub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const tyCross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const tyUnit = (v) => { const l = Math.hypot(...v) || 1; return v.map((x) => x / l); };
/** One corner: its place, normal, place on the picture (0..64) and the bones that carry it ([[number, share], …], at most two). → its number */
function tyPoint(M, p, n, t, w) {
  M.pos.push(...p); M.nor.push(...n); M.uv.push(t[0] / 64, t[1] / 64);
  M.jnt.push(w[0][0], w[1]?.[0] ?? 0, 0, 0); M.wgt.push(w[0][1], w[1]?.[1] ?? 0, 0, 0);
  return M.pos.length / 3 - 1;
}

/** The outline of a rounded box: points {x, z, nx, nz, side (0 right, 1 front, 2 left, 3 back), f (0..1 along that side)}, the first repeated at the end. */
function tyBoxOutline(hx, hz, r, steps = 3) {
  const out = [], sides = [-90, 0, 90, 180];
  sides.forEach((mid, side) => {
    const across = side % 2 ? hx : hz, tx = Math.cos(mid * TY_RAD), tz = -Math.sin(mid * TY_RAD);
    for (const [from, to, corner] of [[mid - 45, mid, mid - 45], [mid, mid + 45, mid + 45]]) for (let i = 0; i <= steps; i++) {
      if (side && corner < mid && !i) continue;   // (the side before ends here, on the same line of the picture)
      const a = (from + (to - from) * i / steps) * TY_RAD, cx = Math.sign(Math.sin(corner * TY_RAD)) * (hx - r), cz = Math.sign(Math.cos(corner * TY_RAD)) * (hz - r);
      const x = cx + r * Math.sin(a), z = cz + r * Math.cos(a), edge = corner < mid ? i === 0 && 0 : i === steps && 1;
      out.push({ x, z, nx: Math.sin(a), nz: Math.cos(a), side, f: edge === false ? (x * tx + z * tz + across) / (2 * across) : edge });
    }
  });
  return out;
}
/** The outline of something round. The front of its picture reaches 60° to each side, the sides 60° more, the back the rest. */
function tyRoundOutline(R, n = 36, rz = R) {
  const out = [];
  for (let i = 0; i <= n; i++) {
    const deg = -120 + 360 * i / n, a = deg * TY_RAD, side = deg < -60 ? 0 : deg < 60 ? 1 : deg < 120 ? 2 : 3;
    out.push({ x: R * Math.sin(a), z: rz * Math.cos(a), nx: Math.sin(a), nz: Math.cos(a), deg, side, f: [(deg + 120) / 60, (deg + 60) / 120, (deg - 60) / 60, (deg - 120) / 120][side] });
  }
  return out;
}
/** Rings from y0 up to y1 with rounded ends (r): [{y, in}] (in: how far the outline is drawn in). between: more heights, where a limb bends. */
function tyRings(y0, y1, r, between = [], steps = 4) {
  const end = [...Array(steps + 1).keys()].map((i) => { const a = i / steps * Math.PI / 2; return [r * (1 - Math.cos(a)), r * (1 - Math.sin(a))]; });   // [height, drawn in]
  return [...end.map(([h, d]) => ({ y: y0 + h, in: d })), ...between.filter((y) => y > y0 + r && y < y1 - r).sort((a, b) => a - b).map((y) => ({ y, in: 0 })), ...end.reverse().map(([h, d]) => ({ y: y1 - h, in: d }))];
}

/** A surface through rows of points (bottom row first). uv(row, i) → [u, v]; w(point) → its bones; flat: each facet has its own light (hair). */
function tySurface(M, rows, uv, w, flat = false) {
  const quads = [];
  for (let j = 0; j + 1 < rows.length; j++) for (let i = 0; i + 1 < rows[j].length; i++) quads.push([[j, i], [j, i + 1], [j + 1, i + 1], [j + 1, i]]);
  const at = ([j, i]) => rows[j][i], face = (q) => tyCross(tySub(at(q[2]), at(q[0])), tySub(at(q[3]), at(q[1])));
  if (flat) {
    for (const q of quads) { const n = face(q); if (Math.hypot(...n) < 1e-6) continue; const u = tyUnit(n), b = q.map((c) => tyPoint(M, at(c), u, uv(...c), w(at(c)))); M.idx.push(b[0], b[1], b[2], b[0], b[2], b[3]); }
    return;
  }
  const sum = rows.map((r) => r.map(() => [0, 0, 0]));   // each corner's light: the mean of its facets, the big ones counting more
  for (const q of quads) { const n = face(q); for (const [j, i] of q) for (let k = 0; k < 3; k++) sum[j][i][k] += n[k]; }
  for (const r of sum) if (r.length > 2) { const a = r[0].map((v, k) => v + r[r.length - 1][k]); r[0] = a; r[r.length - 1] = a; }   // (round and closed: the last is the first)
  const ids = rows.map((r, j) => r.map((p, i) => tyPoint(M, p, tyUnit(sum[j][i]), uv(j, i), w(p))));
  for (const q of quads) { const [a, b, c, d] = q.map(([j, i]) => ids[j][i]); M.idx.push(a, b, c, a, c, d); }
}
/** A lid over a ring, facing up or down. uvAt(x, z) → [u, v]. */
function tyLid(M, ring, up, uvAt, w) {
  const n = [0, up ? 1 : -1, 0], pts = ring.slice(0, -1), mid = [0, 1, 2].map((k) => pts.reduce((s, p) => s + p[k], 0) / pts.length);
  const c = tyPoint(M, mid, n, uvAt(mid[0], mid[2]), w(mid)), ids = ring.map((p) => tyPoint(M, p, n, uvAt(p[0], p[2]), w(p)));
  for (let i = 0; i + 1 < ids.length; i++) M.idx.push(c, ...(up ? [ids[i], ids[i + 1]] : [ids[i + 1], ids[i]]));
}
/** A column: an outline, its rings, where it stands (cx, cz), its bones, and what covers it: rects (its six places on the picture) or swatch ([u, v], one colour). */
function tyColumn(M, { outline, rings, cx = 0, cz = 0, w, rects = null, swatch = null, flat = false, open = false }) {
  const rows = rings.map((r) => outline.map((o) => [cx + o.x - o.nx * r.in, r.y, cz + o.z - o.nz * r.in])), y0 = rings[0].y, y1 = rings[rings.length - 1].y, order = ["right", "front", "left", "back"];
  const uv = rects ? (j, i) => { const o = outline[i], r = rects[order[o.side]]; return [r[0] + r[2] * o.f, r[1] + r[3] * (y1 - rings[j].y) / (y1 - y0)]; } : () => swatch;
  tySurface(M, rows, uv, w, flat);
  if (open) return;
  const hx = Math.max(...outline.map((o) => Math.abs(o.x))), hz = Math.max(...outline.map((o) => Math.abs(o.z)));
  const lid = (r, up) => (x, z) => (rects ? [r[0] + r[2] * ((x - cx) / hx + 1) / 2, r[1] + r[3] * (up ? (z - cz) / hz + 1 : 1 - (z - cz) / hz) / 2] : swatch);
  tyLid(M, rows[rows.length - 1], true, lid(rects?.top, true), w); tyLid(M, rows[0], false, lid(rects?.bottom, false), w);
}
/** A tapered stick or lock from a to b, r0 thick at a and r1 at b, with a few flat sides; squash makes it flatter front to back. */
function tyCone(M, a, b, r0, r1, { sides = 5, w, swatch, squash = 1, flat = true } = {}) {
  const dir = tyUnit(tySub(b, a)), side = tyUnit(tyCross(Math.abs(dir[1]) > 0.9 ? [0, 0, 1] : [0, 1, 0], dir)), up = tyCross(dir, side);
  const ring = (c, r) => [...Array(sides + 1).keys()].map((i) => { const t = i / sides * 2 * Math.PI; return [0, 1, 2].map((k) => c[k] + r * (Math.cos(t) * side[k] + Math.sin(t) * up[k] * squash)); });
  const rows = [ring(a, 0), ring(a, r0), ring(b, r1), ring(b, 0)];
  tySurface(M, rows, () => swatch, w, flat);
}
/** A ball, or an egg with stretch [x, y, z]. */
function tyBall(M, c, r, { w, swatch, stretch = [1, 1, 1], n = 14, flat = false } = {}) {
  const rows = [...Array(9).keys()].map((j) => { const a = -Math.PI / 2 + j / 8 * Math.PI; return [...Array(n + 1).keys()].map((i) => { const t = i / n * 2 * Math.PI; return [c[0] + r * stretch[0] * Math.cos(a) * Math.sin(t), c[1] + r * stretch[1] * Math.sin(a), c[2] + r * stretch[2] * Math.cos(a) * Math.cos(t)]; }); });
  tySurface(M, rows, () => swatch, w, flat);
}
