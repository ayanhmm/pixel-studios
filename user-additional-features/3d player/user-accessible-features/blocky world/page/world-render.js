// Blocky world: the picture (2026-12-25). bwRender(spec, w, h) draws the land from a camera angle, in a time of day, and gives back a canvas:
// saved as a picture it is a background for a scene. bwThumb(prop) draws one prop. three.js is the 3D player's own (MIT); each draw
// makes a renderer and lets it go, so the page never holds many at once. Names start with bw.

const BW_TIMES = {   // sky: top and horizon colours; tint: what the blocks are multiplied by; stars: night
  morning: { name: "Morning", top: "#79aee6", bottom: "#ffd9a8", tint: [1, 0.92, 0.84], fog: "#ffd9a8" },
  noon: { name: "Noon", top: "#4ea0ee", bottom: "#cde9ff", tint: [1, 1, 1], fog: "#cde9ff" },
  evening: { name: "Evening", top: "#3a3f96", bottom: "#ff8e50", tint: [1, 0.72, 0.62], fog: "#ff9a64" },
  night: { name: "Night", top: "#050a22", bottom: "#1d2c60", tint: [0.36, 0.44, 0.78], fog: "#1d2c60", stars: true },
};
const BW_VIEWS = { front: "Front", side: "Side", high: "High up", path: "Along the path" };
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
  const S = w.size, c = S / 2, y = w.ground + 1, near = S - 3;
  const sets = {
    front: { pos: [c, y + 3.4, near], look: [c, y + 3.2, c - 4], fov: 62 },
    side: { pos: [S - 3, y + 3.4, c + 4], look: [c - 4, y + 3, c + 4], fov: 62 },
    high: { pos: [c, y + 30, S + 8], look: [c, y, c - 2], fov: 50 },
    path: { pos: [c, y + 2.6, S - 1.5], look: [c, y + 4.6, c - 12], fov: 60 },
  };
  return sets[view] || sets.front;
}

/** The land seen from a camera: a canvas. spec: the land's recipe + {time, view}. */
async function bwRender(spec, width, height) {
  const THREE = await bwThree(), t = BW_TIMES[spec.time] || BW_TIMES.noon, w = bwGenerate(spec);
  const { solid, water } = bwMeshVoxels(w, t.tint);
  const canvas = document.createElement("canvas"); canvas.width = width; canvas.height = height;
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(1); renderer.setSize(width, height, false);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const geo = (m) => { const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(m.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(m.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(m.col, 3)); g.setIndex(m.idx); return g; };
  const scene = new THREE.Scene(), sky = new THREE.CanvasTexture(bwSky(t)); sky.colorSpace = THREE.SRGBColorSpace; scene.background = sky;
  scene.fog = new THREE.Fog(new THREE.Color(t.fog), 24, 62);
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true }), wmat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, transparent: true, opacity: 0.78, depthWrite: false });
  scene.add(new THREE.Mesh(geo(solid), mat)); if (water.idx.length) scene.add(new THREE.Mesh(geo(water), wmat));
  const cam = bwCamera(w, spec.view, width / height), camera = new THREE.PerspectiveCamera(cam.fov, width / height, 0.1, 120);
  // (a wide picture is shown with the same horizontal reach as a tall one is vertically: widen by the aspect)
  if (width > height) camera.fov = cam.fov * 0.62;
  const gy = (x, z) => w.top[Math.max(0, Math.min(w.size - 1, Math.round(x))) * w.size + Math.max(0, Math.min(w.size - 1, Math.round(z)))];
  camera.position.set(cam.pos[0], Math.max(cam.pos[1], gy(cam.pos[0], cam.pos[2]) + 3), cam.pos[2]);
  camera.lookAt(cam.look[0], cam.look[1], cam.look[2]); camera.updateProjectionMatrix();
  renderer.render(scene, camera);
  const out = document.createElement("canvas"); out.width = width; out.height = height; out.getContext("2d").drawImage(canvas, 0, 0);
  geo(solid).dispose(); mat.dispose(); wmat.dispose(); tex.dispose(); sky.dispose(); renderer.dispose(); renderer.forceContextLoss();
  return out;
}

const bwBlob = (cv) => new Promise((r) => cv.toBlob(r, "image/png"));

/** One prop drawn small (a canvas), from a corner above, for its card. */
async function bwThumb(prop, size = 220) {
  const THREE = await bwThree(), mesh = bwMeshProp(prop, [1, 1, 1], true);
  const canvas = document.createElement("canvas"); canvas.width = canvas.height = size;
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true, alpha: true });
  renderer.setPixelRatio(1); renderer.setSize(size, size, false); renderer.setClearColor(0x000000, 0);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(mesh.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(mesh.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(mesh.col, 3)); g.setIndex(mesh.idx);
  g.computeBoundingBox(); const bb = g.boundingBox, ctr = bb.getCenter(new THREE.Vector3()), r = bb.getSize(new THREE.Vector3()).length() / 2;
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, side: THREE.DoubleSide }), scene = new THREE.Scene(); scene.add(new THREE.Mesh(g, mat));
  const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 200), d = r / Math.sin((32 / 2) * Math.PI / 180) * 0.92;
  camera.position.set(ctr.x + d * 0.55, ctr.y + d * 0.4, ctr.z + d * 0.75); camera.lookAt(ctr);
  renderer.render(scene, camera);
  const out = document.createElement("canvas"); out.width = out.height = size; out.getContext("2d").drawImage(canvas, 0, 0);
  g.dispose(); mat.dispose(); tex.dispose(); renderer.dispose(); renderer.forceContextLoss();
  return out;
}
