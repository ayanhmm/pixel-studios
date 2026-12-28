// 3D worlds: recipes, flights and your own 3D things in a land (2026-12-25, owner: "add 3d worlds"). A world is kept as its recipe (the same recipe and seed always make the same
// land), so it can be opened as a real 3D place, not just a picture:
//   1. the recipe is kept with the saved picture (a line of its description), so any copy of it can be opened;
//   2. camera flights (wdFlightCam): the camera moves through the land along a path, for a video background;
//   3. characters stand or walk in the land (wdAddCharacter): any 3D model of Library → Images; a blocky one swings its arms and legs;
//   4. wdFlightVideo records a flight (with characters) as a video, saved in Catalog → Videos to use as a scene's background (its BG tab);
//      wdShot saves the camera's present view as a picture.
// The viewer window is world-viewer.js. Names start with wd.

// ---- the recipe kept with a picture --------------------------------------------------------------------------------------------
// (The studio re-encodes every picture it takes in, which drops anything hidden in the file, so the recipe is a line of the picture's
// description, in the catalog: "[3D recipe] {…}". It travels with the picture's card, and is on this Mac's notes too.)
const WD_RECIPE = /\[3D recipe\]\s*(\{.*\})/s;
/** The description of a saved world: a sentence for people and, after it, its recipe as one line. */
function wdDescribe(spec, words = "") {
  const st = wdModern(spec), K = wdKit(st), keep = ["kit", "name", "seed", "biome", "water", "centre", "time", "weather", "view", "shape", "size", "trees", "hills", "path", "clouds", "scatter", "models", "light", "pictures", "wind", "waves", "ground", "surface", "plants", "water_look", "underwater"];
  const line = JSON.stringify(Object.fromEntries(keep.filter((k) => st[k] !== undefined).map((k) => [k, st[k]])));
  return `${words || `${K.noun[0].toUpperCase() + K.noun.slice(1)}: ${K.biomes[st.biome].name.toLowerCase()}, ${WD_TIMES[st.time].name.toLowerCase()}. Open it in 3D with 🧊 Walk around it.`}\n[3D recipe] ${line}`;
}
/** The recipe a saved world picture was made from (this Mac's notes, else its description), made whole (wdModern); null when it has none. */
async function wdRecipeOf(image) {
  let spec = Object.values(WD_KITS).map((k) => prefs[k.prefsKey]?.[image?.id]).find(Boolean);
  if (!spec) { const m = WD_RECIPE.exec(String(image?.description || "")); if (m) { try { spec = JSON.parse(m[1]); } catch { /* not ours */ } } }
  return spec ? wdModern(spec) : null;
}

// ---- camera flights ----------------------------------------------------------------------------------------------------------
const WD_FLIGHTS = { path: "Along the path", orbit: "Slow orbit", push: "Push in to the building", rise: "Rise over the land", across: "Slide across" };
const WD_FLIGHT_SAYS = { path: "walks up to the building", orbit: "circles around it", push: "from far above, in close", rise: "climbs to see it all", across: "glides from side to side" };
const wdFlightPic = (k) => { const way = { path: "M24 44V25", orbit: "M8 30C9 43 39 43 40 30", push: "M40 45L28 25", rise: "M24 40C24 28 10 30 10 8", across: "M6 38H41" }[k], end = { path: "M20 29l4-5 4 5", orbit: "M36 33l4-4 3 5", push: "M34 27l-7-3 0 7", rise: "M6 12l4-5 4 5", across: "M37 34l5 4-5 4" }[k];
  return `<svg viewBox="0 0 48 48" width="44" height="44" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path class="wd-fhome" d="M17 19v-7l7-6 7 6v7z"/><path d="${way}" stroke-dasharray="3 3.500"/><path d="${end}"/></svg>`; };
const wdEase = (u) => u * u * (3 - 2 * u);
/** The camera at moment u (0..1) of a flight: {pos, look, fov, far}. */
function wdFlightCam(w, flight, u0) {
  const u = wdEase(Math.max(0, Math.min(1, u0))), lin = Math.max(0, Math.min(1, u0)), S = w.size, c = S / 2, y = w.ground + 1;
  const up = Math.min(Math.max(0, (w.top[w.hx * S + w.hz] || y) - y) * 0.42, 9), L = (a, b, k = u) => a + (b - a) * k, look = [w.hx, y + 3 + up, w.hz], clamp = (v) => Math.max(2, Math.min(S - 2, v));
  if (flight === "orbit") { const a = -0.9 + 1.8 * lin, R = Math.min(S * 0.42, 22); return { pos: [clamp(w.hx + R * Math.sin(a)), y + 6 + up, clamp(w.hz + R * Math.cos(a))], look, fov: 58, far: "wide" }; }
  if (flight === "push") return { pos: [L(c, w.hx), L(y + 9 + up * 0.4, y + 3.5), L(S + 12, Math.min(S - 1.5, w.hz + 13 + up * 0.8))], look: [L(c, look[0]), L(y + 2 + up * 0.6, look[1]), L(c - 6, look[2])], fov: 56, far: "wide" };
  if (flight === "rise") return { pos: [c, L(y + 2, y + 30), L(S - 2, S + 6)], look: [L(w.hx, c), L(look[1], y), L(w.hz, c - 2)], fov: L(60, 50), far: "high" };
  if (flight === "across") return { pos: [L(3, S - 3, lin), y + 5, S - 2], look, fov: 58, far: "wide" };
  return { pos: [c, y + 2.6, L(S - 1.5, w.hz + 9, lin)], look: [c, L(y + 4.6 + up, look[1]), L(c - 12, look[2])], fov: 60, free: true };   // along the path
}

// ---- your own 3D things in the land ------------------------------------------------------------------------------------------
// A world's recipe may hold models (world-models.js: the list on the builder and the viewer): [{image (a 3D model of Library → Images), x, z, up, scale, turn, tilt, roll, walk}]. They are in the
// picture, the views and the flights.
const WD_GLB = new Map();   // a model's bytes, kept while the page is open (a picture is drawn again at each change)
const wdSpot = (w, m) => [Math.max(1, Math.min(w.size - 2, w.hx + (Number(m.x) || 0))), Math.max(1, Math.min(w.size - 2, w.hz + 9 + (Number(m.z) || 0)))];
/** Every point of a model, in its own space (kept with it). */
function wdPoints(THREE, root) {
  if (root.userData.points) return root.userData.points;
  root.updateWorldMatrix(true, true); const out = [], back = root.matrixWorld.clone().invert(), v = new THREE.Vector3();
  root.traverse((o) => { const n = o.isMesh ? o.geometry.attributes.position.count : 0; for (let i = 0; i < n; i++) out.push(o.getVertexPosition(i, v).applyMatrix4(o.matrixWorld).applyMatrix4(back).clone()); });
  return (root.userData.points = out);
}
/** A thing tipped (tilt, towards its front) and leaned over (roll, to its right), in degrees, about its middle, and still standing on the ground by its real lowest point.
 *  at: where the model is inside what turns (nowhere else: left out). → {x, y, z: how far it moves for that (before its size and its turn), tall: how high it is then}. Order "YXZ": turned round first, then these. */
function wdTipped(THREE, root, tilt, roll, at = new THREE.Vector3()) {
  const q = new THREE.Quaternion().setFromEuler(new THREE.Euler(tilt * Math.PI / 180, 0, -roll * Math.PI / 180, "YXZ")), pts = wdPoints(THREE, root), box = new THREE.Box3().setFromPoints(pts).translate(at), mid = box.getCenter(new THREE.Vector3()), to = mid.clone().applyQuaternion(q), v = new THREE.Vector3();
  let low = Infinity, high = -Infinity; for (const p of pts) { const { y } = v.copy(p).add(at).applyQuaternion(q); low = Math.min(low, y); high = Math.max(high, y); }
  return { x: mid.x - to.x, y: box.min.y - low, z: mid.z - to.z, tall: high - low };
}
/** Stand a 3D model of Library → Images in the land. cfg: one of the recipe's models (kept: change its fields and update() again). → {root, update(u, seconds)}:
 *  puts it where it is at moment u of a flight (0..1); a blocky character swings its arms and legs while it walks. */
async function wdAddCharacter(S, image, cfg = {}) {
  const { THREE, GLTFLoader } = await PS3D.lib(await PS3D.fetchSrcs()), url = `/user-data/${image.model}`;
  if (!WD_GLB.has(url)) WD_GLB.set(url, await fetch(url).then((r) => { if (!r.ok) throw new Error(`“${image.name}” has no model file`); return r.arrayBuffer(); }));
  const gltf = await new Promise((ok, no) => new GLTFLoader().parse(WD_GLB.get(url).slice(0), "", ok, no)), root = gltf.scene, tint = new THREE.Color(...S.t.tint);
  if (S.lit) root.traverse((o) => { if (o.isMesh) { o.frustumCulled = false; o.castShadow = o.receiveShadow = true; } });   // (this land has lights: it keeps its own materials)
  else root.traverse((o) => {   // lit like the land (flat, tinted by the time of day): the land has no lights
    if (!o.isMesh) return; o.frustumCulled = false;
    const m = o.material, glow = !!m.userData?.glow;   // (a model that says its material glows keeps its brightness at night; one with its own shading, like 3D words, keeps that)
    o.material = new THREE.MeshBasicMaterial({ map: m.map || null, vertexColors: !!o.geometry.attributes.color, color: glow ? m.color.clone() : m.map ? tint.clone() : m.color.clone().multiply(tint), side: THREE.DoubleSide, alphaTest: m.alphaTest || (m.alphaMode === "MASK" ? 0.5 : 0) });
  });
  // (2026-12-27) what it is made of: its file's Surface, or the thing's own Made of in a 3D scene (cfg.made: paper, card or felt); not a part that glows
  const own = typeof cfg.made === "string" && cfg.made !== "none" ? cfg.made : "", surface = own ? { ...(root.userData?.psSurface || {}), made: own } : root.userData?.psSurface;
  if (surface && typeof wdDress === "function") { try { await wdDress(THREE, root, surface, { renderer: S.renderer, basic: !S.lit, look: S.t && { top: S.t.top, bottom: S.t.bottom } }); } catch (e) { console.warn("a model's surface couldn't be shown", e); } }
  root.rotation.order = "YXZ";
  S.scene.add(root);
  const bone = (n) => root.getObjectByName(n), legs = [bone("upperleg01.L"), bone("upperleg01.R")], arms = [bone("upperarm01.L"), bone("upperarm01.R")], blocky = legs.every(Boolean), w = S.w;
  return {
    root, cfg,
    update(u, secs = 0) {
      const k = Math.max(0, Math.min(1, u)), [x0, z0] = wdSpot(w, cfg), walk = !!cfg.walk, from = [x0, Math.min(w.size - 2, z0 + 12)], to = [x0, w.hz + 6];
      const x = walk ? from[0] + (to[0] - from[0]) * k : x0, z = walk ? from[1] + (to[1] - from[1]) * k : z0;
      root.position.set(x, S.at(x, z) + 1 + (Number(cfg.up) || 0), z); root.rotation.y = walk ? Math.PI : (Number(cfg.turn) || 0) * (Math.PI / 2); root.scale.setScalar(Math.max(0.05, Number(cfg.scale) || 1));
      const tilt = Number(cfg.tilt) || 0, roll = Number(cfg.roll) || 0; root.rotation.x = tilt * Math.PI / 180; root.rotation.z = -roll * Math.PI / 180;
      if (tilt || roll) { const by = wdTipped(THREE, root, tilt, roll); root.position.add(new THREE.Vector3(by.x, by.y, by.z).multiplyScalar(root.scale.x).applyAxisAngle(new THREE.Vector3(0, 1, 0), root.rotation.y)); }
      if (blocky) { const a = walk ? Math.sin(secs * 7) : 0; legs[0].rotation.x = a * 0.7; legs[1].rotation.x = -a * 0.7; if (arms[0]) { arms[0].rotation.x = -a * 0.6; arms[1].rotation.x = a * 0.6; } }
    },
    remove() { S.scene.remove(root); },
  };
}
/** All the models of a recipe in the land (one that is gone from the library or can't be read is left out). */
async function wdPlaceModels(scene, models) {
  const out = [];
  for (const m of (models || []).slice(0, WD_MODELS_MAX)) {
    const im = (S.images || []).find((x) => x.id === m.image);
    if (!im?.model) continue;
    try { out.push(await wdAddCharacter(scene, im, wdModelOf(m))); } catch (e) { console.warn("3D world: a 3D thing was left out:", e); }
  }
  return out;
}

// ---- seeing a flight first (2026-12-26, owner: "also allow us to preview the camera flight") ---------------------------------
/** Plays a flight in host, in the picture's shape, round and round until stop(). now(): {flight, seconds} is read all the time, so another flight or length shows at once.
 *  onState("building" | "playing", moment 0..1). → {stop()}; throws when the land can't be built. */
async function wdFlightPreview(host, spec, now, onState = () => {}) {
  const st = wdModern(spec), [, w, h] = WD_SHAPES[st.shape], k = 640 / Math.max(w, h), cv = document.createElement("canvas");
  let live = true, S3 = null, raf = 0, kind = "", u = 0, last = 0;
  const stop = () => { if (!live) return; live = false; cancelAnimationFrame(raf); S3?.dispose(); S3 = null; cv.remove(); };
  cv.className = "wd-fcv"; cv.width = Math.round(w * k); cv.height = Math.round(h * k); cv.style.aspectRatio = `${w} / ${h}`; cv.setAttribute("aria-label", "The camera flight");
  host.append(cv); onState("building", 0);
  try {
    S3 = await wdScene({ ...st, view: "front" }, cv, cv.width, cv.height);
    if (!live) { S3.dispose(); return { stop }; }
    const people = await wdPlaceModels(S3, st.models), t0 = last = performance.now();
    const tick = (t) => {
      if (!live) return;
      if (!cv.isConnected) return stop();
      const { flight, seconds } = now(), dt = Math.min(0.1, Math.max(0, t - last) / 1000); last = t;
      if (flight !== kind) { kind = flight; u = 0; }
      u += dt / seconds; if (u > 1 + 0.6 / seconds) u = 0;   // (it rests a moment on its last view, then starts again)
      if (cv.offsetParent) { S3.time((t - t0) / 1000); S3.aim(wdFlightCam(S3.w, kind, u)); people.forEach((p) => p.update(Math.min(1, u), (t - t0) / 1000)); S3.draw(); onState("playing", Math.min(1, u)); }
      raf = requestAnimationFrame(tick);
    };
    if (live) raf = requestAnimationFrame(tick);
  } catch (e) { stop(); throw e; }
  return { stop };
}

// ---- recording a flight ------------------------------------------------------------------------------------------------------
const WD_VIDEO_TYPES = ["video/webm;codecs=vp9", "video/webm;codecs=vp8", "video/webm", "video/mp4"];
/** Records a camera flight through a land as a video. spec: the land's recipe; opts: {flight, seconds (3..20), shape (vertical|wide|square), models (else the recipe's own), walk: "toward"|"stand" (else each model's own)}.
 *  → {blob, type}. It runs in real time (a 6 second flight takes about 6 seconds). Needs MediaRecorder (the browser's). */
async function wdFlightVideo(spec, opts = {}, onProgress = () => {}) {
  if (typeof MediaRecorder === "undefined") throw new Error("This browser can't record video (no MediaRecorder). Use the studio in Chrome or Safari.");
  const type = WD_VIDEO_TYPES.find((t) => MediaRecorder.isTypeSupported(t)); if (!type) throw new Error("This browser can't record a video it can name.");
  const flight = WD_FLIGHTS[opts.flight] ? opts.flight : "path", secs = Math.max(3, Math.min(20, Number(opts.seconds) || 6)), shape = WD_SHAPES[opts.shape] ? opts.shape : "vertical";
  const k = 720 / Math.min(WD_SHAPES[shape][1], WD_SHAPES[shape][2]), W = Math.round(WD_SHAPES[shape][1] * k / 2) * 2, H = Math.round(WD_SHAPES[shape][2] * k / 2) * 2;
  const host = document.createElement("div"), canvas = document.createElement("canvas");
  host.style.cssText = "position:fixed;left:-10000px;top:0;width:8px;height:8px;overflow:hidden"; host.append(canvas); document.body.append(host);
  let S = null;
  try {
    canvas.width = W; canvas.height = H; S = await wdScene({ ...wdModern(spec), view: "front" }, canvas, W, H);
    const people = await wdPlaceModels(S, (opts.models || wdModern(spec).models || []).map((m) => ({ ...m, walk: opts.walk === "stand" ? false : opts.walk === "toward" ? true : m.walk })));
    const frame = (u, t) => { S.time(u * secs); S.aim(wdFlightCam(S.w, flight, u)); people.forEach((p) => p.update(u, t)); S.draw(); };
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
const wdVideoExt = (type) => (/mp4/.test(type) ? "mp4" : "webm");
/** Record a flight and keep it in Catalog → Videos (tags: video, background, the kind of world, camera flight…). → the saved video's answer. */
async function wdSaveFlight(spec, opts = {}, extra = {}, onProgress) {
  const st = wdModern(spec), K = wdKit(st), name = String(opts.name || `${st.name} flight`).trim().slice(0, 80), got = await wdFlightVideo(st, opts, onProgress);
  const tags = [...new Set(["video", "background", "3d", ...(K.tags || []), K.tag, "camera flight", WD_FLIGHTS[opts.flight]?.toLowerCase() || "along the path", K.biomes[st.biome].name.toLowerCase(), ...(extra.tags || [])])].slice(0, 12).join(",");
  const res = await upload(`videos/upload?${new URLSearchParams({ name, quality: "720", tags })}`, got.blob, `${name}.${wdVideoExt(got.type)}`);
  if (res?.id && (extra.description || extra.aliases)) await call("POST", `videos/${res.id}`, { description: extra.description, ...(extra.source ? { source: extra.source } : {}), ...(extra.aliases ? { aliases: extra.aliases } : {}) }).catch(() => {});
  return res;
}

/** The present view of a viewer (S: a kit's scene) saved as a picture (background, place, blocky world…) at the shape's full size. cam: {pos, look, fov} as the viewer holds it. */
async function wdShot(S, spec, cam, name, shape = "vertical") {
  const [, w, h] = WD_SHAPES[shape], c = S.renderer.domElement, was = [c.width, c.height];
  S.resize(w, h); S.aim(cam); S.draw();
  const out = document.createElement("canvas"); out.width = w; out.height = h; out.getContext("2d").drawImage(c, 0, 0); wdFalling(out, spec.weather);
  S.resize(was[0], was[1]);
  const tags = ["3d", ...(wdKit(spec).tags || []), "background", "place", wdKit(spec).tag, "3d view", wdKit(spec).biomes[spec.biome].name.toLowerCase(), WD_TIMES[spec.time].name.toLowerCase()].join(",");
  const got = await saveImage(name, await canvasPng(out), tags.split(","));
  if (got?.id) await call("POST", `images/${got.id}`, { description: wdDescribe({ ...spec, name }, `A view from inside ${wdKit(spec).noun} in 3D.`) }).catch(() => {});
  return got;
}
