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

