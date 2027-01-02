// ---- Motion effects: the list of effects (2026-12-12). Each effect is an add-on of its own in
// user-accessible-functionalities/<effect>/: its addon.json is its manifest (its name, what it does, and the settings it
// adds to blocks under "block_settings", which the studio lists in each block's Settings tab), and its page script calls
// mfxRegister once. Effects never use each other: each one draws its part of a frame from the scene's time and its own
// settings, and this file puts the parts together in their order.
//
// An effect: {id, parts: ["big_text", "captions", "cast"], looks: [{name, settings: {fx_…}}]
// (the Catalog's cards; sample: the words a card shows, else "Make it move"), and any of:
//   text(ctx, part, info) → {inner?, words?, ends?, blockMotion?}   the text itself (letters…): inner for big text, words
//                                                                    for captions (one HTML per word); ends: when it's all in
//   wrap(ctx, part, info, html) → html                               something drawn with the text (a line, a shape)
//   anims(ctx, part, info) → [animation]                             movements of the whole text (a path)
//   castPath(path, route, at, o) → [{at, x, y, angle}]               a cast member's path as a curve (see motion paths)
// info for big text: {text, start, motion, lower, ends}; for captions (one group of words at a time): {words: [{word,
// start, end}], start, end, mode, index, ends}.

// An effect's script normally loads after this one (a folder's scripts come before the add-ons inside it); one that
// comes first leaves its effect in MFX_WAITING, which is taken in here.
const MFX_EFFECTS = [];
function mfxRegister(e) {
  if (!e?.id || MFX_EFFECTS.some((x) => x.id === e.id)) return;
  MFX_EFFECTS.push(e);
}
// (2027-01-02) An effect's name, what it does and its order (smaller first) come from its addon.json, in the studio's list of
// add-ons; its script keeps only its drawing and its looks. The effects in that order.
const mfxManifest = (id) => ((typeof S === "object" && S ? S.addons || [] : []).find((a) => a.id === id)) || null;
const mfxOrder = (e) => { const n = mfxManifest(e.id)?.order; return Number.isFinite(n) ? n : 50; };
const mfxInOrder = () => [...MFX_EFFECTS].sort((a, b) => mfxOrder(a) - mfxOrder(b) || a.id.localeCompare(b.id));
(globalThis.MFX_WAITING || []).splice(0).forEach(mfxRegister);
// One of an effect's own looks by the name a setting holds, or undefined: only the table's own entries (a saved value
// like "constructor" or "toString" is no look).
const mfxPick = (table, name) => (typeof name === "string" && Object.hasOwn(table, name) ? table[name] : undefined);
// A setting's value in this scene (a scene's own, else its block's, else d).
const mfxVal = (ctx, part, key, d) => { const v = ctx.val(part, key); return v == null || v === "" ? d : v; };
const mfxNumOf = (ctx, part, key, d) => { const v = Number(ctx.val(part, key)); return Number.isFinite(v) && ctx.val(part, key) !== "" && ctx.val(part, key) != null ? v : d; };
// An @keyframes of this scene (named after it, so two scenes on one page never mix): its name. The same name and body
// asked for twice is written once.
function mfxKeyframes(ctx, name, body) {
  const nm = `${ctx.id}-fx-${name}`, rule = `@keyframes ${nm}{${body}}`;
  if (!ctx.kf.includes(rule)) ctx.kf.push(rule);
  return nm;
}

// What the effects do to one piece of text, put together: what the studio's scene drawing asks for (ADDONS hook
// sceneText). Each effect sees what the ones before it made (info.ends: when the text is all in so far).
function mfxSceneText(ctx, part, info) {
  const out = { anims: [] };
  let cur = { ...info, ends: info.ends ?? info.start ?? 0 }, wraps = [];
  for (const e of mfxInOrder()) {
    if (!(e.parts || []).includes(part)) continue;
    try {
      const r = e.text?.(ctx, part, cur);
      if (r) {
        if (r.inner != null) out.inner = r.inner;
        if (r.words) out.words = r.words;
        if (r.blockMotion === false) out.blockMotion = false;
        if (Number.isFinite(r.ends)) cur = { ...cur, ends: Math.max(cur.ends, r.ends) };
      }
      if (e.wrap) { const at = cur; wraps.push((h) => e.wrap(ctx, part, at, h)); }
      out.anims.push(...(e.anims?.(ctx, part, cur) || []));
    } catch (err) { console.warn(`Motion effect ${e.id}:`, err); }   // (one effect going wrong leaves the scene as it was)
  }
  if (wraps.length) out.wrap = (h) => wraps.reduce((acc, f) => { const r = f(acc); return r == null ? acc : r; }, h);
  return out;
}
// A cast member's path as a curve, when its path asks for one (path.curve) and an effect draws it.
function mfxCastPath(path, route, at, o) {
  for (const e of mfxInOrder()) if (e.castPath) { const r = e.castPath(path, route, at, o); if (r) return r; }
  return null;
}
// The effects, as menus and agents list them (no code): id, name, what, where it shows and its looks.
const mfxList = () => mfxInOrder().map((e) => ({ id: e.id, name: mfxManifest(e.id)?.name || e.id, pic: e.pic || "effects", what: mfxManifest(e.id)?.what || "", parts: e.parts || [], looks: (e.looks || []).map((l) => ({ name: l.name, settings: l.settings, ...(l.sample ? { sample: l.sample } : {}) })) }));
