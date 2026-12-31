// ------------------------------------------------------------ The Catalog's pages: the one list, and its side column (2026-12-27)
// (owner: "the catalog page, let's turn it into the workshop style … a second collapsible side menu", with every page named as in the
// template editor, and every category a page of its own) The word Catalog at the bottom of the left menu, above Workshop, opens Browse all, and on every Catalog
// page the second side column (#sub-rail, drawn by ui/workshop-menu.js's sideColumn) lists the groups below. The Library keeps its own menu. ⌘K reads the same list (RAIL_GROUPS.catalog, ui/rail-flyout.js).
// A page: {id (its address after /catalog/, "" for Templates), name, pic (a line icon)}. A block kind's page is named by kindName, as the
// template editor names it. An add-on's tab with several pages gives them itself: pages() → [[id, name, line icon]] (/catalog/<tab>/<id>).
const CATALOG_KIND_PIC = { layout: "templates", character: "person", things: "cube", background: "land", bg_element: "sun", big_text: "letter", captions: "captions", camera: "clip", transition: "fade", sound: "music" };
// (2026-12-29, owner: "can we have another card for equaliser, existing one can be named Baseline audio") Audio has two pages, so the first has a name of its own.
const CATALOG_KIND_NAME = { sound: "Baseline audio" };
const catalogKind = (k) => ({ id: k, name: CATALOG_KIND_NAME[k] || kindName(k), pic: CATALOG_KIND_PIC[k] });
const catalogTabPages = (key, tab) => (tab?.pages?.() || []).map(([id, name, pic]) => ({ id: `${key}/${id}`, name, pic: pic || tab.line || "effects" }));
const CATALOG_IN_CAMERA = "video-styles";   // (the add-on's page that stands in Camera, as it does in the template editor)
const CATALOG_IN_AUDIO = ["voice-tuning", "equalisers"];   // (the voice studio's pages that stand in Audio)
// (2026-12-27, owner: "single pages from the left tab and then upper tabs inside them") The column's entries are these groups; the pages of
// one are the row of tabs at its top (catalogTabs), and Browse all is the page with every group as a card, as the Workshop's All tools.
// A group: {section, id, name, pic, say (one plain line for its card), pages}.
const CATALOG_ALL = "browse-all";
function catalogGroups() {
  const overlays = ADDONS["explainer-blocks"], effects = TPL_ADDON_TABS["motion-effects"], tab = (key) => TPL_ADDON_TABS[key] && { id: key, name: TPL_ADDON_TABS[key].label, pic: TPL_ADDON_TABS[key].line || "effects" };
  const group = (section, id, name, pic, say, pages) => ({ section, id, name, pic, say, pages: pages.filter(Boolean) });
  return [   // (2026-12-27, owner: "divide it into sections, similar to how we have in workshop") section: the heading it stands under, in the column and on Browse all
    group("Ready-made", "templates", "Templates", "all", "Whole looks for a scene, ready to use.", [{ id: "", name: "Templates", pic: "all" }]),
    group("In the scene", "staging", "Staging", "templates", "Where everyone stands, and who and what is in the scene.", ["layout", "character", "things"].map(catalogKind)),
    group("In the scene", "backdrop", "Backdrop", "land", "How the background moves, and what moves in it.", ["background", "bg_element"].map(catalogKind)),
    group("In the scene", "rigging", "Rigging", "movement", "How characters move: movements, poses and the parts that can move.", [{ id: "movements", name: "Movements", pic: "movement" }, { id: "poses", name: "Poses", pic: "pose" }, { id: "aspects", name: "Movable aspects", pic: "aspects" }]),
    group("In the scene", "overlays", "Smart overlays", "explainer", "Quizzes, charts, maps and clips drawn over a scene.", overlays?.pages ? catalogTabPages("explainers", overlays) : [{ id: "explainers", name: "Smart overlays", pic: "explainer" }]),
    // (2026-12-27, owner) a section for words: the effects, each a tab (the add-on names them), and the letters themselves
    group("Text", "motion-effects", "Motion effects", "effects", "Letters, lines, shapes and paths that make words move.", effects ? [{ id: "motion-effects", name: "All effects", pic: "effects" }, ...catalogTabPages("motion-effects", effects)] : []),
    group("Text", "typography", "Typography", "letter", "How the big words and the captions look.", ["big_text", "captions"].map(catalogKind)),
    group("Camera and sound", "camera", "Camera", "clip", "Camera moves, the cut to the next scene, and whole video looks.", [...["camera", "transition"].map(catalogKind), tab(CATALOG_IN_CAMERA)]),
    group("Camera and sound", "audio", "Audio", "music", "How a scene uses music and sound, who speaks, and how its lines are said.", [catalogKind("sound"), { id: "deliveries", name: "Dialogue delivery", pic: "mic" }, { id: "voice-samples", name: "Voice samples", pic: "person" }, ...CATALOG_IN_AUDIO.map(tab)]),
    // another add-on's tab: a group of its own
    ...Object.entries(TPL_ADDON_TABS).filter(([k]) => ![CATALOG_IN_CAMERA, ...CATALOG_IN_AUDIO, "motion-effects"].includes(k)).map(([k, x]) => group("More", k, x.label, x.line || "effects", x.say || "", x.pages ? catalogTabPages(k, x) : [tab(k)])),
  ].filter((g) => g.pages.length);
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
