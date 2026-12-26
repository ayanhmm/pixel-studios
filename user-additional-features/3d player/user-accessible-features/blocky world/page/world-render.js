// Blocky world: the drawing (2026-12-25). bwScene(spec, canvas, w, h) is the land as a live three.js scene (the shared world code, 3d player/page/worlds/,
// makes the picture, the walk around and the flights from it). bwThumb(prop) draws one prop. three.js is the 3D player's own (MIT); each draw
// makes a renderer and lets it go, so the page never holds many at once. Names start with bw.

/** The land as a live three.js scene on a canvas (the picture, the viewer and the flight video all use it): {THREE, renderer, scene, camera, w (the land), t (the time's look), aim(cam), at(x, z) (ground height), dispose()}.
 *  spec: the land's recipe + {time, weather}; cam (for aim): {pos, look, fov} as wdCamera gives. */
async function bwScene(spec, canvas, width, height) {
  const THREE = await wdThree(), t = wdWeatherOf(WD_TIMES[spec.time] || WD_TIMES.noon, spec.weather), w = bwGenerate(spec);
  const { solid, water } = bwMeshVoxels(w, t.tint);
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(1); renderer.setSize(width, height, false);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const geos = [], geo = (m) => { const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(m.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(m.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(m.col, 3)); g.setIndex(m.idx); geos.push(g); return g; };
  const scene = new THREE.Scene(), sky = new THREE.CanvasTexture(wdSky(t)); sky.colorSpace = THREE.SRGBColorSpace; scene.background = sky;
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true }), wmat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, transparent: true, opacity: 0.78, depthWrite: false });
  scene.add(new THREE.Mesh(geo(solid), mat)); if (water.idx.length) scene.add(new THREE.Mesh(geo(water), wmat));
  const camera = new THREE.PerspectiveCamera(60, width / height, 0.1, 400);
  const at = (x, z) => w.top[Math.max(0, Math.min(w.size - 1, Math.round(x))) * w.size + Math.max(0, Math.min(w.size - 1, Math.round(z)))];
  return wdStage({ THREE, renderer, scene, camera, w, t, spec, at, width, height, trash: [...geos, mat, wmat, tex, sky] });
}

/** One prop drawn small (a canvas), from a corner above, for its card. */
async function bwThumb(prop, size = 220, angle = 36) {
  const THREE = await wdThree(), mesh = bwMeshProp(prop, [1, 1, 1], true);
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
