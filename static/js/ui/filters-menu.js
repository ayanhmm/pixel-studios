// ---- One "Filters" button beside every page's search box (2026-12-17, owner; widened 2026-12-18).
// Whatever a page filters by (status, tags, accuracy, show hidden, search by meaning, a size or project menu, and the page's
// tabs) moves into one pop-up from this button: a row for each filter, in one look (outline picture, name, value). A filter with
// choices (tags, accuracy, tabs) opens its own list inside its row. The filters keep their own code and wiring; this only gathers
// them, after the page is drawn (tooltips.js renderTopbar calls flattenCards, then filtersMenu).
let FX_OPEN = false;
function setPerPage(n) { PER_PAGE = n; prefs.perPage = n; savePrefs(); PG = {}; FX_OPEN = true; render(); }
const FX_ROWS = [
  [".im-filter:not(.acc-filter)", "Tags"],
  [".acc-filter", "Accuracy"],
  ["label.check", "Hidden"],
  [".f-meaning", "Meaning"],
];
// A page whose list sits in a card with its own heading ("Your audio", "Thumbnails"): the card goes flat, the heading goes, and its
// buttons (add…) and count join the page's one row of controls, with the search first.
// (2026-12-18, owner) Sort: wherever a page offers an order, it is a Sort button beside Filters with the choices in a small list (the page's own menu stays inside, hidden, and gets the change)
const SORT_SEL = ".f-csort, .au-sort, .lt-sort, select[aria-label=Sort]";
function sortMenu() {
  const main = $("#main"); if (!main) return;
  main.querySelectorAll(SORT_SEL).forEach((sel) => {
    if (sel.closest(".sx-menu, dialog") || sel.tagName !== "SELECT") return;
    const menu = document.createElement("details");
    menu.className = "sx-menu";
    const cur = () => sel.options[sel.selectedIndex]?.textContent.trim() || "";
    menu.innerHTML = `<summary aria-label="Sort" data-tip="Sort: ${esc(cur())}">${lineIcon("sort", 17)}</summary><div class="sx-pop" role="menu">${[...sel.options].map((o) => `<button type="button" role="menuitemradio" class="sx-opt ${o.selected ? "on" : ""}" aria-checked="${o.selected}" data-v="${esc(o.value)}"><span class="sx-tick">${o.selected ? "✓" : ""}</span>${esc(o.textContent.trim())}</button>`).join("")}</div>`;
    const hold = document.createElement("span"); hold.hidden = true;
    const filters = sel.closest(".card, #main, .list-bar, .tp-search")?.querySelector(".fx-menu");
    if (filters && filters.parentElement === sel.parentElement) { filters.after(menu); } else { sel.replaceWith(menu); }
    hold.append(sel); menu.append(hold);
    menu.addEventListener("click", (e) => {
      const b = e.target.closest(".sx-opt"); if (!b) return;
      menu.open = false;
      if (sel.value === b.dataset.v) return;
      sel.value = b.dataset.v; sel.dispatchEvent(new Event("change", { bubbles: true }));
    });
  });
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".sx-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
// (2026-12-18, owner) Create: the one "add" button of a page's toolbar (＋ Add audio, ＋ New video, ＋ Make an SVG…) looks like Filters and Sort and is called Create everywhere.
// It still does what it did (opens its pop-up); its old name is in its hover label. A toolbar with several add buttons keeps them.
function createButtons() {
  const main = $("#main"); if (!main) return;
  const isAdd = (b) => /^\s*[＋+]/.test(b.textContent) && !b.closest("nav, .re-tabs, [role=tablist], dialog, .fx-menu, .sx-menu, .home-actions");
  const rows = new Set();
  main.querySelectorAll(".tb-toolbar, .tp-search, .proj-head .row, :scope > .card:first-child > .row.between").forEach((r) => rows.add(r));
  rows.forEach((row) => {
    const adds = [...row.children].filter((c) => c.tagName === "BUTTON" && isAdd(c));
    if (adds.length !== 1) return;
    const b = adds[0]; if (b.dataset.cr) return;
    const name = (b.getAttribute("data-tip") || b.getAttribute("aria-label") || b.textContent.replace(/^\s*[＋+]\s*/, "")).trim() || "Create";
    b.dataset.cr = "1"; b.classList.remove("icon-only", "ghost", "small"); b.classList.add("cr-btn");
    b.dataset.tip = "Create: " + name.replace(/^Create:\s*/, ""); b.setAttribute("aria-label", "Create: " + name);
    b.innerHTML = `${lineIcon("plus", 17)}<span>Create</span>`;
  });
}
function flattenCards() {
  const main = $("#main"); if (!main) return;
  const kids = [...main.children].filter((c) => !c.matches("nav, .sub-nav, template"));
  [...main.querySelectorAll(".f-q")].filter((e) => !e.closest("dialog, details, .fx-menu")).forEach((q) => {
    const bar = q.parentElement, card = bar && bar.closest(".card");
    if (!card || card.dataset.fxFlat || card.classList.contains("tb-moved")) return;
    let t = card; while (t && t.parentElement !== main) t = t.parentElement;
    if (!t || kids.indexOf(t) > 2) return;   // only the page's own list, not a card further down
    card.dataset.fxFlat = "1";
    const head = [...card.children].find((c) => c !== bar && c.querySelector(":scope > h2, :scope > h3, :scope > .row > h2, :scope > .row > h3, :scope > .row > .row > h2, :scope > .row > .row > h3, :scope > h2.tb-moved"));
    if (head) {
      [...head.querySelectorAll("button, a")].filter((b) => !b.classList.contains("help-i") && !b.closest(".tb-moved")).forEach((b) => bar.append(b));
      const count = [...head.querySelectorAll("span.muted")].find((s) => /\d/.test(s.textContent) && !s.querySelector("button"));
      if (count) { const c = document.createElement("span"); c.className = "muted tb-count"; c.textContent = count.textContent; bar.append(c); }
      head.classList.add("tb-moved");
    }
    card.classList.add("tb-flat"); bar.classList.add("tb-toolbar");
  });
}
const fxSelectLabel = (s) => s.getAttribute("aria-label") || (s.previousElementSibling?.tagName === "LABEL" ? s.previousElementSibling.textContent.trim() : "") || "Show";
function filtersMenu() {
  const main = $("#main"); if (!main) return;
  const q = [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  if (!q) return;
  const scope = q.closest(".card") || main, bar = q.parentElement;
  // a long note beside the search (Catalog pages) is not shown as a line: it becomes "?" marks in the Category list (below)
  let pageNote = bar.dataset.note || "";
  if (bar.classList.contains("tp-search")) {
    const note = bar.querySelector(":scope > span.muted:not(.tb-count)");
    if (note && note.textContent.trim().length > 24) { pageNote = bar.dataset.note = note.textContent.trim(); note.remove(); }
  }
  const found = [];
  FX_ROWS.forEach(([sel, kind]) => scope.querySelectorAll(sel).forEach((el) => {
    if (el.closest(".fx-menu, dialog, .im-filter") && !el.matches(".im-filter")) return;
    if (el.closest(".fx-menu, dialog")) return;
    if (kind === "Hidden" && !/hidden/i.test(el.textContent)) return;
    found.push([el, kind]);
  }));
  // menus in the search row that are not the sort (status, size, project…) are filters too
  bar.querySelectorAll("select").forEach((s) => { if (!s.closest(".fx-menu") && !s.matches(SORT_SEL)) found.unshift([s, "Select"]); });
  // the page's tabs (Library: All images, Rigged, Backgrounds…) are one more filter: the collection
  const tabs = scope.querySelector("nav[data-mtabs]") || main.querySelector("nav[data-mtabs]")
    // …and so is any other row of section tabs above the search (Template blocks: Layouts, Backgrounds…; Explainer blocks; Motion effects)
    || (main.querySelector(":scope > .tp-layout") && (() => { const c = [...main.querySelectorAll(":scope > nav.re-tabs, :scope > [role=tablist]")].filter((n) => n.children.length > 1); return c.length === 1 ? c[0] : null; })());   // only the Catalog template pages, and only when they have exactly one row of tabs
  let menu = scope.querySelector(".fx-menu");
  if (!found.length && !menu && !tabs) return;
  if (!menu) {
    menu = document.createElement("details");
    menu.className = "fx-menu";
    menu.open = FX_OPEN;
    menu.innerHTML = `<summary data-tip="Filters" aria-label="Filters">${lineIcon("funnel", 17)}<span class="fx-n" hidden></span></summary><div class="fx-pop"></div>`;
    menu.addEventListener("toggle", () => { FX_OPEN = menu.open; });
  }
  const pop = menu.querySelector(".fx-pop");
  if (!pop.dataset.acc) {   // one section open at a time: opening one closes the others
    pop.dataset.acc = "1";
    pop.addEventListener("toggle", (e) => {
      const d = e.target; if (!d.open || d.tagName !== "DETAILS") return;
      pop.querySelectorAll("details[open]").forEach((o) => { if (o !== d && !o.contains(d) && !d.contains(o)) o.open = false; });
    }, true);
  }
  if (tabs && !tabs.closest(".fx-menu")) {
    const row = document.createElement("div"), cur = tabs.querySelector("[aria-selected=true], .on, .active, [aria-current], [aria-pressed=true]");
    row.className = "fx-row fx-tabs";
    row.innerHTML = `<details class="fx-sub"><summary><span class="fx-ic">${lineIcon("all", 17)}</span><span class="fx-lbl">${tabs.matches("[data-mtabs]") ? "Collection" : "Category"}</span><b class="fx-val">${esc((cur?.textContent || "All").replace(/\s*\d+\s*$/, "").trim())}</b><span class="tf-caret">▾</span></summary></details>`;
    row.querySelector("details").append(tabs);
    const qm = (t) => `<span class="help-i fx-help fx-cat-help" role="button" tabindex="0" aria-label="What is this?" data-help="${esc(t)}">?</span>`;
    const tipped = [...tabs.children].filter((c) => (c.dataset.tip || "").length > 24);
    if (tipped.length) tipped.forEach((c) => { const t = c.dataset.tip; c.removeAttribute("data-tip"); c.insertAdjacentHTML("afterend", qm(t)); });
    else if (pageNote) row.querySelector("summary .fx-lbl").insertAdjacentHTML("afterend", qm(pageNote));
    pop.prepend(row);
  }
  found.forEach(([el, kind]) => {
    const row = document.createElement("div");
    row.className = "fx-row fx-" + kind.toLowerCase();
    if (kind === "Tags") { const s = el.querySelector("summary"); if (s) s.dataset.fxl = "Tags"; }
    if (kind === "Select") {
      const lbl = fxSelectLabel(el), prev = el.previousElementSibling;
      if (prev?.tagName === "LABEL" && !prev.querySelector("input, select")) prev.remove();
      row.className = "fx-row fx-show";
      row.insertAdjacentHTML("afterbegin", `<span class="fx-ic">${lineIcon("listshow", 17)}</span><span class="fx-lbl">${esc(lbl)}</span>`);
    }
    row.append(el);
    pop.append(row);
  });
  // every row the same way: a plain outline picture, then its name (tags, accuracy, show hidden, by meaning, show)
  pop.querySelectorAll(".fx-hidden label.check").forEach((l) => { if (!l.querySelector(".fx-ic")) l.insertAdjacentHTML("afterbegin", `<span class="fx-ic">${lineIcon("eye", 17)}</span>`); });
  pop.querySelectorAll(".f-meaning").forEach((b) => {
    if (!b.dataset.fxd) { b.dataset.fxd = "1"; b.className = "f-meaning"; b.innerHTML = `<span class="fx-ic">${lineIcon("compass", 17)}</span><span class="fx-lbl">Semantic search</span><span class="help-i fx-help" role="button" tabindex="0" aria-label="What is semantic search?" data-help="Finds things by what they mean, not only by the words in their names or tags: “rain on a roof” finds a sound named “storm patter”. Turn it on, then type in the search box. Needs an embedder chosen in Connections → AI agents → Semantic index.">?</span><input type="checkbox" tabindex="-1" aria-hidden="true" style="pointer-events:none;margin-left:auto">`; }
    const c = b.querySelector("input"); if (c) c.checked = b.getAttribute("aria-pressed") === "true";
  });
  pop.querySelectorAll(".acc-filter > summary").forEach((sm) => {
    if (sm.dataset.fxd) return; sm.dataset.fxd = "1";
    const v = sm.querySelector("b")?.textContent.trim() || "Any";
    const clr = sm.querySelector(".af-clear");
    sm.innerHTML = `<span class="fx-ic">${lineIcon("target", 17)}</span><span class="fx-lbl">Accuracy</span><b class="fx-val">${v}</b><span class="tf-caret">▾</span>`;
    if (clr) sm.append(clr);
  });
  pop.querySelectorAll(".im-filter:not(.acc-filter) > summary").forEach((sm) => { if (!sm.querySelector(".fx-lbl")) { sm.querySelector(".tf-caret")?.remove(); sm.querySelectorAll(".tf-n,.tf-not-sum,.im-filter-clear").forEach((x) => (x.className += " fx-val")); sm.insertAdjacentHTML("beforeend", `<span class="tf-caret">▾</span>`); sm.dataset.fxl = ""; sm.querySelector("svg")?.insertAdjacentHTML("afterend", `<span class="fx-lbl">Tags</span>`); sm.querySelector("svg")?.classList.add("fx-ic"); } });
  if (q.nextElementSibling !== menu && !menu.contains(q)) q.after(menu);
  // how many to a page (2026-12-18, owner): on any page that comes in pages
  if (!pop.querySelector(".fx-perpage") && main.querySelector(".im-pager, [data-pg-anchor]")) {
    const row = document.createElement("div");
    row.className = "fx-row fx-perpage";
    row.innerHTML = `<span class="fx-ic">${lineIcon("listshow", 17)}</span><span class="fx-lbl">Per page</span><input type="number" class="fx-per-in" min="1" max="500" step="1" list="fx-per-list" value="${PER_PAGE}" aria-label="Items per page" data-tip="Pick 10, 20, 50 or 100, or type any number (1–500) and press Enter"><datalist id="fx-per-list">${[10, 20, 50, 100].map((n) => `<option value="${n}">`).join("")}</datalist>`;
    const inp = row.querySelector("input");
    inp.onchange = () => { const n = Math.round(Number(inp.value)); if (!n || n < 1 || n > 500) { toast("Items per page: 1 to 500."); inp.value = PER_PAGE; return; } if (n !== PER_PAGE) setPerPage(n); };
    inp.onkeydown = (e) => { if (e.key === "Enter") inp.onchange(); };
    pop.append(row);
  }
  // how many are on: the badge on the button
  let n = 0;
  menu.querySelectorAll(".tf-n").forEach((b) => { n += Number(b.textContent) || 0; });
  menu.querySelectorAll(".tf-not-sum").forEach(() => { n += 1; });
  menu.querySelectorAll(".acc-filter summary b").forEach((b) => { if (b.textContent.trim() && b.textContent.trim() !== "Any") n += 1; });
  menu.querySelectorAll(".fx-hidden label.check input:checked").forEach(() => { n += 1; });
  menu.querySelectorAll(".f-meaning[aria-pressed='true']").forEach(() => { n += 1; });
  menu.querySelectorAll(".fx-show select").forEach((s) => { if (s.selectedIndex > 0) n += 1; });
  const badge = menu.querySelector(".fx-n"); badge.textContent = n; badge.hidden = !n;
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".fx-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
