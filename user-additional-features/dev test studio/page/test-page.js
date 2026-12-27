// Dev test studio's page: folders in a column on the left, their cases beside them. Folders start closed, each with how it stands.
const dtsBadge = (state) => `<span class="dts-state" data-state="${state}">${DTS_WORDS[state]}</span>`;
const dtsRanText = (c) => c.last ? `${fmtDate(c.last.at)} · ${c.last.by}` : "Never run";
const dtsRow = (c, folder) => `<a class="dts-row" href="${esc(dtsAddr(folder, c.id))}" data-dts-case="${esc(c.id)}">
  <span class="dts-dot" data-state="${dtsState(c)}" aria-hidden="true"></span>
  <span class="dts-row-words"><b>${esc(c.name)}</b><span class="muted">${esc(c.last?.result === "fail" ? c.last.reason : short(c.description || c.expect, 150))}</span></span>
  <span class="dts-row-end">${dtsBadge(dtsState(c))}<span class="muted">${esc(dtsRanText(c))}</span></span></a>`;

/** What the search box and the Show choice leave. */
function dtsShown(cases) {
  const words = DTS.q.toLowerCase().split(/\s+/).filter(Boolean);
  return cases.filter((c) => (DTS.show === "all" || (DTS.show === "yours" ? c.from !== "studio" : dtsState(c) === DTS.show))
    && words.every((w) => [c.name, c.description, c.start, c.expect, ...c.steps, ...c.covers, ...c.folders].join(" ").toLowerCase().includes(w)));
}

function dtsSide(at) {
  const item = (path, name, icon, cases, deep, kids) => {
    const n = dtsCounts(cases), open = DTS.open.has(path);
    return `<div class="dts-side-row" style="--deep:${deep}">${kids ? `<button type="button" class="dts-caret" data-dts-fold="${esc(path)}" aria-expanded="${open}" aria-label="${open ? "Close" : "Open"} ${esc(name)}">${open ? "▾" : "▸"}</button>` : `<span class="dts-caret"></span>`}
      <a class="sf-item ${path === at ? "on" : ""}" href="${esc(dtsAddr(path))}" data-dts-folder="${esc(path)}" ${path === at ? `aria-current="true"` : ""} data-tip="${esc(dtsCountText(cases))}">${folderPic(icon, n.fail ? "var(--bad)" : "")}<span class="sf-name">${esc(name)}</span><span class="sf-n">${cases.length}</span></a></div>`;
  };
  const tree = (path, deep) => dtsKids(path).map((f) => { const kids = dtsKids(f).length; return item(f, dtsLeaf(f), "folder", dtsIn(f), deep, kids) + (kids && DTS.open.has(f) ? tree(f, deep + 1) : ""); }).join("");
  const gone = (DTS.data.deleted || []).length;
  return `<nav class="sf-side dts-side" aria-label="Folders of test cases">${item("", "All test cases", "listshow", dtsIn(""), 0, 0)}<div class="sf-line"></div>${tree("", 0)}
    <button type="button" class="ghost small" id="dts-new-folder">＋ New folder</button>
    ${gone ? `<button type="button" class="ghost small" id="dts-gone">Recently deleted (${gone})</button>` : ""}</nav>`;
}

/** The cases of a folder: those directly in it, then each folder inside it, closed at first. While searching: one flat list. */
function dtsList(at) {
  const seen = dtsShown(dtsIn(at)), rows = (xs) => `<div class="dts-rows">${xs.map((c) => dtsRow(c, at)).join("")}</div>`;
  if (DTS.q || DTS.show !== "all") return seen.length ? rows(seen) : emptyBox("Nothing here fits. Try other words, or Show: All.");
  const direct = seen.filter((c) => at ? c.folders.includes(at) : !c.folders.length);
  const boxes = dtsKids(at).map((f) => { const xs = dtsIn(f);
    return `<details class="dts-box" data-dts-box="${esc(f)}" ${DTS.open.has("box:" + f) ? "open" : ""}><summary><b>${esc(dtsLeaf(f))}</b> <span class="muted">${xs.length} · ${esc(dtsCountText(xs))}</span></summary><div class="dts-rows">${xs.map((c) => dtsRow(c, f)).join("") || emptyBox("No test cases in this folder yet.")}</div></details>`; }).join("");
  return (direct.length ? rows(direct) : "") + boxes || emptyBox(at ? "No test cases in this folder yet. Press Create to write one." : "No test cases yet. Press Create to write one.");
}

function dtsPage(main) {
  const id = dtsCaseNow();
  if (id) return dtsCasePage(main, id);
  DTS.one = null;
  dtsDraw(main);
  const was = JSON.stringify(DTS.data);
  return dtsLoad().then(() => { if (!addOnDrawStale(DTS_ID) && !dtsCaseNow() && (DTS.err || was !== JSON.stringify(DTS.data)) && document.activeElement?.id !== "dts-q") dtsDraw(main); });
}
function dtsDraw(main) {
  const at = dtsFolderNow(), cases = dtsIn(at);
  if (!DTS.data) { main.innerHTML = `<div class="card nofold"><h2>Dev test studio</h2><div class="${DTS.err ? "err" : "muted"}">${esc(DTS.err || "Loading…")}</div></div>`; return; }
  const mine = at && cases.every((c) => c.from === "yours");
  main.innerHTML = `<div class="card nofold dts-home"><div class="row between"><h2>Dev test studio</h2>
      <div class="row dts-acts"><button type="button" id="dts-new">＋ New test case</button></div></div>
    <div class="sf-wrap">${dtsSide(at)}<section class="sf-main">
      <div class="sf-head">${folderPic(at ? "folder" : "listshow")}<div class="sf-words"><h3>${esc(at ? at.replaceAll("/", " › ") : "All test cases")} <span class="muted">${cases.length}</span></h3><div class="muted">${esc(dtsCountText(cases))}</div></div>
        <div class="row sf-acts">${mine ? `<button type="button" class="ghost small" id="dts-rename">Rename folder</button>${cases.length ? "" : `<button type="button" class="ghost small" id="dts-del-folder">Delete folder</button>`}` : ""}
          ${cases.length ? `<button type="button" class="ghost small" id="dts-agent" data-tip="Words to paste into Claude Code, so it runs these with the studio's MCP tools">Copy for an agent</button>` : ""}</div></div>
      <div class="row dts-find"><input type="search" id="dts-q" data-nodirty placeholder="Search test cases…" aria-label="Search test cases" value="${esc(DTS.q)}">
        <label class="dts-show">Show <select id="dts-show" data-nodirty>${optionList([["all", "All"], ["fail", "Failed"], ["blocked", "Blocked"], ["stale", "Not run lately"], ["pass", "Passed"], ["yours", "Yours"]], DTS.show)}</select></label></div>
      <div id="dts-list" class="no-cap">${dtsList(at)}</div></section></div></div>`;
  dtsWire(main, at);
}
function dtsWire(main, at) {
  const relist = () => { $("#dts-list").innerHTML = dtsList(at); }, on = (q, fn) => { const b = $(q, main); if (b) b.onclick = fn; };
  $("#dts-q").oninput = (e) => { DTS.q = e.target.value.trim(); relist(); };
  $("#dts-show").onchange = (e) => { DTS.show = e.target.value; relist(); };
  $("#dts-list").addEventListener("toggle", (e) => { const f = e.target.dataset?.dtsBox; if (f) DTS.open[e.target.open ? "add" : "delete"]("box:" + f); }, true);
  // the rows and folders are links (so they open in a new tab too); here they keep their ?folder=, which the studio's own link handler drops
  main.firstElementChild.addEventListener("click", (e) => {
    const a = e.target.closest("a[data-dts-case], a[data-dts-folder]");
    if (!a || e.metaKey || e.ctrlKey || e.shiftKey || e.button) return;
    e.preventDefault(); e.stopPropagation();
    if (a.dataset.dtsCase) return dtsGo(at, a.dataset.dtsCase);
    DTS.q = ""; DTS.show = "all"; dtsGo(a.dataset.dtsFolder);
  });
  $$("[data-dts-fold]", main).forEach((b) => b.onclick = () => { const f = b.dataset.dtsFold; DTS.open[DTS.open.has(f) ? "delete" : "add"](f); dtsDraw(main); $(`[data-dts-fold="${CSS.escape(f)}"]`)?.focus(); });
  on("#dts-new", () => dtsForm({ folders: at ? [at] : [] }));
  on("#dts-agent", (e) => copyText(dtsPrompt(at), e.currentTarget));
  on("#dts-new-folder", () => dtsFolderForm("", at));
  on("#dts-rename", () => dtsFolderForm(at));
  on("#dts-del-folder", async () => { DTS.data = await dtsAsk("POST", "folders/delete", { path: at }); toast("Folder deleted"); dtsGo(at.split("/").slice(0, -1).join("/")); });
  on("#dts-gone", dtsGoneList);
}

/** ＋ New folder (inside the one that is open), or a folder's new name. */
function dtsFolderForm(from, inside = "") {
  modal(`<h2>${from ? "Rename folder" : "New folder"}</h2><label>Name</label><input name="path" maxlength="240" value="${esc(from || (inside ? inside + "/" : ""))}" placeholder="Workshop/Drawing desk" required>
    <div class="muted dts-hint">A / puts a folder inside another one.</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${from ? "Rename" : "Create folder"}</button></div>`, async (fd) => {
    const path = String(fd.get("path"));
    try { DTS.data = await dtsAsk("POST", "folders", { path, ...(from ? { from } : {}) }); } catch { return false; }
    const at = path.split(/[/›]/).map((x) => x.trim()).filter(Boolean).join("/");
    at.split("/").slice(0, -1).reduce((p, x) => { const f = p ? p + "/" + x : x; DTS.open.add(f); return f; }, "");
    dtsGo(at);
  });
}

/** The user's own deleted cases: put back, or gone for good. */
function dtsGoneList() {
  const rows = () => (DTS.data.deleted || []).map((c) => `<div class="dts-gone"><span class="grow"><b>${esc(c.name)}</b><span class="muted"> · deleted ${esc(fmtDate(c.deleted))}</span></span>
    <button type="button" class="ghost small" data-back="${esc(c.id)}">Restore</button><button type="button" class="ghost small danger" data-end="${esc(c.id)}">Delete for good</button></div>`).join("") || emptyBox("Nothing here.");
  modal(`<h2>Deleted test cases</h2><div class="dts-gone-list">${rows()}</div><div class="row window-buttons"><button value="cancel" class="ghost">Close</button></div>`, () => {}, { nodirty: true });
  $(".dts-gone-list").onclick = async (e) => {
    const b = e.target.closest("[data-back], [data-end]"); if (!b) return;
    const c = DTS.data.deleted.find((x) => x.id === (b.dataset.back || b.dataset.end));
    if (b.dataset.end && !confirm(`Delete “${c.name}” and its results for good? This can't be undone.`)) return;
    await dtsAsk("POST", `cases/${c.id}/${b.dataset.end ? "delete-for-good" : "restore"}`, {});
    await dtsLoad(); $(".dts-gone-list").innerHTML = rows(); dtsDraw($("#main"));
  };
}

ADDONS[DTS_ID] = { page: dtsPage, help: "Give a folder or one case to an AI agent with “Copy for an agent”, or follow the steps yourself and press Record a result." };
