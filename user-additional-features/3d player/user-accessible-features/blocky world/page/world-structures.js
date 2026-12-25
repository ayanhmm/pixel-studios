// Blocky world: what stands on the land (2026-12-25): the main building or group of buildings, the path, trees, scattered things and clouds.
// All of it is the props' recipes (world-props*.js) put on the ground by bwPlaceProp (world-gen.js). Called twice by bwGenerate: "before" (decide
// and level the ground) and "after" (place). Names start with bw.

/** The places to start from: [recipe, values, dx, dz, quarter turns] around the back-middle of the land, doors towards the camera (+z). */
const BW_CENTRES = {
  house: ["House", [["house", {}, 0, 0]]],
  village: ["Village", [["house", {}, 0, 0], ["house", { w: 5, d: 5, wall: "Birch planks", roof: "Dark planks" }, -12, 3], ["house", { w: 7, d: 5, wall: "Brick", roof: "Cobblestone" }, 12, 2], ["hut", {}, -11, -7], ["well", {}, -8, 8], ["lamp", { h: 3 }, 7, 8]]],
  castle: ["Castle", [["castle", {}, 0, -1]]],
  tower: ["Tower", [["tower", { hw: 2, h: 16 }, 0, 0], ["wall", { length: 9 }, -9, 4], ["wall", { length: 9 }, 9, 4]]],
  windmill: ["Windmill", [["windmill", {}, 0, 0], ["house", { w: 5, d: 5, wall: "Birch planks", roof: "Hay bale" }, -10, 2], ["haystack", {}, 9, 3]]],
  barn: ["Barn", [["barn", {}, 0, 0], ["haystack", {}, -9, 3], ["farm", { w: 6, d: 4 }, 8, 4]]],
  farm: ["Farm", [["barn", { w: 7, d: 7 }, 0, -1], ["farm", { w: 7, d: 4 }, -10, 6], ["farm", { w: 6, d: 4, crop: "Pumpkins" }, 9, 7], ["scarecrow", {}, -3, 9]]],
  pyramid: ["Pyramid", [["pyramid", { size: 15 }, 0, -3]]],
  temple: ["Temple", [["temple", {}, 0, -1]]],
  lighthouse: ["Lighthouse", [["lighthouse", { h: 18 }, 0, -1], ["house", { w: 5, d: 5, wall: "White wool", roof: "Blue wool" }, -9, 3]]],
  camp: ["Camp", [["tent", { a: "Red", b: "White" }, -6, -2], ["tent", { a: "Green", b: "None" }, 6, -3], ["campfire", {}, 0, 5], ["crates", {}, 8, 3]]],
  market: ["Market", [["stall", { a: "Red", b: "White" }, -8, 0], ["stall", { a: "Blue", b: "White", goods: "Hay bale" }, 0, -2], ["stall", { a: "Green", b: "Yellow", goods: "Pumpkin" }, 8, 0], ["fountain", {}, 0, 5]]],
  ruins: ["Ruins", [["ruins", { size: 9 }, 0, -2], ["ruins", { size: 5, seed: 3 }, -10, 4], ["stones", { r: 4 }, 9, 3]]],
  stones: ["Stone circle", [["stones", { r: 6, n: 10, h: 5 }, 0, 0]]],
  none: ["Open land", []],
};
const BW_WITH_PATH = ["house", "village", "castle", "tower", "windmill", "barn", "farm", "temple", "lighthouse"];

/** Things scattered about: [recipe, values for the n-th one, how many at each level 1..3, where: land|water]. */
const BW_SCATTER = {
  flowers: ["Flowers", "flowers", (r, i) => ({ count: 6, colour: ["Red", "Yellow", "Pink", "Blue", "Purple", "White", "Orange"][i % 7], second: r() < 0.5 ? "White" : "None", spread: 2 }), 5],
  bushes: ["Bushes", "bush", (r) => ({ size: 1 + Math.floor(r() * 2), berries: r() < 0.4 ? "Red" : "None" }), 4],
  rocks: ["Rocks", "boulder", (r) => ({ size: 1 + Math.floor(r() * 2), lumps: 1 + Math.floor(r() * 2) }), 3],
  logs: ["Logs", "log", (r) => ({ kind: r() < 0.5 ? "Stump" : "Fallen log", length: 3 + Math.floor(r() * 3) }), 2],
  mushrooms: ["Mushrooms", "mushroom", (r) => ({ stem: 1 + Math.floor(r() * 3), cap: 1 + Math.floor(r() * 2) }), 3],
  fences: ["Fences", "fence", (r) => ({ len: 3 + Math.floor(r() * 4) }), 2],
  lamps: ["Lamp posts", "lamp", () => ({ h: 3 }), 2],
  crates: ["Crates and barrels", "crates", (r) => ({ w: 1 + Math.floor(r() * 2), h: 1 + Math.floor(r() * 2), seed: 1 + Math.floor(r() * 9) }), 2],
  hay: ["Haystacks", "haystack", () => ({}), 1],
  pumpkins: ["Pumpkins", "pumpkins", (r) => ({ n: 1 + Math.floor(r() * 5) }), 2],
  tents: ["Tents", "tent", (r, i) => ({ a: BW_COLOURS[i % 7], b: "White" }), 1],
  signs: ["Signposts", "signpost", () => ({}), 1],
  flags: ["Flags", "flag", (r, i) => ({ a: BW_COLOURS[(i * 3) % 7], b: "White" }), 1],
  graves: ["Graves", "tombstone", () => ({ count: 3 }), 1],
  statues: ["Statues", "statue", () => ({}), 1],
  ponds: ["Ponds", "pond", (r) => ({ radius: 2 + Math.floor(r() * 2) }), 1],
  boats: ["Boats on the water", "boat", (r, i) => ({ sail: i % 2 ? "None" : "White" }), 1, "water"],
};

function bwStructures(w, phase) {
  const S = w.size, cx = Math.round(S / 2), cz0 = Math.round(S / 2 - (9 * S) / 40), spec = w.spec;
  if (phase === "before") {
    const key = BW_CENTRES[spec.centre] ? spec.centre : spec.house === false ? "none" : "house";
    w.centre = key; w.plan = [];
    for (const [id, vals, dx, dz, rot = 0] of BW_CENTRES[key][1]) {
      const p = bwPropById(id); if (!p) continue;
      const prop = bwMake(p, vals), fp = bwFootprint(prop, rot), x = cx + dx, z = cz0 + dz;
      w.level(x + fp.x0 - 2, x + fp.x1 + 2, z + fp.z0 - 2, z + fp.z1 + 2);
      w.plan.push({ prop, x, z, rot, fp });
      w.zones.push({ x0: x + fp.x0 - 2, x1: x + fp.x1 + 2, z0: z + fp.z0 - 2, z1: z + fp.z1 + 2 });
    }
    if (w.plan[0]) { w.hx = w.plan[0].x; w.hz = w.plan[0].z; }
    return;
  }
  const { rnd, hh } = w, cfg = BW_BIOMES[w.biome], clearC = [cx, Math.round(S / 2 + 4)];
  for (const pl of w.plan) bwPlaceProp(w, pl.prop, pl.x, pl.z, hh[pl.x * S + pl.z], pl.rot);
  const hasPath = spec.path !== false && BW_WITH_PATH.includes(w.centre) && w.plan[0];
  if (hasPath) { const pl = w.plan[0]; for (let z = pl.z + pl.fp.z1 + 1; z < S; z++) for (const x of [pl.x - 1, pl.x]) if (hh[x * S + z] > BW_SEA) w.put(x, hh[x * S + z], z, BW.path); }
  const blocked = (x, z, margin = 0) => Math.hypot(x - clearC[0], z - clearC[1]) < 6.5 + margin || w.zones.some((q) => x >= q.x0 - margin && x <= q.x1 + margin && z >= q.z0 - margin && z <= q.z1 + margin)
    || (hasPath && Math.abs(x - w.hx + 0.5) < 2.5 + margin && z > w.hz) || (z > S - 14 && Math.abs(x - cx) < 14) || (x > S - 14 && Math.abs(z - clearC[1]) < 14);
  const used = [], free = (x, z, d) => !used.some(([a, b, r]) => Math.abs(a - x) < d + r && Math.abs(b - z) < d + r);
  const drop = (id, vals, x, z, gy, r) => { const prop = bwMake(bwPropById(id), vals); bwPlaceProp(w, prop, x, z, gy, Math.floor(rnd() * 4)); used.push([x, z, r]); };
  // trees (cacti and palms in a desert)
  const density = (spec.trees ?? 0.5) * cfg.density;
  for (let x = 2; x < S - 2; x++) for (let z = 2; z < S - 2; z++) {
    const h = hh[x * S + z];
    if (h <= BW_SEA || rnd() > density || blocked(x, z) || !free(x, z, 3)) continue;
    const [id, vals] = cfg.tree(rnd()); drop(id, vals, x, z, h, 1);
    if (w.biome === "mountains" && h >= 13) { /* the snow line is above the trees' foot */ }
  }
  // things scattered about, by the person's levels (0 none … 3 lots)
  for (const [key, level] of Object.entries(spec.scatter || {})) {
    const def = BW_SCATTER[key]; if (!def || !level || !bwPropById(def[1])) continue;
    for (let i = 0, tries = 0, n = 0; n < level * def[3] && tries < 400; tries++) {
      const x = 2 + Math.floor(rnd() * (S - 4)), z = 2 + Math.floor(rnd() * (S - 4)), h = hh[x * S + z], onWater = def[4] === "water";
      if (onWater ? h > BW_SEA - 2 || w.vox[w.at(x, BW_SEA, z)] === 0 : h <= BW_SEA || blocked(x, z, 1)) continue;
      if (!free(x, z, 2)) continue;
      drop(def[1], def[2](rnd, i++), x, z, onWater ? BW_SEA - 1 : h, 2); n++;
    }
  }
  if (spec.clouds !== false) for (let i = 0; i < Math.round(S * S / 180); i++) {
    const wd = 4 + Math.floor(rnd() * 5), d = 3 + Math.floor(rnd() * 3), x0 = Math.floor(rnd() * S) - 2, z0 = Math.floor(rnd() * S) - 2, y = (w.biome === "mountains" ? 31 : 23) + Math.floor(rnd() * 4);
    for (let x = x0; x < x0 + wd; x++) for (let z = z0; z < z0 + d; z++) if (!((x === x0 || x === x0 + wd - 1) && (z === z0 || z === z0 + d - 1))) w.put(x, y, z, BW.cloud);
  }
}
