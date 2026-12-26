// Make or edit one watermark on a page of its own (/watermarks/<id> or /watermarks/new), laid out like the video editor:
// the form on the left, a large preview canvas in the middle with the shapes above it, its place on the right. Text uses
// the same Mac font the build uses, so what you see is what's stamped. Its place: one for every shape, and optionally its
// own for a shape ("Only for this shape"). Changes wait in memory (WMED) until Save, so a redraw or a visit elsewhere keeps them.
// (2026-12-24, owner) laid out like the cover maker: the settings as side tabs (What it is, Where it sits) beside the large preview, and at the
// bottom its Details (2026-12-26, owner): name, folder, and for a new one "Made from" (the watermark creator here, or an image site). A new
// watermark is made on the Watermark maker page itself (host); an existing one opens on its own page (/watermarks/<id>).
const WMED = { id: "", st: null, file: null, tab: "vertical", dirty: false, way: "creator", seg: "what" };
const WMED_KEPT = {};   // watermark id → its unsaved changes, while another one is on the page (a video's Branding tab draws a new one; 2026-12-25)
function renderMarkPage(id, host = null) {
  const m = id === "new" ? null : markOf(id), top = host || $("#main");
  if (id !== "new" && !m) { top.innerHTML = `<div class="empty">That watermark isn't here any more. <a href="/watermarks">Back to the watermarks</a></div>`; return; }
  const fonts = S.watermark_fonts || [];
  if (WMED.id !== id && WMED.st && WMED.dirty) WMED_KEPT[WMED.id] = { ...WMED };
  if (WMED.id !== id && WMED_KEPT[id]) { Object.assign(WMED, WMED_KEPT[id]); delete WMED_KEPT[id]; }
  if (WMED.id !== id || !WMED.st) Object.assign(WMED, { id, file: null, tab: "vertical", dirty: false, way: "creator", seg: "what",
    st: m ? { ...m, place: { ...BRAND_DEFAULT, ...(m.place || {}) }, places: JSON.parse(JSON.stringify(m.places || {})) }
      : { kind: "text", name: "", text: "", color: "#ffffff", font: fonts[0]?.id || "", style: "shadow", folder: "", place: { ...BRAND_DEFAULT, size: 5 }, places: {} } });
  const st = WMED.st, ext = !m && WMED.way === "site", sites = pageSites("images");
  const WAYS = [["creator", "watermark", "Watermark creator", "Make it here: a line of text in a font, colour and style of your choice, or a picture, with a live preview"], ["site", "link", "Create externally", sites.length ? "Describe a logo and an image site from Connections draws it; it arrives here as a picture watermark" : "Describe a logo and an image site draws it. Add an image site in Connections first"]];
  const SEGS = [["what", `<span>${lineIcon("watermark", 22)}</span> What it is`], ["place", `<span>${lineIcon("pin", 22)}</span> Where it sits`]];
  top.innerHTML = `<div class="wm-page ${WMED.dirty ? "dirty" : ""}">
    ${m ? `<div class="wm-toprow">${host ? "" : `<a href="/watermarks" class="re-back" data-tip="Back to the watermarks">←</a>`}<h2>Edit “${esc(m.name)}”</h2></div>` : host?.closest("#modal") ? "" : `<h2>Make a watermark ${help("Your own mark on your videos: a line of text, a picture, or a logo an image site draws for you. It is kept with your watermarks (Overview here, and Branding, Watermarks); add it to any project, video or clip.")}</h2>`}
    ${ext ? `<div class="wm-ext card"><b style="font-size:var(--size-note)">Create it on an image site</b>
      <label>Describe it</label><textarea class="we-desc" rows="3" maxlength="400" placeholder="e.g. a minimal orange fox head, flat vector style">${esc(WMED.desc || "")}</textarea>
      <label>Site</label><select class="we-site" ${sites.length ? "" : "disabled"}>${sites.length ? byPlace(sites, (x) => `<option value="${esc(x.id)}" ${x.id === WMED.site ? "selected" : ""}>${esc(x.name)}${limitOf(x) ? ` (${esc(limitText(x))})` : ""}</option>`) : `<option>No image site yet (Connections)</option>`}</select>
      <label class="check"><input type="checkbox" class="we-see" ${WMED.see === false ? "" : "checked"}> Make white see-through (image sites rarely give a transparent background)</label>
      <div class="muted" style="font-size:var(--size-small)">The prompt is copied and the site opens. Make the picture there and download it: the first picture downloaded from that site becomes this watermark (it shows on Branding → Watermarks, then you can place it).</div>
      <div class="row" style="justify-content:flex-end"><button type="button" class="we-go" ${sites.length ? "" : "disabled"}>Copy prompt &amp; open the site</button></div></div>`
    : `<div class="wm-body">
      <div class="wm-left mk-sided">${tabBar(SEGS, WMED.seg, { attr: "wmseg", cls: "mk-side", label: "Watermark settings" })}
        <div class="wm-pane mk-pane card" data-pane="what" ${WMED.seg === "what" ? "" : "hidden"}>
          <div class="we-kinds">${[["text", `<b class="we-aa">Aa</b>`, "Text"], ["picture", lineIcon("photo", 24), "Picture"]].map(([k, ic, l]) => `<label class="we-kind"><input type="radio" name="we-kind" value="${k}" ${st.kind === k ? "checked" : ""}>${ic}<span>${l}</span></label>`).join("")}</div>
          <div class="we-text" ${st.kind === "text" ? "" : "hidden"}>
            <label>Text</label><input class="we-words" maxlength="60" value="${esc(st.text || "")}" placeholder="e.g. @pixel.studios">
            <label>Font</label><select class="we-font">${fonts.map((f) => `<option value="${esc(f.id)}" ${f.id === st.font ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>
            <label>Style</label><div class="we-styles">${Object.entries(TEXT_STYLES).map(([k, l]) => `<label class="we-stl"><input type="radio" name="we-style" class="we-style" value="${k}" ${k === (st.style || "shadow") ? "checked" : ""}><span class="we-stl-pv"><span data-stl="${k}">Aa</span></span><span>${l}</span></label>`).join("")}</div>
            <label>Colour</label><div class="we-cols">${["#ffffff", "#111111", "#ffd23f", "#ff5a4f", "#4fc3ff", "#5bd68a"].map((c) => `<button type="button" class="we-col" data-col="${c}" style="background:${c}" aria-label="Colour ${c}"></button>`).join("")}<label class="we-anycol" data-tip="Any colour"><input type="color" class="we-color col-dot" value="${esc(st.color || "#ffffff")}" aria-label="Any colour"></label></div>
          </div>
          <div class="we-pic" ${st.kind === "picture" ? "" : "hidden"}>
            <label>Picture</label>
            <div class="row" style="gap:8px;flex-wrap:wrap"><label class="ghost-btn we-choose">${m?.file || WMED.file ? "Replace the picture…" : "Choose a picture…"}<input type="file" class="we-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
            </div>
            <span class="muted we-file-name" style="font-size:var(--size-small)">${WMED.file ? esc(WMED.file.name) : m?.file ? "" : "a PNG with a see-through background works best"}</span>
          </div>
        </div>
        <div class="wm-pane mk-pane card" data-pane="place" ${WMED.seg === "place" ? "" : "hidden"}>
          <div class="row between"><b class="we-h">Its place</b>${help("Its place on every video it's added to: drag it on the preview or press one of the nine places, then set its size (a picture: % of the width; text: % of the height) and how see-through it is. Pick a shape above the preview to see it there.")}</div>
          ${posGrid()}
          <div class="we-rng"><span>Size</span>${rangeBox("we-size", 2, 60, 5, { label: "Size" })}</div>
          <div class="we-rng"><span>Opacity</span>${rangeBox("we-op", 5, 100, 80, { step: 5, label: "Opacity" })}</div>
          <label class="check"><input type="checkbox" class="we-own"> A place of its own in this shape</label>
          <div class="muted we-for" style="font-size:var(--size-small)"></div>
        </div>
      </div>
      <section class="re-stage wm-canvas">
        <div class="we-tabs" role="group" aria-label="The shape of the video">${WM_TABS.map((k) => `<button type="button" class="ghost small we-tab" data-shape="${k}"><i style="aspect-ratio:${SHAPES[k][1]}"></i>${esc(SHAPES[k][0])}</button>`).join("")}</div>
        <div class="we-stage-box"><div class="we-stage"></div></div>
        <div class="we-seebar">See it on ${[["photo", "A picture"], ["light", "Something light"], ["dark", "Something dark"]].map(([k, l]) => `<button type="button" class="ghost small we-see-on" data-see="${k}" aria-pressed="false">${l}</button>`).join("")}</div>
      </section>
    </div>`}
    ${detailsBoard({ name: st.name, nameCls: "we-name", nameMax: 40, namePlaceholder: "e.g. My logo",
      extra: `<div class="dt-f"><label>Folder</label><select class="we-folder" aria-label="Folder"><option value="">No folder</option>${(S.watermark_folders || []).map((f) => `<option ${f === st.folder ? "selected" : ""}>${esc(f)}</option>`).join("")}</select></div>
        ${m ? "" : `<div class="dt-f dt-wide"><label>Made from</label><div class="seg wm-ways" role="group" aria-label="How the watermark is made">${WAYS.map(([k, ic, l, tip]) => `<button type="button" class="seg-b wm-way ${k === WMED.way ? "on" : ""}" data-way="${k}" aria-pressed="${k === WMED.way}" data-tip="${esc(tip)}">${lineIcon(ic, 16)} ${l}</button>`).join("")}</div></div>`}`,
      buttons: `<span class="muted we-state" style="font-size:var(--size-small)">${WMED.dirty ? "not saved yet" : ""}</span>
        ${m ? `<button type="button" class="danger small icon-only we-del" data-tip="Delete it" aria-label="Delete">${lineIcon("trash", 16)}</button>` : ""}
        ${ext ? "" : `<button type="button" class="ghost we-cancel">${WMED.dirty ? "Discard changes" : m ? "Close" : "Start again"}</button><button type="button" class="we-save" data-tip="Keeps it with your watermarks, to add to any project or video">Save watermark</button>`}` })}
  </div>`;
  detailsApart($(".wm-page", top));   // the tools in one card, its Details in another, as in every maker
  const root = $(".wm-page", top), stage = $(".we-stage", root);
  $$(".wm-way", root).forEach((b) => b.onclick = () => { if (b.dataset.way === WMED.way) return; WMED.way = b.dataset.way; renderMarkPage(id, host); });
  $(".we-name", root).addEventListener("input", (e) => { st.name = e.target.value; });
  $(".we-folder", root).addEventListener("change", (e) => { st.folder = e.target.value; });
  if (ext) { wireExternal(root, st); return; }
  wireTabBar(root, "wmseg", (k) => { WMED.seg = k; }, { panes: [".wm-pane", "data-pane"] });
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
    $(".we-for", root).textContent = `${SHAPES[tab][0]}: ${st.places[tab] ? "its own place" : "the same place as in every shape"}`;
    const pl = cur(), see = WMED.see_on || "photo";
    stage.dataset.see = see; stage.style.backgroundImage = see === "photo" ? `url("${SAMPLE.place}")` : "";
    $$(".we-see-on", root).forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.see === see)));
    $$("[data-stl]", root).forEach((x) => { x.style.cssText = markTextCss({ ...st, style: x.dataset.stl }); });
    $$(".we-col", root).forEach((b) => b.classList.toggle("on", b.dataset.col === String(st.color || "#ffffff").toLowerCase()));
    $(".we-color", root).value = st.color || "#ffffff";
    $$("[data-pos]", root).forEach((b) => b.classList.toggle("on", b.dataset.pos === `${pl.x},${pl.y}`));
    setRange($(".we-size", root), pl.size); setRange($(".we-op", root), pl.opacity);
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
    const col = e.target.closest(".we-col"), sees = e.target.closest(".we-see-on");
    if (col) { st.color = col.dataset.col; dirty(); draw(); }
    if (sees) { WMED.see_on = sees.dataset.see; draw(); }
    if (tb) { WMED.tab = tb.dataset.shape; draw(); }
    if (pos) { const [x, y] = pos.dataset.pos.split(",").map(Number); Object.assign(cur(), { x, y }); dirty(); draw(); }
  });
  const close = () => { if (host?.closest("#modal")) { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); $("#modal").close(); go("watermarks"); } else if (host && onMarkDesk()) { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); wsGo(addr("addon", "watermarks")); } else if (host) freshMaker(host); else { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); go("watermarks"); } };
  $(".we-cancel", root).onclick = () => { if (!WMED.dirty || confirm(m ? "Discard your changes to this watermark?" : "Start again? What you made so far is dropped.")) { if (m) close(); else { Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" }); renderMarkPage("new", host); } } };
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


// The maker empty again, once a watermark is made. Saving draws the page anew, so the box it was in may be gone: the one on the page now
// is used (2026-12-25: it kept the watermark just made, and Save would have made it twice).
function freshMaker(host) {
  Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" });
  const at = host?.isConnected ? host : $("#wm-maker-host") || $(".lk-maker-host");
  if (at) renderMarkPage("new", at);
}

// "Create externally": the prompt is copied, an image site opens, and the first picture downloaded from it becomes the watermark.
function wireExternal(root, st) {
  const read = () => { WMED.desc = $(".we-desc", root).value; WMED.site = $(".we-site", root).value; WMED.see = $(".we-see", root).checked; };
  root.addEventListener("input", read); root.addEventListener("change", read);
  $(".we-go", root).onclick = async () => {
    read();
    const name = String(st.name || "").trim(), desc = String(WMED.desc || "").trim(), site = siteOf(WMED.site);
    if (!name) { $(".we-name", root).focus(); return toast("Give the watermark a name."); }
    if (!desc) { $(".we-desc", root).focus(); return toast("Describe the logo."); }
    if (!site || !okAtLimit(site)) return;
    const prompt = `Logo for a video watermark: ${desc}. Centred, simple shapes, bold and readable when small, on a plain pure white background, no text unless asked, no frame.`;
    let id = "";
    try {
      await act(`Started making the watermark “${name}” on ${site.name}`, async () => {
        const w = await call("POST", "watermarks", { name, kind: "picture", folder: st.folder || "" }); id = w.id;
        await call("POST", `watermarks/${id}/await`, { site: site.id, see_through: WMED.see !== false });
      }, () => call("DELETE", `watermarks/${id}`));
    } catch { return; }
    await copyToast(prompt, `Prompt copied: paste it into ${site.name}, then download the picture`, "Couldn't copy the prompt");
    openSite(site);
    WMED.desc = ""; freshMaker(root.parentElement);
  };
}

// Workshop → Watermark maker. (2026-12-25, owner: "give them overview and editing desk page") Overview is your watermarks, the same list
// as Branding → Watermarks; ?desk= is the maker: an id (that watermark), "new", or 1 (the tab: what was on the desk last, else a new
// one). Saving or closing goes back to the Overview. On its own the add-on is only the maker, as before.
const markAlone = () => document.documentElement.classList.contains("alone");
const onMarkMaker = () => view.page === "addon" && view.reelId === "watermarks" && !markAlone();
const markDesk = () => new URLSearchParams(location.search).get("desk");
const onMarkDesk = () => onMarkMaker() && markDesk() !== null;
function makerPage(main) {
  const want = markAlone() ? "new" : markDesk();
  if (want === null) return marksPage();
  main.innerHTML = `<div id="wm-maker-host"></div>`;
  const id = want !== "1" ? want : WMED.st && markOf(WMED.id) ? WMED.id : "new";
  renderMarkPage(id !== "new" && !markOf(id) ? "new" : id, $("#wm-maker-host", main));
}
