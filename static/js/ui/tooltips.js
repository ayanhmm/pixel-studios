// ---- hover labels: anything with data-tip shows it in a small label after a moment (icon-only buttons, long names)
const TIP = document.createElement("div");
TIP.id = "tip"; TIP.setAttribute("role", "tooltip");
document.body.append(TIP);
let tipFor = null;
function hideTip() { clearTimeout(TIP.t); TIP.classList.remove("show"); tipFor = null; }
document.addEventListener("mouseover", (e) => {
  const el = e.target.closest?.("[data-tip]");
  if (el === tipFor) return;
  hideTip();
  if (!el || DRAG) return;
  tipFor = el;
  TIP.t = setTimeout(() => {
    if (!el.isConnected) return;
    TIP.textContent = el.dataset.tip;
    onTop(TIP);   // over an open pop-up too
    TIP.classList.add("show");
    const b = el.getBoundingClientRect(), w = TIP.offsetWidth, h = TIP.offsetHeight;
    const below = b.bottom + 8 + h < innerHeight;
    TIP.style.left = Math.max(6, Math.min(innerWidth - w - 6, b.left + b.width / 2 - w / 2)) + "px";
    TIP.style.top = (below ? b.bottom + 8 : b.top - h - 8) + "px";
  }, 280);
});
document.addEventListener("mouseout", (e) => { if (tipFor && !tipFor.contains(e.relatedTarget)) hideTip(); });
document.addEventListener("pointerdown", hideTip, true);
addEventListener("scroll", hideTip, true);

// Pages that share one entry in the left menu, with a menu along the top to switch between them.
const CATALOG_TABS = Object.entries(CONN_PAGE).map(([pg, x]) => [pg, `${x.groupLabel}: ${x.label}`, x.icon, () => connSites(pg).length]);
// The sites of a Connections page: its kind, and for scorers and removers its medium (local models count as sites).
const connSites = (pg) => { const c = CONN_PAGE[pg]; if (c?.list) return c.list() || []; return c ? sitesOfKind(c.kind).filter((x) => !c.medium || siteMedia(x).includes(c.medium)) : []; };
// The Connections page a site (or a local model's role) is shown on.
function connPageOf(x) {
  const k = siteKind(x), m = ["scoring", "background-removal"].includes(k) ? siteMedia(x)[0] : "";
  return Object.keys(CONN_PAGE).find((pg) => CONN_PAGE[pg].kind === k && CONN_PAGE[pg].medium === m) || "sites";
}
const BRANDING_TABS = [["hashtags", "Hashtags", "hashtags", () => (S.library || []).filter((x) => x.kind === "hashtags").length], ["captions", "Captions", "caption-library", () => (S.library || []).filter((x) => x.kind === "caption").length],
  ["watermarks", "Watermarks", "watermarks", () => marksList().length], ["thumbnails", "Thumbnails", "thumbnails", () => addOn("cover-maker")?.count?.() || 0]];
const CONCEPT_TABS = [["inbox", "AI Scripts", "script-inbox", () => agentsOn() ? addOn("agent-autopilot")?.waiting() || S.config?.agent_scripts || 0 : 0], ["ideas", "Idea Board", "idea-board", () => (S.ideas || []).length],
  ["instructions", "User's instructions", "user-instructions", () => agentsOn() ? (S.instructions || []).filter((x) => x.enabled && !x.project).length : 0]];
// The menu at the top of a Connections or Concepts page (put first in #main; the page remembers which one you were on).
function pageTabs() {
  const pg = view.page === "library" ? "hashtags" : view.page;
  const set = CATALOG_TABS.some(([k]) => k === view.page) ? ["catalog", "Connections", CATALOG_TABS] : CONCEPT_TABS.some(([k]) => k === view.page) ? ["concept", "Concepts", CONCEPT_TABS]
    : BRANDING_TABS.some(([k]) => k === pg) && !view.reelId ? ["branding", "Branding", BRANDING_TABS] : null;
  if (!set || $("#main > .page-tabs")) return;
  const [key, title, tabs] = set;
  prefs[key + "Page"] = pg; savePrefs();
  if (key === "catalog") {   // Connections: the three groups, then the sections of this one as sub-tabs
    const c = CONN_PAGE[pg], group = CONN_GROUPS.find(([g]) => g === c.group);
    const groupN = (subs) => subs.reduce((n, [p]) => n + connSites(p).length, 0);
    $("#main").insertAdjacentHTML("afterbegin", `<nav class="page-tabs" aria-label="Connections"><span class="pt-title">${appIcon("catalog", 22)} Connections</span>
      ${CONN_GROUPS.map(([g, gl, gic, subs]) => { const first = subs.find(([p]) => p === prefs["conn_" + g]) || subs[0]; return `<a href="${addr(first[0])}" class="pt-tab ${g === c.group ? "on" : ""}" ${g === c.group ? 'aria-current="page"' : ""}>${appIcon(gic, 18)} ${esc(gl)} <span class="pt-n">${groupN(subs)}</span></a>`; }).join("")}</nav>
      <nav class="re-tabs sub-nav" aria-label="${esc(c.groupLabel)}">${group[3].map(([p, , l, , , ic]) => `<a href="${addr(p)}" class="re-tab ${p === pg ? "on" : ""}" ${p === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 14)} ${esc(l)} <span class="muted">${connSites(p).length}</span></a>`).join("")}</nav>`);
    prefs["conn_" + c.group] = pg; savePrefs();
    return;
  }
  $("#main").insertAdjacentHTML("afterbegin", `<nav class="page-tabs" aria-label="${esc(title)}"><span class="pt-title">${appIcon({ catalog: "catalog", concept: "concepts", branding: "branding" }[key], 22)} ${esc(title)}</span>
    ${tabs.map(([k, l, ic, n]) => `<a href="${addr(k)}" class="pt-tab ${k === pg ? "on" : ""}" ${k === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 18)} ${esc(l)} <span class="pt-n">${n()}</span></a>`).join("")}</nav>`);
}
function renderSidebar() {
  if (DRAG) { renderSidebar.pending = true; return; }   // never redraw under a drag
  const posted = S.reels.filter(postedAnywhere).length;
  const pg = view.page;
  $("#sidebar").innerHTML = `
    ${navItem("home", "Home", "start here", pg === "home", appIcon("logo"))}
    ${navItem("all", "All generations", `${S.reels.length} videos · ${posted} posted`, pg === "all", appIcon("all-generations"))}
    ${navItem("compiling", "Compiling", "", pg === "compiling", appIcon("compiling"))}
    ${Object.entries(ADDON_PAGES).map(([id, x]) => navItem(id, x.label, "", pg === id, appIcon(x.icon))).join("")}
    ${sideGroup("resources", "Resources", agentsOn() && S.config?.agent_scripts ? `${S.config.agent_scripts} to review` : "",
      navItem(CONCEPT_TABS.some(([k]) => k === prefs.conceptPage) ? prefs.conceptPage : "inbox", "Concepts", `${agentsOn() && S.config?.agent_scripts ? `${S.config.agent_scripts} AI scripts to review` : "AI scripts"} · ${(S.ideas || []).length} ideas`, CONCEPT_TABS.some(([k]) => k === pg), appIcon("concepts"))
        + navItem(CATALOG_TABS.some(([k]) => k === prefs.catalogPage) ? prefs.catalogPage : "sites", "Connections", `${S.sites.length} sites · ${(S.audio || []).length} sounds · ${(S.images || []).length} pictures`, CATALOG_TABS.some(([k]) => k === pg), appIcon("catalog"))
        + navItem(BRANDING_TABS.some(([k]) => k === prefs.brandingPage) ? prefs.brandingPage : "hashtags", "Branding", `${(S.library || []).filter((x) => x.kind === "hashtags").length} hashtag sets · ${(S.library || []).filter((x) => x.kind === "caption").length} captions · ${marksList().length} watermarks`, pg === "library" || BRANDING_TABS.some(([k]) => k === pg), appIcon("branding"))
        + navItem("templates", "Catalog", `${TPL().templates.length} templates · ${TPL().blocks.length} blocks`, pg === "templates" || pg === "template", appIcon("templates")),
      ["ideas", "library", "hashtags", "captions", "inbox", "watermarks", "thumbnails", "templates", "template", ...CATALOG_TABS.map(([k]) => k)].includes(pg))}
    ${sideGroup("projects", "Projects", S.projects.length, projectTree(pg)
        + `<div class="side-actions"><button type="button" class="ghost icon-btn" id="new-project" data-tip="New project" aria-label="New project">${ICON.plus}</button>`
        + `<button type="button" class="ghost icon-btn" id="new-folder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button>`
        + `<span class="side-hint">drag to reorder</span></div>`,
      !!projectOf(pg))}
    ${sideGroup("dashboards", "Dashboards", publishing()?.toPost() || "",
      PLATFORMS().map((p) => navItem("dash-" + p, PLAT[p].name, platformPage(p) ? publishing().meta(p) : "", pg === "dash-" + p, platformIcon(p, 26))).join(""), pg.startsWith("dash-"))}
`;
  $$("[data-nav]").forEach((el) => el.onclick = () => go(el.dataset.nav));
  $("#new-project").onclick = () => editProject(null);
  $("#new-folder").onclick = () => folderDialog();
  $$("[data-folder-rename], [data-folder-remove], [data-folder-sub]").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();   // don't open or close the folder
    const name = b.closest(".side-folder").dataset.folder;
    if (b.hasAttribute("data-folder-rename")) folderDialog(name); else if (b.hasAttribute("data-folder-sub")) folderDialog("", name); else removeFolder(name);
  });
  $$(".side-folder").forEach((d) => d.addEventListener("toggle", () => {
    const key = "folder:" + d.dataset.folder;
    if (!!SIDE_OPEN[key] === d.open) return;
    SIDE_OPEN[key] = d.open;
    renderSidebar();
  }));
  $$(".side-group").forEach((d) => d.addEventListener("toggle", () => {
    const open = d.open;
    if (!!SIDE_OPEN[d.dataset.group] === open) return;   // the initial render, not a click
    SIDE_OPEN[d.dataset.group] = open;
    renderSidebar();   // update the "you are here" dot
  }));
}
const PLATFORMS = () => Object.keys(PLAT);

