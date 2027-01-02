// ---- Which options the Filters, Sort and Contents menus show (2026-12-21, owner: "add all possible filters you can think of, but
// don't make them visible. Allow user to toggle visibility … via side settings. The default visible filters will be those which we
// have right now … the same for the contents drop down and the sort drop down").
// Every option of the three menus has an id. Site Settings → Page menus (settings/menu-settings.js) shows or hides each one; what is
// picked is kept in prefs.menuShow = { filters: {id: true/false}, sort: {…}, contents: {…} }. An option that isn't in there keeps its
// start: the options the menus had before are shown, the ones added here start hidden. Hiding an option only takes it out of the
// menu; a hidden extra filter or order no longer applies (so nothing filters the list where you can't see it).
//
// The extra filters and orders work on the items a page lists, by their common fields (name, tags, description, length, kind, size,
// last change…). They are applied where a page puts its list into pages (pageOf, catalog/tags-and-pages.js) and where a list gets
// its order (sortList, ui/filters-menu.js); each one appears only when the items on the page have that field. What is picked is kept
// per page: prefs["xf:" + page] = {filter id: choice}, prefs["xs:" + page] = order id.
function menuShown(kind, id, start = true) { const m = (prefs.menuShow || {})[kind]; return m && id in m ? !!m[id] : start; }
function menuShowSet(kind, id, on) { prefs.menuShow = { ...(prefs.menuShow || {}), [kind]: { ...((prefs.menuShow || {})[kind] || {}), [id]: !!on } }; savePrefs(); }
// (2027-01-02, the owner: "move each option's id, name, icon, order … whether it shows at first, and its simple ranges to config
// files"; "how an option reads an item, filters or sorts stays in code, found by its id") The options come from
// configs/lists/page-menus.json (window.LISTS["page-menus"]); an add-on adds its own in its resources/configs/lists/. This file
// keeps only what each one does, by id. An entry without code, or code without an entry, fails the unit tests
// (PageMenusTest); in the running studio an entry this file can't use is left out and named once in the console.
const PM = () => LISTS_NOW()["page-menus"] || {};
const pmWhole = (x) => x && typeof x === "object" && typeof x.id === "string" && typeof x.name === "string";
const pmSkip = (what, x) => console.warn(`page-menus: ${what} ${JSON.stringify(x?.id ?? x)} is left out (no id, no name, or nothing in the page's code does it)`);
const xfName = (x) => String(x?.name ?? x?.title ?? x?.label ?? "");
const xfNum = (v) => (v == null || v === "" || isNaN(Number(v)) ? undefined : Number(v));
const xfTags = (x) => (Array.isArray(x?.tags) ? x.tags : undefined);
const xfDays = (v) => { const t = whenMs(v); return isNaN(t) ? undefined : (Date.now() - t) / 864e5; };
const xfDistinct = (vals, max = 30) => [...new Set(vals.filter((v) => typeof v === "string" && v.trim()))].sort().slice(0, max);
// a choice's simple range (at_least, at_most, under, over) in the file; the number it is compared with comes from the code
const xfInRange = (n, c) => n != null && !isNaN(n) && (c.at_least == null || n >= c.at_least) && (c.at_most == null || n <= c.at_most)
  && (c.under == null || n < c.under) && (c.over == null || n > c.over);
const xfRanged = (c) => ["at_least", "at_most", "under", "over"].some((k) => typeof c?.[k] === "number");
// what each extra filter does: get (the item's value: undefined when it hasn't the field), num (the number a range is compared
// with), test (for choices without a range), choices (for "choices_from_items": the choices the page's items give)
const FX_CODE = {
  hastags: { get: xfTags, test: (x, v) => (v === "yes") === !!(xfTags(x) || []).length },
  tagcount: { get: xfTags, num: (x) => (xfTags(x) || []).length },
  desc: { get: (x) => x?.desc ?? x?.description, test: (x, v) => (v === "yes") === !!String(x?.desc ?? x?.description ?? "").trim() },
  letter: { get: (x) => xfName(x) || undefined,
    test: (x, v) => { const c = xfName(x).trim().charAt(0).toUpperCase(); return v === "0-9" ? /[0-9]/.test(c) : v === "other" ? !/[A-Z0-9]/.test(c) : c === v; } },
  length: { get: (x) => xfNum(x?.duration ?? x?.seconds ?? x?.dur ?? (typeof x?.length === "number" ? x.length : undefined)) },
  kind: { get: (x) => (typeof (x?.kind ?? x?.type) === "string" ? x.kind ?? x.type : undefined),
    choices: (xs) => xfDistinct(xs.map((x) => x?.kind ?? x?.type)).map((k) => [k, k]), test: (x, v) => (x?.kind ?? x?.type) === v },
  shape: { get: (x) => (typeof (x?.format ?? x?.orientation) === "string" ? x.format ?? x.orientation : undefined),
    choices: (xs) => xfDistinct(xs.map((x) => x?.format ?? x?.orientation)).map((k) => [k, k]), test: (x, v) => (x?.format ?? x?.orientation) === v },
  changed: { get: (x) => xfDays(x?.updated ?? x?.updated_at ?? x?.modified ?? x?.changed) },
  picture: { get: (x) => (x && ["thumb", "file", "image", "preview", "poster"].some((k) => k in x) ? 1 : undefined),
    test: (x, v) => (v === "yes") === !!(x?.thumb || x?.file || x?.image || x?.preview || x?.poster) },
  maker: { get: (x) => (typeof (x?.builtin ?? x?.built_in) === "boolean" ? 1 : undefined), test: (x, v) => (v === "builtin") === !!(x?.builtin ?? x?.built_in) },
  size: { get: (x) => xfNum(x?.size ?? x?.bytes) },
};
// the filters the menu had before (shown at first): [id, name], gathered from the page itself (fxRowId)
const FX_BASE = (PM().filters || []).filter((f) => pmWhole(f) && f.from_page).map((f) => [f.id, f.name]);
// the extra filters (hidden at first): id, label, icon, get, choices(items) → [[value, name]], test, many
const FX_EXTRA = (PM().filters || []).filter((f) => !(pmWhole(f) && f.from_page)).flatMap((f) => {
  const code = pmWhole(f) && FX_CODE[f.id], listed = Array.isArray(f.choices) ? f.choices.filter(pmWhole) : [];
  if (!code || (!listed.length && !(f.choices_from_items && code.choices))) { pmSkip("filter", f); return []; }
  const num = code.num || code.get, byId = Object.fromEntries(listed.map((c) => [c.id, c]));
  return [{ id: f.id, label: f.name, icon: f.icon || "listshow", get: code.get, many: !!f.choices_from_items,
    choices: f.choices_from_items ? code.choices : () => listed.map((c) => [c.id, c.name]),
    test: (x, v) => (xfRanged(byId[v]) ? xfInRange(num(x), byId[v]) : code.test ? code.test(x, v) : false) }];
});
const FX_EXTRA_BY = Object.fromEntries(FX_EXTRA.map((f) => [f.id, f]));
// how each order reads an item and compares two (the names and where each is offered are in page-menus.json "sorts")
const xsStr = (a, b) => String(a).localeCompare(String(b));
const SX_CODE = {
  az: { get: (x) => xfName(x) || undefined, cmp: (a, b) => xsStr(xfName(a), xfName(b)) },
  za: { get: (x) => xfName(x) || undefined, cmp: (a, b) => xsStr(xfName(b), xfName(a)) },
  newest: { get: (x) => lsWhen(x) || undefined, cmp: (a, b) => (whenMs(lsWhen(b)) || 0) - (whenMs(lsWhen(a)) || 0) },
  oldest: { get: (x) => lsWhen(x) || undefined, cmp: (a, b) => (whenMs(lsWhen(a)) || 0) - (whenMs(lsWhen(b)) || 0) },
  changed: { get: (x) => FX_CODE.changed.get(x), cmp: (a, b) => (FX_CODE.changed.get(a) ?? 1e9) - (FX_CODE.changed.get(b) ?? 1e9) },
  longest: { get: (x) => FX_CODE.length.get(x), cmp: (a, b) => (FX_CODE.length.get(b) ?? -1) - (FX_CODE.length.get(a) ?? -1) },
  shortest: { get: (x) => FX_CODE.length.get(x), cmp: (a, b) => (FX_CODE.length.get(a) ?? 1e9) - (FX_CODE.length.get(b) ?? 1e9) },
  mosttags: { get: xfTags, cmp: (a, b) => (xfTags(b) || []).length - (xfTags(a) || []).length },
  largest: { get: (x) => FX_CODE.size.get(x), cmp: (a, b) => (FX_CODE.size.get(b) ?? -1) - (FX_CODE.size.get(a) ?? -1) },
  namelen: { get: (x) => xfName(x) || undefined, cmp: (a, b) => xfName(a).length - xfName(b).length },
};
// the extra orders (the "more" ones in the file, hidden at first): id, label, the item's value, and how two compare
const SX_EXTRA = (PM().sorts || []).filter((x) => x?.more).flatMap((x) => (pmWhole(x) && SX_CODE[x.id] ? [{ id: x.id, label: x.name, ...SX_CODE[x.id] }] : (pmSkip("order", x), [])));
const SX_EXTRA_BY = Object.fromEntries(SX_EXTRA.map((s) => [s.id, s]));
// the page the picks belong to, and the lists drawn on it this time (XF.round goes up each time the page is drawn: core/router.js)
const XF = { round: 0, seen: [], at: -1 };
const xfPage = () => (typeof view === "object" && view?.page) || location.pathname.split("/")[1] || "home";
const xfPicks = () => (prefs["xf:" + xfPage()] && typeof prefs["xf:" + xfPage()] === "object" ? prefs["xf:" + xfPage()] : {});
const xsPick = () => { const k = prefs["xs:" + xfPage()]; return SX_EXTRA_BY[k] && menuShown("sort", "x:" + k, false) ? k : ""; };
const xfHas = (f, xs) => xs.some((x) => f.get(x) !== undefined && f.get(x) !== null);
// a list on the page goes through here (pageOf, sortList): noted for the menus, then the extra filters and order picked are applied
function xfList(xs) {
  if (!Array.isArray(xs)) return xs;
  if (XF.at !== XF.round) { XF.at = XF.round; XF.seen = []; }
  if (!XF.seen.includes(xs)) XF.seen.push(xs);
  const picks = xfPicks();
  let out = xs;
  Object.entries(picks).forEach(([id, v]) => {
    const f = FX_EXTRA_BY[id];
    if (!f || !v || !menuShown("filters", "x:" + id, false) || !xfHas(f, xs)) return;   // a list whose items lack the field is left alone
    out = out.filter((x) => f.test(x, v));
  });
  const s = SX_EXTRA_BY[xsPick()];
  if (s && xfHas(s, xs)) out = [...out].sort(s.cmp);
  return out;
}
const xfItems = () => (XF.at === XF.round ? XF.seen.flat() : []);
function xfSet(id, v) {
  const p = { ...xfPicks() }; if (v) p[id] = v; else delete p[id];
  if (Object.keys(p).length) prefs["xf:" + xfPage()] = p; else delete prefs["xf:" + xfPage()];
  savePrefs(); if (typeof PG === "object" && PG) PG = {}; FX_OPEN = true; render();
}
// ---- in the Filters pop-up: the extra filters that are shown and that the page's items have, each a row like Status
function xfRows(pop) {
  pop.querySelectorAll(".fx-xf").forEach((r) => r.remove());
  const items = xfItems(), picks = xfPicks(), rows = [];
  FX_EXTRA.forEach((f) => {
    if (!menuShown("filters", "x:" + f.id, false) || !xfHas(f, items)) return;
    const ch = f.choices(items); if (f.many && ch.length < 2 && !picks[f.id]) return;
    const cur = picks[f.id] || "", curL = (ch.find(([v]) => v === cur) || [, "Any"])[1];
    const row = document.createElement("div");
    row.className = "fx-row fx-xf fx-show fx-pick"; row.dataset.xf = f.id; row.dataset.fxid = "x:" + f.id;
    row.innerHTML = `<details class="fx-sub"><summary><span class="fx-ic">${lineIcon(f.icon, 17)}</span><span class="fx-lbl">${esc(f.label)}</span><b class="fx-val">${esc(curL)}</b><span class="tf-caret">▾</span></summary>
      <nav class="fx-opts" role="listbox" aria-label="${esc(f.label)}">${[["", "Any"], ...ch].map(([v, l]) => `<button type="button" role="option" class="re-tab fx-opt ${v === cur ? "on" : ""}" aria-selected="${v === cur}" data-xv="${esc(v)}">${esc(l)}</button>`).join("")}</nav></details>`;
    row.querySelector(".fx-opts").addEventListener("click", (e) => { const b = e.target.closest(".fx-opt"); if (!b) return; e.preventDefault(); if (b.dataset.xv !== cur) xfSet(f.id, b.dataset.xv); else row.querySelector("details").open = false; });
    rows.push(row);
  });
  const before = pop.querySelector(".fx-perpage, .fx-clear-row");
  rows.forEach((r) => (before ? before.before(r) : pop.append(r)));
  // the rows the menu had before: each one hides when it is turned off in Site Settings
  pop.querySelectorAll(".fx-row[data-fxid]:not(.fx-xf)").forEach((r) => { r.hidden = !menuShown("filters", r.dataset.fxid); });
}
// the extra filters that are on (for the badge, the glow and Remove all filters: fxActive)
function xfActive(main) { return Object.entries(xfPicks()).filter(([id, v]) => v && FX_EXTRA_BY[id] && menuShown("filters", "x:" + id, false))
  .map(([id]) => ({ key: "xf:" + id, el: main.querySelector(`.fx-xf[data-xf="${id}"]`) || main.querySelector(".fx-menu") || main, n: 1, off: () => xfSet(id, "") })); }
// the id of a filter row that the menu gathered from the page (for Site Settings): fxRowId(kind, element)
function fxRowId(kind, el) {
  if (kind === "Select") return el.matches(".f-created") ? "created" : el.matches(".f-project") || /^project$/i.test(fxSelectLabel(el)) ? "project" : "show";
  return { Tags: "tags", Accuracy: "accuracy", Hidden: "hidden", Meaning: "meaning" }[kind] || "show";
}
// ---- in the Sort pop-up: the page's own orders that are shown, then the extra orders that are shown (and fit the items)
function sxSeen(labels) {   // the orders pages offer, remembered so Site Settings can list them
  const was = prefs.menuSeenSort || [], add = labels.filter((l) => l && !was.includes(l));
  if (add.length) { prefs.menuSeenSort = [...was, ...add].slice(-120); savePrefs(); }
}
function sxExtras() {
  const items = xfItems(), cur = xsPick();
  const xs = SX_EXTRA.filter((s) => menuShown("sort", "x:" + s.id, false) && xfHas(s, items));
  return { cur, html: xs.length ? `<div class="sx-sep muted">More orders</div>` + xs.map((s) => `<button type="button" role="menuitemradio" class="sx-opt sx-x ${s.id === cur ? "on" : ""}" aria-checked="${s.id === cur}" data-xs="${s.id}"><span class="sx-tick">${s.id === cur ? "✓" : ""}</span>${esc(s.label)}</button>`).join("") : "" };
}
function xsSet(id) { if (id) prefs["xs:" + xfPage()] = id; else delete prefs["xs:" + xfPage()]; savePrefs(); if (typeof PG === "object" && PG) PG = {}; render(); }
// ---- Contents: parts every card can show, added to every page's list, hidden on the cards and in the menu at first. ctWhen
// (ui/card-contents.js) draws them on the card when the item has the field.
// keys start x- so they never meet a page's own part of the same name (Aspects has its own "id"); from page-menus.json "every_card"
const CT_EXTRA = (PM().every_card || []).filter(pmWhole).map((p) => [p.id, p.name, p.hidden !== false]);
function ctExtraHtml(x) {
  if (!x || typeof x !== "object") return "";
  const d = FX_CODE.changed.get(x), ch = x.updated ?? x.updated_at ?? x.modified ?? x.changed, b = FX_CODE.size.get(x), w = typeof x.text === "string" ? x.text.trim().split(/\s+/).filter(Boolean).length : 0;
  return (x.id ? `<span class="muted ct-x" data-ct="x-id">Id ${esc(String(x.id))}</span>` : "")
    + (d != null ? `<span class="muted ct-x" data-ct="x-changed">Changed ${esc(fmtDate(ch))}</span>` : "")
    + (b != null && typeof fmtBytes === "function" ? `<span class="muted ct-x" data-ct="x-size">${esc(fmtBytes(b))}</span>` : "")
    + (x.width && x.height ? `<span class="muted ct-x" data-ct="x-dims">${esc(String(x.width))}×${esc(String(x.height))}</span>` : "")
    + (w ? `<span class="muted ct-x" data-ct="x-words">${w} word${w === 1 ? "" : "s"}</span>` : "");
}
function ctFieldsOf(page) { const own = CARD_FIELDS[page] || [], ids = new Set(own.map(([f]) => f)); return own.concat(CT_EXTRA.filter(([f]) => !ids.has(f))); }
const ctExtraIds = new Set(CT_EXTRA.map(([f]) => f));
function ctShownInMenu(page, f) { return menuShown("contents", page + ":" + f, !ctExtraIds.has(f) || (CARD_FIELDS[page] || []).some(([g]) => g === f)); }

ctStyle();   // again, now that the extra parts are known (card-contents.js drew it once before this file loaded)
