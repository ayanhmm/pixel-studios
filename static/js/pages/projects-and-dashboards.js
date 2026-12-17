// ------------------------------------------------------------ Projects and Dashboards: a page each (2026-12-17)
// They used to drop open in the left menu. Now the menu has one entry for each, and the page shows what was in the drop-down:
// the projects (with their folders, to drag around) and the dashboards (Instagram, YouTube).

function renderProjectsPage() {
  if (DRAG) { renderSidebar.pending = true; return; }   // never redraw under a drag (the drag's end redraws)
  const searching = !!(SEARCH.projects || "").trim(), found = searching ? S.projects.filter((p) => matches("projects", [p.name, p.description, folderOf(p) ? folderName(folderOf(p)) : ""].join(" "))) : [];
  $("#main").innerHTML = `<div class="card">
    <div class="row between"><h2 class="row" style="gap:8px">${appIcon("projects", 28)} Projects <span class="muted" style="font-size:13px;font-weight:400">${S.projects.length}</span></h2>
      <div class="row" style="gap:6px"><button type="button" id="new-project">+ New project</button>
        <button type="button" class="ghost" id="new-folder">${ICON.folderPlus} New folder</button></div></div>
    <p class="muted" style="margin:6px 0 10px">Click a project to open it. Drag a project to put it in order or into a folder, and a folder to move it.</p>
    <div class="row" style="gap:8px;margin:0 0 10px">${searchBox("projects", "Search projects…")}</div>
    ${searching ? (found.length ? `<div class="proj-tree">${found.map((p) => projectItem(p, "")).join("")}</div>` : `<div class="empty">No project matches.</div>`)
      : S.projects.length || (S.folders || []).length ? `<div class="proj-tree">${projectTree("")}</div>`
      : `<div class="empty">No projects yet. Press <b>+ New project</b> to make the first.</div>`}
  </div>`;
  wireSearch("projects", renderProjectsPage);
  $("#new-project").onclick = () => editProject(null);
  $("#new-folder").onclick = () => folderDialog();
  $$("[data-folder-rename], [data-folder-remove], [data-folder-sub]").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();   // don't open or close the folder
    const name = b.closest(".side-folder").dataset.folder;
    if (b.hasAttribute("data-folder-rename")) folderDialog(name); else if (b.hasAttribute("data-folder-sub")) folderDialog("", name); else removeFolder(name);
  });
  $$(".side-folder").forEach((d) => d.addEventListener("toggle", () => {
    const key = "folder:" + d.dataset.folder;
    if (!!SIDE_OPEN[key] === d.open) return;   // the first draw, not a click
    SIDE_OPEN[key] = d.open;
  }));
}

function renderDashboardsPage() {
  $("#main").innerHTML = `<div class="card"><h2 class="row" style="gap:8px">${appIcon("dashboards", 28)} Dashboards</h2>
    <p class="muted" style="margin:6px 0 10px">Where your finished videos are posted: your accounts, what was posted and how it is doing.</p>
    <div class="dash-cards">${PLATFORMS().map((p) => `<a class="dash-card" href="${esc(addr("dash-" + p))}" data-nav="${esc("dash-" + p)}">
        ${platformIcon(p, 40)}<div><b>${esc(PLAT[p].name)}</b><div class="muted" style="font-size:12px">${esc(platformPage(p) ? String(publishing().meta(p) || "") : "Publishing isn't connected")}</div></div></a>`).join("")}</div>
  </div>`;
}
