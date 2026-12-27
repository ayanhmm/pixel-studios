// 3D worlds: what moves with the video's time (2026-12-27, owner: "trees, grass and flowers bend in the wind", "waves a boat can follow"). Wind, waves,
// a wobble and a bumpy ground. Every movement follows from the time and the land's seed alone: nothing is kept from one picture to the next, so a
// preview and a render show the same thing at the same moment. What stays still is worked out once; what moves is moved by the graphics card, with the
// same formulas as here (the waves are also worked out here, so a boat or a character can ride them). Every choice starts at none: then nothing is
// added and the picture is exactly as before. Names start with wd.
const WD_WIND = { none: "None", gentle: "A gentle breeze", strong: "Strong wind" };
const WD_WAVES = { still: "Still", gentle: "Gentle waves", stormy: "Stormy" };
const WD_GROUNDS = { smooth: "Smooth", bumpy: "Bumpy", rocky: "Rocky" };
const WD_WOBBLES = { none: "None", gentle: "Gentle", strong: "Strong" };
const WD_WIND_PUSH = { gentle: 0.14, strong: 0.38 }, WD_WOBBLE_BY = { gentle: 0.035, strong: 0.09 };

/** The shared noise (world-looks.js, wdHash and wdNoise) for the graphics card: the same numbers for the same corners. */
const WD_NOISE_GLSL = `
float wdHashG(int x, int y, int s) { uint h = uint(x) * 374761393u + uint(y) * 668265263u + uint(s) * 2147483647u; h = (h ^ (h >> 13u)) * 1274126177u; h = h ^ (h >> 16u); return float(h) / 4294967296.; }
float wdSmoothG(float t) { return t * t * (3. - 2. * t); }
float wdNoiseG(vec2 p, int s) { vec2 f = floor(p); int x = int(f.x), z = int(f.y); float a = wdSmoothG(p.x - f.x), b = wdSmoothG(p.y - f.y);
  return mix(mix(wdHashG(x, z, s), wdHashG(x + 1, z, s), a), mix(wdHashG(x, z + 1, s), wdHashG(x + 1, z + 1, s), a), b); }
float wdNoise3G(vec3 p, int s) { float f = floor(p.y), k = wdSmoothG(p.y - f); return mix(wdNoiseG(p.xz + f * 17.31, s), wdNoiseG(p.xz + (f + 1.) * 17.31, s), k); }
`;
/** The same 3D noise here: 0..1. */
function wdNoise3(x, y, z, s) { const f = Math.floor(y), k = wdSmooth(y - f); return wdMix(wdNoise(x + f * 17.31, z + f * 17.31, s), wdNoise(x + (f + 1) * 17.31, z + (f + 1) * 17.31, s), k); }

/** The waves of a sea: a few long rolling waves, each [x way, z way, how many to a unit (radians), how fast, how high, where it starts]. */
function wdWaveParts(kind, seed) {
  const big = { gentle: [0.07, 9, 0.45], stormy: [0.3, 20, 0.7] }[kind]; if (!big) return [];
  const [high, long, spread] = big, a0 = wdHash(seed | 0, 7, 61) * 6.28;
  return [0, 1, 2, 3].map((i) => { const a = a0 + (wdHash(seed | 0, i, 62) - 0.5) * 2 * spread, len = long / (1 + i * 0.6), k = 6.2832 / len;
    return [Math.cos(a), Math.sin(a), k, Math.sqrt(9.8 * k) * 0.55, high / (1 + i * 0.8), wdHash(seed | 0, i, 63) * 6.28].map((v) => Math.round(v * 1e6) / 1e6); });   // (rounded: the graphics card gets the very same numbers)
}
/** How high the water is above its level there at a moment, and how it slopes: [height, slope x, slope z]. */
function wdWaveAt(parts, x, z, t) {
  let h = 0, dx = 0, dz = 0;
  for (const [ax, az, k, w, a, ph] of parts) { const q = k * (ax * x + az * z) - w * t + ph; h += a * Math.sin(q); const c = a * k * Math.cos(q); dx += c * ax; dz += c * az; }
  return [h, dx, dz];
}
const wdWaveY = (kind, seed, x, z, t) => wdWaveAt(wdWaveParts(kind, seed), x, z, t)[0];
const wdF = (v) => v.toFixed(6);
/** The same waves for the graphics card: vec3 wdWave(vec2 where, float t). */
function wdWaveGLSL(parts) {
  const lines = parts.map(([ax, az, k, w, a, ph]) => `q = ${wdF(k)} * dot(vec2(${wdF(ax)}, ${wdF(az)}), p) - ${wdF(w)} * t + ${wdF(ph)}; o.x += ${wdF(a)} * sin(q); c = ${wdF(a)} * ${wdF(k)} * cos(q); o.y += c * ${wdF(ax)}; o.z += c * ${wdF(az)};`);
  return `vec3 wdWave(vec2 p, float t) { vec3 o = vec3(0.); float q, c; ${lines.join(" ")} return o; }`;
}

/** The way the wind blows in a land, as [x, z] (it comes from the seed). */
const wdWindWay = (seed) => { const a = wdHash(seed | 0, 3, 64) * 6.28; return [Math.cos(a), Math.sin(a)]; };

/** Moves a mesh's corners on the graphics card. U: its uniforms (shared, so one time moves them all); head: what the moving needs (functions, attributes);
 *  move: lines that change "transformed" (where a corner is); turn: lines that change "objectNormal". Its shadow moves the same way. */
function wdMoving(THREE, mesh, key, U, head, move, turn = "") {
  const patch = (m, withTurn) => {
    const was = m.onBeforeCompile;
    m.onBeforeCompile = (sh, r) => { was?.call(m, sh, r); Object.assign(sh.uniforms, U);
      let v = sh.vertexShader.replace("#include <begin_vertex>", "#include <begin_vertex>\n" + move);
      if (withTurn && turn) v = v.replace("#include <beginnormal_vertex>", "#include <beginnormal_vertex>\n" + turn);
      sh.vertexShader = head + "\n" + v; };
    wdKeyOn(m, key); m.needsUpdate = true;
  };
  for (const m of Array.isArray(mesh.material) ? mesh.material : [mesh.material]) patch(m, true);
  if (mesh.castShadow) { const d = new THREE.MeshDepthMaterial({ depthPacking: THREE.RGBADepthPacking }); patch(d, false); mesh.customDepthMaterial = d; }
  return mesh;
}
/** A material changed more than once (it moves and it is made of paper) is told apart by all its changes: each adds its key. */
/** A copy of a material that keeps what the changes above added (three.js's own copy leaves them out). */
function wdClone(m) { const n = m.clone(); if (m.onBeforeCompile) n.onBeforeCompile = m.onBeforeCompile; if (n.userData.wdKeys?.length) n.customProgramCacheKey = () => n.userData.wdKeys.join("|"); return n; }
function wdKeyOn(m, key) { const keys = (m.userData.wdKeys ||= []); if (!keys.includes(key)) keys.push(key); m.customProgramCacheKey = () => keys.join("|"); }
/** One clock for all of a land's moving things: {U (uniforms), at(t)}. */
function wdClock() { const U = { wdTime: { value: 0 } }; return { U, at(t) { U.wdTime.value = Number.isFinite(t) ? t : 0; } }; }

/** Trees, grass and flowers bend in the wind: each corner by its own amount ("sway": none at the foot, most at the tips), all of them the same way,
 *  in gusts that roll over the land. */
function wdWindy(THREE, mesh, kind, seed, clock) {
  const push = WD_WIND_PUSH[kind]; if (!push || !mesh.geometry.attributes.sway) return mesh;
  const [wx, wz] = wdWindWay(seed), U = { ...clock.U, wdWindWay: { value: new THREE.Vector2(wx, wz) }, wdWindPush: { value: push } };
  const head = `uniform float wdTime, wdWindPush; uniform vec2 wdWindWay; attribute float sway;${WD_NOISE_GLSL}`;
  const move = `if (sway > 0.) { float gust = wdNoiseG(transformed.xz * .07 - wdWindWay * wdTime * 1.3, 11), flick = sin(wdTime * 3.1 + transformed.x * .9 + transformed.z * .7) * .22;
    vec2 off = wdWindWay * wdWindPush * sway * (.35 + gust * .95 + flick); transformed.xz += off; transformed.y -= dot(off, off) * .3; }`;
  return wdMoving(THREE, mesh, "wd-wind", U, head, move);
}
/** (2026-12-28) The same wind for many copies of one plant (a three.js InstancedMesh, like a meadow's grass): each copy bends where it stands, by its own
 *  turn and size (its corners' "sway" are the plant's own). */
function wdWindyMany(THREE, mesh, kind, seed, clock) {
  const push = WD_WIND_PUSH[kind]; if (!push || !mesh.isInstancedMesh || !mesh.geometry.attributes.sway) return mesh;
  const [wx, wz] = wdWindWay(seed), U = { ...clock.U, wdWindWay: { value: new THREE.Vector2(wx, wz) }, wdWindPush: { value: push } };
  const head = `uniform float wdTime, wdWindPush; uniform vec2 wdWindWay; attribute float sway;${WD_NOISE_GLSL}`;
  const move = `if (sway > 0.) { vec2 at = (modelMatrix * instanceMatrix * vec4(0., 0., 0., 1.)).xz; float gust = wdNoiseG(at * .07 - wdWindWay * wdTime * 1.3, 11), flick = sin(wdTime * 3.1 + at.x * .9 + at.y * .7) * .22;
    vec2 off = wdWindWay * wdWindPush * sway * (.35 + gust * .95 + flick); transformed += inverse(mat3(instanceMatrix)) * vec3(off.x, -dot(off, off) * .3, off.y); }`;
  return wdMoving(THREE, mesh, "wd-wind-many", U, head, move);
}
/** Water that rolls: its sheet goes up and down with the waves and catches the light as it slopes. Things on it ride them: their corners have "ride", [x, z of their middle, 1]. */
function wdWavy(THREE, mesh, parts, clock, { sheet = true } = {}) {
  if (!parts.length) return mesh;
  const head = `uniform float wdTime;${sheet ? "" : " attribute vec3 ride;"} ${wdWaveGLSL(parts)}`;
  if (sheet) return wdMoving(THREE, mesh, "wd-waves-" + parts[0][5].toFixed(4), clock.U, head, "transformed.y += wdWave(position.xz, wdTime).x;",
    "vec3 wdWv = wdWave(position.xz, wdTime); objectNormal = normalize(objectNormal + vec3(-wdWv.y, 0., -wdWv.z));");
  if (!mesh.geometry.attributes.ride) return mesh;
  return wdMoving(THREE, mesh, "wd-ride-" + parts[0][5].toFixed(4), clock.U, head, "if (ride.z > 0.) { vec3 wv = wdWave(ride.xy, wdTime); transformed.y += wv.x; }");
}
/** A thing that wobbles like jelly from a moment on (start: seconds). by: WD_WOBBLE_BY; size: how big it is. */
function wdWobbly(THREE, mesh, kind, start, size, clock) {
  const by = WD_WOBBLE_BY[kind]; if (!by) return mesh;
  const U = { ...clock.U, wdWobFrom: { value: start || 0 }, wdWobBy: { value: by * Math.max(0.2, size) } };
  const head = `uniform float wdTime, wdWobFrom, wdWobBy;${WD_NOISE_GLSL}`;
  const move = `float wk = smoothstep(wdWobFrom, wdWobFrom + .4, wdTime); if (wk > 0.) { vec3 q = transformed * 1.7; float s = wdTime * 1.6;
    transformed += normal * wdWobBy * wk * ((wdNoise3G(q + vec3(s, 0., 0.), 5) - .5) * 1.6 + sin(s * 2.7 + transformed.y * 2.) * .35); }`;
  return wdMoving(THREE, mesh, "wd-wobble", U, head, move);
}
/** The heights a bumpy or rocky ground adds to a land there (0 when it is smooth). */
function wdGroundBumps(kind, x, z, seed) {
  if (kind === "bumpy") return (wdNoise(x / 2.4, z / 2.4, seed + 21) - 0.5) * 0.8 + (wdNoise(x / 1.2, z / 1.2, seed + 22) - 0.5) * 0.2;
  if (kind === "rocky") { const r = 1 - Math.abs(wdNoise(x / 3.2, z / 3.2, seed + 23) * 2 - 1); return r * r * 1.3 - 0.45 + (wdNoise(x / 1.1, z / 1.1, seed + 24) - 0.5) * 0.35; }
  return 0;
}

/** A smooth shape made rough (a prop, 3D words): its triangles split until they are smaller than the bumps, then every corner
 *  moved in or out by noise from where it is. A corner shared by two faces (a box's edge) moves the same way for both, so no
 *  gap opens. pos, nor: three numbers a corner; idx: three corners a triangle (null: every three corners are one). amount: how
 *  far a bump goes (in the shape's units), size: how wide one is. Gives {pos, nor, idx} (new arrays), or the same ones when
 *  amount is 0. Worked out once, from the shape and the seed only. */
const WD_ROUGH_MAX = 90000;
function wdRough(pos, nor, idx, amount, size, seed = 0, most = WD_ROUGH_MAX) {
  if (!(amount > 0) || !(size > 0)) return { pos, nor, idx };
  const key = (i, withNormal) => { let k = ""; for (let a = 0; a < 3; a++) k += Math.round(pos[i * 3 + a] * 1e4) + ","; if (withNormal) for (let a = 0; a < 3; a++) k += Math.round(nor[i * 3 + a] * 50) + ","; return k; };
  const P = [], N = [], at = new Map(), tris = [], count = idx ? idx.length : pos.length / 3;
  const corner = (i) => { const k = key(i, true); let v = at.get(k); if (v === undefined) { v = P.length / 3; at.set(k, v); P.push(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]); N.push(nor[i * 3], nor[i * 3 + 1], nor[i * 3 + 2]); } return v; };
  for (let t = 0; t < count; t++) tris.push(corner(idx ? idx[t] : t));
  const edge = (a, b) => Math.hypot(P[a * 3] - P[b * 3], P[a * 3 + 1] - P[b * 3 + 1], P[a * 3 + 2] - P[b * 3 + 2]);
  let list = tris;
  for (let round = 0; round < 8; round++) {
    let long = 0; for (let t = 0; t < list.length; t += 3) long = Math.max(long, edge(list[t], list[t + 1]), edge(list[t + 1], list[t + 2]), edge(list[t + 2], list[t]));
    if (long <= size * 0.5 || list.length / 3 * 4 > most) break;
    const mids = new Map(), mid = (a, b) => { const k = a < b ? a + "_" + b : b + "_" + a; let v = mids.get(k); if (v === undefined) { v = P.length / 3; mids.set(k, v);
      for (let c = 0; c < 3; c++) P.push((P[a * 3 + c] + P[b * 3 + c]) / 2); const n = [0, 1, 2].map((c) => N[a * 3 + c] + N[b * 3 + c]), l = Math.hypot(...n) || 1; N.push(n[0] / l, n[1] / l, n[2] / l); } return v; };
    const next = [];
    for (let t = 0; t < list.length; t += 3) { const [a, b, c] = [list[t], list[t + 1], list[t + 2]], ab = mid(a, b), bc = mid(b, c), ca = mid(c, a); next.push(a, ab, ca, ab, b, bc, ca, bc, c, ab, bc, ca); }
    list = next;
  }
  // one way out for each place (the faces that meet there, together), then the bump along it
  const ways = new Map(), placeOf = (v) => { let k = ""; for (let a = 0; a < 3; a++) k += Math.round(P[v * 3 + a] * 1e4) + ","; return k; }, places = [];
  for (let v = 0; v < P.length / 3; v++) { const k = placeOf(v); places.push(k); const w = ways.get(k) || [0, 0, 0]; for (let a = 0; a < 3; a++) w[a] += N[v * 3 + a]; ways.set(k, w); }
  const moved = new Map();
  for (let v = 0; v < P.length / 3; v++) {
    const k = places[v]; let d = moved.get(k);
    if (!d) { const w = ways.get(k), l = Math.hypot(...w) || 1, x = P[v * 3] / size, y = P[v * 3 + 1] / size, z = P[v * 3 + 2] / size;
      const h = (wdNoise3(x, y, z, seed + 31) - 0.5) * 1.6 + (wdNoise3(x * 2.3, y * 2.3, z * 2.3, seed + 32) - 0.5) * 0.5; d = w.map((c) => c / l * h * amount); moved.set(k, d); }
    for (let a = 0; a < 3; a++) P[v * 3 + a] += d[a];
  }
  const out = new Float32Array(P.length);
  for (let t = 0; t < list.length; t += 3) {
    const a = list[t] * 3, b = list[t + 1] * 3, c = list[t + 2] * 3, ux = P[b] - P[a], uy = P[b + 1] - P[a + 1], uz = P[b + 2] - P[a + 2], vx = P[c] - P[a], vy = P[c + 1] - P[a + 1], vz = P[c + 2] - P[a + 2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx; for (const k of [a, b, c]) { out[k] += nx; out[k + 1] += ny; out[k + 2] += nz; }
  }
  for (let i = 0; i < out.length; i += 3) { const l = Math.hypot(out[i], out[i + 1], out[i + 2]); if (l > 0) { out[i] /= l; out[i + 1] /= l; out[i + 2] /= l; } else { out[i] = N[i]; out[i + 1] = N[i + 1]; out[i + 2] = N[i + 2]; } }
  return { pos: Float32Array.from(P), nor: out, idx: Uint32Array.from(list) };
}
/** The Rough choice of a prop or of 3D words, as plain numbers: {amount, size} (both 0 when off). */
const WD_ROUGH_PARAMS = [
  { key: "rough", label: "Rough", type: "number", min: 0, max: 1, step: 0.05, def: 0 },
  { key: "bumps", label: "Bump size", type: "number", min: 0.02, max: 1, step: 0.01, def: 0.15 },
];
