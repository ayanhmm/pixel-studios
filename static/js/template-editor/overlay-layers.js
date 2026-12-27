// ------------------------------------------------------------ Smart overlays in Staging → Layers (2026-12-27)
// (owner: "they are not appearing in the layers option to layer them up") A scene's smart overlays are kept with the video, not with the
// scene's pictures, so what is changed in Layers waits here with the rest of the template editor's draft and is written into them by
// Save for this scene. A layer's key is overlays.<n>, n its place in the scene's list. The add-on says what an overlay's place and order
// are (its `layers`: read, put, name); without it there are none.
// draft: {key: {x, y, size, z, hide}}, null = back to the overlay's own default. live() → {rr, cc}: the video and scene as saved now.
const isOverlay = (key) => String(key).startsWith("overlays.");
function overlayLayers(draft, live) {
  const own = () => ADDONS["explainer-blocks"]?.layers, items = () => { const { rr, cc } = live(); return rr.explainers?.[cc.id] || []; };
  const at = (key) => items()[Number(key.split(".")[1])];
  const now = () => items().map((it, n) => draft[`overlays.${n}`] ? own().put(it, draft[`overlays.${n}`]) : it);
  const changed = () => !!own() && !sameJson(now(), items());
  const all = () => ({ ...live().rr.explainers, [live().cc.id]: now() });
  return { changed, all,
    read: (key) => (at(key) && own() ? own().read(own().put(at(key), draft[key] || {})) : {}),
    put: (key, f, v) => { draft[key] = { ...draft[key], [f]: v }; },
    name: (key) => (at(key) && own()?.name(at(key))) || "Smart overlay",
    unorder: () => items().forEach((_, n) => { draft[`overlays.${n}`] = { z: null, hide: null }; }),   // (their places are their own: only the order goes back)
    moved: (from) => { const was = { ...draft }; Object.keys(draft).forEach((k) => delete draft[k]); from.forEach((old, n) => { if (was[`overlays.${old}`]) draft[`overlays.${n}`] = was[`overlays.${old}`]; }); },   // the scene's list changed: from[n] is where the one now at n was (-1: new)
    reel: () => (changed() ? { ...live().rr, explainers: all() } : live().rr),   // the video as it will be, for the preview
    save: (label) => editStep(label, `reels/${live().rr.id}`, { explainers: all() }, { explainers: live().rr.explainers || null }, pagePath(), false) };
}
