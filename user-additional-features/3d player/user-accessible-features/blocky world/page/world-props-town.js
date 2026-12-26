// Blocky world: a town's buildings and street things (2026-12-26, owner: "a town kit"): shops with a sign and a striped awning, narrow town
// houses, a clock tower, a flower box and a post box. Recipes for world-props.js; the ready street is BW_CENTRES.town (world-structures.js). Names start with bw.

/** The pictures on shop signs, 9 × 7: each letter a colour of BW_SIGN_TONES, a dot is nothing. Pictures, not words, so a town fits a video in any language. */
const BW_SIGNS = {
  Bread: ["..ooooo..", ".oyoyoyo.", "ooyoyoyoo", "ooooooooo", "ooooooooo", ".ooooooo.", "........."],
  Fruit: [".....g...", "....g....", "..rr.rr..", ".rrrrrrr.", ".rrwrrrr.", ".rrrrrrr.", "..rrrrr.."],
  Books: [".........", "rrrr.bbbb", "rwwr.bwwb", "rwwr.bwwb", "rwwr.bwwb", "rrrr.bbbb", "........."],
  Flowers: ["...ppp...", "..ppypp..", "...ppp...", "....g....", ".gg.g.gg.", "..ggggg..", "....g...."],
  Tea: ["..w..w...", "...w..w..", ".bbbbbb..", ".bbbbbbbb", ".bbbbbb.b", ".bbbbbbbb", "..bbbb..."],
  Clothes: [".bb...bb.", "bbbb.bbbb", "bbbbbbbbb", "..bbbbb..", "..bbbbb..", "..bbbbb..", "..bbbbb.."],
};
const BW_SIGN_TONES = { o: "woolOrange", y: "woolYellow", r: "woolRed", g: "woolGreen", b: "woolBlue", p: "woolPink", w: "woolWhite" };
const BW_SHOP_GOODS = { Bread: BW.hayBale, Fruit: BW.pumpkin, Books: BW.bookshelf, Flowers: BW.cherryLeaves, Tea: BW.planks, Clothes: BW.pinkWool };
/** A sign's picture as thin boxes: x, y of its lower left corner and z of the wall, all in pixels. */
const bwSign = (kind, x, y, z, px = 2) => BW_SIGNS[kind].flatMap((row, j) => [...row].flatMap((c, i) => c === "." ? [] : [bwBox([x + i * px, y + (6 - j) * px, z, x + (i + 1) * px, y + (7 - j) * px, z + 2], BW_SIGN_TONES[c])]));

bwAdd("Buildings", "shop", "Shop", "A shop with a big window, a striped awning and a picture sign of what it sells.",
  [bwNum("w", "Width", 5, 11, 7, 2), bwNum("d", "Depth", 4, 9, 5), bwOpt("sells", "Sells", Object.keys(BW_SIGNS)), bwOpt("a", "Awning", BW_COLOURS, "Red"), bwOpt("b", "Stripe", BW_COLOURS, "White"),
    bwOpt("wall", "Walls", BW_WALLS, "Brick"), bwNum("floors", "Floors", 1, 3, 2), bwOpt("roof", "Roof", BW_ROOFS, "Dark planks"), bwOpt("roofKind", "Roof shape", ["Flat", "Gable", "Pyramid"])],
  (v) => {
    const hw = (v.w - 1) / 2, front = Math.floor(v.d / 2);
    const cells = bwCellsOf((put) => {
      bwBuilding(put, { ...v, roofBlock: v.wall, doorW: 1, windows: "Yes" });
      for (const y of [1, 2, 3]) for (let x = -hw + 1; x < hw; x++) put(x, y, front, y === 3 ? bwId("Dark planks") : x === hw - 1 ? BW.door : y === 1 ? BW_SHOP_GOODS[v.sells] : BW.glass);   // the shop window with its goods, its door at the right
      for (let x = -hw; x <= hw; x++) put(x, 3, front + 1, bwWool((x + hw) % 2 ? v.b : v.a));
      for (let x = -1; x <= 1; x++) put(x, 4, front, bwId("Dark planks"));
    });
    return { cells, boxes: bwSign(v.sells, -1, 65, (front + 1) * 16) };
  });

bwAdd("Buildings", "townhouse", "Town house", "A narrow, tall house to stand in a row on a street.",
  [bwNum("w", "Width", 5, 9, 5, 2), bwNum("d", "Depth", 4, 9, 5), bwNum("floors", "Floors", 2, 5, 3), bwOpt("wall", "Walls", BW_WALLS, "White wool"), bwOpt("roof", "Roof", BW_ROOFS), bwOpt("roofKind", "Roof shape", ["Gable", "Flat", "Pyramid"]),
    bwOpt("flowers", "Flowers at the windows", ["Red", "Pink", "Yellow", "White", "None"])],
  (v) => {
    const hw = (v.w - 1) / 2, front = Math.floor(v.d / 2), boxes = [];
    if (v.flowers !== "None") for (let f = 1; f < v.floors; f++) for (let x = -hw + 1; x < hw; x += 2) boxes.push(bwBox([x * 16, f * 64 + 27, (front + 1) * 16, x * 16 + 16, f * 64 + 32, (front + 1) * 16 + 5], "darkPlanks"),
      ...[1, 6, 11].map((p) => bwBox([x * 16 + p, f * 64 + 32, (front + 1) * 16 + 1, x * 16 + p + 4, f * 64 + 36, (front + 1) * 16 + 4], bwWoolTile(v.flowers))));
    return bwSolid((put) => bwBuilding(put, { ...v, roofBlock: v.wall, doorW: 1, windows: "Yes" }), boxes);
  });

bwAdd("Buildings", "clocktower", "Clock tower", "A tower with a clock on each side and a pointed roof.",
  [bwNum("h", "Height", 8, 24, 13), bwOpt("stone", "Stone", BW_WALLS, "Sandstone"), bwOpt("roof", "Roof", BW_ROOFS), bwNum("hour", "Hour", 1, 12, 10)],
  (v) => {
    const boxes = [], y0 = (v.h - 3) * 16 - 2, face = (side, a0, b0, a1, b1, d, t) => {   // a piece of a clock: a along the wall, b up, d how far it stands out
      const c = 8, out = 48 + d, y = [y0 + 18 + b0, y0 + 18 + b1];
      boxes.push(bwBox(side === 0 ? [c + a0, y[0], out - 1, c + a1, y[1], out] : side === 1 ? [c - a1, y[0], 16 - out, c - a0, y[1], 17 - out] : side === 2 ? [out - 1, y[0], c - a1, out, y[1], c - a0] : [16 - out, y[0], c + a0, 17 - out, y[1], c + a1], t));
    };
    const ang = (v.hour / 12) * Math.PI * 2;
    for (let side = 0; side < 4; side++) {
      face(side, -16, -16, 16, 16, 1, "darkPlanks"); face(side, -14, -14, 14, 14, 2, "woolWhite"); face(side, -1, 0, 1, 12, 3, "woolBlack");
      for (let k = 0; k < 4; k++) { const a = Math.round(Math.sin(ang) * k * 2), b = Math.round(Math.cos(ang) * k * 2); face(side, a - 1, b - 1, a + 1, b + 1, 3, "woolBlack"); }
      for (const [a, b] of [[0, 12], [12, 0], [0, -12], [-12, 0]]) face(side, a - 1, b - 1, a + 1, b + 1, 3, "darkStone");
    }
    return bwSolid((put) => {
      const st = bwId(v.stone);
      for (let y = 0; y < v.h; y++) for (let x = -2; x <= 2; x++) for (let z = -2; z <= 2; z++) if (Math.abs(x) === 2 || Math.abs(z) === 2) put(x, y, z, st);
      for (let y = 0; y < 2; y++) put(0, y, 2, BW.door);
      for (const y of [4, 5]) for (const [x, z] of [[0, 2], [0, -2], [2, 0], [-2, 0]]) if (y < v.h - 5) put(x, y, z, BW.glass);
      for (let k = 0; k <= 3; k++) for (let x = -3 + k; x <= 3 - k; x++) for (let z = -3 + k; z <= 3 - k; z++) put(x, v.h + k, z, bwId(v.roof));
      put(0, v.h + 4, 0, BW.goldBlock);
    }, boxes);
  });

bwAdd("Outdoors", "planter", "Flower box", "A wooden box full of flowers, for a street or a doorstep.", [bwNum("len", "Length (blocks)", 1, 5, 2), bwOpt("a", "Flowers", BW_COLOURS, "Red"), bwOpt("b", "And", BW_COLOURS, "Yellow"), bwOpt("wood", "Wood", BW_WOODS, "Dark planks")],
  (v) => { const L = v.len * 16, boxes = [bwBox([0, 0, 3, L, 9, 13], bwTileOf(v.wood)), bwBox([1, 9, 4, L - 1, 10, 12], "dirt")];
    for (let i = 0; i < v.len * 4; i++) { const x = i * 4 + 1, z = i % 2 ? 9 : 5, h = 14 + Math.floor(wdHash(i, 3, 5) * 5); boxes.push(bwBox([x, 10, z, x + 1, h, z + 1], "leaves"), bwBox([x - 1, h, z - 1, x + 2, h + 3, z + 2], bwWoolTile(i % 3 === 1 ? v.b : v.a))); }
    return { cells: [], boxes }; });

bwAdd("Outdoors", "postbox", "Post box", "A round-topped box for letters.", [bwOpt("colour", "Colour", BW_COLOURS, "Red")],
  (v) => { const t = bwWoolTile(v.colour); return { cells: [], boxes: [bwBox([4, 0, 4, 12, 2, 12], "woolBlack"), bwBox([3, 2, 3, 13, 20, 13], t), bwBox([4, 20, 4, 12, 22, 12], t), bwBox([5, 15, 13, 11, 17, 13.5], "woolBlack")] }; });
