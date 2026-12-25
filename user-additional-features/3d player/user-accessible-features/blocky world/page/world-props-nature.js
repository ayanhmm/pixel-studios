// Blocky world: props of nature (2026-12-25): trees, plants, stones, mushrooms, ice and snow. Recipes for world-props.js. Names start with bw.

const bwLeafId = (n) => bwId(n);

function bwCrown(put, v, h, r) { bwBall(put, 0, h, 0, r, bwLeafId(v.leaves), true, 1.35); }

bwAdd("Nature", "oak", "Oak tree", "A tree with a round crown.", [bwNum("height", "Trunk height", 3, 12, 5), bwNum("crown", "Crown size", 1, 5, 2), bwOpt("leaves", "Leaves", BW_LEAVES), bwOpt("trunk", "Trunk", ["Log", "Birch log"])],
  (v) => bwSolid((put) => { for (let y = 0; y < v.height; y++) put(0, y, 0, bwId(v.trunk)); bwCrown(put, v, v.height, v.crown); }));
bwAdd("Nature", "birch", "Birch tree", "A thin white tree with light leaves.", [bwNum("height", "Trunk height", 4, 14, 7), bwNum("crown", "Crown size", 1, 4, 2), bwOpt("leaves", "Leaves", BW_LEAVES, "Birch leaves")],
  (v) => bwSolid((put) => { for (let y = 0; y < v.height; y++) put(0, y, 0, BW.birchLog); bwCrown(put, v, v.height, v.crown); }));
bwAdd("Nature", "pine", "Pine tree", "A tall tree in rings of needles.", [bwNum("height", "Height", 5, 18, 9), bwNum("width", "Width", 1, 5, 3), bwOpt("snow", "Snow on it", ["No", "Yes"]), bwOpt("needles", "Needles", ["Pine needles", "Jungle leaves", "Leaves"])],
  (v) => {
    const tree = bwSolid((put) => {
      for (let y = 0; y < v.height; y++) put(0, y, 0, BW.log);
      for (let y = 2; y <= v.height; y++) {
        const r = Math.min(v.width, Math.floor((v.height - y + 1) / 2) + (y % 2 ? 0 : 1));
        for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) if (Math.abs(dx) + Math.abs(dz) <= r + (r > 1 ? 1 : 0) && (dx || dz || y >= v.height)) put(dx, y, dz, bwId(v.needles), true);
      }
    });
    // Snow lies as a thin cap on the needles open to the sky (2026-12-25: not the ground's snow block, whose sides are soil: it drew brown bands).
    if (v.snow === "Yes") {
      const full = new Set(tree.cells.map(([x, y, z]) => `${x},${y},${z}`));
      for (const [x, y, z] of tree.cells) if (!full.has(`${x},${y + 1},${z}`)) tree.boxes.push(bwBox([x * 16, (y + 1) * 16, z * 16, (x + 1) * 16, (y + 1) * 16 + 4, (z + 1) * 16], "snowTop"));
    }
    return tree;
  });
bwAdd("Nature", "palm", "Palm tree", "A leaning trunk with a head of long leaves.", [bwNum("height", "Height", 4, 12, 7), bwNum("lean", "Lean", 0, 3, 1), bwOpt("leaves", "Leaves", ["Jungle leaves", "Leaves", "Autumn leaves"])],
  (v) => bwSolid((put) => {
    let x = 0; for (let y = 0; y < v.height; y++) { x = Math.round((y / v.height) * v.lean); put(x, y, 0, BW.log); }
    const L = bwId(v.leaves);
    for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { put(x + dx, v.height, dz, L); put(x + dx * 2, v.height, dz * 2, L); put(x + dx * 3, v.height - 1, dz * 3, L); put(x + dx * 3, v.height - 2, dz * 3, L, true); }
    put(x, v.height, 0, L); put(x, v.height + 1, 0, L);
  }));
bwAdd("Nature", "cactus", "Cactus", "A desert plant with arms.", [bwNum("height", "Height", 2, 8, 4), bwOpt("arms", "Arms", ["None", "One", "Two"], "One")],
  (v) => bwSolid((put) => {
    for (let y = 0; y < v.height; y++) put(0, y, 0, BW.cactus);
    const arm = (s, y) => { put(s, y, 0, BW.cactus); put(s, y + 1, 0, BW.cactus); if (v.height > 5) put(s, y + 2, 0, BW.cactus); };
    if (v.arms !== "None" && v.height > 2) arm(1, Math.floor(v.height / 2) - 1);
    if (v.arms === "Two" && v.height > 3) arm(-1, Math.floor(v.height / 2));
  }));
bwAdd("Nature", "bush", "Bush", "A low round bush, with berries if you like.", [bwNum("size", "Size", 1, 3, 1), bwOpt("leaves", "Leaves", BW_LEAVES), bwOpt("berries", "Berries", ["None", "Red", "Blue", "Yellow", "Pink"])],
  (v) => bwSolid((put) => {
    bwBall(put, 0, v.size, 0, v.size, bwId(v.leaves), true, 1.25);
    if (v.berries !== "None") for (let i = 0; i < 6 * v.size; i++) { const x = Math.round((bwHash(i, 1, 5) - 0.5) * 2 * v.size), z = Math.round((bwHash(i, 2, 5) - 0.5) * 2 * v.size), y = Math.round(bwHash(i, 3, 5) * (v.size * 1.2)); if (Math.abs(x) + Math.abs(z) + y <= v.size * 2) put(x, y, z, bwWool(v.berries), false); }
  }));
bwAdd("Nature", "flowers", "Flower patch", "A patch of small flowers.", [bwNum("count", "Flowers", 1, 16, 7), bwOpt("colour", "Colour", ["Red", "Yellow", "Pink", "Blue", "Purple", "White", "Orange"]), bwOpt("second", "Second colour", ["None", "Red", "Yellow", "Pink", "Blue", "Purple", "White", "Orange"]), bwNum("spread", "Spread", 1, 5, 2)],
  (v) => {
    const boxes = [];
    for (let i = 0; i < v.count; i++) {
      const gx = Math.round((bwHash(i, 1, 21) - 0.5) * 2 * v.spread * 16) + 8, gz = Math.round((bwHash(i, 2, 21) - 0.5) * 2 * v.spread * 16) + 8, tall = 6 + Math.floor(bwHash(i, 3, 21) * 5), col = v.second !== "None" && i % 2 ? v.second : v.colour;
      boxes.push(bwBox([gx - 0.5, 0, gz - 0.5, gx + 0.5, tall, gz + 0.5], "jungleLeaves"), bwBox([gx - 2, tall, gz - 2, gx + 2, tall + 4, gz + 2], "wool" + col));
    }
    return { cells: [], boxes };
  });
bwAdd("Nature", "boulder", "Boulder", "A rounded rock or a heap of them.", [bwNum("size", "Size", 1, 5, 2), bwOpt("stone", "Stone", ["Stone", "Cobblestone", "Mossy cobblestone", "Dark stone", "Gravel", "Sandstone", "Ice", "Terracotta"]), bwNum("lumps", "Lumps", 1, 4, 1)],
  (v) => bwSolid((put) => {
    bwBall(put, 0, v.size - 1, 0, v.size, bwId(v.stone), true, 1.3);
    for (let i = 1; i < v.lumps; i++) bwBall(put, Math.round((bwHash(i, 1, 22) - 0.5) * 2 * v.size), 0, Math.round((bwHash(i, 2, 22) - 0.5) * 2 * v.size), Math.max(1, v.size - 1), bwId(v.stone), true, 1.3);
  }));
bwAdd("Nature", "mushroom", "Big mushroom", "A tall mushroom.", [bwNum("stem", "Stem height", 1, 9, 3), bwNum("cap", "Cap size", 1, 5, 2), bwOpt("colour", "Cap", ["Red with spots", "Pink wool", "Purple wool", "Blue wool", "Orange wool", "Yellow wool"])],
  (v) => bwSolid((put) => {
    for (let y = 0; y < v.stem; y++) put(0, y, 0, BW.mushroomStem);
    const cap = v.colour === "Red with spots" ? BW.mushroomCap : bwId(v.colour);
    for (let dy = 0; dy < 2; dy++) bwDisc(put, 0, v.stem + dy, 0, dy ? Math.max(1, v.cap - 1) : v.cap, cap);
  }));
bwAdd("Nature", "log", "Log or stump", "A stump, or a fallen log.", [bwNum("length", "Length", 1, 10, 4), bwOpt("kind", "Kind", ["Fallen log", "Stump"]), bwOpt("wood", "Wood", ["Log", "Birch log"])],
  (v) => bwSolid((put) => { const b = bwId(v.wood); if (v.kind === "Stump") { for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) if (Math.abs(x) + Math.abs(z) < 3) put(x, 0, z, b); put(0, 1, 0, b); } else for (let i = 0; i < v.length; i++) put(i - Math.floor(v.length / 2), 0, 0, b); }));
bwAdd("Nature", "hedge", "Hedge", "A long, low hedge.", [bwNum("length", "Length", 2, 16, 6), bwNum("height", "Height", 1, 4, 2), bwOpt("leaves", "Leaves", BW_LEAVES)],
  (v) => bwSolid((put) => { for (let x = 0; x < v.length; x++) for (let y = 0; y < v.height; y++) { put(x - Math.floor(v.length / 2), y, 0, bwId(v.leaves)); if (v.height > 1 && y < v.height - 1) { put(x - Math.floor(v.length / 2), y, 1, bwId(v.leaves), true); put(x - Math.floor(v.length / 2), y, -1, bwId(v.leaves), true); } } }));
bwAdd("Nature", "pond", "Pond", "A pool of water with a stony edge.", [bwNum("radius", "Radius", 1, 6, 3), bwOpt("edge", "Edge", ["Gravel", "Cobblestone", "Sand", "Mossy cobblestone", "Dirt"])],
  (v) => bwSolid((put) => { bwDisc(put, 0, 0, 0, v.radius + 1, bwId(v.edge)); bwDisc(put, 0, 0, 0, v.radius, BW.water); }));
bwAdd("Nature", "icespike", "Ice spike", "A spire of ice.", [bwNum("height", "Height", 3, 16, 8), bwNum("base", "Base", 1, 3, 2), bwOpt("ice", "Ice", ["Ice", "Glass", "White wool"])],
  (v) => bwSolid((put) => { for (let y = 0; y < v.height; y++) { const r = Math.max(0, Math.round(v.base * (1 - y / v.height))); for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) if (Math.abs(dx) + Math.abs(dz) <= r + (r > 1 ? 1 : 0)) put(dx, y, dz, bwId(v.ice)); } }));
bwAdd("Nature", "cloud", "Cloud", "A flat puffy cloud.", [bwNum("width", "Width", 3, 12, 6), bwNum("depth", "Depth", 2, 8, 4), bwNum("puffs", "Puffs on top", 0, 4, 2)],
  (v) => bwSolid((put) => {
    const w = v.width, d = v.depth;
    for (let x = 0; x < w; x++) for (let z = 0; z < d; z++) if (!((x === 0 || x === w - 1) && (z === 0 || z === d - 1))) put(x - Math.floor(w / 2), 0, z - Math.floor(d / 2), BW.cloud);
    for (let i = 0; i < v.puffs; i++) put(Math.round((bwHash(i, 1, 23) - 0.5) * (w - 3)), 1, Math.round((bwHash(i, 2, 23) - 0.5) * (d - 2)), BW.cloud);
  }));
bwAdd("Nature", "snowman", "Snowman", "Three snowballs, a carrot nose and stick arms.", [bwOpt("hat", "Hat", ["Black wool", "Red wool", "Blue wool", "None"]), bwOpt("scarf", "Scarf", ["Red", "Green", "Blue", "Yellow", "None"])],
  (v) => bwSolid((put) => {}, [bwBox([2, 0, 2, 14, 12, 14], "snowTop"), bwBox([3.5, 12, 3.5, 12.5, 21, 12.5], "snowTop"), bwBox([5, 21, 5, 11, 27, 11], "snowTop"),
    bwBox([6, 25, 4.5, 7, 26, 5], "woolBlack"), bwBox([9, 25, 4.5, 10, 26, 5], "woolBlack"), bwBox([7.5, 23, 2.5, 8.5, 24, 5], "woolOrange"),
    bwBox([-4, 18, 7.5, 3.5, 19, 8.5], "logSide"), bwBox([12.5, 18, 7.5, 20, 19, 8.5], "logSide"),
    ...(v.hat === "None" ? [] : [bwBox([4.5, 27, 4.5, 11.5, 28, 11.5], "wool" + v.hat.replace(" wool", "")), bwBox([5.5, 28, 5.5, 10.5, 32, 10.5], "wool" + v.hat.replace(" wool", ""))]),
    ...(v.scarf === "None" ? [] : [bwBox([3, 19.5, 3, 13, 21, 13], "wool" + v.scarf)])]));
