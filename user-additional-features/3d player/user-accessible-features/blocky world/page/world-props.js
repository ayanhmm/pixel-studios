// Blocky world: the props (2026-12-25). Each is made of whole blocks (cells) and thin boxes (pixels, 16 to a block), all our own shapes.
// bwProps[i].make() → {cells: [[x, y, z, block]], boxes: [{ext: [x0, y0, z0, x1, y1, z1], tiles}]}. Names start with bw.

function bwCellsOf(fn) {
  const m = new Map();
  fn((x, y, z, b, soft) => { const k = `${x},${y},${z}`; if (!soft || !m.has(k)) m.set(k, [x, y, z, b]); });
  return [...m.values()];
}
const bwFixed = () => 0.5;
const bwBox = (ext, tiles) => ({ ext, tiles });

const BW_PROPS = [
  { id: "oak", name: "Oak tree", make: () => ({ cells: bwCellsOf((put) => bwOak(put, 0, 0, 0, bwFixed)), boxes: [] }) },
  { id: "pine", name: "Pine tree", make: () => ({ cells: bwCellsOf((put) => bwPine(put, 0, 0, 0, bwFixed)), boxes: [] }) },
  { id: "cactus", name: "Cactus", make: () => ({ cells: bwCellsOf((put) => bwCactus(put, 0, 0, 0, bwFixed)), boxes: [] }) },
  { id: "house", name: "House", make: () => ({ cells: bwCellsOf((put) => bwHouse(put, 0, 0, 0)), boxes: [] }) },
  { id: "well", name: "Well", make: () => ({
    cells: bwCellsOf((put) => {
      for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) { if (x || z) { put(x, 0, z, BW.cobblestone); put(x, 1, z, BW.cobblestone); } else put(x, 0, z, BW.water); }
      for (const z of [-1, 1]) for (const y of [2, 3]) put(0, y, z, BW.planks);
      for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) put(x, 4, z, BW.roof);
    }), boxes: [bwBox([-4, 40, -4, 4, 48, 4], "logSide")] }) },
  { id: "chest", name: "Chest", make: () => ({ cells: [], boxes: [bwBox([1, 0, 1, 15, 10, 15], { top: "chestTop", bottom: "planks", side: "chest" })] }) },
  { id: "torch", name: "Torch", make: () => ({ cells: [], boxes: [bwBox([7, 0, 7, 9, 10, 9], "torch"), bwBox([6.5, 10, 6.5, 9.5, 13.5, 9.5], "flame")] }) },
  { id: "fence", name: "Fence", make: () => ({ cells: [], boxes: [bwBox([1, 0, 6, 5, 16, 10], "planks"), bwBox([27, 0, 6, 31, 16, 10], "planks"), bwBox([5, 11, 7, 27, 14, 9], "planks"), bwBox([5, 4, 7, 27, 7, 9], "planks")] }) },
  { id: "boat", name: "Boat", make: () => ({ cells: [], boxes: [bwBox([0, 0, 0, 40, 2, 20], "planks"), bwBox([0, 2, 0, 40, 8, 2], "planks"), bwBox([0, 2, 18, 40, 8, 20], "planks"), bwBox([0, 2, 2, 2, 8, 18], "planks"), bwBox([38, 2, 2, 40, 8, 18], "planks"), bwBox([8, 2, 8, 12, 4, 12], "logSide")] }) },
  { id: "campfire", name: "Campfire", make: () => ({ cells: [], boxes: [bwBox([1, 0, 6, 15, 4, 10], "logSide"), bwBox([6, 0, 1, 10, 4, 15], "logSide"), bwBox([6, 4, 6, 10, 13, 10], "flame"), bwBox([0, 0, 0, 3, 3, 3], "cobble"), bwBox([13, 0, 0, 16, 3, 3], "cobble"), bwBox([0, 0, 13, 3, 3, 16], "cobble"), bwBox([13, 0, 13, 16, 3, 16], "cobble")] }) },
  { id: "mushroom", name: "Big mushroom", make: () => ({ cells: [], boxes: [bwBox([5, 0, 5, 11, 16, 11], "mushStem"), bwBox([-8, 16, -8, 24, 24, 24], { top: "mushTop", bottom: "mushStem", side: "mushTop" })] }) },
  { id: "hay", name: "Crate", make: () => ({ cells: [[0, 0, 0, BW.planks]], boxes: [] }) },
];
