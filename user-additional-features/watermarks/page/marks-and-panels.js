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
const markThumb = (m) => m.kind === "text" ? `<span class="b-thumb" style="${esc(markTextCss(m))};font-size:var(--size-small)">Aa</span>`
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
  if (!marksList().length) return `<span class="muted" style="font-size:var(--size-small)">No watermarks yet.</span>`;
  return `<select class="b-add" aria-label="Add a watermark"><option value="">+ Add a watermark…</option>
    ${marksList().filter((m) => !folders.includes(m.folder || "")).map(opt).join("")}
    ${folders.map((f) => { const xs = marksList().filter((m) => m.folder === f); return xs.length ? `<optgroup label="📁 ${esc(f)}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("")}</select>`;
}
// The panel on a project, video or clip: which watermarks go on (several allowed), each with its size, see-through-ness
// and place. Watermarks themselves are made in Resources → Watermarks.
function marksPanel(b, inheritLabel = "") {
  const mode = (b === undefined || b === null) && inheritLabel ? "inherit" : b?.off ? "off" : "own";
  return `<div class="brand-panel">
    <div class="row" style="gap:8px;align-items:center"><b style="font-size:var(--size-note)">Your watermarks</b>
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
      ${editable && !open ? `<span class="muted" style="font-size:var(--size-tiny)">${own ? "placed here" : "its own place"} · ${Math.round(pl.size)}%</span>
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>` : ""}
      ${open ? `<label class="b-range">Size <input type="range" class="b-size" min="2" max="60" step="1" value="${pl.size}"><span class="b-v">${Math.round(pl.size)}%</span></label>
        <label class="b-range">Opacity <input type="range" class="b-op" min="5" max="100" step="5" value="${pl.opacity}"><span class="b-v">${Math.round(pl.opacity)}%</span></label>
        ${posGrid()}
        ${own ? `<button type="button" class="mini-btn b-back" data-tip="Back to its own place (Resources → Watermarks)" aria-label="Its own place">↺</button>` : `<span class="muted" style="font-size:var(--size-tiny)">its own place</span>`}
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>`
        : editable ? "" : `<span class="muted" style="font-size:var(--size-tiny)">${Math.round(pl.size)}% · ${Math.round(pl.opacity)}% opaque</span>`}</div>`;
  };
  const pick = (i) => { sel = i; rows(); };
  const onMove = (i, x, y) => { Object.assign(items[i], { x, y }); touched = true; rows(false); onChange(); };
  const redraw = () => drawMarks(stageEd, mode === "own" ? { marks: items } : mode === "inherit" ? inherited : null, mode === "own", onMove, sel, pick);
  const rows = (draw = true) => {
    const show = mode === "own" ? items : mode === "inherit" ? brandItems(inherited) : [];
    $(".b-list", panel).innerHTML = mode === "off" ? `<span class="muted" style="font-size:var(--size-small)">No watermark.</span>`
      : show.some((x) => markOf(x.mark)) ? show.map((it, i) => row(it, i, mode === "own")).join("")
      : `<span class="muted" style="font-size:var(--size-small)">${mode === "inherit" ? "None there." : "None yet: add one below."}</span>`;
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

