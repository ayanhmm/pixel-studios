// ---- Long dropdowns get a search (2026-11-30): pressing a <select> with more than 12 choices opens a list with a
// search box on top (shown only while it's open) instead of the plain menu. Typing narrows it; arrows move, Enter picks,
// Escape closes. Picking sets the select's value and sends "input" and "change", so everything wired to it still works.
const SEL_SEARCH_MIN = 10;   // more than 10 choices: the searchable list, 10 tall, the rest by scrolling
let SEL_POP = null;
function closeSelPop() { SEL_POP?.el.remove(); SEL_POP = null; }
function openSelPop(sel) {
  closeSelPop();
  const opts = [...sel.options].map((o) => ({ v: o.value, t: o.textContent.trim(), g: o.parentElement.tagName === "OPTGROUP" ? o.parentElement.label : "", dis: o.disabled }));
  const el = document.createElement("div");
  el.className = "sel-pop";
  // (code review 2026-12-08 #43) a combobox for screen readers: the highlighted choice is announced (active descendant)
  const named = sel.getAttribute("aria-label") || sel.labels?.[0]?.textContent?.trim() || "the choices";
  el.innerHTML = `<input type="search" class="sel-q" placeholder="Search ${opts.length} choices…" aria-label="Search ${esc(named)}" role="combobox" aria-expanded="true" aria-autocomplete="list" aria-controls="sel-pop-list"><div class="sel-list" id="sel-pop-list" role="listbox" aria-label="${esc(named)}"></div>`;
  (sel.closest("dialog") || document.body).appendChild(el);
  const r = sel.getBoundingClientRect(), below = window.innerHeight - r.bottom;
  Object.assign(el.style, { left: `${Math.max(6, Math.min(r.left, window.innerWidth - Math.max(r.width, 260) - 6))}px`, minWidth: `${Math.max(r.width, 260)}px`,
    ...(below > 360 || below > r.top ? { top: `${r.bottom + 2}px`, maxHeight: `${Math.max(180, Math.min(360, below - 12))}px` } : { bottom: `${window.innerHeight - r.top + 2}px`, maxHeight: `${Math.max(180, Math.min(360, r.top - 12))}px` }) });
  const list = $(".sel-list", el), q = $(".sel-q", el);
  let at = 0, shown = [];
  const draw = () => {
    const w = q.value.trim().toLowerCase();
    shown = opts.filter((o) => wordsMatch(w, `${o.t} ${o.g}`));
    at = Math.max(0, Math.min(at, shown.length - 1));
    let g = null;
    list.innerHTML = shown.map((o, i) => { const head = o.g !== g ? `<div class="sel-g">${esc(o.g)}</div>` : ""; g = o.g;
      return `${o.g ? head : ""}<div class="sel-o ${o.v === sel.value ? "cur" : ""} ${i === at ? "at" : ""} ${o.dis ? "dis" : ""}" role="option" id="sel-pop-o${i}" aria-selected="${i === at}" ${o.dis ? `aria-disabled="true"` : ""} data-i="${i}">${esc(o.t) || "&nbsp;"}</div>`; }).join("") || `<div class="sel-none muted">${NOTHING}</div>`;
    if (shown.length) q.setAttribute("aria-activedescendant", `sel-pop-o${at}`); else q.removeAttribute("aria-activedescendant");
    list.querySelector(".at")?.scrollIntoView({ block: "nearest" });
  };
  const pick = (o) => { if (!o || o.dis) return; closeSelPop(); if (sel.value !== o.v) { sel.value = o.v; sel.dispatchEvent(new Event("input", { bubbles: true })); sel.dispatchEvent(new Event("change", { bubbles: true })); } sel.focus(); };
  at = Math.max(0, opts.findIndex((o) => o.v === sel.value));
  draw();
  list.addEventListener("mousedown", (e) => { e.preventDefault(); const d = e.target.closest("[data-i]"); if (d) pick(shown[Number(d.dataset.i)]); });
  q.addEventListener("input", () => { at = 0; draw(); });
  q.addEventListener("keydown", (e) => {
    if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); at = Math.max(0, Math.min(shown.length - 1, at + (e.key === "ArrowDown" ? 1 : -1))); draw(); }
    else if (e.key === "Enter") { e.preventDefault(); pick(shown[at]); }
    else if (e.key === "Escape") { e.preventDefault(); e.stopPropagation(); closeSelPop(); sel.focus(); }
  });
  SEL_POP = { el, sel };
  setTimeout(() => q.focus(), 0);
}
document.addEventListener("mousedown", (e) => {
  const sel = e.target.closest?.("select");
  if (SEL_POP && !sel && SEL_POP.sel === e.target.closest?.(".vis-btn")) return;   // the open tick-list's own button: its click opens or closes it
  if (SEL_POP && !e.target.closest(".sel-pop")) { const same = SEL_POP.sel === sel; closeSelPop(); if (same) { e.preventDefault(); return; } }
  if (!sel || sel.multiple || sel.disabled || sel.options.length <= SEL_SEARCH_MIN || sel.dataset.plain != null) return;
  e.preventDefault();
  sel.focus();
  openSelPop(sel);
}, true);
document.addEventListener("keydown", (e) => {   // Space or Alt+↓ on a long dropdown opens the searchable list too
  const sel = e.target.closest?.("select");
  if (!sel || sel.multiple || sel.options.length <= SEL_SEARCH_MIN || sel.dataset.plain != null) return;
  if (e.key === " " || (e.altKey && e.key === "ArrowDown")) { e.preventDefault(); openSelPop(sel); }
}, true);
window.addEventListener("scroll", (e) => { if (SEL_POP && !e.target.closest?.(".sel-pop")) closeSelPop(); }, true);
window.addEventListener("resize", closeSelPop);
// The project picker's search: typing keeps the projects that match (their folders open while searching).
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".pp-q");
  if (!q) return;
  const w = q.value.trim(), menu = q.closest(".pp-menu");
  filterShown(w, $$(".pp-item", menu), { into: menu });
  $$("details", menu).forEach((d) => { if (w) d.open = true; d.hidden = !!w && !$$(".pp-item", d).some((b) => !b.hidden); });
});
// A box at the start of a row of tag buttons: typing keeps only the tags that match (Enter picks the only one left).
const tagFind = (n) => n > 6 ? `<input type="search" class="tag-q" placeholder="Find a tag (${n})…" aria-label="Find a tag" data-nodirty>` : "";
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q) return;
  filterShown(q.value, $$(".tog", q.parentElement).filter((b) => b.dataset.tftag || b.dataset.ipt), { text: (b) => b.dataset.tftag || b.dataset.ipt, box: (b) => b.closest(".tf-pair") || b, into: q.parentElement });   // ("All" always stays)
});
document.addEventListener("keydown", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q || e.key !== "Enter") return;
  e.preventDefault();
  const left = $$(".tog", q.parentElement).filter((b) => !(b.closest(".tf-pair") || b).hidden && (b.dataset.tftag || b.dataset.ipt));
  if (left.length === 1) left[0].click();
});
const TAGF_NOT = {};   // key → tags left out (⊘ on a tag: "not rigged")
function tagFilter(key, items, tagsOf) {
  const count = {};
  items.forEach((x) => new Set(tagsOf(x)).forEach((t) => { count[t] = (count[t] || 0) + 1; }));
  const tags = Object.keys(count).sort((a, b) => count[b] - count[a] || a.localeCompare(b));
  if (TAGF[key] && !count[TAGF[key]]) TAGF[key] = "";
  const on = TAGF[key] || "", not = (TAGF_NOT[key] ||= new Set());
  [...not].forEach((t) => { if (!count[t]) not.delete(t); });
  const kept = items.filter((x) => !tagsOf(x).some((t) => not.has(t)));
  return { on, not, list: on ? kept.filter((x) => tagsOf(x).includes(on)) : kept,
    html: tags.length ? `<details class="im-filter" data-tf="${esc(key)}" ${TAGF_OPEN[key] ? "open" : ""}><summary>🏷 Filter by tag: <b>${on ? esc(on) : "All"}</b>${not.size ? ` <b class="tf-not-sum">not ${[...not].map(esc).join(", not ")}</b>` : ""} <span class="muted">${on ? kept.filter((x) => tagsOf(x).includes(on)).length : kept.length}</span>${on || not.size ? `<button type="button" class="ghost small im-filter-clear" data-tip="Show all again">✕ Clear</button>` : ""}</summary>
      <div class="im-tagbar">${tagFind(tags.length)}<button type="button" class="tog" data-tftag="" aria-pressed="${!on}">All <span class="muted">${items.length}</span></button>${tags.map((t) => `<span class="tf-pair ${not.has(t) ? "is-not" : ""}"><button type="button" class="tog" data-tftag="${esc(t)}" aria-pressed="${on === t}">${esc(t)} <span class="muted">${count[t]}</span></button><button type="button" class="tf-not" data-tfnot="${esc(t)}" aria-pressed="${not.has(t)}" data-tip="${not.has(t) ? `Show “${esc(t)}” again` : `Leave out everything tagged “${esc(t)}”`}" aria-label="Leave out ${esc(t)}">⊘</button></span>`).join("")}</div>
      <div class="muted" style="font-size:11px;margin-top:4px">⊘ leaves a tag out (not rigged, not voiceover). In searches, “-word” or “not word” leaves it out too.</div></details>` : "" };
}
function wireTagFilter(key, redraw) {
  const d = $(`.im-filter[data-tf="${CSS.escape(key)}"]`);
  if (!d) return;
  const pick = (t) => { TAGF[key] = t; TAGF_OPEN[key] = false; redraw(); };
  $$("[data-tftag]", d).forEach((b) => b.onclick = () => pick(b.dataset.tftag));
  $$("[data-tfnot]", d).forEach((b) => b.onclick = () => { const not = (TAGF_NOT[key] ||= new Set()), t = b.dataset.tfnot; if (not.has(t)) not.delete(t); else { not.add(t); if (TAGF[key] === t) TAGF[key] = ""; } TAGF_OPEN[key] = true; redraw(); });
  $(".im-filter-clear", d)?.addEventListener("click", (e) => { e.preventDefault(); e.stopPropagation(); TAGF_NOT[key]?.clear(); pick(""); });
  d.addEventListener("toggle", () => { TAGF_OPEN[key] = d.open; });
}
// Your own tags on something (an image, audio, a template or block): a pop-up; save(text) saves "a, b, c".
function editTags(name, tags, save) {
  modal(`<h2>Tags of “${esc(name)}”</h2>${tagEditor("tags", (tags || []).join(", "))}
    <div class="muted" style="font-size:12px;margin-top:6px">Your own tags, to filter by. Tags like “built in”, “yours”, “music” or “svg” are added by themselves.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  (fd) => save(String(fd.get("tags") || "")).then(() => true).catch(() => false));
  wireTagEditors($("#modal-body"));
  setTimeout(() => $("#modal-body .tag-in")?.focus(), 0);
}
const IMG_AUTO = ["picture", "svg", "animation", "rigged", "hidden", "wikimedia commons", "openverse", "lottiefiles", "uploaded", "background removal"];
const imgTagsOf = (x) => [x.kind === "svg" ? "svg" : x.kind === "lottie" ? "animation" : "picture", ...(x.rig ? ["rigged"] : []), ...(x.hidden ? ["hidden"] : []),
  ...(x.source && SOURCE_NAMES[x.source] ? [SOURCE_NAMES[x.source].toLowerCase()] : []), ...(x.tags || [])];   // where it came from is its source, shown as a tag here
let SHOW_HIDDEN = false;   // Catalog → Images: also the hidden ones (pictures without their background, made from another)
const userTag = (t, auto) => t && !auto.includes(t) ? t : "";   // a tag picked in the filter that new files can get
// Long lists come in pages of 20 (images per section, audio, templates, each folder of Template blocks): only that
// page's cards are put on the page (and their pictures loaded); changing page lets the old ones go. PG = {list key: page}.
const PER_PAGE = 20;
let PG = {};
function pageOf(key, xs, focusId = "") {   // focusId: show the page that has it (a video you jumped to)
  const fi = focusId ? xs.findIndex((x) => x.id === focusId) : -1;
  if (fi >= 0) PG[key] = Math.floor(fi / PER_PAGE) + 1;
  const n = Math.max(1, Math.ceil(xs.length / PER_PAGE)), p = Math.min(Math.max(1, PG[key] || 1), n);
  PG[key] = p;
  return { items: xs.slice((p - 1) * PER_PAGE, p * PER_PAGE), p, n, from: xs.length ? (p - 1) * PER_PAGE + 1 : 0, to: Math.min(xs.length, p * PER_PAGE) };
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
    <span class="muted pg-info">${pg.from}–${pg.to} of ${total}</span></div>`;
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
// Tabs of your own (Catalog → Images, Audios, Videos): "All …", then the owner's, each a filter on top of all of them:
// tags (all of them, or any with "any"), words, a kind. Kept in user-data/media/<image|audio|video>-tabs.json.
const MTAB = {
  images: { key: "image_tabs", pref: "imgTab", pg: "img", all: () => S.images || [], tagsOf: (x) => imgTagsOf(x), kindOf: (x) => x.kind, word: "images", kinds: [["picture", "Pictures"], ["svg", "SVG drawings"], ["lottie", "Animations"]] },
  audio: { key: "audio_tabs", pref: "audTab", pg: "aud", all: () => S.audio || [], tagsOf: (x) => audTagsOf(x), kindOf: (x) => x.kind || "music", word: "audio", kinds: [["music", "Music"], ["effect", "Sound effects"], ["voice", "Voiceovers"]] },
  videos: { key: "video_tabs", pref: "vidTab", pg: "vid", all: () => S.videos || [], tagsOf: (x) => vidTagsOf(x), kindOf: () => "", word: "videos", kinds: [] } };
const mTab = (m) => (S[MTAB[m].key] || []).find((t) => t.id === prefs[MTAB[m].pref]) || null;
const inMTab = (m, t, x) => !t || ((!t.kind || MTAB[m].kindOf(x) === t.kind) && (!(t.tags || []).length || (t.any ? t.tags.some((g) => MTAB[m].tagsOf(x).includes(g)) : t.tags.every((g) => MTAB[m].tagsOf(x).includes(g))))
  && (!t.q || mediaText(x).toLowerCase().includes(t.q.toLowerCase())));
const imgTab = () => mTab("images"), inImgTab = (t, x) => inMTab("images", t, x);
const mTabText = (m, t) => [t.tags?.length ? `${t.any ? "any of" : "tagged"} ${t.tags.join(", ")}` : "", t.q ? `“${t.q}”` : "", t.kind ? MTAB[m].kinds.find(([k]) => k === t.kind)?.[1].toLowerCase() : ""].filter(Boolean).join(" · ") || `all ${MTAB[m].word}`;
const imgTabText = (t) => mTabText("images", t);
function mTabsBar(m) {
  const tabs = S[MTAB[m].key] || [], on = mTab(m), all = MTAB[m].all().filter((x) => !x.hidden);
  return tabBar([["", `All ${MTAB[m].word} <span class="muted">${all.length}</span>`],
    ...tabs.map((t) => [t.id, `${esc(t.name)} <span class="muted">${all.filter((x) => inMTab(m, t, x)).length}</span>`, `data-tip="${esc(mTabText(m, t))}"`])], on ? on.id : "",
  { attr: "mtab", cls: "img-tabs", label: "Tabs", navAttrs: `data-mtabs="${m}"`,
    after: `${on ? `<button type="button" class="re-tab img-tab-ed" data-tip="Change this tab: its name and what it shows" aria-label="Change this tab">✎</button>` : ""}<button type="button" class="re-tab img-tab-add" data-tip="A new tab: all ${MTAB[m].word}, filtered by tags, words${MTAB[m].kinds.length ? " or kind" : ""}" aria-label="New tab">＋ Tab</button>` });
}
const imgTabsBar = () => mTabsBar("images");
function wireMTabs(m, redraw) {
  const bar = $(`[data-mtabs="${m}"]`);
  if (!bar) return;
  wireTabBar(bar, "mtab", (k) => { prefs[MTAB[m].pref] = k; savePrefs(); delete PG[MTAB[m].pg]; TAGF[MTAB[m].pg] = ""; redraw(); });
  $(".img-tab-add", bar)?.addEventListener("click", () => mTabDialog(m, null, redraw));
  $(".img-tab-ed", bar)?.addEventListener("click", () => mTabDialog(m, mTab(m), redraw));
}
function mTabDialog(m, t, redraw) {
  const tabs = S[MTAB[m].key] || [], path = `${m}/tabs`;
  const after = (d, pick) => { S[MTAB[m].key] = d.tabs; prefs[MTAB[m].pref] = pick; savePrefs(); delete PG[MTAB[m].pg]; redraw(); };
  modal(`<h2>${t ? `Tab “${esc(t.name)}”` : "A new tab"}</h2><div class="muted" style="font-size:13px">It shows all your ${MTAB[m].word} that match: a filter on top of All ${MTAB[m].word}, kept as a tab.</div>
    <label>Name</label><input name="name" maxlength="40" required value="${esc(t?.name || "")}" placeholder="e.g. ${m === "audio" ? "Calm music, Whooshes" : m === "videos" ? "Space, Clouds" : "Characters, Space, Rigged"}">
    <label>Tags</label>${tagEditor("tags", (t?.tags || []).join(", "))}
    <label class="check" style="margin-top:6px"><input type="checkbox" name="any" ${t?.any ? "checked" : ""}> Any of these tags (not all of them)</label>
    <label>Words <span class="muted" style="font-weight:400">in its name, description, aliases or source</span></label><input name="q" maxlength="100" value="${esc(t?.q || "")}">
    ${MTAB[m].kinds.length ? `<label>Kind</label><select name="kind">${[["", "Any"], ...MTAB[m].kinds].map(([k, l]) => `<option value="${k}" ${(t?.kind || "") === k ? "selected" : ""}>${l}</option>`).join("")}</select>` : ""}
    <div class="row between" style="margin-top:16px">${t ? `<button type="button" class="ghost danger it-del">Remove the tab</button>` : "<span></span>"}<span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save</button></span></div>`,
  async (fd) => {
    const x = { ...(t ? { id: t.id } : {}), name: String(fd.get("name") || "").trim(), tags: String(fd.get("tags") || "").split(",").map((g) => g.trim().toLowerCase()).filter(Boolean),
      any: fd.get("any") === "on", q: String(fd.get("q") || "").trim(), ...(fd.get("kind") ? { kind: String(fd.get("kind")) } : {}) };
    const d = await call("POST", path, { tabs: t ? tabs.map((y) => y.id === t.id ? x : y) : [...tabs, x] }).catch(() => null);
    if (!d) return false;
    after(d, t ? t.id : d.tabs.at(-1)?.id || "");
    return true;
  });
  wireTagEditors($("#modal-body"));
  $(".it-del", $("#modal-body"))?.addEventListener("click", async () => {
    if (!confirm(`Remove the tab “${t.name}”? Your ${MTAB[m].word} stay as they are.`)) return;
    const d = await call("POST", path, { tabs: tabs.filter((y) => y.id !== t.id) }).catch(() => null);
    if (!d) return;
    $("#modal").close(); after(d, "");
  });
}
// ＋ Add (Catalog → Images, Audios, Videos): one pop-up, a tab for each way to add: upload files, make an SVG (images),
// and each free source (Wikimedia Commons, Openverse, LottieFiles). It opens on the tab used last.
const ADD_TABS = { images: [["upload", "Upload files"], ["svg", "Make an SVG"], ["model3d", "Make a 3D model"], ["free", "Online libraries"]],
  audio: [["upload", "Upload files"], ["studio", "🎙 Voiceover"], ["music", "🎼 Music bed"], ["sfx", "🔊 Sound effect"], ["free", "Online libraries"]], videos: [["upload", "Upload files"], ["free", "Online libraries"]] };
// (2026-12-03, Ayan) the online libraries (open APIs) are one tab: a card each, then that library's search. Each library
// is an add-on in user-additional-features/open apis/; its page part lists what it offers in ADDONS[id].libraries:
// [{kind: images | audio | videos, key, order, icon, name, what, box(), wire()}].
const libraries = (kind) => Object.values(ADDONS).flatMap((a) => a.libraries || []).filter((l) => l.kind === kind).sort((a, b) => a.order - b.order);
const ADD_ON = {}, ADD_LIB = {};   // the tab last open, and the library last open in Online libraries (per kind)
const MORE_APIS = "If you want to add internally pre-installed open APIs, contact the administrator.";   // (2026-12-03, Ayan) the + beside the ?
function freeLibCards(kind) {
  const libs = libraries(kind);
  return `<div class="row" style="gap:8px;align-items:flex-start"><div class="muted grow" style="font-size:13px">Free files from open libraries on the web: pick one to search it, then save what you like into your ${kind === "audio" ? "audio" : kind}. Check each file's licence before posting.</div>
      ${help("Each card is a free online library (an open API: no account or key). Search it, then save what you like into your files, with its licence and credit kept beside it.")}${helpMore(MORE_APIS)}</div>
    ${libs.length ? `<div class="choices lib-choices">${libs.map((l) => `<button type="button" class="choice lib-choice" data-freelib="${esc(l.key)}"><span class="lib-ic" aria-hidden="true">${l.icon}</span><b>${esc(l.name)}</b><span class="muted">${esc(l.what)}</span></button>`).join("")}</div>` : emptyBox("No online libraries yet.")}`;
}
const addNav = (kind, on) => tabBar(ADD_TABS[kind].map(([k, l]) => [k, esc(l)]), on, { attr: "addtab", cls: "imp-tabs add-tabs", label: "Ways to add" });
function addUploadBox(kind) {
  const tag = kind === "images" ? userTag(TAGF.img, IMG_AUTO) && TAGF.img : kind === "videos" ? userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons"]) && TAGF.vid : "";
  return `<div class="card add-up"><label class="add-drop">${kind === "images" ? "Choose pictures or SVG files" : kind === "audio" ? "Choose audio files (MP3, M4A, WAV, AAC, OGG or FLAC)" : "Choose video files (MP4, MOV, WebM)"}…
      <input type="file" class="add-file" multiple hidden accept="${kind === "images" ? "image/*,.heic,.heif,.svg" : kind === "audio" ? ".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*" : "video/mp4,video/quicktime,video/webm,.m4v"}"></label>
    ${kind === "audio" ? `<div class="row" style="gap:8px;margin-top:10px"><span class="muted" style="font-size:12px">They are</span><select class="add-akind" style="width:auto"><option value="music">Music</option><option value="effect">Sound effects</option><option value="voice">Voiceovers</option></select></div>` : ""}
    ${kind === "videos" ? `<div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><span class="muted" style="font-size:12px">They come in at</span>${qualitySelect("vq-q", VQ.quality, "Its short side at most this. A background that's darkened or blurred needs only 480 or 720, and takes far less space.")}${spanFields("vq")}
      ${help("Videos are kept without sound (backgrounds play muted) as MP4, at the quality chosen here. Lower is smaller on disk and quicker to render. Only the part you keep (From, keep … s) is saved.")}</div>` : ""}
    ${tag ? `<div class="muted" style="font-size:12px;margin-top:8px">They're tagged “${esc(tag)}” (the tag you're filtering by).</div>` : ""}
    ${kind === "images" ? `<label class="add-drop add-3d" style="margin-top:10px">Choose 3D models (.glb files)…<input type="file" class="add-3d-file" accept=".glb,.gltf,model/gltf-binary" multiple hidden></label>` : ""}
    <div class="muted add-note" style="font-size:12px;margin-top:8px"></div></div>`;
}
// (2026-12-10, Ayan) Make a 3D model: cards inside cards. A card with "kids" opens its own cards (← Back goes up); a card with
// "run" opens a maker, which gets a ← Back to the cards it came from. "needs": the add-ons the maker is in; with one missing the
// card still shows, and says who to ask for it.
const m3dPlayer = () => ADDONS["3d-player"];
const m3dProp = (key, how) => [
  { k: "sculta", ic: "🧊", t: "Sculta", d: (how === "draw" ? "Add shapes one at a time; a shape can also be cut out of the others." : "Goblets, cogwheels, arched windows, vases: shapes with real hollows, set up with sliders.") + " Based on Sculta.",
    needs: ["3d-player", "sculta-prop-maker"], run: () => (how === "draw" ? m3dPlayer().drawProp({ engine: "sculta" }) : m3dPlayer().makeProp({ engine: "sculta" })) },
  { k: "builtin", ic: "🧱", t: "Pixel Studios 3D props maker", d: how === "draw" ? "Add shapes one at a time, move, resize and colour them." : "Swords, shields, wheels, pillars, thrones, crowns, lamps: set up with sliders.",
    needs: ["3d-player", "prop-maker"], run: () => (how === "draw" ? m3dPlayer().drawProp({ engine: "builtin" }) : m3dPlayer().makeProp({ engine: "builtin" })) }];
const M3D = [
  { k: "skeleton", ic: "🦴", t: "Build from skeleton", d: "Start from something ready-made and shape it with sliders.", kids: [
    { k: "prop", ic: "🧱", t: "Build a prop", d: "A thing for your scenes: a sword, a throne, a goblet…", kids: m3dProp("prop", "build") },
    { k: "character", ic: "🧍", t: "Build a character", d: "A 3D person who talks, blinks, waves and walks.", kids: [
      { k: "maker", ic: "🧍", t: "Pixel Studios 3D character maker", d: "A 3D person: body, face, skin, eyes, hair, clothes and pieces. Based on MakeHuman's body data.", needs: ["3d-player", "3d-characters"], run: () => ADDONS["3d-characters"].build() }] }] },
  { k: "scratch", ic: "✏️", t: "Draw from scratch", d: "Put your own thing together from basic shapes.", kids: [
    { k: "prop", ic: "🧱", t: "Draw a prop", d: "Boxes, cylinders, cones, balls and rings, placed and coloured by you. Save it as a 3D thing, or as a recipe to use again.", kids: m3dProp("prop", "draw") }] },
  { k: "movement", ic: "🎞", t: "Make a 3D movement", d: "How a 3D character moves: a walk, a jump, a sword swing…", kids: [
    { k: "skeleton", ic: "🦴", t: "Build from skeleton", d: "Pick a kind of movement and set it up with sliders.", kids: [
      { k: "maker", ic: "🎞", t: "Pixel Studios 3D movements maker", d: "Walk, run, jump, dodge roll, crouch-walk, sword swing, hit reaction, idle breathing. Based on BoneDry.", needs: ["3d-player", "movement-maker"], run: () => m3dPlayer().makeMovement({ mode: "make" }) }] },
    { k: "import", ic: "⬆", t: "Import a clip file", d: "A .glb animation from your Mac, fitted onto your 3D character.", needs: ["3d-player", "movement-maker"], run: () => m3dPlayer().makeMovement({ mode: "import" }) }] },
];
function model3dDialog(path = []) {
  let list = M3D, here = null;
  for (const k of path) { here = list.find((n) => n.k === k); list = here.kids; }
  const btn = (n) => `<button type="button" class="choice nsv-choice" data-m3d="${n.k}"><span class="nsv-ic">${n.ic}</span><b>${esc(n.t)}</b><span class="muted">${esc(n.d)}</span></button>`;
  modal(`${addNav("images", "model3d")}<h2>${here ? `${here.ic} ${esc(here.t)}` : "Make a 3D model"}</h2>
    <div class="choices nsv-choices">${list.map(btn).join("")}</div>
    ${here ? "" : `<div class="muted" style="font-size:12px;margin-top:10px">3D is drawn with three.js.</div>`}
    <div class="row" style="margin-top:16px;justify-content:${here ? "space-between" : "flex-end"}">${here ? `<button type="button" class="ghost m3d-back">← Back</button>` : ""}<button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  const root = $("#modal-body");
  $$("[data-addtab]", root).forEach((b) => b.onclick = () => { if (b.dataset.addtab !== "model3d") addDialog("images", b.dataset.addtab); });
  $(".m3d-back", root)?.addEventListener("click", () => model3dDialog(path.slice(0, -1)));
  $$("[data-m3d]", root).forEach((b) => b.onclick = () => {
    const n = list.find((x) => x.k === b.dataset.m3d);
    if (n.kids) return model3dDialog([...path, n.k]);
    const missing = (n.needs || []).find((id) => !installed(id));
    openWithBack(() => model3dDialog(path), () => (missing ? needAddOn(missing) : n.run()));
  });
}
// A card that opens another pop-up: the new one gets a ← Back to where the card was (modal() puts it in).
function openWithBack(back, open) {
  $("#modal").close();
  setTimeout(() => { MODAL.nextBack = { back, at: Date.now() }; open(); }, 0);
}
function addDialog(kind, tab) {
  let on = tab || ADD_ON[kind] || "upload";
  if (libraries(kind).some((l) => l.key === on)) { ADD_LIB[kind] = on; on = "free"; }   // a library asked for by its own name
  if (!ADD_TABS[kind].some(([k]) => k === on)) on = "upload";
  ADD_ON[kind] = on;
  const wireNav = () => $$("[data-addtab]", $("#modal-body")).forEach((b) => b.onclick = () => { if (b.dataset.addtab !== on) addDialog(kind, b.dataset.addtab); });
  if (on === "studio") {   // (2026-12-02) 🎙 record a voiceover in the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.open({ title: "a voiceover for Catalog → Audios", script: "", target: null, name: "My voiceover", saved: () => refresh(true) }));
  }
  if (on === "music") {   // (2026-12-09) 🎼 a music bed made on this Mac by the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.music({ saved: () => refresh(true) }));
  }
  if (on === "sfx") {   // (2026-12-09) 🔊 a sound effect built from a recipe in the voice studio, kept in Catalog → Audios
    ADD_ON[kind] = "upload";
    return openWithBack(() => addDialog(kind, "upload"), () => needAddOn("voice-studio")?.sfx({ saved: () => refresh(true) }));
  }
  if (on === "svg") {   // its own pop-up (with its own tabs), with these tabs above
    needAddOn("drawing-desk")?.newSvgDialog();
    $("#modal-body").insertAdjacentHTML("afterbegin", addNav(kind, on));
    wireNav();
    return;
  }
  if (on === "model3d") return model3dDialog();   // (2026-12-03, Ayan) Make a 3D model: its own pop-up of cards, with these tabs above
  const src = on === "free" ? libraries(kind).find((l) => l.key === ADD_LIB[kind]) : null;
  const body = on === "free" ? (src ? `<div class="row" style="gap:8px;margin-bottom:8px"><button type="button" class="ghost small lib-back">← All libraries</button><b>${esc(src.name)}</b></div>${src.box()}` : freeLibCards(kind)) : addUploadBox(kind);
  modal(`<h2>Add ${kind === "audio" ? "audio" : kind}</h2>${addNav(kind, on)}${body}<div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide src-pop", nodirty: true });
  const m = $("#modal"), root = $("#modal-body");
  wireNav();
  if (on === "free") {
    $$("[data-freelib]", root).forEach((b) => b.onclick = () => { ADD_LIB[kind] = b.dataset.freelib; addDialog(kind, "free"); });   // (not data-lib: that marks a box that gets ＃ Insert)
    $(".lib-back", root)?.addEventListener("click", () => { ADD_LIB[kind] = ""; addDialog(kind, "free"); });
    src?.wire();
    return;
  }
  $(".vq-q", root)?.addEventListener("change", (e) => { VQ.quality = e.target.value; });
  $(".add-3d", root)?.addEventListener("click", (e) => { if (!addOn("3d-player")) { e.preventDefault(); needAddOn("3d-player"); } });   // (2026-12-03) 3D models: the 3D player add-on
  onFiles($(".add-3d-file", root), async (files) => {
    const note = $(".add-note", root), pl = addOn("3d-player");
    for (const f of files) { note.textContent = `Adding ${f.name}…`; await pl.import(f).catch(() => {}); }
    note.textContent = files.length ? `Added ${files.length} 3D model${files.length === 1 ? "" : "s"}.` : "";
  });
  onFiles($(".add-file", root), async (files) => {
    const note = $(".add-note", root), span = kind === "videos" ? readSpan(root, "vq") : null;
    for (const f of files) {
      const name = f.name.replace(/\.[^.]*$/, "");
      note.textContent = kind === "videos" ? `Adding ${f.name} at ${vqName(VQ.quality)} (converting can take a minute)…` : `Adding ${f.name}…`;
      const path = kind === "images" ? `images/upload?name=${encodeURIComponent(name)}${userTag(TAGF.img, IMG_AUTO) ? `&tags=${encodeURIComponent(TAGF.img)}` : ""}`
        : kind === "audio" ? `audio/upload?kind=${$(".add-akind", root).value}&name=${encodeURIComponent(name)}`
        : `videos/upload?${new URLSearchParams({ name, quality: VQ.quality, ...span, ...(userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons"]) ? { tags: TAGF.vid } : {}) })}`;
      await upload(path, f).catch(() => {});
    }
    note.textContent = files.length ? `Added ${files.length} file${files.length === 1 ? "" : "s"}.` : "";
    toast(`Added to your ${kind === "audio" ? "audio" : kind}`);
  });
}
function imageLibrary() {
  const tab = imgTab(), every = (S.images || []).filter((x) => inImgTab(tab, x)), hiddenN = every.filter((x) => x.hidden).length, all = SHOW_HIDDEN ? every : every.filter((x) => !x.hidden), tf = tagFilter("img", all, imgTagsOf);
  const shown = tf.list.filter((x) => matches("img", [mediaText(x), ...imgTagsOf(x)].join(" ")));
  const item = (x) => `<figure class="img-item ${x.kind === "svg" ? "is-svg" : ""} ${x.hidden ? "is-hidden" : ""} ${x.transparent && x.kind === "picture" ? "is-bare" : ""}" data-img="${esc(x.id)}" ${x.lottie_url ? `data-anim="/${esc(x.lottie_url)}"` : ""}><img data-src="/${esc(x.url)}" alt="">
      <figcaption><span class="im-nm" data-tip="${esc(x.name)}">${esc(x.name)}</span>
        <button type="button" class="ghost small im-edit" data-tip="Edit: details, remove background, accuracy score" aria-label="Edit ${esc(x.name)}">✎ Edit</button>
        ${(x.variants || []).length ? `<span class="badge" data-tip="Its variants: ${esc([x.variant_name || "Default", ...x.variants.map((v) => v.name)].join(", "))} (✎ → Variants)">🎭 ${x.variants.length + 1} variants</span>` : ""}
        ${x.hidden ? (x.parent ? `<span class="badge im-hid" data-tip="Hidden: a copy without its background, made from “${esc(mediaOf("images", x.parent)?.name || "another picture")}”. Lists show only the main picture.">hidden · no background</span>` : `<span class="badge im-hid">hidden</span>`) : ""}
        <span class="im-tagline">${(x.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("") || `<span class="muted">no tags of yours</span>`}</span>
        <span class="muted im-src" ${x.model ? `data-tip="A 3D model: it plays in scenes with the 3D player; without it only this poster shows"` : x.rig ? `data-tip="🦴 = rigged: its parts (head, eyes, mouth, arms, legs) are named, so scenes can move them"` : ""}>${x.model ? (addOn("3d-player") ? `🧊 ${esc(sourceName(x).toLowerCase())}` : "⚠ 3D model: the 3D player isn't installed, so only its poster shows") : x.rig ? `🦴 rigged: ${esc(rigSummary(x.rig))}` : x.kind === "lottie" ? `<span data-tip="${esc(x.credit || "")}">▶ animation · LottieFiles</span>${blankNote(x)}` : x.kind === "svg" ? (x.source === "code" ? "SVG code" : "SVG file") : x.parent ? `no background · ${esc(x.tags?.[1] || "removed here")}` : esc(sourceName(x).toLowerCase() || "uploaded")}</span></figcaption></figure>`;
  const pg = pageOf("img", shown), bar = pageBar("img", pg, shown.length);
  return `<div class="card nofold" id="img-lib">${imgTabsBar()}<div class="row between" style="margin-top:10px"><h3>${tab ? esc(tab.name) : "Your images"}</h3><span class="muted" style="font-size:12px">${all.length} image${all.length === 1 ? "" : "s"}${tab ? ` · ${esc(imgTabText(tab))}` : ""}</span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="small" id="im-add" data-tip="Upload pictures or SVG files, make an SVG, or find free ones (Wikimedia Commons, Openverse, LottieFiles)">＋ Add images</button>
      <span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden pictures: copies without their background, made from another picture"><input type="checkbox" id="im-hidden" ${SHOW_HIDDEN ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("img", "Search names, descriptions, aliases, tags…")}</div>
    <span class="muted" id="im-note" style="font-size:12px"></span>
    ${tf.html}
    <div data-pg-anchor="img"></div>${bar}<div class="img-grid">${pg.items.map(item).join("") || emptyBox(all.length ? NOTHING : "No images yet: press ＋ to add some, make an SVG, or find free ones in Online libraries.")}</div>${bar}</div>`;
}
