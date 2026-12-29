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
  if (!el || DRAG || prefs.hoverTipsOff) return;   // (2026-12-18) off in Site Settings, or with the shortcut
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
    $("#main").insertAdjacentHTML("afterbegin", linkTabs(group[3].map(([p, , l, , , ic]) => [p, `${appIcon(ic, 14)} ${esc(l)}`, addr(p)]), pg, { label: c.groupLabel }));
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
    const PIC = { home: "logo", all: "all-generations", connections: "connections", catalog: "templates", library: "images" };   // the rail's pictures are the coloured round ones again (line pictures are for Save and Settings only)
  const item = (id, label, name, on, tip) => navItem(id, label, "", on, appIcon(PIC[name] || name))
    .replace("<a ", tip ? `<a data-tip="${esc(tip)}" ` : "<a ");
  // A group (Concepts, Connections, Branding, Catalog): a button that opens a small menu of its pages (js/ui/rail-flyout.js)
  const group = (key, label, name, on, tip) => item(key, label, name, on, tip)
    .replace(/^<a [^>]*?(data-tip="[^"]*")?[^>]*>/, (m, t) => `<button type="button" class="style-item ${on ? "active" : ""}" data-rail-group="${key}" aria-haspopup="menu" aria-expanded="false" ${t || ""} ${on ? 'aria-current="page"' : ""}>`).replace(/<\/a>\s*$/, "</button>");
  $("#rail-nav").innerHTML = `
    ${item("home", "Home", "home", pg === "home", "Home: what the studio does, and where to start")}
    <div class="rail-pair">
      <a href="${addr("all")}" data-nav="all" class="rail-icon-btn ${(pg === "all" || pg === "compiling") ? "active" : ""}" data-tip="Videos: everything you made, and what is being built now" aria-label="Videos" ${(pg === "all" || pg === "compiling") ? 'aria-current="page"' : ""}>${lineIcon("videos", 22)}</a>
      ${Object.entries(ADDON_PAGES).map(([id, x]) => `<a href="${addr(id)}" data-nav="${id}" class="rail-icon-btn ${pg === id ? "active" : ""}" data-tip="${esc(x.label)}: your AI helper that makes scripts and videos" aria-label="${esc(x.label)}" ${pg === id ? 'aria-current="page"' : ""}>${lineIcon("robot", 22)}</a>`).join("")}
    </div>
    <div class="rail-sep" role="separator"></div>
    ${group("concepts", "Concepts", "concepts", pg === "inbox" || pg === "ideas", "Concepts: AI scripts waiting for you, and your idea board")}
    ${group("instructions", "Prompts", "user-instructions", pg === "instructions", "Prompts: your global instructions, creation styles and guides for the AI helper")}
    ${group("branding", "Branding", "branding", pg === "library" || BRANDING_TABS.some(([k]) => k === pg), "Branding: hashtags, captions, watermarks, thumbnails")}
    ${group("connections", "Connections", "connections", CATALOG_TABS.some(([k]) => k === pg), "Connections: the sites, models and services the studio uses (video, image, audio, AI agents)")}
    ${group("library", "Library", "library", pg === "templates" && LIBRARY_TABS.includes(catTab()), "Library: your audios, pictures and videos")}`;
  // At the bottom of the rail, above Saved and Settings: a line and two plain words, Catalog and Workshop, each a page with a side column of its own.
  // (2026-12-27, owner: Catalog and Connections changed places: Connections is a picture among the others now, Catalog a word above Workshop)
  const conn = $("#rail-conn");
  const word = (id, label, href, on, tip) => `<a class="rail-cap ${on ? "active" : ""}" href="${href}" data-nav="${id}" ${on ? 'aria-current="page"' : ""} data-tip="${tip}">${label}</a>`;
  if (conn) conn.innerHTML = `<div class="rail-sep" role="separator"></div>${word("catalog", "Catalog", addr("templates", CATALOG_ALL), onCatalog(), "Catalog: templates, blocks, movements and poses")}${word("workshop", "Workshop", addr("workshop"), onWorkshop(), "Workshop: every tool you make things with, like the drawing desk and voice studio")}`;
  renderSideColumn();   // the Workshop's or the Catalog's second column
  if (typeof queueMark === "function") queueMark();   // (2026-12-29) the Videos icon's mark while a line works
  renderTopbar();
}
const PLATFORMS = () => Object.keys(PLAT);


// (2026-12-17) "Videos": All videos and Compiling are two tabs of one place (the rail has one picture for them)
const VIDEO_TABS = [["all", "All videos"], ["compiling", "Compiling"]];
function videosTabs() {
  const pg = view.page;
  if (($("#main > .sub-nav")) || !VIDEO_TABS.some(([k]) => k === pg)) return;
  $("#main").insertAdjacentHTML("afterbegin", linkTabs(VIDEO_TABS.map(([k, l]) => [k, l, addr(k), `data-nav="${k}"`]), pg, { label: "Videos" }));
}

// (2026-12-17) The top bar: the name of the page you are on (what used to be each page's heading above its tabs), and the two
// places that are not in the rail, Projects and Dashboards, as tabs.
function topbarTitle() {
  const pg = view.page, tab = (typeof catTab === "function") ? catTab() : "";
  if (pg === "home") return ["home", "Home"];
  if (pg === "workshop") return ["line:blocks", "Workshop"];
  if (pg === "all" || pg === "compiling") return ["videos", "Videos"];
  // (2026-12-20) an add-on page with sections (a tab row marked data-sections) names the one picked: "Auto-pilot · Agent Chat"
  if (ADDON_PAGES[pg]) { const sec = document.querySelector("#main nav[data-sections] [aria-selected=true]")?.textContent.trim(); return ["autopilot", ADDON_PAGES[pg].label + (sec ? " · " + sec : "")]; }
  if (pg === "inbox" || pg === "ideas") return ["concepts", "Concepts"];
  if (pg === "instructions") return ["user-instructions", "Prompts"];
  if (CATALOG_TABS.some(([k]) => k === pg)) { const c = CONN_PAGE[pg]; return ["connections", "Connections" + (c ? " · " + c.groupLabel : "")]; }
  if (pg === "library" || BRANDING_TABS.some(([k]) => k === pg)) return ["branding", "Branding"];
  if (pg === "template" || pg === "template-editor") return ["templates", "Template editor"];   // (2026-12-21) a Workshop page of its own
  if (pg === "templates") return LIBRARY_TABS.includes(tab) ? ["images", "Library"] : ["templates", "Catalog"];
  return null;
}
// The page's own heading (the first h2 near the top of the page) moves up into the bar: it is hidden in the page and named here.
function pageHeading() {
  const main = $("#main"); if (!main || view.page === "home" || view.page === "workshop" || (onCatalog() && view.reelId === CATALOG_ALL) || document.body.classList.contains("guide-mode")) return null;
  const h = main.querySelector("h2, h1");
  if (!h || h.closest("dialog, details, .home-hero")) return null;
  if (h.matches("[data-own-title]") && onToolPage()) return null;   // (2026-12-25) names one thing opened in a tool (a studio pack): the bar names the tool, so this stays
  let top = h; while (top.parentElement && top.parentElement !== main) top = top.parentElement;
  const kids = [...main.children].filter((c) => !c.matches("nav, .sub-nav"));
  if (kids.indexOf(top) > 1) return null;   // a heading further down is a section's, not the page's
  return h;
}
// (2026-12-17) without what sits inside the heading beside its name (a count, a badge, a button): "Projects", not "Projects 3"
const plainTitle = (el) => { const c = el.cloneNode(true); c.querySelectorAll(".muted, .badge, button, .help-i").forEach((x) => x.remove()); return c.textContent.replace(/^[^\p{L}\p{N}]+/u, "").replace(/\s+/g, " ").trim(); };
// One-row toolbar (2026-12-17, option 3): on these pages the filter chips, search, sort and the add button share one row, and the
// heading card (description, count) is gone: the description is behind the "?" in the top bar. Every page with a list bar gets it.
// (2026-12-17) the tag filter's button sits right after the page's search box, on every page that has both
function tagsBesideSearch() {
  const main = $("#main"); if (!main) return;
  const q = [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details")), tf = [...main.querySelectorAll(".im-filter")].find((d) => !d.closest("dialog"));
  if (q && tf && q.nextElementSibling !== tf) q.after(tf);
}
function toolbarMode(top) {
  const main = $("#main"); if (!main) return false;
  const kids = [...main.children].filter((c) => !c.matches("nav, .sub-nav, template"));
  const near = (el) => { let t = el; while (t && t.parentElement !== main) t = t.parentElement; return t && kids.indexOf(t) <= 2 && !el.closest("details, dialog"); };
  // the page's own row of controls: its list bar, else the row its search box sits in
  const bar = [...main.querySelectorAll(".list-bar, .f-q")].filter(near).map((e) => e.classList.contains("f-q") ? e.parentElement : e)[0];
  if (!bar) {   // no list controls: what is left of the heading card is just its buttons, on one row of their own (or nothing)
    if (!top || !top.classList.contains("tb-head") || top.classList.contains("tb-moved") || top.nextElementSibling?.classList.contains("tb-toolbar") || top.previousElementSibling?.classList.contains("tb-toolbar")) return !!top;
    const whole = top.offsetHeight > 130 || !!top.querySelector(".card, details, img, canvas, table, select, input, [class*=grid], [class*=list]");
    if (whole) return true;   // a card that holds the whole page (Projects): left as it is
    const btns = [...top.querySelectorAll("button, a")].filter((b) => !b.closest(".tb-moved") && !b.classList.contains("help-i"));
    // (review 2026-12-23) only hide the card once its buttons have been moved out of it. It used to be hidden either
    // way, so a heading card that is all words and no buttons disappeared with them — /addon/movement-maker and
    // /addon/prop-maker showed nothing at all, their "It's loading…" line hidden along with the card holding it.
    if (!btns.length) return true;
    const row = document.createElement("div"); row.className = "row tb-toolbar"; btns.forEach((b) => row.append(b)); top.before(row);
    top.classList.add("tb-moved");
    return true;
  }
  if (bar.classList.contains("tb-toolbar")) return true;
  if (top && top.classList.contains("tb-head") && !top.contains(bar)) {
    [...top.querySelectorAll("button, a")].filter((b) => !b.closest(".tb-moved") && !b.classList.contains("help-i")).forEach((b) => bar.append(b));   // its add / samples / folder buttons
    top.classList.add("tb-moved");
  } else if (top && top.contains(bar)) return false;   // the heading card holds the controls itself: leave it
  bar.classList.add("tb-toolbar");
  return true;
}
function renderTopbar() {
  const bar = $("#topbar"); if (!bar) return;
  const pg = view.page, t = topbarTitle(), h = pageHeading();
  let ht = h ? plainTitle(h) : "";
  if (pg === "addon" && (!ht || ht === view.reelId)) ht = ((S.addons || []).find((a) => a.id === view.reelId) || {}).name || ht;   // an add-on with no page of its own: its name, not its id
  if (onCatalog()) ht = catalogGroupNow()?.name || "Browse all";   // (2026-12-27) a Catalog page is called what the column calls it; its tab says which of them
  if (onToolPage()) ht = wsHere().name;   // (2026-12-25) a Workshop tool is called what its column and card call it
  let help = "";
  if (h) {
    h.classList.add("tb-moved");
    const hb = h.parentElement.querySelector(".help-i[data-help]");   // the "?" that sat beside the heading goes up with it (a real one: not the "?" of a ? Instructions link)
    if (hb) { help = hb.outerHTML.replace(/ tb-moved/, ""); hb.classList.add("tb-moved"); }   // (a later redraw copies it with the hiding class already on: take that off the copy, or the "?" in the bar is hidden)
    let top = h; while (top.parentElement && top.parentElement.id !== "main") top = top.parentElement;
    if (top.classList.contains("card")) top.classList.add("tb-head");   // what is left of the old heading card: plain text and buttons, no box
    // (2026-12-17) …and a heading card with nothing else left in it goes too, so no empty line hangs above the page
    if (top !== h && top.classList.contains("tb-head")) { const rest = top.cloneNode(true); rest.querySelectorAll(".tb-moved").forEach((x) => x.remove()); if (!rest.textContent.trim() && !rest.querySelector("button, a, input, select, textarea, img, svg, canvas, video")) top.classList.add("tb-moved"); }
    toolbarMode(top);
  }
  if (typeof flattenCards === "function") flattenCards();
  if (typeof filtersMenu === "function") filtersMenu();   // …and all the page's filters gather in one Filters button beside the search (ui/filters-menu.js)
  if (typeof sortMenu === "function") sortMenu();   // …and every order menu becomes a Sort button beside it
  if (typeof contentsMenu === "function") contentsMenu();   // …and a Contents button picks what the cards show (ui/card-contents.js)
  if (typeof createButtons === "function") createButtons();   // …and a page's one add button is called Create
  if (typeof urlStateSync === "function") urlStateSync();   // …and what it shows goes into the address (ui/url-state.js)
  const reel = !t && !ht && view.reelId && typeof reelOf === "function" ? reelOf(view.reelId) : null;   // a video's own page has no heading to move: its project and title name it
  if (reel) ht = ((projectOf(reel.project) || {}).name ? projectOf(reel.project).name + " · " : "") + (reel.title || "Video");
  // (2026-12-18, owner) …and its project's name there goes back to the project (the video page has no header of its own any more)
  const rp = reel && projectOf(reel.project);
  const named = rp?.name ? `<a href="/${esc(rp.id)}" class="tb-back" data-tip="Back to ${esc(rp.name)}">${esc(rp.name)}</a> · ${esc(reel.title || "Video")}` : "";
  // (2026-12-18, owner) the bar names the page you are on, the lowest level ("Captions", "Poses"), not its section; the Library and
  // Connections pages say what they hold ("Audio library"; since 2026-12-19 the area and the task: "Image generation connections",
  // "Video clipping connections", connTitle below). Page addresses do not change.
  const LIB_NAME = { audios: "Audio library", images: "Image library", videos: "Video library" };
  const cp = typeof CONN_PAGE !== "undefined" ? CONN_PAGE[pg] : null;
  const leaf = pg === "templates" && LIB_NAME[typeof catTab === "function" ? catTab() : ""] ? LIB_NAME[catTab()] : cp ? connTitle(cp) : ht;
  const label = t ? (leaf && !ADDON_PAGES[pg] && t[0] !== "home" ? leaf : ADDON_PAGES[pg] ? t[1] : t[1].split(" · ")[0]) : ht;
  if (!help && typeof pageHelpButton === "function" && (label || pageHelpText())) help = pageHelpButton();   // (2026-12-17) every page's "?" says something (ui/page-help.js)
  const onProjects = pg === "projects" || !!projectOf(pg), onDash = pg === "dashboards" || pg.startsWith("dash-");
  const tab = (id, label, on) => `<a href="${addr(id)}" data-nav="${id}" class="tb-tab ${on ? "on" : ""}" ${on ? 'aria-current="page"' : ""}>${label}</a>`;
  const html = `<div class="tb-title">${label ? (t ? (t[0] === "videos" ? lineIcon("videos", 22) : t[0] === "autopilot" ? lineIcon("robot", 22) : t[0] === "home" ? appIcon("logo", 22) : t[0].startsWith("line:") ? lineIcon(t[0].slice(5), 22) : appIcon(({ concepts: "concepts", connections: "connections", branding: "branding", images: "images", templates: "templates" })[t[0]] || t[0], 22)) + " " : "") + (named && !t ? named : esc(label)) : ""}${help}</div>
    <nav class="tb-tabs" aria-label="Projects and dashboards">${tab("projects", "Projects", onProjects)}${tab("dashboards", "Dashboards", onDash)}</nav>`;
  // (2026-12-18) draw it only when it changed: it was drawn again after every change anywhere in the page, so a click on the "?" could land
  // on a button that was just replaced (mouse down on the old one, up on the new one = no click), and the "?" seemed dead on busy pages
  if (bar.dataset.sig !== html) { bar.dataset.sig = html; bar.innerHTML = html; }
}

// (2026-12-19, owner) a Connections page's title is its area and its task: "Image generation connections", "Video clipping
// connections", "AI agent providers connections". Areas an add-on adds use their group's name without " based".
const CONN_AREA = { video: "Video", image: "Image", audio: "Audio", agents: "AI agent" };
function connTitle(cp) {
  const area = CONN_AREA[cp.group] || String(cp.groupLabel || "").replace(/ based$/i, "");
  const task = String(cp.label || "").toLowerCase();
  return [area, task, "connections"].filter(Boolean).join(" ");
}
