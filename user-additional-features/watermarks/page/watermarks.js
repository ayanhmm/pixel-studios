// The watermarks add-on's page part: your own watermarks (Resources → Branding → Watermarks), the "Your watermarks"
// panels on a project, video and clip, and drawing them on the crop box. The studio's page keeps the setting's rules
// (brandItems, brandOf, brandSummary), the fonts and the crop box, and calls this through ADDONS["watermarks"].
const BRAND_DEFAULT = { x: 85, y: 90, size: 18, opacity: 80 };
const MAX_MARKS = 6;
// Where a watermark sits on a shape: the setting's own values, else the watermark's place for it, else its general one.
const PLACE_KEYS = ["x", "y", "size", "opacity"];
function placeFor(item, m, shape) {
  const own = (m?.places || {})[shape] || {}, gen = m?.place || {};
  return Object.fromEntries(PLACE_KEYS.map((k) => [k, typeof item?.[k] === "number" ? item[k] : typeof own[k] === "number" ? own[k] : typeof gen[k] === "number" ? gen[k] : BRAND_DEFAULT[k]]));
}
const TEXT_STYLES = { shadow: "Shadow", outline: "Outline", box: "Dark box", plain: "Plain" };
// A text watermark in the browser: the same Mac font, colour and style the build uses.
function markTextCss(m) {
  const f = fontOf(m.font), st = m.style || "shadow";
  return `font-family:'${f.css}';font-weight:${f.weight};color:${m.color || "#fff"};`
    + ({ outline: "-webkit-text-stroke:0.07em #000;paint-order:stroke fill;", box: "background:rgba(0,0,0,.5);padding:.15em .25em;", plain: "" }[st] ?? "text-shadow:0.06em 0.06em 0.08em rgba(0,0,0,.6);");
}
const markThumb = (m) => m.kind === "text" ? `<span class="b-thumb" style="${esc(markTextCss(m))};font-size:12px">Aa</span>`
  : m.file || m._url ? `<img class="b-thumb" src="${esc(m._url || "/" + m.file)}" alt="">` : `<span class="b-thumb">?</span>`;
// One watermark drawn on a picture: a picture as wide as `size` % of it, text as tall.
function markEl(m, pl, draggable) {
  const el = document.createElement("div");
  el.className = "brand-mark" + (draggable ? " draggable" : "");
  el.style.cssText = `left:${pl.x}%;top:${pl.y}%;opacity:${pl.opacity / 100};` + (m.kind === "text" ? `font-size:${pl.size}cqh;` : `width:${pl.size}%`);
  el.innerHTML = m.kind === "text" ? `<span style="${esc(markTextCss(m))}">${esc(m.text || "Your text")}</span>`
    : m.file || m._url ? `<img src="${esc(m._url || "/" + m.file)}" alt="">` : `<span>${esc(m.name || "Picture")}</span>`;
  if (draggable) el.dataset.tip = "Drag to move it";
  return el;
}
// Kept inside the picture, as the build does (a mark near an edge sits against it instead of running off).
function fitInside(el, box) {
  const b = box.getBoundingClientRect(), r = el.getBoundingClientRect();
  if (!b.width || !r.width) return;
  const cx = parseFloat(el.style.left) / 100 * b.width, cy = parseFloat(el.style.top) / 100 * b.height;
  const x = Math.max(r.width / 2, Math.min(b.width - r.width / 2, cx)), y = Math.max(r.height / 2, Math.min(b.height - r.height / 2, cy));
  el.style.left = (x / b.width * 100) + "%"; el.style.top = (y / b.height * 100) + "%";
}
function dragMark(el, box, onMove) {
  el.addEventListener("pointerdown", (e) => {   // moving the watermark, not the crop box under it
    e.preventDefault(); e.stopPropagation(); hideTip();
    const kr = box.getBoundingClientRect();
    pointerDrag(el, e, (ev) => {
      const nx = Math.round(Math.max(0, Math.min(100, (ev.clientX - kr.left) / kr.width * 100)) * 10) / 10;
      const ny = Math.round(Math.max(0, Math.min(100, (ev.clientY - kr.top) / kr.height * 100)) * 10) / 10;
      el.style.left = nx + "%"; el.style.top = ny + "%"; fitInside(el, box);
      onMove?.(nx, ny);
    });
  });
}
// Every watermark of a setting drawn on a crop box, inside the part that's kept.
// Editable (draggable): the picked one (sel) can be dragged; clicking another picks it (onPick).
function drawMarks(ed, b, draggable, onMove, sel = 0, onPick = null) {
  const keep = $(".crop-keep", ed);
  if (!keep) return;
  $$(".brand-mark", keep).forEach((x) => x.remove());
  const shape = shapeOfRatio(Number(ed.dataset.ratio) || 9 / 16);
  brandItems(b).forEach((item, i) => {
    const m = markOf(item.mark);
    if (!m) return;
    const live = draggable && (i === sel || !onPick);
    const el = markEl(m, placeFor(item, m, shape), live);
    if (draggable && onPick && i !== sel) {
      el.classList.add("pickable"); el.dataset.tip = `${m.name}: click to pick it`;
      el.addEventListener("pointerdown", (e) => { e.preventDefault(); e.stopPropagation(); onPick(i); });
    }
    if (live && onPick) el.classList.add("picked");
    keep.append(el); fitInside(el, keep);
    if (live) dragMark(el, keep, (x, y) => onMove?.(i, x, y));
  });
}
const POSITIONS = [["↖", 12, 8], ["↑", 50, 8], ["↗", 88, 8], ["←", 12, 50], ["·", 50, 50], ["→", 88, 50], ["↙", 12, 92], ["↓", 50, 92], ["↘", 88, 92]];
const posGrid = () => `<div class="b-pos" aria-label="Place">${POSITIONS.map(([g, x, y]) => `<button type="button" class="ghost small" data-pos="${x},${y}" aria-label="Place it ${g}">${g}</button>`).join("")}</div>`;
// "+ Add a watermark…": the ones outside folders first, then one group per folder.
function markPicker() {
  const folders = S.watermark_folders || [], opt = (m) => `<option value="${esc(m.id)}">${m.kind === "text" ? "Aa" : "🖼"} ${esc(m.name)}</option>`;
  if (!marksList().length) return `<span class="muted" style="font-size:12px">No watermarks yet.</span>`;
  return `<select class="b-add" aria-label="Add a watermark"><option value="">+ Add a watermark…</option>
    ${marksList().filter((m) => !folders.includes(m.folder || "")).map(opt).join("")}
    ${folders.map((f) => { const xs = marksList().filter((m) => m.folder === f); return xs.length ? `<optgroup label="📁 ${esc(f)}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("")}</select>`;
}
// The panel on a project, video or clip: which watermarks go on (several allowed), each with its size, see-through-ness
// and place. Watermarks themselves are made in Resources → Watermarks.
function marksPanel(b, inheritLabel = "") {
  const mode = (b === undefined || b === null) && inheritLabel ? "inherit" : b?.off ? "off" : "own";
  return `<div class="brand-panel">
    <div class="row" style="gap:8px;align-items:center"><b style="font-size:13px">Your watermarks</b>
      ${help("Watermarks you made in Resources → Watermarks, stamped on at Build, in this order. Add several if you like. Each starts at its own place for this shape (set in Resources → Watermarks); drag it on the picture, use the arrows, or change its size and opacity to place it differently here. ↺ puts it back at its own place.")}
      ${inheritLabel ? `<select class="b-mode" aria-label="Whose watermarks"><option value="inherit" ${mode === "inherit" ? "selected" : ""}>${esc(inheritLabel)}</option>
        <option value="own" ${mode === "own" ? "selected" : ""}>Its own</option><option value="off" ${mode === "off" ? "selected" : ""}>None</option></select>` : ""}</div>
    <div class="b-list"></div>
    <div class="row b-addrow" style="gap:8px">${markPicker()}<a href="/watermarks" class="small" data-tip="Make, edit or sort your watermarks into folders">Manage watermarks</a></div>
  </div>`;
}
// Wire a panel. stageEd = the crop box it's drawn on; panel.value() = the setting (undefined = the level above).
function wireMarksPanel(panel, stageEd, initial, inherited, onChange = () => {}) {
  const modeSel = $(".b-mode", panel);
  let mode = modeSel ? modeSel.value : "own", touched = false;
  let items = mode === "own" ? brandItems(initial).map((x) => ({ ...x })) : [];
  let sel = -1;   // the watermark being edited: its controls show and it can be dragged
  const shape = () => shapeOfRatio(Number(stageEd?.dataset.ratio) || 9 / 16);
  panel.value = () => {
    if (!touched) return initial === null ? undefined : initial;
    if (mode === "inherit") return undefined;
    if (mode === "off") return { off: true };
    return { marks: items.map((it) => Object.fromEntries(Object.entries(it).filter(([k, v]) => k === "mark" || (PLACE_KEYS.includes(k) && typeof v === "number")))) };
  };
  const row = (it, i, editable) => {
    const m = markOf(it.mark);
    if (!m) return "";
    const pl = placeFor(it, m, shape()), own = PLACE_KEYS.some((k) => typeof it[k] === "number");
    const open = editable && i === sel;
    return `<div class="b-row ${open ? "on" : ""} ${editable ? "pickable" : ""}" data-i="${i}" ${editable && !open ? `data-tip="Click to edit it"` : ""}>${markThumb(m)}<span class="b-name">${esc(m.name)}</span>
      ${editable && !open ? `<span class="muted" style="font-size:11px">${own ? "placed here" : "its own place"} · ${Math.round(pl.size)}%</span>
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>` : ""}
      ${open ? `<label class="b-range">Size <input type="range" class="b-size" min="2" max="60" step="1" value="${pl.size}"><span class="b-v">${Math.round(pl.size)}%</span></label>
        <label class="b-range">Opacity <input type="range" class="b-op" min="5" max="100" step="5" value="${pl.opacity}"><span class="b-v">${Math.round(pl.opacity)}%</span></label>
        ${posGrid()}
        ${own ? `<button type="button" class="mini-btn b-back" data-tip="Back to its own place (Resources → Watermarks)" aria-label="Its own place">↺</button>` : `<span class="muted" style="font-size:11px">its own place</span>`}
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>`
        : editable ? "" : `<span class="muted" style="font-size:11px">${Math.round(pl.size)}% · ${Math.round(pl.opacity)}% opaque</span>`}</div>`;
  };
  const pick = (i) => { sel = i; rows(); };
  const onMove = (i, x, y) => { Object.assign(items[i], { x, y }); touched = true; rows(false); onChange(); };
  const redraw = () => drawMarks(stageEd, mode === "own" ? { marks: items } : mode === "inherit" ? inherited : null, mode === "own", onMove, sel, pick);
  const rows = (draw = true) => {
    const show = mode === "own" ? items : mode === "inherit" ? brandItems(inherited) : [];
    $(".b-list", panel).innerHTML = mode === "off" ? `<span class="muted" style="font-size:12px">No watermark.</span>`
      : show.some((x) => markOf(x.mark)) ? show.map((it, i) => row(it, i, mode === "own")).join("")
      : `<span class="muted" style="font-size:12px">${mode === "inherit" ? "None there." : "None yet: add one below."}</span>`;
    $(".b-addrow", panel).hidden = mode === "off" || (mode === "own" && items.length >= MAX_MARKS);
    if (draw) redraw();
  };
  const change = () => { touched = true; rows(); onChange(); };
  modeSel?.addEventListener("change", () => {
    mode = modeSel.value;
    if (mode === "own" && !items.length) items = brandItems(inherited).map((x) => ({ ...x }));
    change();
  });
  panel.addEventListener("change", (e) => {
    if (!e.target.matches(".b-add") || !e.target.value) return;
    if (mode !== "own") { items = mode === "inherit" ? brandItems(inherited).map((x) => ({ ...x })) : []; mode = "own"; if (modeSel) modeSel.value = "own"; }
    items.push({ mark: e.target.value });
    sel = items.length - 1;
    e.target.value = "";
    change();
  });
  panel.addEventListener("input", (e) => {
    const r = e.target.closest(".b-row"), k = e.target.matches(".b-size") ? "size" : e.target.matches(".b-op") ? "opacity" : "";
    if (!r || !k) return;
    items[Number(r.dataset.i)][k] = Number(e.target.value);
    e.target.nextElementSibling.textContent = e.target.value + "%";
    touched = true; redraw(); onChange();
  });
  panel.addEventListener("click", (e) => {
    const r = e.target.closest(".b-row");
    if (!r) return;
    const it = items[Number(r.dataset.i)], pos = e.target.closest("[data-pos]");
    if (r.classList.contains("pickable") && !r.classList.contains("on") && !e.target.closest(".b-rm")) return pick(Number(r.dataset.i));
    if (pos) { const [x, y] = pos.dataset.pos.split(",").map(Number); Object.assign(it, { x, y }); change(); }
    if (e.target.closest(".b-back")) { PLACE_KEYS.forEach((k) => delete it[k]); change(); }
    if (e.target.closest(".b-rm")) { items.splice(Number(r.dataset.i), 1); sel = -1; change(); }
  });
  rows();
}

// ------------------------------------------------------------ Resources → Watermarks: make, edit and sort them
// Each has its own place for every shape (and may have a different one per shape), used wherever it's added.
// Pictures are kept in user-data/branding/watermarks/pictures/, apart from the image catalog.
const WM_TABS = ["vertical", "portrait", "square", "landscape", "pin", "classic"];
const WM_SORTS = { name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)], newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  kind: ["Kind", (a, b) => (a.kind || "").localeCompare(b.kind || "") || a.name.localeCompare(b.name)] };
const WM_FILTERS = { all: ["All", () => true], text: ["Text", (m) => m.kind === "text"], picture: ["Pictures", (m) => m.kind !== "text"], waiting: ["Waiting", (m) => !!m.waiting] };
function marksPage() {
  if (view.reelId) return renderMarkPage(view.reelId);
  const folders = S.watermark_folders || [], ctl = cardControls("wm", WM_SORTS, WM_FILTERS, marksList(), (m) => [m.name, m.text, m.folder].join(" "));
  const list = ctl.list;
  const card = (m) => `<div class="wm-card" data-wm="${esc(m.id)}" draggable="true" data-tip="Click to edit; drag it into a folder or out of one">
      <div class="wm-card-pic">${m.waiting ? `<span class="wm-wait">⏳</span>` : m.kind === "text" ? `<span style="${esc(markTextCss(m))};font-size:20px">${esc(m.text || m.name)}</span>`
        : m.file ? `<img src="/${esc(m.file)}" alt="">` : `<span class="muted">no picture</span>`}</div>
      <div class="wm-card-name">${esc(m.name)}</div>
      <div class="muted wm-card-sub">${m.waiting ? `waiting for ${esc(siteOf(m.waiting.site)?.name || m.waiting.site)} <button type="button" class="ghost small wm-cancel">Stop</button>`
        : m.kind === "text" ? `${esc(fontOf(m.font).name)} · ${esc(TEXT_STYLES[m.style || "shadow"])}` : "picture"}${Object.keys(m.places || {}).length ? ` · ${Object.keys(m.places).length} own place${Object.keys(m.places).length === 1 ? "" : "s"}` : ""}</div>
      <div class="wm-card-acts"><select class="wm-move" aria-label="Folder" data-tip="Move it to a folder"><option value="">No folder</option>${folders.map((f) => `<option ${f === (m.folder || "") ? "selected" : ""}>${esc(f)}</option>`).join("")}</select>
        <button type="button" class="danger small icon-only wm-del" data-tip="Delete it" aria-label="Delete">🗑</button></div></div>`;
  const loose = list.filter((m) => !folders.includes(m.folder || ""));
  const searching = ctl.searching;
  $("#main").innerHTML = `
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Watermarks</h2>${help("Make your watermarks here: a picture (a PNG with a see-through background works best) or a line of text in a font, colour and style of your choice, with a live preview. Set where each sits for every video shape. Projects, videos and clips then add them in their Crop & watermark section (several at once if you like). Pictures are kept in user-data/branding/watermarks/pictures/, apart from Catalog → Images.")}</div>
      <span class="row" style="gap:6px"><button type="button" class="icon-only" id="wm-new" data-tip="New watermark" aria-label="New watermark">＋</button>
        <button type="button" class="ghost" id="wm-gen" data-tip="Describe a logo and have an image site from Connections draw it">🎨 Make on a site</button>
        <button type="button" class="ghost icon-btn" id="wm-newfolder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button></span></div></div>
    ${marksList().length ? ctl.html : ""}
    <div class="wm-list">
      ${!marksList().length && !folders.length ? `<div class="empty">No watermarks yet: press <b>＋</b>.</div>` : !list.length ? emptyBox() : ""}
      <div class="card-grid wm-grid">${loose.map(card).join("")}</div>
      ${folders.map((f, n) => { const xs = list.filter((m) => m.folder === f); if (searching && !xs.length) return ""; return `<details class="wm-folder" id="wmf-${n}-${esc(f.replace(/[^a-z0-9]+/gi, "-"))}" data-folder="${esc(f)}" ${searching ? "open" : ""}>
        <summary>📁 <span class="grow">${esc(f)}</span><span class="side-count">${xs.length}</span>
          <span class="folder-acts"><button type="button" class="mini-btn wmf-rename" data-tip="Rename folder" aria-label="Rename folder">${ICON.pen}</button><button type="button" class="mini-btn wmf-remove" data-tip="Remove folder (its watermarks stay, outside folders)" aria-label="Remove folder">${ICON.cross}</button></span></summary>
        ${xs.length ? `<div class="card-grid wm-grid">${xs.map(card).join("")}</div>` : `<div class="folder-empty">Empty: drag watermarks here</div>`}</details>`; }).join("")}
    </div>`;
  pageTabs();
  ctl.wire();
  $("#wm-new").onclick = () => go("watermarks", "new");
  $("#wm-gen").onclick = () => markFromSite();
  // drag a watermark onto a folder (or onto the list outside folders) to move it
  const listBox = $(".wm-list");
  listBox.addEventListener("dragstart", (e) => { const r = e.target.closest?.(".wm-card"); if (!r) return; e.dataTransfer.setData("text/x-wm", r.dataset.wm); e.dataTransfer.effectAllowed = "move"; r.classList.add("dragging"); hideTip(); });
  listBox.addEventListener("dragend", () => $$(".wm-card.dragging, .drop-on").forEach((x) => x.classList.remove("dragging", "drop-on")));
  listBox.addEventListener("dragover", (e) => {
    if (!e.dataTransfer.types.includes("text/x-wm")) return;
    e.preventDefault();
    const t = e.target.closest(".wm-folder") || listBox;
    $$(".drop-on").forEach((x) => x !== t && x.classList.remove("drop-on"));
    t.classList.add("drop-on");
    if (t.matches(".wm-folder") && !t.open) { clearTimeout(t._o); t._o = setTimeout(() => { t.open = true; }, 600); }
  });
  listBox.addEventListener("drop", (e) => {
    const id = e.dataTransfer.getData("text/x-wm"), m = markOf(id);
    if (!m) return;
    e.preventDefault();
    const f = e.target.closest(".wm-folder")?.dataset.folder || "";
    $$(".drop-on").forEach((x) => x.classList.remove("drop-on"));
    if ((m.folder || "") === f) return;
    editStep(`Moved the watermark “${m.name}” ${f ? `to “${f}”` : "out of its folder"}`, "watermarks", { id, folder: f }, { id, folder: m.folder || "" }, pagePath(), false).catch(() => {});
  });
  $("#wm-newfolder").onclick = () => markFolderDialog();
  $$(".wmf-rename, .wmf-remove").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();
    const f = b.closest(".wm-folder").dataset.folder;
    if (b.matches(".wmf-rename")) return markFolderDialog(f);
    const inside = marksList().filter((m) => m.folder === f).map((m) => m.id);
    act(`Removed the watermark folder “${f}”`, () => call("DELETE", `watermarks/folders/${encodeURIComponent(f)}`),
      async () => { await call("POST", "watermarks/folders", { name: f }); for (const id of inside) await call("POST", "watermarks", { id, folder: f }); }).catch(() => {});
  });
  $$("[data-wm]").forEach((el) => {
    const m = markOf(el.dataset.wm);
    el.onclick = (e) => { if (!e.target.closest("select, button")) go("watermarks", m.id); };
    $(".wm-move", el).onchange = (e) => editStep(`Moved the watermark “${m.name}” ${e.target.value ? `to “${e.target.value}”` : "out of its folder"}`, "watermarks", { id: m.id, folder: e.target.value }, { id: m.id, folder: m.folder || "" }, pagePath(), false).catch(() => {});
    $(".wm-cancel", el)?.addEventListener("click", () => call("POST", `watermarks/${m.id}/cancel`).catch(() => {}));
    $(".wm-del", el).onclick = async () => {
      if (!confirm(`Delete the watermark “${m.name}”? Videos already built keep it; new builds leave it off. It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
      await call("DELETE", `watermarks/${m.id}`).catch(() => null);
      toast(`Deleted “${m.name}”`);
    };
  });
}
// 🎨 Make on a site: describe the logo; the prompt is copied and an image site opens. The first picture you download
// from that site becomes the watermark (white made see-through, if ticked).
function markFromSite() {
  const sites = pageSites("images");
  if (!sites.length) return toast("Add an image site in Catalog → Images first.");
  modal(`<h2>Make a watermark on a site</h2>
    <label>Name</label><input name="name" maxlength="40" required placeholder="e.g. Fox logo">
    <label>Describe it</label><textarea name="desc" rows="3" required placeholder="e.g. a minimal orange fox head, flat vector style"></textarea>
    <label>Site</label><select name="site">${byPlace(sites, (x) => `<option value="${esc(x.id)}" ${atLimit(x) ? "" : ""}>${esc(x.name)}${limitOf(x) ? ` (${esc(limitText(x))})` : ""}</option>`)}</select>
    <label>Folder</label><select name="folder"><option value="">No folder</option>${(S.watermark_folders || []).map((f) => `<option>${esc(f)}</option>`).join("")}</select>
    <label class="check"><input type="checkbox" name="see_through" checked> Make white see-through (image sites rarely give a transparent background)</label>
    <div class="muted" style="font-size:12px;margin-top:6px">The prompt is copied and the site opens. Make the picture there and download it: the first picture downloaded from that site becomes this watermark.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Copy prompt &amp; open the site</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim(), desc = String(fd.get("desc") || "").trim(), site = siteOf(fd.get("site"));
    if (!name || !desc || !site) return false;
    if (!okAtLimit(site)) return false;
    const prompt = `Logo for a video watermark: ${desc}. Centred, simple shapes, bold and readable when small, on a plain pure white background, no text unless asked, no frame.`;
    let id = "";
    try {
      await act(`Started making the watermark “${name}” on ${site.name}`, async () => {
        const w = await call("POST", "watermarks", { name, kind: "picture", folder: String(fd.get("folder") || "") }); id = w.id;
        await call("POST", `watermarks/${id}/await`, { site: site.id, see_through: fd.get("see_through") === "on" });
      }, () => call("DELETE", `watermarks/${id}`));
    } catch { return false; }
    await copyToast(prompt, `Prompt copied: paste it into ${site.name}, then download the picture`, "Couldn't copy the prompt");
    openSite(site);
  });
}
function markFolderDialog(old = "") {
  nameDialog({ title: old ? "Rename folder" : "New watermark folder", old, ok: old ? "Rename" : "Create folder",
    save: (name) => old ? act(`Renamed the watermark folder “${old}” to “${name}”`, () => call("POST", "watermarks/folders", { name, from: old }), () => call("POST", "watermarks/folders", { name: old, from: name })).then(() => true)
      : act(`Made the watermark folder “${name}”`, () => call("POST", "watermarks/folders", { name }), () => call("DELETE", `watermarks/folders/${encodeURIComponent(name)}`)).then(() => true) });
}
// Make or edit one watermark on a page of its own (/watermarks/<id> or /watermarks/new), laid out like the video editor:
// the form on the left, a large preview canvas in the middle with the shapes above it, its place on the right. Text uses
// the same Mac font the build uses, so what you see is what's stamped. Its place: one for every shape, and optionally its
// own for a shape ("Only for this shape"). Changes wait in memory (WMED) until Save, so a redraw or a visit elsewhere keeps them.
const WMED = { id: "", st: null, file: null, tab: "vertical", dirty: false };
function renderMarkPage(id) {
  const m = id === "new" ? null : markOf(id);
  if (id !== "new" && !m) { $("#main").innerHTML = `<div class="empty">That watermark isn't here any more. <a href="/watermarks">Back to the watermarks</a></div>`; return; }
  const fonts = S.watermark_fonts || [];
  if (WMED.id !== id || !WMED.st) Object.assign(WMED, { id, file: null, tab: "vertical", dirty: false,
    st: m ? { ...m, place: { ...BRAND_DEFAULT, ...(m.place || {}) }, places: JSON.parse(JSON.stringify(m.places || {})) }
      : { kind: "text", name: "", text: "", color: "#ffffff", font: fonts[0]?.id || "", style: "shadow", folder: "", place: { ...BRAND_DEFAULT, size: 5 }, places: {} } });
  const st = WMED.st;
  $("#main").innerHTML = `<div class="wm-page ${WMED.dirty ? "dirty" : ""}">
    <div class="re-top">
      <a href="/watermarks" class="re-back" data-tip="Back to the watermarks">←</a>
      <input class="re-title we-name" maxlength="40" value="${esc(st.name)}" placeholder="Name, e.g. My logo" aria-label="Name">
      <span class="badge">${m ? "editing" : "new"}</span><span class="grow"></span>
      <span class="muted we-state" style="font-size:12px">${WMED.dirty ? "not saved yet" : ""}</span>
      ${m ? `<button type="button" class="danger small icon-only we-del" data-tip="Delete it" aria-label="Delete">🗑</button>` : ""}
      <button type="button" class="ghost we-cancel">${WMED.dirty ? "Discard changes" : "Close"}</button><button type="button" class="we-save">Save watermark</button>
    </div>
    <div class="wm-ed-grid">
      <section class="re-desk wm-form">
        <div class="re-pane-h">What it is</div>
        <div class="row" style="gap:14px">${[["text", "Aa Text"], ["picture", "🖼 Picture"]].map(([k, l]) => `<label class="check" style="margin:0"><input type="radio" name="we-kind" value="${k}" ${st.kind === k ? "checked" : ""}> ${l}</label>`).join("")}</div>
        <div class="we-text" ${st.kind === "text" ? "" : "hidden"}>
          <label>Text</label><input class="we-words" maxlength="60" value="${esc(st.text || "")}" placeholder="e.g. @pixel.studios">
          <label>Font</label><select class="we-font">${fonts.map((f) => `<option value="${esc(f.id)}" ${f.id === st.font ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>
          <div class="row" style="gap:10px;margin-top:8px"><label class="b-range">Colour <input type="color" class="we-color" value="${esc(st.color || "#ffffff")}" style="width:44px;height:30px;padding:2px"></label>
            <label class="b-range">Style <select class="we-style">${Object.entries(TEXT_STYLES).map(([k, l]) => `<option value="${k}" ${k === (st.style || "shadow") ? "selected" : ""}>${l}</option>`).join("")}</select></label></div>
        </div>
        <div class="we-pic" ${st.kind === "picture" ? "" : "hidden"}>
          <label>Picture</label>
          <label class="ghost-btn small" style="cursor:pointer">${m?.file || WMED.file ? "Replace the picture…" : "Choose a picture…"}<input type="file" class="we-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
          <span class="muted we-file-name" style="font-size:12px">${WMED.file ? esc(WMED.file.name) : m?.file ? "" : "a PNG with a see-through background works best"}</span>
        </div>
        <label>Folder</label><select class="we-folder"><option value="">No folder</option>${(S.watermark_folders || []).map((f) => `<option ${f === st.folder ? "selected" : ""}>${esc(f)}</option>`).join("")}</select>
      </section>
      <section class="re-stage wm-canvas">
        <div class="we-tabs">${WM_TABS.map((k) => `<button type="button" class="ghost small we-tab" data-shape="${k}">${esc(SHAPES[k][0])}</button>`).join("")}</div>
        <div class="we-stage-box"><div class="we-stage"><div class="we-sample"><span>Your video</span></div></div></div>
      </section>
      <section class="re-insp wm-place">
        <div class="re-pane-h">Where it sits ${help("Its place on every video it's added to: drag it on the canvas, use the arrows, and set its size (a picture: % of the width; text: % of the height) and opacity. Pick a shape above the canvas to see it there. Tick “Only for this shape” to give that shape a place of its own (a dot on its tab); the others keep the shared one. Projects, videos and clips can still move it for themselves.")}</div>
        <div class="muted we-for" style="font-size:12px"></div>
        <label class="check" style="margin:6px 0 0"><input type="checkbox" class="we-own"> Only for this shape</label>
        <label class="b-range" style="margin-top:10px">Size <input type="range" class="we-size" min="2" max="60" step="1"><span class="b-v"></span></label>
        <label class="b-range">Opacity <input type="range" class="we-op" min="5" max="100" step="5"><span class="b-v"></span></label>
        <div style="margin-top:8px">${posGrid()}</div>
      </section>
    </div></div>`;
  const root = $("#main .wm-page"), stage = $(".we-stage", root);
  const cur = () => st.places[WMED.tab] || st.place;
  const dirty = () => { if (!WMED.dirty) { WMED.dirty = true; root.classList.add("dirty"); $(".we-state", root).textContent = "not saved yet"; $(".we-cancel", root).textContent = "Discard changes"; } };
  const draw = () => {
    const tab = WMED.tab, R = SHAPES[tab][1];
    $(".we-text", root).hidden = st.kind !== "text";
    $(".we-pic", root).hidden = st.kind !== "picture";
    stage.style.aspectRatio = String(R);
    stage.style.width = R >= 1 ? "min(520px, 100%)" : `min(${Math.round(440 * R)}px, 100%)`;
    $$(".we-tab", root).forEach((b) => { b.classList.toggle("on", b.dataset.shape === tab); b.classList.toggle("own", !!st.places[b.dataset.shape]); });
    $(".we-own", root).checked = !!st.places[tab];
    $(".we-for", root).textContent = `${SHAPES[tab][0]}: ${st.places[tab] ? "its own place" : "the place it has in every shape"}`;
    const pl = cur();
    $(".we-size", root).value = pl.size; $(".we-size", root).nextElementSibling.textContent = Math.round(pl.size) + "%";
    $(".we-op", root).value = pl.opacity; $(".we-op", root).nextElementSibling.textContent = Math.round(pl.opacity) + "%";
    $$(".brand-mark", stage).forEach((x) => x.remove());
    const el = markEl(st, pl, true);
    stage.append(el); fitInside(el, stage);
    dragMark(el, stage, (x, y) => { Object.assign(cur(), { x, y }); dirty(); });
  };
  $(".we-name", root).addEventListener("input", (e) => { st.name = e.target.value; dirty(); });
  root.addEventListener("change", (e) => {
    const t = e.target;
    if (t.name === "we-kind") { st.kind = t.value; if (!m) st.place.size = st.kind === "text" ? 5 : 18; }
    else if (t.matches(".we-font")) st.font = t.value;
    else if (t.matches(".we-style")) st.style = t.value;
    else if (t.matches(".we-folder")) st.folder = t.value;
    else if (t.matches(".we-own")) { if (t.checked) st.places[WMED.tab] = { ...st.place }; else delete st.places[WMED.tab]; }
    else if (t.matches(".we-file") && t.files[0]) {
      WMED.file = t.files[0]; st._url = URL.createObjectURL(WMED.file); st.kind = "picture";
      $(".we-file-name", root).textContent = WMED.file.name;
      $$("input[name=we-kind]", root).forEach((x) => { x.checked = x.value === "picture"; });
    } else return;
    dirty(); draw();
  });
  root.addEventListener("input", (e) => {
    const t = e.target;
    if (t.matches(".we-words")) st.text = t.value;
    else if (t.matches(".we-color")) st.color = t.value;
    else if (t.matches(".we-size")) cur().size = Number(t.value);
    else if (t.matches(".we-op")) cur().opacity = Number(t.value);
    else return;
    dirty(); draw();
  });
  root.addEventListener("click", (e) => {
    const tb = e.target.closest(".we-tab"), pos = e.target.closest("[data-pos]");
    if (tb) { WMED.tab = tb.dataset.shape; draw(); }
    if (pos) { const [x, y] = pos.dataset.pos.split(",").map(Number); Object.assign(cur(), { x, y }); dirty(); draw(); }
  });
  const close = () => { Object.assign(WMED, { id: "", st: null, file: null, dirty: false }); go("watermarks"); };
  $(".we-cancel", root).onclick = () => { if (!WMED.dirty || confirm("Discard your changes to this watermark?")) close(); };
  $(".we-del", root)?.addEventListener("click", async () => {
    if (!confirm(`Delete the watermark “${m.name}”? Videos already built keep it; new builds leave it off. It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    if (await call("DELETE", `watermarks/${m.id}`).catch(() => null)) { toast(`Deleted “${m.name}”`); close(); }
  });
  $(".we-save", root).onclick = async () => {
    const name = String(st.name || "").trim();
    if (!name) { $(".we-name", root).focus(); return toast("Give the watermark a name."); }
    if (st.kind === "text" && !String(st.text || "").trim()) return toast("Write its text.");
    if (st.kind === "picture" && !WMED.file && !m?.file) return toast("Choose a picture for it.");
    const body = { name, kind: st.kind, text: st.text || "", color: st.color, font: st.font, style: st.style, folder: st.folder || "", place: st.place, places: st.places };
    const file = WMED.file, sendPicture = (wid) => file ? upload(`watermarks/${wid}/image`, file) : null;
    try {
      if (m) {
        const before = { id: m.id, name: m.name, kind: m.kind, text: m.text || "", color: m.color || "#ffffff", font: m.font || fonts[0]?.id, style: m.style || "shadow", folder: m.folder || "", place: m.place || { ...BRAND_DEFAULT }, places: m.places || {} };
        await editStep(`Changed the watermark “${name}”`, "watermarks", { id: m.id, ...body }, before, "/watermarks", false);
        await sendPicture(m.id);
      } else {
        let nid = "";
        await act(`Made the watermark “${name}”`, async () => { const w = await call("POST", "watermarks", body); nid = w.id; await sendPicture(nid); return w; },
          () => call("DELETE", `watermarks/${nid}`), "/watermarks");
      }
      toast(`Watermark “${name}” saved. Add it in any project's, video's or clip's Crop & watermark section.`);
      close();
    } catch { /* the error is shown */ }
  };
  draw();
}

// ---- a template's watermark layer (2026-12-04): where the video's watermarks sit in a scene made with that template --------
/** A setting's watermarks as a scene of this shape draws them, moved, sized and faded as the template's layer says (several
 *  keep their places to each other: they move and grow with the first). */
function sceneMarks(setting, layer, shape) {
  const xs = brandItems(setting).map((it) => ({ m: markOf(it.mark) || it.sample, it })).filter((x) => x.m).map((x) => ({ m: x.m, pl: placeFor(x.it, x.m, shape) }));
  if (!xs.length) return [];
  const first = { ...xs[0].pl }, to = (k, v) => Math.max(0, Math.min(100, v));
  return xs.map(({ m, pl }) => ({ kind: m.kind, text: m.text || m.name || "", css: m.kind === "text" ? markTextCss(m) : "", file: m.file || "",
    x: Number.isFinite(layer?.x) ? to("x", pl.x + layer.x - first.x) : pl.x, y: Number.isFinite(layer?.y) ? to("y", pl.y + layer.y - first.y) : pl.y,
    size: Number.isFinite(layer?.size) ? Math.max(1, Math.min(100, pl.size * layer.size / first.size)) : pl.size,
    opacity: Number.isFinite(layer?.opacity) ? layer.opacity : pl.opacity }));
}
// what the template editor shows: your first watermark, or a stand-in line of text while there's none
const sampleMarks = (layer, shape = "vertical") => sceneMarks({ marks: [marksList()[0] ? { mark: marksList()[0].id } : { sample: { kind: "text", text: "@your.watermark", color: "#ffffff", font: "arial-bold", place: { size: 4 } } }] }, layer, shape);
// (centred at its place, but kept inside the frame as Build keeps it: a translate's % is the mark's own size)
const sceneMarksHtml = (marks) => marks.map((m) => { const at = `position:absolute;left:0;top:0;width:${m.kind === "text" ? "max-content" : `${m.size}cqw`};translate:clamp(0px,calc(${m.x}cqw - 50%),calc(100cqw - 100%)) clamp(0px,calc(${m.y}cqh - 50%),calc(100cqh - 100%));opacity:${m.opacity / 100};`;
  return m.kind === "text" ? `<div class="wm-mark" style="${at}font-size:${m.size}cqh;line-height:1.2;white-space:nowrap;${esc(m.css)}">${esc(m.text)}</div>`
    : m.file ? `<img class="wm-mark" src="/${esc(m.file)}" alt="" style="${at}">` : ""; }).join("");

ADDONS["watermarks"] = { panel: marksPanel, wirePanel: wireMarksPanel, draw: drawMarks, list: marksPage, scene: sceneMarks, sample: sampleMarks, html: sceneMarksHtml };
