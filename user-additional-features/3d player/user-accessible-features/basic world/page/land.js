// Basic world: the ground (2026-12-26). wbLand(spec) works out how high the land is anywhere (it goes on past its edges, to the horizon), its colours, the
// water and the flat places under the buildings. The same recipe and seed always give the same land. Heights: the water is at WB_SEA. Names start with wb.

const WB_SEA = 5.35;
/** The lands: ground colours (low, high), rock on steep places, how rough (amp), how thick the trees stand and which (plants.js: [tree, weight]…), ground plants' colour. */
const WB_BIOMES = {
  meadow: { name: "Meadow", ground: ["#7dbb4f", "#92c95d"], rock: "#8f8a7d", density: 0.05, trees: [["round", 4], ["pine", 1]] },
  forest: { name: "Forest", ground: ["#4f8a3c", "#639f47"], rock: "#77756a", density: 0.17, trees: [["pine", 3], ["round", 3], ["tall", 2]] },
  birch: { name: "Birch wood", ground: ["#7fb558", "#98c96a"], rock: "#97948a", density: 0.14, trees: [["birch", 5], ["round", 1]] },
  autumn: { name: "Autumn wood", ground: ["#a89a4a", "#bda652"], rock: "#8a8072", density: 0.13, trees: [["amber", 4], ["russet", 3], ["pine", 1]] },
  blossom: { name: "Blossom garden", ground: ["#86c063", "#a0d077"], rock: "#a39d96", density: 0.09, trees: [["blossom", 5], ["round", 1]] },
  beach: { name: "Tropical beach", ground: ["#f0dca4", "#7fbf5a"], rock: "#a89c84", density: 0.06, sandy: 1.6, trees: [["palm", 1]] },
  desert: { name: "Desert", ground: ["#e2bd78", "#efd08e"], rock: "#c08a55", density: 0.025, sandy: 9, dunes: true, trees: [["cactus", 4], ["palm", 1]] },
  canyon: { name: "Red canyon", ground: ["#c9764a", "#d98b58"], rock: "#a9512f", density: 0.014, amp: 1.7, steps: 2.4, sandy: 9, trees: [["cactus", 3], ["dead", 2]] },
  savanna: { name: "Savanna", ground: ["#c9b055", "#d8c169"], rock: "#a28d62", density: 0.03, trees: [["acacia", 5]] },
  snow: { name: "Snow", ground: ["#e6eef6", "#f8fbff"], rock: "#8d99a8", density: 0.07, ice: true, trees: [["snowpine", 5]] },
  mountains: { name: "Mountains", ground: ["#6d9a4b", "#82ac58"], rock: "#83817c", density: 0.07, amp: 2, peaks: true, trees: [["pine", 5]] },
  volcanic: { name: "Volcanic", ground: ["#4a4346", "#5b5154"], rock: "#322c30", density: 0.03, amp: 1.5, lava: true, sandy: 0.2, trees: [["dead", 1]] },
};
const WB_WATERS = { none: "None", river: "River", lake: "Lake", sea: "Sea behind", island: "Island" };
const WB_SIZES = { 32: "Small", 40: "Medium", 56: "Large" };

function wbLand(spec) {
  const S = [32, 40, 56].includes(Number(spec.size)) ? Number(spec.size) : 40, seed = (spec.seed | 0) || 1, biome = WB_BIOMES[spec.biome] ? spec.biome : "meadow", B = WB_BIOMES[biome];
  const c = S / 2, hills = spec.hills ?? 0.5, water = WB_WATERS[spec.water] ? spec.water : "none", GROUND = 7, pads = [], bumps = WD_GROUNDS[spec.ground] && spec.ground !== "smooth" ? spec.ground : "";
  const riverX = (z) => c + 11 + Math.sin(z / 6 + seed) * 2.6, soft = (v) => wdSmooth(Math.max(0, Math.min(1, v)));
  const raw = (x, z) => {
    const out = Math.max(0, Math.max(-x, x - S, -z, z - S)), clear = soft((Math.hypot(x - c, z - (c + 4)) - 5) / 9);   // a flat open place in the middle, for the characters
    let h = GROUND + (wdFbm(x + 300, z + 300, seed) - 0.5) * 2 * hills * 9 * (B.amp || 1) * clear;
    if (B.dunes) h += Math.abs(Math.sin(x / 7 + z / 11 + seed)) * 1.6 * hills * clear;
    h += soft(out / 30) * wdNoise(x / 13 + 90, z / 13 + 90, seed + 5) * (B.peaks ? 30 : 9) * (0.4 + hills);   // the land rises toward the horizon
    if (B.peaks) h += soft((c - 8 - z) / 14) * wdNoise(x / 8 + 40, z / 8 + 40, seed + 7) * 9 * hills;
    if (B.steps) { const k = h / B.steps, f = Math.floor(k); h = (f + soft((k - f - 0.35) / 0.3)) * B.steps; }
    if (bumps) h += wdGroundBumps(bumps, x, z, seed) * (0.45 + 0.55 * clear);   // a bumpy or rocky ground (world-motion.js); gentler where the characters stand
    if (water === "river") h = wdMix(h, WB_SEA - 1.5, soft((3.8 - Math.abs(x - riverX(z))) / 2.6));
    if (water === "lake") h = wdMix(h, WB_SEA - 2, soft((8 - Math.hypot(x - (c + 12), (z - (c + 1)) * 1.15)) / 4));
    if (water === "sea") h = wdMix(h, WB_SEA - 4, soft((S * 0.27 - z) / (S * 0.13)));
    if (water === "island") h = wdMix(h, WB_SEA - 4, soft((Math.hypot(x - c, z - c) - S * 0.34) / (S * 0.16)));
    return h;
  };
  const height = (x, z) => {
    let h = raw(x, z);
    for (const p of pads) { const d = Math.max(Math.abs(x - p.x) - p.rx, Math.abs(z - p.z) - p.rz, 0); if (d < 3) h = wdMix(p.h, h, soft(d / 3)); }
    return h;
  };
  return { S, seed, B, biome, c, water, pads, height, wet: water !== "none",
    /** Flat ground under a building; answers its height. */
    level(x, z, rx, rz) { const h = Math.max(WB_SEA + 0.7, raw(x, z)); pads.push({ x, z, rx, rz, h }); return h; } };
}

/** The ground as a mesh: fine inside the land, coarse beyond it. path(x, z): 0..1, how much of a path is there. */
function wbGround(THREE, L, path) {
  const { S, B, seed } = L, line = []; let at = -72;
  while (at < S + 72) { line.push(at); at += at < -14 || at >= S + 14 ? 4 : at < 0 || at >= S ? 1 : 0.5; } line.push(at);
  const n = line.length, pos = new Float32Array(n * n * 3), col = new Float32Array(n * n * 3), idx = [], C = (h) => new THREE.Color(h), low = C(B.ground[0]), high = C(B.ground[1]), rock = C(B.rock), sand = C(B.lava ? "#2b2528" : "#ead9a6"), way = C(B.sandy > 1 ? "#cfae74" : L.biome === "snow" ? "#cdd6e0" : "#b99a68"), snow = C("#f6f9ff"), k = new THREE.Color();
  for (let i = 0; i < n; i++) for (let j = 0; j < n; j++) {
    const x = line[i], z = line[j], h = L.height(x, z), o = (i * n + j) * 3, e = 0.6, slope = Math.hypot(L.height(x + e, z) - h, L.height(x, z + e) - h) / e;
    k.copy(low).lerp(high, wdNoise(x / 5 + 50, z / 5 + 50, seed + 3));
    if (B.sandy === 1.6) k.copy(low).lerp(high, wdSmooth(Math.max(0, Math.min(1, (h - 7.4) / 1.2))));   // (a beach: sand below, green above)
    k.lerp(rock, wdSmooth(Math.max(0, Math.min(1, (slope - 0.75) / 0.6))));
    if (B.peaks && h > 13) k.lerp(snow, wdSmooth(Math.min(1, (h - 13 - wdNoise(x / 3, z / 3, seed) * 2) / 2 > 0 ? (h - 13) / 3 : 0)));
    if (L.wet && !B.ice) k.lerp(sand, wdSmooth(Math.max(0, Math.min(1, (WB_SEA + 0.75 - h) / 0.5))));
    k.lerp(way, path(x, z) * 0.9);
    k.multiplyScalar(0.95 + wdHash(Math.round(x * 2), Math.round(z * 2), 21) * 0.1);
    pos[o] = x; pos[o + 1] = h; pos[o + 2] = z; col[o] = k.r; col[o + 1] = k.g; col[o + 2] = k.b;
    if (i < n - 1 && j < n - 1) { const a = i * n + j, b = a + n; idx.push(a, a + 1, b, a + 1, b + 1, b); }
  }
  const g = new THREE.BufferGeometry(); g.setAttribute("position", new THREE.BufferAttribute(pos, 3)); g.setAttribute("color", new THREE.BufferAttribute(col, 3)); g.setIndex(idx); g.computeVertexNormals();
  const mesh = new THREE.Mesh(g, new THREE.MeshLambertMaterial({ vertexColors: true })); mesh.receiveShadow = true;
  return mesh;
}
/** The water: one flat sheet with light ripples (ice in the snow, lava in a volcanic land). */
function wbWater(THREE, L) {
  const size = L.S + 144, g = new THREE.PlaneGeometry(size, size, 90, 90).rotateX(-Math.PI / 2).translate(L.c, WB_SEA, L.c), nor = g.attributes.normal, p = g.attributes.position;
  for (let i = 0; i < p.count; i++) { const a = wdHash(i, 1, 31) - 0.5, b = wdHash(i, 2, 31) - 0.5, v = new THREE.Vector3(a * 0.22, 1, b * 0.22).normalize(); nor.setXYZ(i, v.x, v.y, v.z); }
  const mat = L.B.lava ? new THREE.MeshBasicMaterial({ color: "#ff6a1c" }) : L.B.ice ? new THREE.MeshPhongMaterial({ color: "#b9dcf0", shininess: 90, specular: "#ffffff" })
    : new THREE.MeshPhongMaterial({ color: L.biome === "beach" ? "#2fb8c4" : "#3a86b8", transparent: true, opacity: 0.8, shininess: 70, specular: "#9fc6dd", depthWrite: false });
  const mesh = new THREE.Mesh(g, mat); mesh.receiveShadow = !L.B.lava; return mesh;
}
