// ------------------------------------------------------------ Resources → Watermarks: make, edit and sort them
// Each has its own place for every shape (and may have a different one per shape), used wherever it's added.
// Pictures are kept in user-data/branding/watermarks/pictures/, apart from the image catalog.
const WM_TABS = ["vertical", "portrait", "square", "landscape", "pin", "classic"];
const WM_SORTS = { name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)], newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  kind: ["Kind", (a, b) => (a.kind || "").localeCompare(b.kind || "") || a.name.localeCompare(b.name)] };
const WM_FILTERS = { all: ["All", () => true], text: ["Text", (m) => m.kind === "text"], picture: ["Pictures", (m) => m.kind !== "text"], waiting: ["Waiting", (m) => !!m.waiting] };
function marksPage() {
  const maker = onMarkMaker(), open = (id) => maker ? wsGo(`/workshop/watermarks?desk=${encodeURIComponent(id)}`) : go("watermarks", id);   // (2026-12-25) also the Watermark maker's Overview
  if (view.reelId && !maker) return renderMarkPage(view.reelId);
  const folders = S.watermark_folders || [], ctl = cardControls("wm", WM_SORTS, WM_FILTERS, marksList(), (m) => [m.name, m.text, m.folder].join(" "));
  const list = ctl.list;
  const moveTo = (m, f) => { if (m && (m.folder || "") !== f) editStep(`Moved the watermark “${m.name}” ${f ? `to “${f}”` : "out of its folder"}`, "watermarks", { id: m.id, folder: f }, { id: m.id, folder: m.folder || "" }, pagePath(), false).catch(() => {}); };
  const inFolder = (m) => folders.includes(m.folder || "") ? m.folder : "none";
  const card = (m) => `<div class="wm-card" data-wm="${esc(m.id)}" data-sfcard="${esc(m.id)}" draggable="true" tabindex="0" role="button" aria-label="Edit ${esc(m.name)}" data-tip="Click to edit; drag it onto a folder to move it">
      <div class="wm-card-pic" data-ct="preview">${m.waiting ? `<span class="wm-wait">⏳</span>` : m.kind === "text" ? `<span style="${esc(markTextCss(m))};font-size:var(--size-huge)">${esc(m.text || m.name)}</span>`
        : m.file ? `<img src="/${esc(m.file)}" alt="">` : `<span class="muted">no picture</span>`}</div>
      <div class="wm-card-name"><span class="sf-name">${esc(m.name)}</span>${kebab([["edit", "Edit"], ...folders.filter((f) => f !== m.folder).map((f) => ["to:" + esc(f), `Move to “${esc(f)}”`]), ...(inFolder(m) === "none" ? [] : [["to:", "Move out of its folder"]]), ["del", "Delete", "danger"]])}</div>
      <div class="muted wm-card-sub" data-ct="details">${m.waiting ? `waiting for ${esc(siteOf(m.waiting.site)?.name || m.waiting.site)} <button type="button" class="ghost small wm-cancel">Stop</button>`
        : m.kind === "text" ? `${esc(fontOf(m.font).name)} · ${esc(TEXT_STYLES[m.style || "shadow"])}` : "Picture"}${Object.keys(m.places || {}).length ? ` · ${Object.keys(m.places).length} own place${Object.keys(m.places).length === 1 ? "" : "s"}` : ""}</div>
      ${inFolder(m) === "none" ? "" : `<div class="wm-card-sub" data-ct="folder"><span class="sf-chip">${esc(m.folder)}</span></div>`}${ctWhen(m)}</div>`;
  const all = marksList(), folderActs = `<button type="button" class="mini-btn wmf-rename" data-tip="Rename folder" aria-label="Rename folder">${ICON.pen}</button><button type="button" class="mini-btn wmf-remove" data-tip="Remove folder (its watermarks stay, outside folders)" aria-label="Remove folder">${ICON.cross}</button>`;
  const shelf = sideFolders({ key: "wm", page: "watermarks", all: { name: "All watermarks", icon: "watermark", lead: "A logo or a line of text, with its own place for every video shape." }, items: list, folderOf: inFolder, card, move: (id, f) => moveTo(markOf(id), f === "none" ? "" : f),
    folders: [...folders.map((f) => ({ id: f, name: f, pic: folderPic("folder", "#e0a33a"), acts: folderActs, empty: all.some((m) => m.folder === f) ? "" : sfEmpty({ icon: "folder", title: "An empty folder", text: "Drag a watermark onto its name on the left, or pick “Move to” in a watermark's ⋮ menu." }) })),
      ...(folders.length && all.some((m) => inFolder(m) === "none") ? [{ id: "none", name: "Not in a folder", pic: folderPic("watermark", "#8a93a3") }] : [])] });
  $("#main").innerHTML = `<div class="card">${pageHead("Watermarks", help("Make your watermarks here: a picture (a PNG with a see-through background works best) or a line of text in a font, colour and style of your choice, with a live preview. Set where each sits for every video shape. Projects, videos and clips then add them in their Crop & watermark section (several at once if you like). Pictures are kept in user-data/branding/watermarks/pictures/, apart from Catalog → Images."), `<span class="row" style="gap:8px"><button type="button" class="ghost icon-btn" id="wm-newfolder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button>${addButton({ id: "wm-new", tip: "New watermark: the watermark maker", label: "New watermark" })}</span>`)}</div>
    ${all.length ? ctl.html : ""}${all.length || folders.length ? shelf.html : sfEmpty({ icon: "watermark", title: "No watermarks yet", text: "Make one from a picture or a line of text, then add it to a project, a video or a clip.", button: ["wm-first", "Make a watermark"] })}`;
  shelf.wire(marksPage);
  pageTabs();
  ctl.wire();
  $$("#wm-new, .wm-first").forEach((b) => b.onclick = () => maker ? open("new") : openWorkshopTool("watermarks", "Watermark desk"));   // (2026-12-25, owner) the maker is the Workshop page, not a pop-up
  $("#wm-newfolder").onclick = () => markFolderDialog();
  $$(".wmf-rename, .wmf-remove").forEach((b) => b.onclick = () => {
    const f = shelf.folder;
    if (b.matches(".wmf-rename")) return markFolderDialog(f);
    const inside = marksList().filter((m) => m.folder === f).map((m) => m.id);
    act(`Removed the watermark folder “${f}”`, () => call("DELETE", `watermarks/folders/${encodeURIComponent(f)}`),
      async () => { await call("POST", "watermarks/folders", { name: f }); for (const id of inside) await call("POST", "watermarks", { id, folder: f }); }).catch(() => {});
  });
  $$("[data-wm]").forEach((el) => {
    const m = markOf(el.dataset.wm);
    el.onclick = (e) => { if (!e.target.closest("button, .kebab")) open(m.id); };
    el.onkeydown = (e) => { if (e.target === el && e.key === "Enter") open(m.id); };
    $(".wm-cancel", el)?.addEventListener("click", () => call("POST", `watermarks/${m.id}/cancel`).catch(() => {}));
    el.addEventListener("kebab", async (e) => {
      if (e.detail === "edit") open(m.id);
      if (e.detail.startsWith("to:")) moveTo(m, e.detail.slice(3));
      if (e.detail !== "del" || !confirm(`Delete the watermark “${m.name}”? Videos already built keep it; new builds leave it off. It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
      await call("DELETE", `watermarks/${m.id}`).catch(() => null);
      toast(`Deleted “${m.name}”`);
    });
  });
}
// (2026-12-25, owner) ＋ opens the watermark maker as a pop-up over this page (as the cover maker's templates open theirs); it is the same maker the Workshop and the Clips editor draw
function markMakerDialog() {
  modal(`<h2>✏️ New watermark</h2><div id="wm-maker-host"></div>`, () => {}, { cls: "wide", nodirty: true });
  Object.assign(WMED, { id: "", st: null, file: null, dirty: false, way: "creator", seg: "what" });
  renderMarkPage("new", $("#wm-maker-host"));
}
function markFolderDialog(old = "") {
  nameDialog({ title: old ? "Rename folder" : "New watermark folder", old, ok: old ? "Rename" : "Create folder",
    save: (name) => old ? act(`Renamed the watermark folder “${old}” to “${name}”`, () => call("POST", "watermarks/folders", { name, from: old }), () => call("POST", "watermarks/folders", { name: old, from: name })).then(() => true)
      : act(`Made the watermark folder “${name}”`, () => call("POST", "watermarks/folders", { name }), () => call("DELETE", `watermarks/folders/${encodeURIComponent(name)}`)).then(() => true) });
}
