// ---- Resources → Branding → 🖼 Thumbnails (2026-12-09, owner: "here thumbnail templates are shown and can be created - ui
// can be similar to catalog>templates"): the cover templates as cards, each drawn at its own size with sample pictures.
if (typeof cardFields === "function") cardFields("thumbnails", [["preview", "Preview"], ["desc", "Description"], ["details", "Kind, size and characters"], ["created", "Created time", true]]);   // (2026-12-24) Contents
const SAMPLES = () => ({ place: typeof SAMPLE === "object" ? SAMPLE.place : "", chars: typeof SAMPLE === "object" ? SAMPLE.chars : [] });
const sampleChar = (i) => { const u = SAMPLES().chars[i % Math.max(1, SAMPLES().chars.length)]; return u ? { url: u } : null; };
const SAMPLE_TITLE = "Your title here";
async function drawSample(cv, t) {
  const z = sizeOf(t); cv.width = z.w; cv.height = z.h;
  const [bg, chars] = await Promise.all([loadImg(SAMPLES().place), Promise.all((t.layout.chars || []).map((c, i) => charImage(sampleChar(i), c.pose || "")))]);
  return draw(cv, t.layout, bg, chars, SAMPLE_TITLE);
}
const sizeMatch = (t, f) => !f || (f === "custom" ? sizeOf(t).preset === "custom" : sizeOf(t).preset === f);
async function thumbs(main) {
  const tabs = () => { if (main.id === "main" && typeof pageTabs === "function") pageTabs(); };   // (the studio's Branding menu on top)
  if (!main.querySelector(".cvt-grid")) { main.innerHTML = `<div class="card"><h2>Thumbnails</h2><div class="empty">Loading…</div></div>`; tabs(); }
  const at = location.pathname + (main.id === "main" && onCoverDesk());
  await loadTemplates();
  if (main.id === "main" && at !== location.pathname + onCoverDesk()) return;   // another page (or the desk) was opened meanwhile
  const sk = "cv-thumbs", f = CVM.filter;
  const list = sortList(sk, CVM.tpls.filter((t) => sizeMatch(t, f) && matches(sk, [t.name, t.description, sizeName(sizeOf(t)), t.builtin ? "built in" : "yours"].join(" "))));
  const card = (t) => { const z = sizeOf(t); return `<div class="tp-card cvt-card" data-cvt="${esc(t.id)}" tabindex="0" role="button" aria-label="${esc(t.name)}">
      <div class="cvt-pv" data-ct="preview"><canvas class="cvt-cv" width="${z.w}" height="${z.h}" aria-hidden="true"></canvas></div>
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start"><b class="tp-name grow">${esc(t.name)}</b>
        ${kebab(t.builtin ? [["open", "👁 Open"], ["dup", "⧉ Duplicate to change"]] : [["open", "✎ Edit"], ["dup", "⧉ Duplicate"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note" data-ct="desc">${esc(t.description || "")}</div>
        <div class="row" data-ct="details" style="gap:4px;margin-top:auto;flex-wrap:wrap"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span><span class="badge">${esc(sizeName(z))} · ${z.w}×${z.h}</span>${(t.layout.chars || []).length ? `<span class="badge">${t.layout.chars.length} character${t.layout.chars.length === 1 ? "" : "s"}</span>` : ""}</div>${ctWhen(t)}</div></div>`; };
  main.innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Thumbnails</h2>${help("Cover templates: where a video's cover puts its background (a frame of the video or a scene's place), up to three characters (each may hold a pose) and its title, how the title looks, and the cover's size (a YouTube thumbnail, a Shorts or Reels cover, an Instagram or Pinterest post, or your own). A video's 🎨 Cover maker (Branding → YouTube thumbnail) lays its cover out by one. Built-in ones are duplicated to change. Drawn here with sample pictures.")}</div>
      <button type="button" class="icon-only cvt-new" data-tip="New thumbnail template" aria-label="New thumbnail template">＋</button></div>
    <div class="row tp-search" style="gap:8px;margin:8px 0"><select class="cvt-size" aria-label="Size" style="width:auto"><option value="">All sizes</option>${CM_SIZES.map(([id, n, w, h]) => `<option value="${id}" ${f === id ? "selected" : ""}>${esc(n)} (${w}×${h})</option>`).join("")}<option value="custom" ${f === "custom" ? "selected" : ""}>Custom sizes</option></select><span class="grow"></span>${searchBox(sk, "Search thumbnail templates")}${sortSelect(sk, CVM.tpls)}</div>
    <div class="card-grid tp-grid cvt-grid" data-ct-page="thumbnails">${list.map(card).join("") || emptyBox(CVM.tpls.length ? "No thumbnail template matches." : "No thumbnail templates.")}</div></div>`;
  tabs();
  main.querySelectorAll(".cvt-card").forEach((el) => { const t = CVM.tpls.find((x) => x.id === el.dataset.cvt); if (t) drawSample($(".cvt-cv", el), t); });
  wireSearch(sk, () => thumbs(main));
  $(".cvt-size", main).onchange = (e) => { CVM.filter = e.target.value; thumbs(main); };
  $(".cvt-new", main).onclick = () => openWorkshopTool("cover-maker", "Cover desk");   // (2026-12-25, owner) making a cover is the Workshop page
  const act0 = async (id, what) => {
    const t = CVM.tpls.find((x) => x.id === id);
    if (!t) return;
    if (what === "open") return editTemplate(main, t);
    if (what === "dup") return editTemplate(main, null, t.id);
    if (what === "del") {
      if (!confirm(`Delete the thumbnail template “${t.name}”? It moves to Recently deleted (⚙ ▾), where it can be brought back.`)) return;
      if (!await call("DELETE", `cover-maker/templates/${t.id}`).catch(() => null)) return;
      toast(`Deleted “${t.name}” (Recently deleted brings it back)`); thumbs(main);
    }
  };
  if (main._cvtKebab) main.removeEventListener("kebab", main._cvtKebab);   // (#main stays: one listener, this drawing's)
  main._cvtKebab = (e) => { const c = e.target.closest("[data-cvt]"); if (c) act0(c.dataset.cvt, e.detail); };
  main.addEventListener("kebab", main._cvtKebab);
  main.querySelectorAll(".cvt-card").forEach((el) => {
    el.addEventListener("click", (e) => { if (!e.target.closest(".kebab")) act0(el.dataset.cvt, "open"); });
    el.addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target === el) { e.preventDefault(); act0(el.dataset.cvt, "open"); } });
  });
}
/** A thumbnail template in the editor: t (yours: saved over it; built in: saved as a copy), or a new one from `from`. */
function editTemplate(main, t, from) {
  const base = t || CVM.tpls.find((x) => x.id === from) || CVM.tpls[0];
  if (!base) return;
  const ro = !!t?.builtin, isNew = !t;
  const st = { layout: clone(base.layout), size: sizeOf(base) };
  modal(`<h2>${isNew ? "New thumbnail template" : ro ? `👁 ${esc(t.name)}` : `✎ ${esc(t.name)}`}</h2>
    <div class="muted" style="font-size:13px">${ro ? "A built-in template: change it here and save it as a copy of your own." : "Drag the background, characters and title; the corner of each resizes it. Shown with sample pictures."}</div>
    <div class="cvm-grid"><div class="cvm-left">
      ${segBar([["tpl", "📝 Template"], ["chars", "🧍 Characters"], ["title", "🔤 Title"], ["bg", "🖼 Background"]], "tpl").replace('class="re-tabs cvm-tabs"', 'class="re-tabs cvm-tabs cvm-side"')}
      <div class="cvm-card cvm-pane" data-pane="tpl"><div class="cvm-sec"><h3>Template</h3>
      ${field("Name", `<input class="cvt-name" maxlength="40" value="${esc(isNew || ro ? `${base.name} (mine)`.slice(0, 40) : t.name)}">`)}
      ${field("About", `<input class="cvt-desc" maxlength="200" value="${esc(base.description || "")}">`)}
      <div class="cvm-toprow"><span class="cvm-lbl">Size</span>${sizePick(st.size)}</div></div></div>
      <div class="cvm-card cvm-pane" data-pane="chars" hidden><div class="cvm-sec"><h3>Characters</h3>
      ${field("Characters", `<select class="cvt-n">${[0, 1, 2, 3].map((k) => `<option value="${k}" ${(st.layout.chars || []).length === k ? "selected" : ""}>${k}</option>`).join("")}</select>`)}
      <div class="cvm-chars"></div></div></div>
      <div class="cvm-card cvm-pane" data-pane="title" hidden><div class="cvm-sec"><h3>Title</h3>
      ${field("Title (sample)", `<input class="cvm-title" maxlength="120" value="${SAMPLE_TITLE}">`)}
        ${styleTitle(st.layout)}</div></div>
      <div class="cvm-card cvm-pane" data-pane="bg" hidden><div class="cvm-sec"><h3>Background</h3>${styleBg(st.layout)}</div></div>
    </div><div class="cvm-right">${stageHtml(st.size)}</div></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="cvt-save">${ro || isNew ? "＋ Save as my template" : "💾 Save"}</button></div>`, () => {}, { cls: "wide", nodirty: true });
  const root = $("#modal-body");
  wireTabBar(root, "cvmseg", null, { panes: [".cvm-pane", "data-pane"] });
  let tSel = 0;   // which character place's form shows
  const charRows = () => {
    const n = (st.layout.chars || []).length;
    tSel = Math.max(0, Math.min(tSel, n - 1));
    $(".cvm-chars", root).innerHTML = n ? whoSel(n, tSel, () => "") + [tSel].map((i) => { const c = st.layout.chars[i]; return charRow(i, slotPose(i, null, c.pose || "") + rotField(i, c.rot) + field("Mirrored", `<input type="checkbox" class="cvm-flip" data-i="${i}" ${c.flip ? "checked" : ""}>`)); }).join("")
      + `<div class="muted" style="font-size:11px">A template keeps each place's pose and turn; a video picks its own pictures and variants.</div>` : "";
  };
  const ed = editor(root, {
    state: st, title: () => $(".cvm-title", root).value,
    bg: () => loadImg(SAMPLES().place),
    char: (i) => charImage(sampleChar(i), st.layout.chars[i]?.pose || ""),
    onUndo: () => { restyle(root, st.layout); charRows(); },
  });
  const redraw = () => { cmReadStyle(root, st.layout); return ed.redraw(); };
  ed.onPick = (k) => { if (/^c\d+$/.test(k) && Number(k.slice(1)) !== tSel) { tSel = Number(k.slice(1)); charRows(); } };
  wireRot(root, (i) => st.layout.chars[i], redraw, ed);
  root.addEventListener("input", (e) => { if (e.target.closest(".cvm-style, .cvm-title")) redraw(); });
  root.addEventListener("change", (e) => {
    const i = Number(e.target.dataset.i);
    if (e.target.matches(".cvm-who")) { tSel = Number(e.target.value) || 0; return charRows(); }
    if (e.target.matches(".cvt-n")) {
      ed.undoPush(clone(st.layout));
      const n = Number(e.target.value), cs = st.layout.chars || [];
      st.layout.chars = Array.from({ length: n }, (_, k) => cs[k] || { x: r1((k + 1) * 100 / (n + 1)), y: 100, h: 70 });
      charRows(); return redraw();
    }
    if (e.target.matches(".cvm-pose")) { if (e.target.value) st.layout.chars[i].pose = e.target.value; else delete st.layout.chars[i].pose; return redraw(); }
    if (e.target.matches(".cvm-flip")) { if (e.target.checked) st.layout.chars[i].flip = true; else delete st.layout.chars[i].flip; return redraw(); }
    if (e.target.closest(".cvm-style")) redraw();
  });
  $(".cvt-save", root).onclick = async (e) => {
    const name = $(".cvt-name", root).value.trim();
    if (!name) return toast("Give the template a name.");
    e.target.disabled = true;
    const body = { name, description: $(".cvt-desc", root).value.trim(), size: { w: st.size.w, h: st.size.h }, layout: tplLayout(cmReadStyle(root, st.layout)) };
    if (t && !ro) body.id = t.id;
    const d = await call("POST", "cover-maker/templates", body).catch(() => null);
    e.target.disabled = false;
    if (!d) return;
    $("#modal").close(); toast(`Saved the thumbnail template “${d.name}”`); thumbs(main);
  };
  charRows(); redraw();
  return ed;
}
const count = () => CVM.tpls.length;

