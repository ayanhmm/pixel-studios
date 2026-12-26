// Blocky world: furniture, things outdoors and fun things (2026-12-25). Recipes for world-props.js. Thin parts are boxes in pixels (16 to a
// block); the first block is at x = 0..16, y = 0..16, z = 0..16. Names start with bw.

const bwTileOf = (wood) => ({ "Oak planks": "planks", "Birch planks": "birchPlanks", "Dark planks": "darkPlanks" }[wood] || "planks");
const bwWoolTile = (c) => "wool" + c.replace(" wool", "");

// ---- furniture
bwAdd("Furniture", "table", "Table", "A table of any size.", [bwNum("w", "Width (blocks)", 1, 6, 2), bwNum("d", "Depth (blocks)", 1, 4, 1), bwNum("h", "Height", 10, 28, 14), bwOpt("wood", "Wood", BW_WOODS)],
  (v) => { const t = bwTileOf(v.wood), W = v.w * 16, D = v.d * 16, h = v.h; return { cells: [], boxes: [bwBox([0, h - 3, 0, W, h, D], t), ...[[1, 1], [W - 4, 1], [1, D - 4], [W - 4, D - 4]].map(([x, z]) => bwBox([x, 0, z, x + 3, h - 3, z + 3], t))] }; });
bwAdd("Furniture", "chair", "Chair", "A chair with a back.", [bwOpt("wood", "Wood", BW_WOODS), bwOpt("cushion", "Cushion", ["None", ...BW_COLOURS])],
  (v) => { const t = bwTileOf(v.wood); return { cells: [], boxes: [...[[2, 2], [11, 2], [2, 11], [11, 11]].map(([x, z]) => bwBox([x, 0, z, x + 3, 8, z + 3], t)), bwBox([2, 8, 2, 14, 10, 14], t), bwBox([2, 10, 12, 14, 24, 14], t), ...(v.cushion === "None" ? [] : [bwBox([3, 10, 3, 13, 12, 12], bwWoolTile(v.cushion))])] }; });
bwAdd("Furniture", "bed", "Bed", "A bed with a pillow.", [bwOpt("colour", "Blanket", BW_COLOURS, "Red"), bwOpt("wood", "Frame", BW_WOODS), bwNum("w", "Width (blocks)", 1, 3, 1)],
  (v) => { const t = bwTileOf(v.wood), W = v.w * 16; return { cells: [], boxes: [bwBox([0, 3, 0, W, 6, 32], t), bwBox([0, 0, 0, 3, 3, 3], t), bwBox([W - 3, 0, 0, W, 3, 3], t), bwBox([0, 0, 29, 3, 3, 32], t), bwBox([W - 3, 0, 29, W, 3, 32], t),
    bwBox([0, 0, 0, W, 16, 2], t), bwBox([0, 3, 30, W, 9, 32], t), bwBox([1, 6, 2, W - 1, 9, 30], "woolWhite"), bwBox([1, 9, 13, W - 1, 11, 30], bwWoolTile(v.colour)), bwBox([3, 9, 4, W - 3, 11, 11], "woolWhite")] }; });
bwAdd("Furniture", "shelf", "Bookshelf", "Shelves full of books.", [bwNum("w", "Width", 1, 6, 2), bwNum("h", "Height", 1, 5, 2)], (v) => bwSolid((put) => { for (let x = 0; x < v.w; x++) for (let y = 0; y < v.h; y++) put(x - Math.floor(v.w / 2), y, 0, BW.bookshelf); }));
bwAdd("Furniture", "barrel", "Barrel", "A barrel with iron bands.", [bwNum("h", "Height (blocks)", 1, 3, 1), bwOpt("wood", "Wood", BW_WOODS), bwNum("count", "How many", 1, 4, 1)],
  (v) => { const t = bwTileOf(v.wood), H = v.h * 16, boxes = []; for (let i = 0; i < v.count; i++) { const o = i * 16; boxes.push(bwBox([o + 2, 0, 2, o + 14, H, 14], t), bwBox([o + 1, 2, 1, o + 15, 4, 15], "darkPlanks"), bwBox([o + 1, H - 4, 1, o + 15, H - 2, 15], "darkPlanks")); } return { cells: [], boxes }; });
bwAdd("Furniture", "crates", "Crates", "A stack of wooden crates.", [bwNum("w", "Wide", 1, 5, 2), bwNum("h", "High", 1, 4, 2), bwOpt("wood", "Wood", BW_WOODS), bwNum("seed", "Another stack", 1, 20, 1)],
  (v) => bwSolid((put) => { for (let x = 0; x < v.w; x++) for (let y = 0; y < v.h; y++) if (y === 0 || wdHash(x, y, v.seed) > 0.3) put(x, y, 0, bwId(v.wood)); }));
bwAdd("Furniture", "chest", "Chest", "A treasure chest.", [bwOpt("kind", "Kind", ["Wooden", "Golden"])],
  (v) => ({ cells: [], boxes: [bwBox([1, 0, 1, 15, 10, 15], v.kind === "Golden" ? "gold" : { top: "chestTop", bottom: "planks", side: "chest" })] }));
bwAdd("Furniture", "sofa", "Sofa", "A soft sofa.", [bwOpt("colour", "Colour", BW_COLOURS, "Blue"), bwNum("w", "Seats", 1, 4, 2)],
  (v) => { const c = bwWoolTile(v.colour), W = v.w * 16; return { cells: [], boxes: [bwBox([0, 0, 0, W, 6, 16], "darkPlanks"), bwBox([2, 6, 4, W - 2, 10, 16], c), bwBox([0, 6, 0, W, 18, 4], c), bwBox([0, 6, 3, 3, 13, 16], c), bwBox([W - 3, 6, 3, W, 13, 16], c)] }; });
bwAdd("Furniture", "throne", "Throne", "A golden throne with a red cushion.", [bwOpt("cushion", "Cushion", BW_COLOURS, "Red")],
  () => bwSolid((put) => { put(0, 0, 0, BW.goldBlock); put(0, 1, 0, 0); for (let y = 0; y < 4; y++) put(0, y, -1, BW.goldBlock); put(-1, 0, 0, BW.goldBlock); put(1, 0, 0, BW.goldBlock); put(-1, 1, 0, BW.goldBlock); put(1, 1, 0, BW.goldBlock); put(0, 4, -1, BW.goldBlock); put(-1, 4, -1, BW.goldBlock); put(1, 4, -1, BW.goldBlock); }, [bwBox([1, 11, 1, 15, 15, 15], "woolRed")]));
bwAdd("Furniture", "fireplace", "Fireplace", "A stone fireplace with a fire.", [bwOpt("stone", "Stone", ["Cobblestone", "Brick", "Stone", "Mossy cobblestone"])],
  (v) => ({ cells: bwCellsOf((put) => { const b = bwId(v.stone); for (let y = 0; y < 3; y++) { put(-1, y, 0, b); put(1, y, 0, b); } for (let x = -1; x <= 1; x++) put(x, 3, 0, b); put(0, 4, 0, b); put(0, 5, 0, b); put(0, 0, -1, b); put(0, 1, -1, b); put(0, 2, -1, b); }), boxes: [bwBox([1, 0, 1, 15, 3, 15], "logSide"), bwBox([4, 3, 4, 12, 11, 12], "flame")] }));
bwAdd("Furniture", "lamp", "Lamp", "A lamp post or a floor lamp.", [bwNum("h", "Height (blocks)", 2, 9, 4), bwOpt("post", "Post", ["Dark stone", "Oak planks", "Gold block"]), bwOpt("shade", "Light", ["Lamp", "Pumpkin", "White wool", "Yellow wool"])],
  (v) => ({ cells: [], boxes: [bwBox([7, 0, 7, 9, v.h * 16, 9], v.post === "Oak planks" ? "planks" : v.post === "Gold block" ? "gold" : "darkStone"), bwBox([4, v.h * 16, 4, 12, v.h * 16 + 8, 12], v.shade === "Lamp" ? "lamp" : v.shade === "Pumpkin" ? "pumpkinSide" : bwWoolTile(v.shade)), bwBox([5, v.h * 16 + 8, 5, 11, v.h * 16 + 10, 11], "darkStone"), bwBox([3, 0, 3, 13, 3, 13], "darkStone")] }));
bwAdd("Furniture", "bench", "Bench", "A bench for sitting.", [bwNum("w", "Length (blocks)", 1, 6, 2), bwOpt("wood", "Wood", BW_WOODS)],
  (v) => { const t = bwTileOf(v.wood), W = v.w * 16; return { cells: [], boxes: [bwBox([0, 7, 2, W, 9, 12], t), bwBox([0, 10, 11, W, 18, 13], t), bwBox([1, 0, 3, 4, 7, 11], t), bwBox([W - 4, 0, 3, W - 1, 7, 11], t), bwBox([1, 9, 11, 3, 18, 13], t), bwBox([W - 3, 9, 11, W - 1, 18, 13], t)] }; });
bwAdd("Furniture", "signpost", "Signpost", "A post with signs.", [bwNum("signs", "Signs", 1, 3, 2), bwOpt("wood", "Wood", BW_WOODS)],
  (v) => { const t = bwTileOf(v.wood), boxes = [bwBox([7, 0, 7, 9, 36, 9], "logSide")]; for (let i = 0; i < v.signs; i++) boxes.push(bwBox(i % 2 ? [-8, 30 - i * 9, 6, 9, 36 - i * 9, 10] : [7, 30 - i * 9, 6, 24, 36 - i * 9, 10], t)); return { cells: [], boxes }; });

// ---- outdoors
bwAdd("Outdoors", "fence", "Fence", "A fence of any length.", [bwNum("len", "Length (blocks)", 1, 16, 4), bwOpt("wood", "Made of", ["Oak planks", "Birch planks", "Dark planks", "Cobblestone wall"]), bwNum("h", "Height", 10, 24, 16)],
  (v) => { if (v.wood === "Cobblestone wall") return { cells: [], boxes: [bwBox([0, 0, 4, v.len * 16, v.h, 12], "cobble")] }; const t = bwTileOf(v.wood), boxes = []; for (let i = 0; i <= v.len; i++) boxes.push(bwBox([i * 16 - 2 + (i === v.len ? -2 : 2), 0, 6, i * 16 + 2 + (i === v.len ? -2 : 2), v.h, 10], t)); boxes.push(bwBox([0, v.h - 5, 7, v.len * 16, v.h - 2, 9], t), bwBox([0, 3, 7, v.len * 16, 6, 9], t)); return { cells: [], boxes }; });
bwAdd("Outdoors", "well", "Well", "A stone well with a little roof.", [bwOpt("stone", "Stone", ["Cobblestone", "Brick", "Stone", "Mossy cobblestone"]), bwOpt("roof", "Roof", BW_ROOFS)],
  (v) => ({ cells: bwCellsOf((put) => { for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) { if (x || z) { put(x, 0, z, bwId(v.stone)); put(x, 1, z, bwId(v.stone)); } else put(x, 0, z, BW.water); } for (const z of [-1, 1]) for (const y of [2, 3]) put(0, y, z, BW.planks); for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) put(x, 4, z, bwId(v.roof)); }), boxes: [bwBox([-4, 40, -4, 4, 48, 4], "logSide")] }));
bwAdd("Outdoors", "campfire", "Campfire", "Logs around a fire, with stones.", [bwOpt("fire", "Fire", ["Burning", "Out"]), bwNum("stones", "Stones", 0, 8, 6)],
  (v) => { const boxes = [bwBox([1, 0, 6, 15, 4, 10], "logSide"), bwBox([6, 0, 1, 10, 4, 15], "logSide")]; if (v.fire === "Burning") boxes.push(bwBox([6, 4, 6, 10, 13, 10], "flame")); for (let i = 0; i < v.stones; i++) { const a = (i / v.stones) * Math.PI * 2; boxes.push(bwBox([8 + Math.cos(a) * 12 - 1.5, 0, 8 + Math.sin(a) * 12 - 1.5, 8 + Math.cos(a) * 12 + 1.5, 3, 8 + Math.sin(a) * 12 + 1.5], "cobble")); } return { cells: [], boxes }; });
bwAdd("Outdoors", "boat", "Boat", "A little boat, with a sail if you like.", [bwNum("len", "Length (blocks)", 2, 6, 3), bwOpt("wood", "Wood", BW_WOODS), bwOpt("sail", "Sail", ["None", ...BW_COLOURS])],
  (v) => { const t = bwTileOf(v.wood), L = v.len * 16; return { cells: [], boxes: [bwBox([0, 0, 0, L, 2, 20], t), bwBox([0, 2, 0, L, 8, 2], t), bwBox([0, 2, 18, L, 8, 20], t), bwBox([0, 2, 2, 2, 8, 18], t), bwBox([L - 2, 2, 2, L, 8, 18], t), bwBox([4, 2, 2, L - 4, 3, 18], t),
    ...(v.sail === "None" ? [] : [bwBox([L / 2 - 1, 3, 9, L / 2 + 1, 40, 11], "logSide"), bwBox([L / 2 + 1, 12, 9.5, L / 2 + 22, 38, 10.5], bwWoolTile(v.sail))])] }; });
bwAdd("Outdoors", "cart", "Cart", "A wooden cart with two wheels.", [bwOpt("wood", "Wood", BW_WOODS), bwOpt("load", "Load", ["Empty", "Hay", "Crates", "Pumpkins"])],
  (v) => { const t = bwTileOf(v.wood); return { cells: [], boxes: [bwBox([0, 8, 0, 40, 10, 24], t), bwBox([0, 10, 0, 40, 16, 2], t), bwBox([0, 10, 22, 40, 16, 24], t), bwBox([0, 10, 0, 2, 16, 24], t), bwBox([38, 10, 0, 40, 16, 24], t), bwBox([-18, 11, 11, 0, 13, 13], "logSide"), bwBox([8, 0, -3, 20, 12, -1], "darkPlanks"), bwBox([8, 0, 25, 20, 12, 27], "darkPlanks"),
    ...(v.load === "Hay" ? [bwBox([3, 10, 3, 37, 20, 21], "haySide")] : v.load === "Crates" ? [bwBox([3, 10, 3, 19, 26, 21], t), bwBox([21, 10, 3, 37, 22, 21], t)] : v.load === "Pumpkins" ? [bwBox([3, 10, 3, 14, 20, 14], "pumpkinSide"), bwBox([18, 10, 8, 30, 21, 20], "pumpkinSide")] : [])] }; });
bwAdd("Outdoors", "tent", "Tent", "A canvas tent.", [bwNum("hw", "Half width", 1, 4, 2), bwNum("len", "Length", 2, 8, 4), bwOpt("a", "Colour", BW_COLOURS, "Red"), bwOpt("b", "Stripe", ["None", ...BW_COLOURS], "White")],
  (v) => bwSolid((put) => {
    for (let z = 0; z < v.len; z++) for (let k = 0; k <= v.hw; k++) { const c = bwWool(v.b !== "None" && z % 2 ? v.b : v.a); put(-(v.hw - k), k, z, c); put(v.hw - k, k, z, c); }
    for (let x = -v.hw; x <= v.hw; x++) { put(x, Math.max(0, v.hw - Math.abs(x)), 0, bwWool(v.a)); }
    for (let y = 0; y < v.hw; y++) put(0, y, 0, 0);
  }));
bwAdd("Outdoors", "tombstone", "Graves", "Tombstones in a row.", [bwNum("count", "How many", 1, 6, 3), bwOpt("stone", "Stone", ["Stone", "Cobblestone", "Mossy cobblestone", "Dark stone"])],
  (v) => { const t = { Stone: "stone", Cobblestone: "cobble", "Mossy cobblestone": "mossy", "Dark stone": "darkStone" }[v.stone], boxes = []; for (let i = 0; i < v.count; i++) { const o = i * 22; boxes.push(bwBox([o + 3, 0, 6, o + 13, 16 + (i % 2) * 4, 10], t), bwBox([o + 5, 16 + (i % 2) * 4, 6, o + 11, 19 + (i % 2) * 4, 10], t), bwBox([o + 1, 0, 11, o + 15, 2, 28], "dirt")); } return { cells: [], boxes }; });
bwAdd("Outdoors", "flag", "Flag", "A flag on a pole.", [bwNum("h", "Pole height (blocks)", 2, 8, 4), bwOpt("a", "Top colour", BW_COLOURS, "Red"), bwOpt("b", "Bottom colour", BW_COLOURS, "White")],
  (v) => { const H = v.h * 16; return { cells: [], boxes: [bwBox([7, 0, 7, 9, H, 9], "logSide"), bwBox([9, H - 20, 7.5, 41, H - 10, 8.5], bwWoolTile(v.a)), bwBox([9, H - 30, 7.5, 41, H - 20, 8.5], bwWoolTile(v.b)), bwBox([6, H, 6, 10, H + 4, 10], "gold")] }; });
bwAdd("Outdoors", "statue", "Statue", "A blocky statue on a stand.", [bwOpt("stone", "Stone", ["Stone", "Cobblestone", "Sandstone", "Gold block", "White wool", "Ice"]), bwOpt("pose", "Pose", ["Standing", "Arms up"])],
  (v) => bwSolid((put) => {
    const b = bwId(v.stone);
    for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) put(x, 0, z, bwId("Cobblestone"));
    for (const y of [1, 2, 3, 4, 5]) put(0, y, 0, b);
    put(-1, 3, 0, b); put(1, 3, 0, b);
    if (v.pose === "Arms up") for (const y of [4, 5]) { put(-1, y, 0, b); put(1, y, 0, b); }
  }));
bwAdd("Outdoors", "scarecrow", "Scarecrow", "A scarecrow with a pumpkin head.", [bwOpt("hat", "Hat", ["Black wool", "Brown", "None"], "Black wool")],
  (v) => ({ cells: [], boxes: [bwBox([7, 0, 7, 9, 40, 9], "logSide"), bwBox([-8, 26, 7, 24, 29, 9], "logSide"), bwBox([4, 18, 5, 12, 34, 11], "haySide"), bwBox([-8, 22, 6, -2, 30, 10], "haySide"), bwBox([18, 22, 6, 24, 30, 10], "haySide"), bwBox([4, 38, 4, 12, 46, 12], { top: "pumpkinTop", bottom: "pumpkinSide", side: "pumpkinSide" }),
    ...(v.hat === "None" ? [] : [bwBox([2, 46, 2, 14, 47, 14], v.hat === "Brown" ? "darkPlanks" : "woolBlack"), bwBox([5, 47, 5, 11, 53, 11], v.hat === "Brown" ? "darkPlanks" : "woolBlack")])] }));
bwAdd("Outdoors", "farm", "Farm plot", "A tilled plot with crops in rows.", [bwNum("w", "Width", 2, 10, 5), bwNum("d", "Depth", 2, 8, 4), bwOpt("crop", "Crop", ["Wheat", "Cabbages", "Pumpkins", "Flowers", "Melons"])],
  (v) => { const cells = bwCellsOf((put) => { for (let x = 0; x < v.w; x++) for (let z = 0; z < v.d; z++) { put(x, 0, z, BW.dirt); if (v.crop === "Pumpkins" && (x + z) % 2 === 0) put(x, 1, z, BW.pumpkin); } }), boxes = []; if (v.crop !== "Pumpkins") for (let x = 0; x < v.w; x++) for (let z = 0; z < v.d; z++) { if (x % 2 === 1 && v.crop !== "Cabbages") continue; const tile = v.crop === "Wheat" ? "dryGrassTop" : v.crop === "Flowers" ? "wool" + ["Pink", "Yellow", "Red", "Purple"][(x + z) % 4] : v.crop === "Melons" ? "jungleGrassTop" : "jungleLeaves"; boxes.push(bwBox([x * 16 + 3, 16, z * 16 + 3, x * 16 + 13, 16 + (v.crop === "Wheat" ? 12 : v.crop === "Flowers" ? 8 : 7), z * 16 + 13], tile)); } return { cells, boxes }; });
bwAdd("Outdoors", "haystack", "Haystack", "A heap of hay bales.", [bwNum("w", "Bales wide", 1, 5, 3), bwNum("h", "Bales high", 1, 4, 2)], (v) => bwSolid((put) => { for (let y = 0; y < v.h; y++) for (let x = 0; x < v.w - y; x++) for (let z = 0; z < 2; z++) put(x + Math.floor(y / 2) - Math.floor(v.w / 2), y, z, BW.hayBale); }));
bwAdd("Outdoors", "stones", "Stone circle", "Tall standing stones in a ring.", [bwNum("r", "Radius", 2, 8, 4), bwNum("n", "Stones", 3, 14, 8), bwNum("h", "Tallest", 2, 6, 4), bwOpt("stone", "Stone", ["Stone", "Mossy cobblestone", "Dark stone", "Cobblestone"])],
  (v) => bwSolid((put) => { for (let i = 0; i < v.n; i++) { const a = (i / v.n) * Math.PI * 2, x = Math.round(Math.cos(a) * v.r), z = Math.round(Math.sin(a) * v.r), h = 2 + Math.floor(wdHash(i, 1, 51) * (v.h - 1)); for (let y = 0; y < h; y++) put(x, y, z, bwId(v.stone)); } }));

// ---- fun
bwAdd("Fun", "balloon", "Hot-air balloon", "A striped balloon with a basket.", [bwNum("r", "Balloon size", 3, 7, 4), bwOpt("a", "Colour", BW_COLOURS, "Red"), bwOpt("b", "Stripe", BW_COLOURS, "Yellow"), bwNum("rise", "Basket gap", 2, 6, 3)],
  (v) => bwSolid((put) => {
    const cy = v.rise + v.r;
    for (let dx = -v.r; dx <= v.r; dx++) for (let dy = -v.r; dy <= v.r; dy++) for (let dz = -v.r; dz <= v.r; dz++) if (dx * dx + dy * dy + dz * dz <= v.r * v.r + 1 && dy > -v.r + 1) put(dx, cy + dy, dz, bwWool(Math.abs(dx + dz) % 2 ? v.b : v.a));
    for (const [x, z] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) for (let y = 1; y < v.rise + 1; y++) put(x, y, z, BW.planks, y > 1);
    for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) put(x, 0, z, BW.planks);
  }));
bwAdd("Fun", "rainbow", "Rainbow", "A big rainbow arch.", [bwNum("r", "Size", 4, 14, 8), bwNum("band", "Band thickness", 1, 2, 1)],
  (v) => bwSolid((put) => { const cols = ["Red", "Orange", "Yellow", "Green", "Blue", "Purple"]; cols.forEach((c, i) => { const R = v.r + (cols.length - 1 - i) * v.band; for (let a = 0; a <= 180; a += 2) { const x = Math.round(Math.cos((a * Math.PI) / 180) * R), y = Math.round(Math.sin((a * Math.PI) / 180) * R); for (let k = 0; k < v.band; k++) put(x, y, 0, bwWool(c), true); } }); }));
bwAdd("Fun", "cake", "Cake", "A layered cake with candles.", [bwNum("layers", "Layers", 1, 4, 3), bwOpt("icing", "Icing", BW_COLOURS, "Pink"), bwOpt("sponge", "Sponge", BW_COLOURS, "White")],
  (v) => { const cells = bwCellsOf((put) => { for (let l = 0; l < v.layers; l++) bwDisc(put, 0, l * 2, 0, Math.max(1, v.layers + 1 - l), bwWool(l % 2 ? v.icing : v.sponge)), bwDisc(put, 0, l * 2 + 1, 0, Math.max(1, v.layers + 1 - l), bwWool(l % 2 ? v.sponge : v.icing)); }), boxes = []; for (let i = 0; i < 4; i++) boxes.push(bwBox([8 + Math.cos(i * 1.57) * 5 - 0.7, v.layers * 32 - 0, 8 + Math.sin(i * 1.57) * 5 - 0.7, 8 + Math.cos(i * 1.57) * 5 + 0.7, v.layers * 32 + 6, 8 + Math.sin(i * 1.57) * 5 + 0.7], "woolWhite"), bwBox([8 + Math.cos(i * 1.57) * 5 - 0.7, v.layers * 32 + 6, 8 + Math.sin(i * 1.57) * 5 - 0.7, 8 + Math.cos(i * 1.57) * 5 + 0.7, v.layers * 32 + 8, 8 + Math.sin(i * 1.57) * 5 + 0.7], "flame")); return { cells, boxes }; });
bwAdd("Fun", "heart", "Big heart", "A heart made of blocks, standing up.", [bwOpt("colour", "Colour", BW_COLOURS, "Red"), bwNum("size", "Size", 1, 3, 1)],
  (v) => bwSolid((put) => { const rows = ["01100110", "11111111", "11111111", "01111110", "00111100", "00011000"]; rows.forEach((row, ry) => [...row].forEach((c, rx) => { if (c === "1") for (let a = 0; a < v.size; a++) for (let b = 0; b < v.size; b++) put(rx * v.size + a, (rows.length - 1 - ry) * v.size + b, 0, bwWool(v.colour)); })); }));
bwAdd("Fun", "portal", "Gateway", "A tall frame with a glowing purple middle.", [bwNum("w", "Width", 3, 7, 4), bwNum("h", "Height", 4, 9, 5), bwOpt("glow", "Glow", ["Purple wool", "Blue wool", "Orange wool", "Green wool", "Lamp"])],
  (v) => bwSolid((put) => { for (let x = 0; x < v.w; x++) for (let y = 0; y < v.h; y++) put(x - Math.floor(v.w / 2), y, 0, x === 0 || x === v.w - 1 || y === 0 || y === v.h - 1 ? BW.darkStone : bwId(v.glow)); }));
bwAdd("Fun", "rocket", "Rocket", "A rocket with fins and a red nose.", [bwNum("h", "Body height", 4, 14, 8), bwOpt("body", "Body", BW_COLOURS, "White"), bwOpt("nose", "Nose and fins", BW_COLOURS, "Red")],
  (v) => bwSolid((put) => {
    for (let y = 2; y < v.h + 2; y++) for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) put(x, y, z, bwWool(y === Math.floor(v.h / 2) + 2 ? v.nose : v.body));
    put(0, v.h + 2, 0, bwWool(v.nose)); put(0, v.h + 3, 0, bwWool(v.nose)); for (let x = -1; x <= 1; x++) put(x, v.h + 2, 0, bwWool(v.nose), true);
    for (const [dx, dz] of [[2, 0], [-2, 0], [0, 2], [0, -2]]) { put(dx, 2, dz, bwWool(v.nose)); put(dx, 1, dz, bwWool(v.nose)); put(dx, 3, dz, bwWool(v.nose)); }
    put(0, 0, 0, BW.lamp); put(0, 1, 0, BW.lamp); put(0, 1, 0, 0); put(-1, 1, 0, BW.lamp); put(1, 1, 0, BW.lamp);
    for (const y of [v.h - 1, v.h]) put(0, y, 2, 0);
  }));
bwAdd("Fun", "pumpkins", "Pumpkins", "A pile of pumpkins.", [bwNum("n", "How many", 1, 9, 4), bwOpt("lit", "One lit up", ["Yes", "No"])],
  (v) => bwSolid((put) => { for (let i = 0; i < v.n; i++) { const x = (i % 3) - 1, z = Math.floor(i / 3) - 1; put(x, 0, z, v.lit === "Yes" && i === 0 ? BW.lamp : BW.pumpkin); } if (v.n > 3) put(0, 1, 0, BW.pumpkin); }));
bwAdd("Fun", "treasure", "Treasure pile", "Gold blocks and a chest.", [bwNum("gold", "Gold blocks", 1, 12, 6)],
  (v) => ({ cells: bwCellsOf((put) => { for (let i = 0; i < v.gold; i++) { const x = (i % 3) - 1 + 1, z = Math.floor(i / 3) % 3, y = Math.floor(i / 9); put(x, y, z, BW.goldBlock); } }), boxes: [bwBox([-24, 0, 1, -10, 10, 15], { top: "chestTop", bottom: "planks", side: "chest" })] }));
