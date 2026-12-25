// Blocky world: 3D worlds (2026-12-25, owner: "add 3d worlds"). A world is kept as its recipe (the same recipe and seed always make the same
// land), so it can be opened as a real 3D place, not just a picture:
//   1. the recipe is kept with the saved picture (a line of its description), so any copy of it can be opened;
//   2. camera flights (bwFlightCam): the camera moves through the land along a path, for a video background;
//   3. characters stand or walk in the land (bwAddCharacter): any 3D model of Catalog → Images; a blocky one swings its arms and legs;
//   4. bwFlightVideo records a flight (with characters) as a video, saved in Catalog → Videos to use as a scene's background (its BG tab);
//      bwShot saves the camera's present view as a picture.
// The viewer window is world-viewer.js. Names start with bw.

// ---- the recipe kept with a picture --------------------------------------------------------------------------------------------
// (The studio re-encodes every picture it takes in, which drops anything hidden in the file, so the recipe is a line of the picture's
// description, in the catalog: "[3D recipe] {…}". It travels with the picture's card, and is on this Mac's notes too.)
const BW_RECIPE = /\[3D recipe\]\s*(\{.*\})/s;
/** The description of a saved world: a sentence for people and, after it, its recipe as one line. */
function bwDescribe(spec, words = "") {
  const st = bwModern(spec), keep = ["name", "seed", "biome", "water", "centre", "time", "weather", "view", "shape", "size", "trees", "hills", "path", "clouds", "scatter", "models"];
  const line = JSON.stringify(Object.fromEntries(keep.filter((k) => st[k] !== undefined).map((k) => [k, st[k]])));
  return `${words || `A blocky 3D world: ${BW_BIOMES[st.biome].name.toLowerCase()}, ${BW_TIMES[st.time].name.toLowerCase()}. Open it with 🧊 Walk around it.`}\n[3D recipe] ${line}`;
}
/** The recipe a saved world picture was made from (this Mac's notes, else its description), made whole (bwModern); null when it has none. */
async function bwRecipeOf(image) {
  let spec = prefs.bwWorlds?.[image?.id];
  if (!spec) { const m = BW_RECIPE.exec(String(image?.description || "")); if (m) { try { spec = JSON.parse(m[1]); } catch { /* not ours */ } } }
  return spec ? bwModern(spec) : null;
}

// ---- camera flights ----------------------------------------------------------------------------------------------------------
const BW_FLIGHTS = { path: "Along the path", orbit: "Slow orbit", push: "Push in to the building", rise: "Rise over the land", across: "Slide across" };
const bwEase = (u) => u * u * (3 - 2 * u);
/** The camera at moment u (0..1) of a flight: {pos, look, fov, far}. */
function bwFlightCam(w, flight, u0) {
  const u = bwEase(Math.max(0, Math.min(1, u0))), lin = Math.max(0, Math.min(1, u0)), S = w.size, c = S / 2, y = w.ground + 1;
  const up = Math.min(Math.max(0, (w.top[w.hx * S + w.hz] || y) - y) * 0.42, 9), L = (a, b, k = u) => a + (b - a) * k, look = [w.hx, y + 3 + up, w.hz], clamp = (v) => Math.max(2, Math.min(S - 2, v));
  if (flight === "orbit") { const a = -0.9 + 1.8 * lin, R = Math.min(S * 0.42, 22); return { pos: [clamp(w.hx + R * Math.sin(a)), y + 6 + up, clamp(w.hz + R * Math.cos(a))], look, fov: 58, far: "wide" }; }
  if (flight === "push") return { pos: [L(c, w.hx), L(y + 9 + up * 0.4, y + 3.5), L(S + 12, Math.min(S - 1.5, w.hz + 13 + up * 0.8))], look: [L(c, look[0]), L(y + 2 + up * 0.6, look[1]), L(c - 6, look[2])], fov: 56, far: "wide" };
  if (flight === "rise") return { pos: [c, L(y + 2, y + 30), L(S - 2, S + 6)], look: [L(w.hx, c), L(look[1], y), L(w.hz, c - 2)], fov: L(60, 50), far: "high" };
  if (flight === "across") return { pos: [L(3, S - 3, lin), y + 5, S - 2], look, fov: 58, far: "wide" };
  return { pos: [c, y + 2.6, L(S - 1.5, w.hz + 9, lin)], look: [c, L(y + 4.6 + up, look[1]), L(c - 12, look[2])], fov: 60, free: true };   // along the path
}

// ---- your own 3D things in the land ------------------------------------------------------------------------------------------
// A world's recipe may hold models (world-models.js: the list on the builder and the viewer): [{image (a 3D model of Catalog → Images), x, z, scale, turn, walk}]. They are in the
// picture, the views and the flights.
const BW_GLB = new Map();   // a model's bytes, kept while the page is open (a picture is drawn again at each change)
const bwSpot = (w, m) => [Math.max(1, Math.min(w.size - 2, w.hx + (Number(m.x) || 0))), Math.max(1, Math.min(w.size - 2, w.hz + 9 + (Number(m.z) || 0)))];
/** Stand a 3D model of Catalog → Images in the land. cfg: one of the recipe's models (kept: change its fields and update() again). → {root, update(u, seconds)}:
 *  puts it where it is at moment u of a flight (0..1); a blocky character swings its arms and legs while it walks. */
async function bwAddCharacter(S, image, cfg = {}) {
  const { THREE, GLTFLoader } = await PS3D.lib(await PS3D.fetchSrcs()), url = `/user-data/${image.model}`;
  if (!BW_GLB.has(url)) BW_GLB.set(url, await fetch(url).then((r) => { if (!r.ok) throw new Error(`“${image.name}” has no model file`); return r.arrayBuffer(); }));
  const gltf = await new Promise((ok, no) => new GLTFLoader().parse(BW_GLB.get(url).slice(0), "", ok, no)), root = gltf.scene, tint = new THREE.Color(...S.t.tint);
  root.traverse((o) => {   // lit like the land (flat, tinted by the time of day): the land has no lights
    if (!o.isMesh) return; o.frustumCulled = false;
    const m = o.material; o.material = new THREE.MeshBasicMaterial({ map: m.map || null, color: m.map ? tint.clone() : m.color.clone().multiply(tint), side: THREE.DoubleSide, alphaTest: m.alphaTest || (m.alphaMode === "MASK" ? 0.5 : 0) });
  });
  S.scene.add(root);
  const bone = (n) => root.getObjectByName(n), legs = [bone("upperleg01.L"), bone("upperleg01.R")], arms = [bone("upperarm01.L"), bone("upperarm01.R")], blocky = legs.every(Boolean), w = S.w;
  return {
    root, cfg,
    update(u, secs = 0) {
      const k = Math.max(0, Math.min(1, u)), [x0, z0] = bwSpot(w, cfg), walk = !!cfg.walk, from = [x0, Math.min(w.size - 2, z0 + 12)], to = [x0, w.hz + 6];
      const x = walk ? from[0] + (to[0] - from[0]) * k : x0, z = walk ? from[1] + (to[1] - from[1]) * k : z0;
      root.position.set(x, S.at(x, z) + 1, z); root.rotation.y = walk ? Math.PI : (Number(cfg.turn) || 0) * (Math.PI / 2); root.scale.setScalar(Math.max(0.05, Number(cfg.scale) || 1));
      if (blocky) { const a = walk ? Math.sin(secs * 7) : 0; legs[0].rotation.x = a * 0.7; legs[1].rotation.x = -a * 0.7; if (arms[0]) { arms[0].rotation.x = -a * 0.6; arms[1].rotation.x = a * 0.6; } }
    },
    remove() { S.scene.remove(root); },
  };
}
/** All the models of a recipe in the land (one that is gone from the library or can't be read is left out). */
async function bwPlaceModels(scene, models) {
  const out = [];
  for (const m of (models || []).slice(0, BW_MODELS_MAX)) {
    const im = (S.images || []).find((x) => x.id === m.image);
    if (!im?.model) continue;
    try { out.push(await bwAddCharacter(scene, im, bwModelOf(m))); } catch (e) { console.warn("blocky world: a 3D thing was left out:", e); }
  }
  return out;
}

// ---- recording a flight ------------------------------------------------------------------------------------------------------
const BW_VIDEO_TYPES = ["video/webm;codecs=vp9", "video/webm;codecs=vp8", "video/webm", "video/mp4"];
/** Records a camera flight through a land as a video. spec: the land's recipe; opts: {flight, seconds (3..20), shape (vertical|wide|square), models (else the recipe's own), walk: "toward"|"stand" (else each model's own)}.
 *  → {blob, type}. It runs in real time (a 6 second flight takes about 6 seconds). Needs MediaRecorder (the browser's). */
async function bwFlightVideo(spec, opts = {}, onProgress = () => {}) {
  if (typeof MediaRecorder === "undefined") throw new Error("This browser can't record video (no MediaRecorder). Use the studio in Chrome or Safari.");
  const type = BW_VIDEO_TYPES.find((t) => MediaRecorder.isTypeSupported(t)); if (!type) throw new Error("This browser can't record a video it can name.");
  const flight = BW_FLIGHTS[opts.flight] ? opts.flight : "path", secs = Math.max(3, Math.min(20, Number(opts.seconds) || 6)), shape = BW_SHAPES[opts.shape] ? opts.shape : "vertical";
  const k = 720 / Math.min(BW_SHAPES[shape][1], BW_SHAPES[shape][2]), W = Math.round(BW_SHAPES[shape][1] * k / 2) * 2, H = Math.round(BW_SHAPES[shape][2] * k / 2) * 2;
  const host = document.createElement("div"), canvas = document.createElement("canvas");
  host.style.cssText = "position:fixed;left:-10000px;top:0;width:8px;height:8px;overflow:hidden"; host.append(canvas); document.body.append(host);
  let S = null;
  try {
    canvas.width = W; canvas.height = H; S = await bwScene({ ...bwModern(spec), view: "front" }, canvas, W, H);
    const people = await bwPlaceModels(S, (opts.models || bwModern(spec).models || []).map((m) => ({ ...m, walk: opts.walk === "stand" ? false : opts.walk === "toward" ? true : m.walk })));
    const frame = (u, t) => { S.aim(bwFlightCam(S.w, flight, u)); people.forEach((p) => p.update(u, t)); S.draw(); };
    frame(0, 0);
    const rec = new MediaRecorder(canvas.captureStream(30), { mimeType: type, videoBitsPerSecond: 5_000_000 }), parts = [], done = new Promise((r) => { rec.onstop = r; });
    rec.ondataavailable = (e) => { if (e.data?.size) parts.push(e.data); };
    rec.start(250);
    const t0 = performance.now();
    await new Promise((res) => { const tick = () => { const t = (performance.now() - t0) / 1000, u = Math.min(1, t / secs); frame(u, t); onProgress(u); u < 1 ? setTimeout(tick, 1000 / 30) : res(); }; tick(); });
    await new Promise((r) => setTimeout(r, 120)); rec.stop(); await done;
    return { blob: new Blob(parts, { type: type.split(";")[0] }), type: type.split(";")[0], width: W, height: H };
  } finally { S?.dispose(); host.remove(); }
}
const bwVideoExt = (type) => (/mp4/.test(type) ? "mp4" : "webm");
/** Record a flight and keep it in Catalog → Videos (tags: video, background, blocky world, camera flight…). → the saved video's answer. */
async function bwSaveFlight(spec, opts = {}, extra = {}, onProgress) {
  const st = bwModern(spec), name = String(opts.name || `${st.name} flight`).trim().slice(0, 80), got = await bwFlightVideo(st, opts, onProgress);
  const tags = ["video", "background", "blocky world", "camera flight", BW_FLIGHTS[opts.flight]?.toLowerCase() || "along the path", BW_BIOMES[st.biome].name.toLowerCase(), ...(extra.tags || [])].join(",");
  const res = await upload(`videos/upload?${new URLSearchParams({ name, quality: "720", tags })}`, got.blob, `${name}.${bwVideoExt(got.type)}`);
  if (res?.id && (extra.description || extra.aliases)) await call("POST", `videos/${res.id}`, { description: extra.description, source: "Auto-pilot", ...(extra.aliases ? { aliases: extra.aliases } : {}) }).catch(() => {});
  return res;
}

/** The present view of a viewer (S: bwScene) saved as a picture (background, place, blocky world…) at the shape's full size. cam: {pos, look, fov} as the viewer holds it. */
async function bwShot(S, spec, cam, name, shape = "vertical") {
  const [, w, h] = BW_SHAPES[shape], c = S.renderer.domElement, was = [c.width, c.height];
  S.resize(w, h); S.aim(cam); S.draw();
  const out = document.createElement("canvas"); out.width = w; out.height = h; out.getContext("2d").drawImage(c, 0, 0); bwFalling(out, spec.weather);
  S.resize(was[0], was[1]);
  const tags = ["background", "place", "blocky world", "3d view", BW_BIOMES[spec.biome].name.toLowerCase(), BW_TIMES[spec.time].name.toLowerCase()].join(",");
  const got = await upload(`images/upload?name=${encodeURIComponent(name)}&tags=${encodeURIComponent(tags)}`, await bwBlob(out), `${name}.png`);
  if (got?.id) await call("POST", `images/${got.id}`, { description: bwDescribe({ ...spec, name }, "A view from inside a blocky 3D world.") }).catch(() => {});
  return got;
}
