// Blocky world: the picture (2026-12-25). bwRender(spec, w, h) draws the land from a camera angle, in a time of day, and gives back a canvas:
// saved as a picture it is a background for a scene. bwThumb(prop) draws one prop. three.js is the 3D player's own (MIT); each draw
// makes a renderer and lets it go, so the page never holds many at once. Names start with bw.

const BW_TIMES = {   // sky: top and horizon colours; tint: what the blocks are multiplied by; stars: night
  dawn: { name: "Dawn", top: "#5d63ad", bottom: "#ffb89c", tint: [1, 0.82, 0.8], fog: "#ffb89c" },
  morning: { name: "Morning", top: "#79aee6", bottom: "#ffd9a8", tint: [1, 0.92, 0.84], fog: "#ffd9a8" },
  noon: { name: "Noon", top: "#4ea0ee", bottom: "#cde9ff", tint: [1, 1, 1], fog: "#cde9ff" },
  golden: { name: "Golden hour", top: "#5f86d0", bottom: "#ffc873", tint: [1, 0.87, 0.64], fog: "#ffcf86" },
  evening: { name: "Evening", top: "#3a3f96", bottom: "#ff8e50", tint: [1, 0.72, 0.62], fog: "#ff9a64" },
  night: { name: "Night", top: "#050a22", bottom: "#1d2c60", tint: [0.36, 0.44, 0.78], fog: "#1d2c60", stars: true },
};
/** Weather changes the sky, the light and the fog, and rain or snow is drawn over the picture. */
const BW_WEATHER = { clear: "Clear", cloudy: "Cloudy", rain: "Rain", snow: "Snowfall", fog: "Fog" };
function bwWeatherOf(t, weather) {
  const grey = (c, k) => { const n = parseInt(c.slice(1), 16), r = n >> 16, g = (n >> 8) & 255, b = n & 255, m = (r + g + b) / 3; return "#" + [r, g, b].map((v) => Math.round(v + (m * k - v) * 0.6).toString(16).padStart(2, "0")).join(""); };
  if (weather === "cloudy") return { ...t, top: grey(t.top, 1.05), bottom: grey(t.bottom, 1.05), fog: grey(t.fog, 1.05), tint: t.tint.map((v) => v * 0.88), stars: false, near: 20, far: 70 };
  if (weather === "rain") return { ...t, top: grey(t.top, 0.62), bottom: grey(t.bottom, 0.7), fog: grey(t.fog, 0.7), tint: t.tint.map((v) => v * 0.74), stars: false, near: 10, far: 48 };
  if (weather === "snow") return { ...t, top: grey(t.top, 1.25), bottom: grey(t.bottom, 1.25), fog: grey(t.fog, 1.3), tint: t.tint.map((v) => v * 0.94), stars: false, near: 12, far: 52 };
  if (weather === "fog") return { ...t, top: grey(t.top, 1.15), bottom: grey(t.bottom, 1.15), fog: grey(t.fog, 1.15), stars: false, near: 6, far: 40 };
  return t;
}
/** Rain or snow drawn over the finished picture. */
function bwFalling(cv, weather) {
  if (weather !== "rain" && weather !== "snow") return;
  const g = cv.getContext("2d"), n = Math.round((cv.width * cv.height) / (weather === "rain" ? 4200 : 5200)), k = cv.height / 1000;
  for (let i = 0; i < n; i++) {
    const x = bwHash(i, 1, 61) * cv.width, y = bwHash(i, 2, 61) * cv.height;
    if (weather === "rain") { g.strokeStyle = `rgba(210,222,255,${0.35 + bwHash(i, 3, 61) * 0.3})`; g.lineWidth = Math.max(1, 2 * k); g.beginPath(); g.moveTo(x, y); g.lineTo(x - 14 * k, y + 46 * k); g.stroke(); }
    else { g.fillStyle = `rgba(255,255,255,${0.6 + bwHash(i, 3, 61) * 0.4})`; const r = (2 + bwHash(i, 4, 61) * 4) * k; g.fillRect(x, y, r, r); }
  }
}
const BW_VIEWS = { front: "Front", side: "Side", high: "High up", path: "Along the path", wide: "Far back", low: "Low", close: "Close to the building", bird: "Bird's-eye" };
const BW_SHAPES = { vertical: ["Vertical 9:16", 1080, 1920], wide: ["Wide 16:9", 1920, 1080], square: ["Square", 1080, 1080] };

async function bwThree() { const lib = await PS3D.lib(await PS3D.fetchSrcs()); return lib.THREE; }

function bwSky(t, w, h) {
  const cv = document.createElement("canvas"); cv.width = 4; cv.height = 256;
  if (t.stars) { cv.width = 256; }
  const g = cv.getContext("2d"), grad = g.createLinearGradient(0, 0, 0, cv.height);
  grad.addColorStop(0, t.top); grad.addColorStop(0.75, t.bottom); grad.addColorStop(1, t.bottom);
  g.fillStyle = grad; g.fillRect(0, 0, cv.width, cv.height);
  if (t.stars) { for (let i = 0; i < 70; i++) { g.fillStyle = `rgba(255,255,255,${0.4 + bwHash(i, 1, 4) * 0.6})`; g.fillRect(Math.floor(bwHash(i, 2, 4) * 254), Math.floor(bwHash(i, 3, 4) * 150), 1 + (i % 5 === 0), 1 + (i % 5 === 0)); } g.fillStyle = "#f2f2e6"; g.fillRect(190, 24, 14, 14); }
  return cv;
}

function bwCamera(w, view, aspect) {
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

/** The land as a live three.js scene on a canvas (the picture, the viewer and the flight video all use it): {THREE, renderer, scene, camera, w (the land), t (the time's look), aim(cam), at(x, z) (ground height), dispose()}.
 *  spec: the land's recipe + {time, weather}; cam (for aim): {pos, look, fov} as bwCamera gives. */
async function bwScene(spec, canvas, width, height) {
  const THREE = await bwThree(), t = bwWeatherOf(BW_TIMES[spec.time] || BW_TIMES.noon, spec.weather), w = bwGenerate(spec);
  const { solid, water } = bwMeshVoxels(w, t.tint);
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(1); renderer.setSize(width, height, false);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const geos = [], geo = (m) => { const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(m.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(m.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(m.col, 3)); g.setIndex(m.idx); geos.push(g); return g; };
  const scene = new THREE.Scene(), sky = new THREE.CanvasTexture(bwSky(t)); sky.colorSpace = THREE.SRGBColorSpace; scene.background = sky;
  const fogFar = (view) => (t.far || 62) * (w.size / 40) * ({ bird: 2.4, high: 1.9, wide: 1.5 }[view] || 1);
  scene.fog = new THREE.Fog(new THREE.Color(t.fog), t.near || 24, fogFar(spec.view));
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true }), wmat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, transparent: true, opacity: 0.78, depthWrite: false });
  scene.add(new THREE.Mesh(geo(solid), mat)); if (water.idx.length) scene.add(new THREE.Mesh(geo(water), wmat));
  const camera = new THREE.PerspectiveCamera(60, width / height, 0.1, 400);
  const at = (x, z) => w.top[Math.max(0, Math.min(w.size - 1, Math.round(x))) * w.size + Math.max(0, Math.min(w.size - 1, Math.round(z)))];
  const S = {
    THREE, renderer, scene, camera, w, t, at, spec, aspect: width / height,
    resize(wd, ht) { renderer.setSize(wd, ht, false); camera.aspect = wd / ht; S.aspect = wd / ht; camera.updateProjectionMatrix(); },
    /** Put the camera there (never under the ground), looking there. A wide picture is shown with the same reach as a tall one: widen by the aspect. */
    aim(cam) {
      camera.fov = S.aspect > 1 ? cam.fov * 0.62 : cam.fov;
      camera.position.set(cam.pos[0], Math.max(cam.pos[1], at(cam.pos[0], cam.pos[2]) + (cam.free ? 1.6 : 3)), cam.pos[2]);
      camera.lookAt(cam.look[0], cam.look[1], cam.look[2]); camera.updateProjectionMatrix();
      scene.fog.far = fogFar(cam.far || spec.view);
    },
    draw() { renderer.render(scene, camera); },
    dispose() { geos.forEach((g) => g.dispose()); mat.dispose(); wmat.dispose(); tex.dispose(); sky.dispose(); renderer.dispose(); renderer.forceContextLoss(); },
  };
  return S;
}

/** The land seen from a camera: a canvas. spec: the land's recipe + {time, view}. */
async function bwRender(spec, width, height) {
  const canvas = document.createElement("canvas"), S = await bwScene(spec, canvas, width, height);
  const people = await bwPlaceModels(S, spec.models); people.forEach((p) => p.update(0.5, 0));   // (the models of the recipe, midway along their walk)
  S.aim(bwCamera(S.w, spec.view, width / height)); S.draw();
  const out = document.createElement("canvas"); out.width = width; out.height = height; out.getContext("2d").drawImage(canvas, 0, 0); bwFalling(out, spec.weather);
  S.dispose();
  return out;
}

const bwBlob = (cv) => new Promise((r) => cv.toBlob(r, "image/png"));

/** One prop drawn small (a canvas), from a corner above, for its card. */
async function bwThumb(prop, size = 220, angle = 36) {
  const THREE = await bwThree(), mesh = bwMeshProp(prop, [1, 1, 1], true);
  const canvas = document.createElement("canvas"); canvas.width = canvas.height = size;
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true, alpha: true });
  renderer.setPixelRatio(1); renderer.setSize(size, size, false); renderer.setClearColor(0x000000, 0);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(mesh.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(mesh.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(mesh.col, 3)); g.setIndex(mesh.idx);
  g.computeBoundingBox(); const bb = g.boundingBox, ctr = bb.getCenter(new THREE.Vector3()), r = bb.getSize(new THREE.Vector3()).length() / 2;
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, side: THREE.DoubleSide }), scene = new THREE.Scene(); scene.add(new THREE.Mesh(g, mat));
  const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 200), d = r / Math.sin((32 / 2) * Math.PI / 180) * 1.12;
  const az = (angle * Math.PI) / 180; camera.position.set(ctr.x + d * 0.8 * Math.sin(az), ctr.y + d * 0.42, ctr.z + d * 0.8 * Math.cos(az)); camera.lookAt(ctr);
  renderer.render(scene, camera);
  const out = document.createElement("canvas"); out.width = out.height = size; out.getContext("2d").drawImage(canvas, 0, 0);
  g.dispose(); mat.dispose(); tex.dispose(); renderer.dispose(); renderer.forceContextLoss();
  return out;
}
