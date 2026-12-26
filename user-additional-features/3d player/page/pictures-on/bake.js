// Pictures on a 3D model (2026-12-26): the cut pictures (cut.js) put into the model's own .glb file, so the 3D player, 3D scenes, worlds and renders show them with nothing new. They are
// added at the end of the file and listed in it (extras.pictures), so they can be taken off again exactly, and ✎ Edit opens them as they were. Names start with po.

/** A .glb's parts: {json, bin}; throws in plain words. */
function poRead(buffer) {
  const dv = new DataView(buffer), end = buffer.byteLength; if (end < 20 || dv.getUint32(0, true) !== 0x46546c67) throw new Error("Pictures can be put on .glb models only.");
  let json = null, bin = new Uint8Array(0);
  for (let at = 12; at + 8 <= end;) { const n = dv.getUint32(at, true), kind = dv.getUint32(at + 4, true), part = new Uint8Array(buffer, at + 8, n); if (kind === 0x4e4f534a) json = JSON.parse(new TextDecoder().decode(part)); else if (kind === 0x004e4942) bin = part; at += 8 + n; }
  if (!json) throw new Error("That model can't be read."); return { json, bin };
}
const PO_LISTS = ["accessors", "bufferViews", "images", "textures", "samplers", "materials", "meshes", "nodes"];
/** The pictures a model has on it (as they were set), [] for none. */
function poListOf(buffer) { try { return (poRead(buffer).json.extras?.pictures?.list || []).map(poClean); } catch { return []; } }
/** The model without its pictures: the very file they were put on. */
function poBare(buffer) {
  const { json, bin } = poRead(buffer), was = json.extras?.pictures?.before; if (!was) return buffer;
  for (const k of PO_LISTS) if (json[k]) { json[k] = json[k].slice(0, was[k] || 0); if (!json[k].length) delete json[k]; }
  for (const n of json.nodes || []) if (n.children) { n.children = n.children.filter((i) => i < was.nodes); if (!n.children.length) delete n.children; }
  delete json.extras.pictures; if (!Object.keys(json.extras).length) delete json.extras;
  return p3GlbFile(json, bin.slice(0, was.bin));
}
/** A model read by three.js: {root, parser, box}. */
async function poModel(buffer) {
  const { THREE, GLTFLoader } = await PS3D.lib(await PS3D.fetchSrcs()), gltf = await new Promise((ok, no) => new GLTFLoader().parse(buffer.slice(0), "", ok, no)), root = gltf.scene; root.updateMatrixWorld(true);
  return { THREE, root, parser: gltf.parser, box: new THREE.Box3().setFromObject(root, true) };
}
/** A picture (a file, or an address) made ready to be put on something: {src (a data address), w, h}: at most PO_PX a side; a PNG when it has see-through parts, else a JPEG. */
async function poPicture(source, px = PO_PX) {
  const img = new Image(); let url = "";
  try { if (typeof source === "string") img.src = source; else { url = URL.createObjectURL(source); img.src = url; } try { await img.decode(); } catch { throw new Error("That file isn't a picture the studio can read (use a PNG, JPG, GIF, WebP or SVG)."); }
    const cv = poCanvas(img, px), d = cv.getContext("2d").getImageData(0, 0, cv.width, cv.height).data; let clear = false; for (let i = 3; i < d.length && !clear; i += 4) clear = d[i] < 250;
    return { src: clear ? cv.toDataURL("image/png") : cv.toDataURL("image/jpeg", 0.9), w: cv.width, h: cv.height };
  } finally { if (url) URL.revokeObjectURL(url); }
}
/** The model with these pictures on it (instead of any it had). Each: {src, w, h} (poPicture) and its place (cut.js). → {glb, missed: [the numbers of the ones with nothing under them]}. */
async function poBake(buffer, list) {
  const bare = poBare(buffer), pictures = (list || []).slice(0, PO_MOST).map(poClean).filter((p) => /^data:image\/(png|jpeg);base64,/.test(p.src || "")); if (!pictures.length) return { glb: bare, missed: [] };
  const { json, bin } = poRead(bare), { THREE, root, parser, box } = await poModel(bare), meshes = poMeshes(root), memo = new Map(), missed = [], chunks = [bin]; let size = bin.length;
  const before = { bin: bin.length, ...Object.fromEntries(PO_LISTS.map((k) => [k, (json[k] || []).length])) }, put = (k, v) => (json[k] ||= []).push(v) - 1;
  const bytes = (u8, more = {}) => { const gap = (4 - size % 4) % 4; if (gap) { chunks.push(new Uint8Array(gap)); size += gap; } const at = size; chunks.push(u8); size += u8.length; return put("bufferViews", { buffer: 0, byteOffset: at, byteLength: u8.length, ...more }); };
  const numbers = (arr, type, kind, more = {}) => put("accessors", { bufferView: bytes(new Uint8Array(arr.buffer), { target: 34962 }), componentType: kind, count: arr.length / { VEC2: 2, VEC3: 3, VEC4: 4 }[type], type, ...more });
  const sampler = put("samplers", { magFilter: 9729, minFilter: 9987, wrapS: 33071, wrapT: 33071 });
  for (const [i, p] of pictures.entries()) {
    const cut = poCut(THREE, meshes, box, p, (p.w || 1) / (p.h || 1), memo, i); if (cut.miss) { missed.push(i); continue; }
    const raw = Uint8Array.from(atob(p.src.split(",")[1]), (c) => c.charCodeAt(0)), image = put("images", { bufferView: bytes(raw), mimeType: p.src.slice(5, p.src.indexOf(";")) });
    const material = put("materials", { name: "picture", pbrMetallicRoughness: { baseColorTexture: { index: put("textures", { source: image, sampler }) }, metallicFactor: 0, roughnessFactor: 0.85 }, alphaMode: "MASK", alphaCutoff: 0.5 });
    for (const part of cut.parts) {
      const mesh = part.mesh; let on = mesh; while (on && parser.associations.get(on)?.nodes === undefined) on = on.parent; const home = parser.associations.get(on)?.nodes; if (home === undefined) continue;
      put("meshes", { name: "picture", ...poPrimitive(THREE, mesh, part, numbers, material) });
      const node = put("nodes", { name: "picture", mesh: json.meshes.length - 1, ...(json.nodes[home].skin !== undefined ? { skin: json.nodes[home].skin } : {}) }); (json.nodes[home].children ||= []).push(node);
    }
  }
  json.extras = { ...(json.extras || {}), pictures: { before, list: pictures } };
  const all = new Uint8Array(size); let at = 0; for (const c of chunks) { all.set(c, at); at += c.length; }
  root.traverse((o) => { o.geometry?.dispose(); [].concat(o.material || []).forEach((m) => { m.map?.dispose(); m.dispose(); }); });
  return { glb: p3GlbFile(json, all), missed };
}
/** One cut part as glTF: its points in the mesh's own space, with the bones and face shapes of the surface under it. */
function poPrimitive(THREE, mesh, part, numbers, material) {
  const g = mesh.geometry, A = g.attributes, pts = part.points, n = pts.length, skinned = mesh.isSkinnedMesh && A.skinIndex, v = new THREE.Vector3(), q = new THREE.Vector3(), scale = mesh.getWorldScale(new THREE.Vector3()), back = mesh.matrixWorld.clone().invert(), turn = new THREE.Matrix3().getNormalMatrix(back);
  const pos = new Float32Array(n * 3), nor = new Float32Array(n * 3), uv = new Float32Array(n * 2), joints = skinned && new Uint16Array(n * 4), weights = skinned && new Float32Array(n * 4), k = 1 / Math.max(1e-6, (Math.abs(scale.x) + Math.abs(scale.y) + Math.abs(scale.z)) / 3);
  const mix = (attr, from, out) => { out.set(0, 0, 0); for (const [i, s] of from) out.addScaledVector(q.fromBufferAttribute(attr, i), s); return out; };
  pts.forEach((p, i) => {
    if (A.normal) mix(A.normal, p.from, v).normalize(); else v.copy(p.n).applyMatrix3(turn).normalize(); const N = v.clone(); nor.set([N.x, N.y, N.z], i * 3);
    if (skinned) mix(A.position, p.from, v).addScaledVector(N, part.lift * k); else v.copy(p.at).applyMatrix4(back); pos.set([v.x, v.y, v.z], i * 3); uv.set([p.u, p.v], i * 2);
    if (!skinned) return;
    const by = new Map(); for (const [j, s] of p.from) for (let c = 0; c < 4; c++) { const w = A.skinWeight.getComponent(j, c) * s; if (w > 0) { const b = A.skinIndex.getComponent(j, c); by.set(b, (by.get(b) || 0) + w); } }
    const top = [...by].sort((a, b) => b[1] - a[1]).slice(0, 4), sum = top.reduce((a, [, w]) => a + w, 0) || 1; top.forEach(([b, w], c) => { joints[i * 4 + c] = b; weights[i * 4 + c] = w / sum; });
  });
  const lo = [0, 1, 2].map((c) => Math.min(...pts.map((_, i) => pos[i * 3 + c]))), hi = [0, 1, 2].map((c) => Math.max(...pts.map((_, i) => pos[i * 3 + c])));
  const attributes = { POSITION: numbers(pos, "VEC3", 5126, { min: lo, max: hi }), NORMAL: numbers(nor, "VEC3", 5126), TEXCOORD_0: numbers(uv, "VEC2", 5126), ...(skinned ? { JOINTS_0: numbers(joints, "VEC4", 5123), WEIGHTS_0: numbers(weights, "VEC4", 5126) } : {}) };
  const names = [], targets = [], shapes = g.morphAttributes?.position || [], called = Object.fromEntries(Object.entries(mesh.morphTargetDictionary || {}).map(([a, b]) => [b, a]));   // only the face shapes that move this part
  shapes.forEach((shape, s) => { const d = new Float32Array(n * 3); let most = 0; pts.forEach((p, i) => { mix(shape, p.from, v); if (!g.morphTargetsRelative) v.sub(mix(A.position, p.from, new THREE.Vector3())); d.set([v.x, v.y, v.z], i * 3); most = Math.max(most, Math.abs(v.x), Math.abs(v.y), Math.abs(v.z)); });
    if (most < 1e-5) return; const mm = (f) => [0, 1, 2].map((c) => f(...pts.map((_, i) => d[i * 3 + c]))); targets.push({ POSITION: numbers(d, "VEC3", 5126, { min: mm(Math.min), max: mm(Math.max) }) }); names.push(called[s] || `shape-${s}`); });
  return { primitives: [{ attributes, material, ...(targets.length ? { targets } : {}) }], ...(targets.length ? { weights: targets.map(() => 0), extras: { targetNames: names } } : {}) };
}
