// ---- Site Settings → Page menus (2026-12-21, owner): which options the Filters, Sort and Contents menus show, one slider for
// each. The options the menus had before start On; the ones added in ui/menu-options.js start Off. Kept in prefs.menuShow.
const MS_HELP = {
  filters: "Turn each filter on or off in the Filters menu of every page. The filters the menu always had start on; the extra ones start off. A filter only shows on a page whose items have what it filters by (a length, tags, a kind…). A filter you turn off stops showing once it isn't filtering; while it is on, it stays in the menu so you can turn it off (or use Remove all filters).",
  sort: "Turn each order on or off in the Sort menu of every page. The orders pages offer start on (the list fills in as you open pages with a Sort button); the extra orders start off and work on any list whose items have what they sort by. The order you picked always stays in its menu.",
  contents: "Turn each part on or off in the Contents menu of each page. Off takes the part out of the menu; the cards keep showing or hiding it as you last ticked it there. The extra parts (id, last change, file size, picture size, number of words) start off and show on a card only when its item has them.",
};
const msHelp = (k) => help(MS_HELP[k], { inside: true, label: "What is this?" });
const msRow = (kind, id, label, on, note = "") => `<label class="ss-row ms-row"><span><b>${esc(label)}</b>${note ? `<div class="muted" style="font-size:var(--size-small)">${esc(note)}</div>` : ""}</span><input type="checkbox" role="switch" data-onoff data-mk="${esc(kind)}" data-mid="${esc(id)}" ${on ? "checked" : ""}></label>`;
const msHead = (kind, title) => `<div class="row ms-head" style="gap:6px;align-items:center;margin:4px 0 8px"><span class="muted">${esc(title)}</span>${msHelp(kind)}<span class="grow"></span><button type="button" class="ghost small" data-ms-reset="${esc(kind)}" data-tip="Every option back to how it started">Restore defaults</button></div>`;
const msRows = (rows) => `<div class="ms-rows">${rows.join("")}</div>`;
const msSub = (t) => `<div class="muted ms-sub" style="margin:10px 0 4px;font-size:var(--size-small);text-transform:uppercase;letter-spacing:.04em">${esc(t)}</div>`;
const MS_PAGE_NAMES = { movements: "Movements", poses: "Poses", aspects: "Aspects", templates: "Templates", blocks: "Template blocks", images: "Images", videos: "Videos",
  audio: "Audio", watermarks: "Watermarks", captions: "Captions", hashtags: "Hashtags", generations: "Videos and All generations" };
const msPageName = (p) => MS_PAGE_NAMES[p] || p.replace(/[-_]/g, " ").replace(/^./, (c) => c.toUpperCase());
function msWire(box) {
  box.addEventListener("change", (e) => {
    const c = e.target.closest("[data-mk]"); if (!c) return;
    menuShowSet(c.dataset.mk, c.dataset.mid, c.checked);
    if (c.dataset.mk === "contents") ctStyle();
    render();
  });
  box.querySelectorAll("[data-ms-reset]").forEach((b) => b.onclick = () => {
    const m = { ...(prefs.menuShow || {}) }; delete m[b.dataset.msReset]; prefs.menuShow = m; savePrefs(); render(); ssPanelsRedraw();
  });
}
SITE_SETTINGS.push(
  { id: "menus-filters", group: "menus", sub: "Filters", say: "What the Filters button above a list offers.", panel: {
    render: () => msHead("filters", "One switch for each filter.") + msSub("Filters the menu always had")
      + msRows(FX_BASE.map(([id, l]) => msRow("filters", id, l, menuShown("filters", id))))
      + msSub("More filters") + msRows(FX_EXTRA.map((f) => msRow("filters", "x:" + f.id, f.label, menuShown("filters", "x:" + f.id, false)))),
    wire: msWire } },
  { id: "menus-sort", group: "menus", sub: "Sort", say: "What the Sort button above a list offers.", panel: {
    render: () => { const seen = prefs.menuSeenSort || [];
      return msHead("sort", "One switch for each order.") + msSub("Orders pages offer")
        + (seen.length ? msRows(seen.map((l) => msRow("sort", "own:" + l, l, menuShown("sort", "own:" + l)))) : `<div class="muted" style="font-size:var(--size-small)">Open a page with a Sort button and its orders appear here.</div>`)
        + msSub("More orders") + msRows(SX_EXTRA.map((s) => msRow("sort", "x:" + s.id, s.label, menuShown("sort", "x:" + s.id, false)))); },
    wire: msWire } },
  { id: "menus-contents", group: "menus", sub: "Contents", say: "What each page's cards can show.", panel: {
    render: () => msHead("contents", "Open a page to pick its parts.") + Object.keys(CARD_FIELDS).map((pg) => `<details class="ms-page"><summary><b>${esc(msPageName(pg))}</b></summary>
      ${msRows(ctFieldsOf(pg).map(([f, l]) => msRow("contents", pg + ":" + f, l, ctShownInMenu(pg, f))))}</details>`).join(""),
    wire: msWire } },
);
