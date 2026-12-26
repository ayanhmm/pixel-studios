// Blocky world: buildings and big things (2026-12-25): houses, barn, towers, castle, lighthouse, windmill, pyramid, temple, bridge… Recipes for
// world-props.js. A building's front (its door) is towards +z; x, z = 0 is its middle, y = 0 the floor. Names start with bw.

/** A room-shaped building: w wide (odd), d deep, floors high, a roof (gable, flat, pyramid) and windows. put is bwCellsOf's. */
function bwBuilding(put, o) {
  const hw = (o.w - 1) / 2, z1 = Math.floor(o.d / 2), z0 = z1 - o.d + 1, FH = 4, top = o.floors * FH, wall = bwId(o.wall), corner = /planks/.test(o.wall) ? bwLog(o.wall) : wall;
  const floor = /planks/.test(o.wall) ? wall : BW.planks;
  for (let x = -hw; x <= hw; x++) for (let z = z0; z <= z1; z++) { put(x, -1, z, BW.cobblestone); put(x, 0, z, floor); for (let f = 1; f <= o.floors; f++) put(x, f * FH, z, f === o.floors ? bwId(o.roofBlock) : floor); }
  for (let f = 0; f < o.floors; f++) for (let h = 1; h <= 3; h++) {
    const y = f * FH + h;
    for (let x = -hw; x <= hw; x++) for (let z = z0; z <= z1; z++) {
      const ex = x === -hw || x === hw, ez = z === z0 || z === z1;
      if (!ex && !ez) continue;
      const isCorner = ex && ez; let b = isCorner ? corner : wall;
      const door = f === 0 && z === z1 && Math.abs(x) <= (o.doorW - 1) / 2 && h <= (o.doorW > 1 ? 3 : 2);
      if (door) { b = o.doorW > 1 ? (h === 3 ? bwId("Dark planks") : 0) : BW.door; }
      else if (o.windows !== "No" && !isCorner && h === 2) {
        const along = ez ? x + hw : z - z0, lenA = ez ? o.w : o.d;
        if (along % 2 === 1 && along > 0 && along < lenA - 1 && !(f === 0 && z === z1 && Math.abs(x) <= 1)) b = BW.window;
      }
      put(x, y, z, b);
    }
  }
  const r = (x, y, z, soft) => put(x, y, z, bwId(o.roof), soft);
  if (o.roofKind === "Flat") { for (let x = -hw; x <= hw; x++) for (let z = z0; z <= z1; z++) if (x === -hw || x === hw || z === z0 || z === z1) put(x, top + 1, z, wall); }
  else if (o.roofKind === "Pyramid") {
    for (let k = 0; ; k++) { const xa = -hw - 1 + k, xb = hw + 1 - k, za = z0 - 1 + k, zb = z1 + 1 - k; if (xa > xb || za > zb) break; for (let x = xa; x <= xb; x++) for (let z = za; z <= zb; z++) r(x, top + 1 + k, z, true); }
  } else {
    for (let k = 0; k <= hw; k++) {
      for (let z = z0 - 1; z <= z1 + 1; z++) { r(-hw - 1 + k, top + 1 + k, z, true); r(hw + 1 - k, top + 1 + k, z, true); }
      for (let x = -hw + k; x <= hw - k; x++) { put(x, top + 1 + k, z0, wall); put(x, top + 1 + k, z1, wall); }
    }
    for (let z = z0 - 1; z <= z1 + 1; z++) r(0, top + hw + 2, z, true);
  }
}
const bwHouseParams = (w, d, floors, wall, roof) => [bwNum("w", "Width", 5, 15, w, 2), bwNum("d", "Depth", 4, 13, d), bwNum("floors", "Floors", 1, 4, floors), bwOpt("wall", "Walls", BW_WALLS, wall), bwOpt("roof", "Roof", BW_ROOFS, roof),
  bwOpt("roofKind", "Roof shape", ["Gable", "Flat", "Pyramid"]), bwOpt("windows", "Windows", ["Yes", "No"])];
bwAdd("Buildings", "house", "House", "A house with a door, windows and a roof; as many floors as you like.", bwHouseParams(7, 6, 1, "Oak planks", "Roof"),
  (v) => bwSolid((put) => bwBuilding(put, { ...v, roofBlock: v.wall, doorW: 1 })));
bwAdd("Buildings", "hut", "Small hut", "A tiny hut with a pointed roof.", [bwOpt("wall", "Walls", BW_WALLS, "Birch planks"), bwOpt("roof", "Roof", BW_ROOFS, "Hay bale")],
  (v) => bwSolid((put) => bwBuilding(put, { w: 5, d: 5, floors: 1, wall: v.wall, roofBlock: v.wall, roof: v.roof, roofKind: "Pyramid", windows: "Yes", doorW: 1 })));
bwAdd("Buildings", "barn", "Barn", "A big barn with wide doors.", [bwNum("w", "Width", 7, 15, 9, 2), bwNum("d", "Depth", 6, 13, 9), bwOpt("wall", "Walls", BW_WALLS, "Terracotta"), bwOpt("roof", "Roof", BW_ROOFS, "Dark planks")],
  (v) => bwSolid((put) => bwBuilding(put, { ...v, floors: 1, roofBlock: v.wall, roofKind: "Gable", windows: "No", doorW: 3 })));
bwAdd("Buildings", "tallbuilding", "Tall building", "A modern block of flats or offices, with glass windows.", [bwNum("w", "Width", 5, 13, 7, 2), bwNum("d", "Depth", 5, 11, 7, 2), bwNum("floors", "Floors", 3, 30, 10), bwOpt("wall", "Walls", ["Stone", "White wool", "Brick", "Dark stone", "Terracotta", "Sandstone", "Blue wool"], "Stone"), bwOpt("top", "Top", ["Flat", "Antenna", "Spire"])],
  (v) => bwSolid((put) => {
    const hw = (v.w - 1) / 2, hd = (v.d - 1) / 2, H = v.floors * 3, wl = bwId(v.wall);
    for (let y = 0; y < H; y++) for (let x = -hw; x <= hw; x++) for (let z = -hd; z <= hd; z++) {
      const ex = Math.abs(x) === hw, ez = Math.abs(z) === hd; if (!ex && !ez) continue;
      put(x, y, z, y % 3 === 1 && !(ex && ez) && y > 0 && (ex ? z + hd : x + hw) % 2 === 1 ? BW.glass : wl);
    }
    for (let x = -hw; x <= hw; x++) for (let z = -hd; z <= hd; z++) put(x, H, z, wl);
    put(0, 0, hd, BW.door); put(0, 1, hd, BW.door);
    if (v.top === "Antenna") for (let y = 1; y <= 5; y++) put(0, H + y, 0, BW.darkStone); else if (v.top === "Spire") for (let k = 0; k < 6; k++) bwDisc(put, 0, H + 1 + k, 0, Math.max(0, 2 - Math.floor(k / 2)), wl);
  }));
function bwTower(put, cx, cz, hw, h, wall, top) {
  const w = bwId(wall), p = (x, y, z, b, s) => put(cx + x, y, cz + z, b, s);
  for (let y = 0; y < h; y++) for (let x = -hw; x <= hw; x++) for (let z = -hw; z <= hw; z++) if (Math.abs(x) === hw || Math.abs(z) === hw) p(x, y, z, y % 5 === 3 && (x === 0 || z === 0) && hw > 1 ? BW.window : w);
  for (let x = -hw; x <= hw; x++) for (let z = -hw; z <= hw; z++) p(x, h, z, w);
  if (top === "Battlements") for (let x = -hw; x <= hw; x++) for (let z = -hw; z <= hw; z++) if ((Math.abs(x) === hw || Math.abs(z) === hw) && (x + z) % 2 === 0) p(x, h + 1, z, w);
  if (top === "Pointed roof") for (let k = 0; ; k++) { const a = -hw - 1 + k, b = hw + 1 - k; if (a > b) break; for (let x = a; x <= b; x++) for (let z = a; z <= b; z++) p(x, h + 1 + k, z, BW.roof, true); }
}
bwAdd("Buildings", "tower", "Tower", "A stone tower with a slit window and a door.", [bwNum("hw", "Width", 1, 4, 2), bwNum("h", "Height", 5, 30, 12), bwOpt("wall", "Walls", BW_WALLS, "Cobblestone"), bwOpt("top", "Top", ["Battlements", "Pointed roof", "Flat"])],
  (v) => bwSolid((put) => { bwTower(put, 0, 0, v.hw, v.h, v.wall, v.top); put(0, 0, v.hw, 0); put(0, 1, v.hw, 0); put(0, 2, v.hw, bwId("Dark planks")); }));
bwAdd("Buildings", "castle", "Castle", "Walls, four corner towers, a gate and a tall keep.", [bwNum("hw", "Size", 4, 9, 6), bwNum("wallH", "Wall height", 3, 8, 4), bwNum("towerH", "Tower height", 6, 18, 9), bwOpt("wall", "Stone", BW_WALLS, "Cobblestone"), bwOpt("keep", "Keep", ["Yes", "No"])],
  (v) => bwSolid((put) => {
    const w = bwId(v.wall), n = v.hw;
    for (let i = -n; i <= n; i++) for (const [x, z] of [[i, -n], [i, n], [-n, i], [n, i]]) {
      for (let y = 0; y < v.wallH; y++) put(x, y, z, w);
      if (i % 2 === 0) put(x, v.wallH, z, w);
    }
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) bwTower(put, sx * n, sz * n, 1, v.towerH, v.wall, "Battlements");
    for (let x = -1; x <= 1; x++) for (let y = 0; y < 4; y++) put(x, y, n, y === 3 ? bwId("Dark planks") : 0);
    if (v.keep === "Yes") bwTower(put, 0, -Math.floor(n / 2), 2, v.towerH + 4, v.wall, "Battlements");
  }));
bwAdd("Buildings", "wall", "Wall or gate", "A long wall, with a gate if you want one.", [bwNum("length", "Length", 3, 24, 10), bwNum("height", "Height", 2, 8, 4), bwOpt("wall", "Stone", BW_WALLS, "Cobblestone"), bwOpt("gate", "Gate", ["None", "Arch"], "Arch")],
  (v) => bwSolid((put) => {
    const w = bwId(v.wall), a = -Math.floor(v.length / 2);
    for (let i = 0; i < v.length; i++) for (let z = -1; z <= 0; z++) { for (let y = 0; y < v.height; y++) put(a + i, y, z, w); if (i % 2 === 0) put(a + i, v.height, z, w); }
    if (v.gate === "Arch") for (let x = -1; x <= 1; x++) for (let z = -1; z <= 0; z++) for (let y = 0; y < Math.min(3, v.height - 1); y++) put(x, y, z, 0);
  }));
bwAdd("Buildings", "lighthouse", "Lighthouse", "A tall striped tower with a lamp on top.", [bwNum("h", "Height", 9, 26, 15), bwOpt("a", "Stripe", BW_COLOURS, "Red"), bwOpt("b", "Other stripe", BW_COLOURS, "White")],
  (v) => bwSolid((put) => {
    for (let y = 0; y < v.h; y++) { const hw = y < v.h * 0.55 ? 2 : 1, c = bwWool(Math.floor(y / 3) % 2 ? v.b : v.a); for (let x = -hw; x <= hw; x++) for (let z = -hw; z <= hw; z++) if (Math.abs(x) === hw || Math.abs(z) === hw) put(x, y, z, c); }
    for (let x = -2; x <= 2; x++) for (let z = -2; z <= 2; z++) { put(x, v.h, z, BW.darkStone); if (Math.abs(x) === 2 || Math.abs(z) === 2) put(x, v.h + 1, z, (x + z) % 2 ? BW.glass : 0); }
    put(0, v.h + 1, 0, BW.lamp); for (let x = -2; x <= 2; x++) for (let z = -2; z <= 2; z++) put(x, v.h + 3, z, BW.darkStone); bwDisc(put, 0, v.h + 4, 0, 1, BW.darkStone); put(0, v.h + 5, 0, BW.darkStone);
    put(0, 0, 2, 0); put(0, 1, 2, 0);
  }));
bwAdd("Buildings", "windmill", "Windmill", "A tapering tower with four turning sails (frozen in place).", [bwNum("h", "Height", 6, 14, 8), bwOpt("wall", "Walls", BW_WALLS, "Cobblestone"), bwOpt("roof", "Roof", BW_ROOFS, "Dark planks")],
  (v) => {
    const cells = bwCellsOf((put) => {
      for (let y = 0; y < v.h; y++) { const hw = y < v.h * 0.6 ? 2 : 1; for (let x = -hw; x <= hw; x++) for (let z = -hw; z <= hw; z++) if (Math.abs(x) === hw || Math.abs(z) === hw) put(x, y, z, bwId(v.wall)); }
      for (let k = 0; k < 3; k++) for (let x = -2 + k; x <= 2 - k; x++) for (let z = -2 + k; z <= 2 - k; z++) put(x, v.h + k, z, bwId(v.roof));
      put(0, 0, 2, 0); put(0, 1, 2, bwId("Dark planks"));
    });
    const hy = (v.h - 2) * 16 + 8, fz = 3 * 16 + 1;
    return { cells, boxes: [bwBox([6, hy - 4, fz, 10, hy + 4, fz + 4], "planks"), bwBox([7, hy - 44, fz + 1, 9, hy + 44, fz + 3], "planks"), bwBox([8 - 44, hy - 1, fz + 1, 8 + 44, hy + 1, fz + 3], "planks"),
      bwBox([9, hy + 8, fz + 1.5, 17, hy + 40, fz + 2.5], "woolWhite"), bwBox([-1, hy - 40, fz + 1.5, 7, hy - 8, fz + 2.5], "woolWhite"), bwBox([9, hy - 9, fz + 1.5, 41, hy - 1, fz + 2.5], "woolWhite"), bwBox([-33, hy + 1, fz + 1.5, 7, hy + 9, fz + 2.5], "woolWhite")] };
  });
bwAdd("Buildings", "pyramid", "Pyramid", "A stepped pyramid with a doorway.", [bwNum("size", "Base size", 5, 25, 13, 2), bwOpt("stone", "Stone", ["Sandstone", "Stone", "Cobblestone", "Red sand", "Gold block", "Mossy cobblestone"]), bwNum("step", "Step height", 1, 3, 1)],
  (v) => bwSolid((put) => {
    const half = (v.size - 1) / 2;
    for (let k = 0; Math.floor(k / v.step) <= half; k++) { const r = half - Math.floor(k / v.step); for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) put(x, k, z, bwId(v.stone)); }
    for (let z = Math.max(0, half - 4); z <= half; z++) { put(0, 0, z, 0); put(0, 1, z, 0); }
  }));
bwAdd("Buildings", "temple", "Temple", "A columned temple on steps.", [bwNum("columns", "Columns each side", 2, 6, 4), bwNum("h", "Column height", 3, 8, 5), bwOpt("stone", "Stone", ["Sandstone", "White wool", "Stone", "Cobblestone", "Gold block"])],
  (v) => bwSolid((put) => {
    const b = bwId(v.stone), hw = v.columns + 1, hd = v.columns * 2 - 1;
    for (let k = 0; k < 2; k++) for (let x = -hw - 1 + k; x <= hw + 1 - k; x++) for (let z = -hd - 1 + k; z <= hd + 1 - k; z++) put(x, k, z, b);
    for (let i = 0; i < v.columns; i++) for (const x of [-hw, hw]) for (let y = 2; y < 2 + v.h; y++) { const z = -hd + Math.round((i * 2 * hd) / Math.max(1, v.columns - 1)); put(x, y, z, b); }
    for (let x = -hw; x <= hw; x++) for (let z = -hd; z <= hd; z++) put(x, 2 + v.h, z, b);
    for (let k = 0; k < Math.ceil(hw / 1); k++) for (let x = -hw + k; x <= hw - k; x++) { put(x, 3 + v.h + k, hd, b); put(x, 3 + v.h + k, -hd, b); }
  }));
bwAdd("Buildings", "bridge", "Bridge", "A bridge with rails and supports.", [bwNum("length", "Length", 4, 28, 12), bwNum("height", "Height above ground", 1, 6, 2), bwNum("width", "Width", 1, 5, 3, 2), bwOpt("wood", "Made of", ["Oak planks", "Birch planks", "Dark planks", "Cobblestone", "Brick"]), bwOpt("rails", "Rails", ["Yes", "No"])],
  (v) => bwSolid((put) => {
    const a = -Math.floor(v.length / 2), hw = (v.width - 1) / 2, b = bwId(v.wood), L = /planks/.test(v.wood) ? bwLog(v.wood) : b;
    for (let i = 0; i < v.length; i++) for (let z = -hw; z <= hw; z++) {
      put(a + i, v.height, z, b);
      if (v.rails === "Yes" && Math.abs(z) === hw) put(a + i, v.height + 1, z, i % 3 === 0 ? L : b);
    }
    for (let i = 0; i < v.length; i += 4) for (const z of [-hw, hw]) for (let y = 0; y < v.height; y++) put(a + i, y, z, L);
  }));
bwAdd("Buildings", "archway", "Archway", "A big gateway.", [bwNum("width", "Opening", 1, 7, 3, 2), bwNum("height", "Height", 3, 10, 5), bwOpt("stone", "Stone", BW_WALLS, "Cobblestone")],
  (v) => bwSolid((put) => { const hw = (v.width - 1) / 2; for (let y = 0; y <= v.height; y++) for (let x = -hw - 2; x <= hw + 2; x++) if (y === v.height || Math.abs(x) > hw) put(x, y, 0, bwId(v.stone)); for (let x = -hw - 2; x <= hw + 2; x += 2) put(x, v.height + 1, 0, bwId(v.stone)); }));
bwAdd("Buildings", "ruins", "Ruins", "Broken walls and pillars.", [bwNum("size", "Size", 3, 11, 7), bwNum("tall", "Tallest wall", 2, 7, 4), bwOpt("stone", "Stone", ["Mossy cobblestone", "Cobblestone", "Stone", "Sandstone", "Dark stone"]), bwNum("seed", "Another ruin", 1, 20, 1)],
  (v) => bwSolid((put) => {
    const hw = Math.floor(v.size / 2);
    for (let i = -hw; i <= hw; i++) for (const [x, z] of [[i, -hw], [i, hw], [-hw, i], [hw, i]]) { const h = Math.floor(wdHash(x + v.seed, z, 41) * (v.tall + 1)); for (let y = 0; y < h; y++) put(x, y, z, bwId(wdHash(x, z + y, 42) > 0.7 ? "Mossy cobblestone" : v.stone)); }
    for (const [x, z] of [[-hw, -hw], [hw, hw], [hw, -hw], [-hw, hw]]) for (let y = 0; y < v.tall + 1; y++) put(x, y, z, bwId(v.stone));
  }));
bwAdd("Buildings", "stall", "Market stall", "A stall with a striped awning and goods on the counter.", [bwNum("w", "Width", 3, 9, 5, 2), bwOpt("a", "Awning", BW_COLOURS, "Red"), bwOpt("b", "Stripe", BW_COLOURS, "White"), bwOpt("goods", "Goods", ["Pumpkin", "Hay bale", "Bookshelf", "Gold block", "Crate"])],
  (v) => bwSolid((put) => {
    const hw = (v.w - 1) / 2;
    for (const x of [-hw, hw]) for (const z of [-1, 1]) for (let y = 0; y < 3; y++) put(x, y, z, BW.log);
    for (let x = -hw; x <= hw; x++) { for (let z = -1; z <= 1; z++) put(x, 3, z, bwWool((x + hw) % 2 ? v.b : v.a)); put(x, 2, 2, bwWool((x + hw) % 2 ? v.b : v.a)); put(x, 0, 1, BW.planks); put(x, 1, 1, v.goods === "Crate" ? BW.planks : bwId(v.goods), x % 2 === 0); }
  }));
bwAdd("Buildings", "fountain", "Fountain", "A stone basin with a jet of water.", [bwNum("r", "Radius", 2, 5, 3), bwOpt("stone", "Stone", ["Cobblestone", "Stone", "Sandstone", "Mossy cobblestone", "Brick"])],
  (v) => bwSolid((put) => { bwDisc(put, 0, 0, 0, v.r + 1, bwId(v.stone)); bwDisc(put, 0, 1, 0, v.r + 1, bwId(v.stone)); bwDisc(put, 0, 1, 0, v.r, BW.water); for (let y = 0; y <= v.r + 1; y++) put(0, y, 0, bwId(v.stone)); put(0, v.r + 2, 0, BW.water); bwDisc(put, 0, v.r, 0, 1, bwId(v.stone), true); }));
bwAdd("Buildings", "steps", "Steps", "A flight of steps.", [bwNum("count", "Steps", 2, 14, 6), bwNum("width", "Width", 1, 9, 3, 2), bwOpt("stone", "Stone", BW_WALLS, "Cobblestone")],
  (v) => bwSolid((put) => { const hw = (v.width - 1) / 2; for (let i = 0; i < v.count; i++) for (let y = 0; y <= i; y++) for (let x = -hw; x <= hw; x++) put(x, y, -i, bwId(v.stone)); }));
