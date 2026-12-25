// Blocky world: making the land (2026-12-25). bwGenerate(spec) → {size, height, vox (Uint8Array of block ids), ground (height at the
// middle), top (height at each column)}. The same recipe and seed always give the same land. The things placed on it (trees, a house,
// a cactus) are also used alone as props (world-props.js): each is a function taking put(x, y, z, block) and a place. Names start with bw.

const BW_SIZE = 40, BW_HEIGHT = 40, BW_SEA = 5;
function bwRandom(seed) { let a = seed >>> 0; return () => { a = (a + 0x6d2b79f5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
const bwSmooth = (t) => t * t * (3 - 2 * t);
function bwNoise(x, z, s) {   // smooth value noise, 0..1
  const x0 = Math.floor(x), z0 = Math.floor(z), fx = bwSmooth(x - x0), fz = bwSmooth(z - z0), h = (a, b) => bwHash(a, b, s);
  return (h(x0, z0) * (1 - fx) + h(x0 + 1, z0) * fx) * (1 - fz) + (h(x0, z0 + 1) * (1 - fx) + h(x0 + 1, z0 + 1) * fx) * fz;
}
const bwFbm = (x, z, s) => (bwNoise(x / 12, z / 12, s) * 0.55 + bwNoise(x / 6, z / 6, s + 1) * 0.3 + bwNoise(x / 3, z / 3, s + 2) * 0.15);

/** An oak: a log column and a round crown. place(x, y, z) is where the trunk stands (its foot). */
function bwOak(put, x, y, z, rnd = () => 0.5) {
  const h = 4 + Math.floor(rnd() * 2);
  for (let i = 0; i < h; i++) put(x, y + i, z, BW.log);
  for (let dy = h - 2; dy <= h + 1; dy++) {
    const r = dy >= h ? 1 : 2;
    for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) {
      if (Math.abs(dx) === 2 && Math.abs(dz) === 2 && (dy === h - 2 || rnd() < 0.5)) continue;
      if (dx === 0 && dz === 0 && dy < h) continue;
      put(x + dx, y + dy, z + dz, BW.leaves, true);
    }
  }
}
/** A pine: a tall trunk and narrowing rings of needles. */
function bwPine(put, x, y, z, rnd = () => 0.5) {
  const h = 6 + Math.floor(rnd() * 2);
  for (let i = 0; i < h; i++) put(x, y + i, z, BW.log);
  [[2, 2], [2, 3], [1, 4], [2, 5], [1, 6], [0, 7]].forEach(([r, dy]) => {
    if (dy > h) return;
    for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) if (Math.abs(dx) + Math.abs(dz) <= r + (r > 1 ? 1 : 0) && !(dx === 0 && dz === 0 && dy < h - 1)) put(x + dx, y + dy, z + dz, BW.pineneedles, true);
  });
}
function bwCactus(put, x, y, z, rnd = () => 0.5) {
  const h = 2 + Math.floor(rnd() * 3);
  for (let i = 0; i < h; i++) put(x, y + i, z, BW.cactus);
  if (h > 2 && rnd() < 0.7) { put(x + 1, y + 1, z, BW.cactus); put(x + 1, y + 2, z, BW.cactus); }
}
/** A house with its front (the door) towards +z: 7 wide, 6 deep, 4 walls high and a roof; x, z is its middle-back, y the floor. */
function bwHouse(put, x, y, z) {
  const x0 = x - 3, x1 = x + 3, z0 = z - 3, z1 = z + 2;
  for (let xx = x0; xx <= x1; xx++) for (let zz = z0; zz <= z1; zz++) {
    put(xx, y - 1, zz, BW.cobblestone);
    put(xx, y, zz, BW.planks);
    const edgeX = xx === x0 || xx === x1, edgeZ = zz === z0 || zz === z1;
    if (!edgeX && !edgeZ) continue;
    const corner = edgeX && edgeZ;
    for (let h = 1; h <= 4; h++) {
      let b = corner ? BW.log : BW.planks;
      if (!corner && zz === z1 && xx === x && h <= 2) b = BW.door;
      else if (!corner && h >= 2 && h <= 3 && ((zz === z1 && Math.abs(xx - x) === 2) || (edgeX && zz === z - 1 && h === 2) || (zz === z0 && xx === x && h === 2))) b = BW.window;
      else if (h === 1 && !corner) b = BW.cobblestone;
      put(xx, y + h, zz, b);
    }
  }
  for (let k = 0; k < 4; k++) {   // a roof sloping down to the left and right, with a plank gable at each end
    for (let zz = z0 - 1; zz <= z1 + 1; zz++) { put(x0 - 1 + k, y + 5 + k, zz, BW.roof, true); put(x1 + 1 - k, y + 5 + k, zz, BW.roof, true); }
    for (let xx = x0 + k; xx <= x1 - k; xx++) { put(xx, y + 5 + k, z0, BW.planks); put(xx, y + 5 + k, z1, BW.planks); }
  }
  for (let zz = z0 - 1; zz <= z1 + 1; zz++) put(x, y + 8, zz, BW.roof, true);
}

/** The land. spec: {seed, biome: meadow|forest|desert|snow, trees 0..1, hills 0..1, river, house, path, clouds}. */
function bwGenerate(spec) {
  const S = BW_SIZE, H = BW_HEIGHT, seed = (spec.seed | 0) || 1, rnd = bwRandom(seed * 7919 + 13), biome = spec.biome || "meadow";
  const vox = new Uint8Array(S * S * H), top = new Int16Array(S * S), at = (x, y, z) => (y * S + z) * S + x;
  const inside = (x, y, z) => x >= 0 && x < S && z >= 0 && z < S && y >= 0 && y < H;
  const put = (x, y, z, b, soft) => { if (inside(x, y, z) && (!soft || vox[at(x, y, z)] === 0)) vox[at(x, y, z)] = b; };
  const cx = S / 2, hills = spec.hills ?? 0.5, GROUND = 6;
  const surface = { meadow: BW.grass, forest: BW.grass, desert: BW.sand, snow: BW.snow }[biome] || BW.grass, under = biome === "desert" ? BW.sand : BW.dirt;
  const riverX = (z) => cx + 11 + Math.sin(z / 5 + seed) * 3;
  const hh = [];
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) {
    const clear = Math.max(0, Math.min(1, (Math.hypot(x - cx, z - (cx + 4)) - 6) / 8));   // a flat open place in the middle, for the characters
    let h = GROUND + (bwFbm(x, z, seed) - 0.5) * 2 * hills * 9 * clear;
    if (spec.river && Math.abs(x - riverX(z)) < 2.4) h = Math.min(h, BW_SEA - 1 - (Math.abs(x - riverX(z)) < 1.4 ? 0 : -1));
    hh[x * S + z] = Math.max(2, Math.round(h));
  }
  // the house stands level on its own ground
  const house = spec.house !== false, hx = Math.round(cx), hz = Math.round(cx - 9);
  if (house) { let sum = 0, n = 0; for (let x = hx - 5; x <= hx + 5; x++) for (let z = hz - 5; z <= hz + 4; z++) { sum += hh[x * S + z]; n++; } const lvl = Math.round(sum / n); for (let x = hx - 5; x <= hx + 5; x++) for (let z = hz - 5; z <= hz + 4; z++) hh[x * S + z] = lvl; }
  for (let x = 0; x < S; x++) for (let z = 0; z < S; z++) {
    const h = hh[x * S + z], beach = h <= BW_SEA && biome !== "snow";
    for (let y = 0; y <= h; y++) put(x, y, z, y === h ? (beach ? BW.sand : surface) : y >= h - 3 ? (beach ? BW.sand : under) : BW.stone);
    for (let y = h + 1; y <= BW_SEA; y++) put(x, y, z, BW.water);
    top[x * S + z] = Math.max(h, 0);
  }
  const groundAt = (x, z) => hh[Math.max(0, Math.min(S - 1, x)) * S + Math.max(0, Math.min(S - 1, z))];
  if (house) bwHouse(put, hx, groundAt(hx, hz) + 1, hz);
  if (spec.path !== false) for (let z = hz + 3; z < S; z++) for (let w = -1; w <= 0; w++) { const x = hx + w; if (hh[x * S + z] > BW_SEA) { put(x, hh[x * S + z], z, BW.path); } }
  // trees, and cacti in a desert, never on the open place, the path, the house or the water
  const density = (spec.trees ?? 0.5) * (biome === "forest" ? 0.16 : biome === "desert" ? 0.025 : 0.05), trunks = [];
  for (let x = 2; x < S - 2; x++) for (let z = 2; z < S - 2; z++) {
    const h = hh[x * S + z];
    if (h <= BW_SEA || Math.hypot(x - cx, z - (cx + 4)) < 6.5 || (house && Math.abs(x - hx) < 6 && Math.abs(z - hz) < 6) || (house && Math.abs(x - hx) < 9 && z > hz) || (spec.path !== false && Math.abs(x - hx + 0.5) < 2.5 && z > hz) || (z > S - 9 && Math.abs(x - cx) < 11) || (x > S - 9 && Math.abs(z - cx - 4) < 11) || rnd() > density) continue;   // (and none in front of the cameras)
    if (trunks.some(([a, b]) => Math.abs(a - x) < 3 && Math.abs(b - z) < 3)) continue;
    trunks.push([x, z]);
    if (biome === "desert") bwCactus(put, x, h + 1, z, rnd);
    else if (biome === "snow" || (biome === "forest" && rnd() < 0.35)) bwPine(put, x, h + 1, z, rnd);
    else bwOak(put, x, h + 1, z, rnd);
  }
  if (spec.clouds !== false) for (let i = 0; i < 9; i++) {
    const w = 4 + Math.floor(rnd() * 5), d = 3 + Math.floor(rnd() * 3), x0 = Math.floor(rnd() * S) - 2, z0 = Math.floor(rnd() * S) - 2, y = 22 + Math.floor(rnd() * 4);
    for (let x = x0; x < x0 + w; x++) for (let z = z0; z < z0 + d; z++) if (!((x === x0 || x === x0 + w - 1) && (z === z0 || z === z0 + d - 1))) put(x, y, z, BW.cloud);
  }
  return { size: S, height: H, vox, top, ground: hh[Math.round(cx) * S + Math.round(cx + 4)], house, hx, hz };
}
