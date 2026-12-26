// Blocky characters: the body (2026-12-25). Builds a blocky person as a .glb of our own, in the page: a head, a body, two arms and
// two legs (each arm and leg in two halves, so it bends at the elbow and knee), wrapped in a skin picture (blocky-skin.js), on a
// skeleton named the way the 3D player expects (hips, spine01, neck01, head, upperarm01.L/R, lowerarm01.L/R, upperleg01.L/R,
// lowerleg01.L/R). So the player moves it with the same movements as any 3D character, and its lip sync and blinking work: a face
// painted on a skin can't move, so a small mouth patch and two eyelid patches sit just in front of it, shut until a face shape
// (mouthOpen, blink) opens them; smile, angry, surprised and worried move brows and the corners of the mouth (2026-12-26). No third-party code; glTF 2.0 is an open format. Metres, Y up, standing on y = 0, facing +z.
// What it was made from is kept in the file (extras.blocky), so ✎ Edit can open it again. Names start with bk.

const BK_PX = 1.8 / 32;   // one skin pixel in metres: 32 pixels tall is 1.8 m
class BkBuf {
  constructor() { this.parts = []; this.size = 0; this.views = []; this.accessors = []; }
  view(bytes, target) {
    const pad = (4 - (this.size % 4)) % 4; if (pad) { this.parts.push(new Uint8Array(pad)); this.size += pad; }
    this.views.push({ buffer: 0, byteOffset: this.size, byteLength: bytes.byteLength, ...(target ? { target } : {}) });
    this.parts.push(bytes); this.size += bytes.byteLength; return this.views.length - 1;
  }
  accessor(arr, type, comp, n, target, bounds) {
    const view = this.view(new Uint8Array(arr.buffer, arr.byteOffset, arr.byteLength), target);
    const a = { bufferView: view, componentType: comp, count: arr.length / n, type };
    if (bounds) { const lo = Array(n).fill(Infinity), hi = Array(n).fill(-Infinity); for (let i = 0; i < arr.length; i++) { lo[i % n] = Math.min(lo[i % n], arr[i]); hi[i % n] = Math.max(hi[i % n], arr[i]); } a.min = lo; a.max = hi; }
    this.accessors.push(a); return this.accessors.length - 1;
  }
  blob() { const out = new Uint8Array(this.size + ((4 - (this.size % 4)) % 4)); let at = 0; for (const p of this.parts) { out.set(p, at); at += p.byteLength; } return out; }
}

/** The .glb (an ArrayBuffer) of a blocky person: skin = a square canvas (blocky-skin.js), png = its picture as bytes, spec = what to keep. */
function bkBuild({ skin, png, spec }) {
  const M = bkModel(spec), W = skin.width, k = W / 64, BONES = M.bones;
  const pos = [], nor = [], uv = [], jnt = [], idx = [];
  const bone = (n) => BONES.findIndex((b) => b[0] === n);
  const quad = (c, r, u, nrm, rect, bn) => {   // a face: centre, half right, half up (pixels), picture rect; 4 corners, 2 triangles
    const b = pos.length / 3, corner = (sr, su) => [c[0] + r[0] * sr + u[0] * su, c[1] + r[1] * sr + u[1] * su, c[2] + r[2] * sr + u[2] * su];
    const uvs = [[rect[0], rect[1] + rect[3]], [rect[0] + rect[2], rect[1] + rect[3]], [rect[0] + rect[2], rect[1]], [rect[0], rect[1]]];
    [[-1, -1], [1, -1], [1, 1], [-1, 1]].forEach(([sr, su], i) => {
      const p = corner(sr, su); pos.push(p[0] * BK_PX, p[1] * BK_PX, p[2] * BK_PX); nor.push(...nrm); uv.push(uvs[i][0] / W, uvs[i][1] / W);
      jnt.push(bn, 0, 0, 0);
    });
    idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
  };
  for (const bx of M.boxes) {
    const [x0, x1, y0, y1, z0, z1] = bx.ext, inf = bx.infl || 0, rr = bx.rects, b = bone(bx.bone);
    const ax0 = x0 - inf, ax1 = x1 + inf, ay0 = y0 - inf, ay1 = y1 + inf, az0 = z0 - inf, az1 = z1 + inf;
    const cx = (ax0 + ax1) / 2, cy = (ay0 + ay1) / 2, cz = (az0 + az1) / 2, hx = (ax1 - ax0) / 2, hy = (ay1 - ay0) / 2, hz = (az1 - az0) / 2;
    const crop = (r) => [r[0] * k, (r[1] + r[3] * bx.crop[0]) * k, r[2] * k, r[3] * (bx.crop[1] - bx.crop[0]) * k];   // the part of a side picture this half shows
    const full = (r) => [r[0] * k, r[1] * k, r[2] * k, r[3] * k];
    quad([cx, cy, az1], [hx, 0, 0], [0, hy, 0], [0, 0, 1], crop(rr.front), b);
    quad([cx, cy, az0], [-hx, 0, 0], [0, hy, 0], [0, 0, -1], crop(rr.back), b);
    quad([ax0, cy, cz], [0, 0, hz], [0, hy, 0], [-1, 0, 0], crop(rr.right), b);
    quad([ax1, cy, cz], [0, 0, -hz], [0, hy, 0], [1, 0, 0], crop(rr.left), b);
    if (bx.top) quad([cx, ay1, cz], [hx, 0, 0], [0, 0, -hz], [0, 1, 0], full(rr.top), b);
    if (bx.bottom) quad([cx, ay0, cz], [hx, 0, 0], [0, 0, hz], [0, -1, 0], full(rr.bottom), b);
  }
  const nSkin = pos.length / 3, skinIdx = idx.splice(0);
  // the face patches (own primitives, own colours): a mouth that opens, and a lid for each eye
  const F = M.face, headB = bone(F.bone), prims = [];
  const patch = (x0, x1, yTop, yH, grow, z) => {   // a flat piece in front of the face, shut (collapsed to its top edge); its face shape lets the bottom (and sides) out
    const p = [], n = [], j = [], d = [];
    [[x0, -grow, -yH], [x1, grow, -yH], [x1, grow, 0], [x0, -grow, 0]].forEach(([x, dx, dy]) => { p.push(x * BK_PX, yTop * BK_PX, z * BK_PX); n.push(0, 0, 1); j.push(headB, 0, 0, 0); d.push(dx * BK_PX, dy * BK_PX, 0); });
    return { p, n, j, d };
  };
  const mouth = patch(F.mouth[0], F.mouth[1], F.mouthTop, 1.6, 0.5, F.mouthZ), lidR = patch(F.eyes[0][0], F.eyes[0][1], F.eyeTop, 1.05, 0, F.z), lidL = patch(F.eyes[1][0], F.eyes[1][1], F.eyeTop, 1.05, 0, F.z);
  // feelings (2026-12-26): brows that tilt or rise, corners of the mouth that go up or down. Each piece is shut to a point until its face shape gives it its four corners (x, y)
  const FEEL = ["smile", "angry", "surprised", "worried"], [mx0, mx1] = F.mouth, mt = F.mouthTop, et = F.eyeTop, rect = (x0, y0, x1, y1) => [[x0, y0], [x1, y0], [x1, y1], [x0, y1]];
  const piece = (z, shapes) => { const all = Object.values(shapes).flat(), cx = all.reduce((n, p) => n + p[0], 0) / all.length, cy = all.reduce((n, p) => n + p[1], 0) / all.length;
    return { p: [0, 1, 2, 3].flatMap(() => [cx * BK_PX, cy * BK_PX, z * BK_PX]), n: [0, 1, 2, 3].flatMap(() => [0, 0, 1]), j: [0, 1, 2, 3].flatMap(() => [headB, 0, 0, 0]), d: FEEL.map((f) => shapes[f] ? shapes[f].flatMap(([x, y]) => [(x - cx) * BK_PX, (y - cy) * BK_PX, 0]) : new Array(12).fill(0)) }; };
  const m0 = mt + (spec?.type === "animal" ? 0.8 : 0);   // (an animal's painted mouth is a mark above the opening: the corners go beside it)
  const corner = (x0, x1) => piece(F.mouthZ, { smile: rect(x0, m0 - 0.6, x1, m0 + 0.3), angry: rect(x0, m0 - 1.35, x1, m0 - 0.55), worried: rect(x0, m0 - 1.6, x1, m0 - 0.7) }), corners = [corner(mx0 - 0.9, mx0), corner(mx1, mx1 + 0.9)];
  const brow = ([x0, x1], inner) => { const slope = (a, b) => { const [l, r] = inner === x1 ? [b, a] : [a, b]; return [[x0 - 0.2, et + l], [x1 + 0.2, et + r], [x1 + 0.2, et + r + 0.85], [x0 - 0.2, et + l + 0.85]]; };   // a: the inner end's height, b: the outer's
    return piece(F.z + 0.03, { angry: slope(-0.35, 0.6), worried: slope(0.8, -0.05), surprised: slope(1.15, 1.15) }); }, brows = [brow(F.eyes[0], F.eyes[0][1]), brow(F.eyes[1], F.eyes[1][0])];
  const cover = F.eyes.map(([x0, x1]) => { const r = rect(x0, et, x1, et + 1); return piece(F.z, { angry: r, worried: r, surprised: r }); });   // skin over the painted brows, while the other ones show
  const rowColour = (row, dxs) => { const g = skin.getContext("2d"), sum = [0, 0, 0]; dxs.forEach((dx) => { const d = g.getImageData((F.sample[0] + dx) * k, row * k, 1, 1).data; sum.forEach((_, i) => { sum[i] += d[i] / dxs.length / 255; }); }); return sum; };
  const sample = () => {   // the lids' colour: the mean of the four skin pixels under the eyes (one pixel alone could be a speckle)
    const g = skin.getContext("2d"), sum = [0, 0, 0]; let n = 0;
    for (const dx of [0, 1, 4, 5]) { const d = g.getImageData((F.sample[0] + dx) * k, F.sample[1] * k, k, k).data; for (let i = 0; i < d.length; i += 4) { if (d[i + 3] < 8) continue; sum[0] += d[i]; sum[1] += d[i + 1]; sum[2] += d[i + 2]; n++; } }
    return n ? sum.map((v) => v / n / 255) : [0.8, 0.6, 0.5];
  };
  const lin = (c) => c.map((v) => Math.pow(v, 2.2));
  const B = new BkBuf(), f32 = (a) => new Float32Array(a), tgt = (a) => ({ POSITION: B.accessor(f32(a), "VEC3", 5126, 3, 34962, true) });
  const zeros = (n) => new Array(n * 3).fill(0);
  const prim = (P0, N0, UV0, J0, I0, dm, db, mat, feel) => ({ attributes: { POSITION: B.accessor(f32(P0), "VEC3", 5126, 3, 34962, true), NORMAL: B.accessor(f32(N0), "VEC3", 5126, 3, 34962),
    ...(UV0 ? { TEXCOORD_0: B.accessor(f32(UV0), "VEC2", 5126, 2, 34962) } : {}), JOINTS_0: B.accessor(new Uint16Array(J0), "VEC4", 5123, 4, 34962), WEIGHTS_0: B.accessor(f32(J0.map((_, i) => (i % 4 === 0 ? 1 : 0))), "VEC4", 5126, 4, 34962) },
    indices: B.accessor(new Uint16Array(I0), "SCALAR", 5123, 1, 34963), targets: [tgt(dm), tgt(db), ...FEEL.map((_, i) => tgt(feel ? feel[i] : zeros(P0.length / 3)))], material: mat });
  prims.push(prim(pos, nor, uv, jnt, skinIdx, zeros(nSkin), zeros(nSkin), 0));
  const quads = (n) => Array.from({ length: n }, (_, i) => [0, 1, 2, 0, 2, 3].map((v) => v + i * 4)).flat(), join = (ps, key) => ps.flatMap((p) => p[key]), feelOf = (ps) => FEEL.map((_, i) => ps.flatMap((p) => p.d[i]));
  const ajar = { d: FEEL.map((f) => mouth.d.map((v) => (f === "surprised" ? v * 0.4 : 0))) };
  prims.push(prim(mouth.p, mouth.n, null, mouth.j, quads(1), mouth.d, zeros(4), 1, feelOf([ajar])));
  prims.push(prim(join(corners, "p"), join(corners, "n"), null, join(corners, "j"), quads(2), zeros(8), zeros(8), 4, feelOf(corners)));
  const lids = { p: [...lidL.p, ...lidR.p], n: [...lidL.n, ...lidR.n], j: [...lidL.j, ...lidR.j], dm: zeros(8), db: [...lidL.d, ...lidR.d] };
  prims.push(prim(lids.p, lids.n, null, lids.j, [0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7], lids.dm, lids.db, 2));
  const skinTone = sample(), browTone = rowColour(F.sample[1] - 2, [0, 1, 4, 5]), between = rowColour(F.sample[1] - 2, [2, 3]), far = (a, b) => Math.max(...a.map((v, i) => Math.abs(v - b[i])));
  const painted = far(browTone, between) > 0.12 && far(between, skinTone) < 0.2;   // (a fringe or a hood is not a pair of brows)
  if (painted) prims.push(prim(join(cover, "p"), join(cover, "n"), null, join(cover, "j"), quads(2), zeros(8), zeros(8), 2, feelOf(cover)));
  prims.push(prim(join(brows, "p"), join(brows, "n"), null, join(brows, "j"), quads(2), zeros(8), zeros(8), 3, feelOf(brows)));
  const lipTone = spec?.type !== "person" ? [0.2, 0.09, 0.09] : rowColour(F.sample[1] + (F.eyeTop - F.mouthTop) - 1, [2, 3]);   // the corners are the painted mouth's own colour
  const ibm = new Float32Array(BONES.length * 16);
  BONES.forEach(([, , w], i) => { ibm.set([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -w[0] * BK_PX, -w[1] * BK_PX, -w[2] * BK_PX, 1], i * 16); });
  const ibmAcc = B.accessor(ibm, "MAT4", 5126, 16);
  const pngView = B.view(new Uint8Array(png));
  const nodes = BONES.map(([name, par, w]) => { const pw = par ? BONES.find((b) => b[0] === par)[2] : [0, 0, 0]; return { name, translation: [(w[0] - pw[0]) * BK_PX, (w[1] - pw[1]) * BK_PX, (w[2] - pw[2]) * BK_PX] }; });
  BONES.forEach(([, par], i) => { if (par) (nodes[bone(par)].children ||= []).push(i); });
  nodes.push({ name: "Body", mesh: 0, skin: 0 });
  const json = {
    asset: { version: "2.0", generator: "Pixel Studios blocky characters" }, scene: 0, scenes: [{ nodes: [0, nodes.length - 1] }], nodes,
    meshes: [{ name: "Body", primitives: prims, weights: [0, 0, 0, 0, 0, 0], extras: { targetNames: ["mouthOpen", "blink", ...FEEL] } }],
    skins: [{ joints: BONES.map((_, i) => i), inverseBindMatrices: ibmAcc, skeleton: 0 }],
    materials: [{ name: "skin", pbrMetallicRoughness: { baseColorTexture: { index: 0 }, metallicFactor: 0, roughnessFactor: 0.95 }, alphaMode: "MASK", alphaCutoff: 0.5, doubleSided: true },   // (two-sided: a bent limb opens at the joint, and the inside is seen)
      { name: "mouth", pbrMetallicRoughness: { baseColorFactor: [...lin([0.29, 0.12, 0.12]), 1], metallicFactor: 0, roughnessFactor: 0.95 } },
      { name: "lids", pbrMetallicRoughness: { baseColorFactor: [...lin(skinTone), 1], metallicFactor: 0, roughnessFactor: 0.95 } },
      { name: "brows", pbrMetallicRoughness: { baseColorFactor: [...lin(painted ? browTone : skinTone.map((v) => v * 0.3)), 1], metallicFactor: 0, roughnessFactor: 0.95 } },
      { name: "lips", pbrMetallicRoughness: { baseColorFactor: [...lin(lipTone), 1], metallicFactor: 0, roughnessFactor: 0.95 } }],
    textures: [{ sampler: 0, source: 0 }], samplers: [{ magFilter: 9728, minFilter: 9986, wrapS: 33071, wrapT: 33071 }], images: [{ bufferView: pngView, mimeType: "image/png" }],
    extras: { blocky: spec },
  };
  return p3GlbFile({ ...json, bufferViews: B.views, accessors: B.accessors }, B.blob());   // (3d player/page/glb-file.js)
}

/** What a blocky .glb was made from: {spec, png} (png: the skin's bytes), or null when the file isn't one of ours. */
function bkRead(buffer) {
  try {
    const dv = new DataView(buffer), n = dv.getUint32(12, true), json = JSON.parse(new TextDecoder().decode(new Uint8Array(buffer, 20, n)));
    const spec = json.extras?.blocky; if (!spec) return null;
    const bin = 28 + n, v = json.bufferViews[json.images[0].bufferView];
    return { spec, png: new Uint8Array(buffer.slice(bin + v.byteOffset, bin + v.byteOffset + v.byteLength)) };
  } catch { return null; }
}
