// Tag filters, your own tags, and lists shown in pages.
const TAGF_NOT = {};   // key → tags left out (⊘ on a tag: "not rigged")
// TAGF[key] = the tags picked (a list; [] = all). Each tag picked narrows the list: what's shown has every one of them.
// (2026-12-12, owner: several tags at once; before, picking a second tag replaced the first.)
const tfPicked = (key) => { const v = TAGF[key]; return Array.isArray(v) ? v : v ? [v] : []; };
function tagFilter(key, items, tagsOf) {
  const count = {};
  items.forEach((x) => new Set(tagsOf(x)).forEach((t) => { count[t] = (count[t] || 0) + 1; }));
  const tags = Object.keys(count).sort((a, b) => count[b] - count[a] || a.localeCompare(b));
  const on = tfPicked(key).filter((t) => count[t]), not = (TAGF_NOT[key] ||= new Set());
  TAGF[key] = on;
  [...not].forEach((t) => { if (!count[t]) not.delete(t); });
  const kept = items.filter((x) => !tagsOf(x).some((t) => not.has(t)));
  const list = on.length ? kept.filter((x) => { const ts = tagsOf(x); return on.every((t) => ts.includes(t)); }) : kept;
  return { on, not, list,
    html: tags.length ? `<details class="im-filter" data-tf="${esc(key)}" ${TAGF_OPEN[key] ? "open" : ""}><summary data-tip="Filter by tag" aria-label="Filter by tag">${lineIcon("tagfilter", 17)}${on.length ? ` <b class="tf-n" data-tip="${on.map(esc).join(" + ")}">${on.length}</b>` : ""}${not.size ? ` <b class="tf-not-sum" data-tip="Left out: ${[...not].map(esc).join(", ")}">−${not.size}</b>` : ""} <span class="tf-caret">▾</span>${on.length || not.size ? `<button type="button" class="ghost small im-filter-clear" data-tip="Show all again">✕ Clear</button>` : ""}</summary>
      <div class="im-tagbar">${tagFind(tags.length)}<button type="button" class="tog" data-tftag="" aria-pressed="${!on.length}">All <span class="muted">${items.length}</span></button>${tags.map((t) => `<span class="tf-pair ${not.has(t) ? "is-not" : ""}"><button type="button" class="tog" data-tftag="${esc(t)}" aria-pressed="${on.includes(t)}" data-tip="${on.includes(t) ? `Stop filtering by “${esc(t)}”` : on.length ? `Also only “${esc(t)}”` : `Only “${esc(t)}”`}">${esc(t)} <span class="muted">${count[t]}</span></button><button type="button" class="tf-not" data-tfnot="${esc(t)}" aria-pressed="${not.has(t)}" data-tip="${not.has(t) ? `Show “${esc(t)}” again` : `Leave out everything tagged “${esc(t)}”`}" aria-label="Leave out ${esc(t)}">⊘</button></span>`).join("")}</div>
      <div class="muted tf-help">Tick several to see only what has all of them. ⊘ leaves a tag out. In searches, “-word” leaves it out too.</div></details>` : "" };
}
function wireTagFilter(key, redraw) {
  const d = $(`.im-filter[data-tf="${CSS.escape(key)}"]`);
  if (!d) return;
  // a tag adds itself to the ones picked (or takes itself off) and the list stays open for the next; All shows everything and folds it
  const toggle = (t) => { const on = tfPicked(key); TAGF[key] = on.includes(t) ? on.filter((x) => x !== t) : [...on, t]; TAGF_NOT[key]?.delete(t); TAGF_OPEN[key] = true; redraw(); };
  const all = () => { TAGF[key] = []; TAGF_OPEN[key] = false; redraw(); };
  $$("[data-tftag]", d).forEach((b) => b.onclick = () => b.dataset.tftag ? toggle(b.dataset.tftag) : all());
  $$("[data-tfnot]", d).forEach((b) => b.onclick = () => { const not = (TAGF_NOT[key] ||= new Set()), t = b.dataset.tfnot; if (not.has(t)) not.delete(t); else { not.add(t); TAGF[key] = tfPicked(key).filter((x) => x !== t); } TAGF_OPEN[key] = true; redraw(); });
  $(".im-filter-clear", d)?.addEventListener("click", (e) => { e.preventDefault(); e.stopPropagation(); TAGF_NOT[key]?.clear(); all(); });
  d.addEventListener("toggle", () => { TAGF_OPEN[key] = d.open; });
  // a click outside folds the list. (2026-12-21, owner: "Remove all filters still does not work") Not a click elsewhere in the
  // Filters pop-up: folding the tag list there on mouse down moved the rows under it up (Remove all filters is the last row), so the
  // mouse came up over another row and the click never happened. The pop-up folds its own sections (one open at a time).
  // (the listener that does it is set once, at the end of this file)
}
// Your own tags on something (an image, audio, a template or block): a pop-up; save(text) saves "a, b, c".
function editTags(name, tags, save) {
  modal(`<h2>Tags of “${esc(name)}”</h2>${tagEditor("tags", (tags || []).join(", "))}
    <div class="muted" style="font-size:var(--size-small);margin-top:6px">Your own tags, to filter by. Tags like “built in”, “yours”, “music” or “svg” are added by themselves.</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  (fd) => save(String(fd.get("tags") || "")).then(() => true).catch(() => false));
  wireTagEditors($("#modal-body"));
  setTimeout(() => $("#modal-body .tag-in")?.focus(), 0);
}
const IMG_AUTO = ["picture", "svg", "animation", "rigged", "hidden", ...libraryTags("images"), "uploaded", "background removal"];   // (2027-01-02) the libraries' tags from sources.json
const VID_AUTO = ["video", "uploaded", ...libraryTags("videos")];
const imgTagsOf = (x) => [x.kind === "svg" ? "svg" : x.kind === "lottie" ? "animation" : "picture", ...(x.rig ? ["rigged"] : []), ...(x.hidden ? ["hidden"] : []),
  ...srcTagsOf(x), ...(x.tags || [])];   // where it came from: its source tags (2026-12-17: several, in general names), shown as tags here
let SHOW_HIDDEN = false;   // Catalog → Images: also the hidden ones (pictures without their background, made from another)
const userTag = (t, auto) => (Array.isArray(t) ? t : t ? [t] : []).filter((x) => !auto.includes(x) && !allSourceTags().includes(x)).slice(0, studioLimit("tags")).join(", ");   // the tags picked in the filter that new files can get ("a, b")
// Long lists come in pages of 20 (images per section, audio, templates, each folder of Template blocks): only that
// page's cards are put on the page (and their pictures loaded); changing page lets the old ones go. PG = {list key: page}.
let PER_PAGE = (Number(prefs.perPage) >= 1 && Number(prefs.perPage) <= 500) ? Number(prefs.perPage) : 20;   // (2026-12-18) chosen in the Filters pop-up ("Per page"), kept in the address as ?per_page=
let PG = {};
function pageOf(key, xs, focusId = "") {   // focusId: show the page that has it (a video you jumped to)
  // (2026-12-21) the extra filters and orders picked in Filters / Sort (ui/menu-options.js); not in Recently deleted, a pop-up over the page
  if (typeof xfList === "function" && key !== "bin") xs = xfList(xs);
  const fi = focusId ? xs.findIndex((x) => x.id === focusId) : -1;
  if (fi >= 0) PG[key] = Math.floor(fi / PER_PAGE) + 1;
  const n = Math.max(1, Math.ceil(xs.length / PER_PAGE)), p = Math.min(Math.max(1, PG[key] || 1), n);
  PG[key] = p;
  return { items: xs.slice((p - 1) * PER_PAGE, p * PER_PAGE), p, n, from: xs.length ? (p - 1) * PER_PAGE + 1 : 0, to: Math.min(xs.length, p * PER_PAGE), total: xs.length };
}
// A list's page bar: ← Previous, "Page [n] of N" (type a page and press Enter or Go), Next →, and which ones are shown.
// Shown above and below the list when it has more than one page. The list's heading carries data-pg-anchor="<key>".
function pageBar(key, pg, total) {
  if (pg.n < 2) return "";
  return `<div class="im-pager" data-pgkey="${esc(key)}">
    <button type="button" class="ghost small pg-prev" data-pg="${pg.p - 1}" ${pg.p <= 1 ? "disabled" : ""}>← Previous</button>
    <span class="pg-mid">Page <input type="number" class="pg-in" min="1" max="${pg.n}" value="${pg.p}" aria-label="Page number" data-nodirty> of ${pg.n}
      <button type="button" class="ghost small pg-go" data-tip="Go to the page you typed">Go</button></span>
    <button type="button" class="ghost small pg-next" data-pg="${pg.p + 1}" ${pg.p >= pg.n ? "disabled" : ""}>Next →</button>
    <span class="muted pg-info">${pg.from}–${pg.to} of ${pg.total ?? total}</span></div>`;   // the total after the extra filters
}
// Wires every page bar inside root: a new page is drawn by redraw(), then its heading is scrolled to.
function wirePageBars(root, redraw) {
  $$(".im-pager", root).forEach((bar) => {
    const key = bar.dataset.pgkey, inp = $(".pg-in", bar), max = Number(inp.max);
    const to = (k) => { PG[key] = k; redraw(key); $(`[data-pg-anchor="${CSS.escape(key)}"]`)?.scrollIntoView({ block: "start", behavior: "smooth" }); };
    const typed = () => { const k = Math.round(Number(inp.value)); if (!k || k < 1 || k > max) { toast(`Pages go from 1 to ${max}.`); inp.value = PG[key]; return; } if (k !== PG[key]) to(k); };
    $$("[data-pg]", bar).forEach((b) => b.onclick = () => to(Number(b.dataset.pg)));
    $(".pg-go", bar).onclick = typed;
    inp.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); typed(); } };
  });
}
// a click outside an open tag list folds it, but not a click elsewhere in the same Filters pop-up (2026-12-21, see above)
document.addEventListener("mousedown", (e) => { $$(".im-filter[open]").forEach((x) => { const pop = x.closest(".fx-pop"); if (!x.contains(e.target) && !(pop && pop.contains(e.target))) { x.open = false; } }); });
