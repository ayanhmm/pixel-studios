// ------------------------------------------------------------ All generations (overview; publishing happens in the dashboards)
const SORTS = {
  newest: [sortName("newest"), (a, b) => (b.created || "").localeCompare(a.created || "")],
  oldest: [sortName("oldest"), (a, b) => (a.created || "").localeCompare(b.created || "")],
  title: [sortName("title"), (a, b) => a.title.localeCompare(b.title)],
  project: ["Project", (a, b) => (projectOf(a.project_id)?.name || "").localeCompare(projectOf(b.project_id)?.name || "")],
  views: ["Most views (all accounts)", (a, b) => totalViews(b) - totalViews(a)],
  likes: ["Most likes (all accounts)", (a, b) => totalLikes(b) - totalLikes(a)],
};
const postedAnywhere = (r) => !!r.posted || PLATFORMS().some((p) => recsOf(r, p).some(([, x]) => x.state === "posted"));   // r.posted: marked by hand
const FILTERS = {
  all: ["All", () => true], script: ["Scripts", (r) => r.phase === "script"], progress: ["In progress", (r) => r.phase === "in progress"],
  built: ["Built", (r) => r.phase === "ready"], posted: ["Posted somewhere", postedAnywhere], notposted: ["Not posted yet", (r) => !postedAnywhere(r)],
};

// ⋮: a small menu of actions on a card. Picking one sends a "kebab" event (detail = the action) to the card around it.
const kebab = (items) => `<span class="kebab"><button type="button" class="mini-btn kb-btn" aria-haspopup="menu" aria-label="More" data-tip="More">⋮</button>
  <span class="kb-menu" role="menu" hidden>${items.map(([k, l, cls]) => `<button type="button" role="menuitem" class="${cls || ""}" data-kb="${k}">${l}</button>`).join("")}</span></span>`;
document.addEventListener("click", (e) => {
  const btn = e.target.closest(".kb-btn"), pick = e.target.closest("[data-kb]");
  $$(".kb-menu").forEach((m) => { if (!btn || m !== btn.nextElementSibling) m.hidden = true; });
  if (btn) { e.stopPropagation(); const m = btn.nextElementSibling; m.hidden = !m.hidden; hideTip(); }
  if (pick) { e.stopPropagation(); pick.closest(".kb-menu").hidden = true; pick.closest(".kebab").parentElement.dispatchEvent(new CustomEvent("kebab", { detail: pick.dataset.kb, bubbles: true })); }
});
// (code review 2026-12-08 #46) Escape closes an open ⋮ menu or project picker (only that: a pop-up around it stays) and goes back to its button
document.addEventListener("keydown", (e) => {
  if (e.key !== "Escape") return;
  const open = $$(".kb-menu, .pp-menu").filter((m) => !m.hidden);
  if (!open.length) return;
  e.preventDefault(); e.stopPropagation();
  open.forEach((m) => { m.hidden = true; if (m.matches(".pp-menu")) m.previousElementSibling?.setAttribute("aria-expanded", "false"); });
  open[0].previousElementSibling?.focus();
}, true);
// Search boxes: the words stay while you're on the page; typing redraws the list and keeps the cursor in the box.
const SEARCH = {}, SEARCH_DONE = {};
const searchBox = (key, placeholder = "Search…") => `<input type="search" class="f-q" data-q="${esc(key)}" value="${esc(SEARCH[key] || "")}" placeholder="${esc(placeholder)}" data-tip="Words to find; “-word” or “not word” leaves things out" aria-label="Search">`;
// A search: every word must be there; "-word", "!word" or "not word" must not be (2026-11-30: "not rigged", "-voiceover").
function searchWords(q) {
  const out = { want: [], not: [] }, ws = String(q || "").toLowerCase().split(/\s+/).filter(Boolean);
  for (let k = 0; k < ws.length; k++) {
    const w = ws[k];
    if ((w === "not" || w === "no" || w === "without") && ws[k + 1]) { out.not.push(ws[++k]); continue; }
    if ((w[0] === "-" || w[0] === "!") && w.length > 1) { out.not.push(w.slice(1)); continue; }
    out.want.push(w);
  }
  return out;
}
// One way to search, everywhere (2026-12-03, owner): every word, in any order; "-word" or "not word" leaves out.
const wordsMatch = (q, text) => { const { want, not } = searchWords(q), t = String(text || "").toLowerCase(); return want.every((x) => t.includes(x)) && !not.some((x) => t.includes(x)); };
const matches = (key, text) => wordsMatch(SEARCH[key], text);
const NOTHING = "Nothing matches.";
const nothingLine = () => `<div class="f-none muted">${NOTHING}</div>`;
// A page's or a list's empty place (shared: use these, don't copy); nothingFound: a web search that found nothing.
const emptyBox = (html = NOTHING) => `<div class="empty">${html}</div>`;
const nothingFound = (hint = "") => emptyBox(`Nothing found. Try other words${hint}.`);
// Searching things already on the page: hides those that don't match and says so when none does. items: the elements;
// text(el): what a search looks through (its data-text, else what it shows); box(el): what to hide (it, or what wraps it);
// into: where the "Nothing matches." line goes (else beside the items). Returns how many are shown.
function filterShown(q, items, { text = (el) => el.dataset.text || el.textContent, box = (el) => el, into = null } = {}) {
  let n = 0;
  items.forEach((el) => { const ok = wordsMatch(q, text(el)); box(el).hidden = !ok; if (ok) n++; });
  const host = into || (items[0] && box(items[0]).parentElement);
  if (host) {
    $(":scope > .f-none", host)?.remove();
    if (!n && String(q || "").trim()) host.insertAdjacentHTML("beforeend", nothingLine());
  }
  return n;
}
// (2026-12-17, owner) The list is drawn again 200 ms after the last key, and that draws a new box: the new one gets the
// cursor where it was in the old one (it went to the end, so a space typed between two words jumped the cursor), its
// scroll, and nothing is drawn while a word is being composed (an input method). Each box has its own timer.
const SEARCH_TIMERS = {};
function wireSearch(key, redraw = render) {
  const sel = `.f-q[data-q="${CSS.escape(key)}"]`, box = $(sel);
  if (!box) return;
  const later = () => {
    clearTimeout(SEARCH_TIMERS[key]);
    SEARCH_TIMERS[key] = setTimeout(() => {
      const old = $(sel), had = old && document.activeElement === old;
      const at = had ? [old.selectionStart, old.selectionEnd, old.selectionDirection, old.scrollLeft] : null;
      if (old) SEARCH[key] = old.value;
      SEARCH_DONE[key] = SEARCH[key];   // what was searched (the address shows this)
      redraw();
      const b = $(sel);
      if (!b || !had || b === old) return;   // the same box is still there: its cursor never moved
      if (b.value !== SEARCH[key]) b.value = SEARCH[key];
      b.focus();
      try { b.setSelectionRange(Math.min(at[0], b.value.length), Math.min(at[1], b.value.length), at[2] || "none"); } catch { /* */ }
      b.scrollLeft = at[3];
    }, 200);
  };
  // (2026-12-18, owner) nothing is searched while typing: Enter (or the box's own ✕) does it
  box.oninput = () => { SEARCH[key] = box.value; };
  box.addEventListener("keydown", (e) => { if (e.key === "Enter" && !e.isComposing) { e.preventDefault(); SEARCH[key] = box.value; later(); } });
  box.addEventListener("search", () => { if (!box.value) { SEARCH[key] = ""; later(); } });
}
// A list shown as cards: filter chips, a search box and a sort menu (the filter and sort are remembered).
// textOf(x) = what the search looks in; extra = more controls before the search box (projectPick: the Project menu);
// keep(x) = a further filter (inProject); filterLabel = the filter menu's name ("Status" where its choices are states,
// 2026-12-19). Returns {html, list (filtered, searched, sorted), wire, searching}.
function cardControls(key, sorts, filters, items, textOf, extra = "", { keep = () => true, placeholder, filterLabel = "Show" } = {}) {
  const sort = sorts[prefs[key + "sort"]] ? prefs[key + "sort"] : Object.keys(sorts)[0];
  const filter = filters[prefs[key + "filter"]] ? prefs[key + "filter"] : Object.keys(filters)[0];
  // (2026-12-20) the counts beside each choice count what the other filters (Project, Created, the search) leave, so a count
  // is what picking that choice shows (they counted every item: "All (81)" with 13 cards on screen)
  const left = items.filter(keep).filter((x) => inCreated(key, x)).filter((x) => matches(key, textOf(x)));
  let list = left.filter(filters[filter][1]).sort(sorts[sort][1]);   // (2026-12-19) + Created (ui/filters-menu.js)
  if (typeof xfList === "function") list = xfList(list);   // (2026-12-21) + the extra filters and orders picked (ui/menu-options.js)
  const html = `<div class="list-bar" data-key="${esc(key)}">
      ${searchBox(key, placeholder)}
      ${Object.keys(filters).length < 2 ? "" : `<select class="f-cfilter" aria-label="${esc(filterLabel)}" style="width:auto">${Object.entries(filters).map(([k, [label, f]]) => `<option value="${esc(k)}" ${k === filter ? "selected" : ""}>${esc(label)} (${left.filter(f).length})</option>`).join("")}</select>`}${extra}${createdPick(key, items)}
      <span class="grow"></span>
      <select class="f-csort" aria-label="Sort" style="width:auto">${Object.entries(sorts).map(([k, [label]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${label}</option>`).join("")}</select></div>`;
  const wire = (redraw = render) => {
    const bar = $(`.list-bar[data-key="${CSS.escape(key)}"]`);
    if (!bar) return;
    const fl = $(".f-cfilter", bar);   // (2026-12-19) a list with one kind of item has no Show menu
    if (fl) fl.onchange = (e) => { prefs[key + "filter"] = e.target.value; savePrefs(); redraw(); };   // (2026-12-17) the status chips are one dropdown now
    $(".f-csort", bar).onchange = (e) => { prefs[key + "sort"] = e.target.value; savePrefs(); redraw(); };
    const pj = $(".f-project", bar);
    if (pj) pj.onchange = (e) => { prefs[key + "project"] = e.target.value; savePrefs(); redraw(); };
    wireSearch(key, redraw);
  };
  return { html, list, wire, searching: !!(SEARCH[key] || "").trim() };
}
// The Project menu in a list's bar (All generations, Dashboards), and the filter it sets (prefs[key + "project"]).
const projectPick = (key) => `<label style="margin:0">Project</label>${projectSelect("", prefs[key + "project"] || "", "All projects", 'class="f-project"')}`;
const inProject = (key) => (r) => !prefs[key + "project"] || r.project_id === prefs[key + "project"];
const titleAndProject = (r) => r.title + " " + (reelProject(r)?.name || "");
// A video as a card: its thumbnail (the one chosen for YouTube, else a frame of the built video, loaded only when near
// the screen, else the placeholder picture), its title, clips and where it's posted. Clicking it plays it in the player
// beside the list (videoPlayer); ✎ edits it, and 📁 (in All generations) opens its project.
function videoCard(r, withProject = false) {
  const p = reelProject(r), ready = r.clips.filter((c) => c.status === "ready").length;
  const posts = PLATFORMS().flatMap((pl) => recsOf(r, pl).map(([acc, x]) => [pl, acc, x]));
  const posted = posts.filter(([, , x]) => x.state === "posted").map(([pl, acc]) => `<span class="badge posted" data-tip="Posted to ${esc(PLAT[pl].name)} · ${esc(accLabel(pl, acc))}">${platformIcon(pl, 12)}</span>`).join("");
  const pic = r.thumb?.file ? `<img src="/user-data/${esc(r.thumb.file)}?m=${esc(r.thumb.made || "")}" alt="" loading="lazy">`
    : r.final_file ? `<video data-src="/${esc(r.final_file)}#t=0.5" muted preload="none" playsinline></video>` : `<span class="vcard-ph">${r.phase === "script" ? "📝 Script" : "Not built"}</span>`;
  return `<div class="vcard" data-vplay="${esc(r.id)}" tabindex="0" role="button" aria-label="Play ${esc(r.title)}">
    <span data-ct="preview" class="vcard-pic ${r.final_format === "landscape" || (!r.final_file && r.format === "landscape") ? "wide" : ""}">${pic}<span class="vcard-play" aria-hidden="true">▶</span></span>
    <span class="vcard-head"><span class="vcard-title" data-tip="${esc(r.title)}">${esc(r.title)}</span>
      <span class="vcard-acts" data-ct="actions">${withProject && p ? `<button type="button" class="mini-btn vc-act" data-vact="project" data-tip="Open its project, ${esc(p.name)}" aria-label="Open its project">📁</button>` : ""}<button type="button" class="mini-btn vc-act" data-vact="export" data-tip="Export as one file: this video with its pictures, voices and settings (to back up or move to another Mac)" aria-label="Export this video as one file">⬇</button><button type="button" class="mini-btn vc-act" data-vact="edit" data-tip="Edit this video" aria-label="Edit this video">✎</button></span></span>
    <span class="vcard-sub">${withProject && p ? `<span data-ct="project">${avatar(p, 14)} ${esc(p.name)} · </span>` : ""}<span data-ct="clips">${r.clips.length} clip${r.clips.length === 1 ? "" : "s"}${r.clips.length ? ` · ${ready} ready` : ""}${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}</span></span>
    <span class="vcard-tags" data-ct="status">${phaseBadge(r)}${posted}</span>${ctWhen(r)}</div>`;
}
// The player beside a list of video cards (a project's videos, All generations): clicking a card plays that video here,
// or says it isn't made yet; again stops it. Only the one playing is loaded. It carries on when the page is drawn again.
const videoPlayer = () => `<div class="tp-play card vp-area" role="region" aria-label="Player"><div class="row between" style="gap:6px"><b class="tp-play-name">Player</b>
      <button type="button" class="ghost small vp-stop" hidden data-tip="Stop it">⏹ Stop</button></div>
    <div class="tp-pv tp-play-pv vp-pv"><span class="tp-pv-note">Click a video's card to play it here</span></div>
    <div class="muted tp-play-note" style="font-size:var(--size-small)">One plays at a time. ✎ on a card edits it.</div></div>`;
const VP = { id: "", el: null, moved: 0, paused: false };
function wireVideoPlayer(root) {
  const pa = $(".vp-area", root);
  if (!pa) return;
  const pv = $(".vp-pv", pa), note = $(".tp-pv-note", pv), name = $(".tp-play-name", pa), stopBtn = $(".vp-stop", pa);
  const show = (r, card) => {
    $$(".vcard.playing", root).forEach((x) => x.classList.remove("playing"));
    card?.classList.add("playing");
    name.textContent = "▶ " + r.title; stopBtn.hidden = false; VP.id = r.id;
    pv.style.aspectRatio = (r.final_file ? r.final_format : r.format) === "landscape" ? "16/9" : "9/16";
  };
  const stop = () => {
    if (VP.el) { dropMedia(VP.el, true); VP.el = null; }
    pv.classList.remove("on", "none"); note.textContent = "Click a video's card to play it here"; pv.style.aspectRatio = "";
    name.textContent = "Player"; stopBtn.hidden = true; VP.id = "";
    $$(".vcard.playing", root).forEach((x) => x.classList.remove("playing"));
  };
  const play = (r, card) => {
    stop(); show(r, card);
    if (!r.final_file) { pv.classList.add("none"); note.textContent = r.phase === "script" ? "Video not generated yet: it's still a script." : "Video not generated yet: build it on its page (⋮ → Edit)."; return; }
    const v = VP.el = Object.assign(document.createElement("video"), { src: `/${r.final_file}?b=${r.final_built || ""}`, controls: true, autoplay: true, playsInline: true });
    v.className = "vp-video"; VP.paused = false;
    v.onpause = () => { if (Date.now() - VP.moved > 400) VP.paused = true; };   // paused by you, not by the page being drawn again
    v.onplay = () => { VP.paused = false; };
    pv.append(v); pv.classList.add("on");
  };
  stopBtn.onclick = stop;
  $$("[data-vplay]", root).forEach((card) => {
    const r = reelOf(card.dataset.vplay);
    if (!r) return;
    const toggle = () => { hideTip(); if (VP.id === r.id) stop(); else play(r, card); };
    card.onclick = (e) => {
      const b = e.target.closest("[data-vact]");
      if (b) { e.stopPropagation(); hideTip(); if (b.dataset.vact === "edit") go(r.project_id, r.id); else if (b.dataset.vact === "export") exportOneFile({ videos: [r.id] }, r.title, b); else go(r.project_id); return; }
      toggle();
    };
    card.onkeydown = (e) => { if (e.target === card && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); toggle(); } };
  });
  // drawn again while one was chosen: the same video carries on where it was (or shows "not generated" again)
  const r = VP.id && reelOf(VP.id);
  if (!r) { VP.id = ""; VP.el = null; return; }
  const card = $(`[data-vplay="${CSS.escape(r.id)}"]`, root);
  if (VP.el && r.final_file) { show(r, card); VP.moved = Date.now(); pv.append(VP.el); pv.classList.add("on"); if (!VP.paused && !VP.el.ended) VP.el.play().catch(() => {}); }
  else { VP.el = null; play(r, card); }
}

