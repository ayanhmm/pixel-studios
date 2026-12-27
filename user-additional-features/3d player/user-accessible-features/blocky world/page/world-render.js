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
  const land = new THREE.Mesh(geo(solid), mat), sea = water.idx.length ? new THREE.Mesh(geo(water), wmat) : null; scene.add(land); if (sea) scene.add(sea);
  // what moves (world-motion.js): the leaves in the wind (by whole blocks, so they never come apart) and the water's top with the waves, half as high
  const clock = wdClock(), seed = (spec.seed | 0) || 1, windy = WD_WIND_PUSH[spec.wind] && solid.leaves.length, waves = wdWaveParts(spec.waves, seed).map(([a, b, k, f, h, p]) => [a, b, k, f, h * 0.5, p]);
  if (windy) { const k = new Float32Array(solid.pos.length / 3); for (const i of solid.leaves) k.fill(0.45, i, i + 4); land.geometry.setAttribute("sway", new THREE.BufferAttribute(k, 1)); }
  const camera = new THREE.PerspectiveCamera(60, width / height, 0.1, 400);
  const at = (x, z) => w.top[Math.max(0, Math.min(w.size - 1, Math.round(x))) * w.size + Math.max(0, Math.min(w.size - 1, Math.round(z)))];
  const S = wdStage({ THREE, renderer, scene, camera, w, t, spec, at, width, height, trash: [...geos, mat, wmat, tex, sky] });
  S.floor = bwFloor(w); S.stepped = true; S.time = clock.at; S.waves = (x, z, t) => wdWaveAt(waves, x, z, t)[0]; S.sunAt = [w.size / 2 - 60, w.ground + 70, w.size / 2 - 160];
  if (spec.light === "soft") wdSoftLight(S);
  if (windy) wdWindy(THREE, land, spec.wind, seed, clock); if (sea) wdWavy(THREE, sea, waves, clock);   // (after the light: it makes new materials)
  if (land.customDepthMaterial) S.trash.push(land.customDepthMaterial);
  return S;
}

/** The ground characters stand on (3D scenes): floor(x, z) → its height, or null where a tree, a wall, a fence or water is in the way. (at() above is the highest block, a treetop too.) */
function bwFloor(w) {
  const S = w.size, H = w.height, solid = (x, y, z) => y < H && w.vox[w.at(x, y, z)] !== 0, taken = new Uint8Array(S * S);
  for (const { ext: [x0, y0, z0, x1, y1, z1] } of w.boxes) {   // thin parts: a fence, a post, a table; not a flower
    if (y1 - y0 < 12) continue;
    for (let x = Math.floor(x0 / 16); x <= Math.floor((x1 - 0.01) / 16); x++) for (let z = Math.floor(z0 / 16); z <= Math.floor((z1 - 0.01) / 16); z++) if (x >= 0 && z >= 0 && x < S && z < S && y0 / 16 < w.hh[x * S + z] + 2.8 && y1 / 16 > w.hh[x * S + z] + 1.3) taken[x * S + z] = 1;
  }
  return (px, pz) => {
    const x = Math.max(0, Math.min(S - 1, Math.floor(px))), z = Math.max(0, Math.min(S - 1, Math.floor(pz))), h = w.hh[x * S + z]; if (taken[x * S + z]) return null;
    const y = solid(x, h + 1, z) && w.vox[w.at(x, h + 1, z)] !== BW.water ? h + 1 : h;   // (one block up: a doorstep, a floor)
    return solid(x, y + 1, z) || solid(x, y + 2, z) ? null : y + 1;
  };
}

const BW_CORNER = { yaw: -36, lift: 28, roll: 0 };   // how a small picture of a prop looks at it: from a corner above
/** One prop drawn small (a canvas), for its card and the makers' previews. view: {yaw, lift, roll} in degrees (turned, seen from above, leaned to the right). */
async function bwThumb(prop, size = 220, view = BW_CORNER) {
  const THREE = await wdThree(), mesh = bwMeshProp(prop, [1, 1, 1], true);
  const canvas = document.createElement("canvas"); canvas.width = canvas.height = size;
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, preserveDrawingBuffer: true, alpha: true });
  renderer.setPixelRatio(1); renderer.setSize(size, size, false); renderer.setClearColor(0x000000, 0);
  const tex = new THREE.CanvasTexture(bwAtlas()); tex.magFilter = tex.minFilter = THREE.NearestFilter; tex.colorSpace = THREE.SRGBColorSpace; tex.generateMipmaps = false; tex.flipY = false;   // (picture coordinates run down, as in a .glb)
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.Float32BufferAttribute(mesh.pos, 3)); g.setAttribute("uv", new THREE.Float32BufferAttribute(mesh.uv, 2)); g.setAttribute("color", new THREE.Float32BufferAttribute(mesh.col, 3)); g.setIndex(mesh.idx);
  g.computeBoundingBox(); const bb = g.boundingBox, ctr = bb.getCenter(new THREE.Vector3()), r = bb.getSize(new THREE.Vector3()).length() / 2;
  const mat = new THREE.MeshBasicMaterial({ map: tex, vertexColors: true, side: THREE.DoubleSide }), scene = new THREE.Scene(); scene.add(new THREE.Mesh(g, mat));
  const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 200), d = r / Math.sin((32 / 2) * Math.PI / 180) * 1.12;
  const [az, up, over] = [-view.yaw, view.lift, view.roll].map((v) => v * Math.PI / 180), far = d * 0.904;
  camera.up.set(-Math.sin(up) * Math.sin(az), Math.cos(up), -Math.sin(up) * Math.cos(az));   // (its own up, so straight from above works too)
  camera.position.set(ctr.x + far * Math.cos(up) * Math.sin(az), ctr.y + far * Math.sin(up), ctr.z + far * Math.cos(up) * Math.cos(az)); camera.lookAt(ctr); camera.rotateZ(over);
  renderer.render(scene, camera);
  const out = document.createElement("canvas"); out.width = out.height = size; out.getContext("2d").drawImage(canvas, 0, 0);
  g.dispose(); mat.dispose(); tex.dispose(); renderer.dispose(); renderer.forceContextLoss();
  return out;
}
