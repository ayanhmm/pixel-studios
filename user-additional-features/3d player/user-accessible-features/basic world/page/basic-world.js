// Basic world: the kit (2026-12-26, owner: "add a fully functional basic art > worlds tab"). A smooth, lit land of our own design, in the look of the basic 3D
// characters. This file puts the land together (wbScene) and gives the shared world code (3d player/page/worlds/: the builder, the walk around, the camera flights,
// your own 3D things) its kit. Everything is drawn from simple shapes in code: no model files, nothing third-party. Names start with wb.

/** What stands on the land: buildings, the path, trees, scattered things and clouds, drawn with the pen. Answers {path, hx, hz, tall}. */
function wbFill(p, L, spec, W) {
  const { S, c, B } = L, rnd = wdRandom(L.seed * 7919 + 13), cz = c - (9 * S) / 40, zones = [], put = (x, z, ry, s, fn, sink = 0) => p.at(x, L.height(x, z) - sink, z, ry, s, fn);
  W.r = rnd; const windy = WD_WIND_PUSH[spec.wind], wavy = wdWaveParts(spec.waves, L.seed).length, plant = (h, fn) => (windy ? () => p.sway(h, fn) : fn);   // (world-motion.js)
  const [, rx, rz, draw, others = [], noPath] = WB_CENTRES[spec.centre] || WB_CENTRES.house, plan = draw ? [[rx, rz, 0, 0, 0, draw], ...others] : [];
  for (const [a, b, dx, dz] of plan) { L.level(c + dx, cz + dz, a, b); zones.push([c + dx, cz + dz, a + 1, b + 1]); }
  plan.forEach(([, , dx, dz, turn, fn], i) => { put(c + dx, cz + dz, turn, 1, () => fn(p, W)); if (!i) W.tall = p.top(); });
  const hasPath = spec.path !== false && !noPath && plan.length, z0 = cz + (rz || 0), bend = (z) => c + Math.sin((z - z0) / 6 + L.seed) * Math.min(1, Math.max(0, (z - z0) / 6)) * 1.1;
  const path = (x, z) => (hasPath && z > z0 - 0.6 && z < S + 40 ? wdSmooth(Math.max(0, Math.min(1, (1.25 + wdNoise(x, z, 8) * 0.35 - Math.abs(x - bend(z))) / 0.35))) : 0);
  const blocked = (x, z, m = 0) => Math.hypot(x - c, z - (c + 4)) < 6 + m || zones.some(([a, b, q, r]) => Math.abs(x - a) < q + m && Math.abs(z - b) < r + m) || (hasPath && Math.abs(x - bend(z)) < 2.4 + m && z > cz) || (z > S - 13 && Math.abs(x - c) < 12) || (x > S - 11 && Math.abs(z - (c + 4)) < 9);
  const used = [], free = (x, z, d) => !used.some(([a, b, r]) => Math.hypot(a - x, b - z) < d + r), dry = (h) => !L.wet || h > WB_SEA + 0.55;
  // trees: over the land by its thickness, and a thinner ring of them beyond its edges
  const thick = (spec.trees ?? 0.5) * 2 * B.density, grown = spec.plants === "branching";   // (grown: trees from their recipes, branching-plants.js, 2026-12-28)
  for (let x = -26; x < S + 26; x += 1) for (let z = -30; z < S + 6; z += 1) {
    const out = x < 0 || x > S || z < 0 || z > S; if (rnd() > thick * (out ? 0.4 : 0.75)) continue;
    const X = x + rnd() * 0.8, Z = z + rnd() * 0.8, h = L.height(X, Z), steep = Math.abs(L.height(X + 1, Z) - h) + Math.abs(L.height(X, Z + 1) - h);
    if (!dry(h) || steep > 1.8 || (B.peaks && h > 15) || blocked(X, Z, 1) || !free(X, Z, 1.5)) continue;
    used.push([X, Z, 0.9]); put(X, Z, rnd() * 6.28, 0.85 + rnd() * 0.45, plant(4.5, () => { const kind = wbTreeKind(B, rnd); ((grown && wbBranchingTree(kind)) || WB_TREES[kind])(p, rnd); }), 0.1);
  }
  // things scattered about, by the person's levels (0 none … 3 lots)
  for (const [key, level] of Object.entries(spec.scatter || {})) {
    const def = WB_SCATTER[key]; if (!def || !level) continue;
    for (let i = 0, tries = 0; i < level * def[1] && tries < 500; tries++) {
      const x = 2 + rnd() * (S - 4), z = 2 + rnd() * (S - 4), h = L.height(x, z), where = def[3] || "land", small = key === "flowers" || key === "grass";
      if (where === "air") { if (z > S * 0.5) continue; p.at(x, 14 + rnd() * 7, z - 8, rnd() - 0.5, 1, () => def[2](p, rnd, i, W)); i++; continue; }
      if (where === "water" ? !L.wet || h > WB_SEA - 0.9 : !dry(h) || (small ? path(x, z) > 0 || zones.some(([a, b, q, r]) => Math.abs(x - a) < q && Math.abs(z - b) < r) : blocked(x, z, 0.5))) continue;
      if (!free(x, z, small ? 0.4 : 1.2)) continue;
      used.push([x, z, small ? 0.5 : 1.1]); const n = i++, drawn = () => def[2](p, rnd, n, W), one = WB_BENDS[key] ? plant(WB_BENDS[key], drawn) : drawn;
      where === "water" ? p.at(x, WB_SEA, z, rnd() * 6.28, 1, wavy ? () => p.floating(one) : one) : put(x, z, key === "snowmen" || key === "signs" ? 0 : rnd() * 6.28, 1, one);
    }
  }
  if (spec.clouds !== false) p.clouds(() => { for (let i = 0; i < Math.round(S / 3); i++) { const x = rnd() * (S + 90) - 45, z = rnd() * (S + 50) - 55, y = (B.peaks ? 34 : 25) + rnd() * 7, s = 1.6 + rnd() * 1.8; for (let k = 0; k < 5; k++) p.ball("#ffffff", x + (k - 2) * s * 0.9, y + rnd() * 0.5, z + (rnd() - 0.5) * s, s * (1 - Math.abs(k - 2) * 0.22), { sy: 0.55, detail: 2 }); } });
  return { path, zones, dry, hx: Math.round(c), hz: Math.round(cz), tall: W.tall };
}

const WB_BENDS = { flowers: 0.6, grass: 0.9, bushes: 1.1 };   // the scattered plants that bend in the wind, and how high they are

/** The sky all around: the time's colours, stars, and a sun or a moon. */
function wbSky(THREE, t, c) {
  const cv = document.createElement("canvas"); cv.width = 1024; cv.height = 512; const g = cv.getContext("2d"), grad = g.createLinearGradient(0, 0, 0, 512);
  grad.addColorStop(0, t.top); grad.addColorStop(0.28, t.top); grad.addColorStop(0.47, t.bottom); grad.addColorStop(1, t.bottom); g.fillStyle = grad; g.fillRect(0, 0, 1024, 512);
  if (t.stars) for (let i = 0; i < 420; i++) { g.fillStyle = `rgba(255,255,255,${0.35 + wdHash(i, 1, 4) * 0.65})`; g.beginPath(); g.arc(wdHash(i, 2, 4) * 1024, 40 + wdHash(i, 3, 4) * 190, 0.5 + wdHash(i, 5, 4) * 0.8, 0, 7); g.fill(); }
  const tex = new THREE.CanvasTexture(cv); tex.colorSpace = THREE.SRGBColorSpace;
  const dome = new THREE.Mesh(new THREE.SphereGeometry(260, 32, 20), new THREE.MeshBasicMaterial({ map: tex, side: THREE.BackSide, fog: false, depthWrite: false })); dome.position.set(c, 6, c); dome.renderOrder = -2;
  const disc = document.createElement("canvas"); disc.width = disc.height = 128; const d = disc.getContext("2d"), glow = d.createRadialGradient(64, 64, 14, 64, 64, 64), tone = t.stars ? "245,244,230" : "255,244,214";
  glow.addColorStop(0, `rgba(${tone},1)`); glow.addColorStop(0.24, `rgba(${tone},1)`); glow.addColorStop(0.3, `rgba(${tone},0.35)`); glow.addColorStop(1, `rgba(${tone},0)`); d.fillStyle = glow; d.fillRect(0, 0, 128, 128);
  const dt = new THREE.CanvasTexture(disc); dt.colorSpace = THREE.SRGBColorSpace;
  const sun = new THREE.Sprite(new THREE.SpriteMaterial({ map: dt, fog: false, depthWrite: false, transparent: true })); sun.scale.setScalar(46); sun.position.set(c - 48, t.stars ? 112 : 78, c - 215); sun.renderOrder = -1;
  return { dome, sun };
}

/** The land as a live, lit three.js scene: the shared world code's S (page/worlds/world-looks.js, wdStage). */
async function wbScene(spec, canvas, width, height) {
  const THREE = await wdThree(), T0 = WD_TIMES[spec.time] || WD_TIMES.noon, t = wdWeatherOf(T0, spec.weather), L = wbLand(spec), pen = wbPen(THREE), dark = !!T0.stars, W = { lit: dark || spec.time === "evening" };
  const F = wbFill(pen, L, spec, W), S = L.S, scene = new THREE.Scene(), renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(1); renderer.setSize(width, height, false); renderer.shadowMap.enabled = true; renderer.shadowMap.type = THREE.PCFSoftShadowMap; scene.background = new THREE.Color(t.fog);
  const ground = wbGround(THREE, L, F.path), water = L.wet ? wbWater(THREE, L) : null, things = pen.meshes(), sky = wbSky(THREE, t, L.c), clock = wdClock(), waves = L.B.lava || L.B.ice ? [] : wdWaveParts(spec.waves, L.seed);
  // what the land is made of (world-surface.js, 2026-12-27): the ground, the buildings and what floats; before what moves, which keeps it
  if (wdSurfaceOf(spec.surface)) await wdDress(THREE, { traverse: (f) => [ground, ...things.filter((m) => m.name === "solid" || m.name === "ride")].forEach(f) }, spec.surface, { world: true, tone: 0.65, renderer, look: t });
  // what moves (world-motion.js): the plants in the wind, the water and what floats on it
  for (const m of things) { if (m.name !== "cloud") wdWindy(THREE, m, spec.wind, L.seed, clock); if (m.name === "ride") wdWavy(THREE, m, waves, clock, { sheet: false }); }
  if (water) wdWavy(THREE, water, waves, clock);
  // (2026-12-28) branching-plants.js and clear-water.js: a meadow of grass and flowers, clear water and light under it; each only when picked
  const meadow = spec.plants === "branching" ? wbMeadow(THREE, L, F, F.dry) : [], behind = water && spec.water_look === "clear" ? wbClearWater(THREE, water, clock) : null;
  for (const m of meadow) wdWindyMany(THREE, m, spec.wind, L.seed, clock);
  if (L.wet && WB_UNDERWATER[spec.underwater]) wbLightUnderWater(THREE, ground, spec.underwater, WB_SEA, clock);
  scene.add(ground, sky.dome, ...things, ...meadow); if (water) scene.add(water); if (!spec.weather || spec.weather === "clear") scene.add(sky.sun);
  // light: the sky's from everywhere, and the sun's (the moon's) from the front left, with soft shadows
  const tone = new THREE.Color(...T0.tint), grey = { cloudy: 0.6, rain: 0.42, snow: 0.6, fog: 0.4 }[spec.weather] || 1, low = { dawn: 0.55, morning: 0.8, golden: 0.5, evening: 0.42 }[spec.time] || 1.15;
  scene.add(new THREE.HemisphereLight(new THREE.Color(t.top).lerp(new THREE.Color("#ffffff"), 0.6), new THREE.Color(L.B.ground[0]).lerp(new THREE.Color("#ffffff"), 0.3), dark ? 0.75 : 1.5 + (1 - grey) * 0.7));
  const sun = new THREE.DirectionalLight(tone.clone().lerp(new THREE.Color("#ffffff"), 0.25), (dark ? 0.9 : 2.5) * grey); sun.position.set(L.c - 34, 7 + 48 * low, L.c + 30); sun.target.position.set(L.c, 7, L.c - 2); sun.castShadow = grey > 0.5;
  const R = S * 0.72; Object.assign(sun.shadow.camera, { left: -R, right: R, top: R, bottom: -R, near: 1, far: 170 }); sun.shadow.mapSize.set(2048, 2048); sun.shadow.bias = -0.0006; sun.shadow.normalBias = 0.06; scene.add(sun, sun.target);
  // the heights the cameras go by (the ground is at a height + 1, as in every kind of world); over: above the trees too, smoothed, for flights
  const at = (x, z) => Math.max(L.height(x, z), L.wet ? WB_SEA : -9) - 1, tops = new Float32Array(S * S), flat = (v) => Math.max(0, Math.min(S - 1, Math.round(v)));
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) tops[x * S + z] = at(x, z);
  const pts = pen.points(); for (let i = 0; i < pts.length; i += 3) if (pts[i + 1] < 13 && pts[i] >= 0 && pts[i] < S && pts[i + 2] >= 0 && pts[i + 2] < S) { const k = flat(pts[i]) * S + flat(pts[i + 2]); tops[k] = Math.max(tops[k], pts[i + 1] - 1); }
  const over = (x, z) => { const X = Math.round(x), Z = Math.round(z); let sum = 0, n = 0; for (let a = -2; a <= 2; a++) for (let b = -2; b <= 2; b++) { const g = Math.max(0, 2.6 - Math.hypot(X + a - x, Z + b - z)); sum += tops[flat(X + a) * S + flat(Z + b)] * g; n += g; } return sum / n; };
  const top = Float32Array.from(tops); if (Number.isFinite(F.tall)) top[F.hx * S + F.hz] = F.tall - 1;
  const w = { size: S, top, ground: at(L.c, L.c + 4), hx: F.hx, hz: F.hz }, camera = new THREE.PerspectiveCamera(60, width / height, 0.1, 600);
  const meshes = [ground, ...things, ...meadow, ...(water ? [water] : []), sky.dome, sky.sun];
  const stage = wdStage({ THREE, renderer, scene, camera, w, t, spec, at, over, width, height, lit: true, trash: [...meshes.flatMap((m) => [m.geometry, m.material.map, m.material, m.customDepthMaterial]), sun.shadow, behind] });
  stage.time = clock.at; stage.sunAt = sky.sun.position.toArray(); stage.waves = (x, z, t) => wdWaveAt(waves, x, z, t)[0];
  // the ground characters stand on (3D scenes): null in the water, inside a building and where a tree or a rock stands
  stage.floor = (x, z) => { const h = L.height(x, z); return (L.wet && h < WB_SEA + 0.1) || tops[flat(x) * S + flat(z)] - (h - 1) > 0.9 || F.zones.some(([a, b, q, r]) => Math.abs(x - a) < q - 0.6 && Math.abs(z - b) < r - 0.6) ? null : h; };
  return stage;
}

WD_KITS["basic-world"] = { id: "basic-world", tag: "3d world", noun: "a 3D world", icon: "🌄", title: "3D world", prefsKey: "basicWorlds",
  intro: "A land of our own design, drawn by the studio. A picture to use behind a scene, and a real 3D place to walk around and stand your characters in.",
  biomes: WB_BIOMES, waters: WB_WATERS, centres: Object.fromEntries(Object.entries(WB_CENTRES).map(([k, v]) => [k, v[0]])), scatter: WB_SCATTER, sizes: WB_SIZES, grounds: WD_GROUNDS, surface: true, plants: WB_PLANTS, waterLooks: WB_WATER_LOOKS, underwater: WB_UNDERWATER,   // (surface: what the land is made of, world-surface.js)
 
  defaults: { scatter: { flowers: 1, bushes: 1, grass: 1 } }, scene: wbScene };

/** The page: every world made here, as cards (its picture; the 3D place opens when you press Walk around it). */
function wbPage(main) {
  const mine = (S.images || []).filter((x) => (x.tags || []).includes("3d world"));
  const card = (m) => madeCard(m, { src: "/" + m.url, actions: cardButtons([["wb-walk", "🧊 Walk around it"], ["wb-again", "↻ Build another like this"]]) });
  const list = workshopCards("basic-world", mine, { card, fields: [["preview", "Picture"], ["actions", "Buttons (walk around, build another)"]], filters: { all: ["All", () => true] }, empty: "Nothing yet: build a 3D world.", placeholder: "Search your 3D worlds…" });
  workshopPage(main, { title: "🌄 World maker", buttons: [{ cls: "wb-new", label: "🌄 Build a 3D world", run: () => wbBuild() }],
    about: "A land to use behind a scene, and a real 3D place: walk around it, stand your characters in it, and record a camera flight through it as a video background.",
    list, items: mine, acts: { ".wb-walk": (m) => wdWalkDesk({ kit: "basic-world", image: m }), ".wb-again": (m) => wbAgain(m) } });
}
/** Build another like this one: its recipe, with another land. */
async function wbAgain(im) { const was = await wdRecipeOf(im); return wbBuild({ spec: { ...(was || {}), kit: "basic-world", seed: undefined, name: `${im?.name || "3D world"} 2` } }); }
const wbBuild = (opts = {}) => wdBuilder({ kit: "basic-world", ...opts });
// (each named inside a function: a 3D scene being rendered has this file without the player's own windows, LandPacker.java)
ADDONS["basic-world"] = { build: wbBuild, makeWorld: (spec, extra) => wdSaveWorld({ ...spec, kit: "basic-world" }, extra), walk: (...a) => wdWalk(...a), walkDesk: (image) => wdWalkDesk({ kit: "basic-world", image }), again: wbAgain, flight: (...a) => wdSaveFlight(...a), page: wbPage, sections: ["Build a 3D world"] };
