// Pictures on a land (2026-12-26): a world's recipe may hold pictures ([{image (a picture of Library → Images), side, x, y, z, size, turn, flip}], cut.js), pressed onto its houses, rocks and
// ground. They are part of the land: in its picture, its flights, when you walk in it, and behind a scene. wdScene (world-looks.js) puts them there. Names start with po.

const PO_LAND_MOST = 12;
/** A picture's file, read once: from what a render brought along (WD_GLB), else from the studio. → an <img>, loaded. */
async function poLandImage(url) {
  const at = `/${String(url).replace(/^\//, "")}`, bytes = WD_GLB.get(at), type = /\.svg$/i.test(at) ? "image/svg+xml" : "", blob = bytes ? new Blob([bytes], { type }) : null, img = new Image();
  img.src = blob ? URL.createObjectURL(blob) : at;
  try { await img.decode(); } finally { if (blob) URL.revokeObjectURL(img.src); }
  return img;
}
/** The box the places on a land are counted in: its ground from edge to edge, up to its highest block. */
function poLandBox(THREE, w) { let top = w.ground + 1; for (const y of w.top || []) if (y > top) top = y; return new THREE.Box3(new THREE.Vector3(0, w.ground, 0), new THREE.Vector3(w.size, top + 1, w.size)); }
const poNotLand = (o) => { const m = [].concat(o.material)[0]; return o.isSkinnedMesh || !m || (m.transparent && m.opacity < 0.95) || m.side === 1 || o.userData.poSkip; };   // (water, glass, the sky)
/** Press the pictures onto a kit's scene. → how many could not be placed (nothing is there, or the picture is gone). */
async function poLandPictures(S, list) {
  const pictures = (Array.isArray(list) ? list : []).slice(0, PO_LAND_MOST); if (!pictures.length) return [];
  const THREE = S.THREE, meshes = poMeshes(S.scene, poNotLand), box = poLandBox(THREE, S.w), memo = new Map(), tint = new THREE.Color(...(S.t.tint || [1, 1, 1])), missed = [];
  for (const [i, raw] of pictures.entries()) {
    try {
      const url = raw.words ? "" : raw.url || poImageUrl(raw.image), cv = raw.words ? poWordsDraw(raw.words, PO_PX) : url && poCanvas(await poLandImage(url), PO_PX); if (!cv) { missed.push(i); continue; }
      const cut = poCut(THREE, meshes, box, raw, cv.width / cv.height, memo, i); if (cut.miss) { missed.push(i); continue; }
      const map = new THREE.CanvasTexture(cv); map.colorSpace = THREE.SRGBColorSpace; map.flipY = false; map.anisotropy = 4;
      const points = cut.parts.flatMap((p) => p.points), g = new THREE.BufferGeometry(), arr = (pick, n) => new THREE.BufferAttribute(new Float32Array(points.flatMap(pick)), n);
      g.setAttribute("position", arr((p) => [p.at.x, p.at.y, p.at.z], 3)); g.setAttribute("normal", arr((p) => [p.n.x, p.n.y, p.n.z], 3)); g.setAttribute("uv", arr((p) => [p.u, p.v], 2));
      const look = { map, alphaTest: 0.5, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2 }, mesh = new THREE.Mesh(g, S.lit ? new THREE.MeshStandardMaterial({ ...look, roughness: 0.85 }) : new THREE.MeshBasicMaterial({ ...look, color: tint.clone() }));
      mesh.userData.poPicture = i; mesh.receiveShadow = !!S.lit; S.scene.add(mesh); S.trash?.push(g, mesh.material, map);
    } catch (e) { missed.push(i); console.warn("3D world: a picture was left out:", e); }
  }
  return missed;
}
/** A picture on a canvas, its longer side at most px. */
function poCanvas(img, px) {
  const w = img.naturalWidth || img.width || px, h = img.naturalHeight || img.height || px, k = Math.min(1, px / Math.max(w, h)), cv = document.createElement("canvas");
  cv.width = Math.max(1, Math.round(w * k)); cv.height = Math.max(1, Math.round(h * k)); const g = cv.getContext("2d"); g.imageSmoothingQuality = "high"; g.drawImage(img, 0, 0, cv.width, cv.height); return cv;
}
/** The address of a picture of the library ("" when it is gone, or in a render, where the recipe says it itself). */
const poImageUrl = (id) => (S.images || []).find((x) => x.id === id && !x.model)?.url || "";
