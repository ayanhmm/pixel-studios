// Blocky world: the blocks (2026-12-25). Every block's picture is painted here, in code, from colours and noise: our own, nothing of
// anyone else's. 16×16-pixel tiles in one 128×128 atlas. A block names the tiles of its top, bottom and sides. Names start with bw.

const BW_TILES = ["grassTop", "grassSide", "dirt", "stone", "sand", "water", "logSide", "logTop", "leaves", "snowTop", "snowSide", "planks", "cobble", "roof",
  "window", "door", "cactusSide", "cactusTop", "pineLeaves", "chest", "chestTop", "torch", "flame", "path", "mushTop", "mushStem", "cloud", ...BW_MORE_TILES];
const bwTile = (n) => BW_TILES.indexOf(n);

/** Blocks by id: [name, top, bottom, side] (tile names); id 0 is air. */
const BW_BLOCKS = [null,
  ["Grass", "grassTop", "dirt", "grassSide"], ["Dirt", "dirt", "dirt", "dirt"], ["Stone", "stone", "stone", "stone"], ["Sand", "sand", "sand", "sand"], ["Water", "water", "water", "water"],
  ["Log", "logTop", "logTop", "logSide"], ["Leaves", "leaves", "leaves", "leaves"], ["Snow", "snowTop", "dirt", "snowSide"], ["Planks", "planks", "planks", "planks"],
  ["Cobblestone", "cobble", "cobble", "cobble"], ["Roof", "roof", "roof", "roof"], ["Window", "window", "window", "window"], ["Door", "door", "door", "door"],
  ["Cactus", "cactusTop", "cactusTop", "cactusSide"], ["Pine needles", "pineLeaves", "pineLeaves", "pineLeaves"], ["Path", "path", "dirt", "dirt"], ["Cloud", "cloud", "cloud", "cloud"],
  ["Mushroom cap", "mushTop", "mushStem", "mushTop"], ["Mushroom stem", "mushStem", "mushStem", "mushStem"], ...BW_MORE_BLOCKS];
const BW = Object.fromEntries(BW_BLOCKS.map((b, i) => (b ? [b[0].toLowerCase().replace(/ (.)/g, (_, c) => c.toUpperCase()), i] : ["air", 0])));   // BW.grass = 1 …

/** A number from 0 to 1 for a place and a seed, always the same. */
function bwHash(x, y, s = 0) {
  let h = (Math.imul(x | 0, 374761393) + Math.imul(y | 0, 668265263) + Math.imul(s | 0, 2147483647)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}

/** The atlas picture (a 128×128 canvas, 8 × 8 tiles). */
function bwAtlas() {
  const cv = document.createElement("canvas");
  cv.width = cv.height = 128;
  const g = cv.getContext("2d");
  const mix = (c, k) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * k))));
  BW_TILES.forEach((name, i) => {
    const ox = (i % 8) * 16, oy = Math.floor(i / 8) * 16;
    const put = (x, y, c) => { g.fillStyle = `rgb(${c[0]},${c[1]},${c[2]})`; g.fillRect(ox + x, oy + y, 1, 1); };
    const noisy = (x, y, c, amt) => mix(c, 1 + (bwHash(x, y, i) - 0.5) * 2 * amt);
    const each = (f) => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) put(x, y, f(x, y)); };
    const DIRT = [134, 96, 67], GRASS = [98, 162, 58], SNOW = [244, 249, 255], PLANK = [162, 130, 78];
    const kinds = {
      grassTop: (x, y) => noisy(x, y, GRASS, 0.13),
      grassSide: (x, y) => (y < 3 + (bwHash(x, 0, 7) < 0.45 ? 1 : 0) ? noisy(x, y, GRASS, 0.13) : noisy(x, y, DIRT, 0.14)),
      dirt: (x, y) => noisy(x, y, bwHash(x, y, 3) > 0.9 ? [100, 70, 48] : DIRT, 0.12),
      stone: (x, y) => noisy(x, y, bwHash(x, y, 5) > 0.88 ? [96, 96, 96] : [128, 128, 128], 0.08),
      sand: (x, y) => noisy(x, y, [221, 208, 154], 0.06),
      water: (x, y) => noisy(x, y, (x + y * 2) % 9 === 0 ? [92, 150, 230] : [52, 108, 204], 0.05),
      logSide: (x, y) => noisy(x, y, x % 4 === 1 || (x % 4 === 3 && bwHash(x, y, 2) > 0.5) ? [84, 64, 38] : [108, 85, 52], 0.05),
      logTop: (x, y) => { const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); return noisy(x, y, d > 6 ? [96, 74, 44] : Math.floor(d) % 2 ? [176, 146, 92] : [146, 114, 66], 0.04); },
      leaves: (x, y) => noisy(x, y, bwHash(x, y, 9) > 0.7 ? [34, 96, 34] : [60, 136, 50], 0.14),
      snowTop: (x, y) => noisy(x, y, SNOW, 0.03),
      snowSide: (x, y) => (y < 4 + (bwHash(x, 0, 8) < 0.4 ? 1 : 0) ? noisy(x, y, SNOW, 0.03) : noisy(x, y, DIRT, 0.14)),
      planks: (x, y) => noisy(x, y, y % 4 === 3 ? [118, 92, 52] : (x + (y >> 2) * 5) % 16 === 0 ? [128, 100, 58] : PLANK, 0.05),
      cobble: (x, y) => { const cx = Math.floor((x + (y >> 3) * 3) / 5), edge = (x + (y >> 3) * 3) % 5 === 0 || y % 8 === 0; return noisy(x, y, edge ? [84, 84, 84] : [128 + (cx % 3) * 8, 128 + (cx % 3) * 8, 128 + (cx % 3) * 8], 0.05); },
      roof: (x, y) => noisy(x, y, y % 4 === 3 ? [112, 36, 32] : (x + (y >> 2) * 4) % 8 === 0 ? [132, 44, 38] : [176, 62, 52], 0.04),
      window: (x, y) => (x < 2 || x > 13 || y < 2 || y > 13 || x === 7 || x === 8 || y === 7 || y === 8 ? noisy(x, y, [118, 90, 50], 0.05) : noisy(x, y, x + y > 14 && x + y < 18 ? [200, 232, 250] : [148, 204, 238], 0.03)),
      door: (x, y) => (x < 1 || x > 14 || y < 1 || y > 14 ? [86, 58, 28] : x === 11 && y > 7 && y < 10 ? [220, 190, 80] : noisy(x, y, x > 2 && x < 13 && (y === 3 || y === 12 || x === 3 || x === 12) ? [90, 62, 30] : [124, 88, 46], 0.04)),
      cactusSide: (x, y) => noisy(x, y, x === 3 || x === 8 || x === 12 ? [40, 96, 36] : bwHash(x, y, 4) > 0.93 ? [220, 230, 170] : [64, 130, 52], 0.05),
      cactusTop: (x, y) => noisy(x, y, x < 2 || x > 13 || y < 2 || y > 13 ? [40, 96, 36] : [74, 142, 60], 0.05),
      pineLeaves: (x, y) => noisy(x, y, bwHash(x, y, 6) > 0.7 ? [24, 70, 40] : [40, 98, 56], 0.14),
      chest: (x, y) => (y > 4 && y < 8 ? (x > 6 && x < 9 ? [150, 150, 150] : [70, 46, 20]) : noisy(x, y, y % 5 === 4 ? [110, 72, 28] : [152, 104, 42], 0.05)),
      chestTop: (x, y) => noisy(x, y, x < 1 || x > 14 || y < 1 || y > 14 ? [100, 66, 26] : [150, 102, 40], 0.05),
      torch: (x, y) => noisy(x, y, [102, 74, 38], 0.1),
      flame: (x, y) => noisy(x, y, y > 9 ? [255, 120, 24] : y > 4 ? [255, 190, 50] : [255, 236, 130], 0.06),
      path: (x, y) => noisy(x, y, bwHash(x, y, 11) > 0.85 ? [128, 104, 64] : [164, 134, 84], 0.1),
      mushTop: (x, y) => ((x - 4) ** 2 + (y - 4) ** 2 < 6 || (x - 11) ** 2 + (y - 10) ** 2 < 8 ? [245, 240, 230] : noisy(x, y, [200, 44, 44], 0.06)),
      mushStem: (x, y) => noisy(x, y, [228, 218, 192], 0.05),
      cloud: (x, y) => noisy(x, y, [252, 252, 255], 0.02),
    };
    Object.assign(kinds, bwMoreTiles(noisy));
    each(kinds[name]);
  });
  return cv;
}
