// ---- "Contents": what a page's cards show (2026-12-18, owner).
// A button beside Filters and Sort, on every page whose cards are listed in CARD_FIELDS. It opens a list of the parts a card can
// show (Movements: description, tags, movable parts, number of steps, who made it, 2D or 3D); tick or untick them. The name is
// always shown. A page marks its card list with data-ct-page="<page>" and each part with data-ct="<part>"; what is hidden is
// one small style sheet (no redraw, nothing flickers), kept in prefs.cardFields. Add-ons can add a page with cardFields(page, fields).
// A page's cards can carry ctWhen(item) (created time) and mark their picture data-ct="preview".
// (2026-12-19, owner) a card with a picture or a thumbnail can hide it too ("preview"), and every page can show when each card
// was made ("created", off at first: a third item true means a part starts hidden until it is ticked).
// (2027-01-02, the owner: "move each option's id, name … the pages that have it, whether it shows at first … to config files")
// The pages and their parts come from configs/lists/page-menus.json "contents" (an add-on adds its own pages in its
// resources/configs/lists/page-menus.json); a part given by id alone takes its name from "card_parts". Each part is kept here as
// [id, name, starts hidden]. A part without an id or a name is left out and named once in the console.
const ctPart = (p) => { const c = { ...((LISTS_NOW()["page-menus"]?.card_parts || {})[p?.id] || {}), ...(p || {}) };
  return typeof c.id === "string" && typeof c.name === "string" ? (c.hidden ? [c.id, c.name, true] : [c.id, c.name]) : (console.warn(`page-menus: card part ${JSON.stringify(p?.id ?? p)} is left out`), null); };
const CT_PREVIEW = ctPart({ id: "preview" }) || ["preview", "Preview"], CT_CREATED = ctPart({ id: "created" }) || ["created", "Created time", true];
const CT_PAGES = LISTS_NOW()["page-menus"]?.contents || {};
const CARD_FIELDS = Object.fromEntries(Object.entries(CT_PAGES).filter(([, pg]) => Array.isArray(pg?.parts)).map(([k, pg]) => [k, pg.parts.map(ctPart).filter(Boolean)]));
function cardFields(page, fields) { CARD_FIELDS[page] = fields; ctStyle(); }
// what is turned off on a page: what was saved (true off, false on), else each part's own start (off for a third item true)
// (2026-12-21) with the parts every card can show (CT_EXTRA, ui/menu-options.js, loaded after this file)
const ctAllFields = (page) => (typeof ctFieldsOf === "function" ? ctFieldsOf(page) : CARD_FIELDS[page] || []);
const ctOff = (page) => ({ ...Object.fromEntries(ctAllFields(page).filter((f) => f[2]).map(([f]) => [f, true])), ...((prefs.cardFields || {})[page] || {}) });
// (2026-12-19, owner) "Created time" on a card: when it was made, as a short date (nothing when the item has no date: a built-in one)
// (2026-12-21) …followed by the parts every card can show (id, last change, file size…: hidden until ticked; ui/menu-options.js)
const ctWhen = (x) => { const w = lsWhen(x); return (w && !isNaN(new Date(w)) ? `<span class="muted ct-when" data-ct="created" data-tip="Created ${esc(new Date(w).toLocaleString())}">Created ${esc(fmtDate(w))}</span>` : "") + (typeof ctExtraHtml === "function" ? ctExtraHtml(x) : ""); };
// the one style sheet that hides the parts turned off, for every page at once
function ctStyle() {
  let st = document.getElementById("ct-style");
  if (!st) { st = document.createElement("style"); st.id = "ct-style"; document.head.append(st); }
  st.textContent = Object.keys(CARD_FIELDS).flatMap((pg) => Object.entries(ctOff(pg)).filter(([, off]) => off)
    .map(([f]) => `[data-ct-page="${CSS.escape(pg)}"] [data-ct="${CSS.escape(f)}"] { display: none !important; }`)).join("\n");
}
ctStyle();
function contentsMenu() {
  const main = $("#main"); if (!main) return;
  const list = [...main.querySelectorAll("[data-ct-page]")].find((e) => !e.closest("dialog") && CARD_FIELDS[e.dataset.ctPage]);
  if (!list) return;
  const page = list.dataset.ctPage, fields = ctAllFields(page).filter(([f]) => typeof ctShownInMenu !== "function" || ctShownInMenu(page, f));   // (2026-12-21) the parts shown in Site Settings → Page menus
  let menu = main.querySelector(".ct-menu");
  const sig = page + ":" + fields.map(([f]) => f).join(",");
  if (menu && menu.dataset.sig === sig) return;
  menu?.remove();
  menu = document.createElement("details");
  menu.className = "ct-menu"; menu.dataset.page = page; menu.dataset.sig = sig;
  const off = ctOff(page);
  menu.innerHTML = `<summary aria-label="Contents" data-tip="Contents: what each card shows">${lineIcon("contents", 17)}</summary><div class="ct-pop" role="group" aria-label="What each card shows">
    <label class="ct-opt ct-fixed" data-tip="A card always shows its name"><input type="checkbox" checked disabled> Name <span class="muted">always</span></label>
    ${fields.map(([f, l]) => `<label class="ct-opt"><input type="checkbox" data-ctf="${esc(f)}" ${off[f] ? "" : "checked"}> ${esc(l)}</label>`).join("")}
    <button type="button" class="ct-all">Show everything</button></div>`;
  // every part is saved, on (false) or off (true), so a part that starts hidden stays shown once ticked
  const save = () => { prefs.cardFields = { ...(prefs.cardFields || {}), [page]: { ...ctOff(page), ...Object.fromEntries([...menu.querySelectorAll("[data-ctf]")].map((c) => [c.dataset.ctf, !c.checked])) } }; savePrefs(); ctStyle(); };   // (2026-12-21) parts not in the menu keep what they were
  menu.addEventListener("change", (e) => { if (e.target.matches("[data-ctf]")) save(); });
  menu.querySelector(".ct-all").onclick = () => { menu.querySelectorAll("[data-ctf]").forEach((c) => { c.checked = true; }); save(); };
  // beside Sort, else beside Filters, else after the search box: the search box of the list's own part of the page (2026-12-19:
  // a project's videos sit in one of its tabs, each drawn at once and shown in turn)
  let box = list.parentElement;
  while (box && box !== main && !box.querySelector(".f-q")) box = box.parentElement;
  const q = [...(box || main).querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  const row = q?.parentElement;
  const after = row && ([...row.querySelectorAll(":scope > .sx-menu")].pop() || row.querySelector(":scope > .fx-menu") || q);
  if (after) after.after(menu); else list.before(menu);
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".ct-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
