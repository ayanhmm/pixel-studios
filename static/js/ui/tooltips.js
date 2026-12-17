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
    $("#main").insertAdjacentHTML("afterbegin", `<nav class="re-tabs sub-nav" aria-label="${esc(c.groupLabel)}">${group[3].map(([p, , l, , , ic]) => `<a href="${addr(p)}" class="re-tab ${p === pg ? "on" : ""}" ${p === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 14)} ${esc(l)} <span class="muted">${connSites(p).length}</span></a>`).join("")}</nav>`);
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
      <a href="${addr("inbox")}" data-nav="inbox" class="rail-icon-btn ${pg === "inbox" ? "active" : ""}" data-tip="AI Scripts: scripts your AI helper wrote, waiting for you" aria-label="AI Scripts" ${pg === "inbox" ? 'aria-current="page"' : ""}>${lineIcon("script", 22)}</a>
      <a href="${addr("ideas")}" data-nav="ideas" class="rail-icon-btn ${pg === "ideas" ? "active" : ""}" data-tip="Idea Board: keep anything for later" aria-label="Idea Board" ${pg === "ideas" ? 'aria-current="page"' : ""}>${lineIcon("bulb", 22)}</a>
    </div>
    <div class="rail-sep" role="separator"></div>
    ${group("instructions", "Instructions", "user-instructions", pg === "instructions", "User's instructions: global instructions, creation styles and guides")}
    ${group("branding", "Branding", "branding", pg === "library" || BRANDING_TABS.some(([k]) => k === pg), "Branding: hashtags, captions, watermarks, thumbnails")}
    ${group("catalog", "Catalog", "catalog", (pg === "templates" || pg === "template") && !LIBRARY_TABS.includes(catTab()), "Catalog: templates, blocks, movements and poses")}
    ${group("library", "Library", "library", (pg === "templates" || pg === "template") && LIBRARY_TABS.includes(catTab()), "Library: your audios, pictures and videos")}`;
  // (2026-12-17) Connections live at the bottom of the rail, above Saved and Settings: a line, a tiny caption, and one picture each
  const conn = $("#rail-conn");
  if (conn) conn.innerHTML = `<div class="rail-sep" role="separator"></div><div class="rail-cap">Connections</div><div class="rail-pair">${RAIL_GROUPS.connections().map((x) => `<a href="${esc(x.href)}" class="rail-icon-btn ${x.on ? "active" : ""}" data-tip="${esc(x.label)}: ${x.n} ${x.n === 1 ? "site" : "sites"}" aria-label="${esc(x.label)}" ${x.on ? 'aria-current="page"' : ""}>${lineIcon(x.ic.slice(5), 22)}</a>`).join("")}</div>`;
  renderTopbar();
}
const PLATFORMS = () => Object.keys(PLAT);


// (2026-12-17) "Videos": All videos and Compiling are two tabs of one page (the rail has one button for them)
function videosTabs() {
  const pg = view.page;
  if (($("#main > .sub-nav")) || (pg !== "all" && pg !== "compiling")) return;
  $("#main").insertAdjacentHTML("afterbegin", `<nav class="re-tabs sub-nav" aria-label="Videos">
    <a href="${addr("all")}" class="re-tab ${pg === "all" ? "on" : ""}" ${pg === "all" ? 'aria-current="page"' : ""}>All videos</a>
    <a href="${addr("compiling")}" class="re-tab ${pg === "compiling" ? "on" : ""}" ${pg === "compiling" ? 'aria-current="page"' : ""}>Compiling</a></nav>`);
}

// (2026-12-17) The top bar: the name of the page you are on (what used to be each page's heading above its tabs), and the two
// places that are not in the rail, Projects and Dashboards, as tabs.
function topbarTitle() {
  const pg = view.page, tab = (typeof catTab === "function") ? catTab() : "";
  if (pg === "home") return ["home", "Home"];
  if (pg === "all" || pg === "compiling") return ["videos", "Videos"];
  if (ADDON_PAGES[pg]) return ["autopilot", ADDON_PAGES[pg].label];
  if (pg === "inbox") return ["line:script", "AI Scripts"];
  if (pg === "ideas") return ["line:bulb", "Idea Board"];
  if (pg === "instructions") return ["user-instructions", "Instructions"];
  if (CATALOG_TABS.some(([k]) => k === pg)) { const c = CONN_PAGE[pg]; return ["connections", "Connections" + (c ? " · " + c.groupLabel : "")]; }
  if (pg === "library" || BRANDING_TABS.some(([k]) => k === pg)) return ["branding", "Branding"];
  if (pg === "templates" || pg === "template") return LIBRARY_TABS.includes(tab) ? ["images", "Library"] : ["templates", "Catalog"];
  return null;
}
// The page's own heading (the first h2 near the top of the page) moves up into the bar: it is hidden in the page and named here.
function pageHeading() {
  const main = $("#main"); if (!main || view.page === "home" || document.body.classList.contains("guide-mode")) return null;
  const h = main.querySelector("h2, h1");
  if (!h || h.closest("dialog, details, .home-hero")) return null;
  let top = h; while (top.parentElement && top.parentElement !== main) top = top.parentElement;
  const kids = [...main.children].filter((c) => !c.matches("nav, .sub-nav"));
  if (kids.indexOf(top) > 1) return null;   // a heading further down is a section's, not the page's
  return h;
}
// (2026-12-17) without what sits inside the heading beside its name (a count, a badge, a button): "Projects", not "Projects 3"
const plainTitle = (el) => { const c = el.cloneNode(true); c.querySelectorAll(".muted, .badge, button, .help-i").forEach((x) => x.remove()); return c.textContent.replace(/^[^\p{L}\p{N}]+/u, "").replace(/\s+/g, " ").trim(); };
// (2026-12-17) Every page opens with an info card: an (i), the page's one-sentence description, and on the right whatever is left of
// its old heading card (a count, its add button). The description is the page's own sentence when it has one (that element is
// moved into the card), else the first sentence of its "?". A heading card that holds the whole page (Projects) keeps its content
// and gets the info card as a separate card above it.
function infoCard(top, hb) {
  const main = $("#main"); if (!main || main.querySelector(":scope > .tb-info, .tb-head > .tb-sub")) return;
  const cands = top && top.classList.contains("tb-head") ? [...top.querySelectorAll("p, .muted, .sub")].filter((e) => { const n = e.textContent.replace(/\s+/g, " ").trim().length; return n > 10 && n < 1200 && !e.closest(".tb-moved") && !e.querySelector("button, input, select, textarea, .card"); }) : [];
  const own = cands.filter((e) => e.textContent.trim().length > 25).sort((x, y) => y.textContent.length - x.textContent.length)[0] || null;
  const others = cands.filter((e) => e !== own && !own?.contains(e) && !e.contains(own) && (e.textContent.trim().length > 25 || !e.closest(".row"))).length;   // more text in the card than its description: it is not just a heading line
  const first = ((hb && hb.getAttribute("data-help")) || (typeof pageHelpText === "function" ? pageHelpText() : "")).split(/(?<=[.!?])\s/)[0];
  if (!own && !first) return;
  const sub = own || document.createElement("span");
  if (!own) sub.textContent = first;
  sub.classList.add("tb-sub");
  const whole = !top || others > 0 || top.offsetHeight > 130 || !!top.querySelector(".card, details, img, canvas, table, select, input, [class*=grid], [class*=list]");   // a card that holds the whole page, or no card at all
  if (top && !whole && top.classList.contains("tb-head") && !top.classList.contains("tb-moved")) { top.prepend(sub); return; }
  const card = document.createElement("div"); card.className = "card tb-head tb-info"; card.append(sub);
  const before = top && top.classList.contains("tb-head") ? top : [...main.children].find((c) => c.offsetHeight > 0 && !c.matches("nav, .sub-nav, template"));
  before ? main.insertBefore(card, before) : main.prepend(card);
}
function renderTopbar() {
  const bar = $("#topbar"); if (!bar) return;
  const pg = view.page, t = topbarTitle(), h = pageHeading();
  let ht = h ? plainTitle(h) : "";
  if (pg === "addon" && (!ht || ht === view.reelId)) ht = ((S.addons || []).find((a) => a.id === view.reelId) || {}).name || ht;   // an add-on with no page of its own: its name, not its id
  let help = "";
  if (h) {
    h.classList.add("tb-moved");
    const hb = h.parentElement.querySelector(".help-i[data-help]");   // the "?" that sat beside the heading goes up with it (a real one: not the "?" of a ? Instructions link)
    if (hb) { help = hb.outerHTML; hb.classList.add("tb-moved"); }
    let top = h; while (top.parentElement && top.parentElement.id !== "main") top = top.parentElement;
    if (top.classList.contains("card")) top.classList.add("tb-head");   // what is left of the old heading card: plain text and buttons, no box
    // (2026-12-17) …and a heading card with nothing else left in it goes too, so no empty line hangs above the page
    if (top !== h && top.classList.contains("tb-head")) { const rest = top.cloneNode(true); rest.querySelectorAll(".tb-moved").forEach((x) => x.remove()); if (!rest.textContent.trim() && !rest.querySelector("button, a, input, select, textarea, img, svg, canvas, video")) top.classList.add("tb-moved"); }
    infoCard(top, hb);
  } else if (view.page !== "home" && !document.body.classList.contains("guide-mode") && !(view.reelId && typeof reelOf === "function" && reelOf(view.reelId))) {
    infoCard(null, null);   // a page with no heading card at all still gets its description card
  }
  const reel = !t && !ht && view.reelId && typeof reelOf === "function" ? reelOf(view.reelId) : null;   // a video's own page has no heading to move: its project and title name it
  if (reel) ht = ((projectOf(reel.project) || {}).name ? projectOf(reel.project).name + " · " : "") + (reel.title || "Video");
  const label = t ? (ht && t[0] !== "connections" && ht !== t[1] && !t[1].includes(ht) ? t[1] + " · " + ht : t[1]) : ht;
  if (!help && typeof pageHelpButton === "function" && (label || pageHelpText())) help = pageHelpButton();   // (2026-12-17) every page's "?" says something (ui/page-help.js)
  const onProjects = pg === "projects" || !!projectOf(pg), onDash = pg === "dashboards" || pg.startsWith("dash-");
  const tab = (id, label, on) => `<a href="${addr(id)}" data-nav="${id}" class="tb-tab ${on ? "on" : ""}" ${on ? 'aria-current="page"' : ""}>${label}</a>`;
  bar.innerHTML = `<div class="tb-title">${label ? (t ? (t[0] === "videos" ? lineIcon("videos", 22) : t[0] === "autopilot" ? lineIcon("robot", 22) : t[0] === "home" ? appIcon("logo", 22) : t[0].startsWith("line:") ? lineIcon(t[0].slice(5), 22) : appIcon(({ concepts: "concepts", connections: "catalog", branding: "branding", images: "images", templates: "templates" })[t[0]] || t[0], 22)) + " " : "") + esc(label) : ""}${help}</div>
    <nav class="tb-tabs" aria-label="Projects and dashboards">${tab("projects", "Projects", onProjects)}${tab("dashboards", "Dashboards", onDash)}</nav>`;
}
