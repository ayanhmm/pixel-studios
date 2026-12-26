// Toy-style characters: the whole figure and its .glb (2026-12-26). A round head, a broad smooth body, arms and legs that bend softly at the elbow and
// the knee, a drawn face, hair, a hat and something on the back. The skeleton is the blocky person's (names and heights), so every movement, 3D scene
// and lip sync works as it is. What it was made from is kept in the file (extras.blocky), like the pixel ones. Names start with ty.

/** Its bones: [[name, parent, [x, y, z]]…]. half: half the body's width, arm: half an arm's width. */
function tyBones({ half, arm }) {
  const ax = half + arm + 0.06, out = [["hips", null, [0, 12, 0]], ["spine01", "hips", [0, 14, 0]], ["neck01", "spine01", [0, 24, 0]], ["head", "neck01", [0, 25, 0]]];
  for (const [s, k] of [["L", 1], ["R", -1]]) out.push([`upperarm01.${s}`, "spine01", [k * ax, 22, 0]], [`lowerarm01.${s}`, `upperarm01.${s}`, [k * ax, 18, 0]], [`hand.${s}`, `lowerarm01.${s}`, [k * ax, 14, 0]],
    [`upperleg01.${s}`, "hips", [k * half / 2, 12, 0]], [`lowerleg01.${s}`, `upperleg01.${s}`, [k * half / 2, 6, 0]], [`foot.${s}`, `lowerleg01.${s}`, [k * half / 2, 2, 0]]);
  return out;
}
/** The figure's body: {M (its mesh), bones}. */
function tyFigure(spec) {
  const toy = spec.toy || {}, size = spec.slim ? { half: 5, arm: 2.35 } : { half: 6, arm: 2.85 }, bones = tyBones(size), M = tyMesh(), n = (b) => bones.findIndex((x) => x[0] === b);
  const only = (b) => { const w = [[n(b), 1]]; return () => w; }, head = only("head"), spine = only("spine01"), { half, arm } = size, ax = half + arm + 0.06;
  /** Along a limb: which bone carries a height, two sharing it around each joint, so it bends without a gap. */
  const limb = (up, low, end, joint, wrist) => (p) => { const share = (y, at, by) => Math.max(0, Math.min(1, (at + by - y) / (2 * by))), a = share(p[1], joint, 1.3), b = share(p[1], wrist, 0.5); return b > 0 ? [[n(low), 1 - b], [n(end), b]] : [[n(up), 1 - a], [n(low), a]]; };
  const bend = (j, w) => [-1.3, -0.8, -0.3, 0.3, 0.8, 1.3].map((d) => j + d).concat([w - 0.5, w, w + 0.5]);
  tyColumn(M, { outline: tyBoxOutline(half, 2.95, 0.55), rings: tyRings(12, 24, 0.55), w: spine, rects: tyRects("body") });
  for (const [s, k] of [["L", 1], ["R", -1]]) {
    tyColumn(M, { outline: tyBoxOutline(arm, 2.85, 0.75), rings: tyRings(12, 24, 0.75, bend(18, 14)), cx: k * ax, w: limb(`upperarm01.${s}`, `lowerarm01.${s}`, `hand.${s}`, 18, 14), rects: tyRects("arm" + s) });
    tyColumn(M, { outline: tyBoxOutline(half / 2 - 0.04, 2.9, 0.5), rings: tyRings(0, 12, 0.5, bend(6, 2)), cx: k * half / 2, w: limb(`upperleg01.${s}`, `lowerleg01.${s}`, `foot.${s}`, 6, 2), rects: tyRects("leg" + s) });
  }
  M.headAt = M.idx.length;
  const barrel = tyRings(24.05, 32, 1.5, [26, 27, 28, 29, 30], 5).map((r) => ({ y: r.y, in: r.in + 0.25 * ((r.y - 28) / 4) ** 2 }));
  tyColumn(M, { outline: tyRoundOutline(TY_R), rings: barrel, w: head, rects: tyRects("head") });
  const hat = toy.hat || "none";
  tyHair(M, spec.hairStyle || "none", { w: head, swatch: tySwatch("hair"), covered: TY_COVERS.includes(hat) });
  tyHat(M, hat, { w: head, hat: tySwatch("hat"), trim: tySwatch("trim") });
  tyBack(M, toy.back || "none", { w: spine, colour: tySwatch("back"), trim: tySwatch("trim"), half });
  return { M, bones };
}

/** The .glb (an ArrayBuffer): png = the body's picture as bytes, spec = what to keep. */
function tyBuild({ png, spec }) {
  const { M, bones } = tyFigure(spec), B = new BkBuf(), f32 = (a) => new Float32Array(a), headB = bones.findIndex((b) => b[0] === "head"), PX = (a) => f32(a.map((v) => v * BK_PX));
  const prims = [{ attributes: { POSITION: B.accessor(PX(M.pos), "VEC3", 5126, 3, 34962, true), NORMAL: B.accessor(f32(M.nor), "VEC3", 5126, 3, 34962), TEXCOORD_0: B.accessor(f32(M.uv), "VEC2", 5126, 2, 34962),
    JOINTS_0: B.accessor(new Uint16Array(M.jnt), "VEC4", 5123, 4, 34962), WEIGHTS_0: B.accessor(f32(M.wgt), "VEC4", 5126, 4, 34962) }, indices: B.accessor(new Uint16Array(M.idx), "SCALAR", 5123, 1, 34963), material: 0 }];
  // the face: one part for each colour, every point with where it goes for each face shape
  const inks = Object.keys(TY_INKS), byInk = new Map(), points = (s, z) => [...s.top, ...s.bot].map((p) => tyOnFace(p, z));
  for (const s of tyFace(spec.toy?.face || "smile")) {
    if (!byInk.has(s.ink)) byInk.set(s.ink, { pos: [], idx: [], to: TY_SHAPES.map(() => []) });
    const P = byInk.get(s.ink), b = P.pos.length / 3, rest = points(s, s.z), m = s.top.length;
    P.pos.push(...rest.flat()); TY_SHAPES.forEach((k, i) => { const there = s.to[k] ? points(s.to[k], s.z) : rest; P.to[i].push(...there.flatMap((p, j) => tySub(p, rest[j]))); });
    for (let i = 0; i + 1 < m; i++) P.idx.push(b + m + i, b + m + i + 1, b + i + 1, b + m + i, b + i + 1, b + i);
  }
  const face = [...byInk].map(([ink, P]) => { const n = P.pos.length / 3; return { attributes: { POSITION: B.accessor(PX(P.pos), "VEC3", 5126, 3, 34962, true), NORMAL: B.accessor(f32(Array(n).fill([0, 0, 1]).flat()), "VEC3", 5126, 3, 34962),
    JOINTS_0: B.accessor(new Uint16Array(Array(n).fill([headB, 0, 0, 0]).flat()), "VEC4", 5123, 4, 34962), WEIGHTS_0: B.accessor(f32(Array(n).fill([1, 0, 0, 0]).flat()), "VEC4", 5126, 4, 34962) },
    indices: B.accessor(new Uint16Array(P.idx), "SCALAR", 5123, 1, 34963), targets: P.to.map((d) => ({ POSITION: B.accessor(PX(d), "VEC3", 5126, 3, 34962, true) })), material: 1 + inks.indexOf(ink) }; });
  const ibm = new Float32Array(bones.length * 16); bones.forEach(([, , w], i) => ibm.set([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -w[0] * BK_PX, -w[1] * BK_PX, -w[2] * BK_PX, 1], i * 16));
  const ibmAcc = B.accessor(ibm, "MAT4", 5126, 16), pngView = B.view(new Uint8Array(png)), at = (n) => bones.findIndex((b) => b[0] === n);
  const nodes = bones.map(([name, par, w]) => ({ name, translation: tySub(w, par ? bones[at(par)][2] : [0, 0, 0]).map((v) => v * BK_PX) }));
  bones.forEach(([, par], i) => { if (par) (nodes[at(par)].children ||= []).push(i); });
  nodes.push({ name: "Body", mesh: 0, skin: 0 }); if (face.length) nodes.push({ name: "Face", mesh: 1, skin: 0 });
  const lin = (h) => [...bkHex(h).map((v) => (v / 255) ** 2.2), 1];
  return p3GlbFile({ asset: { version: "2.0", generator: "Pixel Studios blocky characters (toy style)" }, scene: 0, scenes: [{ nodes: [0, bones.length, ...(face.length ? [bones.length + 1] : [])] }], nodes,
    meshes: [{ name: "Body", primitives: prims }, ...(face.length ? [{ name: "Face", primitives: face, weights: TY_SHAPES.map(() => 0), extras: { targetNames: TY_SHAPES } }] : [])],
    skins: [{ joints: bones.map((_, i) => i), inverseBindMatrices: ibmAcc, skeleton: 0 }],
    materials: [{ name: "body", pbrMetallicRoughness: { baseColorTexture: { index: 0 }, metallicFactor: 0, roughnessFactor: 0.85 }, doubleSided: true }, ...inks.map((k) => ({ name: k, pbrMetallicRoughness: { baseColorFactor: lin(TY_INKS[k]), metallicFactor: 0, roughnessFactor: k === "glass" ? 0.25 : 0.7 }, doubleSided: true }))],
    textures: [{ sampler: 0, source: 0 }], samplers: [{ magFilter: 9729, minFilter: 9987, wrapS: 33071, wrapT: 33071 }], images: [{ bufferView: pngView, mimeType: "image/png" }],
    extras: { blocky: spec }, bufferViews: B.views, accessors: B.accessors }, B.blob());
}

// ---- small pictures of a figure for the maker's cards: the same shapes, drawn flat, turned a little -------------------------------
const TY_PICS = new Map();
/** A picture (data address) of a figure: skin = its painted canvas, view: "head" or "all". Kept by its key. */
function tyPicture(key, spec, skin, view) {
  const id = view + key; if (TY_PICS.has(id)) return TY_PICS.get(id);
  const { M } = tyFigure(spec), px = skin.getContext("2d").getImageData(0, 0, skin.width, skin.width).data, tris = [], low = [], turn = -0.42, c = Math.cos(turn), s = Math.sin(turn), W = skin.width;
  const [w, h, k, cy] = view === "head" ? [120, 120, 6.6, 30] : [110, 170, 4.4, 17.5], cv = document.createElement("canvas"); cv.width = w * 2; cv.height = h * 2;
  const g = cv.getContext("2d"), spot = ([x, y, z]) => [w + (x * c + z * s) * k * 2, h - (y - cy) * k * 2, -x * s + z * c];
  const tri = (p, col, n, first) => { const q = p.map(spot), light = 0.72 + 0.28 * Math.max(0, n[0] * -0.35 + n[1] * 0.6 + n[2] * 0.7), back = (q[1][0] - q[0][0]) * (q[2][1] - q[0][1]) - (q[1][1] - q[0][1]) * (q[2][0] - q[0][0]) > 0; if (!back) (first ? low : tris).push([q, col.map((v) => Math.round(v * light)), (q[0][2] + q[1][2] + q[2][2]) / 3]); };
  for (let i = 0; i < M.idx.length; i += 3) {
    const v = M.idx.slice(i, i + 3), u = Math.min(W - 1, Math.floor((M.uv[v[0] * 2] + M.uv[v[1] * 2] + M.uv[v[2] * 2]) / 3 * W)), t = Math.min(W - 1, Math.floor((M.uv[v[0] * 2 + 1] + M.uv[v[1] * 2 + 1] + M.uv[v[2] * 2 + 1]) / 3 * W)), o = (t * W + u) * 4;
    tri(v.map((j) => M.pos.slice(j * 3, j * 3 + 3)), [px[o], px[o + 1], px[o + 2]], M.nor.slice(v[0] * 3, v[0] * 3 + 3), i < M.headAt || (M.pos[v[0] * 3 + 2] < -2 && M.pos[v[0] * 3 + 1] < 25));
  }
  for (const l of [low, tris]) l.sort((a, b) => a[2] - b[2]);
  const paint = (q, col) => { g.fillStyle = g.strokeStyle = bkCss(col); g.lineWidth = 1; g.beginPath(); q.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.closePath(); g.fill(); g.stroke(); };
  const face = () => { for (const f of tyFace(spec.toy?.face || "smile")) { g.fillStyle = TY_INKS[f.ink]; g.beginPath(); [...f.top, ...[...f.bot].reverse()].forEach((p, i) => { const [x, y] = spot(tyOnFace(p, f.z)); if (i) g.lineTo(x, y); else g.moveTo(x, y); }); g.fill(); } };
  for (const [q, col] of low) paint(q, col);
  if (view !== "head") {   // the clothes' own drawing, on the front of the body, the arms and the legs
    const half = spec.slim ? 5 : 6, arm = spec.slim ? 2.35 : 2.85, ax = half + arm + 0.06, U = W / 64;
    for (const [part, x0, x1, y0, y1] of [["legR", -half + 0.3, -0.35, 0.3, 12], ["legL", 0.35, half - 0.3, 0.3, 12], ["armR", -ax - arm + 0.5, -ax + arm - 0.5, 12.5, 23.6], ["body", -half + 0.35, half - 0.35, 12.3, 23.8], ["armL", ax - arm + 0.5, ax + arm - 0.5, 12.5, 23.6]]) {
      const [rx, ry, rw, rh] = tyRects(part).front, a = spot([x0, y1, 2.95]), b = spot([x1, y1, 2.95]), d = spot([x0, y0, 2.95]);
      g.save(); g.setTransform((b[0] - a[0]) / (rw * U), 0, 0, (d[1] - a[1]) / (rh * U), a[0], a[1]); g.drawImage(skin, rx * U, ry * U, rw * U, rh * U, 0, 0, rw * U, rh * U); g.restore();
    }
  }
  let drawn = false; for (const [q, col, z] of tris) { if (!drawn && z > 4.45) { face(); drawn = true; } paint(q, col); } if (!drawn) face();
  const out = cv.toDataURL("image/png"); if (TY_PICS.size > 120) TY_PICS.clear(); TY_PICS.set(id, out); return out;
}
