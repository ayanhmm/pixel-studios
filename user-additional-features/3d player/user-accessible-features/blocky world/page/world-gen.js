// Blocky world: making the land (2026-12-25; wider the same day, owner: "a lot of things can be made"). bwGenerate(spec) → {size, height, vox (block
// ids), top (height of each column), boxes (thin parts, in pixels), ground (height at the middle), hx, hz (where the main building stands)}.
// The same recipe and seed always give the same land. spec: {seed, size (32|40|56), biome, hills 0..1, trees 0..1, water: none|river|lake|sea|island,
// centre: house|village|castle|…, path, clouds, scatter: {flowers: 0..3, rocks: 0..3, …}}. The buildings and things are the props' recipes
// (world-props*.js), put on the land by world-structures.js. Names start with bw.

const BW_HEIGHT = 44, BW_SEA = 5;
function bwRandom(seed) { let a = seed >>> 0; return () => { a = (a + 0x6d2b79f5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
const bwSmooth = (t) => t * t * (3 - 2 * t);
function bwNoise(x, z, s) {   // smooth value noise, 0..1
  const x0 = Math.floor(x), z0 = Math.floor(z), fx = bwSmooth(x - x0), fz = bwSmooth(z - z0), h = (a, b) => bwHash(a, b, s);
  return (h(x0, z0) * (1 - fx) + h(x0 + 1, z0) * fx) * (1 - fz) + (h(x0, z0 + 1) * (1 - fx) + h(x0 + 1, z0 + 1) * fx) * fz;
}
const bwFbm = (x, z, s) => (bwNoise(x / 12, z / 12, s) * 0.55 + bwNoise(x / 6, z / 6, s + 1) * 0.3 + bwNoise(x / 3, z / 3, s + 2) * 0.15);
const bwMix = (a, b, t) => a + (b - a) * Math.max(0, Math.min(1, t));

/** The lands: surface and under block, how many trees, how rough, and the tree each grows (a recipe id and its values). */
const BW_BIOMES = {
  meadow: { name: "Meadow", surface: "Grass", under: "Dirt", density: 0.05, tree: (r) => ["oak", { height: 4 + Math.floor(r * 2), crown: 2, leaves: "Leaves", trunk: "Log" }] },
  forest: { name: "Forest", surface: "Grass", under: "Dirt", density: 0.16, tree: (r) => (r < 0.35 ? ["pine", { height: 7 + Math.floor(r * 10), width: 2, snow: "No", needles: "Pine needles" }] : ["oak", { height: 4 + Math.floor(r * 3), crown: 2, leaves: "Leaves", trunk: "Log" }]) },
  birch: { name: "Birch wood", surface: "Grass", under: "Dirt", density: 0.13, tree: (r) => ["birch", { height: 5 + Math.floor(r * 5), crown: 2, leaves: "Birch leaves" }] },
  jungle: { name: "Jungle", surface: "Jungle grass", under: "Dirt", density: 0.2, tree: (r) => ["oak", { height: 6 + Math.floor(r * 6), crown: 3, leaves: "Jungle leaves", trunk: "Log" }] },
  savanna: { name: "Savanna", surface: "Dry grass", under: "Dirt", density: 0.025, tree: (r) => ["oak", { height: 3 + Math.floor(r * 2), crown: 3, leaves: "Leaves", trunk: "Log" }] },
  desert: { name: "Desert", surface: "Sand", under: "Sandstone", density: 0.025, tree: (r) => (r < 0.15 ? ["palm", { height: 5 + Math.floor(r * 20), lean: 1, leaves: "Jungle leaves" }] : ["cactus", { height: 2 + Math.floor(r * 4), arms: r < 0.6 ? "One" : "None" }]) },
  mesa: { name: "Red mesa", surface: "Red sand", under: "Terracotta", density: 0.012, amp: 1.6, steps: 3, tree: (r) => ["cactus", { height: 2 + Math.floor(r * 3), arms: "One" }] },
  snow: { name: "Snow", surface: "Snow", under: "Dirt", density: 0.05, tree: (r) => ["pine", { height: 6 + Math.floor(r * 6), width: 2, snow: "Yes", needles: "Pine needles" }] },
  swamp: { name: "Swamp", surface: "Jungle grass", under: "Dirt", density: 0.08, pools: true, tree: (r) => ["oak", { height: 4 + Math.floor(r * 2), crown: 2, leaves: "Jungle leaves", trunk: "Log" }] },
  autumn: { name: "Autumn wood", surface: "Grass", under: "Dirt", density: 0.12, tree: (r) => ["oak", { height: 4 + Math.floor(r * 3), crown: 2, leaves: r < 0.7 ? "Autumn leaves" : "Birch leaves", trunk: "Log" }] },
  cherry: { name: "Cherry grove", surface: "Grass", under: "Dirt", density: 0.09, tree: (r) => ["oak", { height: 4 + Math.floor(r * 2), crown: 2, leaves: "Cherry leaves", trunk: "Birch log" }] },
  mountains: { name: "Mountains", surface: "Grass", under: "Stone", density: 0.06, amp: 2.8, tree: (r) => ["pine", { height: 6 + Math.floor(r * 5), width: 2, snow: "No", needles: "Pine needles" }] },
};
const BW_WATERS = { none: "None", river: "River", lake: "Lake", sea: "Sea behind", island: "Island" };

/** Put a prop on the land: x, z where its middle goes, ground height gy (its floor is on gy + 1), rot 0..3 quarter turns. Cells go into the blocks, boxes into w.boxes. */
function bwPlaceProp(w, prop, x, z, gy, rot = 0) {
  const S = w.size, at = (xx, y, zz) => (y * S + zz) * S + xx;
  for (const [cx, cy, cz, b] of prop.cells) {
    let dx = cx, dz = cz; for (let r = 0; r < rot; r++) [dx, dz] = [-dz, dx];
    const X = x + dx, Y = gy + 1 + cy, Z = z + dz;
    if (X >= 0 && X < S && Z >= 0 && Z < S && Y >= 0 && Y < w.height) w.vox[at(X, Y, Z)] = b;
  }
  for (const bx of prop.boxes || []) {
    let [x0, y0, z0, x1, y1, z1] = bx.ext;
    for (let r = 0; r < rot; r++) [x0, z0, x1, z1] = [16 - z1, x0, 16 - z0, x1];
    w.boxes.push({ ext: [x0 + x * 16, y0 + (gy + 1) * 16, z0 + z * 16, x1 + x * 16, y1 + (gy + 1) * 16, z1 + z * 16], tiles: bx.tiles });
  }
}
/** The blocks a prop covers, as a rectangle {x0, x1, z0, z1} around its middle (for levelling and keeping trees off it). */
function bwFootprint(prop, rot = 0) {
  let x0 = 0, x1 = 0, z0 = 0, z1 = 0;
  const see = (x, z) => { for (let r = 0; r < rot; r++) [x, z] = [-z, x]; x0 = Math.min(x0, x); x1 = Math.max(x1, x); z0 = Math.min(z0, z); z1 = Math.max(z1, z); };
  for (const [x, , z] of prop.cells) see(x, z);
  for (const b of prop.boxes || []) { see(Math.floor(b.ext[0] / 16), Math.floor(b.ext[2] / 16)); see(Math.floor((b.ext[3] - 0.01) / 16), Math.floor((b.ext[5] - 0.01) / 16)); }
  return { x0, x1, z0, z1 };
}

function bwGenerate(spec) {
  const S = [32, 40, 56].includes(spec.size) ? spec.size : 40, H = BW_HEIGHT, seed = (spec.seed | 0) || 1, rnd = bwRandom(seed * 7919 + 13), biome = BW_BIOMES[spec.biome] ? spec.biome : "meadow", B = BW_BIOMES[biome];
  const vox = new Uint8Array(S * S * H), at = (x, y, z) => (y * S + z) * S + x;
  const inside = (x, y, z) => x >= 0 && x < S && z >= 0 && z < S && y >= 0 && y < H;
  const put = (x, y, z, b, soft) => { if (inside(x, y, z) && (!soft || vox[at(x, y, z)] === 0)) vox[at(x, y, z)] = b; };
  const w = { size: S, height: H, vox, boxes: [], top: new Int16Array(S * S), zones: [], spec, biome, rnd, put, at };
  const cx = S / 2, hills = spec.hills ?? 0.5, GROUND = 6, water = spec.water || (spec.river === false ? "none" : "river");
  const hh = new Array(S * S), HG = (x, z) => hh[Math.max(0, Math.min(S - 1, x)) * S + Math.max(0, Math.min(S - 1, z))];
  const riverX = (z) => cx + 11 + Math.sin(z / 5 + seed) * 3;
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) {
    const clear = Math.max(0, Math.min(1, (Math.hypot(x - cx, z - (cx + 4)) - 6) / 8));   // a flat open place in the middle, for the characters
    let h = GROUND + (bwFbm(x, z, seed) - 0.5) * 2 * hills * 9 * (B.amp || 1) * clear;
    if (B.steps) h = Math.round(h / B.steps) * B.steps;
    if (water === "river" && Math.abs(x - riverX(z)) < 2.4) h = Math.min(h, BW_SEA - 1 - (Math.abs(x - riverX(z)) < 1.4 ? 0 : -1));
    if (water === "lake") h = bwMix(h, BW_SEA - 2, (5.5 - Math.hypot(x - (cx + 11), z - (cx + 1))) / 2);
    if (water === "sea") h = bwMix(h, BW_SEA - 3, (S * 0.26 - z) / (S * 0.1));
    if (water === "island") h = bwMix(h, BW_SEA - 3, (Math.hypot(x - cx, z - cx) - S * 0.3) / (S * 0.12));
    if (B.pools && bwNoise(x / 4, z / 4, seed + 9) > 0.66 && clear > 0.6) h = Math.min(h, BW_SEA - 1);
    hh[x * S + z] = Math.max(2, Math.round(h));
  }
  w.hh = hh; w.level = (x0, x1, z0, z1) => {   // flat ground under a building: the average height of the place
    let sum = 0, n = 0; for (let x = x0; x <= x1; x++) for (let z = z0; z <= z1; z++) if (x >= 0 && x < S && z >= 0 && z < S) { sum += hh[x * S + z]; n++; }
    const lvl = Math.max(BW_SEA + 1, Math.round(sum / Math.max(1, n))); for (let x = x0; x <= x1; x++) for (let z = z0; z <= z1; z++) if (x >= 0 && x < S && z >= 0 && z < S) hh[x * S + z] = lvl; return lvl;
  };
  w.groundAt = HG;
  bwStructures(w, "before");   // the buildings that need the ground levelled first
  const surfaceId = bwId(B.surface), underId = bwId(B.under), sandId = BW.sand;
  const mesaBand = (y) => [bwId("Terracotta"), BW.redSand, bwId("Terracotta"), BW.sandstone, BW.redSand][y % 5];
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) {
    const h = hh[x * S + z], beach = h <= BW_SEA && !["snow", "mountains", "swamp"].includes(biome);
    for (let y = 0; y <= h; y++) {
      let b = y === h ? (beach ? sandId : surfaceId) : y >= h - 3 ? (beach ? sandId : underId) : BW.stone;
      if (biome === "mesa" && y < h && !beach) b = mesaBand(y);
      if (biome === "mountains" && y === h) b = h >= 16 ? BW.snow : h >= 11 ? BW.stone : b;
      if (biome === "snow" && h <= BW_SEA && y === h) b = bwId("Ice");
      put(x, y, z, b);
    }
    for (let y = h + 1; y <= BW_SEA; y++) put(x, y, z, biome === "snow" ? bwId("Ice") : BW.water);
  }
  bwStructures(w, "after");   // buildings, path, trees, things, clouds
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) { let y = H - 1; while (y > 0 && (!vox[at(x, y, z)] || vox[at(x, y, z)] === BW.cloud)) y--; w.top[x * S + z] = y; }
  w.ground = w.top[Math.round(cx) * S + Math.round(cx + 4)];
  w.hx = w.hx ?? Math.round(cx); w.hz = w.hz ?? Math.round(cx - 9);
  return w;
}
