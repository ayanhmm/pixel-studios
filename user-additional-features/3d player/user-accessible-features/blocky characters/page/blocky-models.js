// Blocky characters: the kinds of body (2026-12-25). Each is a list of boxes on a skeleton, with where on the skin picture each face
// of each box is. All of them are our own designs, made for this studio:
//   person:  a head, a body, two arms and two legs (arms and legs in two halves, so they bend), classic or slim arms, and an outer
//            layer (hair, jacket, sleeves, trousers) over the inner one. Skins follow the usual 64×64 blocky-world layout, so a skin
//            you made (or are allowed to use) fits.
//   animal:  a long body on four short legs, a head with a snout. Bones are named so the walk swings the legs in diagonal pairs.
//   stalker: an upright body, a big head and four stubby legs; no arms.
// A model is {bones: [[name, parent, [x, y, z]]], boxes: [...], face}, in pixels (1 pixel = 1.8 / 32 m):
//   box {bone, ext: [x0, x1, y0, y1, z0, z1], rects: {top, bottom, right, front, left, back} (skin picture, 64×64 units),
//        crop: [from, to] of a side's height shown (a half limb), top, bottom (faces to draw), infl (outer layers are a little bigger)}
//   face {bone, z: the front plane, eyes: [[x0, x1], [x0, x1]], eyeTop, mouth: [x0, x1], mouthTop, mouthZ, sample: [x, y] the skin pixel under the left eye's outer pixel; the lids take the mean of it, its neighbour and the same two under the other eye}
// Plain script. Names start with bk.

const BK_TYPES = [["person", "Person"], ["animal", "Four-legged animal"], ["stalker", "Stalker"], ["toy", "Toy-style person"]];   // (toy: smooth and rounded, built by toy-body.js)
const BK_SIDES = ["top", "bottom", "right", "front", "left", "back"];

function bkPersonModel(spec) {
  const slim = !!spec.slim, aw = slim ? 3 : 4, P = bkParts(slim), outer = spec.outer !== false, eyeRow = spec.eyeRow ?? 4, mouthRow = spec.mouthRow ?? 6;
  const bones = [
    ["hips", null, [0, 12, 0]], ["spine01", "hips", [0, 14, 0]], ["neck01", "spine01", [0, 24, 0]], ["head", "neck01", [0, 25, 0]],
    ["upperarm01.L", "spine01", [4 + aw / 2, 22, 0]], ["lowerarm01.L", "upperarm01.L", [4 + aw / 2, 18, 0]],
    ["upperarm01.R", "spine01", [-4 - aw / 2, 22, 0]], ["lowerarm01.R", "upperarm01.R", [-4 - aw / 2, 18, 0]],
    ["upperleg01.L", "hips", [2, 12, 0]], ["lowerleg01.L", "upperleg01.L", [2, 6, 0]],
    ["upperleg01.R", "hips", [-2, 12, 0]], ["lowerleg01.R", "upperleg01.R", [-2, 6, 0]]];
  const defs = [   // part, bone, x0, x1, y0, y1, z0, z1, the part's whole y range
    ["head", "head", -4, 4, 24, 32, -4, 4, 24, 32], ["body", "spine01", -4, 4, 12, 24, -2, 2, 12, 24],
    ["armL", "upperarm01.L", 4, 4 + aw, 18, 24, -2, 2, 12, 24], ["armL", "lowerarm01.L", 4, 4 + aw, 12, 18, -2, 2, 12, 24],
    ["armR", "upperarm01.R", -4 - aw, -4, 18, 24, -2, 2, 12, 24], ["armR", "lowerarm01.R", -4 - aw, -4, 12, 18, -2, 2, 12, 24],
    ["legL", "upperleg01.L", 0, 4, 6, 12, -2, 2, 0, 12], ["legL", "lowerleg01.L", 0, 4, 0, 6, -2, 2, 0, 12],
    ["legR", "upperleg01.R", -4, 0, 6, 12, -2, 2, 0, 12], ["legR", "lowerleg01.R", -4, 0, 0, 6, -2, 2, 0, 12]];
  const boxes = [];
  for (const layer of outer ? [0, 1] : [0]) for (const [part, bone, x0, x1, y0, y1, z0, z1, Yb, Yt] of defs) {
    const [base, over, w, h, d] = P[part], o = layer ? over : base;
    boxes.push({ bone, ext: [x0, x1, y0, y1, z0, z1], rects: bkRects(o[0], o[1], w, h, d), crop: [(Yt - y1) / h, (Yt - y0) / h], top: y1 === Yt, bottom: y0 === Yb, infl: layer ? ({ head: 0.5, body: 0.25, legL: 0.26, legR: 0.26, armL: 0.27, armR: 0.27 })[part] : 0 });   // (each part a little different, so where two outer layers overlap (shoulder, hip) they never share a plane and flicker)
  }
  return { bones, boxes, face: { bone: "head", z: 4.06, eyes: [[-3, -1], [1, 3]], eyeTop: 32 - eyeRow, mouth: [-1, 1], mouthTop: 32 - mouthRow, mouthZ: 4.06, sample: [9, 8 + eyeRow + 1] } };
}

/** Where each part of an animal or stalker sits on the skin picture: [u, v, w, h, d]. */
const BK_ANIMAL_UV = { head: [0, 0, 8, 8, 8], snout: [32, 0, 4, 3, 2], body: [0, 16, 12, 8, 14], leg: [0, 44, 3, 7, 3] };
const BK_STALKER_UV = { head: [0, 0, 8, 8, 8], body: [16, 16, 8, 12, 4], leg: [0, 16, 4, 6, 4] };

function bkAnimalModel(spec) {
  const U = BK_ANIMAL_UV, R = (k) => bkRects(U[k][0], U[k][1], U[k][2], U[k][3], U[k][4]);
  const bones = [["hips", null, [0, 8, 0]], ["spine01", "hips", [0, 11, 0]], ["neck01", "spine01", [0, 13, 6]], ["head", "neck01", [0, 13, 7]],
    ["upperarm01.L", "spine01", [4.5, 7, 5.5]], ["lowerarm01.L", "upperarm01.L", [4.5, 3.5, 5.5]], ["upperarm01.R", "spine01", [-4.5, 7, 5.5]], ["lowerarm01.R", "upperarm01.R", [-4.5, 3.5, 5.5]],
    ["upperleg01.L", "hips", [4.5, 7, -5.5]], ["lowerleg01.L", "upperleg01.L", [4.5, 3.5, -5.5]], ["upperleg01.R", "hips", [-4.5, 7, -5.5]], ["lowerleg01.R", "upperleg01.R", [-4.5, 3.5, -5.5]]];
  const boxes = [{ bone: "head", ext: [-4, 4, 10, 18, 7, 15], rects: R("head"), crop: [0, 1], top: true, bottom: true, infl: 0 },
    { bone: "head", ext: [-2, 2, 10.5, 13.5, 15, 17], rects: R("snout"), crop: [0, 1], top: true, bottom: true, infl: 0 },
    { bone: "spine01", ext: [-6, 6, 7, 15, -7, 7], rects: R("body"), crop: [0, 1], top: true, bottom: true, infl: 0 }];
  for (const [side, x0, x1] of [["L", 3, 6], ["R", -6, -3]]) for (const [fz0, fz1, up, lo] of [[4, 7, "upperarm01", "lowerarm01"], [-7, -4, "upperleg01", "lowerleg01"]]) {
    boxes.push({ bone: `${up}.${side}`, ext: [x0, x1, 3.5, 7, fz0, fz1], rects: R("leg"), crop: [0, 0.5], top: true, bottom: false, infl: 0 });
    boxes.push({ bone: `${lo}.${side}`, ext: [x0, x1, 0, 3.5, fz0, fz1], rects: R("leg"), crop: [0.5, 1], top: false, bottom: true, infl: 0 });
  }
  return { bones, boxes, face: { bone: "head", z: 15.06, eyes: [[-3, -1], [1, 3]], eyeTop: 18 - 3, mouth: [-1, 1], mouthTop: 11.5, mouthZ: 17.06, sample: [9, 8 + 3 + 1] } };
}

function bkStalkerModel(spec) {
  const U = BK_STALKER_UV, R = (k) => bkRects(U[k][0], U[k][1], U[k][2], U[k][3], U[k][4]);
  const bones = [["hips", null, [0, 6, 0]], ["spine01", "hips", [0, 8, 0]], ["neck01", "spine01", [0, 18, 0]], ["head", "neck01", [0, 19, 0]],
    ["upperarm01.L", "spine01", [2, 6, 2]], ["lowerarm01.L", "upperarm01.L", [2, 3, 2]], ["upperarm01.R", "spine01", [-2, 6, 2]], ["lowerarm01.R", "upperarm01.R", [-2, 3, 2]],
    ["upperleg01.L", "hips", [2, 6, -2]], ["lowerleg01.L", "upperleg01.L", [2, 3, -2]], ["upperleg01.R", "hips", [-2, 6, -2]], ["lowerleg01.R", "upperleg01.R", [-2, 3, -2]]];
  const boxes = [{ bone: "head", ext: [-4, 4, 18, 26, -4, 4], rects: R("head"), crop: [0, 1], top: true, bottom: true, infl: 0 },
    { bone: "spine01", ext: [-4, 4, 6, 18, -2, 2], rects: R("body"), crop: [0, 1], top: true, bottom: true, infl: 0 }];
  for (const [side, x0, x1] of [["L", 0, 4], ["R", -4, 0]]) for (const [fz0, fz1, up, lo] of [[0, 4, "upperarm01", "lowerarm01"], [-4, 0, "upperleg01", "lowerleg01"]]) {
    boxes.push({ bone: `${up}.${side}`, ext: [x0, x1, 3, 6, fz0, fz1], rects: R("leg"), crop: [0, 0.5], top: true, bottom: false, infl: 0 });
    boxes.push({ bone: `${lo}.${side}`, ext: [x0, x1, 0, 3, fz0, fz1], rects: R("leg"), crop: [0.5, 1], top: false, bottom: true, infl: 0 });
  }
  return { bones, boxes, face: { bone: "head", z: 4.06, eyes: [[-3, -1], [1, 3]], eyeTop: 26 - 3, mouth: [-1, 1], mouthTop: 26 - 6, mouthZ: 4.06, sample: [9, 8 + 4] } };
}

/** The end of each lower limb as a bone of its own, so a hand (or paw) and a foot can turn at the wrist and the ankle:
 *  a "hand.L" under "lowerarm01.L", a "foot.L" under "lowerleg01.L", h pixels tall. (The 3D player finds them by name, like a built character's.) */
function bkEnds(m, h) {
  const add = [], boxes = [];
  for (const [name, par, w] of m.bones) {
    const e = /^lower(arm|leg)01\.([LR])$/.exec(name);
    if (!e) continue;
    const box = m.boxes.find((b) => b.bone === name), y0 = box.ext[2], y1 = box.ext[3];
    add.push([`${e[1] === "arm" ? "hand" : "foot"}.${e[2]}`, name, [w[0], y0 + h, w[2]]]);
  }
  for (const b of m.boxes) {
    const e = /^lower(arm|leg)01\.([LR])$/.exec(b.bone);
    if (!e) { boxes.push(b); continue; }
    const [x0, x1, y0, y1, z0, z1] = b.ext, f = h / (y1 - y0), cut = b.crop[1] - (b.crop[1] - b.crop[0]) * f;
    boxes.push({ ...b, ext: [x0, x1, y0 + h, y1, z0, z1], crop: [b.crop[0], cut], bottom: false });
    boxes.push({ ...b, bone: `${e[1] === "arm" ? "hand" : "foot"}.${e[2]}`, ext: [x0, x1, y0, y0 + h, z0, z1], crop: [cut, b.crop[1]], top: false });
  }
  return { ...m, bones: [...m.bones, ...add], boxes };
}

function bkModel(spec) { return spec.type === "animal" ? bkEnds(bkAnimalModel(spec), 1.5) : spec.type === "stalker" ? bkEnds(bkStalkerModel(spec), 1.5) : bkEnds(bkPersonModel(spec), 2); }
