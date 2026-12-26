// Blocky world: more blocks (2026-12-25, owner: "a lot of things can be made"). The tiles and blocks added to the first set
// (world-blocks.js puts them after its own, so a picture made before still reads the same). Every tile is painted from colours and
// noise, ours. 37 tiles: the atlas is full at 64. bwMoreTiles(noisy) gives the painters of one tile. Names start with bw.

const BW_MORE_TILES = ["birchSide", "birchTop", "birchPlanks", "darkPlanks", "brick", "sandBand", "sandTopBand", "glass", "gravel", "clay", "ice", "redSand", "terracotta",
  "woolRed", "woolOrange", "woolYellow", "woolGreen", "woolBlue", "woolPurple", "woolPink", "woolWhite", "woolBlack", "gold",
  "bookshelf", "hayTop", "haySide", "pumpkinTop", "pumpkinSide", "lamp", "darkStone", "mossy",
  "birchLeaves", "autumnLeaves", "cherryLeaves", "jungleLeaves", "jungleGrassTop", "dryGrassTop"];

/** Blocks added: [name, top, bottom, side]. */
const BW_MORE_BLOCKS = [
  ["Birch log", "birchTop", "birchTop", "birchSide"], ["Birch planks", "birchPlanks", "birchPlanks", "birchPlanks"], ["Dark planks", "darkPlanks", "darkPlanks", "darkPlanks"],
  ["Brick", "brick", "brick", "brick"], ["Sandstone", "sandTopBand", "sandTopBand", "sandBand"], ["Glass", "glass", "glass", "glass"], ["Gravel", "gravel", "gravel", "gravel"],
  ["Clay", "clay", "clay", "clay"], ["Ice", "ice", "ice", "ice"], ["Red sand", "redSand", "redSand", "redSand"], ["Terracotta", "terracotta", "terracotta", "terracotta"],
  ["Red wool", "woolRed", "woolRed", "woolRed"], ["Orange wool", "woolOrange", "woolOrange", "woolOrange"], ["Yellow wool", "woolYellow", "woolYellow", "woolYellow"],
  ["Green wool", "woolGreen", "woolGreen", "woolGreen"], ["Blue wool", "woolBlue", "woolBlue", "woolBlue"], ["Purple wool", "woolPurple", "woolPurple", "woolPurple"],
  ["Pink wool", "woolPink", "woolPink", "woolPink"], ["White wool", "woolWhite", "woolWhite", "woolWhite"], ["Black wool", "woolBlack", "woolBlack", "woolBlack"],
  ["Gold block", "gold", "gold", "gold"], ["Bookshelf", "planks", "planks", "bookshelf"], ["Hay bale", "hayTop", "hayTop", "haySide"], ["Pumpkin", "pumpkinTop", "pumpkinTop", "pumpkinSide"],
  ["Lamp", "lamp", "lamp", "lamp"], ["Dark stone", "darkStone", "darkStone", "darkStone"], ["Mossy cobblestone", "mossy", "mossy", "mossy"],
  ["Birch leaves", "birchLeaves", "birchLeaves", "birchLeaves"], ["Autumn leaves", "autumnLeaves", "autumnLeaves", "autumnLeaves"], ["Cherry leaves", "cherryLeaves", "cherryLeaves", "cherryLeaves"],
  ["Jungle leaves", "jungleLeaves", "jungleLeaves", "jungleLeaves"], ["Jungle grass", "jungleGrassTop", "dirt", "grassSide"], ["Dry grass", "dryGrassTop", "dirt", "dirt"]];

/** The painters for the tiles above: each (x, y) → [r, g, b]. noisy(x, y, colour, amount) is the tile's own grain. */
function bwMoreTiles(noisy) {
  const wool = (c) => (x, y) => noisy(x, y, (x + y) % 5 === 0 ? c.map((v) => v * 0.93) : c, 0.05);
  const leaves = (a, b) => (x, y) => noisy(x, y, wdHash(x, y, 9) > 0.7 ? a : b, 0.13);
  return {
    birchSide: (x, y) => noisy(x, y, (x * 3 + y * 7) % 11 === 0 && wdHash(x, y, 3) > 0.3 ? [52, 48, 44] : [226, 222, 206], 0.04),
    birchTop: (x, y) => { const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); return noisy(x, y, d > 6 ? [216, 212, 196] : Math.floor(d) % 2 ? [200, 176, 120] : [178, 150, 98], 0.04); },
    birchPlanks: (x, y) => noisy(x, y, y % 4 === 3 ? [190, 164, 108] : (x + (y >> 2) * 5) % 16 === 0 ? [200, 174, 116] : [214, 190, 132], 0.05),
    darkPlanks: (x, y) => noisy(x, y, y % 4 === 3 ? [48, 32, 18] : (x + (y >> 2) * 5) % 16 === 0 ? [60, 40, 22] : [74, 50, 28], 0.05),
    brick: (x, y) => { const row = y >> 2, edge = y % 4 === 3 || (x + (row % 2) * 4) % 8 === 7; return noisy(x, y, edge ? [190, 184, 176] : [158, 74, 58], 0.07); },
    sandBand: (x, y) => noisy(x, y, y > 11 || y === 4 ? [196, 178, 122] : [226, 212, 158], 0.05),
    sandTopBand: (x, y) => noisy(x, y, x < 1 || x > 14 || y < 1 || y > 14 ? [196, 178, 122] : [224, 210, 156], 0.04),
    glass: (x, y) => (x < 1 || x > 14 || y < 1 || y > 14 ? [190, 220, 232] : noisy(x, y, x + y === 7 || x + y === 9 ? [240, 250, 255] : [206, 232, 244], 0.03)),
    gravel: (x, y) => noisy(x, y, wdHash(x >> 1, y >> 1, 12) > 0.5 ? [150, 146, 142] : [118, 114, 110], 0.1),
    clay: (x, y) => noisy(x, y, [160, 166, 178], 0.05),
    ice: (x, y) => noisy(x, y, (x * 2 + y) % 11 === 0 ? [220, 240, 255] : [166, 208, 244], 0.04),
    redSand: (x, y) => noisy(x, y, [196, 106, 52], 0.07),
    terracotta: (x, y) => noisy(x, y, y % 6 < 2 ? [176, 98, 62] : y % 6 < 4 ? [196, 126, 84] : [150, 84, 56], 0.04),
    woolRed: wool([194, 48, 48]), woolOrange: wool([232, 134, 38]), woolYellow: wool([240, 206, 56]), woolGreen: wool([84, 164, 56]), woolBlue: wool([54, 94, 190]),
    woolPurple: wool([128, 66, 168]), woolPink: wool([240, 140, 176]), woolWhite: wool([238, 238, 236]), woolBlack: wool([36, 36, 42]),
    gold: (x, y) => noisy(x, y, x < 1 || x > 14 || y < 1 || y > 14 ? [210, 160, 30] : (x + y) % 8 < 2 ? [255, 240, 140] : [246, 204, 58], 0.04),
    bookshelf: (x, y) => (y < 2 || y > 13 || y === 7 || y === 8 ? noisy(x, y, [162, 130, 78], 0.05) : noisy(x, y, [[170, 50, 44], [52, 90, 158], [60, 128, 70], [190, 150, 50], [110, 60, 130]][Math.floor(x / 3) % 5], 0.1)),
    hayTop: (x, y) => noisy(x, y, x < 2 || x > 13 || y < 2 || y > 13 ? [170, 130, 40] : [214, 176, 64], 0.08),
    haySide: (x, y) => noisy(x, y, x % 8 === 3 || y === 7 ? [168, 128, 38] : [222, 186, 70], 0.08),
    pumpkinTop: (x, y) => noisy(x, y, (x - 7.5) ** 2 + (y - 7.5) ** 2 < 4 ? [90, 120, 40] : [220, 120, 20], 0.06),
    pumpkinSide: (x, y) => noisy(x, y, x % 5 === 0 ? [180, 90, 10] : [232, 134, 24], 0.06),
    lamp: (x, y) => noisy(x, y, x < 2 || x > 13 || y < 2 || y > 13 ? [196, 150, 60] : [255, 232, 150], 0.04),
    darkStone: (x, y) => noisy(x, y, wdHash(x, y, 14) > 0.85 ? [44, 40, 52] : [60, 56, 68], 0.1),
    mossy: (x, y) => { const edge = (x + (y >> 3) * 3) % 5 === 0 || y % 8 === 0, m = wdHash(x >> 1, y >> 1, 15) > 0.55; return noisy(x, y, m ? [74, 120, 56] : edge ? [84, 84, 84] : [128, 128, 128], 0.07); },
    birchLeaves: leaves([88, 150, 60], [120, 180, 70]),
    autumnLeaves: (x, y) => noisy(x, y, [[200, 90, 30], [220, 150, 40], [170, 60, 30]][Math.floor(wdHash(x, y, 16) * 3)], 0.1),
    cherryLeaves: (x, y) => noisy(x, y, wdHash(x, y, 17) > 0.6 ? [226, 130, 170] : [244, 178, 204], 0.08),
    jungleLeaves: leaves([20, 110, 30], [40, 150, 44]),
    jungleGrassTop: (x, y) => noisy(x, y, [60, 170, 48], 0.14),
    dryGrassTop: (x, y) => noisy(x, y, [172, 164, 76], 0.12),
  };
}
