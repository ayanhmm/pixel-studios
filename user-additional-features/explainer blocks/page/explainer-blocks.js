// ---- Smart overlays: what the add-on offers the studio (2026-12-13, the owner). The studio asks each add-on in ADDONS
// for sceneSettings (a scene's own blocks, read from the video's "explainers" field), sceneLayer (the blocks drawn
// with the scene), sceneReady (a map's outlines read before a scene is made), panel (a scene's template editor → Blocks →
// 📊 Smart overlays; since 2026-12-19), edit (the pop-up that Catalog's ＋ Add to a scene… opens; it was the clips editor's
// 📊 Smart overlays… button until 2026-12-19), catalog (Catalog → Templates → Smart overlays) and count. A scene without
// blocks is drawn as before.

// A scene's blocks as saved (the video's explainers field: scene id → list).
const xbOf = (r, c) => (Array.isArray(r?.explainers?.[c?.id]) ? r.explainers[c.id] : []);
// …ready to draw: each block's pictures and clips as addresses.
const xbResolved = (r, items) => items.map((it, n) => ({ ...it, n })).filter((it) => xbBlock(it?.block)).slice(0, XB_MAX).map((it) => ({ ...it, data: xbBlock(it.block).resolve?.(it.data || {}, r) || it.data || {} }));

ADDONS["explainer-blocks"] = {
  sceneSettings: (r, c) => { const items = xbOf(r, c); return items.length ? { explainers: xbResolved(r, items) } : null; },
  sceneLayer: (ctx) => xbSceneLayer(ctx),
  layersOf: (settings) => Object.fromEntries((settings?.explainers || []).map((it, i) => [xbLayerKey(it, i), it.layer || {}])),   // their order among the scene's layers
  // what Staging → Layers changes of one: its place, its order and whether it shows
  layers: { read: (it) => { const p = xbPlace(it.place); return { x: p.x, y: p.y, size: p.w, ...(it.layer || {}) }; }, put: (it, v) => xbPutLayer(it, v), name: (it) => { const b = xbBlock(it.block), said = xbFirstWords(it.data); return `${b?.icon || "📊"} ${b?.name || it.block}${said ? `: ${short(said, 24)}` : ""}`; } },
  sceneReady: (parts) => Promise.all((parts?.settings?.explainers || []).map((it) => xbBlock(it.block)?.ready?.(it.data || {}))),
  edit: (r, c, i) => xbSceneDialog(r, c, i),
  panel: (host, r, c, i, moved) => xbScenePanel(host, r, c, i, moved),   // moved(from): the list's new order, told to the editor's Layers
  instruction: (r, c) => xbInstruction(r, c),
  catalog: (main) => xbCatalog(main),
  pages: () => (typeof xbPages === "function" ? xbPages() : []),   // its pages in the Catalog's side column
  count: () => XB_BLOCKS.length,
  blocks: () => xbList(),
};
// (the map outlines on this Mac, listed once the page has loaded: the pop-up's menu needs them)
setTimeout(() => { if (typeof xbGeoList === "function") xbGeoList(); }, 0);

// what a scene's template editor → Smart overlays → Instruction says: each block, its words, when it comes, how long it stays and where it sits
function xbInstruction(r, c) {
  const items = xbOf(r, c);
  return items.map((it, k) => {
    const b = xbBlock(it.block), pl = xbPlace(it.place), when = it.when || "start", said = xbFirstWords(it.data);
    const comes = xbMomentOptions(r, c, items, k).flatMap(([, xs]) => xs).find(([w]) => w === when)?.[1] || when;
    return `Smart overlay ${k + 1}: ${b?.name || it.block}${said ? `, “${short(said, 60)}”` : ""}. ${b ? xbList().find((x) => x.id === b.id)?.what || "" : ""}\nIt comes in ${comes.replace(/^[A-Z]/, (l) => l.toLowerCase())}${it.offset ? `, ${it.offset} s after that` : ""}, stays ${it.length ? `${it.length} s` : "to the end"}, centred at ${pl.x} % across and ${pl.y} % down, ${pl.w} % of the frame wide, above the pictures and below the text.`;
  }).join("\n") || "Smart overlays: none in this scene.";
}
// ---- the scene's pop-up: its blocks (up to 3), each with when it comes, how long it stays, where it sits, its look and
// its own fields, and the scene playing beside them. Saving changes the video (undo puts it back).
const XB_UI = {};   // scene id → the pop-up's working copy while it is open
function xbMomentOptions(r, c, items, at) {
  const words = (c.voice?.words || []).map((w) => w.word || w.text || "").filter(Boolean);
  const ws = words.length ? words : String(c.narration || "").split(/\s+/).filter(Boolean);
  const groups = [["The scene", [["start", "When the scene starts"], ["text", "When the title text appears"]]],
    ["Its words", [["word:first", "On the first word"], ["word:last", "On the last word"], ...ws.slice(0, 120).map((w, n) => [`word:${n}`, `On “${short(w, 24)}” (word ${n + 1})`])]],
    ...(typeof markMomentGroups === "function" ? markMomentGroups(c.time_marks || {}) : []),   // (2026-12-30) add-ons' moments (the core's time-marks.js)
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
    $$(".xb-slide input", el).forEach((x) => x.addEventListener("input", () => { x.nextElementSibling.textContent = `${x.value} %`; }));
    $$("summary button", el).forEach((b) => b.addEventListener("click", (e) => e.preventDefault()));   // ↑ and ✕ don't fold it
    const b = xbBlock(it.block); b?.wire?.($(".xb-form", el), it.data ||= {});
    xbWireLook($(".xb-look", el), $(".xb-form", el), b, () => b.read($(".xb-form", el), it.data || {}), it.look || {});
    el.addEventListener("change", () => { $(".xb-sum .muted", el).textContent = xbLine(b ? b.read($(".xb-form", el), it.data || {}) : it.data, $(".xb-when", el).selectedOptions[0]?.textContent || ""); }); });   // its line says what it says now
}
const xbNewItem = (b) => { const it = { block: b.id, place: { ...XB_PLACE }, look: { theme: "dark" }, data: JSON.parse(JSON.stringify(b.sample || {})) }; XB_OPEN.add(it); return it; };
function xbItemHtml(r, c, items, k) {
  const it = items[k], b = xbBlock(it.block), pl = xbPlace(it.place), look = it.look || {};
  const when = it.when || "start", groups = xbMomentOptions(r, c, items, k), known = groups.some(([, xs]) => xs.some(([w]) => w === when));
  const comes = groups.flatMap(([, xs]) => xs).find(([w]) => w === when)?.[1] || when;
  const slide = (cls, label, v, lo) => `<label>${label}</label><span class="xb-slide"><input class="${cls}" type="range" min="${lo}" max="100" value="${v}" aria-label="${label}"><output>${v} %</output></span>`;
  const part = (name, body, cls = "") => `<section class="xb-part"><h4>${name}</h4><div class="ss-grid ${cls}">${body}</div></section>`;
  // (2026-12-24, owner) each block folds: its line says what it is, what it says and when it comes; one you add opens
  // (2026-12-27, owner: "improve the ui of this section") inside, what it says first, then when it shows beside where, then its look (look-fields.js)
  return `<details class="cc-sec xb-item" data-k="${k}" ${XB_OPEN.has(it) ? "open" : ""}><summary><span class="xb-tile" aria-hidden="true">${xbE(b?.icon || "")}</span><span class="xb-sum"><b>${xbE(b?.name || it.block)}</b><span class="muted">${xbE(xbLine(it.data, comes))}</span></span><span class="row" style="gap:4px">
      ${k ? `<button type="button" class="mini-btn xb-up" aria-label="Move up" data-tip="Earlier in the list (drawn below the ones after it)">↑</button>` : ""}<button type="button" class="mini-btn xb-del" aria-label="Remove this overlay" data-tip="Take this overlay out of the scene">✕</button></span></summary><div class="cc-sec-b">
    ${part("What it shows", b ? b.form(it.data || {}, r) : `<div class="muted">This overlay's folder isn't on this Mac: it is kept as it is. ${ADDON_ASK}</div>`, "xb-form")}
    <div class="xb-pair">${part("When", `<label>Comes in</label><select class="xb-when">${groups.map(([g, xs]) => `<optgroup label="${xbE(g)}">${xs.map(([w, l]) => `<option value="${xbE(w)}" ${w === when ? "selected" : ""}>${xbE(l)}</option>`).join("")}</optgroup>`).join("")}${known ? "" : `<option value="${xbE(when)}" selected>${xbE(when)}</option>`}</select>
      <label>Wait ${help("Seconds after that moment. A number below 0 brings it in earlier.")}</label><span class="xb-secs"><input class="xb-off" type="number" step="0.1" min="-60" max="600" value="${xbE(it.offset ?? 0)}" aria-label="Wait, in seconds"> s</span>
      <label>Stays ${help("Seconds it stays on the screen. Empty: to the end of the scene.")}</label><span class="xb-secs"><input class="xb-len" type="number" step="0.5" min="0.5" max="600" value="${xbE(it.length ?? "")}" placeholder="to the end" aria-label="Stays, in seconds"> s</span>`)}
    ${part("Place", `${slide("xb-x", "Across", pl.x, 0)}${slide("xb-y", "Down", pl.y, 0)}${slide("xb-w", "Width", pl.w, 10)}`)}</div>
    <section class="xb-part"><h4>Look</h4><div class="xb-look">${xbLookHtml(b, it.data || {}, look)}</div></section></div></details>`;
}
// the overlays a scene can still be given, in one menu (2026-12-27, owner: "make the buttons … a add new dropdown"); at the most, a line saying so
const xbAddMenu = (items) => items.length < XB_MAX ? `<div class="xb-adds"><select class="add-menu xb-add" aria-label="Add an overlay"><option value="">＋ Add an overlay…</option>${xbList().map((b) => `<option value="${xbE(b.id)}">${xbE(b.icon)} ${xbE(b.name)}</option>`).join("")}</select> ${fromCatalog("explainers", { name: "Smart overlays", what: "Each one plays a sample there." })}</div>`
  : `<div class="muted xb-full">A scene holds up to ${XB_MAX} overlays: take one out to add another.</div>`;
// add: a block to add as it opens (Catalog → Smart overlays' ＋ Add to a scene…), when the scene has room for it.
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
    modal(`<h2>📊 Smart overlays: ${xbE(clipLabel(c, i))}</h2>
      <div class="muted" style="font-size:var(--size-note);margin:4px 0 10px">Up to ${XB_MAX} overlays drawn into this scene above its pictures and below its text unless Staging → Layers says otherwise, each coming in at a moment of the scene (its start, a word…). They're kept with the video and drawn every time the scene is made.</div>
      <div class="xb-dialog"><div class="xb-items">${ui.items.map((_, k) => xbItemHtml(r, c, ui.items, k)).join("")}
        ${xbAddMenu(ui.items)}</div>
        <div class="xb-side"><div class="tp-stage xb-stage" id="xb-stage"></div><button type="button" class="ghost small xb-play" style="margin-top:6px">▶ Play the scene with these</button></div></div>
      <div class="row window-buttons"><button value="cancel" formnovalidate class="ghost">Cancel</button><button value="save">Save</button></div>`, async () => {
      readAll();
      const before = r.explainers || null, next = { ...(r.explainers || {}) };
      if (ui.items.length) next[c.id] = ui.items; else delete next[c.id];
      for (const id of Object.keys(next)) if (!(r.clips || []).some((x) => x.id === id)) delete next[id];   // (scenes since taken out)
      const res = await editStep(`Changed the smart overlays of ${clipLabel(c, i)} in “${short(r.title)}”`, `reels/${r.id}`, { explainers: Object.keys(next).length ? next : null }, { explainers: before }, pagePath(), false).catch(() => null);
      if (!res) return false;
      delete XB_UI[c.id];
    }, { cls: "xb-modal", onClose: () => delete XB_UI[c.id] });
    xbWireItems(document, ui.items);
    $$(".xb-add").forEach((x) => x.addEventListener("change", () => { if (!x.value) return; readAll(); ui.items.push(xbNewItem(xbBlock(x.value))); MODAL.dirty = true; draw(); }));
    $$(".xb-del").forEach((x) => x.addEventListener("click", () => { readAll(); ui.items.splice(Number(x.closest(".xb-item").dataset.k), 1); MODAL.dirty = true; draw(); }));
    $$(".xb-up").forEach((x) => x.addEventListener("click", () => { readAll(); const k = Number(x.closest(".xb-item").dataset.k); [ui.items[k - 1], ui.items[k]] = [ui.items[k], ui.items[k - 1]]; MODAL.dirty = true; draw(); }));
    $(".xb-play")?.addEventListener("click", () => { readAll(); play(); });
    $(".xb-items")?.addEventListener("change", (e) => { if (!e.target.closest(".xb-item")) return; clearTimeout(draw.t); draw.t = setTimeout(() => { if ($("#xb-stage")) { readAll(); play(); } }, 400); });   // (2026-12-28) a change plays by itself, as in Change and try
    play();
  };
  draw();
  if (added) MODAL.dirty = true;   // (the added block is a change to save)
  else if (add) toast(`This scene already has ${XB_MAX} overlays: take one out to add another`);
}
// what each block's fields say now, into its item (the pop-up's and the template editor's)
function xbReadItems(root, items) {
  $$(".xb-item", root).forEach((el) => {
    const k = Number(el.dataset.k), it = items[k], b = xbBlock(it?.block), q = (s) => $(s, el);
    if (!it) return;
    const len = q(".xb-len").value;
    it.when = q(".xb-when").value; it.offset = Number(q(".xb-off").value) || 0; if (len) it.length = Number(len); else delete it.length;
    it.place = { x: Number(q(".xb-x").value), y: Number(q(".xb-y").value), w: Number(q(".xb-w").value) };
    it.look = xbReadLook($(".xb-look", el), it.look || {});
    if (b) it.data = b.read($(".xb-form", el), it.data || {});
    if (!it.offset) delete it.offset; if (it.when === "start") delete it.when;
  });
}
// the same value whatever order its keys came back in (the studio may store them in another order)
const xbSame = (v) => JSON.stringify(v, (k, x) => (x && typeof x === "object" && !Array.isArray(x) ? Object.fromEntries(Object.keys(x).sort().map((y) => [y, x[y]])) : x));

// ---- (2026-12-19, owner) a scene's blocks inside its template editor → Blocks → 📊 Smart overlays (the clips editor's
// Scene tab lost its 📊 Smart overlays… button). Drawn into the box the editor gives; each change is saved on the video at
// once (undo puts it back), like the scene's background and pictures there, while the rest of that pop-up waits for its Save.
// The editor calls this again whenever the page is drawn: the box is only drawn again when the saved blocks changed.
function xbPutLayer(it, v) {
  const out = { ...it }, p = xbPlace(it.place), layer = { ...(it.layer || {}) }, pick = (f, d, was) => (!(f in v) ? was : v[f] == null ? d : v[f]);
  if (["x", "y", "size"].some((f) => f in v)) out.place = { x: pick("x", XB_PLACE.x, p.x), y: pick("y", XB_PLACE.y, p.y), w: pick("size", XB_PLACE.w, p.w) };
  for (const f of ["z", "hide"]) if (f in v) { if (v[f] == null || v[f] === false) delete layer[f]; else layer[f] = v[f]; }
  if (Object.keys(layer).length) out.layer = layer; else delete out.layer;
  return out;
}
function xbScenePanel(host, r, c, i, moved = null) {
  host._xb = { r, c, i }; host._moved = moved;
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
    const ok = await editStep(`Changed the smart overlays of ${clipLabel(cc, ii)} in “${short(rr.title)}”`, `reels/${rr.id}`, { explainers: Object.keys(next).length ? next : null }, { explainers: before }, pagePath(), false).then(() => true).catch(() => false);
    if (!ok) host.dataset.sig = "";
    const st2 = $(".xb-saved", host); if (st2) { st2.textContent = ok ? "✓ Saved" : "Not saved: try again"; st2.classList.toggle("err", !ok); }
  };
  const soon = () => { clearTimeout(timer); timer = setTimeout(save, 400); };
  const play = async () => {   // on the editor's own screen, once what was changed is saved; without one, on a small screen here
    await save();
    const { r: rr, c: cc } = host._xb, big = host.closest(".tpe-wrap")?.querySelector(".tp-big:not(.tpe-ly)"), btn = big?.querySelector(".tp-pv-play");
    if (btn) { if (big.classList.contains("on")) btn.click(); btn.click(); big.scrollIntoView({ block: "nearest", behavior: "smooth" }); return; }
    const parts = sceneParts(rr, cc), stage = $(".xb-stage", host);
    if (!parts || !stage) return;
    stage.hidden = false;
    const settings = { ...parts.settings, explainers: xbResolved(rr, items) };
    Promise.resolve(ADDONS["explainer-blocks"].sceneReady({ settings })).finally(() => tplPreview(stage, parts.slots, settings, true, parts.content, parts.duration));
  };
  const draw = () => {
    const { r: rr, c: cc } = host._xb;
    host.innerHTML = `<div class="xb-panel"><div class="row between xb-top"><span class="muted">Changes here are saved at once. <span class="xb-saved"></span></span>${items.length ? `<button type="button" class="ghost small xb-play">▶ Play the scene</button>` : ""}</div>
      ${items.length ? `<div class="xb-items xb-inline">${items.map((_, k) => xbItemHtml(rr, cc, items, k)).join("")}</div>` : `<div class="xb-none muted">No overlays in this scene yet.</div>`}
      ${xbAddMenu(items)}<div class="tp-stage xb-stage" hidden></div></div>`;
    xbWireItems(host, items);
    $$(".xb-add", host).forEach((x) => x.addEventListener("change", () => { if (!x.value) return; xbReadItems(host, items); items.push(xbNewItem(xbBlock(x.value))); draw(); save(); }));
    $$(".xb-del", host).forEach((x) => x.addEventListener("click", () => { xbReadItems(host, items); const k = Number(x.closest(".xb-item").dataset.k); host._moved?.(items.map((_, n) => n).filter((n) => n !== k)); items.splice(k, 1); draw(); save(); }));
    $$(".xb-up", host).forEach((x) => x.addEventListener("click", () => { xbReadItems(host, items); const k = Number(x.closest(".xb-item").dataset.k); host._moved?.(items.map((_, n) => n === k ? k - 1 : n === k - 1 ? k : n)); [items[k - 1], items[k]] = [items[k], items[k - 1]]; draw(); save(); }));
    $(".xb-play", host)?.addEventListener("click", () => { xbReadItems(host, items); play(); });
  };
  // typing and picks save a moment after the last change, and when you leave the box (a block's own buttons change its fields too)
  host.onchange = (e) => { if (e.target.closest(".xb-item")) soon(); };
  host.onfocusout = (e) => { if (!host.contains(e.relatedTarget)) soon(); };
  draw();
}
// (Catalog → Templates → Smart overlays: catalog-tab.js)
