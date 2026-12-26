// Blocky characters: pictures on the body (2026-12-25, owner: "add 2D pictures to the clothes of the blocky characters, maybe clothes or maybe
// anywhere on their body, so that we can have custom characters"). A picture (a logo, a face, a pattern, a drawing from Library → Images or a
// file) is put on one face of one part of the body: the chest, the back, a sleeve, a trouser leg, the face, a hat… It is painted into the skin
// picture (so the 3D player, the scenes and the renders need nothing new), at 256×256 so a picture stays clear. What is kept in the character
// (extras.blocky.decals) is each picture shrunk to 96 px, its place and its size, so ✎ Edit opens it again. Plain script. Names start with bk.

const BK_DECAL_MAX = 8, BK_DECAL_PX = 96, BK_DECAL_SKIN = 256, BK_WORDS_SKIN = 1024;   // (words need more: a chest is an eighth of the skin wide)

/** Where a picture can go on a body of this kind: [{id: "body.front", label, base: [x, y, w, h], over: [x, y, w, h] | null}] (skin units; over = the outer layer, a pixel person's only). */
function bkSpots(spec) {
  const type = spec.type || "person", out = [];
  const add = (part, face, label, o0, o1, w, h, d) => { out.push({ id: `${part}.${face}`, label, base: bkRects(o0[0], o0[1], w, h, d)[face], over: o1 ? bkRects(o1[0], o1[1], w, h, d)[face] : null }); };
  if (type === "person") {
    const P = bkParts(!!spec.slim), side = (part, who, outer) => [["front", `${who}, front`], ["back", `${who}, back`], [outer, `${who}, outside`], [outer === "right" ? "left" : "right", `${who}, inside`]];
    const faces = { head: [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]],
      body: [["front", "Chest"], ["back", "Back"], ["right", "Right side of the body"], ["left", "Left side of the body"]],
      armR: side("armR", "Right arm", "right"), armL: side("armL", "Left arm", "left"), legR: side("legR", "Right leg", "right"), legL: side("legL", "Left leg", "left") };
    for (const [part, list] of Object.entries(faces)) { const [o0, o1, w, h, d] = P[part]; for (const [face, label] of list) add(part, face, label, o0, o1, w, h, d); }
  } else if (type === "toy") {
    const names = { head: "head", body: "body", armR: "Right arm", armL: "Left arm", legR: "Right leg", legL: "Left leg" };
    for (const [part, who] of Object.entries(names)) for (const face of part === "head" ? ["front", "back", "right", "left", "top"] : ["front", "back", "right", "left"]) {
      const label = part === "head" ? { front: "Face", back: "Back of the head", right: "Right side of the head", left: "Left side of the head", top: "Top of the head" }[face]
        : part === "body" ? { front: "Chest", back: "Back", right: "Right side of the body", left: "Left side of the body" }[face]
        : `${who}, ${face === "front" || face === "back" ? face : (face === "right") === part.endsWith("R") ? "outside" : "inside"}`;
      out.push({ id: `${part}.${face}`, label, base: tyRects(part)[face], over: null });
    }
  } else if (type === "animal") {
    const U = BK_ANIMAL_UV;
    for (const [face, label] of [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]]) add("head", face, label, U.head, null, U.head[2], U.head[3], U.head[4]);
    add("snout", "front", "Nose", U.snout, null, U.snout[2], U.snout[3], U.snout[4]);
    for (const [face, label] of [["right", "Right side"], ["left", "Left side"], ["top", "Back (top)"], ["back", "Rear"]]) add("body", face, label, U.body, null, U.body[2], U.body[3], U.body[4]);
    add("leg", "front", "Legs (all four)", U.leg, null, U.leg[2], U.leg[3], U.leg[4]);
  } else {
    const U = BK_STALKER_UV;
    for (const [face, label] of [["front", "Face"], ["back", "Back of the head"], ["right", "Right side of the head"], ["left", "Left side of the head"], ["top", "Top of the head"]]) add("head", face, label, U.head, null, U.head[2], U.head[3], U.head[4]);
    for (const [face, label] of [["front", "Front"], ["back", "Back"], ["right", "Right side"], ["left", "Left side"]]) add("body", face, label, U.body, null, U.body[2], U.body[3], U.body[4]);
  }
  return out;
}
const bkSpotOk = (spec, id) => bkSpots(spec).some((s) => s.id === id);
/** A starting place for a new picture: the chest of a person, the side of an animal, the front of a stalker. */
const bkSpotFirst = (spec) => (spec.type === "animal" ? "body.right" : "body.front");

/** A picture (an <img> that is loaded) shrunk so its longer side is at most BK_DECAL_PX; → {src (png data address), w, h}. */
function bkDecalFromImage(img) {
  const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
  if (!(w > 0 && h > 0)) throw new Error("That picture has no size.");
  const k = Math.min(1, BK_DECAL_PX / Math.max(w, h)), cv = document.createElement("canvas");
  cv.width = Math.max(1, Math.round(w * k)); cv.height = Math.max(1, Math.round(h * k));
  const g = cv.getContext("2d"); g.imageSmoothingQuality = "high"; g.drawImage(img, 0, 0, cv.width, cv.height);
  return { src: cv.toDataURL("image/png"), w: cv.width, h: cv.height };
}
/** A file or an address → a decal's picture (rejects with a plain sentence). */
async function bkDecalLoad(source) {
  const img = new Image(); let url = "";
  try {
    if (typeof source === "string") img.src = source; else { url = URL.createObjectURL(source); img.src = url; }
    try { await img.decode(); } catch { throw new Error("That file isn't a picture the studio can read (use a PNG, JPG, GIF, WebP or SVG)."); }
    return bkDecalFromImage(img);
  } finally { if (url) URL.revokeObjectURL(url); }
}

/** The skin with the pictures painted on: the skin made 256 px wide (or wider if it already is), then each picture drawn inside its face.
 *  spec.decals: [{spot, src, w, h, size (%, of the face), x, y (% of the face, from its middle), stretch, flip, raised (on the outer layer, over the clothes)}]. */
async function bkApplyDecals(cv, spec) {
  const list = (spec.decals || []).slice(0, BK_DECAL_MAX);
  if (!list.length) return cv;
  const W = Math.max(cv.width, list.some((d) => d.words) ? BK_WORDS_SKIN : BK_DECAL_SKIN), k = W / 64, out = document.createElement("canvas");
  out.width = out.height = W;
  const g = out.getContext("2d");
  g.imageSmoothingEnabled = false; g.drawImage(cv, 0, 0, W, W);
  const spots = new Map(bkSpots(spec).map((s) => [s.id, s]));
  for (const d of list) {
    const s = spots.get(d.spot); if (!s) continue;
    const img = new Image(); img.src = d.src;
    try { await img.decode(); } catch { continue; }
    const r = d.raised !== false && s.over && spec.outer !== false ? s.over : s.base, [fx, fy, fw, fh] = r.map((v) => v * k);
    const size = Math.max(0.05, Math.min(2, (Number(d.size) || 80) / 100)), iw = img.naturalWidth || img.width, ih = img.naturalHeight || img.height;
    const dw = d.stretch ? fw * size : iw * Math.min(fw / iw, fh / ih) * size, dh = d.stretch ? fh * size : ih * Math.min(fw / iw, fh / ih) * size;
    const cx = fx + fw / 2 + ((Number(d.x) || 0) / 100) * fw, cy = fy + fh / 2 + ((Number(d.y) || 0) / 100) * fh;
    g.save(); g.beginPath(); g.rect(fx, fy, fw, fh); g.clip();
    g.imageSmoothingEnabled = true; g.imageSmoothingQuality = "high";
    g.translate(cx, cy); if (d.flip) g.scale(-1, 1);
    g.drawImage(img, -dw / 2, -dh / 2, dw, dh);
    g.restore();
  }
  return out;
}

// ---- the builder's part: the 3D player's list of pictures (pictures-on/list.js), with this body's places ---------------------
const bkPicList = (st) => ({ most: BK_DECAL_MAX, title: "Pictures and text on the body", about: "Put a picture of your own, or a few words, on the clothes or anywhere on the body: a logo or a name on the chest, a pattern on the trousers, a badge, a face on the hat. It is painted into the skin.",
  key: "spot", spots: bkSpots(st).map((s) => [s.id, s.label]), sliders: [["size", "Size", 10, 200, 80, "How big, as a share of the place it is on (100 = all of it)"], ["x", "Left ↔ right", -60, 60, 0, "Move it sideways"], ["y", "Up ↕ down", -60, 60, 0, "Move it up or down"]],
  checks: [["stretch", "Fill it", "Fill the whole place, even if that squashes the picture"], ["flip", "Flip", ""], ...(st.type === "person" && st.outer ? [["raised", "Over the clothes", "On the outer layer, over the clothes (a badge, a logo). Off: painted into the clothes", true]] : [])],
  add: async (source) => ({ ...bkPicAt(st), ...(await bkDecalLoad(source)) }), wordsAt: () => bkPicAt(st), words: bkDecalWords });
const bkPicAt = (st) => ({ spot: bkSpotFirst(st), size: 70, x: 0, y: 0, stretch: false, flip: false, raised: st.type === "person" && st.outer });
/** Words (the 3D player's pictures-on/words.js) as a decal's picture. */
const bkDecalWords = (w) => { const cv = poWordsDraw(w, 256); return cv ? { src: cv.toDataURL("image/png"), w: cv.width, h: cv.height } : { src: "" }; };
const bkDecalsHtml = (st) => poListHtml(st.decals || [], bkPicList(st));
/** Wire it up. again(): draw the builder's part again (after an add or a remove); changed(): the body needs making again. */
const bkDecalsWire = (r, st, again, changed) => poListWire(r, st.decals ||= [], bkPicList(st), again, changed);
