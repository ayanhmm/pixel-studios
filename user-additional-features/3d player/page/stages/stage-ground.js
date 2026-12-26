// 3D scenes: where a character can stand, and how it walks from one spot to another (2026-12-26). A land's height map says how high its highest
// block is, a treetop or a roof too, so characters climbed trees; this asks the land's kit for the ground itself (S.floor(x, z): its height, or null
// where something is in the way) and finds a way round trees, walls and water. No link to the page: it also runs inside a scene being rendered. Names start with st3.

/** The ground of a land S (a kit's scene): {size, y(x, z) (its height, eased up a step), free(x, z), near(x, z) → [x, z] the closest free spot, way(from, to) → {pts: [[x, z]], reached}}. */
function st3Ground(S) {
  const n = S.w.size, cell = new Float32Array(n * n), of = (x, z) => x < 0 || z < 0 || x >= n || z >= n ? NaN : cell[Math.floor(x) * n + Math.floor(z)];
  for (let x = 0; x < n; x++) for (let z = 0; z < n; z++) { const h = S.floor ? S.floor(x + 0.5, z + 0.5) : S.at(x + 0.5, z + 0.5) + 1; cell[x * n + z] = h == null ? NaN : h; }
  const free = (x, z) => !Number.isNaN(of(x, z)), hold = (v) => Math.max(0.5, Math.min(n - 0.5, v));
  // the big open part of the land: a spot that is in the way (a click on a wall) moves out to it, never into a shut house
  const part = new Int32Array(n * n), sizes = [0];
  for (let k = 0; k < n * n; k++) if (!part[k] && !Number.isNaN(cell[k])) { const id = sizes.length, todo = [k]; part[k] = id; let many = 0;
    while (todo.length) { const q = todo.pop(), x = Math.floor(q / n), z = q % n; many++; for (const [X, Z] of [[x + 1, z], [x - 1, z], [x, z + 1], [x, z - 1]]) { const m = X * n + Z; if (X >= 0 && Z >= 0 && X < n && Z < n && !part[m] && !Number.isNaN(cell[m]) && Math.abs(cell[m] - cell[q]) <= 1.05) { part[m] = id; todo.push(m); } } }
    sizes.push(many); }
  const main = sizes.indexOf(Math.max(...sizes));
  const near = (x, z) => {
    x = hold(x); z = hold(z); if (free(x, z)) return [x, z];
    let best = null, far = Infinity;
    for (let a = 0; a < n; a++) for (let b = 0; b < n; b++) if (part[a * n + b] === main) { const d = Math.hypot(a + 0.5 - x, b + 0.5 - z); if (d < far) { far = d; best = [a + 0.5, b + 0.5]; } }
    return best || [x, z];
  };
  const y = (x, z) => {
    x = hold(x); z = hold(z);
    const here = of(x, z), base = Number.isNaN(here) ? S.at(x, z) + 1 : here;
    if (!S.stepped) return Number.isNaN(here) ? base : S.at(x, z) + 1;
    // blocks: flat on each, and up or down a step just around its edge
    const x0 = Math.floor(x - 0.5) + 0.5, z0 = Math.floor(z - 0.5) + 0.5, sharp = (f) => { const u = Math.max(0, Math.min(1, (f - 0.5) * 2.6 + 0.5)); return u * u * (3 - 2 * u); }, fx = sharp(x - x0), fz = sharp(z - z0);
    const h = (a, b) => { const v = of(a, b); return Number.isNaN(v) || Math.abs(v - base) > 1.05 ? base : v; };
    return (h(x0, z0) * (1 - fx) + h(x0 + 1, z0) * fx) * (1 - fz) + (h(x0, z0 + 1) * (1 - fx) + h(x0 + 1, z0 + 1) * fx) * fz;
  };
  const climb = (a, b) => Math.abs(a - b) <= 1.05;
  const straight = (a, b) => {   // nothing in the way between two spots, with room for shoulders
    const d = Math.hypot(b[0] - a[0], b[1] - a[1]), steps = Math.max(1, Math.ceil(d * 4)), side = d ? [-(b[1] - a[1]) / d * 0.32, (b[0] - a[0]) / d * 0.32] : [0, 0];
    let was = of(a[0], a[1]);
    for (let i = 1; i <= steps; i++) { const x = a[0] + (b[0] - a[0]) * i / steps, z = a[1] + (b[1] - a[1]) * i / steps, h = of(x, z); if (Number.isNaN(h) || !climb(h, was) || !free(x + side[0], z + side[1]) || !free(x - side[0], z - side[1])) return false; was = h; }
    return true;
  };
  const way = (from, to) => {
    const a = near(...from), b = near(...to); if (straight(a, b)) return { pts: [a, b], reached: true };
    const key = (p) => Math.floor(p[0]) * n + Math.floor(p[1]), start = key(a), goal = key(b), cost = new Float32Array(n * n).fill(Infinity), back = new Int32Array(n * n).fill(-1), queue = [start]; cost[start] = 0;
    for (let q = 0; q < queue.length; q++) {
      const k = queue[q], x = Math.floor(k / n), z = k % n;
      for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) {
        const X = x + dx, Z = z + dz, m = X * n + Z; if ((!dx && !dz) || X < 0 || Z < 0 || X >= n || Z >= n || Number.isNaN(cell[m]) || !climb(cell[m], cell[k])) continue;
        if (dx && dz && [cell[X * n + z], cell[x * n + Z]].some((h) => Number.isNaN(h) || !climb(h, cell[k]))) continue;   // (not through the corner of a wall)
        const c = cost[k] + Math.hypot(dx, dz) + Math.abs(cell[m] - cell[k]) * 0.4; if (c < cost[m] - 1e-4) { cost[m] = c; back[m] = k; queue.push(m); }
      }
    }
    let end = goal;
    if (cost[goal] === Infinity) { let far = Infinity; for (let k = 0; k < n * n; k++) if (cost[k] < Infinity) { const d = Math.hypot(Math.floor(k / n) + 0.5 - b[0], (k % n) + 0.5 - b[1]); if (d < far) { far = d; end = k; } } }
    const cells = []; for (let k = end; k !== -1; k = back[k]) cells.unshift([Math.floor(k / n) + 0.5, (k % n) + 0.5]);
    if (end === goal) cells[cells.length - 1] = b; cells[0] = a;
    const pts = [cells[0]]; for (let i = 0; i < cells.length - 1;) { let j = cells.length - 1; while (j > i + 1 && !straight(cells[i], cells[j])) j--; pts.push(cells[j]); i = j; }   // (pulled straight: no zigzag from square to square)
    return { pts, reached: end === goal };
  };
  return { size: n, y, free, near, way };
}
