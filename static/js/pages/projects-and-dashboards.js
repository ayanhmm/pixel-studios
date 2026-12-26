// ------------------------------------------------------------ Projects and Dashboards: a page each (2026-12-17)
// They used to drop open in the left menu. Now the menu has one entry for each, and the page shows what was in the drop-down:
// the projects (with their folders, to drag around) and the dashboards (Instagram, YouTube).

function renderProjectsPage() {
  if (DRAG) { renderSidebar.pending = true; return; }   // never redraw under a drag (the drag's end redraws)
  const searching = !!(SEARCH.projects || "").trim(), found = searching ? S.projects.filter((p) => matches("projects", [p.name, p.description, folderOf(p) ? folderName(folderOf(p)) : ""].join(" "))) : [];
  // (2026-12-18, owner: Projects and Dashboards still had the old look) the page's name is in the top bar and its description behind the
  // top bar's "?" (ui/page-help.js); one row of controls: the search, then Create and the New folder icon button at its right end
  $("#main").innerHTML = `<h2 class="row" style="gap:8px">${appIcon("projects", 28)} Projects</h2>
    <div class="row tb-toolbar proj-bar">${searchBox("projects", "Search projects…")}<span class="muted tb-count" ${searching ? "" : `data-tip="${S.projects.length} project${S.projects.length === 1 ? "" : "s"}"`}>${resultsCount(searching ? found.length : S.projects.length)}</span><span class="grow"></span>
      <button type="button" id="new-project" data-tip="New project">+ New project</button>
      <button type="button" class="ghost icon-btn" id="new-folder" data-tip="New folder (at the top level or inside another)" aria-label="New folder">${ICON.folderPlus}</button>
      <button type="button" class="ghost icon-btn" id="rename-folder" data-tip="Rename a folder" aria-label="Rename a folder">${ICON.folderPen}</button>
      <button type="button" class="ghost icon-btn" id="delete-folder" data-tip="Delete a folder (what's in it moves up a level)" aria-label="Delete a folder">${ICON.folderX}</button></div>
    <div class="card proj-list">${searching ? (found.length ? `<div class="proj-tree pj-cards"><div class="pj-grid">${found.map((p) => projectCard(p, "")).join("")}</div></div>` : `<div class="empty">No project matches.</div>`)
      : S.projects.length || (S.folders || []).length ? `<div class="proj-tree pj-cards">${projectTree("", true)}</div>`
      : `<div class="empty">No projects yet. Press <b>Create</b> to make the first.</div>`}</div>`;
  wireSearch("projects", renderProjectsPage);
  $("#new-project").onclick = () => editProject(null);
  $("#new-folder").onclick = () => folderDialog();
  // (2026-12-21, owner) Rename and Delete sit beside New folder; the folders' own rows have no buttons any more
  $("#rename-folder").onclick = () => folderPickDialog("rename");
  $("#delete-folder").onclick = () => folderPickDialog("delete");
  $$(".pj-cards .side-folder > summary").forEach((sm) => sm.addEventListener("click", (e) => e.preventDefault()));   // the folders' headings stay open (a heading, not a drop-down)
  $$(".side-folder").forEach((d) => d.addEventListener("toggle", () => {
    const key = "folder:" + d.dataset.folder;
    if (!!SIDE_OPEN[key] === d.open) return;   // the first draw, not a click
    SIDE_OPEN[key] = d.open;
  }));
}

function renderDashboardsPage() {
  // (2026-12-18, owner) the new look: name in the top bar, description behind its "?", the dashboards as a grid of cards
  $("#main").innerHTML = `<h2 class="row" style="gap:8px">${appIcon("dashboards", 28)} Dashboards</h2>
    <div class="dash-cards">${PLATFORMS().map((p) => `<a class="dash-card" href="${esc(addr("dash-" + p))}" data-nav="${esc("dash-" + p)}">
        ${platformIcon(p, 40)}<div><b>${esc(PLAT[p].name)}</b><div class="muted" style="font-size:var(--size-small)">${esc(platformPage(p) ? String(publishing().meta(p) || "") : "Publishing isn't connected")}</div></div></a>`).join("")}</div>`;
}
