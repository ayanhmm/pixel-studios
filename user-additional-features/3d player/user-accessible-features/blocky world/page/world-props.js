// Blocky world: the props, and how a prop is described (2026-12-25; wider on 2026-12-25 on the owner's word: "a lot of things can be made").
// A prop is a recipe, like the 3D prop maker's: {id, group, name, what, params: [{key, label, type: number|choice, min, max, step, def | options}],
// make(values) → {cells: [[x, y, z, block]], boxes: [{ext: [x0, y0, z0, x1, y1, z1] in pixels (16 to a block), tiles}]}}. Cells are whole blocks
// around the middle (x = 0, z = 0) from y = 0 up; boxes are thin parts, in the pixels of the block at (0, 0, 0) and beyond. The recipes are
// in world-props-nature.js, -buildings.js, -things.js (they call bwAdd). The same recipes place things in a world (world-gen.js). Names start with bw.

const BW_GROUPS = ["Nature", "Buildings", "Furniture", "Outdoors", "Fun"];
const BW_PROPS = [];
const bwFixed = () => 0.5;
const bwBox = (ext, tiles) => ({ ext, tiles });
/** Blocks from a drawing function: fn(put) with put(x, y, z, block, soft) (soft: only into an empty place). */
function bwCellsOf(fn) {
  const m = new Map();
  fn((x, y, z, b, soft) => { const k = `${x},${y},${z}`; if (b === 0) m.delete(k); else if (!soft || !m.has(k)) m.set(k, [x, y, z, b]); });
  return [...m.values()];
}
const bwId = (name) => Math.max(1, BW_BLOCKS.findIndex((b) => b && b[0] === (name === "Oak planks" ? "Planks" : name)));   // a block by its name
/** A solid prop from a drawing function. */
const bwSolid = (fn, boxes = []) => ({ cells: bwCellsOf(fn), boxes });
const bwNum = (key, label, min, max, def, step = 1) => ({ key, label, type: "number", min, max, step, def });
const bwOpt = (key, label, options, def) => ({ key, label, type: "choice", options, def: def ?? options[0] });
/** Choices used by many props. */
const BW_WALLS = ["Oak planks", "Birch planks", "Dark planks", "Cobblestone", "Brick", "Sandstone", "Terracotta", "White wool", "Stone", "Mossy cobblestone", "Dark stone"];
const BW_ROOFS = ["Roof", "Dark planks", "Cobblestone", "Birch planks", "Blue wool", "Green wool", "Hay bale", "Terracotta", "Black wool"];
const BW_WOODS = ["Oak planks", "Birch planks", "Dark planks"];
const BW_LEAVES = ["Leaves", "Birch leaves", "Autumn leaves", "Cherry leaves", "Jungle leaves", "Pine needles"];
const BW_COLOURS = ["Red", "Orange", "Yellow", "Green", "Blue", "Purple", "Pink", "White", "Black"];
const bwWool = (c) => bwId(`${c} wool`);
const bwLog = (wood) => (wood === "Birch planks" ? BW.birchLog : BW.log);

/** Add a recipe: bwAdd(group, id, name, what, params, make). */
function bwAdd(group, id, name, what, params, make) { BW_PROPS.push({ id, group, name, what, params, make }); }
/** The values a recipe starts with. */
const bwDefaults = (p) => Object.fromEntries((p.params || []).map((q) => [q.key, q.def]));
/** A recipe's prop at its starting values (or the given ones). */
const bwMake = (p, v = {}) => p.make({ ...bwDefaults(p), ...v });
const bwPropById = (id) => BW_PROPS.find((p) => p.id === id);

/** Shapes used by the recipes. */
function bwBall(put, cx, cy, cz, r, b, soft = true, flat = 1) {
  for (let dx = -r; dx <= r; dx++) for (let dy = -r; dy <= r; dy++) for (let dz = -r; dz <= r; dz++) {
    if (dx * dx + dz * dz + dy * dy * flat * flat <= r * r + 1 && !(Math.abs(dx) === r && Math.abs(dz) === r && r > 1 && bwHash(dx + cx, dz + cz, dy) < 0.6)) put(cx + dx, cy + dy, cz + dz, b, soft);
  }
}
function bwDisc(put, cx, y, cz, r, b, soft = false) {
  for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) if (dx * dx + dz * dz <= r * r + r * 0.6) put(cx + dx, y, cz + dz, b, soft);
}
function bwLine(put, x0, y0, z0, x1, y1, z1, b) {
  const n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0), Math.abs(z1 - z0)) || 1;
  for (let i = 0; i <= n; i++) put(Math.round(x0 + ((x1 - x0) * i) / n), Math.round(y0 + ((y1 - y0) * i) / n), Math.round(z0 + ((z1 - z0) * i) / n), b);
}
