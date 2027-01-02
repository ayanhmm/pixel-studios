// ------------------------------------------------------------ The Catalog's pages: the one list, and its side column (2026-12-27)
// (owner: "the catalog page, let's turn it into the workshop style … a second collapsible side menu", with every page named as in the
// template editor, and every category a page of its own) The word Catalog at the bottom of the left menu, above Workshop, opens Browse all, and on every Catalog
// page the second side column (#sub-rail, drawn by ui/workshop-menu.js's sideColumn) lists the groups below. The Library keeps its own menu. ⌘K reads the same list (RAIL_GROUPS.catalog, ui/rail-flyout.js).
// A page: {id (its address after /catalog/, "" for Templates), name, pic (a line icon)}. An add-on's tab with several pages gives them
// itself: pages() → [[id, name, line icon]] (/catalog/<tab>/<id>).
// (2027-01-02, the owner: "one list per menu … what an entry opens stays in code, by id") The sections, the groups in order (name,
// picture, the line on its card) and each group's pages are configs/lists/menu-catalog.json. Here stays what comes from code: a block
// kind's name (kindName, as the template editor names it), an add-on tab's own name and pages, and the two groups whose pages an
// add-on gives (CATALOG_GROUP_PAGES). An add-on's tab the list doesn't place is a group of its own under More.
const catalogTabPages = (key, tab) => (tab?.pages?.() || []).map(([id, name, pic]) => ({ id: `${key}/${id}`, name, pic: pic || tab.line || "effects" }));
const CATALOG_GROUP_PAGES = {
  overlays: (pages) => ADDONS["explainer-blocks"]?.pages ? catalogTabPages("explainers", ADDONS["explainer-blocks"]) : pages,   // the add-on's own pages, else its one page
  "motion-effects": (pages) => pages.length ? [...pages, ...catalogTabPages("motion-effects", TPL_ADDON_TABS["motion-effects"])] : [],   // All effects, then each effect (the add-on names them)
};
const catalogList = () => { const m = LISTS_NOW()["menu-catalog"]; return m && typeof m === "object" ? m : {}; };
/** A page of the list as the column and the tabs show it, or null when it can't show (an add-on tab that isn't installed). */
function catalogPage(p) {
  if (!p) return null;
  if (p.add_on_tab) { const t = TPL_ADDON_TABS[p.id]; return t ? { id: p.id, name: t.label, pic: t.line || "effects" } : null; }
  if (p.needs_tab && !TPL_ADDON_TABS[p.needs_tab]) return null;
  return { id: typeof p.address === "string" ? p.address : p.id, name: p.block_kind ? p.name || kindName(p.id) : p.name, pic: p.picture };
}
/** A block kind's Catalog page: its id, name and picture (the Catalog's own page of that kind shows them). */
const catalogKind = (k) => catalogPage((catalogList().pages || []).find((p) => p && p.id === k && p.block_kind)) || { id: k, name: kindName(k), pic: undefined };
// (2026-12-27, owner: "single pages from the left tab and then upper tabs inside them") The column's entries are these groups; the pages of
// one are the row of tabs at its top (catalogTabs), and Browse all is the page with every group as a card, as the Workshop's All tools.
// A group: {section, id, name, pic, say (one plain line for its card), pages}.
const CATALOG_ALL = "browse-all";
function catalogGroups() {
  const m = catalogList(), sections = Object.fromEntries(menuPlace(m.sections).map((x) => [x.id, x.name]));
  const pages = Object.fromEntries((Array.isArray(m.pages) ? m.pages : []).filter((p) => p && typeof p.id === "string").map((p) => [p.id, p]));
  const placed = new Set((Array.isArray(m.pages) ? m.pages : []).flatMap((p) => p?.add_on_tab ? [p.id] : p?.needs_tab ? [p.needs_tab] : []));
  const more = sections.more || "More";
  const listed = menuPlace(m.groups).map((g) => {   // (2026-12-27, owner: "divide it into sections, similar to how we have in workshop")
    const own = (Array.isArray(g.pages) ? g.pages : []).map((id) => catalogPage(pages[id])).filter(Boolean);
    return { section: sections[g.section] || more, id: g.id, name: g.name, pic: g.picture, say: g.about || "", pages: CATALOG_GROUP_PAGES[g.id] ? CATALOG_GROUP_PAGES[g.id](own) : own };
  });
  // another add-on's tab: a group of its own
  const others = Object.entries(TPL_ADDON_TABS).filter(([k]) => !placed.has(k)).map(([k, x]) => ({ section: more, id: k, name: x.label, pic: x.line || "effects", say: x.say || "",
    pages: x.pages ? catalogTabPages(k, x) : [{ id: k, name: x.label, pic: x.line || "effects" }] }));
  return listed.concat(others).filter((g) => g.pages.length);
}
/** [[a section, its groups]], in order. */
const catalogSections = (groups = catalogGroups()) => [...new Set(groups.map((g) => g.section))].map((name) => [name, groups.filter((g) => g.section === name)]);
const catalogPages = () => catalogGroups().flatMap((g) => g.pages);
const catalogGroupNow = () => { const now = catalogNow(); return now === CATALOG_ALL ? null : catalogGroups().find((g) => g.pages.some((p) => p.id === now)) || null; };
/** The row of tabs at the top of a Catalog page: its group's pages ("" for a group of one, and in the Library). */
function catalogTabs() {
  const g = onCatalog() ? catalogGroupNow() : null, now = catalogNow();
  if (!g || g.pages.length < 2) return "";
  return linkTabs(g.pages.map((p) => [p.id, esc(p.name), addr("templates", p.id), `data-tabpic="${p.pic}"`]), now, { cls: "ws-tabs cat-tabs", label: g.name });
}
/** Browse all: every group as a card, with its pages as buttons (the Workshop page's cards, pages/workshop.js). */
function renderCatalogAll() {
  $("#main").innerHTML = catalogNav("templates") + `${catalogSections().map(([name, list]) => `<section class="wk-group" aria-label="${esc(name)}"><h2 class="wk-head">${esc(name)}</h2><div class="wk-grid">${list.map((g) => toolCard({ id: g.id, pic: catalogPicture(g), href: addr("templates", g.pages[0].id), name: g.name, say: g.say,
    does: g.pages.length > 1 ? g.pages.map((p) => [p.id, p.name]) : [] })).join("")}</div></section>`).join("")}`;
  const groups = catalogGroups();
  $("#main").querySelectorAll(".wk-card").forEach((c) => c.addEventListener("click", (e) => {
    if (e.metaKey || e.ctrlKey || e.shiftKey) return;   // ⌘-click: a new tab
    e.preventDefault(); e.stopPropagation();
    go("templates", e.target.closest("[data-does]")?.dataset.does ?? groups.find((g) => g.id === c.dataset.tool).pages[0].id);
  }));
}
const onCatalog = () => view.page === "templates" && !LIBRARY_TABS.includes(view.reelId);
// Which part of a tab with several pages is open: the address's, else the first ("" for a tab that has none).
function catalogSub(pages) { const ids = pages.map(([id]) => id); return ids.includes(view.sub) ? view.sub : ids[0] || ""; }
// The page on screen, as an id of the list
function catalogNow() {
  const k = view.reelId;
  if (!k) return "";
  if (k === CATALOG_ALL) return k;
  if (k === "motion") return MI_KIND || TPL_SLOTS[0];   // (/catalog/motion-instructions, the older address of all the block kinds)
  const ids = catalogPages().map((p) => p.id), full = `${k}/${view.sub || ""}`;
  return ids.includes(full) ? full : ids.includes(k) ? k : ids.find((id) => id.startsWith(k + "/")) || "";
}
const CATALOG_COLOURS = [["#9a6bff", "#6a55e8"], ["#4fa3f7", "#4a5fe6"], ["#35bfa0", "#2583b8"], ["#ef6f8f", "#b44ad6"], ["#6f86f7", "#7a4fe8"], ["#f2657a", "#d2408f"], ["#f2a33a", "#e5604f"], ["#4bb8d8", "#2f6fd8"], ["#f5a13c", "#e8583f"]];   // one pair for each group
const catalogPicture = (g) => linePicture(g.pic, catalogColour(catalogGroups().findIndex((x) => x.id === g.id)));   // its own colour, the same in the column and on Browse all
const catalogColour = (i) => CATALOG_COLOURS[i % CATALOG_COLOURS.length];
function renderCatalogColumn() {
  const at = catalogGroupNow();
  sideColumn("Catalog pages", [["", [{ id: CATALOG_ALL, name: "Browse all", href: addr("templates", CATALOG_ALL), on: catalogNow() === CATALOG_ALL, pic: tabPicture("/catalog") }]],
    ...catalogSections().map(([name, list]) => [name, list.map((g) => ({ id: g.id, name: g.name, href: addr("templates", g.pages[0].id), on: g.id === at?.id, pic: catalogPicture(g) }))])]);
}
