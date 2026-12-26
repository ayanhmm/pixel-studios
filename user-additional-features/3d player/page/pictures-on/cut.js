// Pictures on a 3D thing (2026-12-26, owner: "allow doing that to all 3d items, both basic and blocky, all characters / props / worlds"). This part lays a flat picture onto whatever
// surface it meets, the way a sticker is pressed on: it is seen from one side of the thing, and the triangles it covers are cut out along its edge. The cut keeps bones and face shapes,
// so a logo on a chest bends with the chest. Used by the makers (bake.js puts the cut into the model's file) and by the lands (land-pictures.js; also inside a render). Names start with po.
//
// A picture on a thing: {side (PO_SIDES), x, y (% of the thing seen from that side, from its middle: right and up), z (optional: which surface when several lie behind each other, % of its
// depth, front positive; left out = the first one met), size (% of the longer edge of that side), turn (degrees), flip}. Percentages, so it stays in place when a body gets taller.

const PO_SIDES = { front: "Front", back: "Back", left: "Left side", right: "Right side", top: "Top" };
const PO_MOST = 8, PO_PX = 512;
const PO_AXES = { front: [[1, 0, 0], [0, 1, 0], [0, 0, 1]], back: [[-1, 0, 0], [0, 1, 0], [0, 0, -1]], right: [[0, 0, -1], [0, 1, 0], [1, 0, 0]], left: [[0, 0, 1], [0, 1, 0], [-1, 0, 0]], top: [[1, 0, 0], [0, 0, -1], [0, 1, 0]] };   // right, up and out, seen from there
const poNum = (v, lo, hi, def) => { const n = Number(v); return v == null || v === "" || !Number.isFinite(n) ? def : Math.max(lo, Math.min(hi, n)); };
/** One made whole: its numbers held to their range. What it shows (image, src, w, h, name) is kept as it is. */
function poClean(p) {
  const out = { ...p, side: PO_SIDES[p?.side] ? p.side : "front", x: poNum(p?.x, -50, 50, 0), y: poNum(p?.y, -50, 50, 0), size: poNum(p?.size, 1, 200, 25), turn: poNum(p?.turn, -180, 180, 0), flip: !!p?.flip };
  if (p?.z == null || p.z === "") delete out.z; else out.z = poNum(p.z, -50, 50, 0);
  return out;
}
/** A box's middle and its reach along the three ways of a side. */
function poFrame(THREE, box, side) {
  const [r, u, o] = PO_AXES[side].map((a) => new THREE.Vector3(...a)), size = box.getSize(new THREE.Vector3()), reach = (a) => Math.abs(a.x * size.x) + Math.abs(a.y * size.y) + Math.abs(a.z * size.z);
  return { r, u, o, mid: box.getCenter(new THREE.Vector3()), w: reach(r) || 1e-6, h: reach(u) || 1e-6, d: reach(o) || 1e-6 };
}
/** Where a point of the surface is in those words, for a click: {side, x, y, z}. normal: the way the surface faces there. */
function poPlace(THREE, box, point, normal) {
  const side = Object.keys(PO_AXES).reduce((a, b) => (normal.dot(new THREE.Vector3(...PO_AXES[b][2])) > normal.dot(new THREE.Vector3(...PO_AXES[a][2])) + 1e-3 ? b : a)), f = poFrame(THREE, box, side), p = point.clone().sub(f.mid), at = (v, n) => Math.round(v / n * 1000) / 10;
  return { side, x: at(p.dot(f.r), f.w), y: at(p.dot(f.u), f.h), z: at(p.dot(f.o), f.d) };
}
/** The meshes a picture can lie on. skip(mesh): not this one (water, clouds). */
function poMeshes(root, skip = () => false) { const out = []; root.updateMatrixWorld(true); root.traverse((o) => { if (o.isMesh && o.visible && !o.userData.poPicture && o.geometry?.attributes?.position && !skip(o)) out.push(o); }); return out; }
/** The points of a mesh where they stand now (bones and all), kept in memo so several pictures share the work. */
function poPoints(THREE, mesh, memo) {
  if (memo.has(mesh)) return memo.get(mesh);
  const n = mesh.geometry.attributes.position.count, out = new Float32Array(n * 3), v = new THREE.Vector3();
  for (let i = 0; i < n; i++) { mesh.getVertexPosition(i, v); v.applyMatrix4(mesh.matrixWorld); out[i * 3] = v.x; out[i * 3 + 1] = v.y; out[i * 3 + 2] = v.z; }
  memo.set(mesh, out); return out;
}
/** Calls each(a, b, c, mesh, points, instance) for every triangle; instance: a Matrix4 for one of many copies, else null. */
function poTriangles(THREE, meshes, memo, each) {
  for (const mesh of meshes) {
    const pts = poPoints(THREE, mesh, memo), index = mesh.geometry.index, n = index ? index.count : pts.length / 3, copies = mesh.isInstancedMesh ? mesh.count : 0;
    for (let c = 0; c < Math.max(1, copies); c++) {
      let use = pts, m = null;
      if (copies) { m = new THREE.Matrix4(); mesh.getMatrixAt(c, m); m.premultiply(mesh.matrixWorld).multiply(mesh.matrixWorld.clone().invert()); use = new Float32Array(pts.length); const v = new THREE.Vector3(); for (let i = 0; i < pts.length; i += 3) { v.set(pts[i], pts[i + 1], pts[i + 2]).applyMatrix4(m); use[i] = v.x; use[i + 1] = v.y; use[i + 2] = v.z; } }
      for (let i = 0; i + 2 < n; i += 3) each(index ? index.getX(i) : i, index ? index.getX(i + 1) : i + 1, index ? index.getX(i + 2) : i + 2, mesh, use, m);
    }
  }
}
/** The part of the surface a picture covers. ratio: its width over its height; over: how many pictures lie under it (each a little further out). → {parts: [{mesh, points: [{at (Vector3), from: [[vertex, share]…], u, v}…] (three to a triangle), out}], miss (nothing is there)}. */
function poCut(THREE, meshes, box, picture, ratio = 1, memo = new Map(), over = 0) {
  const p = poClean(picture), f = poFrame(THREE, box, p.side), big = p.size / 100 * Math.max(f.w, f.h), w = ratio >= 1 ? big : big * ratio, h = ratio >= 1 ? big / ratio : big;
  const cx = p.x / 100 * f.w, cy = p.y / 100 * f.h, want = p.z == null ? Infinity : p.z / 100 * f.d, a = p.turn * Math.PI / 180, cos = Math.cos(a), sin = Math.sin(a), { mid, r, u, o } = f;
  const flat = (pts, i) => { const x = pts[i * 3] - mid.x, y = pts[i * 3 + 1] - mid.y, z = pts[i * 3 + 2] - mid.z, X = x * r.x + y * r.y + z * r.z - cx, Y = x * u.x + y * u.y + z * u.z - cy; return [(X * cos - Y * sin) / w, (X * sin + Y * cos) / h, x * o.x + y * o.y + z * o.z]; };   // (turned clockwise, as on a page)
  const near = [], far = Math.hypot(w, h), front = f.d * 0.51; let at = null;   // (front: hills beyond the land's own ground are not what a picture is meant for)
  poTriangles(THREE, meshes, memo, (ia, ib, ic, mesh, pts, copy) => {
    const A = flat(pts, ia), B = flat(pts, ib), C = flat(pts, ic);
    if (Math.min(A[0], B[0], C[0]) > 0.5 || Math.max(A[0], B[0], C[0]) < -0.5 || Math.min(A[1], B[1], C[1]) > 0.5 || Math.max(A[1], B[1], C[1]) < -0.5) return;
    const area = (B[0] - A[0]) * (C[1] - A[1]) - (B[1] - A[1]) * (C[0] - A[0]); if (Math.abs(area) < 1e-12) return;   // (edge on)
    const V = (i) => new THREE.Vector3(pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2]), pa = V(ia), n = V(ib).sub(pa).cross(V(ic).sub(pa)).normalize(); if (mesh.matrixWorld.determinant() < 0) n.negate(); if (n.dot(o) < 0.12) return;   // facing away, or nearly edge on
    near.push({ ids: [ia, ib, ic], P: [A, B, C], mesh, n, pts });
    const s = (B[0] * C[1] - B[1] * C[0]) / area, t = (C[0] * A[1] - C[1] * A[0]) / area, q = 1 - s - t;   // is it under the picture's middle?
    if (s >= -1e-6 && t >= -1e-6 && q >= -1e-6) { const depth = s * A[2] + t * B[2] + q * C[2]; if (want === Infinity && depth > front) return; if (at === null || Math.abs(want === Infinity ? f.d - depth : want - depth) < Math.abs(want === Infinity ? f.d - at : want - at)) at = depth; }
  });
  if (at === null) { if (!near.length) return { parts: [], miss: true }; at = Math.min(front, Math.max(...near.map((x) => Math.max(x.P[0][2], x.P[1][2], x.P[2][2])))); }   // (its middle hangs over an edge: the nearest surface it does touch)
  const deep = Math.max(far * 0.5, f.d * 0.02), lift = Math.max(f.w, f.h, f.d) * 0.0012 * (1 + over * 0.5), by = new Map();
  for (const tri of near) {
    let poly = tri.P.map((q, i) => ({ q, from: [[tri.ids[i], 1]] }));
    for (const [k, sign, edge] of [[0, 1, 0.5], [0, -1, 0.5], [1, 1, 0.5], [1, -1, 0.5], [2, 1, at + deep], [2, -1, deep - at]]) {
      const inside = (v) => sign * v.q[k] <= edge + 1e-9, next = [];
      poly.forEach((v, i) => { const e = poly[(i + 1) % poly.length], a0 = inside(v), b0 = inside(e); if (a0) next.push(v); if (a0 !== b0) { const s = (edge - sign * v.q[k]) / (sign * (e.q[k] - v.q[k])); next.push({ q: v.q.map((x, j) => x + (e.q[j] - x) * s), from: poBlend(v.from, e.from, s) }); } });
      poly = next; if (poly.length < 3) break;
    }
    if (poly.length < 3) continue;
    const key = tri.mesh; if (!by.has(key)) by.set(key, { mesh: key, points: [], lift });
    const point = (v) => { const at3 = new THREE.Vector3(); for (const [i, s] of v.from) at3.addScaledVector(new THREE.Vector3(tri.pts[i * 3], tri.pts[i * 3 + 1], tri.pts[i * 3 + 2]), s); return { at: at3.addScaledVector(tri.n, lift), n: tri.n, from: v.from, u: p.flip ? 0.5 - v.q[0] : v.q[0] + 0.5, v: 0.5 - v.q[1] }; };
    const P = poly.map(point); for (let i = 1; i + 1 < P.length; i++) by.get(key).points.push(P[0], P[i], P[i + 1]);
  }
  return { parts: [...by.values()], miss: !by.size };
}
/** Two mixes of vertices, mixed. */
function poBlend(a, b, s) { const m = new Map(); for (const [i, k] of a) m.set(i, k * (1 - s)); for (const [i, k] of b) m.set(i, (m.get(i) || 0) + k * s); return [...m]; }
