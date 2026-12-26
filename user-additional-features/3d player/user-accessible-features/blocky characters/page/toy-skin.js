// Toy-style characters: the picture wrapped round the body (2026-12-26): smooth colours, clothes with clean lines, and shirt and trouser pictures people
// already have (the usual 585×559 clothing layout). 1024×1024, laid out in the same 64×64 units as a pixel skin, so pictures and text on the body
// (blocky-decals.js) work the same. Our own designs. Names start with ty.

const TY_PX = 1024, TY_PARTS = { head: [0, 0, 9, 8, 4.5], body: [28, 0, 12, 12, 6], armR: [0, 18.5, 6, 12, 6], armL: [25, 18.5, 6, 12, 6], legR: [0, 37, 6, 12, 6], legL: [25, 37, 6, 12, 6] };
const tyRects = (part) => bkRects(...TY_PARTS[part]);
const TY_SWATCH = ["hair", "hat", "trim", "back", "shirt", "pants", "skin"], tySwatch = (k) => [TY_SWATCH.indexOf(k) * 6 + 3, 60];
const TY_SHIRTS = [["plain", "T-shirt"], ["long", "Long sleeves"], ["stripes", "Stripes"], ["hoodie", "Hoodie"], ["jacket", "Open jacket"], ["suit", "Suit and tie"], ["dungarees", "Dungarees"], ["checked", "Checked shirt"], ["star", "Star T-shirt"]];
const TY_PANTS = [["plain", "Trousers"], ["jeans", "Jeans"], ["shorts", "Shorts"], ["sporty", "Side stripes"]];

/** Paints it: colours {skin, hair, shirt, trim, pants, shoes, hat, back}, toy {shirt, trousers, wear: {shirt, pants}: pictures already loaded}. */
function tyPaint(colors, toy, wear = {}) {
  const cv = document.createElement("canvas"); cv.width = cv.height = TY_PX;
  const g = cv.getContext("2d"), C = (k) => colors[k] || "#888888", dark = (k, t = 0.25) => bkCss(bkMix(bkHex(C(k)), [0, 0, 0], t)), light = (k, t = 0.25) => bkCss(bkMix(bkHex(C(k)), [255, 255, 255], t));
  g.scale(TY_PX / 64, TY_PX / 64);
  const R = Object.fromEntries(Object.keys(TY_PARTS).map((p) => [p, tyRects(p)])), sides = ["right", "front", "left", "back"];
  const wrap = (p, y, h, c) => { g.fillStyle = c; const a = R[p].right, w = 2 * (TY_PARTS[p][2] + TY_PARTS[p][4]); g.fillRect(a[0] - (y || h < 12 ? 0 : 0.4), a[1] + y, w + 0.4, h); };   // a band all the way round
  const lid = (p, f, c) => { const [x, y, w, h] = R[p][f]; g.fillStyle = c; g.fillRect(x - 0.3, y - 0.3, w + 0.6, h + 0.3); };
  const all = (p, c) => { lid(p, "top", c); lid(p, "bottom", c); wrap(p, 0, TY_PARTS[p][3] + 0.4, c); };
  const on = (p, f, draw) => { const [x, y, w, h] = R[p][f]; g.save(); g.beginPath(); g.rect(x, y, w, h); g.clip(); g.translate(x, y); draw(w, h); g.restore(); };
  const box = (c, x, y, w, h, r = 0) => { g.fillStyle = c; g.beginPath(); g.roundRect(x, y, w, h, r); g.fill(); }, poly = (c, ...p) => { g.fillStyle = c; g.beginPath(); p.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.closePath(); g.fill(); };
  const stroke = (c, w, ...p) => { g.strokeStyle = c; g.lineWidth = w; g.lineCap = "round"; g.beginPath(); p.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.stroke(); };
  TY_SWATCH.forEach((k, i) => { g.fillStyle = C(k); g.fillRect(i * 6, 56.5, 6, 7.5); });
  all("head", C("skin"));
  // trousers and shoes
  const legs = toy.trousers || "plain";
  for (const p of ["legR", "legL"]) {
    all(p, C("pants")); const outer = p === "legR" ? "right" : "left";
    if (legs === "shorts") { wrap(p, 5.6, 6.5, C("skin")); wrap(p, 5.2, 0.4, dark("pants")); wrap(p, 8.4, 1.4, C("trim")); }
    if (legs === "jeans") { on(p, outer, (w) => stroke(light("pants", 0.35), 0.12, [w / 2, 0], [w / 2, 10])); wrap(p, 9, 0.7, light("pants", 0.3)); on(p, "front", (w) => { box(light("pants", 0.14), 1.4, 3.6, w - 2.8, 2.6, 1); stroke(light("pants", 0.35), 0.1, [0.4, 0.6], [2.4, 1.6], [w - 0.4, 1.6]); }); on(p, "back", (w) => { box(dark("pants", 0.12), 1.4, 0.8, w - 2.8, 2.6, 0.4); }); }
    if (legs === "sporty") on(p, outer, (w) => { box(C("trim"), w / 2 - 1, 0, 0.7, 10); box(C("trim"), w / 2 + 0.3, 0, 0.7, 10); });
    wrap(p, 9.8, 2.6, C("shoes")); wrap(p, 11.3, 1.1, light("shoes", 0.55)); lid(p, "bottom", dark("shoes", 0.3));
    on(p, "front", (w) => { for (const y of [10.05, 10.55, 11]) box(light("shoes", 0.75), w / 2 - 1.1, y, 2.2, 0.2, 0.1); });
  }
  // the shirt
  const s = toy.shirt || "plain", top = s === "dungarees" ? "trim" : "shirt", sleeves = ["long", "hoodie", "jacket", "suit", "checked"].includes(s) ? 10.2 : 5;
  all("body", C(top));
  for (const p of ["armR", "armL"]) { all(p, C("skin")); lid(p, "top", C(top)); wrap(p, 0, sleeves, C(top)); wrap(p, sleeves - 0.35, 0.35, dark(top, 0.18)); }
  wrap("body", 11.2, 1.2, C("pants")); wrap("body", 11, 0.4, dark("pants", 0.45)); lid("body", "bottom", C("pants"));
  const neck = (c = "skin") => on("body", "front", (w) => { g.fillStyle = C(c); g.beginPath(); g.ellipse(w / 2, 0, 2.1, 1.15, 0, 0, 7); g.fill(); g.strokeStyle = dark(top, 0.2); g.lineWidth = 0.22; g.stroke(); });
  if (["plain", "long", "stripes", "star"].includes(s)) neck();
  if (s === "stripes") { for (let y = 1.8; y < 10.8; y += 2.4) wrap("body", y, 1.1, C("trim")); for (const p of ["armR", "armL"]) for (let y = 1.8; y < sleeves - 1; y += 2.4) wrap(p, y, 1.1, C("trim")); neck(); }
  if (s === "star") on("body", "front", (w, h) => poly(C("trim"), ...[...Array(10).keys()].map((i) => { const a = i * Math.PI / 5, r = i % 2 ? 1.25 : 2.9; return [w / 2 + Math.sin(a) * r, h / 2 - 0.1 - Math.cos(a) * r]; })));
  if (s === "hoodie") { on("body", "front", (w) => { box(dark("shirt", 0.14), 2.2, 6.7, w - 4.4, 3.3, 0.9); stroke(dark("shirt", 0.28), 0.14, [2.6, 6.8], [3.8, 9.8]); stroke(dark("shirt", 0.28), 0.14, [w - 2.6, 6.8], [w - 3.8, 9.8]); g.fillStyle = dark("shirt", 0.3); g.beginPath(); g.ellipse(w / 2, 0, 2.9, 1.7, 0, 0, 7); g.fill(); stroke(C("trim"), 0.3, [w / 2 - 1, 1.3], [w / 2 - 1.2, 4.2]); stroke(C("trim"), 0.3, [w / 2 + 1, 1.3], [w / 2 + 1.2, 3.8]); });
    on("body", "back", (w) => box(dark("shirt", 0.12), 2.2, -2, w - 4.4, 5.2, 2)); wrap("body", 10.3, 0.7, dark("shirt", 0.16)); }
  if (s === "jacket") { on("body", "front", (w) => { box(C("trim"), 3.6, 0, w - 7.2, 11, 0); poly(dark("shirt", 0.2), [2, 0], [3.6, 0], [4.6, 3.4], [3.4, 5], [2.6, 3]); poly(dark("shirt", 0.2), [w - 2, 0], [w - 3.6, 0], [w - 4.6, 3.4], [w - 3.4, 5], [w - 2.6, 3]); stroke(dark("shirt", 0.35), 0.16, [3.6, 0], [3.6, 11]); stroke(dark("shirt", 0.35), 0.16, [w - 3.6, 0], [w - 3.6, 11]); for (const x of [0.9, w - 2.9]) box(dark("shirt", 0.22), x, 7.2, 2, 0.32, 0.15); g.fillStyle = C("skin"); g.beginPath(); g.ellipse(w / 2, 0, 1.8, 0.9, 0, 0, 7); g.fill(); }); }
  if (s === "suit") on("body", "front", (w) => { poly("#f4f4f2", [w / 2 - 2.3, 0], [w / 2 + 2.3, 0], [w / 2, 6.4]); poly(C("trim"), [w / 2 - 0.55, 0.3], [w / 2 + 0.55, 0.3], [w / 2 + 0.38, 1.2], [w / 2 + 0.75, 4.4], [w / 2, 5.5], [w / 2 - 0.75, 4.4], [w / 2 - 0.38, 1.2]); for (const k of [-1, 1]) poly(light("shirt", 0.14), [w / 2 + k * 2.3, 0], [w / 2 + k * 3.6, 0.2], [w / 2 + k * 3.4, 3.6], [w / 2, 6.6]); stroke(dark("shirt", 0.4), 0.14, [w / 2, 6.6], [w / 2, 11]); for (const y of [7.6, 9.4]) { g.fillStyle = dark("shirt", 0.5); g.beginPath(); g.arc(w / 2 - 0.5, y, 0.25, 0, 7); g.fill(); } box("#f4f4f2", 1.4, 3.2, 1.7, 0.45); });
  if (s === "dungarees") { on("body", "front", (w) => { box(C("shirt"), 2.4, 4, w - 4.8, 8, 0.4); for (const x of [2.4, w - 3.7]) { box(C("shirt"), x, -1, 1.3, 6.4); g.fillStyle = "#f2c84b"; g.beginPath(); g.arc(x + 0.65, 4.8, 0.42, 0, 7); g.fill(); } box(dark("shirt", 0.16), w / 2 - 1.7, 5.4, 3.4, 2.5, 0.4); }); on("body", "back", (w) => { box(C("shirt"), 2.4, 6, w - 4.8, 6, 0.4); for (const x of [2.4, w - 3.7]) box(C("shirt"), x, -1, 1.3, 8); }); wrap("body", 8.6, 3.8, C("shirt")); on("body", "front", (w) => box(C("shirt"), 2.4, 8, w - 4.8, 4)); }
  if (s === "checked") for (const p of ["body", "armR", "armL"]) { const h = p === "body" ? 11 : sleeves; for (const f of sides) on(p, f, (w) => { g.globalAlpha = 0.45; for (let x = 0.6; x < w; x += 2.4) box(C("trim"), x, 0, 1.1, h); for (let y = 0.6; y < h - 0.8; y += 2.4) box(C("trim"), 0, y, w, 1.1); g.globalAlpha = 1; if (p === "body" && f === "front") { stroke(dark("shirt", 0.4), 0.16, [w / 2, 0], [w / 2, 11]); poly(light("shirt", 0.2), [w / 2, 1.6], [w / 2 - 2.6, 0], [w / 2 + 2.6, 0]); } }); }
  // pictures of clothes the owner has, in the usual layout, over bare skin
  const lay = (im, p, map) => { for (const [f, [x, y, w, h]] of Object.entries(map)) g.drawImage(im, x, y, w, h, ...R[p][f]); };
  if (wear.pants) { for (const p of ["legR", "legL"]) { all(p, C("skin")); lay(wear.pants, p, TY_WEAR[p]); } if (wear.shirt) { all("body", C("skin")); lay(wear.pants, "body", TY_WEAR.body); } }
  if (wear.shirt) { if (!wear.pants) { all("body", C("skin")); } for (const p of ["armR", "armL"]) all(p, C("skin")); for (const [p, q] of [["body", "body"], ["armR", "legR"], ["armL", "legL"]]) lay(wear.shirt, p, TY_WEAR[q]); }
  return cv;
}

/** Where each part is on a 585×559 clothing picture (the same for a shirt's arms and trousers' legs). */
const TY_WEAR_SIZE = [585, 559], TY_LIMB = (xs, ux) => ({ ...Object.fromEntries(Object.entries(xs).map(([f, x]) => [f, [x, 355, 64, 128]])), top: [ux, 289, 64, 64], bottom: [ux, 485, 64, 64] });
const TY_WEAR = { body: { right: [165, 74, 64, 128], front: [231, 74, 128, 128], left: [361, 74, 64, 128], back: [427, 74, 128, 128], top: [231, 8, 128, 64], bottom: [231, 204, 128, 64] },
  legR: TY_LIMB({ left: 19, back: 85, right: 151, front: 217 }, 217), legL: TY_LIMB({ front: 308, left: 374, back: 440, right: 506 }, 308) };
/** A clothing picture someone chose → its address, kept in the character (or a plain sentence why not). */
async function tyWearLoad(file) {
  const img = new Image(), url = URL.createObjectURL(file);
  try {
    img.src = url; try { await img.decode(); } catch { throw new Error("That file isn't a picture the studio can read. Use a PNG."); }
    const [w, h] = TY_WEAR_SIZE, W = img.naturalWidth, H = img.naturalHeight;
    if (W < w || W > 4 * w || Math.abs(W / H - w / h) > 0.01) throw new Error(`That picture is ${W}×${H}. Clothes are pictures of 585×559 (or the same shape, up to four times as big).`);
    const cv = document.createElement("canvas"); [cv.width, cv.height] = [w, h]; const g = cv.getContext("2d"); g.imageSmoothingQuality = "high"; g.drawImage(img, 0, 0, w, h);
    return cv.toDataURL("image/png");
  } finally { URL.revokeObjectURL(url); }
}
/** An empty clothing picture with every place outlined and named, to draw on. what: shirt | pants. */
function tyWearSheet(what) {
  const cv = document.createElement("canvas"); [cv.width, cv.height] = TY_WEAR_SIZE; const g = cv.getContext("2d"), limb = what === "shirt" ? "arm" : "leg";
  g.font = "11px sans-serif"; g.textAlign = "center"; g.fillStyle = "#333"; g.fillText(`Pixel Studios · ${what === "shirt" ? "shirt" : "trousers"}: draw inside the boxes, leave the rest clear for bare skin`, 292, 335);
  for (const [part, name] of [["body", "body"], ["legR", `right ${limb}`], ["legL", `left ${limb}`]]) for (const [f, [x, y, w, h]] of Object.entries(TY_WEAR[part])) { g.fillStyle = part === "body" ? "#dfe9f7" : "#f7e9df"; g.fillRect(x, y, w, h); g.strokeStyle = "#8894a8"; g.strokeRect(x + 0.5, y + 0.5, w - 1, h - 1); g.fillStyle = "#445"; g.fillText(name, x + w / 2, y + h / 2 - 3); g.fillText(f, x + w / 2, y + h / 2 + 11); }
  return cv;
}
