// Basic world: branching trees, grass and flowers (2026-12-28, owner: "branching trees from seeded recipes, plus grass and flowers, using many copies
// (instancing) where that saves memory"). A land's "plants" choice: "simple" (or none) keeps the trees as they were; "branching" grows each leafy tree
// from a recipe (a trunk that splits again and again, leaves at the tips), all from the land's own numbers, and lays a meadow of grass and flowers over
// the green ground: one blade clump and one flower drawn once and copied thousands of times. Pines, palms and cacti stay as they are. Names start with wb.

const WB_PLANTS = { simple: "As they are", branching: "Branching trees, grass and flowers" };
// each leafy tree's recipe: [bark, leaves (none: bare), {trunk: how long, splits: how many times, spread: how wide, up: how much the branches reach up, more: the chance of a third branch, leaf: how big a tuft}]
const WB_BRANCHING = {
  round: ["#7a5638", ["#4e9a3d", "#5fab48", "#438a38"], { trunk: 1.5, splits: 3, spread: 0.62, up: 0.35, more: 0.35, leaf: 0.75 }],
  tall: ["#6a4a31", ["#3f7f38", "#4b8f3f"], { trunk: 2.3, splits: 3, spread: 0.45, up: 0.6, more: 0.25, leaf: 0.7 }],
  amber: ["#6e4b32", ["#e09a2e", "#eab03c", "#d9822b"], { trunk: 1.5, splits: 3, spread: 0.62, up: 0.35, more: 0.35, leaf: 0.75 }],
  russet: ["#5f4330", ["#c4502c", "#b23f2a", "#d8662f"], { trunk: 1.5, splits: 3, spread: 0.62, up: 0.35, more: 0.35, leaf: 0.75 }],
  blossom: ["#6d4b40", ["#f6b3cb", "#fbc9da", "#ee9dbb"], { trunk: 1.2, splits: 3, spread: 0.75, up: 0.2, more: 0.4, leaf: 0.7 }],
  birch: ["#ece7da", ["#86b84a", "#98c659", "#a9cf62"], { trunk: 2.4, splits: 3, spread: 0.4, up: 0.7, more: 0.2, leaf: 0.55 }],
  acacia: ["#7b5b3e", ["#7fa043", "#8daf4c"], { trunk: 1.6, splits: 3, spread: 0.95, up: -0.15, more: 0.3, leaf: 0.85, flat: 0.45 }],
  dead: ["#4d423d", null, { trunk: 1.5, splits: 3, spread: 0.7, up: 0.3, more: 0.4, leaf: 0 }],
};
/** The green ground a meadow grows on, by land: [the grass's two colours, how thick]. Sand, snow, rock and ash have none. */
const WB_MEADOWS = { meadow: [["#5e9e3c", "#86c257"], 1], forest: [["#4a8434", "#64a046"], 0.6], birch: [["#6aa544", "#8cc35a"], 0.9], autumn: [["#9a9a44", "#b8a957"], 0.8],
  blossom: [["#6fb04c", "#93c96a"], 1], savanna: [["#c4ad55", "#d9c46e"], 0.8], mountains: [["#5f9140", "#7aa852"], 0.7] };

/** One tree grown from its kind's recipe around 0, 0, 0 with the pen; r(): the land's next number. Null for a kind with no recipe (it is drawn as before). */
function wbBranchingTree(kind) {
  const recipe = WB_BRANCHING[kind]; if (!recipe) return null;
  const [bark, leaves, o] = recipe;
  return (p, r) => {
    const grow = (x, y, z, dx, dy, dz, len, rad, left) => {
      p.cyl(bark, x, y, z, rad, len * 1.04, { top: 0.68, seg: left > 1 ? 6 : 4, rx: Math.acos(Math.max(-1, Math.min(1, dy))), ry: Math.atan2(dx, dz) });
      const ex = x + dx * len, ey = y + dy * len, ez = z + dz * len;
      if (!left) { if (leaves) wbCrown(p, leaves[Math.floor(r() * leaves.length)], ex, ey, ez, o.leaf * (0.8 + r() * 0.45), r, { detail: 0, sy: 0.9 - (o.flat || 0) }); return; }
      // two (sometimes three) branches, turned away from this one by the spread, round it at even angles
      const n = 2 + (r() < o.more ? 1 : 0), a0 = r() * 6.28, ux = Math.abs(dy) < 0.9 ? 0 : 1, [px, py, pz] = wbCross(dx, dy, dz, ux, 1 - ux, 0), [qx, qy, qz] = wbCross(dx, dy, dz, px, py, pz);
      for (let i = 0; i < n; i++) {
        const a = a0 + (i * 6.28) / n + (r() - 0.5) * 0.8, t = o.spread * (0.7 + r() * 0.6), c = Math.cos(a), s = Math.sin(a), sin = Math.sin(t), cos = Math.cos(t);
        let nx = dx * cos + (px * c + qx * s) * sin, ny = dy * cos + (py * c + qy * s) * sin + o.up * 0.3, nz = dz * cos + (pz * c + qz * s) * sin; const k = Math.hypot(nx, ny, nz) || 1;
        grow(ex, ey, ez, nx / k, ny / k, nz / k, len * (0.66 + r() * 0.14), rad * 0.62, left - 1);
      }
    };
    const lean = (r() - 0.5) * 0.12, side = r() * 6.28;
    grow(0, -0.3, 0, Math.sin(lean) * Math.cos(side), Math.cos(lean), Math.sin(lean) * Math.sin(side), o.trunk * (1 + r() * 0.3), 0.24, o.splits);
  };
}
/** a × b, made one long. */
function wbCross(ax, ay, az, bx, by, bz) { const x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, k = Math.hypot(x, y, z) || 1; return [x / k, y / k, z / k]; }

/** A land's meadow: grass and flowers, each drawn once and copied (three.js InstancedMesh). L: the land; F: what wbFill answered (its path and buildings);
 *  ok(x, z): whether that spot is dry ground. Answers the meshes (named "meadow"), or none on ground with no meadow. */
function wbMeadow(THREE, L, F, ok) {
  const kind = WB_MEADOWS[L.biome]; if (!kind) return [];
  const [[dark, light], thick] = kind, S = L.S, rnd = wdRandom(L.seed * 104729 + 7), grass = [], flowers = [], step = 0.6;
  for (let x = 0.3; x < S - 0.3; x += step) for (let z = 0.3; z < S - 0.3; z += step) {
    if (rnd() > 0.7 * thick) continue;
    const X = x + (rnd() - 0.5) * step, Z = z + (rnd() - 0.5) * step, h = L.height(X, Z), steep = Math.abs(L.height(X + 0.5, Z) - h) + Math.abs(L.height(X, Z + 0.5) - h);
    if (!ok(h) || steep > 0.9 || F.path(X, Z) > 0.2 || F.zones.some(([a, b, q, r]) => Math.abs(X - a) < q && Math.abs(Z - b) < r)) continue;
    (rnd() < 0.05 ? flowers : grass).push([X, h - 0.05, Z, rnd() * 6.28, 0.7 + rnd() * 0.6, rnd()]);
  }
  const out = [], m = new THREE.Matrix4(), q = new THREE.Quaternion(), up = new THREE.Vector3(0, 1, 0), c = new THREE.Color(), a = new THREE.Color(dark), b = new THREE.Color(light);
  const copies = (geometry, spots, colour, name) => {
    if (!spots.length) return;
    const mesh = new THREE.InstancedMesh(geometry, new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide }), spots.length);
    spots.forEach(([x, y, z, turn, size, tone], i) => { mesh.setMatrixAt(i, m.compose(new THREE.Vector3(x, y, z), q.setFromAxisAngle(up, turn), new THREE.Vector3(size, size, size))); mesh.setColorAt(i, colour(tone, i, c)); });
    mesh.receiveShadow = true; mesh.frustumCulled = false; mesh.name = name; out.push(mesh);
  };
  copies(wbBlades(THREE), grass, (t, i, k) => k.copy(a).lerp(b, t), "meadow");
  copies(wbStem(THREE), flowers, (t, i, k) => k.copy(a).lerp(b, t * 0.5), "meadow");
  copies(wbBloom(THREE), flowers, (t, i, k) => k.set(WB_PETALS[i % WB_PETALS.length]), "meadow");
  return out;
}
/** A thin piece of a plant, from its foot up (non-indexed triangles), with how far each corner bends in the wind ("sway") and a colour a little darker at the foot. */
function wbPlantGeometry(THREE, tris, high) {
  const g = new THREE.BufferGeometry(), pos = tris.flat(), sway = [], col = [];
  for (let i = 1; i < pos.length; i += 3) { const k = Math.max(0, pos[i]) / high; sway.push(k * k * 0.5); const shade = 0.62 + 0.38 * Math.min(1, k * 1.4); col.push(shade, shade, shade); }
  g.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3)); g.setAttribute("color", new THREE.Float32BufferAttribute(col, 3)); g.setAttribute("sway", new THREE.Float32BufferAttribute(sway, 1)); g.computeVertexNormals();
  return g;
}
/** A clump of four blades of grass, about half a unit high. */
function wbBlades(THREE) {
  const tris = [];
  for (let i = 0; i < 4; i++) {
    const a = i * 1.7, h = 0.38 + (i % 3) * 0.09, w = 0.035, lean = 0.08 + (i % 2) * 0.06, c = Math.cos(a), s = Math.sin(a), ox = c * 0.07, oz = s * 0.07, tx = ox + c * lean, tz = oz + s * lean;
    const L = [ox - s * w, 0, oz + c * w], R = [ox + s * w, 0, oz - c * w], L2 = [ox - s * w * 0.6 + c * lean * 0.5, h * 0.55, oz + c * w * 0.6 + s * lean * 0.5], R2 = [ox + s * w * 0.6 + c * lean * 0.5, h * 0.55, oz - c * w * 0.6 + s * lean * 0.5], T = [tx, h, tz];
    tris.push(L, R, R2, L, R2, L2, L2, R2, T);
  }
  return wbPlantGeometry(THREE, tris, 0.6);
}
/** A flower's stalk (two crossed thin strips). */
function wbStem(THREE) {
  const h = 0.42, w = 0.018, tris = [];
  for (const [x, z] of [[w, 0], [0, w]]) tris.push([-x, 0, -z], [x, 0, z], [x, h, z], [-x, 0, -z], [x, h, z], [-x, h, -z]);
  return wbPlantGeometry(THREE, tris, 0.6);
}
/** A flower's head: a small round bloom at the top of its stalk. */
function wbBloom(THREE) {
  const ball = new THREE.IcosahedronGeometry(0.075, 0).scale(1, 0.6, 1).translate(0, 0.44, 0), p = ball.attributes.position, tris = [];
  for (let i = 0; i < p.count; i++) tris.push([p.getX(i), p.getY(i), p.getZ(i)]);
  ball.dispose(); const g = wbPlantGeometry(THREE, tris, 0.6), col = g.attributes.color, sway = g.attributes.sway, top = (0.42 / 0.6) ** 2 * 0.5;
  for (let i = 0; i < col.count; i++) { col.setXYZ(i, 1, 1, 1); sway.setX(i, top); }   // (the head moves with the top of its stalk)
  return g;
}
