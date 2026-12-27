// ---- Category (2026-12-27, owner: "wherever we have that 'category' choice in filters, remove it from filters dropdown into its own
// dropdown beside it"). A Catalog page's row of section tabs (Template blocks: Layouts, Backgrounds…; Motion effects; Explainer
// blocks) is a button of its own between the search box and Filters. It says only the category you are in ("Category" while it is All), so the
// row of controls still fits beside the Play area. The tabs keep their own
// code and wiring; they are only moved in here (filtersMenu, ui/filters-menu.js, calls categoryMenu). A Library page's
// collections (nav[data-mtabs]) stay in Filters.
const CAT_TABS = ".cat-menu .re-tab, .cat-menu [role=tab]";
const catTabs = (main = $("#main")) => (main ? [...main.querySelectorAll(CAT_TABS)] : []);
const catName = (t) => (t?.textContent || "").replace(/\s*\d+\s*$/, "").trim();
const catShort = (t) => catName(t).replace(/^(?:[^\p{L}\p{N}]+|T(?= Big))\s*/u, "");   // without the small picture before it
const catPicked = (tabs) => tabs.find((t) => t.matches("[aria-selected=true], .on, .active, [aria-current], [aria-pressed=true]"));
// the page's one row of section tabs, not yet in its button: only on the Catalog's template pages, and only when they have exactly one
function catNav(main) {
  if (!main.querySelector(":scope > .tp-layout")) return null;
  const rows = [...main.querySelectorAll(":scope > nav.re-tabs, :scope > [role=tablist]")].filter((n) => n.children.length > 1);
  return rows.length === 1 && !rows[0].matches("[data-mtabs]") ? rows[0] : null;
}
// (2026-12-18, owner: the list broke with "?" on) each tab's long note becomes a "?" that shares one line with it, so a tab without
// one, or "?" hidden, leaves the rest in place. Without such notes the page's own note is one "?" after `nameEl`.
function tabNotes(nav, pageNote, nameEl) {
  const qm = (t) => help(t, { inside: true, label: "What is this?", cls: "fx-help fx-cat-help" });
  const tipped = [...nav.children].filter((c) => (c.dataset.tip || "").length > 24);
  tipped.forEach((c) => {
    const t = c.dataset.tip, line = document.createElement("div");
    c.removeAttribute("data-tip"); line.className = "fx-tabline";
    c.before(line); line.append(c); line.insertAdjacentHTML("beforeend", qm(t));
  });
  if (!tipped.length && pageNote) nameEl.insertAdjacentHTML("afterend", qm(pageNote));
}
// makes the button from the page's tabs, or gives the one already there; null on a page without categories
function categoryMenu(main, q, pageNote) {
  const nav = catNav(main);
  if (!nav) return main.querySelector(".cat-menu");
  const menu = document.createElement("details"), name = catShort(catPicked([...nav.children])) || "All", all = /^all\b/i.test(name);
  menu.className = "cat-menu";
  menu.innerHTML = `<summary aria-label="Category: ${esc(name)}" data-tip="Category: ${esc(name)}">${lineIcon("all", 17)}<span class="cat-val${all ? "" : " on"}">${all ? "Category" : esc(name)}</span></summary><div class="cat-pop"><div class="cat-head muted"><span class="cat-lbl">Category</span></div></div>`;
  menu.querySelector(".cat-pop").append(nav);
  tabNotes(nav, pageNote, menu.querySelector(".cat-lbl"));
  nav.addEventListener("click", (e) => { if (e.target.closest(".re-tab, [role=tab]")) menu.open = false; });   // the one you are in: just close
  q.after(menu);
  return menu;
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".cat-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
