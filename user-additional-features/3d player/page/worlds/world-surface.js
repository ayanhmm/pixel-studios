// 3D surfaces (2026-12-27, owner: "one Surface section: Made of, Worn, Dirty, Soft glow"). What a thing, a word or a smooth world is made of, how worn and dirty it
// is, and how much light seems to come through it (soft glow, 2026-12-28: skin, wax, bright edges; a cheap imitation, no light is traced). Three materials are the studio's own, drawn here from numbers alone (paper with its fibres and folds, card with its corrugated edges, fuzzy felt):
// they keep the thing's own colours and work offline. The others are a colour, a metalness and a shine: the prop maker's 18 (the same ids), measured ones
// (surface-materials.js), and materials you saved from an online library (Catalog → Images, tagged "surface material", with their maps). Everything starts
// at none: then nothing is changed. Every picture follows from the surface and a seed: no Math.random, no clock. Names start with wd.

/** The studio's own materials: a pattern drawn here, a shine, and how much they keep the thing's own colours (all of it). */
const WD_HANDMADE = {
  paper: { name: "Paper", rough: 0.88, pattern: "paper", bump: 0.55, scale: 1.4 },
  card: { name: "Card", rough: 0.8, pattern: "card", bump: 1, scale: 1.1 },
  felt: { name: "Felt", rough: 1, pattern: "felt", bump: 0.7, scale: 2.2, fuzz: 1 },
};
/** The prop maker's materials, the same ids and values (prop maker/page/prop-engine.js, P3P_MATERIALS: a test keeps the two the same). */
const WD_PRESETS = {
  steel: ["Steel", "#b7bdc8", 0.9, 0.28], silver: ["Silver", "#d6d9de", 0.95, 0.2], gold: ["Gold", "#e0b040", 0.95, 0.3], bronze: ["Bronze", "#b0773a", 0.85, 0.38], iron: ["Iron", "#5d6068", 0.8, 0.5],
  copper: ["Copper", "#c06a45", 0.9, 0.35], wood: ["Wood", "#8a5a2b", 0, 0.75], "dark wood": ["Dark wood", "#4a2e1a", 0, 0.7], "pale wood": ["Pale wood", "#c9a56b", 0, 0.75], stone: ["Stone", "#9a9a92", 0, 0.9], marble: ["Marble", "#e4e2dc", 0, 0.35],
  leather: ["Leather", "#5a3a22", 0, 0.8], "red cloth": ["Red cloth", "#a5252b", 0, 0.9], "blue cloth": ["Blue cloth", "#27478f", 0, 0.9], "green cloth": ["Green cloth", "#2f6b3b", 0, 0.9], "white cloth": ["White cloth", "#e8e4da", 0, 0.9], black: ["Black", "#1d1d20", 0.2, 0.6],
  glass: ["Glass", "#f4d98a", 0, 0.15],
};
const WD_SURFACE_MAX = { worn: 1, dirty: 1, glow: 1 };

/** The page's list of pictures (where the page has one; none in a rendered video), for your saved materials. */
const wdImages = () => (typeof S !== "undefined" && Array.isArray(S?.images) ? S.images : []);
/** Your saved materials (Catalog → Images): those with the tag "surface material" and their maps. images: the page's S.images (none: an empty list). */
const wdSavedSurfaces = (images) => (images || []).filter((x) => (x.tags || []).includes("surface material") && x.material && x.file);
/** Every material there is to pick, in groups: [[group name, [[id, name], …]], …]. */
function wdMadeGroups(images) {
  const measured = typeof WD_MEASURED !== "undefined" ? WD_MEASURED.materials : [];
  const groups = [["The studio's own", Object.entries(WD_HANDMADE).map(([id, d]) => [id, d.name])], ["Simple", Object.entries(WD_PRESETS).map(([id, d]) => [id, d[0]])],
    ["Measured", measured.map((m) => [m.id, m.name])], ["Yours", wdSavedSurfaces(images).map((x) => ["saved:" + x.id, x.name])]];
  return groups.filter(([, list]) => list.length);
}
/** What a material id means: {id, name, color?, metal, rough, pattern?, bump, scale, fuzz, clear?, maps?: {color, height, rough, ao, metal}} or null (none, or not found). */
function wdMadeOf(id, images) {
  if (!id || id === "none") return null;
  const hand = WD_HANDMADE[id]; if (hand) return { id, metal: 0, fuzz: 0, ...hand };
  const pre = WD_PRESETS[id]; if (pre) return { id, name: pre[0], color: pre[1], metal: pre[2], rough: pre[3], bump: 0, scale: 1, fuzz: 0, ...(id === "glass" ? { clear: 0.6 } : {}) };
  const m = typeof WD_MEASURED !== "undefined" && WD_MEASURED.materials.find((x) => x.id === id);
  if (m) return { id, name: m.name, color: m.color, metal: m.metal, rough: m.rough, bump: 0, scale: 1, fuzz: 0, ...(m.clear ? { clear: m.clear } : {}) };
  const x = String(id).startsWith("saved:") && wdSavedSurfaces(images).find((y) => y.id === id.slice(6));
  if (x) { const mat = x.material; return { id, name: x.name, color: "#ffffff", metal: Number(mat.metal) || 0, rough: Number(mat.rough ?? 0.7), bump: 0.8, scale: 1 / Math.max(0.1, Number(mat.size) || 1), fuzz: 0,
    maps: { color: x.file, ...Object.fromEntries(["height", "rough", "ao", "metal"].filter((k) => mat.maps?.[k]).map((k) => [k, mat.maps[k]])) } }; }
  return null;
}
/** A surface as it is saved: {made, worn, dirty, glow} with only what is set, or null for none (a recipe without one is exactly as before). */
function wdSurfaceOf(s) {
  if (!s || typeof s !== "object") return null;
  const made = typeof s.made === "string" && /^[a-z0-9: -]{1,60}$/i.test(s.made) && s.made !== "none" ? s.made : "";
  const num = (v, max) => Math.round(Math.max(0, Math.min(max, Number(v) || 0)) * 100) / 100, worn = num(s.worn, 1), dirty = num(s.dirty, 1), glow = num(s.glow, 1);
  if (!made && !worn && !dirty && !glow) return null;
  return { ...(made ? { made } : {}), ...(worn ? { worn } : {}), ...(dirty ? { dirty } : {}), ...(glow ? { glow } : {}) };
}
/** The Surface section as sliders (setting-rows.js): Made of, Worn, Dirty, Soft glow, in the group "Surface". images: your saved materials, for the list. */
function wdSurfaceParams(images) {
  const groups = wdMadeGroups(images), options = ["none", ...groups.flatMap(([, l]) => l.map(([id]) => id))];
  return [
    { key: "made", label: "Made of", group: "Surface", options, def: "none", names: Object.fromEntries([["none", "As it is"], ...groups.flatMap(([, l]) => l)]), sets: groups.map(([g, l]) => [g, l.map(([id]) => id)]) },
    { key: "worn", label: "Worn", group: "Surface", type: "number", min: 0, max: 1, step: 0.05, def: 0 },
    { key: "dirty", label: "Dirty", group: "Surface", type: "number", min: 0, max: 1, step: 0.05, def: 0 },
    { key: "glow", label: "Soft glow", group: "Surface", type: "number", min: 0, max: 1, step: 0.05, def: 0, tip: "Light seems to come through it, warm and brightest at the edges: skin, wax, a lit lantern's paper" },
  ];
}

// ---- the studio's own patterns: a small square that repeats, drawn from numbers (R: height, G: a second height, B: colour, A: fuzz)
function wdTileNoise(x, y, p, s) {   // value noise that repeats every p
  const x0 = Math.floor(x), y0 = Math.floor(y), fx = wdSmooth(x - x0), fy = wdSmooth(y - y0), m = (v) => ((v % p) + p) % p, h = (a, b) => wdHash(m(a), m(b), s);
  return (h(x0, y0) * (1 - fx) + h(x0 + 1, y0) * fx) * (1 - fy) + (h(x0, y0 + 1) * (1 - fx) + h(x0 + 1, y0 + 1) * fx) * fy;
}
/** A pattern as RGBA bytes, n × n: the same every time. */
function wdPatternBytes(kind, n = 128) {
  const out = new Uint8ClampedArray(n * n * 4), R = new Float32Array(n * n), G = new Float32Array(n * n), B = new Float32Array(n * n), A = new Float32Array(n * n);
  const fbm = (x, y, s, oct, base) => { let v = 0, w = 0.5, f = base; for (let o = 0; o < oct; o++) { v += wdTileNoise(x * f / n, y * f / n, f, s + o) * w; w *= 0.5; f *= 2; } return v; };
  const at = (x, y) => ((y % n) + n) % n * n + ((x % n) + n) % n;
  if (kind === "paper") {
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { const k = at(x, y); R[k] = fbm(x, y, 3, 4, 4) * 0.5 + 0.25; B[k] = fbm(x, y, 9, 3, 2); }
    // fibres: short thin strands, lighter and a touch higher
    for (let i = 0; i < n * 3; i++) {
      const x0 = wdHash(i, 1, 71) * n, y0 = wdHash(i, 2, 71) * n, a = wdHash(i, 3, 71) * 6.283, len = 3 + wdHash(i, 4, 71) * 9, lift = 0.12 + wdHash(i, 5, 71) * 0.18;
      for (let t = 0; t < len; t += 0.5) { const k = at(Math.round(x0 + Math.cos(a) * t), Math.round(y0 + Math.sin(a) * t)); R[k] = Math.min(1, R[k] + lift); B[k] = Math.min(1, B[k] + lift * 0.6); }
    }
    // folds: two creases across the square (a dip with a soft shoulder), made where the square repeats so they run on
    for (const [ax, ay, off] of [[1, 0.37, 0.3], [-0.42, 1, 0.71]]) {
      const len = Math.hypot(ax, ay), nx = -ay / len, ny = ax / len;
      for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { let d = ((x * nx + y * ny) / n - off) % 1; d = Math.min(Math.abs(d), Math.abs(Math.abs(d) - 1)) * n; G[at(x, y)] = Math.max(G[at(x, y)], Math.exp(-d * d / 3)); }
    }
  } else if (kind === "card") {
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) {
      const k = at(x, y); R[k] = fbm(x, y, 21, 3, 8) * 0.35 + 0.4; B[k] = fbm(x, y, 27, 3, 4) * 0.8 + (wdHash(x, y, 29) > 0.985 ? 0.25 : 0);   // flecks
      G[k] = 0.5 + 0.5 * Math.cos((y / n) * 6.2832 * 12);   // the waves inside a corrugated card, seen at its cut edges
    }
  } else if (kind === "felt") {
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { const k = at(x, y); R[k] = fbm(x, y, 41, 5, 8) * 0.7 + wdHash(x, y, 43) * 0.3; B[k] = fbm(x, y, 47, 3, 4); A[k] = 1; }
    for (let i = 0; i < n * 5; i++) {   // loose hairs
      const x0 = wdHash(i, 1, 49) * n, y0 = wdHash(i, 2, 49) * n, a = wdHash(i, 3, 49) * 6.283, len = 2 + wdHash(i, 4, 49) * 5;
      for (let t = 0; t < len; t += 0.5) { const k = at(Math.round(x0 + Math.cos(a) * t), Math.round(y0 + Math.sin(a) * t)); R[k] = Math.min(1, R[k] + 0.2); }
    }
  } else for (let k = 0; k < n * n; k++) { R[k] = 0.5; B[k] = 0.5; }
  for (let k = 0; k < n * n; k++) { out[k * 4] = R[k] * 255; out[k * 4 + 1] = G[k] * 255; out[k * 4 + 2] = B[k] * 255; out[k * 4 + 3] = A[k] * 255; }
  return out;
}
const WD_PATTERNS = new Map();
function wdPattern(THREE, kind) {
  const key = kind || "plain"; if (WD_PATTERNS.has(key)) return WD_PATTERNS.get(key);
  const n = 128, tex = new THREE.DataTexture(wdPatternBytes(key, n), n, n, THREE.RGBAFormat);
  tex.wrapS = tex.wrapT = THREE.RepeatWrapping; tex.magFilter = THREE.LinearFilter; tex.minFilter = THREE.LinearMipmapLinearFilter; tex.generateMipmaps = true; tex.needsUpdate = true;
  WD_PATTERNS.set(key, tex); return tex;
}

/** A sky for shiny things to show (metal and glass): the time's colours above, a pale band, the ground below and a bright sun, made once for a renderer. */
const WD_SKY_MAPS = new WeakMap();
function wdSkyMap(THREE, renderer, look = {}) {
  if (!renderer?.isWebGLRenderer) return null;
  const key = [look.top, look.bottom, look.ground].join("|"), had = WD_SKY_MAPS.get(renderer) || {}; if (had[key]) return had[key];
  const cv = document.createElement("canvas"); cv.width = 256; cv.height = 128; const g = cv.getContext("2d"), grad = g.createLinearGradient(0, 0, 0, 128);
  grad.addColorStop(0, look.top || "#5f8fd6"); grad.addColorStop(0.48, look.bottom || "#dfe9f2"); grad.addColorStop(0.52, look.ground || "#6c6456"); grad.addColorStop(1, "#2c2925");
  g.fillStyle = grad; g.fillRect(0, 0, 256, 128); g.fillStyle = "#fffbea"; g.beginPath(); g.arc(70, 26, 6, 0, 7); g.fill();
  for (let i = 0; i < 18; i++) { g.fillStyle = `rgba(255,255,255,${0.12 + wdHash(i, 1, 81) * 0.2})`; g.fillRect(wdHash(i, 2, 81) * 256, 30 + wdHash(i, 3, 81) * 26, 10 + wdHash(i, 4, 81) * 40, 3); }
  const tex = new THREE.CanvasTexture(cv); tex.mapping = THREE.EquirectangularReflectionMapping; tex.colorSpace = THREE.SRGBColorSpace;
  const pm = new THREE.PMREMGenerator(renderer), env = pm.fromEquirectangular(tex).texture; pm.dispose(); tex.dispose();
  had[key] = env; WD_SKY_MAPS.set(renderer, had); return env;
}

/** The same shader code for every material: a pattern seen from three sides (things have no flat map of their own), worn patches, dirt that settles low
 *  and on what faces up, small bumps from the pattern's height and a soft shine at felt's edges. */
const WD_SURFACE_HEAD_V = "varying vec3 wdSP, wdSN; uniform float wdWorld, wdObjScale; uniform vec3 wdShift;";
const WD_SURFACE_V = "wdSP = (wdWorld > .5 ? (modelMatrix * vec4(transformed, 1.)).xyz : transformed * wdObjScale) + wdShift; wdSN = wdWorld > .5 ? mat3(modelMatrix) * objectNormal : objectNormal;";
const WD_SURFACE_HEAD_F = `varying vec3 wdSP, wdSN; uniform sampler2D wdPat, wdMapC, wdMapH; uniform float wdScale, wdBump, wdWorn, wdDirty, wdGlow, wdFuzz, wdEdge, wdFolds, wdMapped, wdToneMix, wdHasC, wdHasH; uniform vec3 wdTone;${WD_NOISE_GLSL}
vec4 wdTri(sampler2D t, vec3 p, vec3 w) { return texture2D(t, p.zy) * w.x + texture2D(t, p.xz) * w.y + texture2D(t, p.xy) * w.z; }`;
const WD_SURFACE_COLOR = `vec3 wdW = pow(abs(normalize(wdSN)), vec3(4.)); wdW /= (wdW.x + wdW.y + wdW.z + 1e-5);
  vec3 wdP = wdSP * wdScale; vec4 wdT = wdTri(wdPat, wdP, wdW);
  float wdSide = 1. - wdW.y, wdH = mix(wdT.r, mix(wdT.r, wdT.g, .8), wdEdge * wdSide) - wdFolds * wdT.g * .55, wdTint = wdT.b, wdRoughAdd = 0., wdAo = 1.;
  if (wdMapped > .5) { vec4 wdM = wdTri(wdMapH, wdP, wdW); wdH = wdHasH > .5 ? wdM.r : .5; wdRoughAdd = wdHasH > .5 ? wdM.g - .5 : 0.; wdAo = wdHasH > .5 ? mix(1., wdM.b, .8) : 1.;
    if (wdHasC > .5) diffuseColor.rgb = wdTri(wdMapC, wdP, wdW).rgb * wdAo; wdTint = .5; }
  diffuseColor.rgb = mix(diffuseColor.rgb, wdTone, wdToneMix);
  diffuseColor.rgb *= (.88 + .24 * wdTint) * (1. - wdFolds * wdT.g * .18);
  float wdWm = wdWorn * smoothstep(.5, .72, wdNoise3G(wdSP * 1.7, 31) * .72 + wdH * .28);
  diffuseColor.rgb = mix(diffuseColor.rgb, vec3(dot(diffuseColor.rgb, vec3(.333))) * 1.2 + .07, wdWm * .75);
  float wdUp = min(max(normalize(wdSN).y, 0.), 1.), wdDm = wdDirty * smoothstep(.42, .78, wdNoise3G(wdSP * .9, 37) * .55 + wdUp * .2 + min(max(1. - (wdSP.y - floor(wdSP.y * .05) * 20.) * .5, 0.), 1.) * .25);
  diffuseColor.rgb = mix(diffuseColor.rgb, diffuseColor.rgb * vec3(.42, .36, .29), wdDm * .85);`;
const WD_SURFACE_ROUGH = "roughnessFactor = min(max(roughnessFactor + wdRoughAdd * .5 + wdDm * .25 + wdWm * .1, .04), 1.); metalnessFactor *= 1. - wdDm * .5;";
const WD_SURFACE_NORMAL = `{ vec2 wdD = vec2(dFdx(wdH), dFdy(wdH)) * wdBump; vec3 wdX = dFdx(-vViewPosition), wdY = dFdy(-vViewPosition), wdR1 = cross(wdY, normal), wdR2 = cross(normal, wdX);
  float wdDet = dot(wdX, wdR1) * faceDirection; normal = normalize(abs(wdDet) * normal - sign(wdDet) * (wdD.x * wdR1 + wdD.y * wdR2));
  diffuseColor.rgb += wdFuzz * pow(1. - abs(dot(normal, normalize(vViewPosition))), 2.5) * .28 * (.45 + .55 * diffuseColor.rgb); }`;
/** Soft glow: a warm light from inside, most at the edges, where light would pass through least of the thing (an imitation: nothing is traced). */
const WD_SURFACE_GLOW = `{ float wdRim = pow(1. - abs(dot(normal, normalize(vViewPosition))), 2.); totalEmissiveRadiance += diffuseColor.rgb * vec3(1., .78, .62) * wdGlow * (.16 + .6 * wdRim); }`;

const WD_SURFACE_MAPS = new Map();
/** A saved material's maps as two textures: its colour, and the rest packed in one (R height, G shine, B corners, A metal). */
/** Where your saved files are served (written in parts: this file also goes inside rendered scenes, which must name no file of the studio's). */
const WD_UD = ["", "user-data", ""].join("/");
function wdSurfaceMaps(THREE, def) {
  const key = JSON.stringify(def.maps); if (WD_SURFACE_MAPS.has(key)) return WD_SURFACE_MAPS.get(key);
  const load = (p) => new Promise((ok) => { if (!p) return ok(null); const im = new Image(); im.onload = () => ok(im); im.onerror = () => ok(null); const packed = typeof WD_GLB !== "undefined" && WD_GLB.get(WD_UD + p); im.src = packed ? URL.createObjectURL(new Blob([packed])) : WD_UD + p; });   // (2026-12-28) in a render: the bytes it brought
  const made = Promise.all(["color", "height", "rough", "ao", "metal"].map((k) => load(def.maps[k]))).then(([c, h, r, a, m]) => {
    const colour = c ? new THREE.Texture(c) : null; if (colour) { colour.colorSpace = THREE.SRGBColorSpace; colour.wrapS = colour.wrapT = THREE.RepeatWrapping; colour.needsUpdate = true; }
    const n = 256, cv = document.createElement("canvas"); cv.width = cv.height = n; const g = cv.getContext("2d", { willReadFrequently: true }), grey = (im, fill) => { g.fillStyle = fill; g.fillRect(0, 0, n, n); if (im) g.drawImage(im, 0, 0, n, n); return g.getImageData(0, 0, n, n).data; };
    const H = grey(h, "#808080"), Rr = grey(r, "#808080"), Ao = grey(a, "#ffffff"), M = grey(m, "#000000"), px = new Uint8Array(n * n * 4);
    for (let i = 0; i < n * n; i++) { px[i * 4] = H[i * 4]; px[i * 4 + 1] = Rr[i * 4]; px[i * 4 + 2] = Ao[i * 4]; px[i * 4 + 3] = M[i * 4]; }
    const rest = new THREE.DataTexture(px, n, n, THREE.RGBAFormat); rest.wrapS = rest.wrapT = THREE.RepeatWrapping; rest.generateMipmaps = true; rest.minFilter = THREE.LinearMipmapLinearFilter; rest.needsUpdate = true;
    return { colour, rest, has: { color: !!c, rest: !!(h || r || a) } };
  });
  WD_SURFACE_MAPS.set(key, made); return made;
}

/** Dresses what is under root in a surface ({made, worn, dirty, glow}): each mesh gets its own copies of its materials, changed; nothing else is touched.
 *  opts: {images (your saved materials; the page's when left out), basic (unlit materials too: they get the pattern, wear and dirt, not the bumps), world (the pattern is fixed to the land, not to each thing), tone (a material's colour replaces the thing's
 *  own: the share, 0..1; a prop already has it in its file), keep (a part that has a surface already is left as it is), shift (moves where the pattern falls; 0: where it always was), renderer (for the sky that metal and glass show), look (that sky's colours), seed}. Answers a
 *  Promise once a saved material's maps are in (at once without one). Glowing (unlit) parts and see-through ones stay as they are. */
async function wdDress(THREE, root, surface, opts = {}) {
  const s = wdSurfaceOf(surface); if (!s || !root) return root;
  const def = wdMadeOf(s.made, opts.images || wdImages()) || { id: "none", metal: 0, rough: null, bump: 0, scale: 1, fuzz: 0 }, maps = def.maps ? await wdSurfaceMaps(THREE, def) : null;
  const env = (def.metal > 0.3 || def.clear) && opts.renderer ? wdSkyMap(THREE, opts.renderer, opts.look) : null, pat = wdPattern(THREE, def.pattern), plain = wdPattern(THREE, "plain");
  const tone = new THREE.Color(def.color || "#ffffff"), toneMix = def.color && !def.maps ? (opts.tone ?? 0) : 0;
  const meshes = []; root.traverse((o) => { if (o.isMesh && o.material) meshes.push(o); });
  for (const mesh of meshes) {
    const scale = (() => { const v = new THREE.Vector3(); mesh.getWorldScale(v); return (Math.abs(v.x) + Math.abs(v.y) + Math.abs(v.z)) / 3 || 1; })();
    const one = (m) => {
      if (opts.keep && m?.userData?.wdKeys?.some((k) => k.startsWith("wd-surface"))) return m;   // (2026-12-28) keep: what has a surface already keeps it
      if (!m || m.isMeshBasicMaterial && !opts.basic || m.isShaderMaterial || m.isPointsMaterial || m.isSpriteMaterial || (m.transparent && m.opacity < 0.6) || m.userData?.glow || m.emissiveIntensity > 0 && Math.max(m.emissive?.r || 0, m.emissive?.g || 0, m.emissive?.b || 0) > 0.3) return m;   // (words' letters glow a little to look solid; glowing ones say so)
      let n = wdClone(m);   // (keeps what moves it)
      if (opts.tone && n.isMeshLambertMaterial) { const was = n; n = new THREE.MeshStandardMaterial({ vertexColors: was.vertexColors, side: was.side, color: was.color, map: was.map, roughness: 0.9, metalness: 0 }); }
      if (n.isMeshStandardMaterial) {
        if (def.rough != null && (toneMix || def.pattern || def.maps)) { n.roughness = def.rough; if (toneMix || def.maps) n.metalness = def.metal; }
        if (env) { n.envMap = env; n.envMapIntensity = 1; }
        if (def.clear && toneMix) { n.transparent = true; n.opacity = 0.35 + 0.4 * (1 - def.clear); n.depthWrite = false; }
      }
      const U = { wdPat: { value: def.maps ? plain : pat }, wdMapC: { value: maps?.colour || plain }, wdMapH: { value: maps?.rest || plain }, wdScale: { value: def.scale || 1 }, wdBump: { value: (def.bump || 0) * 0.02 + (s.worn || 0) * 0.004 },
        wdWorn: { value: s.worn || 0 }, wdDirty: { value: s.dirty || 0 }, wdGlow: { value: s.glow || 0 }, wdFuzz: { value: def.fuzz || 0 }, wdEdge: { value: def.pattern === "card" ? 1 : 0 }, wdFolds: { value: def.pattern === "paper" ? 1 : 0 },
        wdMapped: { value: def.maps ? 1 : 0 }, wdHasC: { value: maps?.has.color ? 1 : 0 }, wdHasH: { value: maps?.has.rest ? 1 : 0 }, wdToneMix: { value: toneMix }, wdTone: { value: tone.clone().convertSRGBToLinear() },
        wdWorld: { value: opts.world ? 1 : 0 }, wdObjScale: { value: scale }, wdShift: { value: new THREE.Vector3(opts.shift || 0, 0, (opts.shift || 0) * 0.7) } };
      const was = n.onBeforeCompile, standard = !!n.isMeshStandardMaterial;
      n.onBeforeCompile = (sh, r) => { was?.call(n, sh, r); Object.assign(sh.uniforms, U);
        sh.vertexShader = WD_SURFACE_HEAD_V + "\n" + sh.vertexShader.replace("#include <project_vertex>", "#include <project_vertex>\n" + WD_SURFACE_V);
        let f = sh.fragmentShader.replace("#include <color_fragment>", "#include <color_fragment>\n" + WD_SURFACE_COLOR).replace("#include <normal_fragment_maps>", "#include <normal_fragment_maps>\n" + WD_SURFACE_NORMAL);
        if (s.glow) f = f.replace("#include <emissivemap_fragment>", "#include <emissivemap_fragment>\n" + WD_SURFACE_GLOW);
        if (standard) f = f.replace("#include <metalnessmap_fragment>", "#include <metalnessmap_fragment>\n" + WD_SURFACE_ROUGH);
        sh.fragmentShader = WD_SURFACE_HEAD_F + "\n" + f; };
      wdKeyOn(n, "wd-surface" + (standard ? "-s" : "-l") + (s.glow ? "-g" : "")); n.needsUpdate = true;
      return n;
    };
    mesh.material = Array.isArray(mesh.material) ? mesh.material.map(one) : one(mesh.material);
  }
  return root;
}

/** Still corner shading for a model file: each corner a little darker the more of the thing is close around it, inside corners and where parts meet.
 *  pos (x, y, z for each corner, all of the thing's parts together), nor (the same), parts ([[start, count], …] of the corners, so a part doesn't
 *  shade itself flat). Answers a shade for each corner, 0.5..1. The same every time. */
function wdCorners(pos, nor) {
  const n = pos.length / 3, out = new Float32Array(n).fill(1); if (!n) return out;
  let lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity];
  for (let i = 0; i < n; i++) for (let k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], pos[i * 3 + k]); hi[k] = Math.max(hi[k], pos[i * 3 + k]); }
  const big = Math.max(hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]) || 1, r = big * 0.07, cell = r, grid = new Map(), key = (a, b, c) => a + "," + b + "," + c;
  const step = Math.max(1, Math.floor(n / 30000));   // (a big thing looks at some of its corners only)
  for (let i = 0; i < n; i += step) { const k = key(Math.floor(pos[i * 3] / cell), Math.floor(pos[i * 3 + 1] / cell), Math.floor(pos[i * 3 + 2] / cell)); let l = grid.get(k); if (!l) grid.set(k, (l = [])); if (l.length < 48) l.push(i); }
  for (let i = 0; i < n; i++) {
    const x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2], nx = nor[i * 3], ny = nor[i * 3 + 1], nz = nor[i * 3 + 2], cx = Math.floor(x / cell), cy = Math.floor(y / cell), cz = Math.floor(z / cell);
    let shut = 0, seen = 0;
    for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) for (let c = -1; c <= 1; c++) for (const j of grid.get(key(cx + a, cy + b, cz + c)) || []) {
      const dx = pos[j * 3] - x, dy = pos[j * 3 + 1] - y, dz = pos[j * 3 + 2] - z, d = Math.hypot(dx, dy, dz); if (d < r * 0.08 || d > r) continue;
      const facing = (dx * nx + dy * ny + dz * nz) / d; seen++; if (facing > 0.15) shut += (facing - 0.15) * (1 - d / r);
    }
    out[i] = seen ? Math.max(0.5, 1 - Math.min(1, shut / Math.max(4, seen * 0.18)) * 0.55) : 1;
  }
  return out;
}
