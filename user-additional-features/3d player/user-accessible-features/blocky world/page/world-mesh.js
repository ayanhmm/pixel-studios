// Blocky world: faces and files (2026-12-25). bwMeshVoxels turns blocks into faces (only those that show), bwMeshBoxes does the same for
// a prop's thin boxes, and bwGlb writes a prop as a .glb (one mesh, the atlas picture, metres: one block is one metre, standing on y = 0,
// its middle at x = 0, z = 0). No third-party code. Names start with bw.

const BW_FACES = [   // name, normal, the 4 corners (0 or 1 along x, y, z), picture coordinates of a corner
  ["top", [0, 1, 0], [[0, 1, 0], [0, 1, 1], [1, 1, 1], [1, 1, 0]], (c) => [c[0], c[2]], 1.0],
  ["bottom", [0, -1, 0], [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]], (c) => [c[0], 1 - c[2]], 0.5],
  ["east", [1, 0, 0], [[1, 0, 0], [1, 1, 0], [1, 1, 1], [1, 0, 1]], (c) => [1 - c[2], 1 - c[1]], 0.8],
  ["west", [-1, 0, 0], [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]], (c) => [c[2], 1 - c[1]], 0.8],
  ["south", [0, 0, 1], [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], (c) => [c[0], 1 - c[1]], 0.68],
  ["north", [0, 0, -1], [[0, 0, 0], [0, 1, 0], [1, 1, 0], [1, 0, 0]], (c) => [1 - c[0], 1 - c[1]], 0.68]].map((f) => {
  const [, n, q] = f, e1 = q[1].map((v, i) => v - q[0][i]), e2 = q[2].map((v, i) => v - q[0][i]);
  const cross = [e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]];
  return [...f, cross[0] * n[0] + cross[1] * n[1] + cross[2] * n[2] > 0 ? [0, 1, 2, 0, 2, 3] : [0, 2, 1, 0, 3, 2]];
});
const BW_ATLAS = 128, BW_TILE = 16;

class BwMesh {
  constructor(grow = 0) { this.grow = grow; this.pos = []; this.nor = []; this.uv = []; this.col = []; this.idx = []; }
  /** Add another mesh's faces (a prop's boxes in a world). */
  append(m) { const base = this.pos.length / 3; for (const k of ["pos", "nor", "uv", "col"]) for (const v of m[k]) this[k].push(v); for (const i of m.idx) this.idx.push(base + i); }
  /** One face: corners (world positions), the tile, how much of the tile it shows (w, h in pixels: 16 is all), brightness and a tint. */
  face(f, ox, oy, oz, sx, sy, sz, tile, wpx, hpx, shade, tint) {
    const [, n, corners, uvOf, , order] = f, base = this.pos.length / 3, tx = (bwTile(tile) % 8) * BW_TILE, ty = Math.floor(bwTile(tile) / 8) * BW_TILE;
    for (const c of corners) {
      this.pos.push(ox + (c[0] ? sx + this.grow : -this.grow), oy + (c[1] ? sy + this.grow : -this.grow), oz + (c[2] ? sz + this.grow : -this.grow)); this.nor.push(n[0], n[1], n[2]);
      const [u, v] = uvOf(c), uu = tx + 0.02 + u * (wpx - 0.04), vv = ty + (n[1] ? 0.02 + v * (hpx - 0.04) : BW_TILE - hpx + 0.02 + v * (hpx - 0.04));
      this.uv.push(uu / BW_ATLAS, vv / BW_ATLAS);
      this.col.push(shade * tint[0], shade * tint[1], shade * tint[2]);
    }
    for (const i of order) this.idx.push(base + i);
  }
}

const BW_LEAFY = /leaves|needles/i;
/** The faces of a land: {solid, water} meshes (positions in blocks). tint: [r, g, b] for the time of day. */
function bwMeshVoxels(w, tint = [1, 1, 1]) {
  const S = w.size, H = w.height, solid = Object.assign(new BwMesh(0.004), { leaves: [] }), water = new BwMesh(), v = w.vox, at = (x, y, z) => (x < 0 || z < 0 || y < 0 || x >= S || z >= S || y >= H ? 0 : v[(y * S + z) * S + x]);
  for (let y = 0; y < H; y++) for (let z = 0; z < S; z++) for (let x = 0; x < S; x++) {
    const b = v[(y * S + z) * S + x];
    if (!b) continue;
    const def = BW_BLOCKS[b], isWater = b === BW.water;
    for (const f of BW_FACES) {
      const n = f[1], nb = at(x + n[0], y + n[1], z + n[2]);
      if (isWater ? nb !== 0 : nb !== 0 && nb !== BW.water) continue;   // hidden by a block next to it (water shows only against air; a block shows through water)
      const tile = f[0] === "top" ? def[1] : f[0] === "bottom" ? def[2] : def[3];
      if (isWater) water.face(f, x, y - 0.12, z, 1, 1, 1, tile, 16, 16, f[4], tint);
      else { if (BW_LEAFY.test(def[0])) solid.leaves.push(solid.pos.length / 3); solid.face(f, x, y, z, 1, 1, 1, tile, 16, 16, f[4], tint); }   // (leaves: where each leafy face starts, so it can bend in the wind)
    }
  }
  if (w.boxes?.length) solid.append(bwMeshProp({ cells: [], boxes: w.boxes }, tint, true));   // the thin parts of the things on the land
  return { solid, water };
}

/** A prop: {cells: [[x, y, z, block]], boxes: [{ext: [x0, y0, z0, x1, y1, z1] in pixels (16 to a block), tiles: {top, bottom, side} or a name}]} → a mesh in blocks. */
function bwMeshProp(prop, tint = [1, 1, 1], shaded = false) {
  const m = new BwMesh(), key = (x, y, z) => `${x},${y},${z}`, have = new Map(prop.cells.map(([x, y, z, b]) => [key(x, y, z), b]));
  for (const [x, y, z, b] of prop.cells) {
    const def = BW_BLOCKS[b];
    for (const f of BW_FACES) { const n = f[1]; if (have.has(key(x + n[0], y + n[1], z + n[2]))) continue; m.face(f, x, y, z, 1, 1, 1, f[0] === "top" ? def[1] : f[0] === "bottom" ? def[2] : def[3], 16, 16, shaded ? f[4] : 1, tint); }
  }
  const cut = (a, b) => { const r = []; for (let p = a; p < b - 1e-6; p += 16) r.push([p, Math.min(b, p + 16)]); return r; };   // a picture is 16 pixels: a longer part is made of pieces
  for (const bx of prop.boxes || []) {
    const t = typeof bx.tiles === "string" ? { top: bx.tiles, bottom: bx.tiles, side: bx.tiles } : bx.tiles, k = 1 / 16;
    for (const [x0, x1] of cut(bx.ext[0], bx.ext[3])) for (const [y0, y1] of cut(bx.ext[1], bx.ext[4])) for (const [z0, z1] of cut(bx.ext[2], bx.ext[5])) {
      const dim = { x: x1 - x0, y: y1 - y0, z: z1 - z0 };
      for (const f of BW_FACES) {
        const name = f[0], tile = name === "top" ? t.top : name === "bottom" ? t.bottom : t.side;
        const [wpx, hpx] = name === "top" || name === "bottom" ? [dim.x, dim.z] : name === "east" || name === "west" ? [dim.z, dim.y] : [dim.x, dim.y];
        m.face(f, x0 * k, y0 * k, z0 * k, dim.x * k, dim.y * k, dim.z * k, tile, wpx, hpx, shaded ? f[4] : 1, tint);
      }
    }
  }
  return m;
}

/** A prop's mesh as a .glb (ArrayBuffer): png = the atlas picture's bytes, centred on x and z, standing on y = 0. */
function bwGlb(mesh, png, name = "Blocky prop") {
  const lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity];
  for (let i = 0; i < mesh.pos.length; i += 3) for (let k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], mesh.pos[i + k]); hi[k] = Math.max(hi[k], mesh.pos[i + k]); }
  const cx = (lo[0] + hi[0]) / 2, cz = (lo[2] + hi[2]) / 2, pos = new Float32Array(mesh.pos.length);
  for (let i = 0; i < pos.length; i += 3) { pos[i] = mesh.pos[i] - cx; pos[i + 1] = mesh.pos[i + 1] - lo[1]; pos[i + 2] = mesh.pos[i + 2] - cz; }
  const parts = [], views = [], accessors = []; let size = 0;
  const view = (bytes, target) => { const pad = (4 - (size % 4)) % 4; if (pad) { parts.push(new Uint8Array(pad)); size += pad; } views.push({ buffer: 0, byteOffset: size, byteLength: bytes.byteLength, ...(target ? { target } : {}) }); parts.push(bytes); size += bytes.byteLength; return views.length - 1; };
  const acc = (arr, type, comp, n, target, bounds) => { const a = { bufferView: view(new Uint8Array(arr.buffer, arr.byteOffset, arr.byteLength), target), componentType: comp, count: arr.length / n, type }; if (bounds) { a.min = [lo[0] - cx, 0, lo[2] - cz]; a.max = [hi[0] - cx, hi[1] - lo[1], hi[2] - cz]; } accessors.push(a); return accessors.length - 1; };
  const big = mesh.pos.length / 3 > 65000, P = acc(pos, "VEC3", 5126, 3, 34962, true), N = acc(new Float32Array(mesh.nor), "VEC3", 5126, 3, 34962), T = acc(new Float32Array(mesh.uv), "VEC2", 5126, 2, 34962);
  const I = acc(big ? new Uint32Array(mesh.idx) : new Uint16Array(mesh.idx), "SCALAR", big ? 5125 : 5123, 1, 34963), img = view(new Uint8Array(png));
  const json = { asset: { version: "2.0", generator: "Pixel Studios blocky world" }, scene: 0, scenes: [{ nodes: [0] }], nodes: [{ name, mesh: 0 }],
    meshes: [{ name, primitives: [{ attributes: { POSITION: P, NORMAL: N, TEXCOORD_0: T }, indices: I, material: 0 }] }],
    materials: [{ name: "blocks", pbrMetallicRoughness: { baseColorTexture: { index: 0 }, metallicFactor: 0, roughnessFactor: 0.95 }, doubleSided: true }],
    textures: [{ sampler: 0, source: 0 }], samplers: [{ magFilter: 9728, minFilter: 9728, wrapS: 33071, wrapT: 33071 }], images: [{ bufferView: img, mimeType: "image/png" }], extras: { blockyProp: name } };
  const blob = new Uint8Array(size); let at = 0; for (const p of parts) { blob.set(p, at); at += p.byteLength; }
  return p3GlbFile({ ...json, bufferViews: views, accessors }, blob);   // (3d player/page/glb-file.js)
}

// A saved prop read back into its blocks (2026-12-27), so ✎ Edit works for one built block by block, and for one saved before a prop kept its recipe. bwGlb wrote every face as four
// points with the part of the tiles picture it shows: whole blocks first (only the sides that show), then each thin part as six faces.
/** A prop's .glb (an ArrayBuffer) → {cells: [[x, y, z, block]], boxes: [{ext, tiles}]}; null when it isn't one of ours. */
function bwReadProp(buffer) {
  let json, bin; try { ({ json, bin } = poRead(poBare(buffer))); } catch { return null; }
  if (!json.extras?.blockyProp) return null;
  const A = json.meshes[0].primitives[0].attributes, read = (i, n) => { const a = json.accessors[i], v = json.bufferViews[a.bufferView], at = (v.byteOffset || 0) + (a.byteOffset || 0); return new Float32Array(bin.slice(at, at + a.count * n * 4).buffer); };
  const pos = read(A.POSITION, 3), nor = read(A.NORMAL, 3), uv = read(A.TEXCOORD_0, 2), faces = [], near = (a, b) => Math.abs(a - b) < 1e-3, cut = (v) => Math.round(v * 1e4) / 1e4;
  for (let i = 0; i < pos.length / 3; i += 4) {
    const lo = [0, 1, 2].map((k) => Math.min(...[0, 1, 2, 3].map((c) => pos[(i + c) * 3 + k]))), hi = [0, 1, 2].map((k) => Math.max(...[0, 1, 2, 3].map((c) => pos[(i + c) * 3 + k])));
    const u = [0, 1, 2, 3].reduce((s, c) => s + uv[(i + c) * 2], 0) / 4, v = [0, 1, 2, 3].reduce((s, c) => s + uv[(i + c) * 2 + 1], 0) / 4;
    faces.push({ side: BW_FACES.findIndex((f) => f[1].every((n, k) => near(n, nor[i * 3 + k]))), lo, hi, tile: BW_TILES[Math.floor(u * 8) + Math.floor(v * 8) * 8] });
  }
  // from the end: six faces in the writer's order round one space are a thin part (or a block on its own)
  const boxes = [];
  while (faces.length >= 6) {
    const six = faces.slice(-6), [t, b, e, w] = six; if (!six.every((f, i) => f.side === i)) break;
    const lo = [w.lo[0], b.lo[1], t.lo[2]], hi = [e.hi[0], t.hi[1], t.hi[2]];
    if (!six.every((f) => [0, 1, 2].every((k) => near(f.lo[k], BW_FACES[f.side][1][k] > 0 ? hi[k] : lo[k]) && near(f.hi[k], BW_FACES[f.side][1][k] < 0 ? lo[k] : hi[k])))) break;
    boxes.unshift({ lo, hi, tiles: { top: t.tile, bottom: b.tile, side: e.tile } }); faces.length -= 6;
  }
  const blockOf = (s) => BW_BLOCKS.findIndex((d) => d && (!s.top || d[1] === s.top) && (!s.bottom || d[2] === s.bottom) && (!s.side || d[3] === s.side));
  const whole = (x) => [0, 1, 2].every((k) => near(x.hi[k] - x.lo[k], 1));
  // the model was moved so its middle is at 0: moved back so its blocks are on whole numbers again
  const cellLo = (f) => f.lo.map((v, k) => (BW_FACES[f.side][1][k] > 0 ? v - 1 : v)), first = faces.length ? cellLo(faces[0]) : boxes.find((x) => whole(x) && blockOf(x.tiles) > 0)?.lo || [0, 0, 0], off = first.map((v) => Math.round(v) - v);
  const cells = new Map(), put = (lo, seen) => { const p = lo.map((v, k) => Math.round(v + off[k])), id = p.join(); cells.set(id, { p, seen: { ...(cells.get(id)?.seen || {}), ...seen } }); };
  for (const f of faces) put(cellLo(f), { [f.side === 0 ? "top" : f.side === 1 ? "bottom" : "side"]: f.tile });
  const thin = [];
  for (const x of boxes) { const at = x.lo.map((v, k) => v + off[k]); if (whole(x) && at.every((v) => near(v, Math.round(v))) && blockOf(x.tiles) > 0) put(x.lo, x.tiles); else thin.push({ ext: [...at, ...x.hi.map((v, k) => v + off[k])].map((v) => cut(v * 16)), tiles: x.tiles }); }
  return { cells: [...cells.values()].map(({ p, seen }) => [...p, Math.max(1, blockOf(seen))]), boxes: thin };
}
