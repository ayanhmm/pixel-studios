// ---- Smart overlays: the list of blocks (2026-12-13, the owner). Each block is an add-on of its own in
// user-accessible-functionalities/<block>/ (its addon.json says what it is) whose page script calls xbRegister once.
// Blocks never use each other; this file draws a scene's blocks in their order.
//
// A block: {id, name, icon, aspect? (width / height of its box, or null to fit what it holds), sample (data for the
// Catalog's card), moments(data) → [[key, label]] (moments it adds), form(data, r) → HTML, read(root) → data,
// draw(b, data) → HTML}. b: {ctx, i, t0, t1, D, th (its look), name(part) → a unique name, keys/shown/tween (timing.js
// bound to the scene), ev(key, t) (a moment of its own, "<block>:<i>:<key>"), font, col/colIf/sz/cq/raw (its parts' colours and
// sizes: look.js)}. aspect(data, look) may use the look's sizes.
//
// A scene's blocks (the video's "explainers" field, one list per scene, up to XB_MAX): [{block, when?, offset?,
// length? (s; empty: to the scene's end), place: {x, y, w} (% of the frame: its middle, its width), look: {theme,
// accent, colours, sizes}, layer: {z (its order in Staging → Layers), hide}, data}].

const XB_BLOCKS = [];
const XB_MAX = 3;
// (2027-01-02) A block's name and order (smaller first) come from its addon.json, in the studio's list of add-ons
// ("block_name" where its card's name differs from the add-on's, "order"); its script keeps its drawing. XB_BLOCKS is put in
// that order again whenever it's listed (xbInOrder), since the list of add-ons can come after the scripts.
const xbManifest = (id) => ((typeof S === "object" && S ? S.addons || [] : []).find((a) => a.id === `explainer-${id}`)) || null;
function xbRegister(b) {
  if (!b?.id || XB_BLOCKS.some((x) => x.id === b.id)) return;
  Object.defineProperty(b, "name", { get: () => { const m = xbManifest(b.id); return m?.block_name || m?.name || b.id; }, enumerable: true, configurable: true });
  Object.defineProperty(b, "order", { get: () => { const n = xbManifest(b.id)?.order; return Number.isFinite(n) ? n : 50; }, enumerable: true, configurable: true });
  XB_BLOCKS.push(b);
  xbInOrder();
}
function xbInOrder() { XB_BLOCKS.sort((a, c) => a.order - c.order || a.id.localeCompare(c.id)); return XB_BLOCKS; }
const xbBlock = (id) => XB_BLOCKS.find((b) => b.id === id) || null;
const XB_PLACE = { x: 50, y: 45, w: 80 };
const xbPlace = (p = {}) => ({ x: xbClamp(Number.isFinite(+p.x) ? +p.x : XB_PLACE.x, 0, 100), y: xbClamp(Number.isFinite(+p.y) ? +p.y : XB_PLACE.y, 0, 100), w: xbClamp(Number.isFinite(+p.w) ? +p.w : XB_PLACE.w, 10, 100) });

const xbLayerKey = (it, i) => `overlays.${it?.n ?? i}`;   // its name among the scene's layers: its place in the scene's own list
// One block as drawn in the scene: its box (placed, sized, coming in and going out) around what the block draws.
function xbDrawItem(ctx, it, i) {
  const blk = xbBlock(it?.block);
  if (!blk) return "";
  // (2026-12-27, owner) one of the scene's layers: with no order of its own, just in front of the characters and things, behind the words
  const key = xbLayerKey(it, i), top = Math.max(0, ...(ctx.order || []).filter((o) => /^(characters|things)\./.test(o.key)).map((o) => o.z));
  const zi = ctx.zOf ? ctx.zOf(key, top + 0.1 * (i + 1)) : "";
  if (ctx.LY?.[key]?.hide) return "";
  const D = ctx.D, t0 = xbClamp(xbWhen(ctx, it, 0), 0, Math.max(0, D - 0.2));
  const len = Number(it.length), t1 = Number.isFinite(len) && len > 0 ? Math.min(D, t0 + len) : D;
  const name = (part) => `${blk.id}${i}-${part}`;
  const lk = xbLook(blk, it.data || {}, it.look);
  const b = { ctx, i, t0, t1, D, th: lk.th, col: lk.col, sz: lk.sz, cq: lk.cq, raw: lk.raw, colIf: (k) => (lk.changed(k) ? `;color:${lk.col(k)}` : ""), name,
    keys: (part, ks) => xbKeys(ctx, name(part), ks), shown: (part, a, z) => xbShown(ctx, name(part), a, z), tween: (part, f, to, a, d, e) => xbTween(ctx, name(part), f, to, a, d, e),
    ev: (key, t) => { if (Number.isFinite(t)) ctx.EV[`${blk.id}:${i}:${key}`] = Math.round(t * 1000) / 1000; },
    font: typeof ctx.fontCss === "function" ? ctx.fontCss("big_text") : "" };
  b.ev("in", t0);
  const inner = blk.draw(b, it.data || {});
  if (!inner) return "";
  const pl = xbPlace(it.place), aspect = typeof blk.aspect === "function" ? blk.aspect(it.data || {}, lk) : blk.aspect;
  const anims = [xbTween(ctx, name("in"), "opacity:0;scale:.92", "opacity:1;scale:1", t0, 0.35)];
  if (t1 < D - 0.05) { anims.push(xbTween(ctx, name("out"), "opacity:1", "opacity:0", Math.max(t0 + 0.3, t1 - 0.3), 0.3, "ease-in")); b.ev("out", t1); }
  return `<div class="xb xb-${blk.id}" data-ly-key="${key}" style="position:absolute;${zi}left:${xbNum(pl.x, 2)}%;top:${xbNum(pl.y, 2)}%;width:${xbNum(pl.w, 2)}%;translate:-50% -50%;${aspect ? `aspect-ratio:${xbNum(aspect, 4)};` : ""}container-type:inline-size;box-sizing:border-box;color:${b.th.text};${b.font};animation:${anims.join(",")}">${inner}</div>`;
}
// A scene's blocks (what the studio asks for as it draws a scene: ADDONS hook sceneLayer). One block going wrong is left
// out and the rest are drawn.
function xbSceneLayer(ctx) {
  const items = ctx.settings?.explainers;
  if (!Array.isArray(items) || !items.length) return "";
  return items.slice(0, XB_MAX).map((it, i) => { try { return xbDrawItem(ctx, it, i); } catch (e) { console.warn(`Smart overlay ${it?.block}:`, e); return ""; } }).join("");
}
// The blocks, as menus and agents list them (no code).
const xbList = () => xbInOrder().map((b) => ({ id: b.id, name: b.name, icon: b.icon || "", what: xbManifest(b.id)?.what || "" }));
