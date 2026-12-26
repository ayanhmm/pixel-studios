// 3D worlds: soft light (2026-12-26, owner: "soft directional light as a lighting preset on the world"). A blocky land is painted flat (each face its own shade,
// no lights); with light: "soft" in its recipe it gets a sky's light, a sun and soft shadows, in the colours of its time of day. A land that has lights of its own is left alone. Names start with wd.
const WD_LIGHTS = { soft: "Soft sun and shadows", flat: "Flat, as painted" };
function wdSoftLight(S) {
  if (S.lit) return;
  const { THREE, scene, w, t, renderer, spec } = S, white = new THREE.Color("#ffffff"), sky = new THREE.Color(t.top).lerp(white, 0.65), tone = new THREE.Color(...t.tint).lerp(white, 0.35), night = spec.time === "night";
  const grey = { cloudy: 0.45, rain: 0.3, snow: 0.45, fog: 0.3 }[spec.weather] || 1, low = { dawn: 16, morning: 26, golden: 17, evening: 14 }[spec.time] || 36, c = w.size / 2, made = [];
  renderer.shadowMap.enabled = true; renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  scene.traverse((o) => {
    if (!o.isMesh) return;
    const m = o.material; o.material = new THREE.MeshLambertMaterial({ map: m.map, vertexColors: m.vertexColors, transparent: m.transparent, opacity: m.opacity, depthWrite: m.depthWrite });
    o.geometry.computeVertexNormals(); o.castShadow = !m.transparent; o.receiveShadow = true; made.push(o.material);
  });
  scene.add(new THREE.HemisphereLight(sky, new THREE.Color("#b9a88c"), (night ? 2.6 : 2.5) + (1 - grey) * 0.6));
  const sun = new THREE.DirectionalLight(tone, (night ? 1 : 1.9) * grey), R = w.size * 0.72;
  sun.position.set(c + 32, w.ground + low, c + 14); sun.target.position.set(c, w.ground, c); sun.castShadow = grey > 0.4;
  sun.shadow.mapSize.set(2048, 2048); sun.shadow.radius = 4; sun.shadow.bias = -0.0008; sun.shadow.normalBias = 0.05; sun.shadow.intensity = 0.7;
  Object.assign(sun.shadow.camera, { left: -R, right: R, top: R, bottom: -R, near: 0.5, far: 120 }); scene.add(sun, sun.target);
  S.lit = true; const gone = S.dispose; S.dispose = () => { made.forEach((m) => m.dispose()); sun.shadow.dispose(); gone(); };
}
