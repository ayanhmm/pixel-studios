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
      <div class="wm-card-pic" data-ct="preview">${m.waiting ? `<span class="wm-wait">⏳</span>` : m.kind === "text" ? `<span style="${esc(markTextCss(m))};font-size:20px">${esc(m.text || m.name)}</span>`
        : m.file ? `<img src="/${esc(m.file)}" alt="">` : `<span class="muted">no picture</span>`}</div>
      <div class="wm-card-name">${esc(m.name)}</div>
      <div class="muted wm-card-sub" data-ct="details">${m.waiting ? `waiting for ${esc(siteOf(m.waiting.site)?.name || m.waiting.site)} <button type="button" class="ghost small wm-cancel">Stop</button>`
        : m.kind === "text" ? `${esc(fontOf(m.font).name)} · ${esc(TEXT_STYLES[m.style || "shadow"])}` : "picture"}${Object.keys(m.places || {}).length ? ` · ${Object.keys(m.places).length} own place${Object.keys(m.places).length === 1 ? "" : "s"}` : ""}</div>${ctWhen(m)}
      <div class="wm-card-acts"><select class="wm-move" data-ct="folder" aria-label="Folder" data-tip="Move it to a folder"><option value="">No folder</option>${folders.map((f) => `<option ${f === (m.folder || "") ? "selected" : ""}>${esc(f)}</option>`).join("")}</select>
        <button type="button" class="danger small icon-only wm-del" data-tip="Delete it" aria-label="Delete">🗑</button></div></div>`;
  const loose = list.filter((m) => !folders.includes(m.folder || ""));
  const searching = ctl.searching;
  $("#main").innerHTML = `
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Watermarks</h2>${help("Make your watermarks here: a picture (a PNG with a see-through background works best) or a line of text in a font, colour and style of your choice, with a live preview. Set where each sits for every video shape. Projects, videos and clips then add them in their Crop & watermark section (several at once if you like). Pictures are kept in user-data/branding/watermarks/pictures/, apart from Catalog → Images.")}</div>
      <span class="row" style="gap:6px"><button type="button" class="icon-only" id="wm-new" data-tip="New watermark: make it here, or have an image site draw it" aria-label="New watermark">＋</button>
        <button type="button" class="ghost icon-btn" id="wm-newfolder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button></span></div></div>
    ${marksList().length ? ctl.html : ""}
    <div class="wm-list" data-ct-page="watermarks">
      ${!marksList().length && !folders.length ? `<div class="empty">No watermarks yet: press <b>Create</b>.</div>` : !list.length ? emptyBox() : ""}
      <div class="card-grid wm-grid">${loose.map(card).join("")}</div>
      ${folders.map((f, n) => { const xs = list.filter((m) => m.folder === f); if (searching && !xs.length) return ""; return `<details class="wm-folder" id="wmf-${n}-${esc(f.replace(/[^a-z0-9]+/gi, "-"))}" data-folder="${esc(f)}" ${searching ? "open" : ""}>
        <summary>📁 <span class="grow">${esc(f)}</span><span class="side-count">${xs.length}</span>
          <span class="folder-acts"><button type="button" class="mini-btn wmf-rename" data-tip="Rename folder" aria-label="Rename folder">${ICON.pen}</button><button type="button" class="mini-btn wmf-remove" data-tip="Remove folder (its watermarks stay, outside folders)" aria-label="Remove folder">${ICON.cross}</button></span></summary>
        ${xs.length ? `<div class="card-grid wm-grid">${xs.map(card).join("")}</div>` : `<div class="folder-empty">Empty: drag watermarks here</div>`}</details>`; }).join("")}
    </div>`;
  pageTabs();
  ctl.wire();
  $("#wm-new").onclick = () => markCreateDialog();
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
// (2026-12-18, owner) Create: a pop-up like Create images, with the two ways to make a watermark (the "Make on a site" button is gone:
// that way is the second card here)
function markCreateDialog() {
  const sites = pageSites("images");
  modal(`<h2>Create a watermark</h2>
    <div class="choices wm-ways">
      <button type="button" class="choice" data-wmway="here"><span class="lib-ic" aria-hidden="true">✏️</span><b>Watermark creator</b><span class="muted">Make it here: a picture you upload (a PNG with a see-through background works best) or a line of text in a font, colour and style of your choice, with a live preview.</span></button>
      <button type="button" class="choice" data-wmway="site"><span class="lib-ic" aria-hidden="true">🎨</span><b>Create externally</b><span class="muted">${sites.length ? "Describe a logo and an image site from Connections draws it. It arrives here as a picture watermark." : "Describe a logo and an image site draws it. Add an image site in Connections → Image connections first."}</span></button>
    </div>
    <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "src-pop", nodirty: true });
  $$("[data-wmway]", $("#modal-body")).forEach((b) => b.onclick = () => {
    if (b.dataset.wmway === "here") { $("#modal").close(); go("watermarks", "new"); return; }
    if (!sites.length) return toast("Add an image site in Connections → Image connections first.");
    openWithBack(() => markCreateDialog(), () => markFromSite());
  });
}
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
