// 3D scenes: effects in the land (2026-12-26): fire, smoke, dust, sparkles, confetti, petals… Little pictures that always face the camera, all in one draw. Where each one is follows from its number and the
// time alone, so a preview and a render are the same picture. No link to the page: it also runs inside a scene being rendered. Names start with st3.
//
// How each one behaves. n: how many; life: seconds each lasts; once: they all start together; wide: narrower than tall; add: it shines (adds to what is behind); from(r): where it starts round the spot, in blocks; way(r, u, s): where it has
// got to after a share u (0..1) of its life, s seconds; size(u), see(u) (how clear, 0..1), tone(r, u): its colour; mark: its picture. r(k): one of its own fixed numbers, 0..1.
const ST3_RING = (r, far) => { const a = r(1) * Math.PI * 2, d = Math.sqrt(r(2)) * far; return [Math.cos(a) * d, 0, Math.sin(a) * d]; };
const ST3_KINDS = {
  fire: { n: 64, life: 0.85, light: "#ff9a40", wide: 0.62, from: (r) => ST3_RING(r, 0.4), way: (r, u, s) => { const a = r(1) * Math.PI * 2, d = Math.sqrt(r(2)) * 0.4; return [-Math.cos(a) * d * u * 0.8 + Math.sin(s * 8 + r(3) * 9) * 0.05, 0.22 + u * (0.5 + r(4) * 0.8) * (1.5 - d * 2), -Math.sin(a) * d * u * 0.8]; }, size: (u) => 0.7 * (1 - u * 0.72), see: (u) => Math.min(1, u * 9) * Math.min(1, (1 - u) * 2.4) * 0.8, tone: (r, u) => { const hot = u + Math.sqrt(r(2)) * 0.45; return hot < 0.42 ? "#ffe58a" : hot < 0.68 ? "#ffb52e" : hot < 0.95 ? "#ff7a1a" : "#d93a12"; }, mark: "flame" },
  smoke: { n: 34, life: 3.4, from: (r) => ST3_RING(r, 0.3), way: (r, u) => [(r(3) - 0.35) * 1.5 * u, u * 3.6, (r(4) - 0.5) * u], size: (u) => 0.55 + u * 1.5, see: (u) => Math.min(1, u * 5) * (1 - u) * 0.5, tone: (r) => (r(5) < 0.5 ? "#8d8f96" : "#6d6f77"), mark: "soft" },
  dust: { n: 40, life: 1.3, from: (r) => ST3_RING(r, 0.35), way: (r, u) => { const a = r(1) * Math.PI * 2, d = 1.7 * (1 - (1 - u) ** 2) * (0.5 + r(3) * 0.5); return [Math.cos(a) * d, 0.12 + 0.5 * r(4) * u, Math.sin(a) * d]; }, size: (u) => 0.5 + u * 0.7, see: (u) => (1 - u) * 0.5, tone: () => "#cbb691", mark: "soft" },
  sparkles: { n: 34, life: 1.5, add: true, from: (r) => { const p = ST3_RING(r, 0.95); return [p[0], r(5) * 2.1, p[2]]; }, way: (r, u) => [0, u * 0.5, 0], size: (u) => 0.34 * Math.sin(u * Math.PI), see: (u) => Math.sin(u * Math.PI), tone: (r) => ["#fff3b0", "#ffd75e", "#ffffff"][Math.floor(r(6) * 3)], mark: "star" },
  burst: { n: 70, life: 0.9, once: true, add: true, from: () => [0, 0.9, 0], way: (r, u) => { const a = r(1) * Math.PI * 2, e = (r(2) - 0.35) * Math.PI * 0.8, d = 2.6 * (1 - (1 - u) ** 3) * (0.35 + r(3) * 0.65); return [Math.cos(a) * Math.cos(e) * d, Math.sin(e) * d - u * u * 0.5, Math.sin(a) * Math.cos(e) * d]; }, size: (u) => 0.75 * (1 - u) + 0.08, see: (u) => 1 - u, tone: (r, u) => (u < 0.25 ? "#fff6d5" : r(6) < 0.5 ? "#ffb84a" : "#ff7ad0"), mark: "soft" },
  confetti: { n: 150, life: 3.6, once: true, from: () => [0, 0.6, 0], way: (r, u, s) => { const a = r(1) * Math.PI * 2, v = 0.8 + r(2) * 1.6, up = 6 + r(3) * 3.2, out = v * (1 - Math.exp(-s * 1.4)); return [Math.cos(a) * out + Math.sin(s * 3 + r(4) * 9) * 0.12, Math.max(-0.55, up * (1 - Math.exp(-s * 2.2)) / 2.2 - 0.95 * s), Math.sin(a) * out]; }, size: () => 0.15, see: (u) => Math.min(1, (1 - u) * 6), tone: (r) => ["#ff4d6d", "#ffd166", "#06d6a0", "#4da3ff", "#c77dff"][Math.floor(r(6) * 5)], mark: "card", flutter: true },
  petals: { n: 80, life: 4.6, from: (r) => { const p = ST3_RING(r, 3.4); return [p[0], 5.2, p[2]]; }, way: (r, u, s) => [Math.sin(s * 1.5 + r(4) * 9) * 0.45, -5.2 * u, Math.cos(s * 1.2 + r(5) * 9) * 0.3], size: () => 0.19, see: (u) => Math.min(1, u * 8, (1 - u) * 8), tone: (r) => ["#ff8fab", "#ffb3c6", "#ffa62b", "#fb6f92"][Math.floor(r(6) * 4)], mark: "leaf", flutter: true },
  leaves: { n: 46, life: 5, from: (r) => { const p = ST3_RING(r, 3.6); return [p[0], 5, p[2]]; }, way: (r, u, s) => [Math.sin(s * 1.1 + r(4) * 9) * 0.8 + u * 1.4, -5 * u, Math.cos(s + r(5) * 9) * 0.5], size: () => 0.26, see: (u) => Math.min(1, u * 8, (1 - u) * 8), tone: (r) => ["#c8553d", "#e09f3e", "#a7752d", "#7f9b3c"][Math.floor(r(6) * 4)], mark: "leaf", flutter: true },
  fireflies: { n: 26, life: 3.8, add: true, from: (r) => { const p = ST3_RING(r, 3.4); return [p[0], 0.4 + r(5) * 2.3, p[2]]; }, way: (r, u, s) => [Math.sin(s * 0.9 + r(3) * 9) * 0.7, Math.sin(s * 1.3 + r(4) * 9) * 0.35, Math.cos(s * 0.8 + r(6) * 9) * 0.7], size: () => 0.2, see: (u) => Math.max(0, Math.sin(u * Math.PI * 3)) * Math.sin(u * Math.PI), tone: () => "#e6ff7a", mark: "soft" },
  hearts: { n: 12, life: 2, from: (r) => { const p = ST3_RING(r, 0.55); return [p[0], 1.8, p[2]]; }, way: (r, u, s) => [Math.sin(s * 3 + r(3) * 9) * 0.14, u * 1.5, 0], size: (u) => 0.4 * Math.min(1, u * 5), see: (u) => Math.min(1, (1 - u) * 3), tone: (r) => (r(6) < 0.5 ? "#ff4d6d" : "#ff85a1"), mark: "heart" },
};
function st3Mark(kind) {
  const cv = document.createElement("canvas"), g = cv.getContext("2d"); cv.width = cv.height = 64; g.fillStyle = "#fff"; g.translate(32, 32);
  if (kind === "soft") { const f = g.createRadialGradient(0, 0, 0, 0, 0, 31); f.addColorStop(0, "rgba(255,255,255,1)"); f.addColorStop(0.35, "rgba(255,255,255,.75)"); f.addColorStop(1, "rgba(255,255,255,0)"); g.fillStyle = f; g.fillRect(-32, -32, 64, 64); }
  else if (kind === "flame") { for (let i = 0; i < 7; i++) { const k = 1 - i * 0.12; g.globalAlpha = 0.22 + i * 0.09; g.beginPath(); g.moveTo(0, 6 - 36 * k); g.bezierCurveTo(6 * k, 6 - 18 * k, 24 * k, 4 - 4 * k, 20 * k, 6 + 10 * k); g.bezierCurveTo(16 * k, 6 + 26 * k, -16 * k, 6 + 26 * k, -20 * k, 6 + 10 * k); g.bezierCurveTo(-24 * k, 4 - 4 * k, -6 * k, 6 - 18 * k, 0, 6 - 36 * k); g.fill(); } }
  else if (kind === "card") g.fillRect(-28, -18, 56, 36);
  else if (kind === "leaf") { g.beginPath(); g.moveTo(0, -29); g.quadraticCurveTo(25, -4, 0, 29); g.quadraticCurveTo(-25, -4, 0, -29); g.fill(); }
  else if (kind === "heart") { g.beginPath(); g.moveTo(0, 25); g.bezierCurveTo(-46, -6, -18, -36, 0, -12); g.bezierCurveTo(18, -36, 46, -6, 0, 25); g.fill(); }
  else { g.beginPath(); for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4, d = i % 2 ? 6 : 30; g.lineTo(Math.sin(a) * d, -Math.cos(a) * d); } g.fill(); }
  return cv;
}
/** One moment of an effect, as numbers (no drawing): [{x, y, z, size, see, tone, spin, wide}]. e: {kind, t0, t1, size, seed}; where(t): the spot it comes from. */
function st3Bits(e, t, where) {
  const K = ST3_KINDS[e.kind], out = []; if (!K || t < e.t0) return out;
  for (let i = 0; i < K.n; i++) {
    const wait = (K.once ? 0.12 : K.life) * wdHash(i, 0, e.seed), turn = K.once ? 0 : Math.floor((t - e.t0 - wait) / K.life), born = e.t0 + wait + turn * K.life, s = t - born, u = s / K.life; if (turn < 0 || u < 0 || u >= 1 || born > e.t1) continue;
    const r = (k) => wdHash(i, k + turn * 13, e.seed), spot = where(born); if (!spot) continue; const a = K.from(r), b = K.way(r, u, s), k = e.size;
    out.push({ x: spot[0] + (a[0] + b[0]) * k, y: spot[1] + (a[1] + b[1]) * k + 0.05, z: spot[2] + (a[2] + b[2]) * k, size: Math.max(0, K.size(u)) * k, see: Math.max(0, Math.min(1, K.see(u))), tone: K.tone(r, u), spin: K.flutter ? r(7) * 6.3 + s * (r(8) - 0.5) * 5 : 0, wide: K.flutter ? Math.cos(s * (3 + r(9) * 4) + r(10) * 6) : K.wide || 1 });
  }
  return out;
}
/** The effects of a scene, in its land. list: st3Play's effects, each with t0 and t1; where(e, t): the spot one comes from. → {show(t, camera)}. */
function st3Effects(S, list, where) {
  const { THREE } = S, marks = {}, made = [], tones = new Map(), tone = (c) => { if (!tones.has(c)) { const q = new THREE.Color(c); tones.set(c, [q.r, q.g, q.b]); } return tones.get(c); };
  for (const e of list) {
    const K = ST3_KINDS[e.kind]; if (!K) continue; const g = new THREE.InstancedBufferGeometry(), quad = new THREE.PlaneGeometry(1, 1), room = (k) => { const a = new THREE.InstancedBufferAttribute(new Float32Array(K.n * k), k); a.setUsage(THREE.DynamicDrawUsage); return a; };
    g.index = quad.index; g.setAttribute("position", quad.attributes.position); g.setAttribute("uv", quad.attributes.uv); const spot = room(4), look = room(4), way = room(2); g.setAttribute("spot", spot); g.setAttribute("look", look); g.setAttribute("way", way);
    const map = marks[K.mark] ||= Object.assign(new THREE.CanvasTexture(st3Mark(K.mark)), { colorSpace: THREE.NoColorSpace });
    const m = new THREE.ShaderMaterial({ uniforms: { map: { value: map } }, transparent: true, depthWrite: false, blending: K.add ? THREE.AdditiveBlending : THREE.NormalBlending, side: THREE.DoubleSide,
      vertexShader: "attribute vec4 spot; attribute vec4 look; attribute vec2 way; varying vec2 at; varying vec4 tone; void main() { at = uv; tone = look; vec2 p = position.xy * spot.w * vec2(way.y, 1.); float c = cos(way.x), s = sin(way.x); vec4 v = viewMatrix * vec4(spot.xyz, 1.); v.xy += vec2(p.x * c - p.y * s, p.x * s + p.y * c); gl_Position = projectionMatrix * v; }",
      fragmentShader: "uniform sampler2D map; varying vec2 at; varying vec4 tone; void main() { float a = texture2D(map, at).a * tone.a; if (a < .01) discard; gl_FragColor = vec4(tone.rgb, a);\n#include <colorspace_fragment>\n}" });
    const mesh = new THREE.Mesh(g, m); mesh.frustumCulled = false; mesh.renderOrder = 5; S.scene.add(mesh); S.trash?.push(g, quad, m, map);
    const lamp = K.light && S.lit ? new THREE.PointLight(K.light, 0, 14, 1.6) : null; if (lamp) S.scene.add(lamp); made.push({ e, mesh, g, spot, look, way, lamp });
  }
  return { roots: made.map((x) => x.mesh), show(t, camera) {
    for (const { e, mesh, g, spot, look, way, lamp } of made) {
      const bits = st3Bits(e, t, (at) => where(e, at)); mesh.visible = !!bits.length; g.instanceCount = bits.length;
      if (!ST3_KINDS[e.kind].add) { const { x, y, z } = camera.position; bits.forEach((b) => { b.far = (b.x - x) ** 2 + (b.y - y) ** 2 + (b.z - z) ** 2; }); bits.sort((a, b) => b.far - a.far); }   // (see-through ones from the back to the front)
      bits.forEach((b, i) => { spot.setXYZW(i, b.x, b.y, b.z, b.size); look.setXYZW(i, ...tone(b.tone), b.see); way.setXY(i, b.spin, Math.abs(b.wide) < 0.12 ? 0.12 : b.wide); }); spot.needsUpdate = look.needsUpdate = way.needsUpdate = true;
      if (lamp) { const p = bits.length && where(e, t); lamp.intensity = p ? 9 * e.size * Math.min(1, bits.length / 40) * (0.85 + 0.15 * Math.sin(t * 17) * Math.sin(t * 7.3)) : 0; if (p) lamp.position.set(p[0], p[1] + 1.1 * e.size, p[2]); }
    }
  } };
}
