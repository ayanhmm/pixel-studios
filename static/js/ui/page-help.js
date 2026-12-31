// ---- The top bar's "?" on every page (2026-12-17, the owner: on many pages the "?" showed nothing). A page whose own
// heading has a "?" (help(…)) keeps that text; every other page gets the text here, so the "?" always says something.
// renderTopbar (ui/tooltips.js) asks pageHelpText() when the page's heading brought no "?" of its own.
const PAGE_HELP = {   // page → the id of its text (static/help-texts/top-bar.json)
  home: "top-bar.home",
  workshop: "top-bar.workshop",
  projects: "top-bar.projects",
  dashboards: "top-bar.dashboards",
  "dash-instagram": "top-bar.dash-instagram",
  "dash-youtube": "top-bar.dash-youtube",
  project: "top-bar.project",
  video: "top-bar.video",
  template: "top-bar.template",
};
// The help text's id for the page on screen (plain words only for an add-on with no text of its own), or "" when there is
// nothing better than the guide.
function pageHelpText() {
  const pg = view.page, plain = (h) => { const t = String(h || "").replace(/<[^>]+>/g, "").replace(/\s+/g, " ").trim(); return t.charAt(0).toUpperCase() + t.slice(1) + (/[.!?]$/.test(t) ? "" : "."); };
  const c = CONN_PAGE[pg], k = c && typeof KIND_INFO === "object" ? KIND_INFO[c.kind] : null;
  if (k) return helpEntry(k[2]) ? k[2] : plain(k[1]);   // a Connections page: its kind's text (static/help-texts/connections.json); the box links its guide itself
  if (pg === "addon") {   // (2026-12-19) an add-on's page may add its own words (ADDONS[id].help: the 3D player's, which was a line on its page)
    if (helpEntry(view.reelId + ".page")) return view.reelId + ".page";   // (2026-12-31) the add-on's own text, in its help-texts file
    // without one (or without the add-on): core's own words about it (ADDON_INFO, also shown when the add-on is missing)
    const a = ADDON_INFO[view.reelId] || (S.addons || []).find((x) => x.id === view.reelId), own = addOn(view.reelId)?.help;
    if (a?.what || own) return [a?.what ? plain(a.what) : "", own ? plain(own) : ""].filter(Boolean).join(" ");
  }
  if (pg === "template") return PAGE_HELP.template;
  if (PAGE_HELP[pg]) return PAGE_HELP[pg];
  if (reelOf(view.reelId)) return PAGE_HELP.video;
  if (projectOf(pg)) return PAGE_HELP.project;
  if (ADDON_PAGES[pg] && helpEntry(pg + ".page")) return pg + ".page";
  if (ADDON_PAGES[pg] && ADDON_INFO[pg]?.what) return plain(ADDON_INFO[pg].what);
  return "";
}
// The "?" for the top bar: the page's own, else this page's text, else a pointer to the guide (never an empty one).
const pageHelpButton = () => help(pageHelpText() || "top-bar.guide");
