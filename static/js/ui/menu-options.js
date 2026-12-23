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
// the filters the menu had before (shown at first)
const FX_BASE = [["collection", "Collection or category (the page's tabs)"], ["tags", "Tags"], ["accuracy", "Accuracy"], ["hidden", "Show hidden / Hide faulty"],
  ["meaning", "Semantic search"], ["show", "Show / Status menus"], ["project", "Project"], ["created", "Created"], ["perpage", "Per page"]];
const xfName = (x) => String(x?.name ?? x?.title ?? x?.label ?? "");
const xfNum = (v) => (v == null || v === "" || isNaN(Number(v)) ? undefined : Number(v));
const xfTags = (x) => (Array.isArray(x?.tags) ? x.tags : undefined);
const xfDays = (v) => { const t = whenMs(v); return isNaN(t) ? undefined : (Date.now() - t) / 864e5; };
const xfDistinct = (vals, max = 30) => [...new Set(vals.filter((v) => typeof v === "string" && v.trim()))].sort().slice(0, max);
// the extra filters (hidden at first): id, name, picture, the item's value, the choices (from the items on the page), and the test
const FX_EXTRA = [
  { id: "hastags", label: "Has tags", icon: "tagfilter", get: xfTags, choices: () => [["yes", "Has tags"], ["no", "No tags"]], test: (x, v) => (v === "yes") === !!(xfTags(x) || []).length },
  { id: "tagcount", label: "Number of tags", icon: "tagfilter", get: xfTags, choices: () => [["1", "1 tag"], ["2-4", "2 to 4"], ["5+", "5 or more"]],
    test: (x, v) => { const n = (xfTags(x) || []).length; return v === "1" ? n === 1 : v === "2-4" ? n >= 2 && n <= 4 : n >= 5; } },
  { id: "desc", label: "Description", icon: "contents", get: (x) => x?.desc ?? x?.description, choices: () => [["yes", "Has a description"], ["no", "No description"]],
    test: (x, v) => (v === "yes") === !!String(x?.desc ?? x?.description ?? "").trim() },
  { id: "letter", label: "Name starts with", icon: "all", get: (x) => xfName(x) || undefined,
    choices: () => [..."ABCDEFGHIJKLMNOPQRSTUVWXYZ"].map((c) => [c, c]).concat([["0-9", "0–9"], ["other", "Other"]]),
    test: (x, v) => { const c = xfName(x).trim().charAt(0).toUpperCase(); return v === "0-9" ? /[0-9]/.test(c) : v === "other" ? !/[A-Z0-9]/.test(c) : c === v; } },
  { id: "length", label: "Length", icon: "compiling", get: (x) => xfNum(x?.duration ?? x?.seconds ?? x?.dur ?? (typeof x?.length === "number" ? x.length : undefined)),
    choices: () => [["s", "Under 30 s"], ["m", "30 s to 2 min"], ["l", "2 to 10 min"], ["xl", "Over 10 min"]],
    test: (x, v) => { const d = FX_EXTRA_BY.length.get(x); if (d == null) return false; return v === "s" ? d < 30 : v === "m" ? d >= 30 && d < 120 : v === "l" ? d >= 120 && d <= 600 : d > 600; } },
  { id: "kind", label: "Kind", icon: "listshow", get: (x) => (typeof (x?.kind ?? x?.type) === "string" ? x.kind ?? x.type : undefined), many: true,
    choices: (xs) => xfDistinct(xs.map((x) => x?.kind ?? x?.type)).map((k) => [k, k]), test: (x, v) => (x?.kind ?? x?.type) === v },
  { id: "shape", label: "Shape", icon: "listshow", get: (x) => (typeof (x?.format ?? x?.orientation) === "string" ? x.format ?? x.orientation : undefined), many: true,
    choices: (xs) => xfDistinct(xs.map((x) => x?.format ?? x?.orientation)).map((k) => [k, k]), test: (x, v) => (x?.format ?? x?.orientation) === v },
  { id: "changed", label: "Last changed", icon: "compiling", get: (x) => xfDays(x?.updated ?? x?.updated_at ?? x?.modified ?? x?.changed),
    choices: () => [["today", "Today"], ["week", "Last 7 days"], ["month", "Last 30 days"], ["older", "Over 30 days ago"]],
    test: (x, v) => { const d = FX_EXTRA_BY.changed.get(x); if (d == null) return false; return v === "today" ? d < 1 : v === "week" ? d <= 7 : v === "month" ? d <= 30 : d > 30; } },
  { id: "picture", label: "Picture", icon: "eye", get: (x) => (x && ["thumb", "file", "image", "preview", "poster"].some((k) => k in x) ? 1 : undefined),
    choices: () => [["yes", "Has a picture"], ["no", "No picture"]], test: (x, v) => (v === "yes") === !!(x?.thumb || x?.file || x?.image || x?.preview || x?.poster) },
  { id: "maker", label: "Made by", icon: "projects", get: (x) => (typeof (x?.builtin ?? x?.built_in) === "boolean" ? 1 : undefined),
    choices: () => [["builtin", "Built in"], ["yours", "Yours"]], test: (x, v) => (v === "builtin") === !!(x?.builtin ?? x?.built_in) },
  { id: "size", label: "File size", icon: "listshow", get: (x) => xfNum(x?.size ?? x?.bytes),
    choices: () => [["s", "Under 1 MB"], ["m", "1 to 10 MB"], ["l", "Over 10 MB"]],
    test: (x, v) => { const b = FX_EXTRA_BY.size.get(x); if (b == null) return false; return v === "s" ? b < 1e6 : v === "m" ? b >= 1e6 && b <= 1e7 : b > 1e7; } },
];
const FX_EXTRA_BY = Object.fromEntries(FX_EXTRA.map((f) => [f.id, f]));
// the extra orders (hidden at first): id, name, the item's value, and how two compare
const xsStr = (a, b) => String(a).localeCompare(String(b));
const SX_EXTRA = [
  { id: "az", label: "Name A–Z", get: (x) => xfName(x) || undefined, cmp: (a, b) => xsStr(xfName(a), xfName(b)) },
  { id: "za", label: "Name Z–A", get: (x) => xfName(x) || undefined, cmp: (a, b) => xsStr(xfName(b), xfName(a)) },
  { id: "newest", label: "Newest first", get: (x) => lsWhen(x) || undefined, cmp: (a, b) => (whenMs(lsWhen(b)) || 0) - (whenMs(lsWhen(a)) || 0) },
  { id: "oldest", label: "Oldest first", get: (x) => lsWhen(x) || undefined, cmp: (a, b) => (whenMs(lsWhen(a)) || 0) - (whenMs(lsWhen(b)) || 0) },
  { id: "changed", label: "Changed most recently", get: (x) => FX_EXTRA_BY.changed.get(x), cmp: (a, b) => (FX_EXTRA_BY.changed.get(a) ?? 1e9) - (FX_EXTRA_BY.changed.get(b) ?? 1e9) },
  { id: "longest", label: "Longest first", get: (x) => FX_EXTRA_BY.length.get(x), cmp: (a, b) => (FX_EXTRA_BY.length.get(b) ?? -1) - (FX_EXTRA_BY.length.get(a) ?? -1) },
  { id: "shortest", label: "Shortest first", get: (x) => FX_EXTRA_BY.length.get(x), cmp: (a, b) => (FX_EXTRA_BY.length.get(a) ?? 1e9) - (FX_EXTRA_BY.length.get(b) ?? 1e9) },
  { id: "mosttags", label: "Most tags first", get: xfTags, cmp: (a, b) => (xfTags(b) || []).length - (xfTags(a) || []).length },
  { id: "largest", label: "Largest file first", get: (x) => FX_EXTRA_BY.size.get(x), cmp: (a, b) => (FX_EXTRA_BY.size.get(b) ?? -1) - (FX_EXTRA_BY.size.get(a) ?? -1) },
  { id: "namelen", label: "Shortest name first", get: (x) => xfName(x) || undefined, cmp: (a, b) => xfName(a).length - xfName(b).length },
];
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
// keys start x- so they never meet a page's own part of the same name (Aspects has its own "id")
const CT_EXTRA = [["x-id", "Id", true], ["x-changed", "Last changed", true], ["x-size", "File size", true], ["x-dims", "Picture size", true], ["x-words", "Number of words", true]];
function ctExtraHtml(x) {
  if (!x || typeof x !== "object") return "";
  const d = FX_EXTRA_BY.changed.get(x), ch = x.updated ?? x.updated_at ?? x.modified ?? x.changed, b = FX_EXTRA_BY.size.get(x), w = typeof x.text === "string" ? x.text.trim().split(/\s+/).filter(Boolean).length : 0;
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
