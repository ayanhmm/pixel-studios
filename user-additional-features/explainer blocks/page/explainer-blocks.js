// ---- Explainer blocks: what the add-on offers the studio (2026-12-13, the owner). The studio asks each add-on in ADDONS
// for sceneSettings (a scene's own blocks, read from the video's "explainers" field), sceneLayer (the blocks drawn
// with the scene), sceneReady (a map's outlines read before a scene is made), panel (a scene's template editor → Staging →
// 📊 Explainer blocks; since 2026-12-19), edit (the pop-up that Catalog's ＋ Add to a scene… opens; it was the clips editor's
// 📊 Explainer blocks… button until 2026-12-19), catalog (Catalog → Templates → Explainer blocks) and count. A scene without
// blocks is drawn as before.

// A scene's blocks as saved (the video's explainers field: scene id → list).
const xbOf = (r, c) => (Array.isArray(r?.explainers?.[c?.id]) ? r.explainers[c.id] : []);
// …ready to draw: each block's pictures and clips as addresses.
const xbResolved = (r, items) => items.filter((it) => xbBlock(it?.block)).slice(0, XB_MAX).map((it) => ({ ...it, data: xbBlock(it.block).resolve?.(it.data || {}, r) || it.data || {} }));

ADDONS["explainer-blocks"] = {
  sceneSettings: (r, c) => { const items = xbOf(r, c); return items.length ? { explainers: xbResolved(r, items) } : null; },
  sceneLayer: (ctx) => xbSceneLayer(ctx),
  sceneReady: (parts) => Promise.all((parts?.settings?.explainers || []).map((it) => xbBlock(it.block)?.ready?.(it.data || {}))),
  edit: (r, c, i) => xbSceneDialog(r, c, i),
  panel: (host, r, c, i) => xbScenePanel(host, r, c, i),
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
const XB_OPEN = new WeakSet();   // the blocks unfolded (not saved: they start folded)
// the first words a block's fields hold (its question, its title…), for its folded line
function xbFirstWords(d) {
  if (typeof d === "string") return /^(#|https?:|\/|[\w-]*$)/.test(d.trim()) ? "" : d.trim();
  if (!d || typeof d !== "object") return "";
  if (typeof d.title === "string" && d.title.trim()) return d.title.trim();
  for (const v of Object.values(d)) { const t = xbFirstWords(v); if (t) return t; }
  return "";
}
const xbLine = (data, comes) => { const said = xbFirstWords(data); return [said && `“${short(said, 40)}”`, comes].filter(Boolean).join(" · "); };
// each block's own fields, and its fold remembered while the box is open
function xbWireItems(root, items) {
  $$(".xb-item", root).forEach((el) => { const it = items[Number(el.dataset.k)];
    el.addEventListener("toggle", () => { if (el.open) XB_OPEN.add(it); else XB_OPEN.delete(it); });
    $$("summary button", el).forEach((b) => b.addEventListener("click", (e) => e.preventDefault()));   // ↑ and ✕ don't fold it
    const b = xbBlock(it.block); b?.wire?.($(".xb-form", el), it.data ||= {});
    el.addEventListener("change", () => { $(".xb-sum .muted", el).textContent = xbLine(b ? b.read($(".xb-form", el), it.data || {}) : it.data, $(".xb-when", el).selectedOptions[0]?.textContent || ""); }); });   // its line says what it says now
}
const xbNewItem = (b) => { const it = { block: b.id, place: { ...XB_PLACE }, look: { theme: "dark" }, data: JSON.parse(JSON.stringify(b.sample || {})) }; XB_OPEN.add(it); return it; };
function xbItemHtml(r, c, items, k) {
  const it = items[k], b = xbBlock(it.block), pl = xbPlace(it.place), look = it.look || {};
  const when = it.when || "start", groups = xbMomentOptions(r, c, items, k), known = groups.some(([, xs]) => xs.some(([w]) => w === when));
  const comes = groups.flatMap(([, xs]) => xs).find(([w]) => w === when)?.[1] || when;
  // (2026-12-24, owner) each block folds: its line says what it is, what it says and when it comes; one you add opens
  return `<details class="cc-sec xb-item" data-k="${k}" ${XB_OPEN.has(it) ? "open" : ""}><summary><span class="xb-sum"><b>${xbE(b?.icon || "")} ${xbE(b?.name || it.block)}</b><span class="muted">${xbE(xbLine(it.data, comes))}</span></span><span class="row" style="gap:4px">
      ${k ? `<button type="button" class="mini-btn xb-up" aria-label="Move up" data-tip="Earlier in the list (drawn below the ones after it)">↑</button>` : ""}<button type="button" class="mini-btn xb-del" aria-label="Remove this block" data-tip="Take this block out of the scene">✕</button></span></summary><div class="cc-sec-b">
    <div class="ss-grid" style="margin-top:6px">
      <label>Comes in</label><span class="row" style="gap:6px;flex-wrap:wrap"><select class="xb-when" style="width:auto">${groups.map(([g, xs]) => `<optgroup label="${xbE(g)}">${xs.map(([w, l]) => `<option value="${xbE(w)}" ${w === when ? "selected" : ""}>${xbE(l)}</option>`).join("")}</optgroup>`).join("")}${known ? "" : `<option value="${xbE(when)}" selected>${xbE(when)}</option>`}</select>
        <label style="font-size:12px">+ <input class="xb-off" type="number" step="0.1" min="-60" max="600" value="${xbE(it.offset ?? 0)}" style="width:60px"> s</label>
        <label style="font-size:12px">stays <input class="xb-len" type="number" step="0.5" min="0.5" max="600" value="${xbE(it.length ?? "")}" placeholder="to the end" style="width:104px"> s</label></span>
      <label>Place</label><span class="row" style="gap:6px;flex-wrap:wrap;font-size:12px"><label>across <input class="xb-x" type="number" min="0" max="100" value="${pl.x}" style="width:56px"> %</label><label>down <input class="xb-y" type="number" min="0" max="100" value="${pl.y}" style="width:56px"> %</label><label>width <input class="xb-w" type="number" min="10" max="100" value="${pl.w}" style="width:56px"> %</label></span>
      <label>Look</label><span class="row" style="gap:6px"><select class="xb-theme" style="width:auto">${[["dark", "Dark panel"], ["light", "Light panel"], ["none", "No panel"]].map(([t, l]) => `<option value="${t}" ${(look.theme || "dark") === t ? "selected" : ""}>${l}</option>`).join("")}</select><input type="color" class="xb-accent" value="${xbE(xbColour(look.accent, "#ffc83d"))}" style="width:52px;height:30px;padding:2px" data-tip="Its colour"></span>
    </div>
    <div class="ss-grid xb-form" style="margin-top:8px">${b ? b.form(it.data || {}, r) : `<div class="muted">This block's folder isn't on this Mac: it is kept as it is. ${ADDON_ASK}</div>`}</div></div></details>`;
}
// add: a block to add as it opens (Catalog → Explainer blocks' ＋ Add to a scene…), when the scene has room for it.
function xbSceneDialog(r, c, i, add = null) {
  const ui = XB_UI[c.id] = { items: JSON.parse(JSON.stringify(xbOf(r, c))) };
  const added = !!add && ui.items.length < XB_MAX;
  if (added) { ui.items.push(add); XB_OPEN.add(add); }
  const readAll = () => xbReadItems(document, ui.items);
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
    xbWireItems(document, ui.items);
    $$(".xb-add").forEach((x) => x.addEventListener("click", () => { readAll(); ui.items.push(xbNewItem(xbBlock(x.dataset.b))); MODAL.dirty = true; draw(); }));
    $$(".xb-del").forEach((x) => x.addEventListener("click", () => { readAll(); ui.items.splice(Number(x.closest(".xb-item").dataset.k), 1); MODAL.dirty = true; draw(); }));
    $$(".xb-up").forEach((x) => x.addEventListener("click", () => { readAll(); const k = Number(x.closest(".xb-item").dataset.k); [ui.items[k - 1], ui.items[k]] = [ui.items[k], ui.items[k - 1]]; MODAL.dirty = true; draw(); }));
    $(".xb-play")?.addEventListener("click", () => { readAll(); play(); });
    play();
  };
  draw();
  if (added) MODAL.dirty = true;   // (the added block is a change to save)
  else if (add) toast(`This scene already has ${XB_MAX} blocks: take one out to add another`);
}
// what each block's fields say now, into its item (the pop-up's and the template editor's)
function xbReadItems(root, items) {
  $$(".xb-item", root).forEach((el) => {
    const k = Number(el.dataset.k), it = items[k], b = xbBlock(it?.block), q = (s) => $(s, el);
    if (!it) return;
    const len = q(".xb-len").value;
    it.when = q(".xb-when").value; it.offset = Number(q(".xb-off").value) || 0; if (len) it.length = Number(len); else delete it.length;
    it.place = { x: Number(q(".xb-x").value), y: Number(q(".xb-y").value), w: Number(q(".xb-w").value) };
    it.look = { theme: q(".xb-theme").value, accent: q(".xb-accent").value };
    if (b) it.data = b.read($(".xb-form", el), it.data || {});
    if (!it.offset) delete it.offset; if (it.when === "start") delete it.when;
  });
}
// the same value whatever order its keys came back in (the studio may store them in another order)
const xbSame = (v) => JSON.stringify(v, (k, x) => (x && typeof x === "object" && !Array.isArray(x) ? Object.fromEntries(Object.keys(x).sort().map((y) => [y, x[y]])) : x));

// ---- (2026-12-19, owner) a scene's blocks inside its template editor → Staging → 📊 Explainer blocks (the clips editor's
// Scene tab lost its 📊 Explainer blocks… button). Drawn into the box the editor gives; each change is saved on the video at
// once (undo puts it back), like the scene's background and pictures there, while the rest of that pop-up waits for its Save.
// The editor calls this again whenever the page is drawn: the box is only drawn again when the saved blocks changed.
function xbScenePanel(host, r, c, i) {
  host._xb = { r, c, i };
  const sig = xbSame(xbOf(r, c));
  if (host.dataset.sig === sig && host.querySelector(".xb-panel")) return;
  host.dataset.sig = sig;
  const items = JSON.parse(JSON.stringify(xbOf(r, c)));
  let timer = 0;
  const save = async () => {
    clearTimeout(timer);
    xbReadItems(host, items);
    const { r: rr, c: cc, i: ii } = host._xb;
    if (xbSame(items) === xbSame(xbOf(rr, cc))) return;
    const before = rr.explainers || null, next = { ...(rr.explainers || {}) };
    if (items.length) next[cc.id] = JSON.parse(JSON.stringify(items)); else delete next[cc.id];
    for (const id of Object.keys(next)) if (!(rr.clips || []).some((x) => x.id === id)) delete next[id];   // (scenes since taken out)
    host.dataset.sig = xbSame(items);   // already drawn as it will be
    const st = $(".xb-saved", host); if (st) st.textContent = "Saving…";
    const ok = await editStep(`Changed the explainer blocks of ${clipLabel(cc, ii)} in “${short(rr.title)}”`, `reels/${rr.id}`, { explainers: Object.keys(next).length ? next : null }, { explainers: before }, pagePath(), false).then(() => true).catch(() => false);
    if (!ok) host.dataset.sig = "";
    const st2 = $(".xb-saved", host); if (st2) { st2.textContent = ok ? "✓ Saved" : "Not saved: try again"; st2.classList.toggle("err", !ok); }
  };
  const soon = () => { clearTimeout(timer); timer = setTimeout(save, 400); };
  const play = () => {
    const { r: rr, c: cc } = host._xb, parts = sceneParts(rr, cc), stage = $(".xb-stage", host);
    if (!parts || !stage) return;
    stage.hidden = false;
    const settings = { ...parts.settings, explainers: xbResolved(rr, items) };
    Promise.resolve(ADDONS["explainer-blocks"].sceneReady({ settings })).finally(() => tplPreview(stage, parts.slots, settings, true, parts.content, parts.duration));
  };
  const draw = () => {
    const { r: rr, c: cc } = host._xb;
    host.innerHTML = `<div class="xb-panel"><div class="muted" style="font-size:12px;margin:6px 0">Quizzes, timelines, charts, comic panels, maps and Manim clips drawn into this scene, up to ${XB_MAX}, each coming in at a moment of it (its start, a word…). Saved at once (the rest of this pop-up waits for Save). <span class="xb-saved"></span></div>
      <div class="xb-items xb-inline">${items.map((_, k) => xbItemHtml(rr, cc, items, k)).join("") || `<div class="muted" style="font-size:12px">No blocks in this scene yet.</div>`}</div>
      ${items.length < XB_MAX ? `<div class="row xb-adds" style="gap:6px;flex-wrap:wrap;margin-top:8px">${XB_BLOCKS.map((b) => `<button type="button" class="ghost small xb-add" data-b="${xbE(b.id)}">＋ ${xbE(b.icon)} ${xbE(b.name)}</button>`).join("")}</div>` : `<div class="muted" style="font-size:12px;margin-top:8px">This scene has ${XB_MAX} blocks: take one out to add another.</div>`}
      ${items.length ? `<div class="xb-side xb-inline-side"><button type="button" class="ghost small xb-play" style="margin-top:8px">▶ Play the scene with these</button><div class="tp-stage xb-stage" hidden></div></div>` : ""}</div>`;
    xbWireItems(host, items);
    $$(".xb-add", host).forEach((x) => x.addEventListener("click", () => { xbReadItems(host, items); items.push(xbNewItem(xbBlock(x.dataset.b))); draw(); save(); }));
    $$(".xb-del", host).forEach((x) => x.addEventListener("click", () => { xbReadItems(host, items); items.splice(Number(x.closest(".xb-item").dataset.k), 1); draw(); save(); }));
    $$(".xb-up", host).forEach((x) => x.addEventListener("click", () => { xbReadItems(host, items); const k = Number(x.closest(".xb-item").dataset.k); [items[k - 1], items[k]] = [items[k], items[k - 1]]; draw(); save(); }));
    $(".xb-play", host)?.addEventListener("click", () => { xbReadItems(host, items); play(); });
  };
  // typing and picks save a moment after the last change, and when you leave the box (a block's own buttons change its fields too)
  host.onchange = (e) => { if (e.target.closest(".xb-item")) soon(); };
  host.onfocusout = (e) => { if (!host.contains(e.relatedTarget)) soon(); };
  draw();
}
// (Catalog → Templates → Explainer blocks: catalog-tab.js)
