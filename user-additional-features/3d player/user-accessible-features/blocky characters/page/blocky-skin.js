// Blocky characters: skins (2026-12-25). A skin is a small square picture (64×64, or a multiple of it) wrapped round a blocky body,
// laid out the way blocky-world skins are: head, body, two arms and two legs, each with an inner layer and an outer layer on top.
// This file paints skins of our own from colours (the built-in looks are just colour sets: no picture of anyone else's is kept),
// and reads a picture you bring (a skin you made or are allowed to use), turning an old 64×32 one into 64×64.
// Plain script, no dependencies. Names start with bk.

/** The six faces of a box (w wide, h high, d deep) whose picture starts at (u, v): [x, y, width, height], 64×64 units. */
function bkRects(u, v, w, h, d) {
  return { top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] };
}
/** Where each body part's picture sits, for classic (4-wide) or slim (3-wide) arms: [base origin, outer-layer origin, w, h, d]. */
function bkParts(slim) {
  const aw = slim ? 3 : 4;
  return {
    head: [[0, 0], [32, 0], 8, 8, 8], body: [[16, 16], [16, 32], 8, 12, 4],
    armR: [[40, 16], [40, 32], aw, 12, 4], armL: [[32, 48], [48, 48], aw, 12, 4],
    legR: [[0, 16], [0, 32], 4, 12, 4], legL: [[16, 48], [0, 48], 4, 12, 4],
  };
}

const bkHex = (h) => { const m = /^#?([0-9a-f]{6})$/i.exec(h || ""); const n = m ? parseInt(m[1], 16) : 0; return [(n >> 16) & 255, (n >> 8) & 255, n & 255]; };
const bkMix = (a, b, t) => a.map((x, i) => Math.round(x + (b[i] - x) * t));
const bkCss = (c) => `rgb(${c[0]},${c[1]},${c[2]})`;
const bkNoise = (x, y) => { let h = (x * 374761393 + y * 668265263) | 0; h = (h ^ (h >>> 13)) * 1274126177 | 0; return ((h ^ (h >>> 16)) & 255) / 255 - 0.5; };

/** Paints a skin from colours: {skin, hair, eyes, shirt, pants, shoes, hairStyle: short|long|none, slim}. Returns a 64×64 canvas. */
function bkPaint(p) {
  const cv = document.createElement("canvas");
  cv.width = cv.height = 64;
  const g = cv.getContext("2d"), px = (x, y, c, n = 0.1) => { const k = 1 + bkNoise(x, y) * n * 2; g.fillStyle = bkCss(c.map((v) => Math.max(0, Math.min(255, Math.round(v * k))))); g.fillRect(x, y, 1, 1); };
  const fill = (r, c, n) => { for (let y = r[1]; y < r[1] + r[3]; y++) for (let x = r[0]; x < r[0] + r[2]; x++) px(x, y, c, n); };
  const skin = bkHex(p.skin), hair = bkHex(p.hair), eyes = bkHex(p.eyes), shirt = bkHex(p.shirt), pants = bkHex(p.pants), shoes = bkHex(p.shoes);
  const P = bkParts(!!p.slim), faces = ["top", "bottom", "right", "front", "left", "back"];
  const R = (part) => bkRects(P[part][0][0], P[part][0][1], P[part][2], P[part][3], P[part][4]);
  // head: skin all round, hair on top, the back and, for long hair, the sides
  const head = R("head"); faces.forEach((f) => fill(head[f], skin, 0.04));
  if (p.hairStyle !== "none") {
    fill(head.top, hair, 0.12); fill(head.back, hair, 0.12);
    for (const f of ["front", "right", "left"]) { const [x, y, w] = head[f]; fill([x, y, w, 2], hair, 0.12); }
    const [fx, fy] = head.front; fill([fx, fy + 2, 1, 1], hair, 0.12); fill([fx + 7, fy + 2, 1, 1], hair, 0.12);
    if (p.hairStyle === "long") { for (const f of ["right", "left"]) fill(head[f], hair, 0.12); const [bx, by, bw, bh] = head.back; fill([bx, by, bw, bh], hair, 0.12); fill([fx, fy + 2, 1, 5], hair, 0.12); fill([fx + 7, fy + 2, 1, 5], hair, 0.12); }
  }
  const [fx, fy] = head.front;   // the face: brows, eyes (white and a coloured pupil), a nose and a mouth
  if (p.hairStyle !== "none") { px(fx + 1, fy + 3, bkMix(hair, [0, 0, 0], 0.15), 0.02); px(fx + 2, fy + 3, bkMix(hair, [0, 0, 0], 0.15), 0.02); px(fx + 5, fy + 3, bkMix(hair, [0, 0, 0], 0.15), 0.02); px(fx + 6, fy + 3, bkMix(hair, [0, 0, 0], 0.15), 0.02); }
  px(fx + 1, fy + 4, [250, 250, 250], 0); px(fx + 2, fy + 4, eyes, 0.02); px(fx + 5, fy + 4, eyes, 0.02); px(fx + 6, fy + 4, [250, 250, 250], 0);
  px(fx + 3, fy + 5, bkMix(skin, [0, 0, 0], 0.12), 0.02); px(fx + 4, fy + 5, bkMix(skin, [0, 0, 0], 0.12), 0.02);
  px(fx + 3, fy + 6, bkMix(skin, [120, 30, 30], 0.45), 0.02); px(fx + 4, fy + 6, bkMix(skin, [120, 30, 30], 0.45), 0.02);
  // body: a shirt over the chest, trousers at the waist, a collar
  const body = R("body"); faces.forEach((f) => fill(body[f], shirt, 0.08)); fill(body.bottom, pants, 0.08);
  for (const f of ["right", "front", "left", "back"]) { const [x, y, w] = body[f]; fill([x, y + 10, w, 2], pants, 0.08); fill([x, y + 9, w, 1], bkMix(pants, [0, 0, 0], 0.35), 0.04); }
  px(body.front[0] + 3, body.front[1], skin, 0.03); px(body.front[0] + 4, body.front[1], skin, 0.03);
  // arms: sleeves to the elbow, then skin (the hands)
  for (const part of ["armR", "armL"]) {
    const a = R(part); faces.forEach((f) => fill(a[f], skin, 0.04)); fill(a.top, shirt, 0.08);
    for (const f of ["right", "front", "left", "back"]) { const [x, y, w] = a[f]; fill([x, y, w, 5], shirt, 0.08); }
  }
  // legs: trousers, with shoes on the last three rows
  for (const part of ["legR", "legL"]) {
    const l = R(part); faces.forEach((f) => fill(l[f], pants, 0.08)); fill(l.bottom, shoes, 0.08);
    for (const f of ["right", "front", "left", "back"]) { const [x, y, w, h] = l[f]; fill([x, y + h - 3, w, 3], shoes, 0.08); }
  }
  return cv;
}

/** The built-in looks: colour sets of our own. */
const BK_LOOKS = [
  { id: "explorer", name: "Explorer", skin: "#c68e68", hair: "#4a3020", eyes: "#3a5a9a", shirt: "#2e9aa8", pants: "#3b4fa0", shoes: "#6a6a6a", hairStyle: "short" },
  { id: "farmer", name: "Farmer", skin: "#e0ac85", hair: "#c9a24a", eyes: "#4a7a3a", shirt: "#b8483a", pants: "#6a5a8a", shoes: "#4a3322", hairStyle: "short" },
  { id: "wizard", name: "Wizard", skin: "#e8bf9c", hair: "#cfcfd8", eyes: "#5a3a9a", shirt: "#6a3aa8", pants: "#3a2a5a", shoes: "#2a2a35", hairStyle: "long" },
  { id: "knight", name: "Knight", skin: "#8a5a3a", hair: "#222222", eyes: "#2a2a2a", shirt: "#9aa2ab", pants: "#5a626b", shoes: "#3a3f45", hairStyle: "short" },
  { id: "princess", name: "Princess", skin: "#f1cdb0", hair: "#e3b85a", eyes: "#2f7ab8", shirt: "#e07aa8", pants: "#c85a8e", shoes: "#8a3a5a", hairStyle: "long", slim: true },
  { id: "miner", name: "Miner", skin: "#d9a07a", hair: "#7a3a1a", eyes: "#3a3a3a", shirt: "#d8a23a", pants: "#4a5a6a", shoes: "#3a3a3a", hairStyle: "none" },
  { id: "green", name: "Green walker", skin: "#6f9e5c", hair: "#2f4a28", eyes: "#1a1a1a", shirt: "#3f8f9a", pants: "#4a4f9a", shoes: "#4a4a4a", hairStyle: "short" },
  { id: "bony", name: "Bony walker", skin: "#dcdcd2", hair: "#c8c8be", eyes: "#101010", shirt: "#d2d2c8", pants: "#c4c4ba", shoes: "#9a9a92", hairStyle: "none", slim: true },
  { id: "robot", name: "Robot", skin: "#b8c4cc", hair: "#7a8590", eyes: "#d82a2a", shirt: "#586573", pants: "#3a4450", shoes: "#2a3038", hairStyle: "none" },
  { id: "traveller", name: "Traveller", skin: "#6a4228", hair: "#15110e", eyes: "#2a1a10", shirt: "#e8e1c8", pants: "#7a5a32", shoes: "#2e2218", hairStyle: "long", slim: true },
];

/** Whether a picture is a skin as it is: square, 64×64 or a multiple up to 512, or the old 64×32. */
const bkSkinFits = (img) => { const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height; return w >= 64 && w <= 512 && w % 64 === 0 && (h === w || h * 2 === w); };
/** What the crop window offers for one that isn't. */
const BK_SKIN_FIT = { title: "Crop and resize your skin", why: "A skin is 64×64 squares (or the old 64×32).", sharp: true,
  sizes: [{ name: "64×64 (usual)", w: 64, h: 64 }, { name: "128×128 (finer)", w: 128, h: 128 }, { name: "256×256 (finest)", w: 256, h: 256 }, { name: "64×32 (old layout)", w: 64, h: 32 }] };

/** (2026-12-27) A picture with no see-through place at all (a JPG, a skin on white): its background, the colour of its corner (no body part uses
 *  that place), would cover the whole body as an outer layer, so it is cleared. The body's own colours, white too, are made solid again after this. */
function bkClearBack({ data }) {
  for (let i = 3; i < data.length; i += 4) if (data[i] < 250) return;
  const back = [data[0], data[1], data[2]];
  for (let i = 0; i < data.length; i += 4) if (back.every((c, n) => Math.abs(data[i + n] - c) <= 24)) data[i + 3] = 0;
}

/** A picture you bring → a 64k×64k canvas (k = 1, 2, 4…). An old 64×32 skin gets its left arm and leg made from the right ones. */
function bkFromImage(img) {
  const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
  if (!(w >= 64 && w % 64 === 0 && (h === w || h * 2 === w))) throw new Error(`That picture is ${w}×${h}. A skin is square, 64×64 (or a multiple of it), or the old 64×32.`);
  if (w > 512) throw new Error("That skin is bigger than 512×512.");
  const k = w / 64, cv = document.createElement("canvas");
  cv.width = cv.height = w;
  const g = cv.getContext("2d");
  g.imageSmoothingEnabled = false;
  g.drawImage(img, 0, 0);
  if (h * 2 === w) {   // old layout: mirror the right arm and leg onto the left ones, face by face
    const mirror = (sx, sy, dx, dy, fw, fh) => { g.save(); g.translate((dx + fw) * k, dy * k); g.scale(-1, 1); g.drawImage(cv, sx * k, sy * k, fw * k, fh * k, 0, 0, fw * k, fh * k); g.restore(); };
    const move = (src, dst) => { const s = bkRects(src[0], src[1], 4, 12, 4), d = bkRects(dst[0], dst[1], 4, 12, 4);   // the sides swap
      for (const [from, to] of [["top", "top"], ["bottom", "bottom"], ["front", "front"], ["back", "back"], ["right", "left"], ["left", "right"]]) mirror(s[from][0], s[from][1], d[to][0], d[to][1], s[from][2], s[from][3]); };
    move([0, 16], [16, 48]); move([40, 16], [32, 48]);
  }
  const data = g.getImageData(0, 0, w, w); bkClearBack(data);
  // the inner layer is solid, whatever the picture says
  const set = (r) => { for (let y = r[1] * k; y < (r[1] + r[3]) * k; y++) for (let x = r[0] * k; x < (r[0] + r[2]) * k; x++) data.data[(y * w + x) * 4 + 3] = 255; };
  for (const slim of [false, true]) for (const [, [o, , pw, ph, pd]] of Object.entries(bkParts(slim))) { const r = bkRects(o[0], o[1], pw, ph, pd); Object.values(r).forEach(set); }
  g.putImageData(data, 0, 0);
  return cv;
}

/** Paints the skin of an animal or a stalker from colours: {body, belly, head, snout, legs, eyes, accent, spots, speckle}. */
function bkPaintCreature(type, p) {
  const cv = document.createElement("canvas");
  cv.width = cv.height = 64;
  const g = cv.getContext("2d"), px = (x, y, c, n = 0.1) => { const k = 1 + bkNoise(x, y) * n * 2; g.fillStyle = bkCss(c.map((v) => Math.max(0, Math.min(255, Math.round(v * k))))); g.fillRect(x, y, 1, 1); };
  const fill = (r, c, n) => { for (let y = r[1]; y < r[1] + r[3]; y++) for (let x = r[0]; x < r[0] + r[2]; x++) px(x, y, c, n); };
  const C = (k) => bkHex(p[k]), sp = p.speckle ?? 0.1;
  const U = type === "animal" ? BK_ANIMAL_UV : BK_STALKER_UV, R = (k) => bkRects(U[k][0], U[k][1], U[k][2], U[k][3], U[k][4]), sides = ["right", "front", "left", "back"];
  const head = R("head"), body = R("body"), leg = R("leg");
  BK_SIDES.forEach((f) => { fill(head[f], C("head"), sp); fill(body[f], C("body"), sp); fill(leg[f], C("legs"), sp); });
  const [fx, fy] = head.front, dark = [30, 24, 24];
  if (type === "animal") {
    const snout = R("snout"); BK_SIDES.forEach((f) => fill(snout[f], C("snout"), 0.05));
    px(snout.front[0] + 1, snout.front[1] + 1, dark, 0.02); px(snout.front[0] + 2, snout.front[1] + 1, dark, 0.02);
    fill(body.bottom, C("belly"), 0.05); for (const f of sides) { const [x, y, w, h] = body[f]; fill([x, y + h - 3, w, 3], C("belly"), 0.05); }
    for (const f of sides) { const [x, y, w, h] = leg[f]; fill([x, y + h - 2, w, 2], C("accent"), 0.06); }
    if (p.spots) for (const f of ["top", "right", "left", "back"]) { const [x, y, w, h] = body[f]; for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) if (bkNoise(Math.floor((i + x) / 2) * 3, Math.floor((j + y) / 2) * 5) > 0.2) px(x + i, y + j, C("accent"), 0.05); }
    px(fx + 1, fy + 3, [250, 250, 250], 0); px(fx + 2, fy + 3, C("eyes"), 0.02); px(fx + 5, fy + 3, C("eyes"), 0.02); px(fx + 6, fy + 3, [250, 250, 250], 0);
  } else {
    for (const f of BK_SIDES) for (const r of [head[f], body[f]]) { const [x, y, w, h] = r; for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) if (bkNoise(i * 7 + x, j * 11 + y) > 0.3) px(x + i, y + j, C("accent"), 0.05); }
    for (const [cx, cy] of [[1, 3], [2, 3], [5, 3], [6, 3], [2, 6], [3, 7], [4, 7], [5, 6]]) px(fx + cx, fy + cy, C("eyes"), 0.02);   // two eyes and a smile
    for (const f of sides) { const [x, y, w, h] = leg[f]; fill([x, y + h - 1, w, 1], C("accent"), 0.06); }
  }
  return cv;
}
const BK_CREATURE_LOOKS = {
  animal: [
    { id: "piglet", name: "Pink piglet", body: "#e9a0a6", belly: "#f1bcc0", head: "#eeaab0", snout: "#d77f8a", legs: "#e39aa0", eyes: "#2a2a2a", accent: "#c97a82", spots: false },
    { id: "cow", name: "Spotted cow", body: "#f1f1ec", belly: "#e3ddd2", head: "#ecebe4", snout: "#d9b8a4", legs: "#e6e4dc", eyes: "#2a2a2a", accent: "#3a3430", spots: true },
    { id: "sheep", name: "Woolly sheep", body: "#e8e4da", belly: "#d8d2c4", head: "#9a8470", snout: "#8a7460", legs: "#8a7460", eyes: "#2a2a2a", accent: "#4a3a2e", spots: false },
    { id: "fox", name: "Red fox", body: "#d9742c", belly: "#f3e6d4", head: "#dc7a32", snout: "#f3e6d4", legs: "#6a3a1a", eyes: "#2a2a2a", accent: "#2a1a10", spots: false }],
  stalker: [
    { id: "violet", name: "Violet stalker", body: "#7a4fa8", head: "#8458b4", legs: "#6a428e", eyes: "#14081c", accent: "#4a2a70", speckle: 0.14 },
    { id: "ash", name: "Ash stalker", body: "#8e949c", head: "#989ea6", legs: "#7a8088", eyes: "#14161a", accent: "#5a6068", speckle: 0.14 },
    { id: "sand", name: "Sand stalker", body: "#cfa86a", head: "#d8b274", legs: "#b8925a", eyes: "#2a1a0a", accent: "#a07a42", speckle: 0.14 },
    { id: "coral", name: "Coral stalker", body: "#e0705a", head: "#e87a64", legs: "#c85e4a", eyes: "#2a0e0a", accent: "#b04a3a", speckle: 0.14 }],
};
