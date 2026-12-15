// ---- Explainer blocks: what the add-on offers the studio (2026-12-13, the owner). The studio asks each add-on in ADDONS
// for sceneSettings (a scene's own blocks, read from the video's "explainers" field), sceneLayer (the blocks drawn
// with the scene), sceneReady (a map's outlines read before a scene is made), edit (the scene's 📊 Explainer blocks…
// pop-up), catalog (Catalog → Templates → Explainer blocks) and count. A scene without blocks is drawn as before.

// A scene's blocks as saved (the video's explainers field: scene id → list).
const xbOf = (r, c) => (Array.isArray(r?.explainers?.[c?.id]) ? r.explainers[c.id] : []);
// …ready to draw: each block's pictures and clips as addresses.
const xbResolved = (r, items) => items.filter((it) => xbBlock(it?.block)).slice(0, XB_MAX).map((it) => ({ ...it, data: xbBlock(it.block).resolve?.(it.data || {}, r) || it.data || {} }));

ADDONS["explainer-blocks"] = {
  sceneSettings: (r, c) => { const items = xbOf(r, c); return items.length ? { explainers: xbResolved(r, items) } : null; },
  sceneLayer: (ctx) => xbSceneLayer(ctx),
  sceneReady: (parts) => Promise.all((parts?.settings?.explainers || []).map((it) => xbBlock(it.block)?.ready?.(it.data || {}))),
  edit: (r, c, i) => xbSceneDialog(r, c, i),
  catalog: (main) => xbCatalog(main),
  count: () => XB_BLOCKS.length,
  blocks: () => xbList(),
};
// (the map outlines on this Mac, listed once the page has loaded: the pop-up's menu needs them)
setTimeout(() => { if (typeof xbGeoList === "function") xbGeoList(); }, 0);

// ---- the scene's pop-up: its blocks (up to 3), each with when it comes, how long it stays, where it sits, its look and
// its own fields, and the scene playing beside them. Saving changes the video (undo puts it back).
const XB_UI = {};   // scene id → the pop-up's working copy while it is open
function xbMomentOptions(r, c, items, at) {
  const words = (c.voice?.words || []).map((w) => w.word || w.text || "").filter(Boolean);
  const ws = words.length ? words : String(c.narration || "").split(/\s+/).filter(Boolean);
  const groups = [["The scene", [["start", "When the scene starts"], ["text", "When the big text appears"]]],
    ["Its words", [["word:first", "On the first word"], ["word:last", "On the last word"], ...ws.slice(0, 120).map((w, n) => [`word:${n}`, `On “${short(w, 24)}” (word ${n + 1})`])]],
    ...items.slice(0, at).map((it, k) => { const b = xbBlock(it.block); return b ? [`Block ${k + 1} (${b.name})`, (b.moments?.(it.data || {}) || []).map(([m, l]) => [`${b.id}:${k}:${m}`, l])] : null; }).filter((g) => g?.[1].length)];
  return groups;
}
function xbItemHtml(r, c, items, k) {
  const it = items[k], b = xbBlock(it.block), pl = xbPlace(it.place), look = it.look || {};
  const when = it.when || "start", groups = xbMomentOptions(r, c, items, k), known = groups.some(([, xs]) => xs.some(([w]) => w === when));
  return `<div class="card xb-item" data-k="${k}"><div class="row between"><b>${xbE(b?.icon || "")} Block ${k + 1}: ${xbE(b?.name || it.block)}</b><span class="row" style="gap:4px">
      ${k ? `<button type="button" class="mini-btn xb-up" aria-label="Move up" data-tip="Earlier in the list (drawn below the ones after it)">↑</button>` : ""}<button type="button" class="mini-btn xb-del" aria-label="Remove this block" data-tip="Take this block out of the scene">✕</button></span></div>
    <div class="ss-grid" style="margin-top:6px">
      <label>Comes in</label><span class="row" style="gap:6px;flex-wrap:wrap"><select class="xb-when" style="width:auto">${groups.map(([g, xs]) => `<optgroup label="${xbE(g)}">${xs.map(([w, l]) => `<option value="${xbE(w)}" ${w === when ? "selected" : ""}>${xbE(l)}</option>`).join("")}</optgroup>`).join("")}${known ? "" : `<option value="${xbE(when)}" selected>${xbE(when)}</option>`}</select>
        <label style="font-size:12px">+ <input class="xb-off" type="number" step="0.1" min="-60" max="600" value="${xbE(it.offset ?? 0)}" style="width:60px"> s</label>
        <label style="font-size:12px">stays <input class="xb-len" type="number" step="0.5" min="0.5" max="600" value="${xbE(it.length ?? "")}" placeholder="to the end" style="width:80px"> s</label></span>
      <label>Place</label><span class="row" style="gap:6px;flex-wrap:wrap;font-size:12px"><label>across <input class="xb-x" type="number" min="0" max="100" value="${pl.x}" style="width:56px"> %</label><label>down <input class="xb-y" type="number" min="0" max="100" value="${pl.y}" style="width:56px"> %</label><label>width <input class="xb-w" type="number" min="10" max="100" value="${pl.w}" style="width:56px"> %</label></span>
      <label>Look</label><span class="row" style="gap:6px"><select class="xb-theme" style="width:auto">${[["dark", "Dark panel"], ["light", "Light panel"], ["none", "No panel"]].map(([t, l]) => `<option value="${t}" ${(look.theme || "dark") === t ? "selected" : ""}>${l}</option>`).join("")}</select><input type="color" class="xb-accent" value="${xbE(xbColour(look.accent, "#ffc83d"))}" style="width:52px;height:30px;padding:2px" data-tip="Its colour"></span>
    </div>
    <div class="ss-grid xb-form" style="margin-top:8px">${b ? b.form(it.data || {}, r) : `<div class="muted">This block's folder isn't on this Mac: it is kept as it is. ${ADDON_ASK}</div>`}</div></div>`;
}
function xbSceneDialog(r, c, i) {
  const ui = XB_UI[c.id] = { items: JSON.parse(JSON.stringify(xbOf(r, c))) };
  const readAll = () => { $$(".xb-item").forEach((el) => {
    const k = Number(el.dataset.k), it = ui.items[k], b = xbBlock(it.block), q = (s) => $(s, el), len = q(".xb-len").value;
    it.when = q(".xb-when").value; it.offset = Number(q(".xb-off").value) || 0; if (len) it.length = Number(len); else delete it.length;
    it.place = { x: Number(q(".xb-x").value), y: Number(q(".xb-y").value), w: Number(q(".xb-w").value) };
    it.look = { theme: q(".xb-theme").value, accent: q(".xb-accent").value };
    if (b) it.data = b.read($(".xb-form", el), it.data || {});
    if (!it.offset) delete it.offset; if (it.when === "start") delete it.when;
  }); };
  const play = () => {
    const parts = sceneParts(r, c), stage = $("#xb-stage");
    if (!parts || !stage) return;
    const settings = { ...parts.settings, explainers: xbResolved(r, ui.items) };
    Promise.resolve(ADDONS["explainer-blocks"].sceneReady({ settings })).finally(() => tplPreview(stage, parts.slots, settings, true, parts.content, parts.duration));
  };
  const draw = () => {
    modal(`<h2>📊 Explainer blocks: ${xbE(clipLabel(c, i))}</h2>
      <div class="muted" style="font-size:13px;margin:4px 0 10px">Up to ${XB_MAX} blocks drawn into this scene above its pictures and below its text, each coming in at a moment of the scene (its start, a word…). They're kept with the video and drawn every time the scene is made.</div>
      <div class="xb-dialog"><div class="xb-items">${ui.items.map((_, k) => xbItemHtml(r, c, ui.items, k)).join("")}
        ${ui.items.length < XB_MAX ? `<div class="row" style="gap:6px;flex-wrap:wrap">${XB_BLOCKS.map((b) => `<button type="button" class="ghost small xb-add" data-b="${xbE(b.id)}">＋ ${xbE(b.icon)} ${xbE(b.name)}</button>`).join("")}</div>` : ""}</div>
        <div class="xb-side"><div class="tp-stage xb-stage" id="xb-stage"></div><button type="button" class="ghost small xb-play" style="margin-top:6px">▶ Play the scene with these</button></div></div>
      <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" formnovalidate class="ghost">Cancel</button><button value="save">Save</button></div>`, async () => {
      readAll();
      const before = r.explainers || null, next = { ...(r.explainers || {}) };
      if (ui.items.length) next[c.id] = ui.items; else delete next[c.id];
      for (const id of Object.keys(next)) if (!(r.clips || []).some((x) => x.id === id)) delete next[id];   // (scenes since taken out)
      const res = await editStep(`Changed the explainer blocks of ${clipLabel(c, i)} in “${short(r.title)}”`, `reels/${r.id}`, { explainers: Object.keys(next).length ? next : null }, { explainers: before }, pagePath(), false).catch(() => null);
      if (!res) return false;
      delete XB_UI[c.id];
    }, { cls: "xb-modal", onClose: () => delete XB_UI[c.id] });
    $$(".xb-item").forEach((el) => { const it = ui.items[Number(el.dataset.k)]; xbBlock(it.block)?.wire?.($(".xb-form", el), it.data ||= {}); });
    $$(".xb-add").forEach((x) => x.addEventListener("click", () => { readAll(); const b = xbBlock(x.dataset.b); ui.items.push({ block: b.id, place: { ...XB_PLACE }, look: { theme: "dark" }, data: JSON.parse(JSON.stringify(b.sample || {})) }); MODAL.dirty = true; draw(); }));
    $$(".xb-del").forEach((x) => x.addEventListener("click", () => { readAll(); ui.items.splice(Number(x.closest(".xb-item").dataset.k), 1); MODAL.dirty = true; draw(); }));
    $$(".xb-up").forEach((x) => x.addEventListener("click", () => { readAll(); const k = Number(x.closest(".xb-item").dataset.k); [ui.items[k - 1], ui.items[k]] = [ui.items[k], ui.items[k - 1]]; MODAL.dirty = true; draw(); }));
    $(".xb-play")?.addEventListener("click", () => { readAll(); play(); });
    play();
  };
  draw();
}

// ---- Catalog → Templates → Explainer blocks: each block with a short sample that plays while the pointer is on it (or
// once tapped), and where it is set. Nothing here is saved.
function xbCatalog(main) {
  const story = tplOf("story-card"), list = XB_BLOCKS;
  main.innerHTML = `${catalogNav("explainers")}${tplSubNav("explainers")}
    <div class="card"><div class="row" style="gap:6px"><h2>Explainer blocks</h2>${help("Blocks from the explainer blocks add-on. Point at a card to see it. To use one, open a video, pick a scene made from a template, and press 📊 Explainer blocks… in its Scene tab: up to 3 blocks per scene, each coming in at a moment of the scene (its start, a word).")}</div>
      <div class="muted" style="font-size:13px;margin-top:4px">${list.length} block${list.length === 1 ? "" : "s"}. Each is set per scene with 📊 Explainer blocks….</div></div>
    <div class="xb-grid">${list.map((b) => `<button type="button" class="xb-card" data-xb="${xbE(b.id)}" aria-label="Play ${xbE(b.name)}"><div class="tp-stage xb-cstage">${b.sample ? "" : `<div class="muted" style="padding:12px;font-size:12px">Made on this Mac with Manim: see the guide's Manim clips steps.</div>`}</div><span class="xb-name">${xbE(b.icon)} ${xbE(b.name)}</span><span class="muted" style="font-size:12px;text-align:left">${xbE(xbList().find((x) => x.id === b.id)?.what || "")}</span></button>`).join("")}</div>`;
  if (!story) return;
  const slots = story.slots;
  const play = (card) => {
    const b = xbBlock(card.dataset.xb); if (!b?.sample) return;
    const settings = { ...(story.settings || {}), big_text: { ...(story.settings?.big_text || {}) }, explainers: [{ block: b.id, place: { x: 50, y: 50, w: 88 }, look: { theme: "dark" }, data: b.sample }] };
    tplPreview($(".xb-cstage", card), slots, settings, true, { place: SAMPLE.place, chars: [], things: [], text: "", narration: "" }, 7);
    card.classList.add("on");
  };
  const stop = (card) => { const st = $(".xb-cstage", card); st._stop?.(); if (xbBlock(card.dataset.xb)?.sample) st.innerHTML = ""; card.classList.remove("on"); };
  $$(".xb-card").forEach((c) => {
    c.addEventListener("mouseenter", () => play(c));
    c.addEventListener("mouseleave", () => stop(c));
    c.addEventListener("click", () => (c.classList.contains("on") ? stop(c) : play(c)));
  });
}
