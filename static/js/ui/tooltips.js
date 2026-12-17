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
  if (!set || $("#main > .sub-nav")) return;
  const [key, title, tabs] = set;
  prefs[key + "Page"] = pg; savePrefs();
  if (key === "catalog") {   // Connections: the three groups, then the sections of this one as sub-tabs
    const c = CONN_PAGE[pg], group = CONN_GROUPS.find(([g]) => g === c.group);
    const groupN = (subs) => subs.reduce((n, [p]) => n + connSites(p).length, 0);
    $("#main").insertAdjacentHTML("afterbegin", `<div class="group-head">${appIcon("connections", 22)} Connections <span class="muted">· ${esc(c.groupLabel)}</span></div><nav class="re-tabs sub-nav" aria-label="${esc(c.groupLabel)}">${group[3].map(([p, , l, , , ic]) => `<a href="${addr(p)}" class="re-tab ${p === pg ? "on" : ""}" ${p === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 14)} ${esc(l)} <span class="muted">${connSites(p).length}</span></a>`).join("")}</nav>`);
    prefs["conn_" + c.group] = pg; savePrefs();
    return;
  }
  // (2026-12-17) no row of tabs here: the rail's Concepts / Branding menu lists these pages (js/ui/rail-flyout.js)
}
// The left menu (2026-12-17): a narrow rail, each entry a picture above its name. The four "resources" are entries of their own;
// the projects and the dashboards have a page each (Projects, Dashboards) instead of dropping open here. Saved, Settings and the
// build queue sit at the bottom of the rail (index.html), where the top bar used to be.
function renderSidebar() {
  if (DRAG) { renderSidebar.pending = true; return; }   // never redraw under a drag
  const pg = view.page;
  const first = (tabs, pref, dflt) => tabs.some(([k]) => k === pref) ? pref : dflt;   // the page of a group you were last on
    const PIC = { home: "logo", all: "all-generations", connections: "catalog", catalog: "templates", library: "images" };   // the rail's pictures are the coloured round ones again (line pictures are for Save and Settings only)
  const item = (id, label, name, on, tip) => navItem(id, label, "", on, appIcon(PIC[name] || name))
    .replace("<a ", tip ? `<a data-tip="${esc(tip)}" ` : "<a ");
  // A group (Concepts, Connections, Branding, Catalog): a button that opens a small menu of its pages (js/ui/rail-flyout.js)
  const group = (key, label, name, on, tip) => item(key, label, name, on, tip)
    .replace(/^<a [^>]*?(data-tip="[^"]*")?[^>]*>/, (m, t) => `<button type="button" class="style-item ${on ? "active" : ""}" data-rail-group="${key}" aria-haspopup="menu" aria-expanded="false" ${t || ""} ${on ? 'aria-current="page"' : ""}>`).replace(/<\/a>\s*$/, "</button>");
  $("#rail-nav").innerHTML = `
    ${item("home", "Home", "home", pg === "home", "Home: what the studio does, and where to start")}
    <div class="rail-pair">
      <a href="${addr("all")}" data-nav="all" class="rail-icon-btn ${pg === "all" || pg === "compiling" ? "active" : ""}" data-tip="Videos: everything you made, and what is being built now" aria-label="Videos" ${pg === "all" || pg === "compiling" ? 'aria-current="page"' : ""}>${lineIcon("videos", 22)}</a>
      ${Object.entries(ADDON_PAGES).map(([id, x]) => `<a href="${addr(id)}" data-nav="${id}" class="rail-icon-btn ${pg === id ? "active" : ""}" data-tip="${esc(x.label)}: your AI helper that makes scripts and videos" aria-label="${esc(x.label)}" ${pg === id ? 'aria-current="page"' : ""}>${lineIcon("robot", 22)}</a>`).join("")}
    </div>
    <div class="rail-sep" role="separator"></div>
    ${group("concepts", "Concepts", "concepts", CONCEPT_TABS.some(([k]) => k === pg), "Concepts: AI scripts, the idea board, your instructions")}
    ${group("connections", "Connections", "connections", CATALOG_TABS.some(([k]) => k === pg), "Connections: the sites, models and services the studio uses")}
    ${group("branding", "Branding", "branding", pg === "library" || BRANDING_TABS.some(([k]) => k === pg), "Branding: hashtags, captions, watermarks, thumbnails")}
    ${group("catalog", "Catalog", "catalog", (pg === "templates" || pg === "template") && !LIBRARY_TABS.includes(catTab()), "Catalog: templates, blocks, movements and poses")}
    ${group("library", "Library", "library", (pg === "templates" || pg === "template") && LIBRARY_TABS.includes(catTab()), "Library: your audios, pictures and videos")}
    <div class="rail-sep" role="separator"></div>
    ${item("projects", "Projects", "projects", pg === "projects" || !!projectOf(pg), "Projects: your projects and folders")}
    ${item("dashboards", "Dashboards", "dashboards", pg === "dashboards" || pg.startsWith("dash-"), "Dashboards: Instagram and YouTube")}`;
}
const PLATFORMS = () => Object.keys(PLAT);


// (2026-12-17) "Videos": All videos and Compiling are two tabs of one page (the rail has one button for them)
function videosTabs() {
  const pg = view.page;
  if (($("#main > .group-head")) || (pg !== "all" && pg !== "compiling")) return;
  $("#main").insertAdjacentHTML("afterbegin", `<div class="group-head">${lineIcon("all", 22)} Videos</div><nav class="re-tabs sub-nav" aria-label="Videos">
    <a href="${addr("all")}" class="re-tab ${pg === "all" ? "on" : ""}" ${pg === "all" ? 'aria-current="page"' : ""}>All videos</a>
    <a href="${addr("compiling")}" class="re-tab ${pg === "compiling" ? "on" : ""}" ${pg === "compiling" ? 'aria-current="page"' : ""}>Compiling</a></nav>`);
}
