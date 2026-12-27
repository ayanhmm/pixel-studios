// Prop maker (2026-12-09): the studio's own generator for simple 3D props, no third-party code. A prop is a recipe (a data file in
// recipes/, one per prop): sliders, colours and material choices, and a list of basic shapes (box, cylinder or cone, sphere, torus,
// lathe, extruded outline) placed with expressions over the sliders. This builds the shapes as triangles and writes a .glb
// (glTF 2.0, binary: metres, Y up, the prop standing on y = 0 and facing +z). The studio's 3D player draws the preview and
// imports the file as a 3D thing. Nothing here runs a recipe's text as code: expressions go through the small parser below.
// Names start with p3p.

// ---- materials: what a "metal" or "wood" choice means (colour, metallic, roughness)
const P3P_MATERIALS = {
  steel: ["#b7bdc8", 0.9, 0.28], silver: ["#d6d9de", 0.95, 0.2], gold: ["#e0b040", 0.95, 0.3], bronze: ["#b0773a", 0.85, 0.38], iron: ["#5d6068", 0.8, 0.5],
  copper: ["#c06a45", 0.9, 0.35], wood: ["#8a5a2b", 0, 0.75], "dark wood": ["#4a2e1a", 0, 0.7], "pale wood": ["#c9a56b", 0, 0.75], stone: ["#9a9a92", 0, 0.9], marble: ["#e4e2dc", 0, 0.35],
  leather: ["#5a3a22", 0, 0.8], "red cloth": ["#a5252b", 0, 0.9], "blue cloth": ["#27478f", 0, 0.9], "green cloth": ["#2f6b3b", 0, 0.9], "white cloth": ["#e8e4da", 0, 0.9], black: ["#1d1d20", 0.2, 0.6],
  glass: ["#f4d98a", 0, 0.15],
};

// ---- expressions: numbers, names, + - * / ^ ( ) , and min max abs sqrt sin cos pi (degrees for sin and cos)
function p3pExpr(src, vars) {
  if (typeof src === "number") return src;
  const t = String(src).match(/\d*\.?\d+(?:e[+-]?\d+)?|[A-Za-z_][A-Za-z_0-9]*|[-+*/^(),]/gi) || [];
  if (t.join("").length !== String(src).replace(/\s+/g, "").length) throw new Error("A recipe expression has something it can't read: " + String(src).slice(0, 40));
  let i = 0;
  const FN = { min: Math.min, max: Math.max, abs: Math.abs, sqrt: Math.sqrt, sin: (x) => Math.sin(x * Math.PI / 180), cos: (x) => Math.cos(x * Math.PI / 180) };
  const prim = () => {
    const x = t[i++];
    if (x === undefined) throw new Error("A recipe expression stops short: " + String(src).slice(0, 40));
    if (x === "(") { const v = sum(); if (t[i++] !== ")") throw new Error("A recipe expression has an open bracket: " + String(src).slice(0, 40)); return v; }
    if (x === "-") return -pow();
    if (x === "+") return pow();
    if (/^[\d.]/.test(x)) return Number(x);
    if (x === "pi") return Math.PI;
    if (FN[x] && t[i] === "(") { i++; const a = []; if (t[i] !== ")") { do a.push(sum()); while (t[i] === "," && ++i); } if (t[i++] !== ")") throw new Error("A recipe expression has an open bracket: " + String(src).slice(0, 40)); return FN[x](...a); }
    if (Object.prototype.hasOwnProperty.call(vars, x) && Number.isFinite(vars[x])) return vars[x];
    throw new Error("A recipe uses a name it doesn't have: " + x);
  };
  const pow = () => { const b = prim(); if (t[i] === "^") { i++; return Math.pow(b, pow()); } return b; };
  const prod = () => { let v = pow(); while (t[i] === "*" || t[i] === "/") v = t[i++] === "*" ? v * pow() : v / pow(); return v; };
  const sum = () => { let v = prod(); while (t[i] === "+" || t[i] === "-") v = t[i++] === "+" ? v + prod() : v - prod(); return v; };
  const v = sum();
  if (i !== t.length || !Number.isFinite(v)) throw new Error("A recipe expression doesn't work out: " + String(src).slice(0, 40));
  return v;
}

// ---- shapes: each returns surfaces {pos: [x,y,z,…], idx, flat}: flat ones have their own corners (hard edges); the others share them (smooth)
const TAU = Math.PI * 2;
function p3pBox([x, y, z]) {
  const hx = x / 2, hy = y / 2, hz = z / 2, pos = [], idx = [];
  const face = (a, b, c, d) => { const n = pos.length / 3; pos.push(...a, ...b, ...c, ...d); idx.push(n, n + 1, n + 2, n, n + 2, n + 3); };
  face([-hx, -hy, hz], [hx, -hy, hz], [hx, hy, hz], [-hx, hy, hz]); face([hx, -hy, -hz], [-hx, -hy, -hz], [-hx, hy, -hz], [hx, hy, -hz]);
  face([hx, -hy, hz], [hx, -hy, -hz], [hx, hy, -hz], [hx, hy, hz]); face([-hx, -hy, -hz], [-hx, -hy, hz], [-hx, hy, hz], [-hx, hy, -hz]);
  face([-hx, hy, hz], [hx, hy, hz], [hx, hy, -hz], [-hx, hy, -hz]); face([-hx, -hy, -hz], [hx, -hy, -hz], [hx, -hy, hz], [-hx, -hy, hz]);
  return [{ pos, idx, flat: true }];
}
function p3pLathe(profile, segs, caps = false) {   // profile: [[radius, y], …] bottom to top, turned about the y axis
  const pos = [], idx = [], n = profile.length;
  for (let s = 0; s <= segs; s++) { const a = s / segs * TAU, c = Math.cos(a), sn = Math.sin(a); for (const [r, y] of profile) pos.push(r * c, y, -r * sn); }
  for (let s = 0; s < segs; s++) for (let k = 0; k < n - 1; k++) { const a = s * n + k, b = (s + 1) * n + k; idx.push(a, b, a + 1, b, b + 1, a + 1); }
  const out = [{ pos, idx, flat: false }];
  if (caps) for (const [r, y, up] of [[profile[0][0], profile[0][1], false], [profile[n - 1][0], profile[n - 1][1], true]]) if (r > 1e-6) {
    const p = [0, y, 0], q = []; for (let s = 0; s < segs; s++) { const a = s / segs * TAU; p.push(r * Math.cos(a), y, -r * Math.sin(a)); }
    for (let s = 0; s < segs; s++) { const a = 1 + s, b = 1 + (s + 1) % segs; q.push(0, up ? b : a, up ? a : b); }
    out.push({ pos: p, idx: q, flat: true });
  }
  return out;
}
const p3pCyl = (r, h, r2, segs) => p3pLathe([[r, -h / 2], [r2, h / 2]], segs, true);   // r2 = 0 is a cone
function p3pSphere(r, segs) {
  const prof = []; const rings = Math.max(6, Math.round(segs / 2));
  for (let k = 0; k <= rings; k++) { const a = -Math.PI / 2 + k / rings * Math.PI; prof.push([Math.max(0, r * Math.cos(a)), r * Math.sin(a)]); }
  return p3pLathe(prof, segs);
}
function p3pTorus(r, tube, arc, segs, tsegs) {   // a ring in the XY plane (its axis is z); arc [from, to] degrees from +x, counter-clockwise
  const [a0, a1] = arc, pos = [], idx = [], full = Math.abs(a1 - a0) >= 359.99, steps = full ? segs : Math.max(2, Math.round(segs * Math.abs(a1 - a0) / 360));
  for (let i = 0; i <= steps; i++) { const a = (a0 + (a1 - a0) * i / steps) * Math.PI / 180; for (let j = 0; j < tsegs; j++) { const b = j / tsegs * TAU, rr = r + tube * Math.cos(b); pos.push(rr * Math.cos(a), rr * Math.sin(a), tube * Math.sin(b)); } }
  for (let i = 0; i < steps; i++) for (let j = 0; j < tsegs; j++) { const a = i * tsegs + j, b = i * tsegs + (j + 1) % tsegs, c = (i + 1) * tsegs + j, d = (i + 1) * tsegs + (j + 1) % tsegs; idx.push(a, c, b, b, c, d); }
  return [{ pos, idx, flat: false }];
}
function p3pExtrude(outline, depth) {   // a flat outline (x, y), any simple polygon, thickened along z (centred)
  const pts = outline.slice(), area = pts.reduce((s, p, i) => { const q = pts[(i + 1) % pts.length]; return s + p[0] * q[1] - q[0] * p[1]; }, 0);
  if (area < 0) pts.reverse();
  const n = pts.length, hz = depth / 2, pos = [], idx = [], tri = [], rest = pts.map((_, i) => i);
  if (n < 3) throw new Error("A recipe's outline needs at least three points.");
  const side = (a, b, c) => Math.sign((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]));
  for (let i = 0; i < n; i++) for (let j = i + 2; j < n; j++) {   // two edges that aren't neighbours must not cross
    if (i === 0 && j === n - 1) continue;
    const a = pts[i], b = pts[(i + 1) % n], c = pts[j], d = pts[(j + 1) % n];
    if (side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0) throw new Error("A recipe's outline crosses itself.");
  }
  const cross = (a, b, c) => (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
  let guard = 0;
  while (rest.length > 3 && guard++ < 1000) {
    let cut = false;
    for (let k = 0; k < rest.length; k++) {
      const a = pts[rest[(k + rest.length - 1) % rest.length]], b = pts[rest[k]], c = pts[rest[(k + 1) % rest.length]];
      if (cross(a, b, c) <= 1e-12) continue;
      const inside = rest.some((j) => { const p = pts[j]; return p !== a && p !== b && p !== c && cross(a, b, p) >= 0 && cross(b, c, p) >= 0 && cross(c, a, p) >= 0; });
      if (inside) continue;
      tri.push([rest[(k + rest.length - 1) % rest.length], rest[k], rest[(k + 1) % rest.length]]); rest.splice(k, 1); cut = true; break;
    }
    if (!cut) throw new Error("A recipe's outline crosses itself.");
  }
  if (rest.length === 3) tri.push(rest.slice());
  for (const [a, b, c] of tri) { const m = pos.length / 3; for (const j of [a, b, c]) pos.push(pts[j][0], pts[j][1], hz); idx.push(m, m + 1, m + 2); }
  for (const [a, b, c] of tri) { const m = pos.length / 3; for (const j of [a, c, b]) pos.push(pts[j][0], pts[j][1], -hz); idx.push(m, m + 1, m + 2); }
  for (let i = 0; i < n; i++) { const a = pts[i], b = pts[(i + 1) % n], m = pos.length / 3; pos.push(a[0], a[1], hz, b[0], b[1], hz, b[0], b[1], -hz, a[0], a[1], -hz); idx.push(m, m + 1, m + 2, m, m + 2, m + 3); }
  return [{ pos, idx, flat: true }];
}

// ---- turning a surface into world triangles with normals
const P3P_MAX_TRIANGLES = 120000;
function p3pPlace(surfaces, scale, rotDeg, at, spin) {   // spin: [axis, degrees] a turn about the world axis after the part's own turn
  const [rx, ry, rz] = rotDeg.map((d) => d * Math.PI / 180), cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry), cz = Math.cos(rz), sz = Math.sin(rz);
  const apply = (x, y, z) => {
    x *= scale[0]; y *= scale[1]; z *= scale[2];
    let t = y * cx - z * sx; z = y * sx + z * cx; y = t;       // about x
    t = x * cy + z * sy; z = -x * sy + z * cy; x = t;           // about y
    t = x * cz - y * sz; y = x * sz + y * cz; x = t;            // about z
    if (spin && spin[1]) {
      const a = spin[1] * Math.PI / 180, c = Math.cos(a), sn = Math.sin(a);
      if (spin[0] === "y") { t = x * c + z * sn; z = -x * sn + z * c; x = t; } else if (spin[0] === "z") { t = x * c - y * sn; y = x * sn + y * c; x = t; } else { t = y * c - z * sn; z = y * sn + z * c; y = t; }
    }
    return [x + at[0], y + at[1], z + at[2]];
  };
  return surfaces.map((s) => { const pos = []; for (let i = 0; i < s.pos.length; i += 3) pos.push(...apply(s.pos[i], s.pos[i + 1], s.pos[i + 2])); return { pos, idx: s.idx.slice(), flat: s.flat }; });
}
function p3pNormals(s) {
  const p = s.pos, n = new Float32Array(p.length), idx = s.idx;
  for (let t = 0; t < idx.length; t += 3) {
    const a = idx[t] * 3, b = idx[t + 1] * 3, c = idx[t + 2] * 3;
    const ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2], vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    for (const k of [a, b, c]) { n[k] += nx; n[k + 1] += ny; n[k + 2] += nz; }
  }
  for (let i = 0; i < n.length; i += 3) { const l = Math.hypot(n[i], n[i + 1], n[i + 2]) || 1; n[i] /= l; n[i + 1] /= l; n[i + 2] /= l; }
  return n;
}

// ---- the recipe's parameters
/** The values a recipe will use: its own defaults, then the given ones, each number held to its slider's range, each choice to its options, each colour to #rrggbb. */
const p3pValues = (recipe, given = {}) => heldValues(recipe.params, given);
const p3pHex = (h) => [1, 3, 5].map((i) => Math.pow(parseInt(h.slice(i, i + 2), 16) / 255, 2.2));   // sRGB to the linear colour glTF wants

/** The prop of a recipe as {materials, primitives: [{mat, pos, normal, idx}]} (nothing written yet). */
function p3pMesh(recipe, given) {
  const vals = p3pValues(recipe, given), vars = { ...Object.fromEntries(Object.entries(vals).filter(([, v]) => typeof v === "number")) };
  for (const [k, e] of Object.entries(recipe.vars || {})) vars[k] = p3pExpr(e, vars);
  const E = (e) => p3pExpr(e, vars), V = (a, d) => (Array.isArray(a) ? a : d).map(E);
  const mats = [], matIndex = new Map(), made = typeof wdSurfaceOf === "function" ? wdMadeOf(wdSurfaceOf(given || {})?.made, p3pImages()) : null;   // (the Surface rows are added when the recipes load, so a recipe alone has none)
  const matOf = (name) => {
    const def = (recipe.materials || {})[name];
    if (!def) throw new Error("A recipe part uses a material it doesn't have: " + name);
    let c, m = def.metal ?? 0, r = def.rough ?? 0.6;
    const pick = (ref) => (typeof ref === "string" && ref.startsWith("$") ? vals[ref.slice(1)] : ref);
    if (def.preset) { const pr = P3P_MATERIALS[pick(def.preset)]; if (!pr) throw new Error("A recipe material names a preset it doesn't have."); [c, m, r] = pr; }
    if (def.color) c = pick(def.color);
    if (!/^#[0-9a-f]{6}$/i.test(String(c))) throw new Error("A recipe material has no colour.");
    if (made && !def.emit) { if (made.color && !made.maps) { c = made.color; m = made.metal; } r = made.rough; }   // Made of (world-surface.js): the studio's own keep their colours
    const key = `${c}|${m}|${r}|${def.emit || 0}`;
    if (!matIndex.has(key)) { matIndex.set(key, mats.length); mats.push({ color: c, metal: m, rough: r, emit: def.emit || 0 }); }
    return matIndex.get(key);
  };
  const prims = new Map(), add = (mat, surfaces, name = "") => {
    const key = `${mat}|${name}`, g = prims.get(key) || { mat, name, parts: [] }; prims.set(key, g); g.parts.push(...surfaces);
  };
  let triangles = 0;
  const emit = (part, extra = {}) => {
    const segs = Math.max(6, Math.min(64, Math.round(part.segs ?? 24)));
    let sf;
    switch (part.shape) {
      case "box": sf = p3pBox(V(part.size, [1, 1, 1])); break;
      case "cyl": sf = p3pCyl(Math.max(0, E(part.r)), Math.max(1e-4, E(part.h)), Math.max(0, part.r2 === undefined ? E(part.r) : E(part.r2)), segs); break;
      case "sphere": sf = p3pSphere(Math.max(1e-4, E(part.r)), segs); break;
      case "torus": sf = p3pTorus(E(part.r), Math.max(1e-4, E(part.tube)), part.arc ? V(part.arc, [0, 360]) : [0, 360], segs, 10); break;
      case "lathe": sf = p3pLathe((part.profile || []).map((q) => V(q, [0, 0])), segs, !!part.caps); break;
      case "extrude": sf = p3pExtrude((part.outline || []).map((q) => V(q, [0, 0])), Math.max(1e-4, E(part.depth))); break;
      default: throw new Error("A recipe part has a shape the maker doesn't know: " + String(part.shape).slice(0, 20));
    }
    const sc = part.scale ? V(part.scale, [1, 1, 1]) : [1, 1, 1], rot = V(part.rot, [0, 0, 0]), at = V(part.at, [0, 0, 0]);
    const rep = part.repeat;
    const copies = [];
    if (!rep) copies.push([rot, at]);
    else {
      const n = Math.max(1, Math.min(64, Math.round(E(rep.count))));
      for (let k = 0; k < n; k++) {
        if (rep.step) { const st = V(rep.step, [0, 0, 0]); copies.push([rot, [at[0] + st[0] * k, at[1] + st[1] * k, at[2] + st[2] * k]]); }
        else {   // round an axis (default y), each copy turned that much about it
          const a = k / n * 360, ax = rep.axis || "y", c = Math.cos(a * Math.PI / 180), s = Math.sin(a * Math.PI / 180);
          const pv = V(rep.pivot, [0, 0, 0]), d = [at[0] - pv[0], at[1] - pv[1], at[2] - pv[2]];   // turned about the axis through the pivot
          const q = ax === "y" ? [d[0] * c + d[2] * s, d[1], -d[0] * s + d[2] * c] : ax === "z" ? [d[0] * c - d[1] * s, d[0] * s + d[1] * c, d[2]] : [d[0], d[1] * c - d[2] * s, d[1] * s + d[2] * c];
          copies.push([rot, [pv[0] + q[0], pv[1] + q[1], pv[2] + q[2]], [ax, a]]);
        }
      }
    }
    const m = matOf(part.mat);
    for (const [r, a, spin] of copies) { const placed = p3pPlace(sf, sc, r, a, spin); triangles += placed.reduce((t, s) => t + s.idx.length / 3, 0); if (triangles > P3P_MAX_TRIANGLES) throw new Error("That prop is too detailed (more than " + P3P_MAX_TRIANGLES + " triangles)."); add(m, placed, /^[a-z][a-z0-9-]{0,30}$/.test(part.name || "") ? part.name : ""); }
  };
  for (const part of recipe.parts || []) {
    if (part.if !== undefined && !E(part.if)) continue;
    emit(part);
  }
  const primitives = [];
  for (const g of prims.values()) {
    const pos = [], idx = [];
    for (const s of g.parts) { const base = pos.length / 3; pos.push(...s.pos); for (const i of s.idx) idx.push(i + base); }
    // flat surfaces get their own normal per corner (the corners are already not shared); smooth ones share, as built
    primitives.push({ mat: g.mat, name: g.name, pos: Float32Array.from(pos), idx: Uint32Array.from(idx), normal: p3pNormals({ pos, idx }) });
  }
  const pivots = Object.fromEntries((recipe.parts || []).filter((p) => p.name && ["top", "bottom", "left", "right"].includes(p.pivot)).map((p) => [p.name, p.pivot]));
  return { materials: mats, primitives, triangles, values: vals, pivots };
}

/** Rough (the 3D player's wdRough, 2026-12-27): when values.rough is above 0 every smooth part gets small bumps, values.bumps wide
 *  (metres). Glowing parts stay smooth. Off (0, or no 3D player page), the prop is exactly as before. */
function p3pRoughen(mesh, values = {}) {
  const rough = Math.max(0, Math.min(1, Number(values.rough) || 0)), size = Math.max(0.02, Math.min(1, Number(values.bumps) || 0.15));
  if (!rough || typeof wdRough !== "function") return mesh;
  const each = Math.max(2000, Math.floor(P3P_MAX_TRIANGLES / Math.max(1, mesh.primitives.length)));
  mesh.primitives = mesh.primitives.map((p, i) => { if (mesh.materials[p.mat]?.emit) return p; const r = wdRough(p.pos, p.normal, p.idx, rough * size * 0.35, size, 40 + i, each); return { ...p, pos: r.pos, normal: r.nor, idx: r.idx }; });
  mesh.triangles = mesh.primitives.reduce((t, p) => t + p.idx.length / 3, 0);
  return mesh;
}
/** The prop as a binary glTF (an ArrayBuffer). */
function p3pGlb(mesh, name = "prop") {
  const bufs = [], views = [], accessors = [], prims = [];
  let off = 0;
  const push = (arr, target) => { const b = new Uint8Array(arr.buffer, arr.byteOffset, arr.byteLength); const pad = (4 - (off % 4)) % 4; off += pad; views.push({ buffer: 0, byteOffset: off, byteLength: b.length, target }); bufs.push([pad, b]); off += b.length; return views.length - 1; };
  for (const p of mesh.primitives) {
    const lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity];
    for (let i = 0; i < p.pos.length; i += 3) for (let k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], p.pos[i + k]); hi[k] = Math.max(hi[k], p.pos[i + k]); }
    const a = accessors.length;
    accessors.push({ bufferView: push(p.pos, 34962), componentType: 5126, count: p.pos.length / 3, type: "VEC3", min: lo, max: hi });
    accessors.push({ bufferView: push(p.normal, 34962), componentType: 5126, count: p.normal.length / 3, type: "VEC3" });
    accessors.push({ bufferView: push(p.idx, 34963), componentType: 5125, count: p.idx.length, type: "SCALAR" });
    if (p.color) accessors.push({ bufferView: push(p.color, 34962), componentType: 5126, count: p.color.length / 3, type: "VEC3" });   // (the corners' still shading)
    prims.push({ attributes: { POSITION: a, NORMAL: a + 1, ...(p.color ? { COLOR_0: a + 3 } : {}) }, indices: a + 2, material: p.mat, mode: 4 });
  }
  const groups = [...new Set(mesh.primitives.map((p) => p.name || ""))];
  const json = {
    asset: { version: "2.0", generator: "Pixel Studios prop maker" }, scene: 0, scenes: [{ nodes: groups.map((_, i) => i), ...(mesh.surface ? { extras: { psSurface: mesh.surface } } : {}) }],
    nodes: groups.map((g, i) => ({ name: g || name, mesh: i, ...(g ? { extras: { psPart: g, ...(mesh.pivots?.[g] ? { psPivot: mesh.pivots[g] } : {}) } } : {}) })),   // a named part gets a node of its own
    meshes: groups.map((g) => ({ name: g || name, primitives: prims.filter((_, i) => (mesh.primitives[i].name || "") === g) })),
    materials: mesh.materials.map((m, i) => ({ name: "m" + i, doubleSided: true, pbrMetallicRoughness: { baseColorFactor: [...p3pHex(m.color), 1], metallicFactor: m.metal, roughnessFactor: m.rough },
      ...(m.emit ? { emissiveFactor: p3pHex(m.color).map((c) => Math.min(1, c * m.emit)) } : {}) })),
    accessors, bufferViews: views,
  };
  const bin = new Uint8Array(off); let at = 0; for (const [pad, b] of bufs) { at += pad; bin.set(b, at); at += b.length; }
  return p3GlbFile(json, bin);   // (3d player/page/glb-file.js)
}

/** Your saved materials (world-surface.js) are in the page's list of pictures; there is none outside the page. */
const p3pImages = () => (typeof S !== "undefined" && S?.images) || [];
/** The Surface section (world-surface.js): {made, worn, dirty, glow} when any is set. The file then carries the colour, metalness and shine, and the corners'
 *  still shading (a colour for each corner), and the rest as a recipe the 3D player follows when it shows it (psSurface). */
function p3pSurface(mesh, values = {}) {
  const s = typeof wdSurfaceOf === "function" ? wdSurfaceOf(values) : null; if (!s) return mesh;
  const all = mesh.primitives, n = all.reduce((t, p) => t + p.pos.length, 0), pos = new Float32Array(n), nor = new Float32Array(n);
  let at = 0; for (const p of all) { pos.set(p.pos, at); nor.set(p.normal, at); at += p.pos.length; }
  const shade = wdCorners(pos, nor); at = 0;
  mesh.primitives = all.map((p) => { const k = p.pos.length / 3, col = new Float32Array(k * 3); for (let i = 0; i < k; i++) col[i * 3] = col[i * 3 + 1] = col[i * 3 + 2] = mesh.materials[p.mat]?.emit ? 1 : shade[at + i]; at += k; return { ...p, color: col }; });
  mesh.surface = s;
  return mesh;
}
/** A recipe's prop as a .glb: recipe (a data object), values (the sliders' values). Throws an Error saying what is wrong with the recipe. */
function p3pBuild(recipe, values) {
  const mesh = p3pMesh(recipe, values);
  if (!mesh.primitives.length) throw new Error("That recipe makes nothing.");
  p3pRoughen(mesh, values); p3pSurface(mesh, values);
  return p3pGlb(mesh, String(recipe.name || recipe.id || "prop").slice(0, 40));
}

// ---- the studio's page: the recipes come from the add-on's folder (one file each) and the player's "Make a prop" form uses them
let p3pRecipes = null;
async function p3pLoadRecipes() {
  if (p3pRecipes) return p3pRecipes;
  const r = await fetch("/api/prop-maker/recipes");
  if (!r.ok) throw new Error("The recipes couldn't be loaded.");
  const has = (x, k) => (x.params || []).some((q) => q.key === k), more = (x) => [...(typeof WD_ROUGH_PARAMS !== "undefined" && !has(x, "rough") ? WD_ROUGH_PARAMS : []), ...(typeof wdSurfaceParams === "function" && !has(x, "made") ? wdSurfaceParams(p3pImages()) : [])];
  p3pRecipes = ((await r.json()).recipes || []).map((x) => (more(x).length ? { ...x, params: [...(x.params || []), ...more(x)] } : x));   // every prop can be made rough, and of something
  return p3pRecipes;
}
/** A drawing (the Draw a prop form's shapes) as a recipe with one slider, Size. */
function p3pFromShapes(shapes, name) {
  const n = (v) => Math.round((Number(v) || 0) * 1000) / 1000, S = (v) => `${n(v)}*size`;
  const finish = { matte: [0, 0.85], shiny: [0.1, 0.25], metal: [0.9, 0.35], glow: [0, 0.6] };
  const materials = {}, parts = shapes.filter((s) => !s.hole).map((s, i) => {
    const [metal, rough] = finish[s.finish] || finish.matte;
    materials["m" + i] = { color: s.color, metal, rough, ...(s.finish === "glow" ? { emit: 0.8 } : {}) };
    const base = { box: { shape: "box", size: [1, 1, 1] }, cylinder: { shape: "cyl", r: 0.5, h: 1 }, cone: { shape: "cyl", r: 0.5, r2: 0, h: 1 }, ball: { shape: "sphere", r: 0.5 }, ring: { shape: "torus", r: 0.4, tube: 0.1 } }[s.shape];
    if (!base) throw new Error("That shape isn't known: " + s.shape);
    return { ...base, scale: [S(s.w), S(s.h), S(s.shape === "ring" ? s.d * 5 : s.d)], rot: [n(s.rx), n(s.ry), n(s.rz)], at: [S(s.x), S(s.y), S(s.z)], mat: "m" + i, ...(s.part ? { name: s.part, ...(s.pivot ? { pivot: s.pivot } : {}) } : {}) };   // (the ring is 0.2 thick before it is scaled)
  });
  return { id: "drawn", name: String(name).slice(0, 40), what: "Drawn from scratch.", params: [{ key: "size", label: "Size", type: "number", min: 0.25, max: 3, step: 0.05, def: 1 }], materials, parts };
}
async function p3pSave(recipe) {
  const kept = await p3dSaveRecipe("/api/prop-maker/recipes", recipe);
  p3pRecipes = null;
  return kept;
}
if (typeof ADDONS !== "undefined" && ADDONS["3d-player"]?.propEngines) {
  ADDONS["3d-player"].propEngines.push({ id: "builtin", label: "Pixel Studios 3D props maker", recipes: p3pLoadRecipes, build: async (recipe, values) => p3pBuild(recipe, values), fromShapes: p3pFromShapes, save: p3pSave });
}
