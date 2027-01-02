// 3D worlds: what every kind of world shares (2026-12-26; it was part of the Blocky world maker until Basic art got a Worlds tab too). A kind
// of world is a KIT: an add-on inside the 3D player registers one in WD_KITS and gets the builder (world-builder.js), the walk around
// (world-viewer.js), your own 3D things (world-models.js), camera flights and saved recipes (world-3d.js) from here. Names start with wd.
//
// WD_KITS[id] = { id, tag (the tag its pictures carry, "blocky world"), tags (its family's, "blocky 3d"), noun ("a blocky world"), icon, title, intro (a line under the
//   title), prefsKey (where this Mac's notes of its recipes are), biomes, waters, centres, scatter, sizes (what can be chosen: {id: name |
//   [name, …] | {name}}), defaults (its own starting choices), scene(spec, canvas, w, h) }.
// scene() answers S: {THREE, renderer, scene, camera, spec, t (the time's look), w (the land), at(x, z) (the ground's height), aim(cam),
//   draw(), resize(w, h), dispose(), lit?}. The land w has: size, hx, hz (where the main building stands), ground (the height in the
//   middle), top(Int16Array or Float32Array of heights, x * size + z). lit: it has lights, so a model keeps its own materials.
const WD_KITS = {};
/** The kit a recipe (or a kit's id) belongs to; a recipe from before there were two is a blocky world. */
const wdKit = (of) => WD_KITS[typeof of === "string" ? of : of?.kit || "blocky-world"] || Object.values(WD_KITS)[0];

function wdHash(x, y, s = 0) {
  let h = (Math.imul(x | 0, 374761393) + Math.imul(y | 0, 668265263) + Math.imul(s | 0, 2147483647)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}
function wdRandom(seed) { let a = seed >>> 0; return () => { a = (a + 0x6d2b79f5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
const wdSmooth = (t) => t * t * (3 - 2 * t);
function wdNoise(x, z, s) {   // smooth value noise, 0..1
  const x0 = Math.floor(x), z0 = Math.floor(z), fx = wdSmooth(x - x0), fz = wdSmooth(z - z0), h = (a, b) => wdHash(a, b, s);
  return (h(x0, z0) * (1 - fx) + h(x0 + 1, z0) * fx) * (1 - fz) + (h(x0, z0 + 1) * (1 - fx) + h(x0 + 1, z0 + 1) * fx) * fz;
}
const wdFbm = (x, z, s) => (wdNoise(x / 12, z / 12, s) * 0.55 + wdNoise(x / 6, z / 6, s + 1) * 0.3 + wdNoise(x / 3, z / 3, s + 2) * 0.15);
const wdMix = (a, b, t) => a + (b - a) * Math.max(0, Math.min(1, t));
const wdLabel = (v) => (Array.isArray(v) ? v[0] : typeof v === "object" ? v.name : v);
const wdPick = (list, r) => list[Math.floor(r() * list.length)];

// (2027-01-02, the owner: "looks, lands, towns, times of day, material presets… names and plain values") The 3D add-ons' lists, in
// their resources/configs/lists/3d-*.json: the page gets them from /lists.js, a rendered scene carries the same ones (server/service/
// RenderLists). wdList(name, field): a list's entries by id ({id: the rest}), in the list's order; what each value does stays here.
const wdLists = () => globalThis.LISTS || {};
const wdList = (name, field) => Object.fromEntries((wdLists()[name]?.[field] || []).filter((x) => x && typeof x.id === "string" && x.id).map(({ id, from, ...v }) => [id, v]));
/** The times of day (lists/3d-times-of-day.json): sky: top and horizon colours; tint: what the blocks are multiplied by; stars: night. */
const WD_TIMES = wdList("3d-times-of-day", "times");
/** Weather changes the sky, the light and the fog, and rain or snow is drawn over the picture. */
const WD_WEATHER = { clear: "Clear", cloudy: "Cloudy", rain: "Rain", snow: "Snowfall", fog: "Fog" };
function wdWeatherOf(t, weather) {
  const grey = (c, k) => { const n = parseInt(c.slice(1), 16), r = n >> 16, g = (n >> 8) & 255, b = n & 255, m = (r + g + b) / 3; return "#" + [r, g, b].map((v) => Math.max(0, Math.min(255, Math.round(v + (m * k - v) * 0.6))).toString(16).padStart(2, "0")).join(""); };
  if (weather === "cloudy") return { ...t, top: grey(t.top, 1.05), bottom: grey(t.bottom, 1.05), fog: grey(t.fog, 1.05), tint: t.tint.map((v) => v * 0.88), stars: false, near: 20, far: 70 };
  if (weather === "rain") return { ...t, top: grey(t.top, 0.62), bottom: grey(t.bottom, 0.7), fog: grey(t.fog, 0.7), tint: t.tint.map((v) => v * 0.74), stars: false, near: 10, far: 48 };
  if (weather === "snow") return { ...t, top: grey(t.top, 1.25), bottom: grey(t.bottom, 1.25), fog: grey(t.fog, 1.3), tint: t.tint.map((v) => v * 0.94), stars: false, near: 12, far: 52 };
  if (weather === "fog") return { ...t, top: grey(t.top, 1.15), bottom: grey(t.bottom, 1.15), fog: grey(t.fog, 1.15), stars: false, near: 6, far: 40 };
  return t;
}
/** Rain or snow drawn over the finished picture. */
function wdFalling(cv, weather, t = 0) {   // t: seconds, for a moving picture
  if (weather !== "rain" && weather !== "snow") return;
  const g = cv.getContext("2d"), n = Math.round((cv.width * cv.height) / (weather === "rain" ? 4200 : 5200)), k = cv.height / 1000;
  for (let i = 0; i < n; i++) {
    const x = wdHash(i, 1, 61) * cv.width, y = t ? (wdHash(i, 2, 61) * cv.height + t * cv.height * (weather === "rain" ? 1.5 : 0.13) * (0.8 + wdHash(i, 5, 61) * 0.4)) % cv.height : wdHash(i, 2, 61) * cv.height;
    if (weather === "rain") { g.strokeStyle = `rgba(210,222,255,${0.35 + wdHash(i, 3, 61) * 0.3})`; g.lineWidth = Math.max(1, 2 * k); g.beginPath(); g.moveTo(x, y); g.lineTo(x - 14 * k, y + 46 * k); g.stroke(); }
    else { g.fillStyle = `rgba(255,255,255,${0.6 + wdHash(i, 3, 61) * 0.4})`; const r = (2 + wdHash(i, 4, 61) * 4) * k; g.fillRect(x, y, r, r); }
  }
}
const WD_VIEWS = { front: "Front", side: "Side", high: "High up", path: "Along the path", wide: "Far back", low: "Low", close: "Close to the building", bird: "Bird's-eye" };
const WD_SHAPES = { vertical: ["Vertical 9:16", 1080, 1920], wide: ["Wide 16:9", 1920, 1080], square: ["Square", 1080, 1080] };

async function wdThree() { const lib = await PS3D.lib(await PS3D.fetchSrcs()); return lib.THREE; }

function wdSky(t, w, h) {
  const cv = document.createElement("canvas"); cv.width = 4; cv.height = 256;
  if (t.stars) { cv.width = 256; }
  const g = cv.getContext("2d"), grad = g.createLinearGradient(0, 0, 0, cv.height);
  grad.addColorStop(0, t.top); grad.addColorStop(0.75, t.bottom); grad.addColorStop(1, t.bottom);
  g.fillStyle = grad; g.fillRect(0, 0, cv.width, cv.height);
  if (t.stars) { for (let i = 0; i < 70; i++) { g.fillStyle = `rgba(255,255,255,${0.4 + wdHash(i, 1, 4) * 0.6})`; g.fillRect(Math.floor(wdHash(i, 2, 4) * 254), Math.floor(wdHash(i, 3, 4) * 150), 1 + (i % 5 === 0), 1 + (i % 5 === 0)); } g.fillStyle = "#f2f2e6"; g.fillRect(190, 24, 14, 14); }
  return cv;
}

function wdCamera(w, view, aspect) {
  const S = w.size, c = S / 2, y = w.ground + 1, near = S - 3, tall = Math.max(0, (w.top[w.hx * S + w.hz] || y) - y), up = Math.min(tall * 0.42, 9);
  const sets = {
    front: { pos: [c, y + 3.4 + up * 0.5, near], look: [c, y + 3.2 + up, c - 4], fov: 62 },
    side: { pos: [S - 3, y + 3.4 + up * 0.5, c + 4], look: [c - 4, y + 3 + up, c + 4], fov: 62 },
    high: { pos: [c, y + 30, S + 8], look: [c, y, c - 2], fov: 50 },
    path: { pos: [c, y + 2.6, S - 1.5], look: [c, y + 4.6 + up, c - 12], fov: 60 },
    wide: { pos: [c, y + 9 + up * 0.4, S + 12], look: [c, y + 2 + up * 0.6, c - 6], fov: 56 },
    low: { pos: [c, y + 1.2, near - 3], look: [c, y + 6 + up, c - 6], fov: 72 },
    close: { pos: [w.hx, y + 3.5, Math.min(S - 1.5, w.hz + 13 + up * 0.8)], look: [w.hx, y + 3 + up, w.hz], fov: 56 },
    bird: { pos: [c, y + 44, c + 24], look: [c, y, c - 5], fov: 46 },
  };
  return sets[view] || sets.front;
}

/** A recipe's land on a canvas, with the pictures it has on it (pictures-on/land-pictures.js): every place that shows a land starts here. S.missed: the pictures with nothing under them. */
async function wdScene(spec, canvas, width, height) {
  const S = await wdKit(spec).scene(spec, canvas, width, height); S.missed = spec.pictures?.length ? await poLandPictures(S, spec.pictures) : [];
  return S;
}
/** The land seen from a camera: a canvas. spec: the land's recipe + {time, view}. */
async function wdRender(spec, width, height) {
  const canvas = document.createElement("canvas"), S = await wdScene(spec, canvas, width, height);
  const people = await wdPlaceModels(S, spec.models); people.forEach((p) => p.update(0.5, 0));   // (the models of the recipe, midway along their walk)
  S.aim(wdCamera(S.w, spec.view, width / height)); S.draw();
  const out = document.createElement("canvas"); out.width = width; out.height = height; out.getContext("2d").drawImage(canvas, 0, 0); wdFalling(out, spec.weather);
  S.dispose(); out.missed = S.missed;
  return out;
}


/** The part of a kit's scene that is the same for every kind of world: the camera, the size, drawing and letting go. parts: {THREE, renderer, scene, camera, w, t, spec, at, width, height, trash: [things with dispose()], over (the height a camera that isn't walking stays above; else at), lit?}. */
function wdStage({ THREE, renderer, scene, camera, w, t, spec, at, over = at, width, height, trash = [], lit = false }) {
  const fogFar = (view) => (t.far || 62) * (w.size / 40) * ({ bird: 2.4, high: 1.9, wide: 1.5 }[view] || 1);
  scene.fog = new THREE.Fog(new THREE.Color(t.fog), t.near || 24, fogFar(spec.view));
  const S = {
    THREE, renderer, scene, camera, w, t, at, spec, lit, trash, aspect: width / height,
    resize(wd, ht) { renderer.setSize(wd, ht, false); camera.aspect = wd / ht; S.aspect = wd / ht; camera.updateProjectionMatrix(); },
    /** Put the camera there (never under the ground), looking there. A wide picture is shown with the same reach as a tall one: widen by the aspect. */
    aim(cam) {
      camera.fov = S.aspect > 1 ? cam.fov * 0.62 : cam.fov;
      camera.position.set(cam.pos[0], Math.max(cam.pos[1], (cam.free ? at(cam.pos[0], cam.pos[2]) + 1.6 : over(cam.pos[0], cam.pos[2]) + 3)), cam.pos[2]);
      camera.lookAt(cam.look[0], cam.look[1], cam.look[2]); camera.updateProjectionMatrix();
      scene.fog.far = fogFar(cam.far || spec.view);
    },
    draw() { renderer.render(scene, camera); },
    /** Moves what moves with the time (world-motion.js); a kit with nothing moving leaves it as it is. */
    time() {},
    sunAt: null,   // where the sun is drawn in the sky, [x, y, z] (light rays go out from it)
    dispose() { trash.forEach((x) => x?.dispose?.()); renderer.dispose(); renderer.forceContextLoss(); },
  };
  return S;
}
