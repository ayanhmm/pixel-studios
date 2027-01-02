// ---- Catalog → Images: your pictures (user-data/media/images/library/), for thumbnails
// ------------------------------------------------------------ Pickers in a pop-up (images, audio) and the tag editor
// pickDialog: the one "pick something" pop-up the pickers below share. A title, then `body` (its search box marked
// data-pk-q, its filter buttons data-<filter.attr>, its list's element data-pk-list), and `foot` (its buttons). Searching
// uses searchWords ("-word" or "not word" leaves things out) over text(x); a filter button keeps the items filter.match
// says. draw(items, ctx) draws the list's inside (empty: when there are no items at all). A click on an element with
// data-<key> picks it: pick(id, event, ctx), else it's the answer; a button marked data-pk-none answers "".
// multi: the ticked ids to start with (each item a checkbox with its id as value, drawn ticked when ctx.chosen has it);
// Done answers with the ticked ids. Resolves with the answer, or null when closed.
// (2026-12-28, owner) per: draw that many at a time, the next ones as the list scrolls (or on Show more); typing waits a
// moment before the list is drawn again. find(q, f, page): the studio's page of matches ({items, total}; undefined when a
// newer ask came first, null when the studio can't be reached: then the page's own match is used, and a calm line says so).
// (2026-12-29) tabs: {attr, match(x, tab)}: a row of tabs in body (tabBar with that attr, the first one "": all); the open one is find's fourth value.
const PICK_WAIT = 200;
function pickDialog({ title, body, foot, items = [], text = () => "", draw = null, empty = "", filter = null, tabs = null, key = "", pick = null, multi = null, onChange = null, onDone = null, per = 0, find = null, over = false }) {
  return new Promise((resolve) => {
    let done = false, q = "", f = "", tab = "", result = null;
    let m = $("#modal"); const chosen = multi ? new Set(multi) : null;
    // over: (2026-12-31) asked from inside a window: it opens above that window, which is there as it was when this has closed
    const finish = (v) => { if (done) return; done = true; onDone?.(); if (over) { if (m.open) m.close(); setTimeout(() => resolve(v)); return; } resolve(v); if (m.open) m.close(); };
    // answered once the pop-up has closed (e.g. its picture without its background, made first): got() resolves the answer
    const later = (got) => { done = true; m.addEventListener("close", () => got().then(resolve), { once: true }); m.close(); };
    const ctx = { finish, later, chosen };
    const shown = () => items.filter((x) => (!tab || tabs.match(x, tab)) && (!f || filter.match(x, f)) && wordsMatch(q, text(x)));
    const paged = { rows: [], total: 0, page: 0, away: false, ask: 0, busy: false };
    const list = () => {
      if (!draw) return ""; if (!items.length) return empty;
      const xs = per ? paged.rows : shown(), html = draw(xs, ctx), more = per && xs.length < paged.total;
      return (paged.away ? `<p class="muted pk-away">${esc(FIND_AWAY)}</p>` : "") + (xs.length || html.includes(NOTHING) ? html : html + nothingLine())
        + (more ? `<div class="row pk-more-row"><button type="button" class="ghost small" data-pk-more>Show more</button></div>` : "");
    };
    modal(`<h2>${esc(title)}</h2>${body(per ? "" : list())}${foot}`,
      multi ? () => { result = items.map((x) => x.id).filter((id) => chosen.has(id)); return true; } : () => {},
      { cls: "wide", nodirty: true, popup: over, onClose: () => finish(result) });
    m = $("#modal");   // (its own frame, when it opened above another window)
    const root = $("#modal-body"), box = $("[data-pk-list]", root);
    let seen = null, typing = 0;   // seen: Show more, drawn into view as the list scrolls
    const redraw = () => {
      if (!box) return;
      const at = document.activeElement, was = key && box.contains(at) ? at.closest(`[data-${key}]`)?.getAttribute(`data-${key}`) : null, wasMore = !!at?.matches?.("[data-pk-more]");
      box.innerHTML = list();
      if (was) $(`[data-${key}="${CSS.escape(was)}"]`, box)?.focus();
      else if (wasMore) ($$(`[data-${key}]`, box)[Math.max(0, paged.rows.length - per)] || $("[data-pk-more]", box))?.focus();   // the first of the ones just drawn
      if (!per) return;
      seen?.disconnect(); seen = null;
      const b = $("[data-pk-more]", box);
      if (b && "IntersectionObserver" in window) { seen = new IntersectionObserver((e) => { if (e.some((x) => x.isIntersecting)) load(paged.page + 1); }); seen.observe(b); }
    };
    const load = async (page) => {
      if (page > 1 && (paged.busy || paged.rows.length >= paged.total)) return;
      const ask = ++paged.ask; paged.busy = true;
      let d = find ? await find(q, f, page, tab) : null;
      if (done) { seen?.disconnect(); return; }   // the pop-up has closed
      if (ask !== paged.ask) return;   // a newer ask came first
      paged.busy = false;
      if (d === undefined) return;
      paged.away = !!find && !d;
      if (!d) { const xs = shown(); d = { items: xs.slice((page - 1) * per, page * per), total: xs.length }; }
      paged.rows = page === 1 ? d.items : [...paged.rows, ...d.items]; paged.total = d.total; paged.page = page;
      redraw();
    };
    const again = () => { clearTimeout(typing); if (per) load(1); else redraw(); };
    const qIn = $("[data-pk-q]", root);
    if (qIn) { qIn.oninput = (e) => { q = e.target.value.trim().toLowerCase(); clearTimeout(typing); typing = setTimeout(() => done || again(), PICK_WAIT); }; setTimeout(() => qIn.focus(), 0); }
    if (filter) $$(`[data-${filter.attr}]`, root).forEach((b) => b.onclick = () => { f = b.getAttribute(`data-${filter.attr}`); $$(`[data-${filter.attr}]`, root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); again(); });
    if (tabs) wireTabBar(root, tabs.attr, (k) => { tab = k; again(); });
    if (per) { const xs = shown(); paged.rows = xs.slice(0, per); paged.total = xs.length; paged.page = 1; redraw(); if (find) load(1); }   // the page's own first cards at once, then the studio's
    box?.addEventListener("click", (e) => { if (e.target.closest("[data-pk-more]")) load(paged.page + 1); });
    $("[data-pk-none]", root)?.addEventListener("click", () => finish(""));
    if (chosen) { (box || root).addEventListener("change", (e) => { const c = e.target.closest("input[type=checkbox][value]"); if (c) { if (c.checked) chosen.add(c.value); else chosen.delete(c.value); } onChange?.(ctx); }); onChange?.(ctx); }
    if (key) (box || root).addEventListener("click", (e) => {
      const c = e.target.closest(`[data-${key}]`);
      if (c) pick ? pick(c.getAttribute(`data-${key}`), e, ctx) : finish(c.getAttribute(`data-${key}`));
    });
  });
}
// (2026-12-28, owner) The pickers draw 40 cards at a time (more as the list scrolls), from the studio's paged search
// (by-words.js), so a long Catalog opens and searches at once; the page's own match is used when the studio can't be reached.
const PICK_PER = 40;
// pickImage: your images as cards in a pop-up (search, tag filter; ones tagged with `kind` first). Resolves with the
// chosen image id, "" for the none option, or null when closed.
// only: the ids of the only images to offer (a scene's Images tab: the project's and video's); onlyEmpty: what to say when there are none.
// (2026-12-29, owner) shelves: the kinds of image offered (IMG_SHELVES); left out, all but those a picker must ask for (surfaces are no
// scene's picture). Two kinds or more are tabs along the top, the same as the Library's; one kind has none.
function pickImage({ title = "Choose one of your images", kind = "", noneLabel = "", only = null, onlyEmpty = "", shelves = null } = {}) {
  const may = IMG_SHELVES.filter(([k, , , o]) => shelves ? shelves.includes(k) : !o?.asked), mayBe = may.map(([k]) => k);
  const all = (S.images || []).filter((x) => !x.hidden && (!only || only.includes(x.id)) && mayBe.includes(imgShelf(x))), tags = [...new Set(all.flatMap((x) => x.tags || []))].sort();
  const prop = kind === "thing" || kind === "character";   // a prop: a picture with a background is marked
  const tagged = (x) => !!kind && (x.tags || []).includes(kind), items = kind ? [...all.filter(tagged), ...all.filter((x) => !tagged(x))] : all;   // (in the order the studio answers: ones tagged `kind` first)
  const kinds = may.filter(([k]) => all.some((x) => imgShelf(x) === k));
  const card = (x) => `<button type="button" class="ip-card ${x.kind === "svg" ? "is-svg" : ""}" data-ip="${esc(x.id)}" data-tip="${esc(x.name)}${prop && x.transparent === false ? ": it has a background, so it shows as a box (a picture without one fits a thing or character better)" : ""}"><img src="/${esc(x.url)}" alt="" loading="lazy"><span class="ip-name">${x.rig ? "🦴 " : x.kind === "lottie" ? (x.fit?.blank >= 0.25 ? "⚠ ▶ " : "▶ ") : ""}${esc(x.name)}</span>${prop && x.transparent === false ? `<span class="ip-bg">has background</span>` : ""}</button>`;
  return pickDialog({ title, items, text: imgSearchText, filter: { attr: "ipt", match: (x, t) => (x.tags || []).includes(t) }, tabs: kinds.length > 1 ? { attr: "ipk", match: (x, k) => imgShelf(x) === k } : null, key: "ip", per: PICK_PER,
    find: (q, t, page, tab) => mediaFind("images", { q, tags: t ? [t] : [], first: kind, kind: tab || mayBe.join(","), ...(only ? { ids: all.map((x) => x.id) } : {}), page, per: PICK_PER }, "pick"),
    draw: (ok) => {
      const first = ok.filter(tagged), rest = ok.filter((x) => !tagged(x));
      return (first.length ? `<div class="im-sec">Tagged ${esc(kind)}</div><div class="ip-grid">${first.map(card).join("")}</div>` : "")
        + (rest.length ? `${first.length ? `<div class="im-sec">Others</div>` : ""}<div class="ip-grid">${rest.map(card).join("")}</div>` : "")
        + (ok.length ? "" : emptyBox());
    },
    empty: `<div class="empty">${esc(only ? onlyEmpty || "None to choose from." : "No images yet: add some in Catalog → Images.")}</div>`,
    body: (list) => `${kinds.length > 1 ? tabBar([["", "All"], ...kinds.map(([k, l, tip]) => [k, esc(l), `data-tip="${esc(tip)}"`])], "", { attr: "ipk", cls: "ip-kinds", label: "Kinds of image" }) : ""}
      <div class="row" style="gap:8px;margin-top:6px"><input id="ip-q" data-pk-q placeholder="Search names, descriptions, aliases, tags…" style="flex:1">
        <label class="check" style="margin:0" data-tip="Use it without its background (a prop). Its copy without one is used; with none yet, you're asked how to remove it."><input type="checkbox" role="switch" id="ip-nobg" ${prop ? "checked" : ""}> Without its background</label>
        ${noneLabel ? `<button type="button" class="ghost small" id="ip-none" data-pk-none>${esc(noneLabel)}</button>` : ""}<a href="/library/images" class="small">Add images ↗</a></div>
      ${tags.length ? `<div class="im-tagbar">${tagFind(tags.length)}<button type="button" class="tog" data-ipt="" aria-pressed="true">All</button>${tags.map((t) => `<button type="button" class="tog" data-ipt="${esc(t)}" aria-pressed="false">${esc(t)}</button>`).join("")}</div>` : ""}
      <div id="ip-list" class="ip-list" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    // without its background: its cut-out (made now if needed), once this pop-up has closed
    pick: (id, e, ctx) => $("#ip-nobg").checked ? ctx.later(() => noBgOf(id)) : ctx.finish(id) });
}
// pickAudio: your audio as cards (▶ to listen first), filter by kind. Resolves with the id, or null.
function pickAudio({ title = "Choose a sound", over = false } = {}) {
  const all = (S.audio || []).filter((a) => !a.hidden);
  return pickDialog({ title, over, items: all, text: audSearchText, filter: { attr: "apk", match: (a, k) => (a.kind || "music") === k }, key: "ap", per: PICK_PER,
    find: (q, kind, page) => mediaFind("audio", { q, kind, page, per: PICK_PER }, "pick"),
    draw: (ok) => ok.length ? `<div class="card-grid au-grid">${ok.map((a) => { const [ic, kn] = audKind(a); return `<div class="au-card ap-card" data-ap="${esc(a.id)}">
          <div class="au-top"><button type="button" class="au-play ap-play" aria-label="Listen">▶</button>
            <div class="grow" style="min-width:0"><div class="au-title">${esc(a.name)}</div><div class="muted au-sub">${ic} ${kn} · ${secs(a.duration)} s${a.license ? ` · ${esc(a.license.toUpperCase())}` : ""}</div></div>
            <button type="button" class="small ap-use">Use</button></div></div>`; }).join("")}</div>` : emptyBox(),
    empty: `<div class="empty">No audio yet: add some in Catalog → Audios.</div>`,
    body: (list) => `
      <div class="row" style="gap:8px;margin-top:6px"><input id="ap-q" data-pk-q placeholder="Search…" style="flex:1"><a href="/library/audios" class="small">Add audio ↗</a></div>
      <div class="im-tagbar">${[["", "All"], ["music", "🎵 Music"], ["voice", "🎙 Voiceovers"], ["effect", "🔊 Effects"]].map(([k, l]) => `<button type="button" class="tog" data-apk="${k}" aria-pressed="${k === ""}">${l}</button>`).join("")}</div>
      <div id="ap-list" style="margin-top:8px" data-pk-list>${list}</div>`,
    foot: `<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`,
    onDone: () => listenStop("pick"),
    pick: (id, e, ctx) => {
      const a = all.find((x) => x.id === id), play = e.target.closest(".ap-play");
      if (!play) return ctx.finish(id);
      playToggle(a.id, audUrl(a), { btn: play, group: $$(".ap-play", $("#modal-body")), tag: "pick" });   // listen first (one at a time)
    } });
}
// The tag editor: tags as chips, a box to type a new one (Enter or comma adds it; Backspace on an empty box takes the
// last one off), and suggestions (common tags and the ones already used) that add themselves when clicked. The tags go
// in a hidden field `name`, comma-separated.
const knownTags = () => [...new Set([...IMG_TAGS, ...(S.images || []).flatMap((x) => x.tags || [])])].sort();
// opts.known: "sources" suggests the Catalog's source tags (2026-12-17) instead of the tags; opts.max: longest tag.
// (2026-12-27, owner) opts.own: tags the maker gives by itself. They stand first, can't be taken off here, and are part of the box's value like the rest; tagsOwn changes them.
const tagOwnChip = (t) => `<span class="tag-chip own" data-t="${esc(t)}" data-tip="Added by itself: the studio finds and groups things by it">${esc(t)}</span>`;
function tagsOwn(root, own) {
  const ed = $("[data-tag-ed]", root); if (!ed) return;
  const list = [...new Set(own.filter(Boolean).map((t) => String(t).toLowerCase()))], chips = $(".tag-chips", ed), hidden = $("input[type=hidden]", ed);
  if ($$(".tag-chip.own", ed).map((c) => c.dataset.t).join() === list.join()) return;
  $$(".tag-chip", ed).forEach((c) => { if (c.classList.contains("own") || list.includes(c.dataset.t)) c.remove(); });
  chips.insertAdjacentHTML("afterbegin", list.map(tagOwnChip).join(""));
  hidden.value = $$(".tag-chip", ed).map((c) => c.dataset.t).join(", ");
}
function tagEditor(name, value = "", opts = {}) {
  const own = (opts.own || []).filter(Boolean).map((t) => String(t).toLowerCase()), typed = String(value || "").split(",").map((t) => t.trim().toLowerCase()).filter((t) => t && !own.includes(t)), tags = [...own, ...typed];
  return `<div class="tag-ed" data-tag-ed ${opts.known ? `data-tag-known="${esc(opts.known)}"` : ""} ${opts.max ? `data-tag-max="${Number(opts.max)}"` : ""}><span class="tag-chips">${own.map(tagOwnChip).join("")}${typed.map((t) => `<span class="tag-chip" data-t="${esc(t)}">${esc(t)}<button type="button" aria-label="Remove ${esc(t)}">×</button></span>`).join("")}</span>
      <input class="tag-in" placeholder="${esc(opts.placeholder || "Add a tag, then Enter…")}" maxlength="${Number(opts.max) || studioLimit("tag-length")}" aria-label="${esc(opts.label || "Add a tag")}"><input type="hidden" name="${esc(name)}" value="${esc(tags.join(", "))}"></div>
    <div class="tag-sugs"></div>`;
}
function wireTagEditors(root, known0 = knownTags) {
  $$("[data-tag-ed]", root).forEach((ed) => {
    if (ed.dataset.wired) return;   // (2026-12-17) wired once, when a pop-up wires its editors again
    ed.dataset.wired = "1";
    const known = ed.dataset.tagKnown === "sources" ? allSourceTags : known0, maxLen = Number(ed.dataset.tagMax) || studioLimit("tag-length");
    const inp = $(".tag-in", ed), hidden = $("input[type=hidden]", ed), sugs = ed.nextElementSibling;
    const cur = () => $$(".tag-chip", ed).map((c) => c.dataset.t);
    const sync = () => { hidden.value = cur().join(", "); hidden.dispatchEvent(new Event("input", { bubbles: true })); drawSugs(); };
    const add = (t) => {
      t = String(t || "").trim().toLowerCase().replace(/\s+/g, " ").replace(/,/g, "");
      if (!t || cur().includes(t)) return;
      if (t.length > maxLen || cur().length >= studioLimit("tags")) { toast(`At most ${studioLimit("tags")} tags, each at most ${maxLen} characters.`); return; }
      $(".tag-chips", ed).insertAdjacentHTML("beforeend", `<span class="tag-chip" data-t="${esc(t)}">${esc(t)}<button type="button" aria-label="Remove ${esc(t)}">×</button></span>`);
      sync();
    };
    const drawSugs = () => {
      const typed = inp.value.trim().toLowerCase(), have = cur();
      const list = known().filter((t) => !have.includes(t) && (!typed || t.includes(typed))).slice(0, 18);
      sugs.innerHTML = list.map((t) => `<button type="button" class="tag-sug" data-sug="${esc(t)}">+ ${esc(t)}</button>`).join("")
        + (typed && !known().includes(typed) && !have.includes(typed) ? `<button type="button" class="tag-sug new" data-sug="${esc(typed)}">+ “${esc(typed)}” (new)</button>` : "");
    };
    inp.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === ",") { e.preventDefault(); add(inp.value); inp.value = ""; drawSugs(); }
      else if (e.key === "Backspace" && !inp.value) { $$(".tag-chip:not(.own)", ed).at(-1)?.remove(); sync(); }
    });
    inp.addEventListener("input", (e) => { e.stopPropagation(); if (inp.value.includes(",")) { inp.value.split(",").forEach(add); inp.value = ""; } drawSugs(); });
    inp.addEventListener("blur", () => { if (inp.value.trim()) { add(inp.value); inp.value = ""; } });
    ed.addEventListener("click", (e) => { const x = e.target.closest(".tag-chip button"); if (x) { x.parentElement.remove(); sync(); } else if (e.target === ed) inp.focus(); });
    sugs.addEventListener("click", (e) => { const s = e.target.closest("[data-sug]"); if (s) { add(s.dataset.sug); inp.value = ""; drawSugs(); inp.focus(); } });
    drawSugs();
  });
}

// Your images (Catalog → Images: one library). Two sections: pictures, and SVG and
// code images (drawn in code: uploaded .svg files or pasted SVG code; a rigged one is a character that can talk, blink
// and move). Every image can have tags (character, place, thing…), and the bar above filters by tag.
const IMG_TAGS = ["character", "place", "thing", "person", "kid", "elder", "animal", "vehicle", "building", "nature", "city", "village",
  "space", "sky", "sea", "night", "day", "indoor", "outdoor", "science", "food", "prop", "background", "rigged"];
// A dropdown that filters a list by tags (images, audio, templates, Template blocks): automatic tags (what a thing
// is, yours or built in, what a template needs) and your own. TAGF[key] = the tags picked ([] = all, each one narrows the
// list); it stays open while you pick and folds on All. tagsOf(x) = all of a thing's tags.
const TAGF = {}, TAGF_OPEN = {};
