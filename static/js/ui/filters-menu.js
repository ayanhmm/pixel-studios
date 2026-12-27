// ---- One "Filters" button beside every page's search box (2026-12-17, owner; widened 2026-12-18).
// Whatever a page filters by (status, tags, accuracy, show hidden, search by meaning, a size or project menu, and the page's
// tabs) moves into one pop-up from this button: a row for each filter, in one look (outline picture, name, value). A filter with
// choices (tags, accuracy, tabs) opens its own list inside its row. The filters keep their own code and wiring; this only gathers
// them, after the page is drawn (tooltips.js renderTopbar calls flattenCards, then filtersMenu).
// FX_OPEN keeps the pop-up open while the same page redraws (a filter changed); FX_AT is the page it belongs to, so the
// pop-up does not open by itself on the next page you go to (2026-12-20)
let FX_OPEN = false, FX_AT = "";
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
const SORT_SEL = ".f-csort, .au-sort, .lt-sort, .ls-sort, select[aria-label=Sort]";
// (2026-12-18, owner: a Sort button on every page that has Filters) A list that had no order of its own gets one here: sortSelect(key, items)
// draws the menu (made into the Sort button above), sortList(key, items) puts the items in the order picked. Kept per list in prefs.
const LIST_SORTS = { "": "Default order", az: "Name A–Z", za: "Name Z–A", newest: "Newest first", oldest: "Oldest first" };
const lsName = (x) => String(x?.name ?? x?.title ?? x?.label ?? x?.id ?? "");
const lsWhen = (x) => String(x?.created ?? x?.created_at ?? x?.made ?? x?.added ?? "");
const lsKinds = (items, whenOf = lsWhen) => Object.keys(LIST_SORTS).filter((k) => !/newest|oldest/.test(k) || (items || []).some((x) => whenOf(x)));
function sortSelect(key, items, whenOf = lsWhen) {
  const kinds = lsKinds(items, whenOf), cur = kinds.includes(prefs["ls-sort:" + key]) ? prefs["ls-sort:" + key] : "";
  return `<select class="ls-sort" data-ls="${esc(key)}" aria-label="Sort" style="width:auto">${kinds.map((k) => `<option value="${k}" ${k === cur ? "selected" : ""}>${LIST_SORTS[k]}</option>`).join("")}</select>${createdPick(key, items, whenOf)}`;
}
function sortList(key, items, nameOf = lsName, whenOf = lsWhen) {
  if (createdPref(key).r) items = items.filter((x) => inCreated(key, x, whenOf));   // (2026-12-19) the Created filter drawn by sortSelect
  const k = prefs["ls-sort:" + key] || "";
  const by = { az: (a, b) => nameOf(a).localeCompare(nameOf(b)), za: (a, b) => nameOf(b).localeCompare(nameOf(a)),
    newest: (a, b) => whenOf(b).localeCompare(whenOf(a)), oldest: (a, b) => whenOf(a).localeCompare(whenOf(b)) }[k];
  if (by) items = [...items].sort(by);
  // (2026-12-21) extra filters and orders (ui/menu-options.js), last so an extra order picked in Sort wins over the saved one
  return typeof xfList === "function" && key !== "bin" ? xfList(items) : items;
}
document.addEventListener("change", (e) => {
  const sel = e.target.closest?.(".ls-sort"); if (!sel) return;
  prefs["ls-sort:" + sel.dataset.ls] = sel.value; savePrefs(); render();
});
// ---- Created (2026-12-19, owner: "allow filtering based on created time ranges aswell"). Every list with a Sort button or card
// controls whose things have a date gets a Created menu in Filters: Any time, Today, Last 7 days, Last 30 days, Last 12 months, or
// Between dates (two date boxes under it). Kept per list in prefs["created:" + key] = {r, from, to}; an old list without it shows all.
const CREATED_RANGES = { "": "Any time", today: "Today", week: "Last 7 days", month: "Last 30 days", year: "Last 12 months", custom: "Between dates…" };
const createdPref = (key) => { const p = prefs["created:" + key]; return p && CREATED_RANGES[p.r] !== undefined ? p : {}; };
// a date as milliseconds: ISO text, or seconds / milliseconds since 1970 (as text or a number); NaN when there is none
function whenMs(v) {
  if (v == null || v === "") return NaN;
  const s = String(v).trim();
  if (/^\d+(\.\d+)?$/.test(s)) { const n = Number(s); return n < 1e12 ? n * 1000 : n; }
  return Date.parse(/^\d{4}-\d\d-\d\d$/.test(s) ? s + "T00:00:00" : s);
}
// the range picked, as [from, to] in milliseconds (either may be missing)
function createdSpan(p, now = Date.now()) {
  const day = 864e5, d0 = new Date(now); d0.setHours(0, 0, 0, 0);
  if (p.r === "today") return [d0.getTime(), null];
  if (p.r === "week") return [now - 7 * day, null];
  if (p.r === "month") return [now - 30 * day, null];
  if (p.r === "year") return [now - 365 * day, null];
  if (p.r === "custom") {   // "to" counts its whole day (up to the next midnight, so a day the clocks change is right too)
    let f = whenMs(p.from), t = whenMs(p.to);
    if (!isNaN(f) && !isNaN(t) && f > t) [f, t] = [t, f];   // "from" after "to": the two are swapped
    const endOf = (ms) => { const e = new Date(ms); return new Date(e.getFullYear(), e.getMonth(), e.getDate() + 1).getTime() - 1; };
    return [isNaN(f) ? null : f, isNaN(t) ? null : endOf(t)];
  }
  return [null, null];
}
function inCreated(key, x, whenOf = lsWhen, now = Date.now()) {
  const p = createdPref(key); if (!p.r || (p.r === "custom" && !p.from && !p.to)) return true;   // "Between dates" with no dates yet: off
  const t = whenMs(whenOf(x)); if (isNaN(t)) return false;   // a range is on: things with no date are left out
  const [f, to] = createdSpan(p, now);
  return (f == null || t >= f) && (to == null || t <= to);
}
// the menu (and the two date boxes for "Between dates"); nothing when none of the things has a date and no range is on
function createdPick(key, items, whenOf = lsWhen) {
  const p = createdPref(key);
  if (!p.r && !(items || []).some((x) => !isNaN(whenMs(whenOf(x))))) return "";
  const k = esc(key);
  return `<select class="f-created" data-created="${k}" aria-label="Created" style="width:auto">${optionList(Object.entries(CREATED_RANGES), p.r || "")}</select>`
    + (p.r === "custom" ? `<span class="f-created-range" data-created="${k}"><input type="date" class="f-created-d" data-end="from" value="${esc(p.from || "")}" aria-label="Created from"><span class="muted">to</span><input type="date" class="f-created-d" data-end="to" value="${esc(p.to || "")}" aria-label="Created up to"></span>` : "");
}
document.addEventListener("change", (e) => {
  const sel = e.target.closest?.(".f-created, .f-created-d"); if (!sel) return;
  const key = sel.closest("[data-created]").dataset.created, p = { ...createdPref(key) };
  if (sel.matches(".f-created")) { p.r = sel.value; if (p.r !== "custom") { delete p.from; delete p.to; } }
  else {   // a date box: typing the year sends a change for each digit ("0002-…"), so only a whole year is taken (the calendar picker always gives one)
    if (sel.value && !(Number(sel.value.slice(0, 4)) >= 1000)) return;
    if (sel.value) p[sel.dataset.end] = sel.value; else delete p[sel.dataset.end];
  }
  if (p.r) prefs["created:" + key] = p; else delete prefs["created:" + key];
  savePrefs(); if (typeof PG === "object" && PG) delete PG[key]; FX_OPEN = true; render();
});
function sortMenu() {
  const main = $("#main"); if (!main) return;
  main.querySelectorAll(SORT_SEL).forEach((sel) => {
    if (sel.closest(".sx-menu, dialog") || sel.tagName !== "SELECT") return;
    const menu = document.createElement("details");
    menu.className = "sx-menu";
    const cur = () => sel.options[sel.selectedIndex]?.textContent.trim() || "";
    // (2026-12-21, owner) each order can be hidden in Site Settings → Page menus (the one picked stays), and the extra orders shown
    // there come after the page's own (ui/menu-options.js); while an extra order is on, the page's own menu shows none ticked
    const xo = typeof sxExtras === "function" ? sxExtras() : { cur: "", html: "" }, lab = (o) => o.textContent.trim().replace(/\s*\(\d+\)$/, "");
    if (typeof sxSeen === "function") sxSeen([...sel.options].map(lab));
    const own = [...sel.options].filter((o) => o.selected || typeof menuShown !== "function" || menuShown("sort", "own:" + lab(o)));
    const tick = (o) => o.selected && !xo.cur;
    menu.innerHTML = `<summary aria-label="Sort" data-tip="Sort: ${esc(xo.cur ? SX_EXTRA_BY[xo.cur].label : cur())}">${lineIcon("sort", 17)}</summary><div class="sx-pop" role="menu">${own.map((o) => `<button type="button" role="menuitemradio" class="sx-opt ${tick(o) ? "on" : ""}" aria-checked="${tick(o)}" data-v="${esc(o.value)}"><span class="sx-tick">${tick(o) ? "✓" : ""}</span>${esc(o.textContent.trim())}</button>`).join("")}${xo.html}</div>`;
    const hold = document.createElement("span"); hold.hidden = true;
    const filters = sel.closest(".card, #main, .list-bar, .tp-search")?.querySelector(".fx-menu");
    if (filters && filters.parentElement === sel.parentElement) { filters.after(menu); } else { sel.replaceWith(menu); }
    hold.append(sel); menu.append(hold);
    menu.addEventListener("click", (e) => {
      const b = e.target.closest(".sx-opt"); if (!b) return;
      menu.open = false;
      if (b.dataset.xs) { if (b.dataset.xs !== xo.cur) xsSet(b.dataset.xs); return; }
      if (xo.cur) { xsSet(""); if (sel.value === b.dataset.v) return; }
      if (sel.value === b.dataset.v) return;
      sel.value = b.dataset.v; sel.dispatchEvent(new Event("change", { bubbles: true }));
    });
  });
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".sx-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
// (2026-12-18, owner) Create: the one "add" button of a page's toolbar (＋ Add audio, ＋ New video, ＋ Make an SVG…) looks like Filters and Sort and is called Create everywhere.
// It still does what it did (opens its pop-up); its old name is in its hover label. A toolbar with several add buttons keeps them.
// (2026-12-18, owner) …and Create always sits in the row of the page's search box, at its right end (as on Projects), with New folder as an
// icon button just right of it (as on Watermarks). Buttons are moved, not copied, so they keep what they do.
const crSearchRow = (main) => [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu, .proj-tree"))?.parentElement || null;
function createButtons() {
  const main = $("#main"); if (!main) return;
  const isAdd = (b) => (/^\s*[＋+]/.test(b.textContent) || b.classList.contains("cr-btn")) && !b.closest("nav, .re-tabs, [role=tablist], dialog, .fx-menu, .sx-menu, .ct-menu, .home-actions");
  const isFolder = (b) => (/^new folder$/i.test((b.getAttribute("aria-label") || b.getAttribute("data-tip") || b.textContent || "").replace(/^[^\p{L}]+/u, "").trim()) || b.matches(".lib-folder, .nf-btn, #wm-newfolder")) && !b.closest("dialog, .fx-menu, .sx-menu, nav");
  const rows = new Set();
  main.querySelectorAll(".tb-toolbar, .tp-search, .list-bar, .proj-head .row, :scope > .card:first-child > .row.between, :scope > .card:first-child > .row.between > .row, :scope > .card:first-child > .row.between > span.row, :scope > .tb-head .row").forEach((r) => rows.add(r));
  const search = crSearchRow(main);
  if (search) rows.add(search);
  const folders = [], creates = [];
  rows.forEach((row) => {
    const kids = [...row.children].filter((c) => c.tagName === "BUTTON");
    kids.filter(isFolder).forEach((f) => { if (!folders.includes(f)) folders.push(f); });
    const adds = kids.filter((c) => !isFolder(c) && isAdd(c));
    if (adds.length !== 1) return;   // a row with several add buttons (Voice studio, 3D characters) keeps them as they are
    const b = adds[0];
    if (!creates.includes(b)) creates.push(b);
    if (b.dataset.cr) return;
    const name = (b.getAttribute("data-tip") || b.getAttribute("aria-label") || b.textContent.replace(/^\s*[＋+]\s*/, "")).trim() || "Create";
    b.dataset.cr = "1"; b.classList.remove("icon-only", "ghost", "small"); b.classList.add("cr-btn");
    const full = name.replace(/^Create:\s*/, ""), short = full.split(/[:;(]|\. /)[0].trim() || full;   // (2026-12-20) the tip keeps it all
    b.dataset.tip = "Create: " + full; b.setAttribute("aria-label", "Create: " + short);
    b.innerHTML = `${lineIcon("plus", 17)}<span>Create</span>`;
  });
  const create = creates.length === 1 ? creates[0] : null;
  folders.forEach((f) => {
    if (f.dataset.nf) return;
    f.dataset.nf = "1"; f.classList.remove("small"); f.classList.add("nf-btn");
    if (f.classList.contains("icon-btn")) return;   // already an icon button (Watermarks, Prompts): its own name stays
    f.classList.add("ghost", "icon-btn"); f.dataset.tip = "New folder"; f.setAttribute("aria-label", "New folder");
    f.innerHTML = ICON.folderPlus;
  });
  if (!search) return;
  search.classList.add("cr-row");
  if (create && create.parentElement !== search) search.append(create);
  if (create) { let at = create; folders.forEach((f) => { if (at.nextElementSibling !== f) at.after(f); at = f; }); }
  else folders.forEach((f) => { if (f.parentElement !== search) search.append(f); });
}
// (2026-12-18, owner) one wording for a list's count on every page: "155 results", not "155 images · tagged rigged" (the old words are its hover label)
const resultsCount = (n) => `${n} result${n === 1 ? "" : "s"}`;
const resultsText = (t) => { const m = String(t || "").replace(/,/g, "").match(/\d+/); return m ? resultsCount(Number(m[0])) : String(t || "").trim(); };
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
      if (count) { const c = document.createElement("span"); c.className = "muted tb-count"; c.textContent = resultsText(count.textContent); if (count.dataset.tip) c.dataset.tip = count.dataset.tip; else if (c.textContent !== count.textContent.trim()) c.dataset.tip = count.textContent.trim(); bar.append(c); }
      head.classList.add("tb-moved");
    }
    card.classList.add("tb-flat"); bar.classList.add("tb-toolbar");
  });
}
// a menu's name: its own label, or the label just before it (or before the project picker it sits in)
const fxSelectHost = (s) => s.closest(".pp-wrap") || s;
const fxSelectLabel = (s) => { const h = fxSelectHost(s); return s.getAttribute("aria-label") || (h.previousElementSibling?.tagName === "LABEL" ? h.previousElementSibling.textContent.trim() : "") || "Show"; };
const FX_SELECT_ICON = { project: "projects", status: "listshow", show: "listshow", created: "compiling" };
// (2026-12-19, owner) a menu in Filters (Show, Status, Project…) looks like the other filters: its name and what it's set to, and a
// list that opens under it (with a search box when it's long). The page's own <select> stays inside, hidden, and gets the change,
// so the page's code is as it was. A project picker (projectSelect, pages/idea-board.js) brings its select along and its own
// button and list go: All generations' Project menu was moved out of its picker before, which broke it.
function fxSelectRow(row, sel, lbl) {
  const host = fxSelectHost(sel), opts = [];
  [...sel.children].forEach((c) => {
    if (c.tagName === "OPTGROUP") { opts.push(`<div class="fx-og muted">${esc(c.label)}</div>`); [...c.children].forEach((o) => opts.push(o)); }
    else opts.push(c);
  });
  const all = [...sel.options], cur = () => sel.options[sel.selectedIndex]?.textContent.trim() || "";
  const btn = (o) => `<button type="button" role="option" class="re-tab fx-opt ${o.selected ? "on" : ""}" aria-selected="${o.selected}" data-i="${all.indexOf(o)}" ${o.disabled ? "disabled" : ""}>${esc(o.textContent.trim())}</button>`;
  row.className = "fx-row fx-show fx-pick";
  row.innerHTML = `<details class="fx-sub"><summary><span class="fx-ic">${lineIcon(FX_SELECT_ICON[lbl.toLowerCase()] || "listshow", 17)}</span><span class="fx-lbl">${esc(lbl)}</span><b class="fx-val">${esc(cur())}</b><span class="tf-caret">▾</span></summary>
    <nav class="fx-opts" role="listbox" aria-label="${esc(lbl)}">${all.length > 10 ? `<input type="search" class="fx-opt-q" placeholder="Search ${all.length}…" aria-label="Search ${esc(lbl)}">` : ""}${opts.map((o) => (typeof o === "string" ? o : btn(o))).join("")}</nav></details>`;
  const hold = document.createElement("span"); hold.hidden = true; hold.className = "fx-hold";
  hold.append(host); row.append(hold);
  const d = row.querySelector("details");
  row.querySelector(".fx-opts").addEventListener("click", (e) => {
    const b = e.target.closest(".fx-opt"); if (!b) return;
    e.preventDefault(); d.open = false; FX_OPEN = true;
    const i = Number(b.dataset.i); if (i === sel.selectedIndex) return;
    sel.selectedIndex = i;
    row.querySelector(".fx-val").textContent = cur();
    row.querySelectorAll(".fx-opt").forEach((x) => { const on = x === b; x.classList.toggle("on", on); x.setAttribute("aria-selected", String(on)); });
    sel.dispatchEvent(new Event("change", { bubbles: true }));
  });
  const q = row.querySelector(".fx-opt-q");
  if (q) q.oninput = () => { const t = q.value.trim().toLowerCase(); row.querySelectorAll(".fx-opt").forEach((x) => { x.hidden = !!t && !x.textContent.toLowerCase().includes(t); }); };
}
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
    if (kind === "Hidden" && !/hidden|hide\b/i.test(el.textContent)) return;   // Show hidden; (2026-12-19) Hide faulty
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
    if (FX_AT !== location.pathname) { FX_OPEN = false; FX_AT = location.pathname; }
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
    row.className = "fx-row fx-tabs"; row.dataset.fxid = "collection";
    row.innerHTML = `<details class="fx-sub"><summary><span class="fx-ic">${lineIcon("all", 17)}</span><span class="fx-lbl">${tabs.matches("[data-mtabs]") ? "Collection" : "Category"}</span><b class="fx-val">${esc((cur?.textContent || "All").replace(/\s*\d+\s*$/, "").trim())}</b><span class="tf-caret">▾</span></summary></details>`;
    row.querySelector("details").append(tabs);
    const qm = (t) => help(t, { inside: true, label: "What is this?", cls: "fx-help fx-cat-help" });
    const tipped = [...tabs.children].filter((c) => (c.dataset.tip || "").length > 24);
    // (2026-12-18, owner: the list broke with "?" on) each tab and its "?" share one line, so a tab without one, or "?" hidden, leaves the rest in place
    if (tipped.length) tipped.forEach((c) => { const t = c.dataset.tip; c.removeAttribute("data-tip"); const line = document.createElement("div"); line.className = "fx-tabline"; c.before(line); line.append(c); line.insertAdjacentHTML("beforeend", qm(t)); });
    else if (pageNote) row.querySelector("summary .fx-lbl").insertAdjacentHTML("afterend", qm(pageNote));
    pop.prepend(row);
  }
  found.forEach(([el, kind]) => {
    const row = document.createElement("div");
    row.className = "fx-row fx-" + kind.toLowerCase();
    const fxid = typeof fxRowId === "function" ? fxRowId(kind, el) : "";
    if (kind === "Tags") { const s = el.querySelector("summary"); if (s) s.dataset.fxl = "Tags"; }
    if (kind === "Select") {
      const lbl = fxSelectLabel(el), prev = fxSelectHost(el).previousElementSibling;
      if (prev?.tagName === "LABEL" && !prev.querySelector("input, select")) prev.remove();
      fxSelectRow(row, el, lbl);
      if (fxid) row.dataset.fxid = fxid;
      pop.append(row);
      const rg = el.matches(".f-created") && bar.querySelector(`.f-created-range[data-created="${CSS.escape(el.dataset.created)}"]`);
      if (rg) { const r2 = document.createElement("div"); r2.className = "fx-row fx-created-range"; r2.dataset.fxid = "created"; r2.append(rg); pop.append(r2); }   // Between dates: its two date boxes
      return;
    }
    if (fxid) row.dataset.fxid = fxid;
    row.append(el);
    pop.append(row);
  });
  // every row the same way: a plain outline picture, then its name (tags, accuracy, show hidden, by meaning, show)
  pop.querySelectorAll(".fx-hidden label.check").forEach((l) => { if (!l.querySelector(".fx-ic")) l.insertAdjacentHTML("afterbegin", `<span class="fx-ic">${lineIcon(l.dataset.fxIcon || "eye", 17)}</span>`); });
  pop.querySelectorAll(".f-meaning").forEach((b) => {
    if (!b.dataset.fxd) { b.dataset.fxd = "1"; b.className = "f-meaning"; b.innerHTML = `<span class="fx-ic">${lineIcon("compass", 17)}</span><span class="fx-lbl">Semantic search</span>${help("Finds things by what they mean, not only by the words in their names or tags: “rain on a roof” finds a sound named “storm patter”. Turn it on, then type in the search box. Needs an embedder chosen in Connections → AI agents → Semantic index.", { inside: true, label: "What is semantic search?", cls: "fx-help" })}<input type="checkbox" role="switch" tabindex="-1" aria-hidden="true" style="pointer-events:none;margin-left:auto">`; }
    const c = b.querySelector("input"); if (c) c.checked = b.getAttribute("aria-pressed") === "true";
  });
  pop.querySelectorAll(".acc-filter > summary").forEach((sm) => {
    if (sm.dataset.fxd) return; sm.dataset.fxd = "1";
    const v = sm.querySelector("b")?.textContent.trim() || "Any";
    const clr = sm.querySelector(".af-clear");
    sm.innerHTML = `<span class="fx-ic">${lineIcon("target", 17)}</span><span class="fx-lbl">Accuracy</span><b class="fx-val">${v}</b><span class="tf-caret">▾</span>`;
    if (clr) sm.append(clr);
  });
  pop.querySelectorAll(".im-filter:not(.acc-filter) > summary").forEach((sm) => { if (sm.dataset.fxl === undefined) { sm.querySelector(".tf-caret")?.remove(); sm.querySelectorAll(".tf-n,.tf-not-sum,.im-filter-clear").forEach((x) => (x.className += " fx-val")); sm.insertAdjacentHTML("beforeend", `<span class="tf-caret">▾</span>`); sm.dataset.fxl = ""; sm.querySelector("svg")?.insertAdjacentHTML("afterend", `<span class="fx-lbl">Tags</span>`); sm.querySelector("svg")?.classList.add("fx-ic"); } });
  if (q.nextElementSibling !== menu && !menu.contains(q)) q.after(menu);
  // how many to a page (2026-12-18, owner): on any page that comes in pages
  if (!pop.querySelector(".fx-perpage") && main.querySelector(".im-pager, [data-pg-anchor]")) {
    const row = document.createElement("div");
    row.className = "fx-row fx-perpage"; row.dataset.fxid = "perpage";
    row.innerHTML = `<span class="fx-ic">${lineIcon("listshow", 17)}</span><span class="fx-lbl">Per page</span><input type="number" class="fx-per-in" min="1" max="500" step="1" list="fx-per-list" value="${PER_PAGE}" aria-label="Items per page" data-tip="Pick 10, 20, 50 or 100, or type any number (1–500) and press Enter"><datalist id="fx-per-list">${[10, 20, 50, 100].map((n) => `<option value="${n}">`).join("")}</datalist>`;
    const inp = row.querySelector("input");
    inp.onchange = () => { const n = Math.round(Number(inp.value)); if (!n || n < 1 || n > 500) { toast("Items per page: 1 to 500."); inp.value = PER_PAGE; return; } if (n !== PER_PAGE) setPerPage(n); };
    inp.onkeydown = (e) => { if (e.key === "Enter") inp.onchange(); };
    pop.append(row);
  }
  if (typeof xfRows === "function") xfRows(pop);   // (2026-12-21) the extra filters shown in Site Settings → Page menus, and the rows turned off there hidden
  // (2026-12-18, owner) every filter that is on glows like Semantic search does, and "Remove all filters" at the bottom turns them all off
  const on = fxActive(main);
  pop.querySelectorAll(".fx-row").forEach((r) => r.classList.toggle("fx-on", on.some((x) => r.contains(x.el))));
  pop.querySelectorAll(".fx-row.fx-on[hidden]").forEach((r) => { r.hidden = false; });   // a filter turned off in Site Settings stays reachable while it's on
  let clr = pop.querySelector(".fx-clear-row");
  if (!clr) {
    clr = document.createElement("div"); clr.className = "fx-row fx-clear-row";
    clr.innerHTML = `<button type="button" class="fx-clear-all" data-tip="Turn off every filter in this list (the search words stay)">${lineIcon("cross", 15)}<span>Remove all filters</span></button>`;
    // (2026-12-21) it acts on the press itself (mouse down), not only on a whole click: anything that moved under the mouse
    // between down and up (a section folding) used to swallow the click. Enter and Space still use the click.
    const b = clr.querySelector("button");
    b.onclick = (e) => { e.preventDefault(); FX_OPEN = true; fxClearAll(); };
    b.addEventListener("pointerdown", (e) => { if (e.button !== 0 || b.disabled) return; e.preventDefault(); FX_OPEN = true; fxClearAll(); });
  }
  // (2026-12-27) Only what differs is written: this runs after every change in the page, so writing the same again would call it back for ever
  if (pop.lastElementChild !== clr) pop.append(clr);   // always the last row
  clr.querySelector("button").disabled = !on.length;
  // how many are on: the badge on the button
  const n = on.reduce((a, x) => a + x.n, 0);
  const badge = menu.querySelector(".fx-n"); if (badge.textContent !== String(n)) badge.textContent = n; badge.hidden = !n;
}
// The filters that are on in the page's list, each with what turns it off (whether or not they are gathered in the pop-up yet).
function fxActive(main) {
  const out = [], q = [...main.querySelectorAll(".f-q")].find((e) => !e.closest("dialog, details, .fx-menu"));
  if (!q) return out;
  const scope = q.closest(".card") || main;
  const all = (sel) => [...scope.querySelectorAll(sel)].filter((x) => !x.closest("dialog"));
  all(".im-filter:not(.acc-filter)").forEach((d, i) => {
    const k = d.querySelectorAll(":scope > summary .tf-n, :scope > summary .tf-not-sum").length && d.querySelector(".im-filter-clear");
    if (k) out.push({ key: "tags:" + i, el: d, n: (Number(d.querySelector(".tf-n")?.textContent) || 0) + (d.querySelector(".tf-not-sum") ? 1 : 0) || 1, off: () => d.querySelector(".im-filter-clear").click() });
  });
  all(".acc-filter").forEach((d, i) => { const c = d.querySelector(".af-clear"); if (c && (d.querySelector("summary b")?.textContent.trim() || "Any") !== "Any") out.push({ key: "acc:" + i, el: d, n: 1, off: () => c.click() }); });
  all("label.check").forEach((l) => { const i = l.querySelector("input"); if (i?.checked && /hidden|hide\b/i.test(l.textContent) && !l.closest(".acc-filter, .im-filter")) out.push({ key: "check:" + l.textContent.trim(), el: l, n: 1, off: () => { i.checked = false; i.dispatchEvent(new Event("change", { bubbles: true })); } }); });
  all(".f-meaning[aria-pressed='true']").forEach((b) => out.push({ key: "meaning", el: b, n: 1, off: () => b.click() }));
  const sels = new Set([...q.parentElement.querySelectorAll("select"), ...main.querySelectorAll(".fx-show select")]);
  sels.forEach((s) => { if (!s.matches(SORT_SEL) && !s.closest(".sx-menu, dialog") && s.selectedIndex > 0) out.push({ key: "select:" + (s.className || "") + ":" + fxSelectLabel(s), el: s, n: 1, off: () => { s.selectedIndex = 0; s.dispatchEvent(new Event("change", { bubbles: true })); } }); });
  // the page's collection tabs count only when their first tab is "All…" and another is picked
  const tabs = scope.querySelector("nav[data-mtabs]") || main.querySelector("nav[data-mtabs]");
  if (tabs) { const first = tabs.querySelector(".re-tab, [role=tab], button, a"), cur = tabs.querySelector("[aria-selected=true], .on, [aria-current], [aria-pressed=true]");
    if (first && cur && cur !== first && /^\s*all\b/i.test(first.textContent)) out.push({ key: "tabs", el: tabs, n: 1, off: () => first.click() }); }
  if (typeof xfActive === "function") out.push(...xfActive(main));   // (2026-12-21) the extra filters (ui/menu-options.js)
  return out;
}
// Turn the filters off one at a time: each one redraws the page, so look again after each. (2026-12-19, owner: it didn't work) A
// filter is turned off once at most: some redraw the page a moment later (or not at all), and the old loop then pressed the same
// one again and again (a switch like Semantic search went back on) and stopped before the rest. Now it waits for the page between
// steps and moves on to the next filter.
const FX_CLEAR = { busy: false };
async function fxClearAll() {
  if (FX_CLEAR.busy) return;
  FX_CLEAR.busy = true;
  const tried = new Set();
  let again = false;
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  try {
    for (let i = 0; i < 24; i++) {
      const main = $("#main"), next = main && fxActive(main).find((x) => !tried.has(x.key));
      if (!next) {
        // (2026-12-20) a filter that loads its list from the server redraws later: when nothing new is left, wait once more
        // and give the ones that are still on a second press (the wait is long enough for a switch to show it is off)
        if (again || !main || !fxActive(main).length) break;
        again = true; await wait(250); tried.clear(); continue;
      }
      tried.add(next.key);
      try { next.off(); } catch (e) { console.error("remove filters:", e); }
      await wait(40);   // the page draws itself again
    }
  } finally { FX_CLEAR.busy = false; FX_OPEN = true; }
}
document.addEventListener("mousedown", (e) => { document.querySelectorAll(".fx-menu[open]").forEach((m) => { if (!m.contains(e.target)) m.open = false; }); });
