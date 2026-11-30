// Pixel Studios front end: plain JS, no build step.
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
let S = { sites: [], projects: [], reels: [], connections: {}, config: {} };
// Connections (2026-11-29): three groups along the top (Video based, Image based, Audio based), each with its sections as
// sub-tabs. [group, label, icon, [[page, address, label, kind of site, medium (scorers and removers), icon]]]. Addresses:
// /connections/<group>/<section>; the older one-part ones (/connections/video, /connections/scoring…) still open.
const CONN_GROUPS = [
  ["video", "Video based", "video-sites", [["sites", "generation", "Generation", "video", "", "video-sites"], ["clip-sites", "clipping", "Clipping", "clipping", "", "video-clipping"],
    ["score-video", "scoring", "Scoring", "scoring", "video", "scoring"], ["bg-video", "background-removal", "Background removal", "background-removal", "video", "background-removal"]]],
  ["image", "Image based", "images", [["images", "generation", "Generation", "images", "", "images"], ["score-sites", "scoring", "Scoring", "scoring", "image", "scoring"],
    ["bg-sites", "background-removal", "Background removal", "background-removal", "image", "background-removal"]]],
  ["audio", "Audio based", "audio", [["audio", "generation", "Generation", "audio", "", "audio"], ["cap-sites", "captions", "Captions", "captions", "", "captions"],
    ["score-audio", "scoring", "Scoring", "scoring", "audio", "scoring"]]]];
const CONN_PAGE = {};
CONN_GROUPS.forEach(([g, gl, gic, subs]) => subs.forEach(([pg, sub, l, kind, medium, ic]) => { CONN_PAGE[pg] = { group: g, groupLabel: gl, groupIcon: gic, sub, label: l, kind, medium, icon: ic }; }));
const CONN_ADDR = Object.fromEntries(Object.entries(CONN_PAGE).map(([pg, x]) => [pg, `${x.group}/${x.sub}`]));
const ADDR_CONN = { ...Object.fromEntries(Object.entries(CONN_ADDR).map(([k, v]) => [v, k])),
  video: "sites", clipping: "clip-sites", captions: "cap-sites", audio: "audio", images: "images", image: "images", scoring: "score-sites", "background-removal": "bg-sites" };   // older addresses
let view = parseHash();
// Page choices only (sorting, filters, folded groups, theme). Carried over from the app's old name once.
const prefs = JSON.parse(localStorage.getItem("pixelstudios-prefs") || localStorage.getItem("reelstudio-prefs") || "{}");
const savePrefs = () => localStorage.setItem("pixelstudios-prefs", JSON.stringify(prefs));
// Every collapsible section starts closed. What you open stays open only while you're on that page: changing page,
// closing or reloading closes them all again. So open/closed is kept in memory, never saved.
if ("folded" in prefs || "sideOpen" in prefs || "sideClosed" in prefs || "foldsVersion" in prefs) {
  delete prefs.folded; delete prefs.sideClosed; delete prefs.sideOpen; delete prefs.foldsVersion; savePrefs();
}
const FOLD_STATE = {};   // card or clip -> closed?, for the page on screen
const SIDE_OPEN = {};    // left-menu groups and folders you opened (until a reload)
const openDetails = new Set();   // which "Edit details" boxes are open, kept across re-renders

// Pages have plain addresses: /home, /inbox, /<project>/<video>. Old "#/…" links still work (they're turned into these).
if (location.hash.startsWith("#/")) { history.replaceState(null, "", "/" + location.hash.slice(2)); view = parseHash(); }
// Connections' sections and Catalog's tabs have addresses named as on screen: /connections/video, /catalog/images…
// (inside, the pages keep short ids: "sites", "templates"…). Older addresses (/sites, /templates/images) still open.
function addr(a, b = "") {   // a page (and its sub-page) → its address
  if (CONN_ADDR[a] && !b) return `/connections/${CONN_ADDR[a]}`;
  if (a === "templates") return `/catalog${b ? "/" + encodeURIComponent(b === "motion" ? "motion-instructions" : b) : ""}`;
  return `/${encodeURIComponent(a)}${b ? "/" + encodeURIComponent(b) : ""}`;
}
function parseHash() {
  const [, a = "", b = "", c = ""] = location.pathname.split("/").map((x) => decodeURIComponent(x));
  if (a === "connections") return { page: ADDR_CONN[c ? `${b}/${c}` : b] || ADDR_CONN[b] || "sites", reelId: "" };
  if (a === "catalog") return { page: "templates", reelId: b === "motion-instructions" ? "motion" : b };
  if ((CONN_ADDR[a] && !b) || a === "templates") { history.replaceState(null, "", addr(a, b)); return parseHash(); }   // an older address
  return { page: a, reelId: b };
}
function go(a, b = "") {
  if (a === "connections" || a === "catalog") { history.pushState(null, "", `/${a}${b ? "/" + b.split("/").map(encodeURIComponent).join("/") : ""}`); view = parseHash(); window.scrollTo(0, 0); render(); return; }
  const to = addr(a, b);
  if (location.pathname !== to) history.pushState(null, "", to);
  view = parseHash();
  window.scrollTo(0, 0);
  render();
}
window.addEventListener("popstate", () => { view = parseHash(); render(); });
// Links inside the app (href="/inbox") change the page without reloading it.
document.addEventListener("click", (e) => {
  const a = e.target.closest("a[href^='/']");
  if (!a || a.target || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
  const href = a.getAttribute("href");
  if (/^\/(api|user-data|intro)\b/.test(href) || /\.[a-z0-9]{2,5}(\?|#|$)/i.test(href)) return;   // files and the intro page load normally
  e.preventDefault();
  if (a.closest("#modal")) $("#modal").close();
  const [, x = "", ...rest] = href.split("#")[0].split("/");
  go(decodeURIComponent(x), rest.map(decodeURIComponent).join("/"));
});

async function call(method, path, body, extraHeaders = {}) {
  const opts = { method, headers: { ...extraHeaders } };
  if (body instanceof Blob) opts.body = body;
  else if (body !== undefined) { opts.body = JSON.stringify(body); opts.headers["Content-Type"] = "application/json"; }
  let res;
  try { res = await fetch("/api/" + path, opts); }
  catch { S.offline = true; renderAlerts(); showError("Pixel Studios didn't answer, so that wasn't done. Is it still running?"); throw new Error("offline"); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) { showError(data.error || `Something went wrong (error ${res.status}).`); throw new Error(data.error); }
  await refresh(true);
  return data;
}

// Floating labels, pop-ups and messages go on the browser's top layer, so they show over an open pop-up (a <dialog>) too.
function onTop(el) {
  if (!el.popover) el.popover = "manual";
  try { if (el.matches(":popover-open")) el.hidePopover(); el.showPopover(); } catch { /* an older browser: z-index still works outside pop-ups */ }
}
function toast(msg) {
  const t = $("#toast");
  t.textContent = msg; onTop(t); t.classList.add("show");
  clearTimeout(toast.t); toast.t = setTimeout(() => t.classList.remove("show"), 3200);
}

// (an unsaved crop on a project page counts too, so a background redraw never undoes the box you just dragged)
const typing = () => ["INPUT", "TEXTAREA", "SELECT"].includes(document.activeElement?.tagName) || $("#modal").open
  || ($("#crop-save") && !$("#crop-save").disabled) || !!$(".clip-ed.editing") || !!$("#reel-look.dirty") || !!$("#snd-ed.dirty") || !!$("#proj-defaults.dirty") || !!$("#video-style.dirty") || !!$(".ct-box.dirty") || !!$(".mark-ed.dirty") || !!$(".wm-page.dirty") || !!$(".tpl-page.dirty") || !!$("#modal[open] .bk-ed") || !!DRAG;
// The page keeps a light outline of everything (GET /api/outline) and asks only "what changed since <rev>?".
// Heavy parts (a video's clips, script and publish details; an idea's full notes) are fetched when shown: see reelFull / ideaFull.
let REV = 0;
async function refresh(force = false) {
  try {
    const r = await fetch("/api/outline?since=" + REV);   // force = redraw even while typing (after your own action)
    if (!r.ok) throw new Error("outline " + r.status);
    const d = await r.json();
    if (S.offline) { S.offline = false; renderAlerts(); }
    if (d.same) { if (force) render(); return; }
    REV = d.rev;
    const byId = new Map(d.full ? [] : S.reels.map((x) => [x.id, x]));
    for (const x of d.reels) {
      byId.set(x.id, x);
      if (REELS_FULL.has(x.id)) staleReel(x.id);   // it changed: its full copy is out of date
    }
    if (d.full) for (const id of [...REELS_FULL.keys()]) staleReel(id);
    const { reels, reel_ids, rev, full, ...rest } = d;
    S = { ...rest, reels: reel_ids.map((id) => byId.get(id)).filter(Boolean) };
    for (const id of [...IDEAS_FULL.keys()]) {   // an idea that changed or went away drops its full copy
      const i = S.ideas.find((x) => x.id === id);
      if (!i || i.updated !== IDEAS_FULL.get(id).updated) IDEAS_FULL.delete(id);
    }
    ideaHits = null;
    liveSitePop();
    renderAlerts();
    renderSaveState();
    if (!typing() || force) render(); else refresh.pending = true;   // don't wipe what the user is typing
  } catch {   // the studio isn't answering (stopped, or the Mac went to sleep)
    if (!S.offline) { S.offline = true; renderAlerts(); }
  }
}

// ---- full copies, fetched when needed and let go of when not used for a while (newest last)
const REELS_FULL = new Map(), IDEAS_FULL = new Map(), loading = new Set();
const KEEP_FULL = 12;
function keep(map, id, v) {
  map.delete(id); map.set(id, v);
  for (const k of [...map.keys()]) if (map.size > KEEP_FULL && k !== view.reelId) map.delete(k);
}
// A video's full copy, or null (then it's fetched and the page redrawn when it arrives).
function reelFull(id, fetchIt = true) {
  const r = REELS_FULL.get(id);
  if (r) { keep(REELS_FULL, id, r); return r; }
  if (fetchIt) loadFull("reels", id, REELS_FULL);
  return null;
}
function ideaFull(id, fetchIt = true) {
  const i = IDEAS_FULL.get(id);
  if (i) return i;
  if (fetchIt) loadFull("ideas", id, IDEAS_FULL);
  return null;
}
async function loadFull(kind, id, map) {
  if (loading.has(kind + id)) return;
  loading.add(kind + id);
  try {
    const r = await fetch(`/api/${kind}/${encodeURIComponent(id)}`);
    if (r.ok) keep(map, id, await r.json());
  } catch { /* shown as still loading; the next change tries again */ }
  loading.delete(kind + id);
  if (!typing()) render(); else refresh.pending = true;
}
const fetchFull = async (kind, id, map) => { map.delete(id); await loadFull(kind, id, map); return map.get(id); };
// A changed video: refetch it if it's on screen (its page, or an open "Edit details" box), else just forget it.
function staleReel(id) {
  REELS_FULL.delete(id);
  if (view.reelId === id || [...openDetails].some((k) => k.endsWith(id))) loadFull("reels", id, REELS_FULL);
}

// ---- saving: edits wait for Save / autosave; real actions save everything
const edit = (path, body) => call("POST", path, body, { "X-Defer": "1" });

// ---- undo and redo (↶ ↷ next to Save, ⌘Z and ⇧⌘Z), for the whole studio
// Each change you make here is kept as a step: what it was called, how to do it again, how to take it back, and the page
// it shows on. Undo never changes something out of sight: if the step is on another page, the first press takes you
// there and says what it would do; the next press does it. Every undo and redo says what it did, bottom left.
// Deleting (videos, clips, projects, ideas, pictures) removes files, so it can't be undone; uploads and posts neither.
const HIST = [], FUTURE = [];
const pagePath = () => location.pathname;
async function act(label, run, back, where = pagePath()) {
  const out = await run();   // a failed change throws, and leaves no step
  HIST.push({ label, run, back, where });
  if (HIST.length > 100) HIST.shift();
  FUTURE.length = 0;
  undoButtons();
  return out;
}
let stepping = false;
async function stepHistory(dir) {
  if (stepping) return;
  const from = dir === "undo" ? HIST : FUTURE, to = dir === "undo" ? FUTURE : HIST, e = from.at(-1);
  if (!e) return undoNote(`Nothing to ${dir}.`);
  if (e.where && e.where !== pagePath()) {
    const [, a = "", b = ""] = e.where.split("/").map((x) => decodeURIComponent(x));
    go(a, b);
    return undoNote(`That ${dir} changes something on another page: “${e.label}”. Now showing it. Press ${dir === "undo" ? "↶ (⌘Z)" : "↷ (⇧⌘Z)"} again to ${dir} it.`, true);
  }
  stepping = true;
  try {
    await (dir === "undo" ? e.back : e.run)();
    from.pop(); to.push(e);
    undoNote(`${dir === "undo" ? "↶ Undid" : "↷ Redid"}: ${e.label}`);
  } catch (err) {
    undoNote(`Couldn't ${dir} “${e.label}”${err?.message ? ": " + err.message : ""}.`, true);
  }
  stepping = false;
  undoButtons();
}
function undoButtons() {
  const u = $("#btn-undo"), r = $("#btn-redo");
  if (!u) return;
  u.disabled = !HIST.length; r.disabled = !FUTURE.length;
  u.dataset.tip = HIST.length ? `Undo: ${HIST.at(-1).label} (⌘Z)` : "Nothing to undo (⌘Z)";
  r.dataset.tip = FUTURE.length ? `Redo: ${FUTURE.at(-1).label} (⇧⌘Z)` : "Nothing to redo (⇧⌘Z)";
}
function undoNote(text, warn = false) {
  const n = $("#undo-note");
  n.textContent = text;
  n.classList.toggle("warn", warn);
  n.hidden = false;
  onTop(n);
  requestAnimationFrame(() => n.classList.add("show"));
  clearTimeout(undoNote.t);
  undoNote.t = setTimeout(() => { n.classList.remove("show"); setTimeout(() => { if (!n.classList.contains("show")) n.hidden = true; }, 250); }, warn ? 9000 : 4500);
}
const short = (t, n = 40) => { t = String(t ?? "").replace(/\s+/g, " ").trim(); return t.length > n ? t.slice(0, n - 1) + "…" : t || "(empty)"; };
// A change to some fields of one thing: undo puts the old values back. kind/what name it in the note.
const editStep = (label, path, body, before, where, deferred = true) => {
  const send = (b) => deferred ? edit(path, b) : call("POST", path, b);
  return act(label, () => send(body), () => send(before), where);
};
async function saveNow() {
  const r = await call("POST", "save").catch(() => null);
  if (r) toast(r.saved ? `Saved ${r.saved} change${r.saved === 1 ? "" : "s"}` : "Nothing to save");
}
function renderSaveState() {
  const n = S.config?.unsaved || 0, b = $("#btn-save");
  if (!b) return;
  b.disabled = !n;
  b.classList.toggle("ghost", !n);
  b.textContent = n ? `Save (${n})` : "Saved";
  b.title = n ? `${n} change${n === 1 ? "" : "s"} not saved yet${S.config.autosave ? ` · autosave after ${autosaveLabel(S.config.autosave)}` : " · autosave is off"} (⌘S)`
    : `Everything is saved${S.config?.saved_at ? ` (last save ${new Date(S.config.saved_at).toLocaleTimeString()})` : ""}`;
  $$("[data-autosave]").forEach((x) => {
    const on = Number(x.dataset.autosave) === Number(S.config?.autosave ?? 60);
    x.setAttribute("aria-checked", String(on)); x.classList.toggle("on", on);
  });
  const as = Number(S.config?.autosave ?? 60);
  const an = $("#autosave-now"); if (an) an.textContent = as ? "after " + autosaveLabel(as) : "off";
}
const autosaveLabel = (sec) => sec >= 60 ? `${sec / 60} min` : `${sec} s`;
document.addEventListener("focusout", () => setTimeout(() => {
  if (refresh.pending && !typing()) { refresh.pending = false; render(); }
}, 50));
// Ask every 2 s while you're using the page, every 10 s after 5 idle minutes, and not at all while the tab is hidden.
let lastActive = Date.now();
["pointerdown", "keydown", "wheel"].forEach((ev) => document.addEventListener(ev, () => { lastActive = Date.now(); }, { passive: true }));
let lastPoll = 0;
setInterval(() => {
  if (document.hidden) return;
  const every = Date.now() - lastActive > 5 * 60000 ? 10000 : 2000;
  if (Date.now() - lastPoll < every - 100) return;
  lastPoll = Date.now();
  refresh();
}, 1000);
document.addEventListener("visibilitychange", () => { if (!document.hidden) { lastActive = Date.now(); refresh(); } });

const projectOf = (id) => S.projects.find((s) => s.id === id);
const siteOf = (id) => S.sites.find((s) => s.id === id);
const reelsOf = (id) => S.reels.filter((r) => r.project_id === id);
const siteName = (p) => siteOf(p.site)?.name || `missing site “${p.site}”`;
const fmtDate = (iso) => iso ? new Date(iso).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" }) : "";
const num = (v) => v == null ? "–" : Number(v).toLocaleString();
const FORMATS = { vertical: "Vertical 9:16", landscape: "Landscape 16:9" };

const PLAT = {
  instagram: { name: "Instagram", color: "#d6609a",
    stats: [["views", "Views"], ["reach", "Reach"], ["likes", "Likes"], ["comments", "Comments"], ["shares", "Shares"], ["saved", "Saves"]] },
  youtube: { name: "YouTube", color: "#e5604f", stats: [["views", "Views"], ["likes", "Likes"], ["comments", "Comments"]] },
};
const STATE_CLASS = { "ready": "ready", "posted": "posted", "uploading": "uploading", "failed": "error", "not suitable": "", "not ready": "", "scheduled": "waiting" };
const whenText = (iso) => { const d = new Date(iso); return isNaN(d) ? iso : d.toLocaleString([], { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }); };
const stateBadge = (st, label) => `<span class="badge ${STATE_CLASS[st] ?? ""}">${esc(label || st)}</span>`;
const phaseBadge = (r) => `<span class="badge ${r.phase === "ready" ? "ready" : r.phase === "in progress" ? "waiting" : ""}">${esc(r.phase === "ready" ? "built" : r.phase)}</span>`;
const kindLabel = (r) => r.youtube_kind === "short" ? "Short" : "Video";
const sumStat = (r, k) => PLATFORMS().reduce((n, pl) => n + Object.values((r.publish || {})[pl] || {}).reduce((m, x) => m + (Number(x.stats?.[k]) || 0), 0), 0);
const totalViews = (r) => sumStat(r, "views");
const totalLikes = (r) => sumStat(r, "likes");
// The Instagram and YouTube marks, drawn here (no downloads), used to label their dashboards and accounts.
let iconSeq = 0;   // each Instagram mark gets its own gradient id
function platformIcon(pl, size = 18) {
  if (pl === "youtube") return `<svg class="pf-icon" width="${size}" height="${size}" viewBox="0 0 24 24" role="img" aria-label="YouTube">
    <rect x="1" y="4.5" width="22" height="15" rx="4.2" fill="#ff0033"/><path d="M9.75 8.6v6.8L15.6 12z" fill="#fff"/></svg>`;
  const g = "igg" + (++iconSeq);
  return `<svg class="pf-icon" width="${size}" height="${size}" viewBox="0 0 24 24" role="img" aria-label="Instagram">
    <defs><radialGradient id="${g}" cx="0.28" cy="1.05" r="1.2">
      <stop offset="0" stop-color="#fdd835"/><stop offset="0.25" stop-color="#fb8c00"/><stop offset="0.5" stop-color="#e91e63"/>
      <stop offset="0.75" stop-color="#c2185b"/><stop offset="1" stop-color="#6a1b9a"/></radialGradient></defs>
    <rect x="1.5" y="1.5" width="21" height="21" rx="6" fill="url(#${g})"/>
    <rect x="5.6" y="5.6" width="12.8" height="12.8" rx="3.8" fill="none" stroke="#fff" stroke-width="1.7"/>
    <circle cx="12" cy="12" r="3.1" fill="none" stroke="#fff" stroke-width="1.7"/><circle cx="16.3" cy="7.7" r="0.95" fill="#fff"/></svg>`;
}

// ------------------------------------------------------------ rendering
const PAGES = ["home", "all", "compiling", "bg-sites", "bg-video", "score-video", "score-audio", "ideas", "instructions", "library", "hashtags", "captions", "inbox", "watermarks", "templates", "template", "cap-sites", "score-sites", "audio", "images", "clip-sites", "help-clipping", "help-instagram", "help-ideas", "help-inbox", "help-templates", "help-catalog", "help-local", "sites", "dash-instagram", "dash-youtube", "help", "help-agents"];
// The guides (⚙ ▾ → How to use) are a page of their own, without the left menu. The ← in the top bar goes to the
// intro page everywhere else; on the guides it goes back to the page you were on before opening them.
const isGuide = (pg) => pg === "help" || pg.startsWith("help-");
let lastPage = "/home";
// ← in the top bar goes back to the page you were on (like the browser's Back); on the first page you opened, to the intro page.
const TRAIL = [];
function topBack() {
  const guide = isGuide(view.page), b = $("#top-back");
  document.body.classList.toggle("guide-mode", guide);
  if (!guide) lastPage = location.pathname;
  const here = location.pathname;
  if (TRAIL.at(-1) !== here) { if (TRAIL.at(-2) === here) TRAIL.pop(); else TRAIL.push(here); }
  const prev = TRAIL.at(-2);
  b.setAttribute("href", prev || "/intro");
  b.dataset.tip = prev ? "Back to the page you were on" : "Back to the intro page";
  b.setAttribute("aria-label", b.dataset.tip);
}
$("#top-back").addEventListener("click", (e) => {
  if (!TRAIL.at(-2)) return;   // nothing before: the link goes to the intro page
  e.preventDefault(); e.stopPropagation();
  history.back();
}, true);
let shownPath = null;
function resetFolds() {   // a new page: every section closed again
  for (const k in FOLD_STATE) delete FOLD_STATE[k];
  KEEP_OPEN.clear(); openDetails.clear(); openMarks.clear();
  for (const k in SEARCH) delete SEARCH[k];
  inboxOpenIdea = "";
}
function render() {
  if (!PAGES.includes(view.page) && !projectOf(view.page)) view.page = "home";
  if (location.pathname !== shownPath) { shownPath = location.pathname; resetFolds(); }
  topBack();
  if (tipFor && !tipFor.isConnected) hideTip();
  renderPage();
  foldCards();
  lazyMedia();
  keepOpen();
  subTabs();
  foldsButton();
  libButtons($("#main"));
}
// Sub-tabs (2026-11-29): the sections of a video's tabs (Setup, Branding, Components, Publish) and of a project's tabs
// (Default settings…) show as a row of small tabs, like a scene's BG tab (Picture, Video): one section at a time,
// the one you picked kept per tab (SUBTAB). The section stays a <details> underneath (open = shown), so what reacts to
// opening one (Crop & watermark draws the crop box) still works.
const SUBTAB = {};
function subTabs() {
  const groups = [...$$("#main .re-vbody > .re-sec"), ...$$("#main .pj-pane")];
  groups.forEach((g) => {
    const secs = [...g.querySelectorAll(":scope > details.pd-sec[id]")];
    if (secs.length < 2 || g.querySelector(":scope > .sub-tabs")) return;
    const key = g.classList.contains("pj-pane") ? "pj:" + g.dataset.pj : "re:" + RE.btab;
    let on = secs.some((d) => d.id === SUBTAB[key]) ? SUBTAB[key] : (secs.find((d) => d.open) || secs[0]).id;
    const label = (d) => { const sm = d.querySelector(":scope > summary").cloneNode(true); sm.querySelectorAll(".ep-hint, .help-i, .help").forEach((x) => x.remove()); return sm.textContent.replace(/\s+/g, " ").trim(); };
    const hint = (d) => d.querySelector(":scope > summary .ep-hint")?.textContent.trim() || "";
    const nav = document.createElement("div");
    nav.className = "sub-tabs"; nav.setAttribute("role", "tablist");
    nav.innerHTML = secs.map((d) => `<button type="button" role="tab" class="tog small sub-tab" data-sub="${esc(d.id)}" aria-pressed="${d.id === on}" aria-selected="${d.id === on}" ${hint(d) ? `data-tip="${esc(hint(d))}"` : ""}>${esc(label(d))}</button>`).join("");
    g.classList.add("subtabbed");
    secs[0].before(nav);
    const apply = () => secs.forEach((d) => {
      const sel = d.id === on;
      d.hidden = !sel;
      if (sel !== d.open) d.open = sel;
    });
    apply();
    nav.addEventListener("click", (e) => {
      const b = e.target.closest("[data-sub]");
      if (!b || b.dataset.sub === on) return;
      on = SUBTAB[key] = b.dataset.sub;
      $$("[data-sub]", nav).forEach((x) => { x.setAttribute("aria-pressed", String(x === b)); x.setAttribute("aria-selected", String(x === b)); });
      apply();
    });
  });
}

// Previews (video frames) and pictures load only once they're near the screen.
const mediaWatch = "IntersectionObserver" in window ? new IntersectionObserver((seen) => seen.forEach((e) => {
  if (!e.isIntersecting) return;
  const el = e.target;
  mediaWatch.unobserve(el);
  if (el.tagName === "VIDEO") el.preload = "metadata";
  el.src = el.dataset.src;
  el.removeAttribute("data-src");
}), { rootMargin: "300px" }) : null;
function lazyMedia() {
  $$("#main [data-src]").forEach((el) => mediaWatch ? mediaWatch.observe(el) : (el.src = el.dataset.src));
}
function renderPage() {
  if (!PAGES.includes(view.page) && !projectOf(view.page)) view.page = "home";
  renderSidebar();
  if (view.page === "help") return renderDocs("human");
  if (view.page === "help-agents") return renderDocs("agents");
  if (view.page === "help-instagram") return renderDocs("instagram");
  if (view.page === "help-ideas") return renderDocs("ideas");
  if (view.page === "help-inbox") return renderDocs("inbox");
  if (view.page === "help-templates") return renderDocs("templates");
  if (view.page === "help-local") return renderDocs("local");
  if (view.page === "help-catalog") return renderDocs("catalog");
  if (view.page === "help-clipping") return renderDocs("clipping");
  docsShown = "";
  if (view.page === "home") return renderHome();
  if (view.page === "all") return renderAll();
  if (view.page === "compiling") return renderCompiling();
  if (view.page === "ideas") return renderIdeas();
  if (view.page === "instructions") return renderInstructions();
  if (view.page === "library" || view.page === "hashtags") return renderLibrary("hashtags");
  if (view.page === "captions") return renderLibrary("caption");
  if (view.page === "inbox") return renderInbox();
  if (view.page === "watermarks") return renderWatermarks();
  if (view.page === "templates") return renderTemplates();
  if (view.page === "template") return renderTemplatePage(view.reelId || "new");
  if (CONN_PAGE[view.page]) return renderSites(CONN_PAGE[view.page].kind, CONN_PAGE[view.page].medium);   // Connections
  if (view.page === "dash-instagram") return renderDash("instagram");
  if (view.page === "dash-youtube") return renderDash("youtube");
  const reel = S.reels.find((r) => r.id === view.reelId);
  if (reel) renderReel(reel);
  else if (projectOf(view.page)) renderProject(projectOf(view.page));
  else $("#main").innerHTML = `<div class="empty">Create a project to start: pick a site from <a href="/sites">the catalog</a>.</div>`;
}

// ------------------------------------------------------------ Home: the front page (kept short on purpose)
function renderHome() {
  const built = S.reels.filter((r) => r.final_file).length;
  const posted = S.reels.filter(postedAnywhere).length;
  const first = S.projects[0];
  $("#main").innerHTML = `
    <section class="home-hero">
      <img src="/logo.svg" alt="" width="72" height="72">
      <div>
        <h2>Make short AI videos, keep them in one place, post them everywhere.</h2>
        <p class="muted">Use free AI video sites by hand, and Pixel Studios does the rest: it picks up your downloads, crops and joins the clips, and publishes to Instagram and YouTube.</p>
        <div class="home-actions">
          <button id="home-new">${first ? "+ New video" : "+ New project"}</button>
          <button class="ghost" data-go="all">All generations</button>
          <button class="ghost" data-go="ideas">Idea Board</button>
          <a class="tour-link" href="/intro.html">Take the tour →</a>
        </div>
      </div>
    </section>
    <div class="home-stats">
      <div><b>${S.projects.length}</b><span>projects</span></div>
      <div><b>${S.reels.length}</b><span>videos</span></div>
      <div><b>${built}</b><span>built</span></div>
      <div><b>${posted}</b><span>posted</span></div>
    </div>
    <div class="home-grid">
      <div class="card"><h3>🎬 Make</h3><p class="muted">Each project keeps one site, one shape and one look, so its videos match.</p></div>
      <div class="card"><h3>🗂 Organise</h3><p class="muted">Clips are filed by site and video. Ideas wait on the Idea Board until you use them.</p></div>
      <div class="card"><h3>🚀 Publish</h3><p class="muted">Send finished videos to your Instagram accounts and YouTube channels from the dashboards.</p></div>
    </div>
    <div class="card">
      <h3>Getting started</h3>
      <ol class="home-steps">
        <li>Pick a site in <a href="/sites">Video</a> (or <a href="/clip-sites">Clipping</a> to cut long videos into shorts) and make a project for it.</li>
        <li>Add a video, copy each clip's prompt to the site, and download the result. It's picked up by itself.</li>
        <li>Build the video, then post it from the <a href="/dash-instagram">Instagram</a> or <a href="/dash-youtube">YouTube</a> dashboard.</li>
      </ol>
      <p class="muted">More help: <a href="/help">How to use</a>.</p>
    </div>`;
  $$("[data-go]", $("#main")).forEach((b) => b.onclick = () => go(b.dataset.go));
  $("#home-new").onclick = () => first ? go(first.id) : editProject(null);
}

// ------------------------------------------------------------ Folding cards
// Every card on a page whose header is an h3 becomes a dropdown: click its header to fold it.
// Page-heading cards (h2) stay open, except a project's own card. Open/closed lasts only while you're on the page.
const FOLDS_START_CLOSED = true;   // every dropdown starts closed; what you open stays open only while you're on the page
function foldKind() {
  if (view.reelId && S.reels.some((r) => r.id === view.reelId)) return "reel";
  if (projectOf(view.page)) return "project";
  return view.page;
}
function foldCards() {
  const kind = foldKind();
  const store = FOLD_STATE;
  $$("#main .clip").forEach((clip) => {   // a video's clips: the heading row stays, the rest folds
    if (clip.classList.contains("fold")) return;
    const head = $(".clip-head", clip), h3 = head && $("h3", head);
    if (!h3) return;
    const key = kind + ":clip:" + clip.dataset.clip;
    const closed = key in store ? store[key] : FOLDS_START_CLOSED;
    clip.classList.add("fold");
    clip.classList.toggle("folded", closed);
    head.classList.add("fold-head");
    head.tabIndex = 0;
    head.setAttribute("role", "button");
    head.setAttribute("aria-expanded", String(!closed));
    h3.insertAdjacentHTML("afterbegin", `<span class="chev" aria-hidden="true">▸</span>`);
    const flip = () => {
      const now = !clip.classList.toggle("folded");
      head.setAttribute("aria-expanded", String(now));
      FOLD_STATE[key] = !now;
    };
    head.addEventListener("click", (e) => { if (!e.target.closest("button, a, input, select, textarea, label")) flip(); });
    head.addEventListener("keydown", (e) => { if (e.target === head && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); flip(); } });
  });
  $$("#main .card").forEach((card) => {
    if (card.closest(".home-grid") || card.classList.contains("fold") || card.classList.contains("nofold")) return;
    const head = card.firstElementChild;
    // a project's own card folds too (its name and buttons stay in view); other page-heading cards don't
    const h3 = head?.matches("h3") ? head : head?.matches(".row") ? $("h3", head) || (kind === "project" ? $("h2", head) : null) : null;
    if (!h3 || card.children.length < 2) return;
    const key = card.dataset.idea ? "idea:" + card.dataset.idea : kind + ":" + h3.textContent.replace(/\s+/g, " ").trim().slice(0, 60);
    const closed = key in store ? store[key] : FOLDS_START_CLOSED;
    card.classList.add("fold");
    card.classList.toggle("folded", closed);
    head.classList.add("fold-head");
    head.tabIndex = 0;
    head.setAttribute("role", "button");
    head.setAttribute("aria-expanded", String(!closed));
    h3.insertAdjacentHTML("afterbegin", `<span class="chev" aria-hidden="true">▸</span>`);
    const flip = () => {
      const now = !card.classList.toggle("folded");
      head.setAttribute("aria-expanded", String(now));
      FOLD_STATE[key] = !now;
    };
    const tryFlip = async () => {
      const saveBtn = $("[data-save]:not(:disabled)", card);
      if (!card.classList.contains("folded") && (card.classList.contains("dirty") || $(".dirty", card) || saveBtn)) {
        const a = await askSave(!!saveBtn, "This section");
        if (a === "cancel") return;
        if (a === "save") saveBtn.click();
        flip();
        if (a === "discard") render();   // back to what's saved
        return;
      }
      flip();
    };
    head.addEventListener("click", (e) => {
      if (e.target.closest("button, a, input, select, textarea, label, [contenteditable], #proj-avatar")) return;
      tryFlip();
    });
    head.addEventListener("keydown", (e) => {
      if (e.target !== head || (e.key !== "Enter" && e.key !== " ")) return;
      e.preventDefault();
      tryFlip();
    });
  });
}

// RULE: every entry in the left menu has a logo. Pass one: appIcon("<name>") for the app's own pages
// (a file in static/icons/, part of the website, never user data), avatar(project) for projects
// (the only pictures the user sets), platformIcon(platform) for dashboards.
// ------------------------------------------------------------ Script inbox: scripts AI agents wrote, for you to review
// Files in user-data/work/agent-scripts/. Fetched only while this page is open; your changes stay in the form (inboxDraft)
// until you press Save changes or Create.
const inbox = { rev: -1, list: null, folder: "" };
const inboxDraft = {};
const INBOX_FIELDS = ["project", "title", "script", "prompts", "caption", "youtube_title", "youtube_description", "youtube_tags"];
async function loadInbox() {
  const want = REV;
  inbox.rev = want;
  try {
    const d = await fetch("/api/agent-scripts").then((r) => r.json());
    inbox.list = d.scripts || [];
    inbox.folder = d.folder || "";
  } catch { inbox.list = inbox.list || []; }
  for (const k of Object.keys(inboxDraft)) if (!inbox.list.some((x) => x.name === k)) delete inboxDraft[k];
  if (view.page === "inbox" && !typing()) renderInbox();
}
function inboxValue(x, k) {
  const d = inboxDraft[x.name];
  if (d && k in d) return d[k];
  if (k === "prompts") return (x.prompts || []).map((p) => typeof p === "string" ? { visual: p } : { ...p });   // each scene as an object
  if (k === "images") return (x.images || []).map((y) => ({ ...y }));
  if (SS_KEYS.includes(k)) return x[k] ?? null;
  return x[k] || "";
}
let inboxOpenIdea = "";   // "<file>#<n>": a clip idea just added, shown open
// Titles already used in this project: its videos, and scripts waiting in the inbox for it (so an agent doesn't repeat them).
function existingTitles(pid) {
  const seen = new Set();
  return [...S.reels.filter((r) => r.project_id === pid).map((r) => r.title), ...(inbox.list || []).filter((x) => x.ok !== false && (!x.project || x.project === pid)).map((x) => x.title)]
    .map((t) => String(t || "").trim()).filter((t) => t && !seen.has(t.toLowerCase()) && seen.add(t.toLowerCase()));
}
function handoffText() {
  const pid = prefs.inboxProject || S.projects[0]?.id || "";
  const n = prefs.inboxCount || 5;
  const p = projectOf(pid);
  return `Read agents/main.md in "${S.config?.app_dir || "the Pixel Studios folder"}" and the files it points to for writing scripts (agents/scripts.md), and my instructions in user-data/work/user-instructions.md (follow every one there). `
    + `Then write ${n} video script${n === 1 ? "" : "s"} for my "${p ? p.name : "…"}" project${p ? ` (id ${p.id}: ${p.topic || ""})` : ""} into the script inbox. `
    + `Give each a title, a short voiceover script, 3 to 6 clip ideas, an Instagram caption and YouTube text. `
    + `Only write to the inbox: don't create videos, change anything else or upload.`
    + (existingTitles(pid).length ? ` These videos already exist or are waiting in the inbox, so don't repeat them or make near-copies of them: `
      + existingTitles(pid).slice(0, 80).map((t) => `"${t}"`).join("; ") + "." : "");
}

const INBOX_SORTS = { newest: ["Newest first", (a, b) => (b.modified || "").localeCompare(a.modified || "")], oldest: ["Oldest first", (a, b) => (a.modified || "").localeCompare(b.modified || "")],
  title: ["Title A–Z", (a, b) => String(a.title || a.name).localeCompare(String(b.title || b.name))] };
const INBOX_FILTERS = { all: ["All", () => true], ideas: ["With scenes", (x) => x.ok && (x.prompts || []).length > 0], notes: ["With agent's notes", (x) => !!x.notes],
  noproject: ["No project", (x) => x.ok && !projectOf(inboxValue(x, "project"))], broken: ["Can't be read", (x) => !x.ok] };
function renderInbox() {
  if (inbox.rev !== REV) loadInbox();
  const list = inbox.list;
  const ctl = list ? cardControls("inbox", INBOX_SORTS, INBOX_FILTERS, list, (x) => [x.title, x.name, x.script, x.by, x.notes, ...(x.prompts || []).map((p) => typeof p === "string" ? p : [p.visual, p.narration, p.on_screen_text].join(" "))].join(" ")) : null;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><div class="row" style="gap:6px"><h2>📥 AI Scripts</h2>${help("AI agents (Claude Code and others) write video scripts here. Open one, change what you like, pick a project, then make it a video. Nothing is created until you press a Create button. Files live in user-data/work/agent-scripts/.")}</div>
        <span class="row" style="gap:8px"><span class="muted">${list ? `${list.length} to review` : "Loading…"}</span>
          <button type="button" class="icon-only" id="ib-ask" data-tip="Ask an AI agent for scripts" aria-label="Ask an AI agent for scripts">＋</button></span></div>
    </div>
    ${list === null ? `<div class="empty">Loading…</div>` : list.length ? ctl.html + (ctl.list.length ? inboxGroups(ctl.list, ctl.searching) : `<div class="empty">Nothing matches.</div>`)
      : `<div class="empty">No AI scripts waiting. Press <b>＋</b> to ask an agent for some.</div>`}`;
  pageTabs();
  ctl?.wire(renderInbox);
  $("#ib-ask").onclick = askAgentDialog;
  $$("[data-script-card]").forEach((card) => card.onclick = () => openInboxScript(card.dataset.scriptCard));
  foldCards();
  lazyMedia();
}
// ＋ (Script inbox): the message to hand an AI agent, for the project and number you pick.
function askAgentDialog() {
  modal(`<h2>Ask an AI agent for scripts</h2>
    <div class="row" style="margin-top:6px">
      <label style="margin:0">Project</label>${projectSelect("ib-project", prefs.inboxProject || S.projects[0]?.id, "Choose a project…")}
      <label style="margin:0 0 0 12px">How many</label><input id="ib-count" type="number" min="1" max="20" value="${esc(prefs.inboxCount || 5)}" style="width:70px">
    </div>
    <textarea id="ib-handoff" rows="6" readonly style="margin-top:8px">${esc(handoffText())}</textarea>
    <div class="muted" style="font-size:12px;margin-top:6px">Paste it to your agent. Its scripts show up in AI Scripts by themselves.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Copy message</button></div>`,
  () => navigator.clipboard.writeText(handoffText()).then(() => toast("Copied: paste it to your agent"), () => { toast("Couldn't copy"); return false; }));
  $("#modal-body").dataset.nodirty = "";
  $("#ib-project").onchange = (e) => { prefs.inboxProject = e.target.value; savePrefs(); $("#ib-handoff").value = handoffText(); };
  $("#ib-count").onchange = (e) => { prefs.inboxCount = Math.max(1, Math.min(20, Number(e.target.value) || 5)); savePrefs(); $("#ib-handoff").value = handoffText(); };
}
// What a scene in AI Scripts still lacks for its template (counted from the names it gives).
function inboxNeeds(sc, x) {
  const tid = sc.template || inboxValue(x, "template") || projectOf(inboxValue(x, "project"))?.template || "";
  const t = tplOf(tid);
  if (!t) return "";
  const l = blockOf({ ...t.slots, ...(sc.overrides || {}) }.layout), n = l?.needs?.characters ?? t.needs.characters;
  const chars = (sc.characters || []).length, places = (sc.places || []).length, out = [];
  if (chars < n) out.push(`needs ${n} character${n === 1 ? "" : "s"}, names ${chars}`);
  else if (chars > n) out.push(n ? `shows only ${n} character${n === 1 ? "" : "s"}` : "shows no characters");
  if (t.needs.place === "required" && !places) out.push("needs a place");
  if (t.needs.text === "required" && !(sc.on_screen_text || "").trim()) out.push("needs on-screen text");
  return out.length ? `<div class="tp-check">⚠ ${esc(t.name)}: ${out.map(esc).join("; ")}</div>` : `<div class="tp-ok">✓ Has what “${esc(t.name)}” needs.</div>`;
}
// One script, opened from its card as a pop-up: read and change it, then make it a video or set it aside.
function openInboxScript(name) {
  const x = (inbox.list || []).find((y) => y.name === name);
  if (!x) return;
  const m = $("#modal");
  modal(`${inboxCard(x)}<div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  m.classList.add("wide");
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const card = $("#modal-body [data-script]");
  const again = () => { const top = $("#modal-body").scrollTop; openInboxScript(name); $("#modal-body").scrollTop = top; };
  $$("[data-f]", card).forEach((f) => f.oninput = f.onchange = () => { (inboxDraft[x.name] ||= {})[f.dataset.f] = f.value; });
  const body = () => {
    const b = {};
    INBOX_FIELDS.forEach((k) => { b[k] = inboxValue(x, k); });
    b.prompts = b.prompts.map((sc) => ({ ...sc, visual: (sc.visual || "").trim() })).filter((sc) => sc.visual || (sc.narration || "").trim());
    SS_KEYS.forEach((k) => { b[k] = inboxValue(x, k); });
    b.images = inboxValue(x, "images").filter((it) => (it.name || "").trim());
    return b;
  };
  const ideas = () => ((inboxDraft[x.name] ||= {}).prompts ||= inboxValue(x, "prompts"));
  const items = () => ((inboxDraft[x.name] ||= {}).images ||= inboxValue(x, "images"));
  $$("[data-pi]", card).forEach((f) => f.addEventListener("input", () => {
    const sc = ideas()[Number(f.dataset.pi)], k = f.dataset.pk;
    sc[k] = ["characters", "places", "things"].includes(k) ? f.value.split(",").map((v) => v.trim()).filter(Boolean) : k === "length" ? (f.value === "" ? null : Number(f.value)) : f.value;
    if (k === "visual" || k === "narration") {
      const sum = f.closest("details").querySelector(".clip-sum"), t = sc.visual || sc.narration || "";
      if (sum) sum.textContent = " · " + t.slice(0, 60) + (t.length > 60 ? "…" : "");
    }
  }));
  $$("[data-pi][data-pk=maker], [data-pi][data-pk=template]", card).forEach((f) => f.addEventListener("change", () => { ideas()[Number(f.dataset.pi)][f.dataset.pk] = f.value || null; if (f.dataset.pk === "template") again(); }));
  ideas().forEach((sc, n) => $$(`[data-pov-${n}]`, card).forEach((f) => f.addEventListener("change", () => {
    sc.overrides = Object.fromEntries($$(`[data-pov-${n}]`, card).filter((x) => x.value).map((x) => [x.getAttribute(`data-pov-${n}`), x.value]));
  })));
  $$(".ib-rmclip", card).forEach((b) => b.onclick = () => { ideas().splice(Number(b.dataset.rm), 1); again(); });
  $(".ib-addclip", card)?.addEventListener("click", () => {
    ideas().push({ visual: "" });
    inboxOpenIdea = x.name + "#" + (ideas().length - 1);
    again();
    $(`#modal-body textarea[data-pi="${ideas().length - 1}"]`)?.focus();
  });
  $$("[data-si]", card).forEach((f) => f.addEventListener(f.tagName === "SELECT" ? "change" : "input", () => { items()[Number(f.dataset.si)][f.dataset.sk] = f.value; }));
  $$(".ib-rmitem", card).forEach((b) => b.onclick = () => { items().splice(Number(b.dataset.rm), 1); again(); });
  $(".ib-additem", card)?.addEventListener("click", () => { items().push({ kind: "character", name: "", notes: "" }); again(); });
  const st = $(".ib-style", card);
  ["input", "change"].forEach((ev) => st?.addEventListener(ev, () => Object.assign((inboxDraft[x.name] ||= {}), readStyle(st))));
  $(".ib-save", card)?.addEventListener("click", async () => {
    const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}`, body()).catch(() => null);
    if (r) { delete inboxDraft[x.name]; toast("Changes kept in the script file"); m.close(); loadInbox(); }
  });
  $$(".ib-create", card).forEach((btn) => btn.addEventListener("click", async () => {
    const b = body();
    if (!b.project) return toast("Pick a project first.");
    btn.disabled = true;
    const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}/create`, { ...b, project_id: b.project, stage: btn.dataset.stage }).catch(() => null);
    btn.disabled = false;
    if (!r) return;
    delete inboxDraft[x.name];
    m.close();
    toast(btn.dataset.stage === "making" ? "Video created: start making its clips" : "Saved as a script-only video");
    go(r.project_id, r.id);
  }));
  $(".ib-discard", card).onclick = async () => {
    if (!confirm(`Set "${x.title || x.name}" aside? It moves to agent-scripts/discarded/ (not deleted).`)) return;
    await call("DELETE", `agent-scripts/${encodeURIComponent(x.name)}`).catch(() => null);
    delete inboxDraft[x.name];
    m.close();
    loadInbox();
  };
}

// The scripts grouped by the project they're for (in the left menu's order), each group a dropdown; scripts without a
// project (or naming one that isn't here) come last.
function inboxGroups(list, open = false) {
  const pidOf = (x) => { const v = x.ok ? inboxValue(x, "project") : ""; return projectOf(v) ? v : ""; };
  const groups = [...S.projects.map((p) => [p, list.filter((x) => pidOf(x) === p.id)]), [null, list.filter((x) => !pidOf(x))]].filter(([, xs]) => xs.length);
  return groups.map(([p, xs]) => `<details class="ib-group" id="ibg-${esc(p ? p.id : "none")}" ${open ? "open" : ""}><summary>${p ? avatar(p, 20) : "📄"} ${esc(p ? p.name : "No project chosen")}<span class="ep-hint">${xs.length} script${xs.length === 1 ? "" : "s"}</span></summary>
    <div class="card-grid script-grid">${xs.map(scriptCard).join("")}</div></details>`).join("");
}
// A script in the inbox as a small card; click it to open it.
function scriptCard(x) {
  const n = x.ok ? inboxValue(x, "prompts").length : 0, edited = !!inboxDraft[x.name];
  return `<button type="button" class="scard ${x.ok ? "" : "bad"}" data-script-card="${esc(x.name)}">
    <span class="scard-title">${esc(x.ok ? inboxValue(x, "title") || "Untitled script" : x.name)}</span>
    <span class="scard-text">${esc(x.ok ? short(inboxValue(x, "script"), 150) : x.error)}</span>
    <span class="scard-sub">${x.ok ? `${n} scene${n === 1 ? "" : "s"}${inboxValue(x, "prompts").some((sc) => sc.narration) ? " · 🎙 narration" : ""}` : "can't be read"}${x.notes ? " · 🗒 notes" : ""}${edited ? " · ✎ changed" : ""}</span>
    <span class="scard-sub muted">${x.by ? `by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.modified))}</span></button>`;
}
function inboxCard(x) {
  const head = `<div class="row between"><h3>${esc(x.title || (x.ok ? "Untitled script" : x.name))}</h3>
    <span class="muted" style="font-size:12px">${x.by ? `by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.modified))}</span></div>`;
  if (!x.ok) return `<div class="card" data-script="${esc(x.name)}">${head}
    <div class="err">${esc(x.error)}</div><div class="muted" style="font-size:12px;margin-top:4px">File: <code>${esc(x.name)}</code>. Ask the agent to fix it, or set it aside.</div>
    <div class="row" style="margin-top:8px"><span class="grow"></span><button class="danger small ib-discard">Set aside</button></div></div>`;
  const v = (k) => esc(inboxValue(x, k));
  const pid = inboxValue(x, "project");
  return `<div class="card" data-script="${esc(x.name)}">${head}
    ${x.notes ? `<div class="agent-notes"><b>Agent's notes:</b> ${linkify(x.notes)}</div>` : ""}
    ${x.project_unknown ? `<div class="err">The agent named a project that isn't here (“${esc(x.project_unknown)}”). Pick one below.</div>` : ""}
    <div class="row" style="margin-top:6px"><label style="margin:0">Project</label>
      ${projectSelect("", pid, "Choose a project…", 'data-f="project"')}</div>
    <label>Title</label><input data-f="title" value="${v("title")}">
    <label>Script: voiceover, on-screen text, notes</label><textarea data-f="script" rows="6">${v("script")}</textarea>
    <label>Scenes <span class="muted" style="font-weight:400">(each becomes one clip)</span></label>
    <div class="clip-ideas">${inboxValue(x, "prompts").map((sc, n) => `<details class="clip-idea" ${inboxOpenIdea === x.name + "#" + n ? "open" : ""}>
        <summary>Scene ${n + 1}<span class="muted clip-sum"> · ${esc((sc.visual || sc.narration || "").slice(0, 60))}${(sc.visual || sc.narration || "").length > 60 ? "…" : ""}</span></summary>
        <label>What's shown</label><textarea data-pi="${n}" data-pk="visual" rows="2" placeholder="One visible action: subject + action + setting">${esc(sc.visual || "")}</textarea>
        <div class="ss-grid">
          <label>Narration</label><textarea data-pi="${n}" data-pk="narration" rows="2" placeholder="The words spoken in this scene">${esc(sc.narration || "")}</textarea>
          <label>Characters</label><input data-pi="${n}" data-pk="characters" value="${esc((sc.characters || []).join(", "))}" placeholder="names, comma-separated">
          <label>Places</label><input data-pi="${n}" data-pk="places" value="${esc((sc.places || []).join(", "))}" placeholder="names, comma-separated">
          <label>Things</label><input data-pi="${n}" data-pk="things" value="${esc((sc.things || []).join(", "))}" placeholder="names, comma-separated">
          <label>On-screen text</label><input data-pi="${n}" data-pk="on_screen_text" maxlength="300" value="${esc(sc.on_screen_text || "")}">
          <label>Camera</label><input data-pi="${n}" data-pk="camera" maxlength="80" value="${esc(sc.camera || "")}" placeholder="e.g. slow push-in">
          <label>Length</label><input data-pi="${n}" data-pk="length" type="number" min="0.5" max="600" step="0.5" value="${sc.length ?? ""}" placeholder="auto" style="width:90px">
          <label>Made</label>${makerPick(`data-pi="${n}" data-pk="maker"`, sc.maker, "Same as the video")}
          <label>Template</label>${tplSelect(`data-pi="${n}" data-pk="template"`, sc.template, "Same as the video", projectOf(pid)?.templates || [])}
        </div>
        ${inboxNeeds(sc, x)}
        <details class="clip-prompt"><summary>Change a part of the template for this scene${Object.keys(sc.overrides || {}).length ? ` (${Object.keys(sc.overrides).map(kindName).join(", ")})` : ""}</summary>
          ${overrideFields(`data-pov-${n}`, sc.overrides || {}, sc.template || inboxValue(x, "template") || projectOf(pid)?.template || "")}</details>
        <button type="button" class="ghost small ib-rmclip" data-rm="${n}" style="margin-top:6px">Remove this scene</button></details>`).join("")
      || `<div class="muted" style="font-size:12px">No scenes yet.</div>`}</div>
    <button type="button" class="ghost small ib-addclip" style="margin-top:6px">＋ Add scene</button>
    <details class="d-box"><summary style="cursor:pointer;font-size:12px;margin-top:8px">Characters, places &amp; things (${inboxValue(x, "images").length})</summary>
      <div class="muted" style="font-size:12px;margin:4px 0">They become the video's images (characters, places and things), with these descriptions; scenes name them. Names the project already has are used from there.</div>
      ${inboxValue(x, "images").map((it, n) => `<div class="row ib-item" style="gap:6px;margin-top:4px"><select data-si="${n}" data-sk="kind" style="width:auto">${["character", "place", "thing"].map((k) => `<option ${k === it.kind ? "selected" : ""}>${k}</option>`).join("")}</select>
        <input data-si="${n}" data-sk="name" maxlength="60" value="${esc(it.name || "")}" placeholder="Name" style="width:160px"><input data-si="${n}" data-sk="notes" maxlength="1000" value="${esc(it.notes || "")}" placeholder="What it looks like" style="flex:1">
        <button type="button" class="mini-btn ib-rmitem" data-rm="${n}" aria-label="Remove">${ICON.cross}</button></div>`).join("")}
      <button type="button" class="ghost small ib-additem" style="margin-top:6px">＋ Add one</button></details>
    <details class="d-box"><summary style="cursor:pointer;font-size:12px;margin-top:8px">Voice &amp; style${SS_KEYS.some((k) => inboxValue(x, k) != null) ? " (set by the script)" : ""}</summary>
      <div class="ib-style">${styleFields(Object.fromEntries(SS_KEYS.map((k) => [k, inboxValue(x, k)])), projectSS(projectOf(pid)), pid ? "the project" : "the project you pick")}</div></details>
    <details class="d-box"><summary style="cursor:pointer;font-size:12px;margin-top:8px">Instagram and YouTube text</summary>
      <label>Instagram caption</label><textarea data-f="caption" rows="3">${v("caption")}</textarea>
      <label>YouTube title (max 100 characters)</label><input data-f="youtube_title" maxlength="100" value="${v("youtube_title")}">
      <label>YouTube description</label><textarea data-f="youtube_description" rows="3">${v("youtube_description")}</textarea>
      <label>YouTube tags, comma-separated</label><input data-f="youtube_tags" value="${v("youtube_tags")}">
      <div class="muted" style="font-size:12px;margin-top:4px">Used for every account the project posts to. Empty fields use the project's templates.</div>
    </details>
    <div class="row" style="margin-top:10px">
      <button class="ib-create" data-stage="making">Create &amp; start making clips</button>
      <button class="ghost ib-create" data-stage="script">Save as script for later</button>
      <button type="button" class="ghost ib-save" data-save>Save changes</button>
      <span class="grow"></span>
      <button class="danger small ib-discard">Set aside</button>
    </div>
    <div class="muted" style="font-size:11px;margin-top:6px">File: <code>${esc(x.name)}</code></div>
  </div>`;
}

function navItem(id, label, meta, active, logo) {
  if (!logo) console.error(`Left menu entry "${label}" has no logo. Every entry needs one (see navItem).`);
  return `<div class="style-item ${active ? "active" : ""}" data-nav="${esc(id)}">
    ${logo || avatar(null)}<div><div>${esc(label)}</div></div></div>`;   // the name only: no counts in the left menu
}
// One of the app's built-in pictures, from static/icons/ (or the app logo).
const appIcon = (name, size = 26) =>
  `<img class="avatar" src="${name === "logo" ? "/logo.svg" : `/icons/${esc(name)}.svg`}" alt="" style="width:${size}px;height:${size}px">`;

// A project's picture, or a coloured circle with its first letter when it has none.
function avatar(p, size = 26) {
  if (!p) return `<span class="avatar letter" style="width:${size}px;height:${size}px;background:#888;font-size:${Math.round(size * 0.48)}px">?</span>`;
  if (p.picture) return `<img class="avatar" src="/user-data/${esc(p.picture)}" alt="" style="width:${size}px;height:${size}px">`;
  const letter = ([...(p.name || "?").trim()][0] || "?").toUpperCase();
  return `<span class="avatar letter" style="width:${size}px;height:${size}px;background:${esc(p.color || "#888")};font-size:${Math.round(size * 0.48)}px">${esc(letter)}</span>`;
}

function dashMeta(p) {
  const accs = accountsOf(p);
  const ready = S.reels.reduce((n, r) => n + recsOf(r, p).filter(([, x]) => ["ready", "failed"].includes(x.state)).length, 0);
  const posted = S.reels.reduce((n, r) => n + recsOf(r, p).filter(([, x]) => x.state === "posted").length, 0);
  const word = p === "instagram" ? "account" : "channel";
  if (!accs.length) return `no ${word}s yet`;
  const count = `${accs.length} ${word}${accs.length === 1 ? "" : "s"}`;
  if (accs.some((a) => a.problem)) return `⚠ reconnect needed · ${count} · ${ready} to post`;
  if (accs.some((a) => a.expires_soon)) return `⚠ token expires soon · ${count}`;
  return `${count} · ${ready} to post · ${posted} posted`;
}

// A collapsible group in the left column. It starts closed; what you open stays open while you move between pages
// (so the menu doesn't fold away under your click), and a reload closes it again (SIDE_OPEN is never saved).
function sideGroup(id, title, count, inner, holdsActive) {
  const closed = !SIDE_OPEN[id];
  return `<details class="side-group" data-group="${id}" ${closed ? "" : "open"}>
    <summary class="side-title"><span class="chev">▸</span>${esc(title)}
      ${closed && holdsActive ? `<span class="side-here" title="The page you're on is in here"></span>` : ""}</summary>
    <div class="side-body">${inner}</div></details>`;
}

// Projects without a folder stay at the top; the rest sit in folders, which open and close like the other groups
// (closed at first; SIDE_OPEN["folder:<name>"] while the page isn't reloaded). Drag projects to reorder them or move them in and
// out of folders, and drag folders to reorder them; the order is saved in user-data/settings/project-layout.json.
const folderOf = (p) => (p.folder || "").trim();
const projectItem = (p, pg) => navItem(p.id, p.name, `${siteName(p)} · ${reelsOf(p.id).length} videos`, p.id === pg, avatar(p))
  .replace('<div class="style-item', `<div draggable="true" data-pid="${esc(p.id)}" ${p.name.length > 22 ? `data-tip="${esc(p.name)}"` : ""} class="style-item`);
const projectFolders = () => {
  const out = [];
  const add = (f) => { const bits = f.split("/"); bits.forEach((_, i) => { const path = bits.slice(0, i + 1).join("/"); if (!out.includes(path)) out.push(path); }); };
  (S.folders || []).filter(Boolean).forEach(add);
  for (const p of S.projects) if (folderOf(p)) add(folderOf(p));
  return out;
};
const folderName = (f) => f.split("/").at(-1);
const folderParent = (f) => f.includes("/") ? f.slice(0, f.lastIndexOf("/")) : "";
const folderLabel = (f) => f.split("/").join(" / ");
const inFolderTree = (p, f) => folderOf(p) === f || folderOf(p).startsWith(f + "/");   // in it or in one of its sub-folders
const ICON = {
  plus: `<svg viewBox="0 0 24 24" width="17" height="17" aria-hidden="true"><path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" fill="none"/></svg>`,
  folderPlus: `<svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true"><path d="M3 7.5A1.5 1.5 0 0 1 4.5 6h4.2l2 2h8.8A1.5 1.5 0 0 1 21 9.5v8a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5z" stroke="currentColor" stroke-width="1.8" fill="none" stroke-linejoin="round"/><path d="M12 11v5M9.5 13.5h5" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>`,
  pen: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16z" stroke="currentColor" stroke-width="2" fill="none" stroke-linejoin="round"/></svg>`,
  cross: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>`,
};
function projectTree(pg) {
  const all = projectFolders(), top = S.projects.filter((p) => !folderOf(p)).map((p) => projectItem(p, pg)).join("");
  const folder = (f, depth) => {   // a folder: its sub-folders first, then its projects
    const subs = all.filter((x) => folderParent(x) === f), inside = S.projects.filter((p) => folderOf(p) === f);
    const count = S.projects.filter((p) => inFolderTree(p, f)).length, here = S.projects.some((p) => p.id === pg && inFolderTree(p, f));
    const open = !!SIDE_OPEN["folder:" + f];
    return `<details class="side-folder ${depth ? "sub" : ""}" data-folder="${esc(f)}" ${open ? "open" : ""}>
      <summary draggable="true"><span class="chev" aria-hidden="true">▸</span><span class="folder-icon">📁</span><span class="folder-name">${esc(folderName(f))}</span>
        ${!open && here ? `<span class="side-here" title="The page you're on is in here"></span>` : ""}
        <span class="folder-acts"><button type="button" class="mini-btn" data-folder-sub data-tip="New folder inside this one" aria-label="New sub-folder">${ICON.folderPlus.replace('width="18" height="18"', 'width="13" height="13"')}</button><button type="button" class="mini-btn" data-folder-rename data-tip="Rename folder" aria-label="Rename folder">${ICON.pen}</button><button type="button" class="mini-btn" data-folder-remove data-tip="Remove folder (what's in it moves up a level)" aria-label="Remove folder">${ICON.cross}</button></span></summary>
      <div class="side-folder-body">${subs.map((x) => folder(x, depth + 1)).join("")}${inside.map((p) => projectItem(p, pg)).join("") || (subs.length ? "" : `<div class="folder-empty">Empty: drag projects here</div>`)}</div></details>`;
  };
  return top + all.filter((f) => !folderParent(f)).map((f) => folder(f, 0)).join("") + `<div class="drop-top">Drop here to take it out of its folder</div>`;   // at the bottom, so showing it moves nothing
}

// ---- the left menu's layout: what's where, in order, as the server keeps it
const layoutNow = () => ({ folders: projectFolders(), items: S.projects.map((p) => ({ id: p.id, folder: folderOf(p) })) });
async function applyLayout(lay) {
  const byId = new Map(S.projects.map((p) => [p.id, p]));
  S.projects = lay.items.filter((it) => byId.has(it.id)).map((it) => { const p = byId.get(it.id); p.folder = it.folder; return p; });   // show it at once
  S.folders = lay.folders;
  renderSidebar();
  await edit("projects/layout", { ...lay, items: lay.items.filter((it) => byId.has(it.id)) });
}
async function saveLayout(lay, label = "Changed the order in the left menu") {
  const before = layoutNow();
  await act(label, () => applyLayout(lay), () => applyLayout(before), "").catch(() => {});
}
function moveProject(pid, folder, beforeId) {   // beforeId: put it before that project; null: at the end of the folder
  const lay = layoutNow();
  const at = lay.items.findIndex((i) => i.id === pid);
  if (at < 0) return;
  const [it] = lay.items.splice(at, 1);
  it.folder = folder;
  let idx = beforeId ? lay.items.findIndex((i) => i.id === beforeId) : -1;
  if (idx < 0) { idx = lay.items.length; lay.items.forEach((i, n) => { if (i.folder === folder) idx = n + 1; }); }
  lay.items.splice(idx, 0, it);
  if (folder && !lay.folders.includes(folder)) lay.folders.push(folder);
  if (folder) SIDE_OPEN["folder:" + folder] = true;   // show where it went
  savePrefs();
  const name = projectOf(pid)?.name, was = folderOf(projectOf(pid) || {});
  saveLayout(lay, was === folder ? `Moved “${name}” in the left menu` : folder ? `Moved “${name}” into the folder “${folder}”` : `Took “${name}” out of the folder “${was}”`);
}
function renamePath(lay, from, to) {   // a folder and everything inside it get the new path
  const swap = (f) => f === from ? to : f.startsWith(from + "/") ? to + f.slice(from.length) : f;
  lay.folders = lay.folders.map(swap).filter((f, n, a) => a.indexOf(f) === n);
  lay.items.forEach((i) => { i.folder = swap(i.folder || ""); });
}
function moveFolder(name, target, where) {   // where: "before" | "after" | "into"
  if (target === name || target.startsWith(name + "/")) return;   // never into itself
  const lay = layoutNow();
  const to = (where === "into" ? target : folderParent(target)) ? `${where === "into" ? target : folderParent(target)}/${folderName(name)}` : folderName(name);
  if (to !== name && lay.folders.includes(to)) return toast(`There's already a folder “${folderLabel(to)}”.`);
  renamePath(lay, name, to);
  if (where !== "into") {   // its place among the folders
    lay.folders = lay.folders.filter((f) => f !== to);
    const idx = lay.folders.indexOf(target);
    lay.folders.splice(idx < 0 ? lay.folders.length : idx + (where === "after" ? 1 : 0), 0, to);
  } else SIDE_OPEN["folder:" + target] = true;
  savePrefs();
  saveLayout(lay, where === "into" ? `Moved the folder “${folderName(name)}” into “${folderLabel(target)}”` : `Moved the folder “${folderLabel(name)}”`);
}
function folderDialog(old = "", parent = "") {   // old: rename that folder; parent: a new folder inside that one
  const inside = old ? folderParent(old) : parent;
  modal(`<h2>${old ? "Rename folder" : inside ? `New folder in “${esc(folderLabel(inside))}”` : "New folder"}</h2>
    <div class="muted">Folders group projects in the left menu, and can hold folders of their own. Drag projects into it, or pick it in <b>Edit project → Folder</b>.</div>
    <label>Name</label><input name="name" required maxlength="60" value="${esc(old ? folderName(old) : "")}" autofocus>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${old ? "Rename" : "Create folder"}</button></div>`,
  async (fd) => {
    const nm = String(fd.get("name") || "").trim();
    if (nm.includes("/")) { toast("A folder's name can't have a / in it."); return false; }
    const name = inside ? `${inside}/${nm}` : nm;
    if (!nm || name === old) return;
    const lay = layoutNow();
    if (lay.folders.includes(name)) { toast(`There's already a folder “${folderLabel(name)}”.`); return false; }
    if (old) renamePath(lay, old, name);
    else lay.folders.push(name);
    Object.assign(SIDE_OPEN, { projects: true, ["folder:" + name]: true, ...(inside ? { ["folder:" + inside]: true } : {}) });
    savePrefs();
    await saveLayout(lay, old ? `Renamed the folder “${folderLabel(old)}” to “${nm}”` : `Made the folder “${folderLabel(name)}”`);
  });
}
async function removeFolder(name) {   // what's in it (projects and folders) moves up one level; nothing is deleted
  const n = S.projects.filter((p) => inFolderTree(p, name)).length, up = folderParent(name);
  if (n && !confirm(`Remove the folder "${folderLabel(name)}"? What's in it (${n} project${n === 1 ? "" : "s"}) moves ${up ? `into “${folderLabel(up)}”` : "to the top of the menu"}; nothing is deleted.`)) return;
  const lay = layoutNow();
  const lift = (f) => f === name ? up : f.startsWith(name + "/") ? (up ? up + "/" : "") + f.slice(name.length + 1) : f;
  lay.items.forEach((i) => { i.folder = lift(i.folder || ""); });
  lay.folders = lay.folders.filter((f) => f !== name).map(lift).filter((f, k, a) => f && a.indexOf(f) === k);
  await saveLayout(lay, `Removed the folder “${folderLabel(name)}”`);
}

// ---- drag and drop in the left menu
let DRAG = null;   // {type: "project" | "folder", id}
function dropTarget(e) {
  if (!DRAG) return null;
  const half = (el) => e.clientY > el.getBoundingClientRect().top + el.getBoundingClientRect().height / 2;
  if (DRAG.type === "folder") {
    const sum = e.target.closest(".side-folder > summary");
    const name = sum?.parentElement.dataset.folder;
    if (!sum || name === DRAG.id) return null;
    if (name.startsWith(DRAG.id + "/")) return null;   // never into its own sub-folder
    const r = sum.getBoundingClientRect(), y = (e.clientY - r.top) / r.height, where = y < 0.3 ? "before" : y > 0.7 ? "after" : "into";
    return { el: sum, cls: where === "into" ? "drop-into" : where === "after" ? "drop-after" : "drop-before", apply: () => moveFolder(DRAG.id, name, where) };
  }
  const item = e.target.closest("[data-pid]");
  if (item) {
    if (item.dataset.pid === DRAG.id) return null;
    const p = projectOf(item.dataset.pid), after = half(item);
    const list = S.projects.filter((x) => folderOf(x) === folderOf(p) && x.id !== DRAG.id);
    const next = after ? list[list.findIndex((x) => x.id === p.id) + 1] : p;
    return { el: item, cls: after ? "drop-after" : "drop-before", apply: () => moveProject(DRAG.id, folderOf(p), next ? next.id : null) };
  }
  const sum = e.target.closest(".side-folder > summary, .folder-empty");
  if (sum) {
    const name = sum.closest(".side-folder").dataset.folder;
    return { el: sum, cls: "drop-into", apply: () => moveProject(DRAG.id, name, null) };
  }
  const top = e.target.closest(".drop-top");
  if (top) return { el: top, cls: "drop-into", apply: () => moveProject(DRAG.id, "", null) };
  return null;
}
const clearDropMarks = () => $$("#sidebar .drop-before, #sidebar .drop-after, #sidebar .drop-into").forEach((x) => x.classList.remove("drop-before", "drop-after", "drop-into"));
{
  const side = $("#sidebar");
  side.addEventListener("dragstart", (e) => {
    const item = e.target.closest?.("[data-pid]"), sum = e.target.closest?.(".side-folder > summary");
    if (item) DRAG = { type: "project", id: item.dataset.pid };
    else if (sum) DRAG = { type: "folder", id: sum.parentElement.dataset.folder };
    else return;
    e.dataTransfer.effectAllowed = "move";
    e.dataTransfer.setData("text/plain", DRAG.id);
    hideTip();
    requestAnimationFrame(() => { side.classList.add("dragging", "dragging-" + DRAG?.type); (item || sum)?.classList.add("drag-src"); });
  });
  side.addEventListener("dragover", (e) => {
    const t = dropTarget(e);
    clearDropMarks();
    if (!t) return;
    e.preventDefault();
    e.dataTransfer.dropEffect = "move";
    t.el.classList.add(t.cls);
  });
  side.addEventListener("drop", (e) => {
    const t = dropTarget(e);
    if (!t) return;
    e.preventDefault();
    t.apply();
  });
  side.addEventListener("dragend", () => {
    DRAG = null;
    side.classList.remove("dragging", "dragging-project", "dragging-folder");
    clearDropMarks();
    if (renderSidebar.pending) { renderSidebar.pending = false; renderSidebar(); }
    else $$("#sidebar .drag-src").forEach((x) => x.classList.remove("drag-src"));
  });
}

// ---- hover labels: anything with data-tip shows it in a small label after a moment (icon-only buttons, long names)
const TIP = document.createElement("div");
TIP.id = "tip"; TIP.setAttribute("role", "tooltip");
document.body.append(TIP);
let tipFor = null;
function hideTip() { clearTimeout(TIP.t); TIP.classList.remove("show"); tipFor = null; }
document.addEventListener("mouseover", (e) => {
  const el = e.target.closest?.("[data-tip]");
  if (el === tipFor) return;
  hideTip();
  if (!el || DRAG) return;
  tipFor = el;
  TIP.t = setTimeout(() => {
    if (!el.isConnected) return;
    TIP.textContent = el.dataset.tip;
    onTop(TIP);   // over an open pop-up too
    TIP.classList.add("show");
    const b = el.getBoundingClientRect(), w = TIP.offsetWidth, h = TIP.offsetHeight;
    const below = b.bottom + 8 + h < innerHeight;
    TIP.style.left = Math.max(6, Math.min(innerWidth - w - 6, b.left + b.width / 2 - w / 2)) + "px";
    TIP.style.top = (below ? b.bottom + 8 : b.top - h - 8) + "px";
  }, 280);
});
document.addEventListener("mouseout", (e) => { if (tipFor && !tipFor.contains(e.relatedTarget)) hideTip(); });
document.addEventListener("pointerdown", hideTip, true);
addEventListener("scroll", hideTip, true);

// Pages that share one entry in the left menu, with a menu along the top to switch between them.
const CATALOG_TABS = Object.entries(CONN_PAGE).map(([pg, x]) => [pg, `${x.groupLabel}: ${x.label}`, x.icon, () => connSites(pg).length]);
// The sites of a Connections page: its kind, and for scorers and removers its medium (local models count as sites).
const connSites = (pg) => { const c = CONN_PAGE[pg]; return c ? sitesOfKind(c.kind).filter((x) => !c.medium || siteMedia(x).includes(c.medium)) : []; };
// The Connections page a site (or a local model's role) is shown on.
function connPageOf(x) {
  const k = siteKind(x), m = ["scoring", "background-removal"].includes(k) ? siteMedia(x)[0] : "";
  return Object.keys(CONN_PAGE).find((pg) => CONN_PAGE[pg].kind === k && CONN_PAGE[pg].medium === m) || "sites";
}
const BRANDING_TABS = [["hashtags", "Hashtags", "hashtags", () => (S.library || []).filter((x) => x.kind === "hashtags").length], ["captions", "Captions", "caption-library", () => (S.library || []).filter((x) => x.kind === "caption").length],
  ["watermarks", "Watermarks", "watermarks", () => marksList().length]];
const CONCEPT_TABS = [["inbox", "AI Scripts", "script-inbox", () => (inbox.list || []).length || S.config?.agent_scripts || 0], ["ideas", "Idea Board", "idea-board", () => (S.ideas || []).length],
  ["instructions", "User's instructions", "user-instructions", () => (S.instructions || []).filter((x) => x.enabled && !x.project).length]];
// The menu at the top of a Connections or Concepts page (put first in #main; the page remembers which one you were on).
function pageTabs() {
  const pg = view.page === "library" ? "hashtags" : view.page;
  const set = CATALOG_TABS.some(([k]) => k === view.page) ? ["catalog", "Connections", CATALOG_TABS] : CONCEPT_TABS.some(([k]) => k === view.page) ? ["concept", "Concepts", CONCEPT_TABS]
    : BRANDING_TABS.some(([k]) => k === pg) && !view.reelId ? ["branding", "Branding", BRANDING_TABS] : null;
  if (!set || $("#main > .page-tabs")) return;
  const [key, title, tabs] = set;
  prefs[key + "Page"] = pg; savePrefs();
  if (key === "catalog") {   // Connections: the three groups, then the sections of this one as sub-tabs
    const c = CONN_PAGE[pg], group = CONN_GROUPS.find(([g]) => g === c.group);
    const groupN = (subs) => subs.reduce((n, [p]) => n + connSites(p).length, 0);
    $("#main").insertAdjacentHTML("afterbegin", `<nav class="page-tabs" aria-label="Connections"><span class="pt-title">${appIcon("catalog", 22)} Connections</span>
      ${CONN_GROUPS.map(([g, gl, gic, subs]) => { const first = subs.find(([p]) => p === prefs["conn_" + g]) || subs[0]; return `<a href="${addr(first[0])}" class="pt-tab ${g === c.group ? "on" : ""}" ${g === c.group ? 'aria-current="page"' : ""}>${appIcon(gic, 18)} ${esc(gl)} <span class="pt-n">${groupN(subs)}</span></a>`; }).join("")}</nav>
      <nav class="re-tabs sub-nav" aria-label="${esc(c.groupLabel)}">${group[3].map(([p, , l, , , ic]) => `<a href="${addr(p)}" class="re-tab ${p === pg ? "on" : ""}" ${p === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 14)} ${esc(l)} <span class="muted">${connSites(p).length}</span></a>`).join("")}</nav>`);
    prefs["conn_" + c.group] = pg; savePrefs();
    return;
  }
  $("#main").insertAdjacentHTML("afterbegin", `<nav class="page-tabs" aria-label="${esc(title)}"><span class="pt-title">${appIcon({ catalog: "catalog", concept: "concepts", branding: "branding" }[key], 22)} ${esc(title)}</span>
    ${tabs.map(([k, l, ic, n]) => `<a href="${addr(k)}" class="pt-tab ${k === pg ? "on" : ""}" ${k === pg ? 'aria-current="page"' : ""}>${appIcon(ic, 18)} ${esc(l)} <span class="pt-n">${n()}</span></a>`).join("")}</nav>`);
}
function renderSidebar() {
  if (DRAG) { renderSidebar.pending = true; return; }   // never redraw under a drag
  const posted = S.reels.filter(postedAnywhere).length;
  const toPost = PLATFORMS().reduce((n, p) => n + S.reels.reduce((m, r) => m + recsOf(r, p).filter(([, x]) => ["ready", "failed"].includes(x.state)).length, 0), 0);
  const pg = view.page;
  $("#sidebar").innerHTML = `
    ${navItem("home", "Home", "start here", pg === "home", appIcon("logo"))}
    ${navItem("all", "All generations", `${S.reels.length} videos · ${posted} posted`, pg === "all", appIcon("all-generations"))}
    ${navItem("compiling", "Compiling", "", pg === "compiling", appIcon("compiling"))}
    ${sideGroup("resources", "Resources", S.config?.agent_scripts ? `${S.config.agent_scripts} to review` : "",
      navItem(CONCEPT_TABS.some(([k]) => k === prefs.conceptPage) ? prefs.conceptPage : "inbox", "Concepts", `${S.config?.agent_scripts ? `${S.config.agent_scripts} AI scripts to review` : "AI scripts"} · ${(S.ideas || []).length} ideas`, CONCEPT_TABS.some(([k]) => k === pg), appIcon("concepts"))
        + navItem(CATALOG_TABS.some(([k]) => k === prefs.catalogPage) ? prefs.catalogPage : "sites", "Connections", `${S.sites.length} sites · ${(S.audio || []).length} sounds · ${(S.images || []).length} pictures`, CATALOG_TABS.some(([k]) => k === pg), appIcon("catalog"))
        + navItem(BRANDING_TABS.some(([k]) => k === prefs.brandingPage) ? prefs.brandingPage : "hashtags", "Branding", `${(S.library || []).filter((x) => x.kind === "hashtags").length} hashtag sets · ${(S.library || []).filter((x) => x.kind === "caption").length} captions · ${marksList().length} watermarks`, pg === "library" || BRANDING_TABS.some(([k]) => k === pg), appIcon("branding"))
        + navItem("templates", "Catalog", `${TPL().templates.length} templates · ${TPL().blocks.length} blocks`, pg === "templates" || pg === "template", appIcon("templates")),
      ["ideas", "library", "hashtags", "captions", "inbox", "watermarks", "templates", "template", ...CATALOG_TABS.map(([k]) => k)].includes(pg))}
    ${sideGroup("projects", "Projects", S.projects.length, projectTree(pg)
        + `<div class="side-actions"><button type="button" class="ghost icon-btn" id="new-project" data-tip="New project" aria-label="New project">${ICON.plus}</button>`
        + `<button type="button" class="ghost icon-btn" id="new-folder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button>`
        + `<span class="side-hint">drag to reorder</span></div>`,
      !!projectOf(pg))}
    ${sideGroup("dashboards", "Dashboards", toPost ? `${toPost} to post` : "",
      PLATFORMS().map((p) => navItem("dash-" + p, PLAT[p].name, dashMeta(p), pg === "dash-" + p, platformIcon(p, 26))).join(""), pg.startsWith("dash-"))}
`;
  $$("[data-nav]").forEach((el) => el.onclick = () => go(el.dataset.nav));
  $("#new-project").onclick = () => editProject(null);
  $("#new-folder").onclick = () => folderDialog();
  $$("[data-folder-rename], [data-folder-remove], [data-folder-sub]").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();   // don't open or close the folder
    const name = b.closest(".side-folder").dataset.folder;
    if (b.hasAttribute("data-folder-rename")) folderDialog(name); else if (b.hasAttribute("data-folder-sub")) folderDialog("", name); else removeFolder(name);
  });
  $$(".side-folder").forEach((d) => d.addEventListener("toggle", () => {
    const key = "folder:" + d.dataset.folder;
    if (!!SIDE_OPEN[key] === d.open) return;
    SIDE_OPEN[key] = d.open;
    renderSidebar();
  }));
  $$(".side-group").forEach((d) => d.addEventListener("toggle", () => {
    const open = d.open;
    if (!!SIDE_OPEN[d.dataset.group] === open) return;   // the initial render, not a click
    SIDE_OPEN[d.dataset.group] = open;
    renderSidebar();   // update the "you are here" dot
  }));
}
const PLATFORMS = () => Object.keys(PLAT);

// ------------------------------------------------------------ The picture behind a video that isn't loaded yet
// Six versions (style.css, data-art 0–5). Each video gets one from a hash of what it shows, so cards next to each other
// differ and a card keeps its look when the page is drawn again.
const ART_SEL = ".video-slot, .tp-pv, .vcard-pic, .rb-thumb, video[preload=none]";
function artFor(el) {
  const key = el.dataset.video || el.dataset.src || el.getAttribute("src") || el.querySelector("video")?.dataset.src
    || el.closest("[data-tpl], [data-id], [data-rid], [data-cid], .card, .tp-card, .vcard")?.textContent.slice(0, 60) || "";
  let h = 7;
  for (const ch of key) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  el.dataset.art = String(h % 6);
}
new MutationObserver((list) => {
  for (const m of list) for (const n of m.addedNodes) {
    if (n.nodeType !== 1) continue;
    if (n.matches(ART_SEL) && !n.dataset.art) artFor(n);
    n.querySelectorAll?.(ART_SEL).forEach((x) => { if (!x.dataset.art) artFor(x); });
  }
}).observe(document.documentElement, { childList: true, subtree: true });

// ------------------------------------------------------------ Videos load only when you ask
// Every video shows a "▶ Load" button first; nothing is downloaded until it's pressed (like pictures in Scriptorium).
// The last KEEP_VIDEOS you loaded stay loaded while you move around; older ones go back to the button.
const KEEP_VIDEOS = 6, LOADED_VIDEOS = [];
function videoBox(src, style, small = false) {
  if (LOADED_VIDEOS.includes(src)) return `<video src="${esc(src)}" controls playsinline preload="metadata" style="${style}"></video>`;
  return `<div class="video-slot ${small ? "small" : ""}" style="${style}" data-video="${esc(src)}" data-vstyle="${esc(style)}">
    <button type="button" class="ghost small" title="Load and show this video">▶ ${small ? "Load" : "Load video"}</button></div>`;
}
document.addEventListener("click", (e) => {
  const slot = e.target.closest("[data-video]");
  if (!slot) return;
  e.stopPropagation();
  const src = slot.dataset.video;
  const at = LOADED_VIDEOS.indexOf(src);
  if (at >= 0) LOADED_VIDEOS.splice(at, 1);
  LOADED_VIDEOS.push(src);
  if (LOADED_VIDEOS.length > KEEP_VIDEOS) LOADED_VIDEOS.shift();
  const v = document.createElement("video");
  Object.assign(v, { src, controls: true, playsInline: true, preload: "metadata" });
  v.setAttribute("style", slot.dataset.vstyle || "");
  v.className = slot.classList.contains("small") ? "small" : "";
  slot.replaceWith(v);
}, true);

function thumb(r, w = 90) {
  return r.final_file ? videoBox(`/${r.final_file}#t=0.5`, `width:${w}px;aspect-ratio:${r.final_format === "landscape" ? "16/9" : "9/16"}`, true)
    : `<div class="placeholder" style="width:${w}px">${r.phase === "script" ? "Script" : "Not built"}</div>`;
}

// ------------------------------------------------------------ Accounts: several Instagram accounts and YouTube channels
const accountsOf = (pl) => (S.accounts || {})[pl] || [];
const accountOf = (pl, id) => accountsOf(pl).find((a) => a.id === id);
const recsOf = (r, pl) => Object.entries((r.publish || {})[pl] || {});   // [[account id, record]]
const accLabel = (pl, id) => accountOf(pl, id)?.label || "removed account";
function selectedAccount(pl) {   // the account a dashboard shows (remembered)
  const want = prefs["dashacc" + pl];
  return accountOf(pl, want) ? want : accountsOf(pl)[0]?.id || "";
}
function accDot(a) {
  const c = a.problem ? "var(--bad)" : a.expires_soon ? "var(--warn)" : a.connected ? "var(--ok)" : "var(--muted)";
  return `<span class="dot" style="display:inline-block;background:${c}" title="${a.problem ? "needs reconnecting" : a.expires_soon ? "token expires soon" : a.connected ? "connected" : "not connected"}"></span>`;
}
function openDash(pl, acc, focusReel) {
  if (acc) prefs["dashacc" + pl] = acc;
  if (focusReel) prefs["dash" + pl + "focus"] = focusReel;
  savePrefs();
  go("dash-" + pl);
}

// ------------------------------------------------------------ All generations (overview; publishing happens in the dashboards)
const SORTS = {
  newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  oldest: ["Oldest first", (a, b) => (a.created || "").localeCompare(b.created || "")],
  title: ["Title A–Z", (a, b) => a.title.localeCompare(b.title)],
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
// Search boxes: the words stay while you're on the page; typing redraws the list and keeps the cursor in the box.
const SEARCH = {};
const searchBox = (key, placeholder = "Search…") => `<input type="search" class="f-q" data-q="${esc(key)}" value="${esc(SEARCH[key] || "")}" placeholder="${esc(placeholder)}" aria-label="Search">`;
const matches = (key, text) => { const w = (SEARCH[key] || "").toLowerCase().split(/\s+/).filter(Boolean); return !w.length || w.every((x) => String(text || "").toLowerCase().includes(x)); };
function wireSearch(key, redraw = render) {
  const box = $(`.f-q[data-q="${CSS.escape(key)}"]`);
  if (!box) return;
  box.oninput = () => {
    SEARCH[key] = box.value;
    clearTimeout(wireSearch.t);
    wireSearch.t = setTimeout(() => {
      redraw();
      const b = $(`.f-q[data-q="${CSS.escape(key)}"]`);
      if (b) { b.focus(); b.setSelectionRange(b.value.length, b.value.length); }
    }, 200);
  };
}
// A list shown as cards: filter chips, a search box and a sort menu (the filter and sort are remembered).
// textOf(x) = what the search looks in. Returns {html, list (filtered, searched, sorted), wire, searching}.
function cardControls(key, sorts, filters, items, textOf, extra = "") {
  const sort = sorts[prefs[key + "sort"]] ? prefs[key + "sort"] : Object.keys(sorts)[0];
  const filter = filters[prefs[key + "filter"]] ? prefs[key + "filter"] : Object.keys(filters)[0];
  const list = items.filter(filters[filter][1]).filter((x) => matches(key, textOf(x))).sort(sorts[sort][1]);
  const html = `<div class="list-bar" data-key="${esc(key)}">
      <span class="row" style="gap:6px">${Object.entries(filters).map(([k, [label, f]]) => `<button type="button" class="small ${k === filter ? "" : "ghost"}" data-cfilter="${esc(k)}">${esc(label)} <span style="opacity:.7">${items.filter(f).length}</span></button>`).join("")}</span>
      <span class="grow"></span>${extra}${searchBox(key)}
      <select class="f-csort" aria-label="Sort" style="width:auto">${Object.entries(sorts).map(([k, [label]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${label}</option>`).join("")}</select></div>`;
  const wire = (redraw = render) => {
    const bar = $(`.list-bar[data-key="${CSS.escape(key)}"]`);
    if (!bar) return;
    $$("[data-cfilter]", bar).forEach((b) => b.onclick = () => { prefs[key + "filter"] = b.dataset.cfilter; savePrefs(); redraw(); });
    $(".f-csort", bar).onchange = (e) => { prefs[key + "sort"] = e.target.value; savePrefs(); redraw(); };
    wireSearch(key, redraw);
  };
  return { html, list, wire, searching: !!(SEARCH[key] || "").trim() };
}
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
    <span class="vcard-pic ${r.final_format === "landscape" || (!r.final_file && r.format === "landscape") ? "wide" : ""}">${pic}<span class="vcard-play" aria-hidden="true">▶</span></span>
    <span class="vcard-head"><span class="vcard-title" data-tip="${esc(r.title)}">${esc(r.title)}</span>
      <span class="vcard-acts">${withProject && p ? `<button type="button" class="mini-btn vc-act" data-vact="project" data-tip="Open its project, ${esc(p.name)}" aria-label="Open its project">📁</button>` : ""}<button type="button" class="mini-btn vc-act" data-vact="edit" data-tip="Edit this video" aria-label="Edit this video">✎</button></span></span>
    <span class="vcard-sub">${withProject && p ? `${avatar(p, 14)} ${esc(p.name)} · ` : ""}${r.clips.length} clip${r.clips.length === 1 ? "" : "s"}${r.clips.length ? ` · ${ready} ready` : ""}${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}</span>
    <span class="vcard-tags">${phaseBadge(r)}${posted}</span></div>`;
}
// The player beside a list of video cards (a project's videos, All generations): clicking a card plays that video here,
// or says it isn't made yet; again stops it. Only the one playing is loaded. It carries on when the page is drawn again.
const videoPlayer = () => `<div class="tp-play card vp-area" role="region" aria-label="Player"><div class="row between" style="gap:6px"><b class="tp-play-name">Player</b>
      <button type="button" class="ghost small vp-stop" hidden data-tip="Stop it">⏹ Stop</button></div>
    <div class="tp-pv tp-play-pv vp-pv"><span class="tp-pv-note">Click a video's card to play it here</span></div>
    <div class="muted tp-play-note" style="font-size:12px">One plays at a time. ✎ on a card edits it.</div></div>`;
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
    if (VP.el) { VP.el.pause(); VP.el.removeAttribute("src"); VP.el.load(); VP.el.remove(); VP.el = null; }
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
    const r = S.reels.find((x) => x.id === card.dataset.vplay);
    if (!r) return;
    const toggle = () => { hideTip(); if (VP.id === r.id) stop(); else play(r, card); };
    card.onclick = (e) => {
      const b = e.target.closest("[data-vact]");
      if (b) { e.stopPropagation(); hideTip(); if (b.dataset.vact === "edit") go(r.project_id, r.id); else go(r.project_id); return; }
      toggle();
    };
    card.onkeydown = (e) => { if (e.target === card && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); toggle(); } };
  });
  // drawn again while one was chosen: the same video carries on where it was (or shows "not generated" again)
  const r = VP.id && S.reels.find((x) => x.id === VP.id);
  if (!r) { VP.id = ""; VP.el = null; return; }
  const card = $(`[data-vplay="${CSS.escape(r.id)}"]`, root);
  if (VP.el && r.final_file) { show(r, card); VP.moved = Date.now(); pv.append(VP.el); pv.classList.add("on"); if (!VP.paused && !VP.el.ended) VP.el.play().catch(() => {}); }
  else { VP.el = null; play(r, card); }
}

function listControls(key, sorts, filters, list) {
  const sort = sorts[prefs[key + "sort"]] ? prefs[key + "sort"] : Object.keys(sorts)[0];
  const filter = filters[prefs[key + "filter"]] ? prefs[key + "filter"] : Object.keys(filters)[0];
  const proj = prefs[key + "project"] || "";
  const html = `
    <div class="row" style="margin-bottom:10px">
      ${Object.entries(filters).map(([k, [label, f]]) => `<button class="small ${k === filter ? "" : "ghost"}" data-filter="${esc(k)}">${esc(label)} <span style="opacity:.7">${list.filter(f).length}</span></button>`).join("")}
    </div>
    <div class="row" style="margin-bottom:12px">
      <label style="margin:0">Project</label>
      ${projectSelect("", proj, "All projects", 'class="f-project"')}
      <label style="margin:0 0 0 12px">Sort</label>
      <select class="f-sort" style="width:auto">${Object.entries(sorts).map(([k, [label]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${label}</option>`).join("")}</select>
      <span class="grow"></span>${searchBox(key, "Search titles…")}
    </div>`;
  const all = list.filter(filters[filter][1]).filter((r) => !proj || r.project_id === proj).filter((r) => matches(key, r.title + " " + (reelProject(r)?.name || ""))).sort(sorts[sort][1]);
  const { shown, more } = page(key, all, prefs[key + "focus"]);
  const wire = (paged = false) => {   // paged: a new filter, search or order starts at page 1
    const redraw = () => { if (paged) delete PG[key]; render(); };
    wireMore();
    $$("[data-filter]").forEach((b) => b.onclick = () => { prefs[key + "filter"] = b.dataset.filter; savePrefs(); redraw(); });
    $(".f-project").onchange = (e) => { prefs[key + "project"] = e.target.value; savePrefs(); redraw(); };
    $(".f-sort").onchange = (e) => { prefs[key + "sort"] = e.target.value; savePrefs(); redraw(); };
    wireSearch(key, redraw);
  };
  return { html, all, shown, more, wire };
}

// Long lists show PAGE items, then "Show more". The count is kept while you stay in the page (not saved).
const PAGE = 50, LIMITS = {};
function page(key, all, focusId) {
  let limit = LIMITS[key] || PAGE;
  const fi = focusId ? all.findIndex((x) => x.id === focusId) : -1;
  if (fi >= limit) limit = LIMITS[key] = Math.ceil((fi + 1) / PAGE) * PAGE;   // a video you jumped to is always shown
  const left = all.length - limit;
  return { shown: all.slice(0, limit),
    more: left > 0 ? `<button class="ghost small more-btn" data-more="${esc(key)}">Show ${Math.min(PAGE, left)} more (${left} not shown)</button>` : "" };
}
function wireMore() {
  $$("[data-more]").forEach((b) => b.onclick = () => { LIMITS[b.dataset.more] = (LIMITS[b.dataset.more] || PAGE) + PAGE; render(); });
}

// ---- Compiling (left menu, under All generations): the build queue as a page. The video building now (its progress
// bar and what it's doing), then each waiting one with its place in line; each with Cancel and a link to its editor.
// Kept current while it's open (buildsPoll redraws it).
function renderCompiling() {
  $("#main").innerHTML = `<div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Compiling</h2>${help("Videos you pressed Compile on: one is built at a time, in the order you pressed it, while you keep working. Cancel takes a waiting one out of line, or stops the one building; either way its finished video stays as it was.")}</div></div>
    <div class="sub-tabs" role="tablist" style="margin-top:10px"><button type="button" class="tog small sub-tab" data-cqtab="ongoing" aria-pressed="${COMPILING_TAB === "ongoing"}">Ongoing <span class="pt-n">${BUILDS.jobs.length}</span></button><button type="button" class="tog small sub-tab" data-cqtab="failed" aria-pressed="${COMPILING_TAB === "failed"}">Failed <span class="pt-n">${(BUILDS.failed || []).length}</span></button></div>
    <div class="cq-list">${COMPILING_TAB === "failed" ? failedList() : compilingList()}</div></div>`;
  if (!renderCompiling.busy) { renderCompiling.busy = true; buildsPoll().finally(() => { renderCompiling.busy = false; }); }   // fresh as it opens
}
function compilingList() {
  const reelOf = (id) => S.reels.find((x) => x.id === id);
  if (!BUILDS.jobs.length) return `<div class="empty">Nothing is compiling. Press <b>🎬 Compile</b> in a video's editor: it shows up here while it waits and builds.</div>`;
  return BUILDS.jobs.map((j) => {
    const r = reelOf(j.video), p = projectOf(r?.project), on = j.state === "building" || j.state === "preparing", prep = j.state === "preparing";
    return `<div class="cq-job ${on ? "on" : ""}">${avatar(p, 32)}
      <div class="grow"><div class="row" style="gap:8px"><a href="/${esc(r?.project || "")}/${esc(j.video)}"><b>${esc(r?.title || j.title || j.video)}</b></a>
        <span class="badge ${on ? "ready" : "waiting"}">${prep ? "making scenes" : on ? "building" : j.position === 2 && BUILDS.jobs[0]?.state === "building" ? "next" : `${ordinal(j.position)} in line`}</span><span class="muted" style="font-size:12px">${esc(p?.name || "")}</span></div>
        ${on ? `<div class="cp-bar running"><i style="width:${Math.max(2, Math.min(100, j.percent || 0))}%"></i></div><div class="muted" style="font-size:12px;margin-top:4px">${Math.round(j.percent || 0)}% · ${esc(j.now || "")}</div>`
          : `<div class="muted" style="font-size:12px;margin-top:4px">Asked ${esc(new Date(j.requested).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" }))}</div>`}</div>
      ${prep ? `<span class="muted" style="font-size:12px" data-tip="Its voices and scenes are made in the page that pressed Compile: cancel it there">in its editor</span>` : `<button type="button" class="ghost small cq-cancel" data-cq="${esc(j.video)}" data-tip="${on ? "Stop building: its video stays as it was" : "Take it out of the build queue"}">Cancel</button>`}</div>`;
  }).join("");
}
document.addEventListener("click", async (e) => {   // Cancel on the Compiling page
  const b = e.target.closest(".cq-cancel");
  if (!b) return;
  b.disabled = true; b.textContent = "Cancelling…";
  await call("DELETE", `builds/${b.dataset.cq}`).catch(() => null);
  buildsPoll();
});
function renderAll() {
  const c = listControls("all", SORTS, FILTERS, S.reels), pg = pageOf("all", c.all), bar = pageBar("all", pg, c.all.length);
  $("#main").innerHTML = `
    <div class="card"><div class="row" style="gap:6px"><h2>All generations</h2>${help("Every video from every project, as cards in pages of 20. Click a card to play it in the player on the right; ✎ edits the video and 📁 opens its project. Uploading, captions and stats live in Dashboards.")}</div></div>
    <div class="card">${c.html}
    <div class="tp-layout"><div class="tp-list" data-pg-anchor="all">${pg.items.length ? `${bar}<div class="card-grid vcard-grid">${pg.items.map((r) => videoCard(r, true)).join("")}</div>${bar}` : `<div class="empty">Nothing here.</div>`}</div>
      ${videoPlayer()}</div></div>`;
  c.wire(true);
  wirePageBars($("#main"), () => render());
  wireVideoPlayer($("#main"));
}

// ------------------------------------------------------------ Dashboards: one per platform, an account menu at the top
const DASH_SORTS = {
  newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  posted: ["Recently posted", (a, b) => (b._x.posted_at || "").localeCompare(a._x.posted_at || "")],
  views: ["Most views", (a, b) => (b._x.stats?.views ?? -1) - (a._x.stats?.views ?? -1)],
  likes: ["Most likes", (a, b) => (b._x.stats?.likes ?? -1) - (a._x.stats?.likes ?? -1)],
  comments: ["Most comments", (a, b) => (b._x.stats?.comments ?? -1) - (a._x.stats?.comments ?? -1)],
  title: ["Title A–Z", (a, b) => a.title.localeCompare(b.title)],
};
const DASH_FILTERS = {
  todo: ["To post", (r) => ["ready", "failed"].includes(r._x.state)], posted: ["Posted", (r) => r._x.state === "posted"],
  uploading: ["Uploading", (r) => r._x.state === "uploading"], failed: ["Failed", (r) => r._x.state === "failed"],
  notready: ["Not built yet", (r) => r._x.state === "not ready"], unsuitable: ["Not suitable", (r) => r._x.state === "not suitable"],
  all: ["All", () => true],
};

function accountMenu(pl, acc) {
  return `<div class="acct-menu" role="tablist" aria-label="${PLAT[pl].name} accounts">
    ${accountsOf(pl).map((x) => `<button class="acct-tab ${x.id === acc ? "on" : ""}" role="tab" data-acct="${esc(x.id)}" title="${esc(x.handle || x.label)}">
      ${accDot(x)} ${esc(x.label)}</button>`).join("")}
    <button class="acct-tab add" id="acct-add">＋ Add ${pl === "instagram" ? "account" : "channel"}</button>
    ${pl === "youtube" ? `<button class="acct-tab plain" id="yt-app" title="The Google Cloud app all channels sign in through">⚙ Google app</button>` : ""}
  </div>`;
}

function renderDash(pl) {
  const P = PLAT[pl];
  const acc = selectedAccount(pl), a = accountOf(pl, acc);
  const head = `<div class="card dash-head">
      <div class="row between"><h2 class="row" style="gap:8px">${platformIcon(pl, 24)} ${P.name}</h2>
        ${a ? `<button class="ghost small" id="d-refresh">Refresh stats</button>` : ""}</div>
      ${accountMenu(pl, acc)}
    </div>`;
  if (!a) {
    $("#main").innerHTML = head + `<div class="card"><h3>No ${pl === "instagram" ? "Instagram accounts" : "YouTube channels"} yet</h3>
      <div class="muted" style="margin-top:6px">Add as many as you like. Each project then chooses which of them its videos go to (Edit project → Publish to).</div>
      ${pl === "youtube" && !S.youtube_client?.has_client ? `<div class="muted" style="margin-top:6px">First, set up the Google app that all your channels sign in through.</div>` : ""}
      <div class="row" style="margin-top:12px"><button id="acct-add2">＋ Add ${pl === "instagram" ? "an Instagram account" : "a YouTube channel"}</button></div></div>`;
    wireDashMenu(pl);
    $("#acct-add2").onclick = () => addAccount(pl);
    return;
  }
  const list = S.reels.filter((r) => (r.publish[pl] || {})[acc]).map((r) => ({ ...r, _x: r.publish[pl][acc] }));
  const posted = list.filter((r) => r._x.state === "posted");
  const totals = P.stats.map(([k, l]) => [l, posted.reduce((n, r) => n + (Number(r._x.stats?.[k]) || 0), 0)]);
  const c = listControls("dash" + pl, DASH_SORTS, DASH_FILTERS, list);
  const linkedProjects = S.projects.filter((p) => (p.accounts?.[pl] || []).includes(acc));
  $("#main").innerHTML = head + `
    <div class="card">
      <div class="row" style="gap:18px">
        ${totals.map(([l, v]) => `<div><div style="font-size:20px;font-weight:600">${num(v)}</div><div class="muted" style="font-size:12px">total ${l.toLowerCase()}</div></div>`).join("")}
        <div><div style="font-size:20px;font-weight:600">${posted.length}</div><div class="muted" style="font-size:12px">posted</div></div>
      </div>
    </div>
    ${accountCard(pl, a, linkedProjects)}
    ${pl === "youtube" ? `<div class="muted" style="font-size:12px;margin:-4px 0 12px">Vertical videos up to 3 minutes become <b>Shorts</b>; landscape or longer ones become <b>normal videos</b>. YouTube decides this from the video itself. Daily limit: 100 uploads for all channels together (one Google app).</div>`
      : `<div class="muted" style="font-size:12px;margin:-4px 0 12px">Vertical videos of 3 s–15 min, up to 300 MB. Landscape videos belong on YouTube. Stay under 50 posts a day per account.</div>`}
    ${linkedProjects.length ? c.html : ""}
    ${!linkedProjects.length && !list.length ? `<div class="empty">No project publishes to ${esc(a.label)} yet. Tick it under <b>Publish to</b> in a project (Edit project), or use the boxes above.</div>`
      : c.shown.length ? c.shown.map((r) => dashRow(pl, acc, r)).join("") + c.more : `<div class="empty">Nothing here.</div>`}`;
  if (linkedProjects.length) c.wire();
  wireDashMenu(pl);
  wireAccountCard(pl, a);
  $("#d-refresh").onclick = async (e) => {
    e.target.disabled = true; e.target.textContent = "Fetching…";
    const res = await call("POST", `publish/${pl}/${acc}/stats`).catch(() => null);
    if (res) toast(`Stats updated for ${res.updated}`);
  };
  $$("[data-row]").forEach((row) => wireDashRow(pl, acc, S.reels.find((x) => x.id === row.dataset.row), row));
  const focus = prefs["dash" + pl + "focus"];
  if (focus) { prefs["dash" + pl + "focus"] = ""; savePrefs(); $(`[data-row="${focus}"]`)?.scrollIntoView({ block: "center" }); }
}

function wireDashMenu(pl) {
  $$("[data-acct]").forEach((b) => b.onclick = () => { prefs["dashacc" + pl] = b.dataset.acct; savePrefs(); render(); });
  $("#acct-add").onclick = () => addAccount(pl);
  $("#yt-app")?.addEventListener("click", () => googleAppDialog());
}

function connBadge(a) {
  if (a.problem) return `<span class="badge error">needs reconnecting</span>`;
  if (a.connected && a.expires_soon) return `<span class="badge waiting">expires soon</span>`;
  return a.connected ? `<span class="badge ready">connected${a.handle ? " · " + esc(a.handle) : ""}</span>` : `<span class="badge">not connected</span>`;
}

function connProblem(pl, a) {
  if (a.problem) return `<div class="alert bad" style="margin:10px 0 0">
      <b>${esc(a.label)}: sign-in expired.</b> ${esc(a.problem.message)}
      <div class="muted" style="font-size:11px;margin-top:4px">Noticed ${esc(fmtDate(a.problem.at))}. ${esc(a.problem.detail || "")}</div></div>`;
  if (pl === "instagram" && a.connected && a.expires_soon) return `<div class="alert warn" style="margin:10px 0 0">
      <b>This token is ${a.token_age_days} days old.</b> Long-lived tokens stop working after about ${a.token_lifetime_days} days.
      Make a new one now (steps 3 and 5 of "Connect Instagram") and paste it below, so posting doesn't stop.</div>`;
  return "";
}

function accountCard(pl, a, linkedProjects) {
  const needsWork = !a.connected || a.problem || a.expires_soon;
  const projectBoxes = S.projects.length ? `<div class="row" style="gap:6px;margin-top:6px">${S.projects.map((p) => `<label class="check proj-link" style="margin:0">
      <input type="checkbox" data-proj-link="${esc(p.id)}" ${(p.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${avatar(p, 16)} ${esc(p.name)}</label>`).join("")}</div>`
    : `<div class="muted" style="font-size:12px">No projects yet.</div>`;
  const ig = pl === "instagram";
  return `<div class="card" id="conn">
    <div class="row between"><h3 class="row" style="gap:8px">${accDot(a)} ${esc(a.label)}</h3>${connBadge(a)}</div>
    ${connProblem(pl, a)}
    <label>Projects that publish here</label>${projectBoxes}
    <details><summary class="muted" style="cursor:pointer;margin-top:10px">${ig ? "Name, token, test or remove" : "Name, sign in again, test or remove"}</summary>
      <label>Name in the studio (optional)</label><input id="acc-name" value="${esc(a.name)}" placeholder="${esc(a.handle || "")}">
      ${ig ? `<label>Instagram user ID (number)</label><input id="ig-id" value="${esc(a.ig_user_id)}">
      <label>Access token ${a.connected ? "(saved; paste a new one to replace it)" : ""}</label><input id="ig-token" type="password" autocomplete="off" placeholder="${a.connected ? "••••••••" : "paste token"}">
      <div class="muted" style="font-size:12px;margin-top:4px">Token: Graph API Explorer with <code>instagram_basic</code>, <code>instagram_content_publish</code>, <code>pages_show_list</code>, <code>pages_read_engagement</code>, <code>instagram_manage_insights</code>, then extended to 60 days (README → "Connect Instagram").</div>`
      : `<div class="muted" style="font-size:12px;margin-top:6px">Channel: <b>${esc(a.channel_title || "–")}</b>${a.channel_id ? ` (${esc(a.channel_id)})` : ""}. "Sign in again" opens Google; choose this channel's account.</div>`}
      <div class="row" style="margin-top:10px">
        <button id="acc-save">${ig ? "Save &amp; test" : "Save name"}</button>
        ${ig ? "" : `<button class="ghost" id="yt-resign">Sign in again</button>`}
        ${a.connected ? `<button class="ghost" id="acc-test">Test</button>` : ""}
        <span class="grow"></span><button class="danger" id="acc-remove">Remove ${ig ? "account" : "channel"}</button>
      </div>
    </details></div>`;
}

function wireAccountCard(pl, a) {
  const base = `accounts/${pl}/${a.id}`;
  $$("[data-proj-link]").forEach((cb) => cb.onchange = async () => {
    const p = projectOf(cb.dataset.projLink);
    const links = { instagram: [...(p.accounts?.instagram || [])], youtube: [...(p.accounts?.youtube || [])] };
    links[pl] = cb.checked ? [...links[pl].filter((x) => x !== a.id), a.id] : links[pl].filter((x) => x !== a.id);
    await editStep(`${p.name} ${cb.checked ? "now publishes to" : "no longer publishes to"} ${a.label}`, "projects", { id: p.id, accounts: links },
      { id: p.id, accounts: { instagram: [...(p.accounts?.instagram || [])], youtube: [...(p.accounts?.youtube || [])] } })
      .then(() => toast(`${p.name} ${cb.checked ? "now publishes to" : "no longer publishes to"} ${a.label}`)).catch(() => {});
  });
  $("#acc-save").onclick = async () => {
    const body = { name: $("#acc-name").value };
    if (pl === "instagram") { body.ig_user_id = $("#ig-id").value; if ($("#ig-token").value) body.access_token = $("#ig-token").value; }
    const r = await call("POST", base, body).catch(() => null);
    if (r) toast(r.username ? `Connected as @${r.username}` : "Saved");
  };
  $("#yt-resign")?.addEventListener("click", async () => {
    const r = await call("POST", `${base}/signin`).catch(() => null);
    if (r?.auth_url) { window.open(r.auth_url, "_blank"); toast("Finish signing in in the new tab, choosing this channel"); }
  });
  $("#acc-test")?.addEventListener("click", () => call("POST", `${base}/test`).then(() => toast(`${a.label}: sign-in works`)).catch(() => {}));
  $("#acc-remove").onclick = async () => {
    const what = pl === "instagram" ? "The token is deleted from this Mac." : "The sign-in is revoked at Google and deleted from this Mac.";
    if (!confirm(`Remove ${a.label} from the studio? ${what} Projects stop publishing to it; videos already posted stay posted.`)) return;
    await call("DELETE", base).then(() => { prefs["dashacc" + pl] = ""; savePrefs(); toast("Removed"); }).catch(() => {});
  };
}

function addAccount(pl) {
  if (pl === "youtube") {
    if (!S.youtube_client?.has_client) return googleAppDialog(true);
    return modal(`
      <h2>Add a YouTube channel</h2>
      <div class="muted">A Google tab opens: choose the account (or brand account) that owns the channel, and allow. You come back here and the channel is added. Do this once per channel.</div>
      <label>Name in the studio (optional)</label><input name="name" placeholder="e.g. Nature channel">
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Sign in with Google</button></div>`,
    async (fd) => {
      const r = await call("POST", "accounts/youtube", { name: fd.get("name") }).catch(() => null);
      if (!r) return false;
      window.open(r.auth_url, "_blank");
      toast("Finish signing in in the new tab");
    });
  }
  modal(`
    <h2>Add an Instagram account</h2>
    <div class="muted">A Business or Creator account linked to a Facebook Page. Get its user ID and a 60-day token as in README → "Connect Instagram" (one token per account).</div>
    <label>Name in the studio (optional)</label><input name="name" placeholder="e.g. Main page">
    <label>Instagram user ID (number)</label><input name="ig_user_id" required>
    <label>Access token</label><input name="access_token" type="password" autocomplete="off" required>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add &amp; test</button></div>`,
  async (fd) => {
    const r = await call("POST", "accounts/instagram", Object.fromEntries(fd)).catch(() => null);
    if (!r) return false;
    prefs.dashaccinstagram = r.account.id; savePrefs();
    toast(`Added ${r.account.label}`);
    render();
  });
}

function googleAppDialog(thenAdd) {
  const c = S.youtube_client || {};
  modal(`
    <h2>Google app for YouTube</h2>
    <div class="muted">All your channels sign in through one free app you make in Google Cloud. Set it up once:</div>
    <ol class="muted" style="font-size:12px;margin:8px 0 0 18px;padding:0">
      <li>At console.cloud.google.com make a project and turn on <b>YouTube Data API v3</b>.</li>
      <li><b>OAuth consent screen</b>: External, add your Google accounts as test users, then <b>Publish app</b> (in Testing, sign-ins expire every 7 days).</li>
      <li><b>Credentials → Create OAuth client ID → Desktop app</b>. Paste its client ID and secret here.</li></ol>
    <label>OAuth client ID</label><input name="client_id" value="${esc(c.client_id || "")}" placeholder="…apps.googleusercontent.com" required>
    <label>Client secret ${c.has_client ? "(saved; leave empty to keep it)" : ""}</label><input name="client_secret" type="password" autocomplete="off">
    ${c.has_client && accountsOf("youtube").length ? `<div class="alert warn" style="margin-top:10px;font-size:12px">Changing to a <b>different</b> app means every channel must sign in again.</div>` : ""}
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const r = await call("POST", "youtube/client", Object.fromEntries(fd)).catch(() => null);
    if (!r) return false;
    toast(r.changed ? "Saved. Sign each channel in again (Sign in again)." : "Google app saved");
    if (thenAdd) setTimeout(() => addAccount("youtube"), 50);
  });
}

function statsLine(pl, x) {
  if (x.state !== "posted") return "";
  const st = x.stats || {};
  if (!st.fetched) return `<div class="muted" style="font-size:12px;margin-top:6px">No stats yet: press <b>Stats</b>.</div>`;
  const cells = PLAT[pl].stats.map(([k, l]) => `<div><b>${num(st[k])}</b> <span class="muted">${l}</span></div>`).join("");
  const watch = st.ig_reels_avg_watch_time != null ? `<div><b>${(st.ig_reels_avg_watch_time / 1000).toFixed(1)} s</b> <span class="muted">avg watch</span></div>` : "";
  const ytInfo = pl === "youtube" && st.privacy ? ` · ${esc(st.privacy)}${st.upload_status && st.upload_status !== "processed" ? ", " + esc(st.upload_status) : ""}` : "";
  return `<div class="row" style="gap:14px;font-size:12px;margin-top:6px">${cells}${watch}</div>
    <div class="muted" style="font-size:11px;margin-top:2px">Updated ${esc(fmtDate(st.fetched))}${ytInfo}${st.insights_error ? " · views/reach need the <code>instagram_manage_insights</code> permission" : ""}</div>
    ${st.problem ? `<div class="err">YouTube: ${esc(st.problem)}</div>` : ""}`;
}

function detailsEditor(pl, r) {
  const d = reelFull(r.id, openDetails.has(pl + r._x.account + r.id))?.publish?.[pl]?.[r._x.account]?.details;
  if (!d) return `<div class="muted" style="font-size:12px;margin-top:6px">Loading…</div>`;
  if (pl === "instagram") return `<label>Caption</label><textarea class="d-field" data-k="caption" data-lib rows="4">${esc(d.caption)}</textarea>`;
  const cats = { 1: "Film & Animation", 2: "Autos & Vehicles", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 25: "News & Politics", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
  return `
    <label>Title (max 100 characters)</label><input class="d-field" data-k="title" maxlength="100" value="${esc(d.title)}">
    <label>Description</label><textarea class="d-field" data-k="description" data-lib rows="4">${esc(d.description)}</textarea>
    <label>Tags, comma-separated</label><input class="d-field" data-k="tags" data-lib value="${esc(d.tags)}">
    <div class="row">
      <div><label>Visibility</label><select class="d-field" data-k="privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === d.privacy ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select class="d-field" data-k="category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(d.category) ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" class="d-field" data-k="synthetic" ${d.synthetic ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" class="d-field" data-k="made_for_kids" ${d.made_for_kids ? "checked" : ""}> Made for kids</label>`;
}

function dashRow(pl, acc, r) {
  const x = r._x, p = reelProject(r), a = accountOf(pl, acc);
  const ready = r.clips.filter((c) => c.status === "ready").length;
  const key = pl + acc + r.id;
  const canEdit = x.state !== "posted" && x.state !== "uploading";
  return `<div class="card gen" data-row="${esc(r.id)}">${thumb(r)}
    <div class="grow">
      <div class="row between"><h3>${esc(r.title)}</h3>
        <span class="row">${pl === "youtube" && r.phase === "ready" ? `<span class="badge">${kindLabel(r)}</span>` : ""}${stateBadge(x.state, x.state === "uploading" ? x.status : x.state)}</span></div>
      <div class="muted" style="font-size:12px;margin-top:2px">${avatar(p, 16)}
        ${esc(p?.name || "?")} · ${esc(FORMATS[r.final_format || r.format])}${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}${x.posted_at ? ` · posted ${esc(fmtDate(x.posted_at))}` : ""}</div>
      ${x.why_not ? `<div class="muted" style="font-size:12px;margin-top:4px">${esc(x.why_not)}</div>` : ""}
      ${x.state === "not ready" ? `<div class="muted" style="font-size:12px;margin-top:4px">${r.phase === "script" ? "Still a script." : r.final_stale ? "Clips changed since the last build." : `${ready} of ${r.clips.length} clips ready; not built yet.`}</div>` : ""}
      ${x.state === "not linked" ? `<div class="muted" style="font-size:12px;margin-top:4px">Its project no longer publishes to ${esc(a?.label || "this account")}.</div>` : ""}
      ${x.error && x.state !== "posted" ? `<div class="err">${esc(x.error)}</div>` : ""}
      ${a?.problem && ["ready", "failed"].includes(x.state) ? `<div class="err">${esc(a.label)} needs reconnecting before this can be uploaded. <a href="#" class="d-reconnect">Reconnect</a></div>` : ""}
      ${x.schedule && x.state === "scheduled" ? `<div class="sched-line">⏰ Scheduled for <b>${esc(whenText(x.schedule.at))}</b>. Pixel Studios posts it then, so keep it running (a post more than 15 minutes late is never sent).
        ${r.phase !== "ready" ? `<span class="err">Build it before then, or it won't go out.</span>` : ""} <a href="#" class="d-unsched">Cancel</a></div>` : ""}
      ${x.schedule?.mode === "youtube" ? `<div class="sched-line">⏰ On YouTube as private; YouTube makes it public on <b>${esc(whenText(x.schedule.at))}</b>.</div>` : ""}
      ${x.thumbnail_error ? `<div class="muted" style="font-size:12px">${esc(x.thumbnail_error)}</div>` : ""}
      ${statsLine(pl, x)}
      ${canEdit && x.state !== "not linked" ? `<details class="d-box" ${openDetails.has(key) ? "open" : ""}><summary style="cursor:pointer;font-size:12px;margin-top:8px">Edit ${pl === "instagram" ? "caption" : "title, description and settings"} for this ${pl === "instagram" ? "account" : "channel"}</summary>
        ${detailsEditor(pl, r)}<button class="ghost small d-reset" style="margin-top:8px">Reset to the project's template</button></details>` : ""}
      <div class="row" style="margin-top:8px">
        ${["ready", "failed"].includes(x.state) ? `<button class="small d-upload">${x.state === "failed" ? "Try again" : `Upload to ${esc(a?.label || PLAT[pl].name)}`}</button>` : ""}
        ${["ready", "failed", "not ready"].includes(x.state) && r.phase !== "script" ? `<button class="ghost small d-sched">⏰ Schedule…</button>` : ""}
        ${x.state === "not ready" && r.phase !== "script" && ready ? `<button class="ghost small d-build">Build</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-stats">Stats</button>` : ""}
        ${x.permalink || x.url ? `<a href="${esc(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:12px">View on ${PLAT[pl].name} ↗</a>` : ""}
        <button class="ghost small d-open">Open video</button>
        ${["ready", "failed", "not ready", "not suitable"].includes(x.state) ? `<button class="ghost small d-mark" data-tip="Posted it there yourself? Mark it as posted">Mark as posted</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-forget" title="If you deleted it on ${PLAT[pl].name}, or it was marked by mistake">${x.manual ? "Mark as not posted" : "Deleted there? Allow posting again"}</button>` : ""}
      </div>
      <div class="sched-form" hidden>
        <label class="b-range">Post on <input type="datetime-local" class="s-at"></label>
        ${pl === "youtube" ? `<label class="check" style="margin:0"><input type="radio" name="s-mode-${esc(r.id)}" value="studio" checked> Pixel Studios uploads it then (keep it running)</label>
          <label class="check" style="margin:0"><input type="radio" name="s-mode-${esc(r.id)}" value="youtube"> Upload now as private; YouTube makes it public then (works with this Mac off)</label>`
          : `<span class="muted" style="font-size:12px">Instagram can't schedule through its API, so Pixel Studios posts it then: keep it running.</span>`}
        <span class="row" style="gap:6px"><button type="button" class="small s-go">Schedule</button><button type="button" class="ghost small s-cancel">Cancel</button></span>
      </div>
    </div></div>`;
}

// Marked as posted (or not) by hand: on one account (pl, acc), or for the video itself (posted another way).
function markPosted(r, pl, acc, posted) {
  const who = pl ? accLabel(pl, acc) : "";
  if (!posted) {
    if (!confirm(pl ? `Mark it as not posted on ${who}? Only if it isn't there (or was deleted): it can then be uploaded again.` : "Take away the mark that it was posted?")) return;
    const d = pl ? call("POST", `reels/${r.id}/publish/${pl}/${acc}/mark`, { posted: false }) : call("POST", `reels/${r.id}`, { posted: null });
    d.then(() => toast("Marked as not posted")).catch(() => {});
    return;
  }
  modal(`<h2>Mark as posted${pl ? ` on ${esc(who)}` : ""}</h2><div class="muted" style="font-size:13px">${pl ? `For a post you made on ${esc(PLAT[pl].name)} yourself: the studio won't offer to upload it there again.` : "For a post made another way (another app, account or site): lists and filters count it as posted."}</div>
    ${pl ? "" : `<label>Where <span class="muted" style="font-weight:400">optional</span></label><input name="where" maxlength="60" placeholder="e.g. TikTok, a friend's channel">`}
    <label>Link to the post <span class="muted" style="font-weight:400">optional</span></label><input name="url" type="url" maxlength="500" placeholder="https://…">
    <div class="row" style="margin-top:16px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Mark as posted</button></div>`,
  async (fd) => {
    const url = String(fd.get("url") || "").trim(), where = String(fd.get("where") || "").trim();
    const d = await (pl ? call("POST", `reels/${r.id}/publish/${pl}/${acc}/mark`, { posted: true, url }) : call("POST", `reels/${r.id}`, { posted: { where, url } })).catch(() => null);
    if (!d) return false;
    toast("Marked as posted");
  });
}
function wireDashRow(pl, acc, r, row) {
  const base = `reels/${r.id}/publish/${pl}/${acc}`, x0 = r._x;
  const a = accountOf(pl, acc);
  $(".d-open", row).onclick = () => go(r.project_id, r.id);
  $(".d-reconnect", row)?.addEventListener("click", (e) => { e.preventDefault(); reconnect(pl, acc); });
  $(".d-build", row)?.addEventListener("click", () => call("POST", `reels/${r.id}/build`).then(() => toast("Built")).catch(() => {}));
  $(".d-stats", row)?.addEventListener("click", () => call("POST", `${base}/stats`).then(() => toast("Stats updated")).catch(() => {}));
  $(".d-forget", row)?.addEventListener("click", () => confirm(`Only do this if the post is gone from ${a?.label || PLAT[pl].name} (or was marked by mistake). Forget it here so it can be posted again?`) && call("POST", `${base}/forget`));
  $(".d-mark", row)?.addEventListener("click", () => markPosted(r, pl, acc, true));
  const box = $(".d-box", row);
  box?.addEventListener("toggle", () => {
    if (box.open) { openDetails.add(pl + acc + r.id); if (!REELS_FULL.has(r.id)) loadFull("reels", r.id, REELS_FULL); }
    else openDetails.delete(pl + acc + r.id);
  });
  $$(".d-field", row).forEach((f) => f.onchange = () => edit(base, { [f.dataset.k]: f.type === "checkbox" ? f.checked : f.value }));
  $(".d-reset", row)?.addEventListener("click", () => edit(base, { reset: true }));
  $(".d-sched", row)?.addEventListener("click", () => {
    const f = $(".sched-form", row);
    f.hidden = !f.hidden;
    const d = new Date(Date.now() + 60 * 60 * 1000); d.setMinutes(0, 0, 0); d.setHours(d.getHours() + 1);
    const local = new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
    if (!$(".s-at", f).value) $(".s-at", f).value = local;
  });
  $(".s-cancel", row)?.addEventListener("click", () => { $(".sched-form", row).hidden = true; });
  $(".s-go", row)?.addEventListener("click", async () => {
    const v = $(".s-at", row).value;
    if (!v) return toast("Pick a day and time.");
    const at = new Date(v).toISOString(), mode = $(`input[name="s-mode-${CSS.escape(r.id)}"]:checked`, row)?.value || "studio";
    if (mode === "youtube" && !confirm(`Upload "${r.title}" to ${a?.label || "YouTube"} now as private, to go public on ${whenText(at)}?`)) return;
    await act(`Scheduled “${short(r.title)}” for ${a?.label || PLAT[pl].name} on ${whenText(at)}`, () => call("POST", `${base}/schedule`, { at, mode }),
      () => call("POST", `${base}/schedule`, { cancel: true }), pagePath())
      .then(() => toast(mode === "youtube" ? "Uploading as private; YouTube will publish it then." : `Scheduled for ${whenText(at)}`)).catch(() => {});
  });
  $(".d-unsched", row)?.addEventListener("click", (e) => { e.preventDefault();
    const was = x0.schedule;
    act(`Cancelled the schedule of “${short(r.title)}”`, () => call("POST", `${base}/schedule`, { cancel: true }), () => call("POST", `${base}/schedule`, { at: was.at, mode: was.mode }), pagePath()).catch(() => {});
  });
  $(".d-upload", row)?.addEventListener("click", async () => {
    const d = r._x.details;
    const what = pl === "youtube" ? `${kindLabel(r)}, ${d.privacy}` : "public Reel";
    if (!confirm(`Upload "${r.title}" to ${a?.label || PLAT[pl].name} now (${what})?`)) return;
    await call("POST", `${base}/upload`).then(() => toast("Uploading…")).catch(() => {});
  });
}

// ------------------------------------------------------------ Alerts: error boxes under the top bar
// Expired sign-ins, the studio not answering, and anything that failed. Each one fades away by itself after
// ALERT_SECONDS (paused while the pointer is on it) and doesn't come back until something changes. Lasting problems
// stay visible where they matter: the left menu ("⚠ reconnect needed") and the account's card in its dashboard.
// Only "Pixel Studios isn't responding" stays, until the studio answers again.
const ALERT_SECONDS = 8;
const alertTimers = new Map();   // alert key -> timer
const errorsList = [];   // [{id, msg, n, at}]
let errorSeq = 0;
const LONG_WAIT_MIN = 15;   // a clip waiting this long: the site may have signed the user out
const waitedMinutes = (c) => c.waiting_since ? Math.floor((Date.now() / 1000 - c.waiting_since) / 60) : 0;

// Something didn't work (a save, an upload, a request): a red box near the top for 5 seconds (or until ×), as well as
// the list of recent errors in the alert bar. Over an open pop-up too (the top layer).
function errorBox(msg) {
  let box = $("#errbox");
  if (!box) { box = document.createElement("div"); box.id = "errbox"; box.setAttribute("role", "alert"); document.body.append(box); }
  box.innerHTML = `<span class="eb-ic" aria-hidden="true">!</span><div class="eb-txt"><b>That didn't work</b><span>${esc(msg)}</span></div><button type="button" class="eb-x" aria-label="Close">×</button>`;
  onTop(box);
  box.classList.add("show");
  $(".eb-x", box).onclick = () => { box.classList.remove("show"); setTimeout(() => { try { box.hidePopover(); } catch { /* not a popover */ } }, 200); };
  clearTimeout(errorBox.t);
  errorBox.t = setTimeout(() => $(".eb-x", box)?.click(), 5000);
}
function showError(msg) {
  errorBox(msg);
  const same = errorsList.find((e) => e.msg === msg);
  if (same) { same.n++; same.at = Date.now(); }
  else errorsList.unshift({ id: ++errorSeq, msg, n: 1, at: Date.now() });
  errorsList.length = Math.min(errorsList.length, 4);   // the 4 most recent
  renderAlerts();
}

function hiddenAlerts() { try { return JSON.parse(sessionStorage.getItem("pixelstudios-hidden-alerts") || "[]"); } catch { return []; } }

function reconnect(pl, acc) {
  openDash(pl, acc);
  setTimeout(() => {
    $("#conn details")?.setAttribute("open", "");
    $("#conn")?.scrollIntoView({ block: "center" });
    (pl === "instagram" ? $("#ig-token") : $("#yt-resign"))?.focus();
  }, 150);
}

async function checkConnections() {
  toast("Checking your sign-ins…");
  const r = await call("POST", "connections/check").catch(() => null);
  if (!r) return;
  const words = Object.entries(r.result).filter(([, v]) => v !== "not connected")
    .map(([id, v]) => `${accLabel(id.startsWith("ig-") ? "instagram" : "youtube", id)}: ${v}`);
  toast(words.length ? words.join(" · ") : "Nothing is connected yet.");
}

const PAGE_VERSION = { first: 0 };
function renderAlerts() {
  const box = $("#alerts");
  if (!box) return;
  const hidden = hiddenAlerts();
  const items = [];
  // the studio's page code changed since this page was opened: old code can draw scenes the old way, so reload
  if (S.config?.page_version) { PAGE_VERSION.first ||= S.config.page_version; if (S.config.page_version !== PAGE_VERSION.first) items.push({ cls: "warn", key: `page:${S.config.page_version}`, sticky: true,
    html: `<b>Pixel Studios was updated since this page was opened.</b> Reload it so scenes are made with the new code (an old page can make them the old way).`, actions: [["Reload", "reload"]] }); }
  if (S.offline) items.push({ cls: "bad", key: "offline", sticky: true,
    html: `<b>Pixel Studios isn't responding.</b> It may have stopped, or your Mac was asleep. Start it again with <code>start.command</code> (or <code>./run.sh</code>); this page reconnects by itself. Changes made meanwhile aren't saved.` });
  for (const pl of PLATFORMS()) {
    for (const c of accountsOf(pl)) {
      if (c.problem) items.push({ cls: "bad", key: `${c.id}:${c.problem.at}`, pl, acc: c.id,
        html: `<b>${PLAT[pl].name} · ${esc(c.label)} needs reconnecting.</b> ${esc(c.problem.message)}`, actions: [["Reconnect", "reconnect"], ["Check again", "check"]] });
      else if (pl === "instagram" && c.connected && c.expires_soon) items.push({ cls: "warn", key: `soon:${c.id}:${c.token_saved}`, pl, acc: c.id,
        html: `<b>The Instagram token for ${esc(c.label)} is ${c.token_age_days} days old</b> and stops working after about ${c.token_lifetime_days} days. Renew it now so posting doesn't stop.`,
        actions: [["Renew token", "reconnect"]] });
    }
  }
  errorsList.forEach((e) => items.push({ cls: "bad", key: "err" + e.id, err: e.id,
    html: `${esc(e.msg)}${e.n > 1 ? ` <span class="muted">(×${e.n})</span>` : ""} <span class="muted" style="font-size:11px">${new Date(e.at).toLocaleTimeString()}</span>` }));
  const shown = items.filter((i) => !hidden.includes(i.key));
  box.innerHTML = shown.map((i, n) => `<div class="alert ${i.cls}" role="alert" data-alert="${n}">
      <span class="alert-icon">${i.cls === "warn" ? "⚠" : "⛔"}</span><div class="grow">${i.html}</div>
      ${(i.actions || []).map(([label, act]) => `<button class="small ${act === "reconnect" ? "" : "ghost"}" data-act="${act}">${label}</button>`).join("")}
      ${i.sticky ? "" : `<button class="ghost small alert-x" title="${i.err ? "Close" : "Hide until next time"}">✕</button>`}</div>`).join("");
  const dismiss = (i) => {
    clearTimeout(alertTimers.get(i.key));
    alertTimers.delete(i.key);
    if (i.err) { const at = errorsList.findIndex((e) => e.id === i.err); if (at >= 0) errorsList.splice(at, 1); }
    else sessionStorage.setItem("pixelstudios-hidden-alerts", JSON.stringify([...new Set([...hiddenAlerts(), i.key])]));
    renderAlerts();
  };
  const later = (i, el, sec) => {
    clearTimeout(alertTimers.get(i.key));
    alertTimers.set(i.key, setTimeout(() => {
      const now = $(`[data-key="${CSS.escape(i.key)}"]`, box);
      if (now) { now.classList.add("leaving"); setTimeout(() => dismiss(i), 400); } else dismiss(i);
    }, sec * 1000));
  };
  $$("[data-alert]", box).forEach((el) => {
    const i = shown[Number(el.dataset.alert)];
    el.dataset.key = i.key;
    $$("[data-act]", el).forEach((b) => b.onclick = () => b.dataset.act === "reload" ? location.reload() : b.dataset.act === "reconnect" ? reconnect(i.pl, i.acc) : checkConnections());
    $(".alert-x", el)?.addEventListener("click", () => dismiss(i));
    if (i.sticky) return;
    if (!alertTimers.has(i.key)) later(i, el, ALERT_SECONDS);
    el.addEventListener("mouseenter", () => { clearTimeout(alertTimers.get(i.key)); alertTimers.set(i.key, 0); });
    el.addEventListener("mouseleave", () => later(i, el, 3));
  });
}

// keep "waiting for N min" current on an open video
setInterval(() => {
  if (view.reelId && !typing() && S.reels.some((r) => r.id === view.reelId && r.clips.some((c) => c.status === "waiting"))) render();
}, 60000);

// ------------------------------------------------------------ Rich text (fonts) for Idea Board notes
// Notes are kept as a small, filtered piece of HTML (html) plus a plain copy (text) for search, scripts and agents.
const FONTS = {
  "": ["Default", ""],
  sans: ["Sans-serif", '-apple-system, "Helvetica Neue", Arial, sans-serif'],
  serif: ["Serif", 'Georgia, "Times New Roman", serif'],
  typewriter: ["Typewriter", '"American Typewriter", "Courier New", monospace'],
  mono: ["Monospace", 'Menlo, Monaco, "Courier New", monospace'],
  handwriting: ["Handwriting", '"Bradley Hand", "Segoe Print", "Comic Sans MS", cursive'],
  marker: ["Marker", '"Marker Felt", "Chalkboard SE", fantasy'],
  display: ["Display", 'Futura, "Avenir Next Condensed", "Trebuchet MS", sans-serif'],
  rounded: ["Rounded", 'ui-rounded, "SF Pro Rounded", "Arial Rounded MT Bold", sans-serif'],
  elegant: ["Elegant", 'Didot, "Bodoni 72", "Palatino", serif'],
};
const SIZES = [["", "Size"], ["2", "Small"], ["3", "Normal"], ["5", "Large"], ["6", "Huge"], ["7", "Giant"]];   // an array: keeps this order
const ALLOWED_TAGS = new Set(["B", "STRONG", "I", "EM", "U", "S", "STRIKE", "SPAN", "BR", "DIV", "P", "UL", "OL", "LI", "A", "H1", "H2", "H3", "BLOCKQUOTE"]);
const ALLOWED_STYLE = ["font-family", "font-size", "color", "background-color", "font-weight", "font-style", "text-decoration", "text-decoration-line", "text-align"];

/** Keep only harmless tags and styles; anything else (scripts, event handlers, other links) is dropped. */
function cleanHtml(html) {
  const tpl = document.createElement("template");
  tpl.innerHTML = html || "";
  const walk = (node) => {
    [...node.childNodes].forEach((n) => {
      if (n.nodeType === Node.TEXT_NODE) return;
      if (n.nodeType !== Node.ELEMENT_NODE) { n.remove(); return; }
      let el = n;
      if (el.tagName === "FONT") {   // old-style <font face color size> → <span style>
        const span = document.createElement("span");
        if (el.getAttribute("face")) span.style.fontFamily = el.getAttribute("face");
        if (el.getAttribute("color")) span.style.color = el.getAttribute("color");
        const sz = { 1: "x-small", 2: "small", 3: "medium", 4: "large", 5: "x-large", 6: "xx-large", 7: "xxx-large" }[el.getAttribute("size")];
        if (sz) span.style.fontSize = sz;
        span.append(...el.childNodes);
        el.replaceWith(span);
        el = span;
      }
      if (!ALLOWED_TAGS.has(el.tagName)) {
        if (["SCRIPT", "STYLE", "IFRAME", "OBJECT", "EMBED", "IMG", "VIDEO", "AUDIO", "SVG", "MATH", "TEMPLATE"].includes(el.tagName)) { el.remove(); return; }
        const kids = [...el.childNodes];
        el.replaceWith(...kids);
        kids.forEach((k) => k.parentNode && walk(k.parentNode));
        return;
      }
      const style = ALLOWED_STYLE.map((p) => [p, el.style.getPropertyValue(p)]).filter(([, v]) => v && !/url\(|expression/i.test(v));
      const href = el.tagName === "A" ? el.getAttribute("href") : null;
      [...el.attributes].forEach((a) => el.removeAttribute(a.name));
      style.forEach(([p, v]) => el.style.setProperty(p, v));
      if (href && /^https?:\/\//i.test(href)) { el.setAttribute("href", href); el.setAttribute("target", "_blank"); el.setAttribute("rel", "noopener"); }
      walk(el);
    });
  };
  walk(tpl.content);
  return tpl.innerHTML;
}

function richEditor(id, html, placeholder) {
  return `<div class="rich" data-rich="${id}">
    <div class="rich-bar">
      <select data-cmd="font" title="Font (with nothing selected: the whole note)">${Object.entries(FONTS).map(([k, [l, stack]]) => `<option value="${k}" style="font-family:${esc(stack)}">${l}</option>`).join("")}</select>
      <select data-cmd="size" title="Size (with nothing selected: the whole note)">${SIZES.map(([k, l]) => `<option value="${k}">${l}</option>`).join("")}</select>
      <button type="button" data-cmd="bold" title="Bold (⌘B)"><b>B</b></button>
      <button type="button" data-cmd="italic" title="Italic (⌘I)"><i>I</i></button>
      <button type="button" data-cmd="underline" title="Underline (⌘U)"><u>U</u></button>
      <button type="button" data-cmd="strikeThrough" title="Strike through"><s>S</s></button>
      <label class="rich-color" title="Text colour">A<input type="color" data-cmd="foreColor" value="#ff6b6b"></label>
      <label class="rich-color hl" title="Highlight">ab<input type="color" data-cmd="hiliteColor" value="${getComputedStyle(document.documentElement).getPropertyValue("--mark").trim() || "#ffe58a"}"></label>
      <button type="button" data-cmd="insertUnorderedList" title="Bulleted list">•</button>
      <button type="button" data-cmd="insertOrderedList" title="Numbered list">1.</button>
      <button type="button" data-cmd="link" title="Link the selected words">🔗</button>
      <button type="button" data-cmd="removeFormat" title="Clear formatting from the selection">Tx</button>
    </div>
    <div class="rich-text idea-text" contenteditable="true" id="${id}" data-placeholder="${esc(placeholder)}">${cleanHtml(html)}</div>
  </div>`;
}

/** Wire a rich editor's toolbar. onChange(html, text) runs after every change. */
function wireRich(id, onChange) {
  const ed = document.getElementById(id), box = ed.closest(".rich");
  const changed = () => onChange?.(cleanHtml(ed.innerHTML), ed.innerText.trim());
  const run = (cmd, value) => {
    ed.focus();
    document.execCommand("styleWithCSS", false, true);
    const sel = getSelection();
    const whole = ["fontName", "fontSize"].includes(cmd) && (!sel.rangeCount || sel.isCollapsed || !ed.contains(sel.anchorNode));
    if (whole) { const r = document.createRange(); r.selectNodeContents(ed); sel.removeAllRanges(); sel.addRange(r); }
    document.execCommand(cmd, false, value);
    if (whole) sel.collapseToEnd();
    changed();
  };
  $$("[data-cmd]", box).forEach((c) => {
    c.addEventListener("mousedown", (e) => { if (c.tagName === "BUTTON") e.preventDefault(); });   // keep the selection
    const cmd = c.dataset.cmd;
    if (cmd === "font") c.onchange = () => { run("fontName", FONTS[c.value]?.[1] || "inherit"); c.value = ""; };
    else if (cmd === "size") c.onchange = () => { if (c.value) run("fontSize", c.value); c.value = ""; };
    else if (cmd === "foreColor" || cmd === "hiliteColor") c.oninput = () => run(cmd, c.value);
    else if (cmd === "link") c.onclick = () => {
      if (getSelection().isCollapsed) return toast("Select the words to link first.");
      const url = prompt("Link to (https://…)");
      if (url && /^https?:\/\//i.test(url.trim())) run("createLink", url.trim());
      else if (url) toast("Links must start with https://");
    };
    else c.onclick = () => run(cmd);
  });
  ed.addEventListener("input", changed);
  ed.addEventListener("paste", (e) => {
    if (e.clipboardData?.files?.length) return;   // pictures: handled by the Idea Board
    e.preventDefault();                           // paste words without the source's formatting
    document.execCommand("insertText", false, e.clipboardData.getData("text/plain"));
  });
  return ed;
}

const noteHtml = (i) => i.html ? cleanHtml(i.html) : linkify(i.text || "");
// The list has a short plain preview of each note; the full note (with its fonts) is fetched on "Show all".
let ideaHits = null;   // {q, ids}: server search over the full notes
function ideaNote(i) {
  const full = IDEAS_FULL.get(i.id);
  if (full) return `<div class="idea-text ${full.html ? "formatted" : ""}">${noteHtml(full)}</div>`;
  if (!i.text && !i.more) return "";
  return `<div class="idea-text">${linkify(i.text || "")}${i.more ? `… <a href="#" class="i-more">Show all</a>` : ""}</div>`;
}
const plainToHtml = (t) => linkify(t || "").replace(/\n/g, "<br>");

// ------------------------------------------------------------ Concepts → User's instructions
// The owner's own rules for AI agents (Claude or others) connected to the studio: how they should write scripts, set up
// projects and make videos. Cards, grouped by topic, each turned on or off; agents read the ones that are on from
// user-data/work/user-instructions.md (kept up to date by the studio).
const UI_GROUPS = ["Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other"];
const UI_GROUP_ICON = { "Language & voice": "🗣", "Tools & models": "🧰", "Pictures & media": "🖼", "Scripts & style": "✍️", "Projects & videos": "🎬", "Posting & safety": "🛡", Other: "📌" };
const UI_COLOR = { "Language & voice": "#6aa8ff", "Tools & models": "#4fbf7a", "Pictures & media": "#e0a33a", "Scripts & style": "#d6609a", "Projects & videos": "#9b7ae0", "Posting & safety": "#e5604f", Other: "#8a93a3" };
const uiTopics = () => S.instruction_topics || UI_GROUPS;   // the built-in topics, then your own
const UI_OPEN = new Set();   // topics opened this visit (each starts closed)
const UI_FILTERS = { all: ["All", () => true], on: ["On", (x) => x.enabled], off: ["Off", (x) => !x.enabled] };
const UI_SORTS = { group: ["By topic", () => 0], newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")], changed: ["Recently changed", (a, b) => (b.updated || "").localeCompare(a.updated || "")] };
// ＋ From samples: generic instructions (agents/sample-user-instructions.md) to start from; the ones ticked become your own cards (on).
async function samplesDialog() {
  const d = await call("GET", "instructions/samples").catch(() => null);
  if (!d) return;
  const groups = [...new Set(d.samples.map((x) => x.group))];
  modal(`<h2>Sample instructions</h2><div class="muted" style="font-size:13px;margin-bottom:10px">Instructions that have worked well for others. Tick the ones you want: they're added as your own cards (on), to change as you like. Ones you already have are marked.</div>
    <div class="smp-list">${groups.map((g) => `<div class="smp-group"><div class="smp-gh">${UI_GROUP_ICON[g] || "📁"} ${esc(g)}</div>${d.samples.map((x, i) => x.group !== g ? "" : `<label class="smp-item ${x.have ? "have" : ""}"><input type="checkbox" value="${i}" ${x.have ? "disabled" : ""}><span><b>${esc(x.title)}</b>${x.have ? ` <span class="badge ready">you have it</span>` : ""}<span class="muted">${esc(x.text)}</span></span></label>`).join("")}</div>`).join("")}</div>
    <div class="row between" style="margin-top:12px"><span class="muted smp-n" style="font-size:12px"></span><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add the ticked ones</button></span></div>`,
  async () => {
    const picks = $$("#modal-body .smp-item input:checked").map((x) => d.samples[Number(x.value)]);
    for (const x of picks) await call("POST", "instructions", { title: x.title, text: x.text, group: x.group, enabled: true, by: "sample" }).catch(() => {});
    if (picks.length) toast(`Added ${picks.length} instruction${picks.length === 1 ? "" : "s"}`);
    return true;
  });
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide"); root.dataset.nodirty = "";
  m.addEventListener("close", () => m.classList.toggle("wide", false), { once: true });
  const count = () => { $(".smp-n", root).textContent = `${$$(".smp-item input:checked", root).length} ticked`; };
  root.addEventListener("change", count); count();
}
function renderInstructions() {
  const all = (S.instructions || []).filter((x) => !x.project), on = all.filter((x) => x.enabled).length;   // a project's own are on its page
  const ctl = cardControls("instructions", UI_SORTS, UI_FILTERS, all, (x) => `${x.title} ${x.text} ${x.group} ${x.by}`);
  const card = (x) => `<div class="scard icard ui-card ${x.enabled ? "" : "off"}" data-ui="${esc(x.id)}" tabindex="0" role="button" style="border-top:4px solid ${UI_COLOR[x.group] || "var(--accent)"}">
      <span class="icard-head"><span class="scard-title" style="padding:0">${esc(x.title)}</span>
        <span class="row" style="gap:4px;flex:none"><button type="button" class="ui-switch" role="switch" aria-checked="${!!x.enabled}" data-tip="${x.enabled ? "On: agents follow it. Click to turn it off" : "Off: agents ignore it. Click to turn it on"}" aria-label="${x.enabled ? "Turn off" : "Turn on"}"><i></i></button>
          ${kebab([["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["del", "🗑 Delete", "danger"]])}</span></span>
      <span class="scard-text">${esc(short(x.text, 260))}</span>
      <span class="scard-sub">${x.enabled ? "✅ on" : "⏸ off"} · ${x.by && x.by !== "you" ? `suggested by ${esc(x.by)} · ` : ""}${esc(fmtDate(x.updated || x.created))}</span></div>`;
  const searching = ctl.searching || (prefs.instructionsfilter && prefs.instructionsfilter !== "all");
  const groups = uiTopics().map((g) => [g, ctl.list.filter((x) => (x.group || "Other") === g)]).filter(([g, xs]) => xs.length || (!searching && !UI_GROUPS.includes(g)));   // your own topics show even while empty
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><div class="row" style="gap:6px"><h2>🧭 User's instructions</h2>${help("Your own instructions for AI agents (Claude and others) connected to the studio: how you like scripts written, projects set up and videos made. Turn a card on to make agents follow it, off to set it aside. Agents read the ones that are on from user-data/work/user-instructions.md, before the agents guide's defaults (agents/main.md) (never above its safety rules).")}</div>
        <span class="row" style="gap:8px"><span class="muted">${on} of ${all.length} on</span>${guideLink("help-agents", "How agents use them")}
          <button type="button" class="ghost icon-btn" id="ui-topic" data-tip="New topic (a folder for instructions)" aria-label="New topic">${ICON.folderPlus}</button>
          <button type="button" class="ghost small" id="ui-samples" data-tip="Pick from sample instructions that have worked well, as a starting point">＋ From samples</button>
          <button type="button" class="icon-only" id="ui-new" data-tip="New instruction" aria-label="New instruction">＋</button></span></div>
      <div class="muted" style="font-size:13px;margin-top:4px">User's custom agent instructions: extra rules of your own, so an agent makes scripts and projects the way you like them. ${all.length ? "" : "Press ＋ to write the first one."}</div>
    </div>
    ${all.length ? ctl.html + (ctl.list.length ? (prefs.instructionssort === "group" || !prefs.instructionssort
      ? groups.map(([g, xs]) => `<details class="ib-group ui-topic" data-topic="${esc(g)}" ${UI_OPEN.has(g) || (ctl.searching && xs.length) ? "open" : ""}><summary>${UI_GROUP_ICON[g] || "📁"} ${esc(g)}<span class="ep-hint">${xs.length ? `${xs.filter((x) => x.enabled).length} of ${xs.length} on` : "empty"}</span>
          ${UI_GROUPS.includes(g) ? "" : `<span class="folder-acts ui-topic-acts"><button type="button" class="mini-btn" data-topic-add data-tip="New instruction in this topic" aria-label="New instruction here">＋</button><button type="button" class="mini-btn" data-topic-rename data-tip="Rename topic" aria-label="Rename topic">${ICON.pen}</button><button type="button" class="mini-btn" data-topic-remove data-tip="Remove topic (its instructions move to Other)" aria-label="Remove topic">${ICON.cross}</button></span>`}</summary>
          <div class="card-grid script-grid">${xs.map(card).join("") || `<div class="empty" style="grid-column:1/-1">No instructions here yet: press ＋ on this topic, or pick it when you write one.</div>`}</div></details>`).join("")
      : `<div class="card-grid script-grid">${ctl.list.map(card).join("")}</div>`) : `<div class="empty">Nothing matches.</div>`)
      : `<div class="empty">No instructions yet. Press <b>＋</b> to write one, for example “Write narration in Hinglish”.</div>`}`;
  ctl.wire(renderInstructions);
  pageTabs();
  $("#ui-new").onclick = () => instructionDialog(null);
  $("#ui-samples").onclick = samplesDialog;
  $("#ui-topic").onclick = () => topicDialog();
  $$(".ui-topic").forEach((d) => d.addEventListener("toggle", () => { if (d.open) UI_OPEN.add(d.dataset.topic); else UI_OPEN.delete(d.dataset.topic); }));
  $$("[data-topic-add], [data-topic-rename], [data-topic-remove]").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();   // don't open or close the topic
    const t = b.closest(".ui-topic").dataset.topic;
    if (b.hasAttribute("data-topic-add")) instructionDialog(null, t);
    else if (b.hasAttribute("data-topic-rename")) topicDialog(t);
    else {
      const n = all.filter((x) => x.group === t).length;
      if (n && !confirm(`Remove the topic “${t}”? Its ${n} instruction${n === 1 ? "" : "s"} move to Other; nothing is deleted.`)) return;
      act(`Removed the topic “${t}”`, () => call("POST", "instructions/topics/remove", { name: t })).catch(() => {});
    }
  });
  $$(".ui-card").forEach((el) => {
    const x = all.find((y) => y.id === el.dataset.ui);
    el.onclick = (e) => { if (!e.target.closest(".kebab, .ui-switch")) instructionDialog(x); };
    el.onkeydown = (e) => { if (e.target === el && e.key === "Enter") instructionDialog(x); };
    $(".ui-switch", el).onclick = (e) => { e.stopPropagation();
      editStep(`Turned ${x.enabled ? "off" : "on"} “${short(x.title, 40)}”`, `instructions/${x.id}`, { enabled: !x.enabled }, { enabled: !!x.enabled }, "/instructions", false).catch(() => {}); };
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") instructionDialog(x);
      if (e.detail === "dup") act(`Copied “${short(x.title, 40)}”`, () => call("POST", "instructions", { title: x.title + " (copy)", text: x.text, group: x.group, enabled: false })).catch(() => {});
      if (e.detail === "del" && confirm(`Delete “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `instructions/${x.id}`).then(() => toast("Deleted")).catch(() => {});
    });
  });
}
// Components → Audio (a project's page): the sounds from Catalog → Audios this project uses (music, effects,
// voiceovers), to listen to here; Default settings → Sound offers them first for its music in turn. Agents see them too.
function projectAudios(p) {
  const list = (p.audios || []).map((id) => (S.audio || []).find((a) => a.id === id)).filter(Boolean);
  return `<div id="proj-auds"><div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small pa-add" data-tip="Add one of your sounds (Catalog → Audios) to this project">＋ From your audio</button>
      <span class="muted" style="font-size:12px">Sounds this project uses. Default settings → Sound lists them first.</span></div>
    ${list.length ? `<div class="pa-list">${list.map((a) => { const [ic, kn] = audKind(a); return `<div class="pa-row" data-aud="${esc(a.id)}"><button type="button" class="ghost small icon-only pa-play" aria-label="Play" data-tip="Play">▶</button>
      <span class="grow"><b>${esc(a.name)}</b> <span class="muted" style="font-size:12px">${ic} ${kn} · ${secs(a.duration)} s${a.license ? ` · ${esc(ovLicence(a))}` : ""}</span></span>
      <button type="button" class="mini-btn pa-del" aria-label="Take it off this project" data-tip="Take it off this project (it stays in Catalog → Audios)">${ICON.cross}</button></div>`; }).join("")}</div>`
      : `<div class="empty" style="margin-top:8px">No sounds yet: press ＋ From your audio.</div>`}</div>`;
}
let paPlaying = null;
function wireProjectAudios(p) {
  const box = $("#proj-auds");
  if (!box) return;
  const save = (ids, what) => editStep(what, "projects", { id: p.id, audios: ids }, { id: p.id, audios: p.audios || [] }, location.pathname, false).catch(() => {});
  $(".pa-add", box).onclick = async () => {
    const id = await pickAudio({ title: `Add a sound to ${p.name}` });
    if (!id || (p.audios || []).includes(id)) return;
    KEEP_OPEN.add("pj-auds");
    save([...(p.audios || []), id], `Added a sound to “${p.name}”`);
  };
  $$(".pa-row", box).forEach((row) => {
    const a = (S.audio || []).find((x) => x.id === row.dataset.aud);
    $(".pa-del", row).onclick = () => { KEEP_OPEN.add("pj-auds"); save((p.audios || []).filter((x) => x !== a.id), `Took “${a.name}” off “${p.name}”`); };
    $(".pa-play", row).onclick = (e) => {
      const b = e.currentTarget;
      if (paPlaying?.dataset.id === a.id && !paPlaying.paused) { paPlaying.pause(); b.textContent = "▶"; return; }
      dropAudio(paPlaying);
      paPlaying = new Audio("/" + a.url.split("/").map(encodeURIComponent).join("/")); paPlaying.dataset.id = a.id;
      $$(".pa-play", box).forEach((x) => { x.textContent = "▶"; }); b.textContent = "⏸";
      paPlaying.onended = () => { b.textContent = "▶"; };
      paPlaying.play().catch(() => toast("Couldn't play it"));
    };
  });
}
// A project's own user instructions (its page → User instructions): like Concepts → User's instructions, for this
// project only. Agents read them with yours (user-data/work/project-instructions/<id>.md beside user-instructions.md).
function projectInstructions(p) {
  const mine = (S.instructions || []).filter((x) => x.project === p.id), on = mine.filter((x) => x.enabled).length;
  const card = (x) => `<div class="scard icard ui-card ${x.enabled ? "" : "off"}" data-pui="${esc(x.id)}" tabindex="0" role="button" style="border-top:4px solid ${UI_COLOR[x.group] || "var(--accent)"}">
      <span class="icard-head"><span class="scard-title" style="padding:0">${esc(x.title)}</span>
        <button type="button" class="ui-switch" role="switch" aria-checked="${!!x.enabled}" data-tip="${x.enabled ? "On: agents follow it for this project. Click to turn it off" : "Off. Click to turn it on"}" aria-label="On or off"></button></span>
      <span class="scard-text">${esc(short(x.text, 260))}</span>
      <span class="scard-sub">${x.enabled ? "✅ on" : "⏸ off"} · ${esc(x.group || "Other")}${x.by && x.by !== "you" ? ` · suggested by ${esc(x.by)}` : ""}</span></div>`;
  return `<div class="row between"><div class="row" style="gap:6px"><h3>User instructions for this project</h3>${help("Rules for AI agents that apply to this project only, on top of your own (Concepts → User's instructions). Where the two differ, this project's rule wins for this project. Agents read them from user-data/work/project-instructions/<project id>.md, next to user-instructions.md.")}</div>
      <span class="row" style="gap:8px"><span class="muted" style="font-size:12px">${on} of ${mine.length} on</span><a href="${addr("instructions")}" class="small pui-all">Your own instructions ↗</a><button type="button" class="icon-only pui-new" data-tip="New instruction for this project" aria-label="New instruction">＋</button></span></div>
    <div class="muted" style="font-size:13px;margin-top:4px">For example “Narration in English only for this project”, “Always use the Presenter template”, or “Kids audience: no scary images”.</div>
    ${mine.length ? `<div class="card-grid script-grid" style="margin-top:10px">${mine.map(card).join("")}</div>` : `<div class="empty">None yet: press <b>＋</b> to write one.</div>`}`;
}
function wireProjectInstructions(p) {
  const pane = $("#proj-ui");
  if (!pane) return;
  $(".pui-new", pane).onclick = () => instructionDialog(null, "", p.id);
  $(".pui-all", pane).onclick = (e) => { e.preventDefault(); go("instructions"); };
  $$("[data-pui]", pane).forEach((el) => {
    const x = (S.instructions || []).find((y) => y.id === el.dataset.pui);
    el.onclick = (e) => { if (!e.target.closest(".ui-switch")) instructionDialog(x); };
    el.onkeydown = (e) => { if (e.target === el && e.key === "Enter") instructionDialog(x); };
    $(".ui-switch", el).onclick = (e) => { e.stopPropagation();
      editStep(`Turned ${x.enabled ? "off" : "on"} “${short(x.title, 40)}”`, `instructions/${x.id}`, { enabled: !x.enabled }, { enabled: !!x.enabled }, location.pathname, false).catch(() => {}); };
  });
}
// A topic of your own (a folder for instructions): new, or renamed (its instructions follow).
function topicDialog(old = "") {
  modal(`<h2>${old ? "Rename topic" : "New topic"}</h2>
    <div class="muted">Topics group your instructions, like folders, for example “Mythology videos” or “Thumbnails”.</div>
    <label>Name</label><input name="name" required maxlength="40" value="${esc(old)}" autofocus>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${old ? "Rename" : "Make topic"}</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim();
    if (!name || name === old) return;
    const d = old ? await act(`Renamed the topic “${old}” to “${name}”`, () => call("POST", "instructions/topics/rename", { from: old, to: name })).catch(() => null)
      : await act(`Made the topic “${name}”`, () => call("POST", "instructions/topics", { name })).catch(() => null);
    if (!d) return false;
    UI_OPEN.add(name);
  });
}
function instructionDialog(x, topic = "", project = "") {
  project = x?.project || project;
  modal(`<h2>${x ? "Edit instruction" : "New instruction"}${project ? ` <span class="muted" style="font-size:14px;font-weight:500">for ${esc(S.projects.find((p) => p.id === project)?.name || "this project")}</span>` : ""}</h2>
    <div class="muted" style="font-size:12px">Say it the way you'd tell a person: what to do, or what never to do. One rule per card is easiest to turn on and off.</div>
    <label>Title</label><input name="title" required maxlength="100" value="${esc(x?.title || "")}" placeholder="e.g. Hinglish narration by default">
    <label>Instruction</label><textarea name="text" rows="6" required maxlength="4000" placeholder="e.g. Write narration in Hinglish unless the project says otherwise: Hindi words in Devanagari, English words in English letters.">${esc(x?.text || "")}</textarea>
    <div class="row" style="gap:10px;align-items:flex-end;flex-wrap:wrap">
      <div><label>Topic</label><select name="group">${uiTopics().map((g) => `<option ${g === (x?.group || topic || "Other") ? "selected" : ""}>${esc(g)}</option>`).join("")}<option value="__new">＋ New topic…</option></select>
        <input name="group_new" maxlength="40" placeholder="Name of the new topic" hidden style="margin-top:4px"></div>
      <label class="check" style="margin:0 0 6px"><input type="checkbox" name="enabled" ${!x || x.enabled ? "checked" : ""}> On (agents follow it)</label></div>
    <div class="row" style="margin-top:16px;justify-content:space-between"><span>${x ? `<button type="button" class="danger" id="ui-del">Delete</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add"}</button></span></div>`,
  async (fd) => {
    let group = String(fd.get("group"));
    if (group === "__new") {   // a new topic, made first
      group = String(fd.get("group_new") || "").trim();
      if (!group) { toast("Name the new topic."); return false; }
      if (!uiTopics().includes(group) && !(await call("POST", "instructions/topics", { name: group }).catch(() => null))) return false;
    }
    const body = { title: String(fd.get("title") || "").trim(), text: String(fd.get("text") || "").trim(), group, enabled: fd.get("enabled") === "on", ...(project ? { project } : {}) };
    const d = x ? await editStep(`Edited “${short(body.title, 40)}”`, `instructions/${x.id}`, body, { title: x.title, text: x.text, group: x.group, enabled: !!x.enabled }, project ? location.pathname : "/instructions", false).catch(() => null)
      : await act(`Added the instruction “${short(body.title, 40)}”`, () => call("POST", "instructions", body)).catch(() => null);
    if (!d) return false;
  });
  const gsel = $("#modal-body [name=group]"), gnew = $("#modal-body [name=group_new]");
  gsel.onchange = () => { gnew.hidden = gsel.value !== "__new"; gnew.required = !gnew.hidden; if (!gnew.hidden) gnew.focus(); };
  $("#ui-del")?.addEventListener("click", () => { if (confirm(`Delete “${x.title}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `instructions/${x.id}`).then(() => { $("#modal").close(); toast("Deleted"); }).catch(() => {}); });
}

// ------------------------------------------------------------ Idea Board
const IDEA_COLORS = ["", "#d6609a", "#e5604f", "#e0a33a", "#4fbf7a", "#6aa8ff", "#9b7ae0"];
const ideaDraft = { title: "", text: "", html: "", color: "", project: "", files: [] };   // the "new idea" box survives re-renders
const IDEA_FILTERS = {
  all: ["All", () => true], pinned: ["Pinned", (i) => i.pinned], pictures: ["With pictures", (i) => (i.images || []).length > 0],
  videos: ["Made into videos", (i) => (i.videos || []).length > 0], open: ["Not used yet", (i) => !(i.videos || []).length],
};
const IDEA_SORTS = {
  changed: ["Recently changed", (a, b) => (b.updated || "").localeCompare(a.updated || "")],
  newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  oldest: ["Oldest first", (a, b) => (a.created || "").localeCompare(b.created || "")],
  title: ["Title A–Z", (a, b) => (a.title || a.text || "").localeCompare(b.title || b.text || "")],
};
const linkify = (t) => esc(t).replace(/https?:\/\/[^\s<]+/g, (u) => `<a href="${u}" target="_blank" rel="noopener">${u}</a>`);
const imgUrl = (f) => "/user-data/" + f.split("/").map(encodeURIComponent).join("/");

function colorPicker(name, current) {
  return `<span class="swatches">${IDEA_COLORS.map((c) => `<label title="${c || "no colour"}"><input type="radio" name="${name}" value="${c}" ${c === (current || "") ? "checked" : ""}>
    <span class="swatch" style="background:${c || "transparent"}">${c ? "" : "∅"}</span></label>`).join("")}</span>`;
}

// A project picker: a button and a menu with the projects outside folders first, then one group per folder (closed
// until you open it), like the left menu. A hidden <select> holds the value, so code reads .value and hears "change".
function projectSelect(id, current, blank = "No project", attrs = "") {
  const cur = S.projects.find((p) => p.id === current);
  const item = (p) => `<button type="button" class="pp-item ${p.id === current ? "on" : ""}" data-v="${esc(p.id)}">${avatar(p, 16)} ${esc(p.name)}</button>`;
  const folders = projectFolders().map((f) => {
    const inside = S.projects.filter((p) => folderOf(p) === f);
    return inside.length ? `<details class="size-grp"><summary>📁 ${esc(folderLabel(f))}<span class="size-n">${inside.length}</span></summary>${inside.map(item).join("")}</details>` : "";
  }).join("");
  return `<span class="pp-wrap"><select ${id ? `id="${id}"` : ""} ${attrs} hidden><option value="">${esc(blank)}</option>${S.projects.map((p) => `<option value="${esc(p.id)}" ${p.id === current ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</select>
    <button type="button" class="ghost size-btn pp-btn" aria-haspopup="true" aria-expanded="false">${cur ? avatar(cur, 16) : ""}<span class="pp-cur">${esc(cur ? cur.name : blank)}</span><span class="size-caret">▾</span></button>
    <div class="size-menu pp-menu" hidden><button type="button" class="pp-item ${current ? "" : "on"}" data-v="">${esc(blank)}</button>
      ${S.projects.filter((p) => !folderOf(p)).map(item).join("")}${folders}</div></span>`;
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest(".pp-btn"), inMenu = e.target.closest(".pp-menu");
  $$(".pp-menu").forEach((m) => { if (m !== btn?.nextElementSibling && m !== inMenu) { m.hidden = true; m.previousElementSibling?.setAttribute("aria-expanded", "false"); } });
  if (btn) { const m = btn.nextElementSibling; m.hidden = !m.hidden; btn.setAttribute("aria-expanded", String(!m.hidden)); return; }
  const it = e.target.closest(".pp-item");
  if (!it) return;
  const w = it.closest(".pp-wrap"), sel = $("select", w), p = S.projects.find((x) => x.id === it.dataset.v);
  sel.value = it.dataset.v;
  const b = $(".pp-btn", w);
  b.innerHTML = `${p ? avatar(p, 16) : ""}<span class="pp-cur">${esc(p ? p.name : sel.options[0].textContent)}</span><span class="size-caret">▾</span>`;
  $$(".pp-item", w).forEach((x) => x.classList.toggle("on", x === it));
  it.closest(".pp-menu").hidden = true; b.setAttribute("aria-expanded", "false");
  sel.dispatchEvent(new Event("change", { bubbles: true }));
});

async function uploadIdeaPictures(id, files) {
  let idea = null;
  for (const f of files) {
    toast(`Adding ${f.name}…`);
    idea = await call("POST", `ideas/${id}/images`, f, { "X-Filename": encodeURIComponent(f.name) }).catch(() => idea);
  }
  return idea;
}

function renderIdeas() {
  const ideas = S.ideas || [];
  const q = (SEARCH.ideas || "").trim().toLowerCase();
  if (q && ideaHits?.q !== q && !loading.has("find" + q)) {   // the full notes are searched on the server, then shown again
    loading.add("find" + q);
    fetch("/api/ideas?q=" + encodeURIComponent(q)).then((r) => r.json()).then((d) => { ideaHits = { q, ids: d.ids || [] }; })
      .catch(() => {}).finally(() => { loading.delete("find" + q); if ((SEARCH.ideas || "").trim().toLowerCase() === q && view.page === "ideas" && !typing()) renderIdeas(); });
  }
  const textOf = (i) => `${i.title} ${i.text} ${(i.images || []).map((x) => x.caption).join(" ")}` + (ideaHits?.q === q && ideaHits.ids.includes(i.id) ? " " + q : "");
  const ctl = cardControls("ideas", IDEA_SORTS, IDEA_FILTERS, ideas, textOf);
  const shown = ctl.list.sort((a, b) => (b.pinned ? 1 : 0) - (a.pinned ? 1 : 0));   // pinned first, then the sort
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><div class="row" style="gap:6px"><h2>💡 Idea Board</h2>${help("Keep anything for later: a title, notes, links and pictures. Pin the important ones (they stay first), and turn one into a video when you're ready. Ideas are grouped by the project they're for; click one to open it.")}</div>
        <span class="row" style="gap:8px"><span class="muted">${ideas.length} idea${ideas.length === 1 ? "" : "s"}</span>
          <button type="button" class="icon-only" id="ni-open" data-tip="New idea" aria-label="New idea">＋</button></span></div>
    </div>
    <template id="ni-tpl">
      <div class="new-idea" id="new-idea">
        <input id="ni-title" placeholder="Title (optional)" value="${esc(ideaDraft.title)}">
        ${richEditor("ni-text", ideaDraft.html || plainToHtml(ideaDraft.text), "Write the idea… (you can paste or drop pictures here too)")}
        <div class="row" id="ni-pics">${ideaDraft.files.map((f, i) => `<span class="draft-pic"><img src="${f.url}" alt=""><button type="button" class="ghost small" data-unpick="${i}" title="Remove">✕</button></span>`).join("")}</div>
        <div class="row" style="margin-top:8px">
          ${colorPicker("ni-color", ideaDraft.color)}
          <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">＋ Add pictures…<input type="file" id="ni-file" accept="image/*,.heic,.heif" multiple hidden></label>
          ${projectSelect("ni-project", ideaDraft.project, "For any project")}
          <span class="grow"></span>
          <button type="button" id="ni-save" data-save>Save idea</button>
        </div>
      </div>
    </template>
    ${ideas.length ? ctl.html + (shown.length ? ideaGroups(shown, ctl.searching) : `<div class="empty">No ideas match.</div>`) : `<div class="empty">No ideas yet. Press <b>＋</b> to write the first one.</div>`}`;
  ctl.wire(renderIdeas);
  pageTabs();
  $("#ni-open").onclick = newIdeaDialog;
  if (newIdeaDialog.open) newIdeaDialog();   // pictures were added: draw the pop-up again
  foldCards();
  lazyMedia();
  wireIdeaList(ideas);
}
// ＋ New idea: the box in a pop-up. What you write is kept (ideaDraft) if you close it before saving.
function newIdeaDialog() {
  const m = $("#modal");
  modal(`<h2>✏️ New idea</h2>${$("#ni-tpl").innerHTML}<div class="row" style="margin-top:10px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  m.classList.add("wide"); newIdeaDialog.open = true;
  m.addEventListener("close", () => { m.classList.remove("wide"); newIdeaDialog.open = false; }, { once: true });
  const box = $("#modal-body #new-idea");
  $("#ni-title").oninput = (e) => ideaDraft.title = e.target.value;
  wireRich("ni-text", (html, text) => { ideaDraft.html = html; ideaDraft.text = text; });
  $$('input[name="ni-color"]').forEach((r) => r.onchange = () => ideaDraft.color = r.value);
  $("#ni-project").onchange = (e) => ideaDraft.project = e.target.value;
  const addFiles = (files) => {
    const pics = [...files].filter((f) => f.type.startsWith("image/") || /\.(heic|heif)$/i.test(f.name));
    if (!pics.length) return;
    pics.forEach((f) => ideaDraft.files.push({ file: f, url: /\.(heic|heif)$/i.test(f.name) ? "" : URL.createObjectURL(f) }));
    renderIdeas();
  };
  $("#ni-file").onchange = (e) => addFiles(e.target.files);
  box.addEventListener("paste", (e) => { if (e.clipboardData?.files?.length) { e.preventDefault(); addFiles(e.clipboardData.files); } });
  box.addEventListener("dragover", (e) => { e.preventDefault(); box.classList.add("drop"); });
  box.addEventListener("dragleave", () => box.classList.remove("drop"));
  box.addEventListener("drop", (e) => { e.preventDefault(); box.classList.remove("drop"); addFiles(e.dataTransfer.files); });
  $$("#modal-body [data-unpick]").forEach((b) => b.onclick = () => { ideaDraft.files.splice(Number(b.dataset.unpick), 1); renderIdeas(); });
  $("#ni-save").onclick = async (e) => {
    const files = ideaDraft.files.map((x) => x.file);
    if (!ideaDraft.title.trim() && !ideaDraft.text.trim() && !files.length) return toast("Write something or add a picture first.");
    e.target.disabled = true;
    const idea = await call("POST", "ideas", { title: ideaDraft.title, text: ideaDraft.text, html: ideaDraft.html, color: ideaDraft.color,
      project_id: ideaDraft.project, expect_pictures: files.length > 0 }).catch(() => null);
    if (!idea) { e.target.disabled = false; return; }
    Object.assign(ideaDraft, { title: "", text: "", html: "", color: "", project: "", files: [] });
    m.close();
    if (files.length) await uploadIdeaPictures(idea.id, files);
    toast("Idea saved");
    renderIdeas();
  };
}
function wireIdeaList(ideas) {
  $$("[data-idea]").forEach((card) => {
    const idea = ideas.find((i) => i.id === card.dataset.idea);
    const open = async () => editIdea(ideaFull(idea.id, false) || await fetchFull("ideas", idea.id, IDEAS_FULL) || idea);
    card.onclick = (e) => { if (!e.target.closest("button, a, .kebab, [data-view]")) open(); };
    card.onkeydown = (e) => { if (e.target === card && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); open(); } };
    $(".i-pin", card).onclick = () => editStep(`${idea.pinned ? "Unpinned" : "Pinned"} the idea “${short(idea.title || idea.text)}”`, `ideas/${idea.id}`,
      { pinned: !idea.pinned }, { pinned: !!idea.pinned }).catch(() => {});
    card.addEventListener("kebab", (e) => {
      if (e.detail === "edit") open();
      if (e.detail === "video") ideaToVideo(idea);
      if (e.detail === "del" && confirm(`Delete this idea${idea.images?.length ? ` and its ${idea.images.length} picture(s)` : ""}? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `ideas/${idea.id}`);
    });
    $$("[data-view]", card).forEach((img) => img.onclick = () => viewPictures(idea, Number(img.dataset.view)));
  });
}

// Ideas grouped by the project they're for (in the left menu's order), each group a folder; ideas for any project last.
function ideaGroups(list, open = false) {
  const pidOf = (i) => projectOf(i.project_id) ? i.project_id : "";
  const groups = [...S.projects.map((p) => [p, list.filter((i) => pidOf(i) === p.id)]), [null, list.filter((i) => !pidOf(i))]].filter(([, xs]) => xs.length);
  return groups.map(([p, xs]) => `<details class="ib-group" id="idg-${esc(p ? p.id : "none")}" ${open ? "open" : ""}><summary>${p ? avatar(p, 20) : "💡"} ${esc(p ? p.name : "For any project")}<span class="ep-hint">${xs.length} idea${xs.length === 1 ? "" : "s"}${xs.some((i) => i.pinned) ? ` · ${xs.filter((i) => i.pinned).length} pinned` : ""}</span></summary>
    <div class="card-grid script-grid">${xs.map(ideaCard).join("")}</div></details>`).join("");
}
// An idea as a small card, like a script in AI Scripts: click it to open it; ☆ pins it; ⋮ for the rest.
function ideaCard(i) {
  const pics = i.images || [];
  const vids = (i.videos || []).map((id) => S.reels.find((r) => r.id === id)).filter(Boolean);
  return `<div class="scard icard" data-idea="${esc(i.id)}" tabindex="0" role="button" style="${i.color ? `border-top:4px solid ${esc(i.color)}` : ""}">
    <span class="icard-head"><span class="scard-title" style="padding:0">${esc(i.title) || `<span class="muted">Untitled</span>`}</span>
      <span class="row" style="gap:2px;flex:none"><button type="button" class="mini-btn i-pin ${i.pinned ? "pinned" : ""}" data-tip="${i.pinned ? "Unpin" : "Pin it: pinned ideas stay first"}" aria-label="${i.pinned ? "Unpin" : "Pin"}">${i.pinned ? "★" : "☆"}</button>
        ${kebab([["edit", "✎ Open"], ["video", "🎬 Make a video"], ["del", "🗑 Delete", "danger"]])}</span></span>
    ${pics.length ? `<span class="icard-pics">${pics.slice(0, 3).map((x, n) => `<img src="${imgUrl(x.file)}" alt="${esc(x.caption)}" data-view="${n}" loading="lazy">`).join("")}${pics.length > 3 ? `<span class="more" data-view="3">+${pics.length - 3}</span>` : ""}</span>` : ""}
    <span class="scard-text">${esc(short(i.text || "", 180))}</span>
    <span class="scard-sub">${vids.length ? `🎬 ${vids.length} video${vids.length === 1 ? "" : "s"} · ` : ""}${pics.length ? `🖼 ${pics.length} · ` : ""}${esc(fmtDate(i.updated || i.created))}</span></div>`;
}

function editIdea(idea) {
  const render = (i) => `
    <h2>Edit idea</h2>
    <label>Title</label><input name="title" value="${esc(i.title)}">
    <label>Notes</label>${richEditor("ei-text", i.html || plainToHtml(i.text), "Notes…")}
    <div class="row" style="margin-top:10px">${colorPicker("color", i.color)}
      <span class="grow"></span><label class="check" style="margin:0"><input type="checkbox" name="pinned" ${i.pinned ? "checked" : ""}> Pinned</label></div>
    <label>For project</label>${projectSelect("ei-project", i.project_id, "Any project")}
    <label>Pictures</label>
    <div class="ei-pics">${(i.images || []).map((x) => `<div class="ei-pic"><img src="${imgUrl(x.file)}" alt="">
      <input data-cap="${esc(x.id)}" value="${esc(x.caption)}" placeholder="Caption">
      <button type="button" class="danger small" data-rm="${esc(x.id)}">Remove</button></div>`).join("") || `<div class="muted" style="font-size:12px">No pictures.</div>`}</div>
    <label class="small" style="cursor:pointer;color:var(--accent)">＋ Add pictures…<input type="file" id="ei-file" accept="image/*,.heic,.heif" multiple hidden></label>
    <div class="row" style="margin-top:16px;justify-content:flex-end">
      <button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button></div>`;
  const note = { html: idea.html || "", text: idea.text || "" };
  const wire = () => {
    wireRich("ei-text", (html, text) => { note.html = html; note.text = text; });
    $$("[data-cap]").forEach((c) => c.onchange = () => editStep(`Changed a picture caption of “${short(idea.title)}”`, `ideas/${idea.id}/images/${c.dataset.cap}`,
      { caption: c.value }, { caption: (idea.images || []).find((x) => x.id === c.dataset.cap)?.caption || "" }, "/ideas").catch(() => {}));
    $$("[data-rm]").forEach((b) => b.onclick = async () => {
      if (!confirm("Remove this picture?")) return;
      const i = await call("DELETE", `ideas/${idea.id}/images/${b.dataset.rm}`).catch(() => null);
      if (i) { idea = i; refill(); }
    });
    $("#ei-file").onchange = async (e) => {
      const i = await uploadIdeaPictures(idea.id, [...e.target.files]);
      if (i) { idea = i; refill(); }
    };
  };
  const refill = () => {   // keep what was typed, show the new pictures
    const fd = new FormData($("#modal-body"));
    const kept = { ...idea, title: fd.get("title"), text: note.text, html: note.html || plainToHtml(note.text), color: fd.get("color") ?? idea.color, pinned: fd.get("pinned") === "on", project_id: $("#ei-project").value };
    $("#modal-body").innerHTML = render(kept);
    wire();
  };
  modal(render(idea), async (fd) => {
    const now = { title: fd.get("title"), text: note.text, html: note.html, color: fd.get("color") || "", pinned: fd.get("pinned") === "on", project_id: $("#ei-project").value };
    const was = { title: idea.title || "", text: idea.text || "", html: idea.html || "", color: idea.color || "", pinned: !!idea.pinned, project_id: idea.project_id || "" };
    const saved = await editStep(`Edited the idea “${short(now.title || now.text)}”`, `ideas/${idea.id}`, now, was, "/ideas", false).catch(() => null);
    if (!saved) return false;
    toast("Idea saved");
  });
  wire();
}

function viewPictures(idea, start) {
  const pics = idea.images || [];
  let n = Math.min(start, pics.length - 1);
  const show = () => {
    const x = pics[n];
    $("#modal-body").innerHTML = `
      <div class="row between"><h3>${esc(idea.title || "Idea")} <span class="muted" style="font-weight:400">${n + 1} / ${pics.length}</span></h3>
        <button value="cancel" class="ghost small">Close</button></div>
      <img src="${imgUrl(x.file)}" alt="" class="viewer">
      ${x.caption ? `<div class="muted" style="margin-top:6px">${esc(x.caption)}</div>` : ""}
      ${pics.length > 1 ? `<div class="row" style="justify-content:center;margin-top:8px"><button type="button" class="ghost small" id="pv-prev">← Previous</button><button type="button" class="ghost small" id="pv-next">Next →</button></div>` : ""}`;
    $("#pv-prev")?.addEventListener("click", () => { n = (n - 1 + pics.length) % pics.length; show(); });
    $("#pv-next")?.addEventListener("click", () => { n = (n + 1) % pics.length; show(); });
  };
  modal("", () => {});
  $("#modal").classList.add("wide");
  $("#modal").addEventListener("close", () => $("#modal").classList.remove("wide"), { once: true });
  show();
}

function ideaToVideo(idea) {
  modal(`
    <h2>Make a video from this idea</h2>
    <div class="muted">Creates a <b>script-only</b> video: its title is the idea's title and its script is the idea's notes. Nothing is generated until you press <b>Start making clips</b> on it.</div>
    <label>Project</label>${projectSelect("tv-project", idea.project_id || S.projects[0]?.id, "Choose a project…")}
    <label>Clip ideas, one per line (optional; you can add them later)</label>
    <textarea id="tv-prompts" rows="4"></textarea>
    <div class="row" style="margin-top:16px;justify-content:flex-end">
      <button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Create video</button></div>`, async () => {
    const pid = $("#tv-project").value;
    if (!pid) { toast("Choose a project."); return false; }
    const prompts = $("#tv-prompts").value.split("\n").map((x) => x.trim()).filter(Boolean);
    const r = await call("POST", `ideas/${idea.id}/to-video`, { project_id: pid, prompts }).catch(() => null);
    if (!r) return false;
    toast("Video created from the idea");
    go(r.project_id, r.id);
  });
}

// ------------------------------------------------------------ Video sites
// ---- Connections: every site as a small portrait card; click one to open it as a pop-up (details, limit, icon, watermark).
const PERIODS = { hour: "an hour", day: "a day", week: "a week", month: "a month" };
const siteIcon = (x, size = 40) => x?.icon ? `<img class="site-icon" src="${esc(x.icon)}" alt="" style="width:${size}px;height:${size}px">`
  : `<span class="site-icon letter" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.45)}px">${esc(([...(x?.name || "?")][0] || "?").toUpperCase())}</span>`;
const limitOf = (x) => x?.limit && Number(x.limit.count) > 0 ? x.limit : null;
const limitText = (x) => { const l = limitOf(x); return l ? `${x.used || 0} of ${l.count} ${l.per === "hour" ? "this hour" : l.per === "day" ? "today" : l.per === "week" ? "this week" : "this month"}` : "no limit set"; };
const atLimit = (x) => { const l = limitOf(x); return !!l && (x.used || 0) >= l.count; };
function siteCard(x) {
  const l = limitOf(x), pct = l ? Math.min(100, (x.used || 0) / l.count * 100) : 0;
  return `<button type="button" class="site-tile ${atLimit(x) ? "full" : ""}" data-site-tile="${esc(x.id)}" data-tip="${esc(x.note || x.name)}">
    ${siteIcon(x, 44)}
    <span class="st-name">${esc(x.name)}</span>
    <span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span>${x.custom ? `<span class="badge">yours</span>` : ""}
    ${x.type === "api" ? `<span class="st-used ${x.last_test ? (x.last_test.ok ? "" : "err") : "muted"}">${x.last_test ? (x.last_test.ok ? `✓ answered in ${x.last_test.ms} ms` : "✕ didn't answer: open it to see") : "not tested yet"}</span>`
      : l ? `<span class="st-meter" aria-label="${esc(limitText(x))}"><i style="width:${pct}%"></i></span><span class="st-used">${esc(limitText(x))}</span>` : `<span class="st-used muted">no limit</span>`}
  </button>`;
}
// An open API's Test (its pop-up): asks its Test address and shows what came back, like a local model's Test.
function apiTestBox(x) {
  const t = x.last_test;
  return `<div class="sp-sec api-test"><div class="row" style="gap:6px"><b>Test</b>${help("Asks the API a small question (its Test address: a short search) to check it answers, how fast, and what it sends back. Nothing is saved but the result. Free APIs can be busy or change: if it fails, try again later, or check its address.")}
      <span class="grow"></span><button type="button" class="small api-test-go">▶ Test</button></div>
    <div class="muted" style="font-size:12px;margin-top:4px">Asks: <code>${esc(x.test || x.url)}</code>${x.test_body ? " (a POST)" : ""}</div>
    <div class="api-test-out" style="margin-top:6px">${t ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge ${t.ok ? "ready" : "error"}">${t.ok ? "works" : "problem"}</span>
        <span class="muted" style="font-size:12px">${esc(new Date(t.at).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" }))} · ${t.status ? `answered ${t.status}` : "no answer"} · ${t.ms} ms${t.bytes != null ? ` · ${t.bytes} bytes` : ""}${t.type ? ` · ${esc(t.type.split(";")[0])}` : ""}</span></div>
      ${t.error ? `<div class="err" style="font-size:12px;margin-top:4px">${esc(t.error)}</div>` : ""}
      ${t.preview ? `<pre class="api-test-pre">${esc(t.preview)}</pre>` : ""}` : `<span class="muted" style="font-size:12px">Not tested yet.</span>`}</div></div>`;
}
// An open site pop-up keeps its count of uses current (a download arrived, or an hour or day went by).
function liveSitePop() {
  const root = $("#modal[open] .site-pop");
  const x = root && siteOf(root.dataset.site);
  if (!x) return;
  $(".sp-used", root).textContent = limitText(x);
  $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`;
  const box = $(".sp-set", root);
  if (box && document.activeElement !== box) box.value = Number(x.used) || 0;
}
function siteModal(x) {
  const used = S.projects.filter((s) => s.site === x.id), l = x.limit || { count: 0, per: "day" }, ld = x.limit_default || { count: 0, per: "day" };
  const marks = ["video", "clipping"].includes(siteKind(x));
  modal(`<div class="site-pop" data-site="${esc(x.id)}">
    <div class="row" style="gap:14px;align-items:center">
      ${x.local ? `<span class="sp-icon">${siteIcon(x, 64)}</span>` : `<label class="sp-icon" data-tip="Change its icon (a picture of yours)">${siteIcon(x, 64)}<input type="file" class="sp-icon-file" accept="image/*,.heic" hidden></label>`}
      <div class="grow"><h2 style="margin:0">${esc(x.name)}</h2>
        <div class="row" style="gap:6px;margin-top:4px"><span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span>${x.custom ? `<span class="badge">yours</span>` : ""}
          ${x.icon_own ? `<button type="button" class="ghost small sp-icon-reset" data-tip="Use its own logo again">↺ icon</button>` : ""}</div></div>
      ${x.local ? "" : `<a href="${esc(x.url)}" target="_blank" rel="noopener" class="ghost-btn small">Open ↗</a>`}
    </div>
    ${x.note ? `<p class="muted" style="margin:10px 0 0">${esc(x.note)}</p>` : ""}
    ${x.type === "api" ? apiTestBox(x) : ""}
    ${x.local ? `<div class="sp-sec muted" style="font-size:12px">🖥 On this Mac. If its videos carry a mark (a logo, an intro or end card), set where and when below: new projects on it start with a crop that cuts the areas away, and the marked parts of each clip are trimmed, just as for a video site.</div>` : ""}
    <div class="sp-sec" ${x.local ? "hidden" : ""}><div class="row" style="gap:6px"><b>Limit</b>${help(`How many you can make on ${x.name} before stopping, so you know when to switch sites. Counted from what arrives from it (videos, captioned versions, pictures); − / + correct the count for things made outside the studio. The default is an estimate from its free plan${ld.note ? ` (${ld.note})` : ""}; change it if you pay for more. 0 = no limit.`)}</div>
      <div class="row" style="gap:8px;margin-top:6px"><input type="number" class="sp-count" min="0" max="10000" step="1" value="${Number(l.count) || 0}" style="width:80px"> per
        <select class="sp-per" style="width:auto">${Object.entries(PERIODS).map(([k, v]) => `<option value="${k}" ${k === (l.per || "day") ? "selected" : ""}>${v.replace(/^an? /, "")}</option>`).join("")}</select>
        <button type="button" class="small sp-save" data-save disabled>Save</button>
        ${x.limit_own ? `<button type="button" class="ghost small sp-default" data-tip="Back to the default: ${esc(Number(ld.count) ? `${ld.count} ${PERIODS[ld.per]}` : "no limit")}">Use the default</button>` : ""}</div>
      <div class="row" style="gap:8px;margin-top:6px"><span class="sp-used ${atLimit(x) ? "err" : "muted"}" style="font-size:13px">${esc(limitText(x))}</span>
        <button type="button" class="ghost small icon-only sp-minus" data-tip="One fewer" aria-label="One fewer">−</button><button type="button" class="ghost small icon-only sp-plus" data-tip="I made one elsewhere" aria-label="One more">+</button></div>
      <div class="row" style="gap:8px;margin-top:6px" data-nodirty><label class="b-range">Already used ${({ hour: "in the last hour", day: "today", week: "in the last 7 days", month: "this month" })[l.count ? l.per || "day" : "day"]}
        <input type="number" class="sp-set" min="0" max="10000" step="1" value="${Number(x.used) || 0}" style="width:70px"></label>
        <button type="button" class="ghost small sp-setgo" data-tip="Count this many as used, for uses the studio didn't see (made on another device, or before you started)">Set</button></div></div>
    <div class="sp-sec muted" style="font-size:12px" ${x.local || x.type === "api" ? "hidden" : ""}>Downloads recognised from: ${x.match_domains.map(esc).join(", ")}${used.length ? `<br>Used by: ${used.map((s) => `<a href="/${esc(s.id)}">${esc(s.name)}</a>`).join(", ")}` : ""}</div>
    ${marks ? `<div class="sp-sec">${marksEditor(x)}</div>` : ""}
    <div class="row" style="margin-top:16px;gap:8px;justify-content:flex-end">
      ${x.custom ? `<button type="button" class="ghost sp-edit">Edit</button>` : ""}
      ${marks ? `<button type="button" class="ghost sp-make">Make a project</button>` : ""}
      <button value="cancel" formnovalidate>Close</button></div></div>`, () => {});
  const root = $("#modal-body"), page = addr(connPageOf(x));
  const lim = () => ({ count: Math.max(0, Math.round(Number($(".sp-count", root).value) || 0)), per: $(".sp-per", root).value });
  root.addEventListener("input", (e) => { if (e.target.closest(".sp-count, .sp-per")) $(".sp-save", root).disabled = false; });
  $(".sp-per", root).onchange = () => { $(".sp-save", root).disabled = false; };
  const was = x.limit_own ? { count: Number(l.count), per: l.per } : { reset: true };
  $(".sp-save", root).onclick = () => act(`Set the limit of “${x.name}” to ${lim().count || "none"}${lim().count ? " " + PERIODS[lim().per] : ""}`,
    () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, lim()), () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, was), page)
    .then(() => { $("#modal").close(); toast("Limit saved"); }).catch(() => {});
  $(".sp-default", root)?.addEventListener("click", () => act(`Set the limit of “${x.name}” back to the default`, () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, { reset: true }),
    () => call("POST", `sites/${encodeURIComponent(x.id)}/limit`, was), page).then(() => $("#modal").close()).catch(() => {}));
  const usage = (add) => quietCall("POST", `sites/${encodeURIComponent(x.id)}/usage`, { add }).then((d) => {
    x.used = d.used; $(".sp-set", root).value = d.used; $(".sp-used", root).textContent = limitText(x); $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`; refresh(true);
  }).catch(() => {});
  $(".sp-minus", root).onclick = () => usage(-1);
  $(".sp-setgo", root).onclick = () => {
    const n = Math.max(0, Math.round(Number($(".sp-set", root).value) || 0)), was = Number(x.used) || 0;
    act(`Set how much of “${x.name}” is used to ${n}`, () => quietCall("POST", `sites/${encodeURIComponent(x.id)}/usage`, { set: n }).then((d) => {
      x.used = d.used; $(".sp-used", root).textContent = limitText(x); $(".sp-used", root).className = `sp-used ${atLimit(x) ? "err" : "muted"}`; refresh(true);
    }), () => call("POST", `sites/${encodeURIComponent(x.id)}/usage`, { set: was })).then(() => toast(`${x.name}: ${limitText(x)}`)).catch(() => {});
  };
  $(".sp-plus", root).onclick = () => usage(1);
  if ($(".sp-icon-file", root)) $(".sp-icon-file", root).onchange = async (e) => {   // (a model on this Mac has no icon to change)
    const f = e.target.files[0]; if (!f) return;
    await call("POST", `sites/${encodeURIComponent(x.id)}/icon`, f, { "X-Filename": encodeURIComponent(f.name) }).catch(() => null);
    $("#modal").close(); toast(`New icon for ${x.name}`);
  };
  $(".sp-icon-reset", root)?.addEventListener("click", async () => { await call("DELETE", `sites/${encodeURIComponent(x.id)}/icon`).catch(() => null); $("#modal").close(); });
  $(".sp-edit", root)?.addEventListener("click", () => { $("#modal").close(); editSite(x); });
  root.addEventListener("click", async (e) => {   // an open API's ▶ Test (its box is drawn again with the result)
    const b = e.target.closest(".api-test-go");
    if (!b) return;
    b.disabled = true; b.textContent = "Testing…";
    const t = await call("POST", `sites/${x.id}/test`).catch(() => null);
    b.disabled = false; b.textContent = "▶ Test";
    if (!t) return;
    $(".api-test", root).outerHTML = apiTestBox({ ...x, last_test: t });
    toast(t.ok ? `${x.name} answered in ${t.ms} ms` : `${x.name}: ${t.error || "no answer"}`);
  });
  $(".sp-make", root)?.addEventListener("click", () => { $("#modal").close(); editProject(null, x.id); });
  const ed = $(".mark-ed", root);
  if (ed) wireMarks(ed);
}

// ---- Connections: where each site puts its watermark. Areas are % of the picture, so they fit any shape; every crop box of a
// project on that site shades them and writes "watermark" on them. Drag an area to move it, its corner to resize it.
const openMarks = new Set();
const MARK_SHAPES = ["all", "vertical", "landscape", "square", "portrait"];
function marksEditor(x) {
  const by = x.watermarks_by_shape || {};
  return `<div class="mark-ed" data-site="${esc(x.id)}">
      <div>
        <div class="we-tabs m-tabs">${MARK_SHAPES.map((k) => `<button type="button" class="ghost small m-tab ${k === "all" ? "on" : ""} ${by[k] ? "own" : ""}" data-shape="${k}" data-tip="${k === "all" ? "Where it is on every shape of video, unless a shape has its own" : `Where it is on ${esc(SHAPES[k][0])} downloads`}">${k === "all" ? "All shapes" : esc(SHAPES[k][0].split(" ")[1])}</button>`).join("")}</div>
        <div class="mark-stage" style="aspect-ratio:9/16;width:150px"><span class="mark-bg">${esc(x.name)}</span></div>
        <div class="muted m-note" style="font-size:11px;margin-top:4px;max-width:220px"></div>
      </div>
      <div class="grow">
        <div class="row" style="gap:6px"><b style="font-size:13px">Where its watermark is</b>${help(`Where ${x.name} puts its watermark on downloaded videos. The crop boxes of your projects on this site shade these areas and mark them “watermark”, so you can crop them away. Drag an area to move it and its corner to resize it. A site often puts it elsewhere on a landscape or square video: pick that shape and press “Give this shape its own” to mark it there (a dot shows on its tab).${x.watermarks_note ? " About the default: " + x.watermarks_note : ""}`)}</div>
        <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small m-own" hidden>✎ Give this shape its own</button><button type="button" class="ghost small m-same" hidden data-tip="Forget this shape's own areas: use the ones for all shapes">↺ Same as all shapes</button></div>
        <div class="row" style="gap:6px;margin-top:10px"><b style="font-size:13px">When in the video</b>${help(`Parts of ${x.name}'s videos with a mark on the whole picture: an intro logo, an end card, or a logo that flashes in the middle. Add one per time it shows; “before the end” counts back from the end (2 to 0 = the last 2 s). New clips from this site are trimmed or cut there; you can change each clip.${x.times_note ? " About the default: " + x.times_note : ""}`)}</div>
        ${timesEditor(x.times, "m-times")}
        <div class="row" style="margin-top:6px;gap:6px">
          <button type="button" class="ghost small m-add">+ Add an area</button>
          <button type="button" class="small m-save" data-save disabled>Save</button>
          ${x.watermarks_own || Object.keys(by).length ? `<button type="button" class="ghost small m-reset" data-tip="Forget your areas (every shape) and use the default">Use the default</button>` : ""}
        </div>
      </div>
    </div>`;
}
function wireMarks(ed) {
  const x = siteOf(ed.dataset.site), stage = $(".mark-stage", ed);
  const copy = (l) => (l || []).map((a) => ({ ...a }));
  const by0 = x.watermarks_by_shape || {};
  const work = { all: copy(x.watermarks) };   // the areas per tab; a shape without its own isn't in here
  Object.entries(by0).forEach(([k, l]) => { work[k] = copy(l); });
  const before = { all: copy(x.watermarks), ...Object.fromEntries(Object.entries(by0).map(([k, l]) => [k, copy(l)])) };
  const changed = new Set();
  let tab = "all";
  const areas = () => work[tab] || work.all;
  const dirty = () => { ed.classList.add("dirty"); $(".m-save", ed).disabled = false; changed.add(tab); };
  const draw = () => {
    const own = tab === "all" || !!work[tab];
    $$(".m-tab", ed).forEach((b) => { b.classList.toggle("on", b.dataset.shape === tab); b.classList.toggle("own", b.dataset.shape !== "all" && !!work[b.dataset.shape]); });
    const R = tab === "all" ? 9 / 16 : SHAPES[tab][1];
    stage.style.aspectRatio = String(R); stage.style.width = R >= 1 ? "240px" : Math.round(260 * R) + "px";
    stage.classList.toggle("inherited", !own);
    $(".m-own", ed).hidden = own; $(".m-same", ed).hidden = tab === "all" || !own;
    $(".m-note", ed).textContent = tab === "all" ? "Used for every shape that has no areas of its own." : own ? `Its own areas on ${SHAPES[tab][0]} videos.` : `Same as all shapes. Press “Give this shape its own” if it's elsewhere on ${SHAPES[tab][0]} videos.`;
    $(".m-add", ed).disabled = !own;
    $$(".mark-box", stage).forEach((b) => b.remove());
    areas().forEach((a, i) => stage.insertAdjacentHTML("beforeend", `<div class="mark-box" data-i="${i}" style="left:${a.x}%;top:${a.y}%;width:${a.w}%;height:${a.h}%">
      <span>${esc(a.label || "watermark")}</span>${own ? `<i class="mh" data-i="${i}"></i><button type="button" class="mx" data-i="${i}" aria-label="Remove this area">×</button>` : ""}</div>`));
  };
  stage.addEventListener("pointerdown", (e) => {
    const box = e.target.closest(".mark-box");
    if (!box || e.target.closest(".mx") || e.button !== 0 || (tab !== "all" && !work[tab])) return;
    e.preventDefault();
    hideTip();
    const i = Number(box.dataset.i), a = areas()[i], s0 = { ...a }, rr = stage.getBoundingClientRect(), x0 = e.clientX, y0 = e.clientY;
    const resize = e.target.classList.contains("mh");
    box.setPointerCapture(e.pointerId);
    const move = (ev) => {
      const dx = (ev.clientX - x0) / rr.width * 100, dy = (ev.clientY - y0) / rr.height * 100, r1 = (v) => Math.round(v * 10) / 10;
      if (resize) { a.w = r1(Math.max(2, Math.min(100 - a.x, s0.w + dx))); a.h = r1(Math.max(2, Math.min(100 - a.y, s0.h + dy))); }
      else { a.x = r1(Math.max(0, Math.min(100 - a.w, s0.x + dx))); a.y = r1(Math.max(0, Math.min(100 - a.h, s0.y + dy))); }
      Object.assign(box.style, { left: a.x + "%", top: a.y + "%", width: a.w + "%", height: a.h + "%" });
      dirty();
    };
    const up = () => { box.removeEventListener("pointermove", move); box.removeEventListener("pointerup", up); box.removeEventListener("pointercancel", up); };
    box.addEventListener("pointermove", move);
    box.addEventListener("pointerup", up);
    box.addEventListener("pointercancel", up);
  });
  stage.addEventListener("click", (e) => { const b = e.target.closest(".mx"); if (b) { areas().splice(Number(b.dataset.i), 1); draw(); dirty(); } });
  ed.addEventListener("click", (e) => { const t = e.target.closest(".m-tab"); if (t) { tab = t.dataset.shape; draw(); } });
  $(".m-own", ed).onclick = () => { work[tab] = copy(work.all); dirty(); draw(); };
  $(".m-same", ed).onclick = () => { delete work[tab]; dirty(); draw(); };
  wireTimes($(".m-times", ed), () => { ed.classList.add("dirty"); $(".m-save", ed).disabled = false; changed.add("times"); });
  $(".m-add", ed).onclick = () => { if (areas().length >= 6) return toast("At most 6 areas per site."); areas().push({ label: "watermark", x: 62, y: 88, w: 34, h: 8 }); draw(); dirty(); };
  const send = (body) => call("POST", `sites/${encodeURIComponent(x.id)}/watermarks`, body);
  const page = addr(connPageOf(x));
  const sendAll = async (w, times, which) => {   // the base areas (with the timed marks), then each shape that changed
    if (which.has("all") || which.has("times")) await send({ areas: w.all, times });
    for (const k of MARK_SHAPES.slice(1)) if (which.has(k)) await send(w[k] ? { shape: k, areas: w[k] } : { shape: k, same: true });
  };
  $(".m-save", ed).onclick = async () => {
    ed.classList.remove("dirty");
    const now = JSON.parse(JSON.stringify(work)), which = new Set(changed), times = readTimes($(".m-times", ed)), wasOwn = !!x.watermarks_own || !!x.trim_own;
    await act(`Changed the watermark marks of “${x.name}”`, () => sendAll(now, times, which),
      async () => { if (wasOwn) await sendAll(before, x.times, which); else { await send({ reset: true }); await sendAll(before, x.times, new Set(Object.keys(by0))); } }, page)
      .then(() => toast(`Watermark areas of ${x.name} saved`)).catch(() => ed.classList.add("dirty"));
  };
  $(".m-reset", ed)?.addEventListener("click", () => act(`Set the watermark areas of “${x.name}” back to the default`, () => send({ reset: true }),
    () => sendAll(before, x.times, new Set(["all", ...Object.keys(by0)])), page).catch(() => {}));
  draw();
}

const SITE_KINDS = ["video", "clipping", "captions", "audio", "images", "scoring", "background-removal"];   // Connections' sections, named as on screen
const OLD_KIND = { generation: "video", caption: "captions", image: "images" };   // older names
const siteKind = (x) => { const k = OLD_KIND[x?.kind] || x?.kind; return SITE_KINDS.includes(k) ? k : "video"; };
const KIND_PAGE = { video: "sites", clipping: "clip-sites", captions: "cap-sites", audio: "audio", images: "images", scoring: "score-sites", "background-removal": "bg-sites" };   // a kind's page (scorers and removers: see connPageOf)
const MEDIUM_WORD = { image: "pictures", video: "videos", audio: "sounds" };
const KIND_INFO = {
  video: ["Video", "AI sites that make video from your words. Free plans change often, so check each one."],
  clipping: ["Clipping", "Sites that turn a long video into short clips: they find the moments, reframe to 9:16 and add captions. A clipping project keeps the long video's link with each short. Every free plan has limits (watermark, 720p, or clips kept only a few days), so check each one."],
  captions: ["Captions", "Sites that add animated captions to a finished video. On a video's page, <b>Final video → Captions</b> exports the video, opens the site, and picks up the captioned video when you download it; that version is then the one posted."],
  audio: ["Audio", "Sites that find or make music and voices, and voice models on this Mac. Your own audio files are in <a href=\"/catalog/audios\">Catalog → Audios</a>. Check each track's licence before posting, especially on a monetised account."],
  images: ["Images", "Sites that make pictures, and image models on this Mac. Your own pictures are in <a href=\"/catalog/images\">Catalog → Images</a>."],
  scoring: ["Scoring", "Sites and models that rate how well a file matches what it was meant to show (its name and description): Catalog → ✎ Edit → Accuracy score uses the ones for that kind of file. Each one here works on this kind of file. Free Hugging Face Spaces can sleep or break; each card says how it was when last checked."],
  "background-removal": ["Background removal", "Websites, open APIs and tools on this Mac that take the background away, for this kind of file. For pictures: the subject on a see-through PNG, so a photo works as a prop (Catalog → Images → ✎ Edit → Remove background, or “Without its background” when you pick a picture). For videos: the clip without its background (on the website or API itself, for now). A remover on this Mac (Locally hosted, such as Apple Vision) is the fastest and most private."],
};
// Sites of a kind that have a page to open: online ones, and local tools of the "web page" kind. Local services
// (a voice, word timings) answer the studio, not a browser, so they're left out wherever the next step opens a site.
const pageSites = (k) => sitesOfKind(k).filter((x) => !x.local || (S.local_models || []).find((m) => m.id === x.id)?.type === "page");
// Options for a list of sites: the online ones, then models on this Mac in their own group.
const byPlace = (list, fn) => { const here = list.filter((x) => x.local); return list.filter((x) => !x.local).map(fn).join("") + (here.length ? `<optgroup label="On this Mac">${here.map(fn).join("")}</optgroup>` : ""); };
const sitesOfKind = (k) => S.sites.filter((x) => siteKind(x) === k);
// A video's project as that video sees it: the settings it kept when the project's defaults changed after it was made
// (r.frozen), over the project's current ones. New videos follow the project; existing ones keep what they had.
const reelProject = (r) => {
  const p = projectOf(r?.project_id);
  if (!p || !r?.frozen) return p;
  const o = { ...p };
  for (const [k, w] of Object.entries(r.frozen)) { if (w && "v" in w) o[k] = w.v; else delete o[k]; }
  return o;
};
const isClipping = (p) => siteKind(siteOf(p?.site)) === "clipping";
let CONN_MEDIUM = "";   // the medium of the Connections page on screen (scorers and removers), for its local models and ＋
function renderSites(kind = "video", medium = "") {
  // websites (yours, then the built-in ones) apart from open APIs (free, no account); local models have their own section
  CONN_MEDIUM = medium;
  const list = sitesOfKind(kind).filter((x) => !medium || siteMedia(x).includes(medium)), isApi = (x) => x.type === "api";
  const mine = list.filter((x) => x.custom && !isApi(x)), builtIn = list.filter((x) => !x.custom && !x.local && !isApi(x));
  const apis = [...list.filter((x) => x.custom && isApi(x)), ...list.filter((x) => !x.custom && !x.local && isApi(x))];
  const from = `<span style="text-transform:none;letter-spacing:0">(from settings.txt)</span>`;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>${KIND_INFO[kind][0]}${medium ? `: ${MEDIUM_WORD[medium]}` : ""}</h2><span class="row" style="gap:8px">${guideLink("help-catalog", "How Connections works")}<button type="button" class="icon-only" id="add-site" data-tip="Add your own website or open API" aria-label="Add your own website or open API">＋</button></span></div>
      <div class="muted">${KIND_INFO[kind][1]}${["video", "clipping", "captions"].includes(kind) ? " Each download is matched to its site by where your Mac says it came from." : ""}</div>
    </div>
    ${mine.length ? `<div class="side-title">Your websites</div><div class="site-grid">${mine.map(siteCard).join("")}</div>` : ""}
    ${builtIn.length ? `<div class="side-title">Built-in websites ${from}</div>
    <div class="site-grid">${builtIn.map(siteCard).join("")}</div>` : ""}
    <div class="side-title row" style="gap:8px;align-items:center">Open APIs ${help("Free services the studio (or you, or an AI agent) can ask directly, with no account or key: built-in ones from settings.txt, and yours (＋ → Open API). Where the studio already uses one, its note says where (for example Catalog → Images → Openverse).")}</div>
    ${apis.length ? `<div class="site-grid">${apis.map(siteCard).join("")}</div>` : `<div class="muted" style="font-size:12px;margin:6px 0 14px">None here yet. Press ＋ and choose Open API to add one.</div>`}
    ${localSection(kind)}`;
  pageTabs();
  wireLocal(kind);
  $("#add-site").onclick = () => editSite(null, kind, medium);
  $$("[data-site-tile]").forEach((b) => b.onclick = () => siteModal(siteOf(b.dataset.siteTile)));
}

// ---- Connections → Locally hosted: tools and models running on this Mac (127.0.0.1), added by you. The studio knows no
// particular model, only roles and the endpoints each role answers (How to use → Local models). Models live in their
// own folders (user-data/models/<name>/ by default) with a small host and a pixel-host.json describing them.
const LM_ROLES = { voice: ["🎙", "Voice"], timing: ["⏱", "Word timing"], render: ["🎬", "Renderer"], image: ["🖼", "Image maker"], music: ["🎵", "Music maker"], score: ["⭐", "Scorer"], cutout: ["✂", "Background remover"], other: ["⚙", "Other"] };
// Voices offered by locally hosted voice models, for the Voice suggestions ("hi_meera", …).
const localVoices = () => [...new Set((S.local_models || []).filter((x) => x.role === "voice").flatMap((x) => x.voices || []))];
const LM_SECTION = (role) => ({ voice: "audio", music: "audio", timing: "captions", image: "images", score: "scoring", cutout: "background-removal" })[role] || "video";   // the role decides where it's shown
const LM_STATUS = { running: ["ready", "running"], starting: ["waiting", "starting…"], busy: ["waiting", "working…"], stopped: ["", "stopped"], error: ["error", "problem"] };
const localList = (kind) => (S.local_models || []).filter((x) => x.show_in === kind && (!CONN_MEDIUM || (x.media?.length ? x.media : ["image"]).includes(CONN_MEDIUM)));
function localSection(kind) {
  const list = localList(kind);
  return `<div class="side-title row" style="gap:8px;align-items:center">Locally hosted <span style="text-transform:none;letter-spacing:0">(on this Mac)</span>
      ${help("Tools and models running on your own Mac, at 127.0.0.1. A service (a voice, word timings, a renderer…) answers the studio's endpoints for its role; a page is a tool with its own web page. Put each model in its own folder (user-data/models/<name>/ is the place for them) with a small host and a pixel-host.json, then add it here: the studio starts it when needed, stops it when idle, and Test tries it. How to use → Local models explains it all, with the ones set up on this Mac as examples.")}
      ${guideLink("help-local", "How to set up and add local models")}
      <button type="button" class="icon-only" id="add-local" data-tip="Add a locally hosted tool or model" aria-label="Add a locally hosted tool or model">＋</button></div>
    ${list.length ? `<div class="site-grid">${list.map(localTile).join("")}</div>` : `<div class="muted" style="font-size:12px;margin:6px 0 14px">None here yet. Press ＋ to add one (models go in <code>user-data/models/</code>).</div>`}`;
}
// A local model as a card like the sites': its role's icon, name, role and state; a click opens it in a pop-up (localCard).
function localTile(x) {
  const [ic, role] = LM_ROLES[x.role] || LM_ROLES.other, [cls, word] = LM_STATUS[x.status] || LM_STATUS.stopped, t = x.last_test;
  return `<button type="button" class="site-tile lm-tile" data-lm-tile="${esc(x.id)}" data-tip="${esc(x.name)}: ${esc(role)}, ${esc(word)}">
    <span class="lm-tile-ic" aria-hidden="true">${ic}</span><span class="st-name">${esc(x.name)}</span>
    <span class="badge ${cls}">${word}</span><span class="st-used">${esc(role)} · ${x.type === "page" ? "web page" : "service"}</span>
    ${x.error ? `<span class="st-used err">⚠ needs a look</span>` : t ? `<span class="st-used">${t.ok ? "✓ tested" : "✗ its test failed"}</span>` : ""}</button>`;
}
let LM_POP = "";   // the local model open in a pop-up (it's drawn again with the page, so its state stays current)
let LM_TAB = "overview";   // the local model pop-up's tab
const LM_LOG = {};   // each model's log as last read (kept when the pop-up is drawn again)
function localCard(x) {
  const [ic, role] = LM_ROLES[x.role] || LM_ROLES.other, [cls, word] = LM_STATUS[x.status] || LM_STATUS.stopped, t = x.last_test;
  const up = ["running", "busy"].includes(x.status);
  const tabs = [["overview", "Overview"], ["test", "Test"], ["log", "Log"], ["settings", "Settings"], ["remove", "Remove"]];
  if (!tabs.some(([k]) => k === LM_TAB)) LM_TAB = "overview";
  const pane = (k, html) => `<div class="lm-pane" data-lmpane="${k}" ${k === LM_TAB ? "" : "hidden"}>${html}</div>`;
  return `<div class="lm-card" data-lm="${esc(x.id)}">
    <div class="row lm-head" style="gap:10px;align-items:flex-start"><span class="lm-ic">${ic}</span>
      <div class="grow" style="min-width:0"><div class="lm-name">${esc(x.name)}</div>
        <div class="muted lm-sub">${role} · ${x.type === "page" ? "web page" : "service"} · <code>127.0.0.1:${x.port}</code></div></div>
      <span class="badge ${cls}">${word}</span></div>
    <nav class="re-tabs lm-tabs" role="tablist">${tabs.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === LM_TAB ? "on" : ""}" data-lmtab="${k}">${l}</button>`).join("")}</nav>
    ${pane("overview", `${x.error ? `<div class="err lm-err">${esc(x.error)}</div>` : ""}
      ${x.folder ? `<div class="muted lm-sub" data-tip="${esc(x.folder_path)}">Folder: ${esc(x.folder)}${x.folder_missing ? ` <span class="err">(missing)</span>` : ""}</div>` : ""}
      ${(x.languages || []).length || (x.voices || []).length ? `<div class="muted lm-sub">${(x.languages || []).length ? `Languages: ${esc(x.languages.join(", "))}` : ""}${(x.voices || []).length ? `${(x.languages || []).length ? " · " : ""}${x.voices.length} voices` : ""}</div>` : ""}
      <div class="row" style="gap:6px;margin-top:10px">
      ${up ? `<button type="button" class="ghost small lm-stop" ${x.started_here ? "" : `disabled data-tip="Started outside the studio: stop it where it was started"`}>⏹ Stop</button>` : `<button type="button" class="ghost small lm-start" ${x.start ? "" : `data-tip="No start command: start it yourself, then press Check"`}>${x.start ? "▶ Start" : "↻ Check"}</button>`}
      ${x.type === "page" ? `<button type="button" class="ghost small lm-open">Open ↗</button>` : ""}
      </div>
      <div class="muted" style="font-size:12px;margin-top:8px">${x.idle_minutes ? `Stops by itself after ${x.idle_minutes} minutes idle.` : "Never stopped when idle."}</div>`)}
    ${pane("test", `<div class="row" style="gap:6px">
      <button type="button" class="small lm-test" data-tip="${x.type === "page" ? "Check its page answers" : `Try it with a tiny sample (${x.role === "voice" ? "speaks a line" : x.role === "timing" ? "times the words of a short recording" : x.role === "render" ? "renders a 2-second scene" : "checks it answers"})`}">Test</button>
      </div>
    ${t ? `<div class="lm-test-res ${t.ok ? "" : "bad"}"><div style="font-size:12px">${t.ok ? "✓" : "✗"} ${esc(t.message || "")} <span class="muted">· ${(t.ms / 1000).toFixed(1)} s</span></div>
      ${t.kind === "audio" && t.file ? `<audio controls preload="none" src="/user-data/${esc(t.file)}?t=${esc(t.at)}"></audio>` : ""}
      ${t.kind === "video" && t.file ? `<video controls preload="none" muted playsinline src="/user-data/${esc(t.file)}?t=${esc(t.at)}" style="max-height:220px"></video>` : ""}
      ${t.kind === "image" && t.file ? `<div class="lm-cut"><img src="/user-data/${esc(t.file)}?t=${esc(t.at)}" alt="The cut-out sample"></div>` : ""}
      ${t.kind === "words" ? `<div class="lm-words">${(t.words || []).slice(0, 14).map((w) => `<span>${esc(w.word)}<i>${Number(w.start).toFixed(2)}–${Number(w.end).toFixed(2)}</i></span>`).join("")}</div>` : ""}</div>` : ""}
`)}
    ${pane("log", `<pre class="tp-instr lm-log" style="max-height:50vh;margin-top:6px">${esc(LM_LOG[x.id] ?? "Loading…")}</pre>`)}
    ${pane("settings", `<div class="row" style="gap:6px;flex-wrap:wrap">
        <button type="button" class="small lm-edit">Edit its settings…</button>
        <button type="button" class="ghost small lm-folder" ${x.folder_path ? "" : "disabled"}>Copy its folder's path</button>
        ${x.role === "render" ? `<button type="button" class="ghost small lm-marks">Watermark areas &amp; times…</button>` : ""}</div>
      <div class="muted" style="font-size:12px;margin-top:8px">Its name, role, port, folder, start command, health check and idle time.</div>`)}
    ${pane("remove", `<div class="muted" style="font-size:13px">Take it out of Connections. It's stopped if the studio started it; its folder and model files stay where they are.</div>
      <button type="button" class="danger small lm-del" style="margin-top:10px">Remove from Connections</button>`)}
  </div>`;
}
function wireLocal(kind) {
  $("#add-local")?.addEventListener("click", () => localDialog(null, kind));
  $$("[data-lm-tile]").forEach((b) => b.onclick = () => openLocal(b.dataset.lmTile, kind));
  // the open pop-up drawn again with the page's new state (running, stopped, tested)
  const pop = $("#modal-body .lm-pop"), x = LM_POP && (S.local_models || []).find((y) => y.id === LM_POP);
  if (pop && $("#modal").open && x) { pop.innerHTML = localCard(x); wireLocalCard($(".lm-card", pop), x, kind); }
}
function openLocal(id, kind) {
  const x = (S.local_models || []).find((y) => y.id === id);
  if (!x) return;
  LM_POP = id; LM_TAB = "overview";   // a model opens on its Overview
  modal(`<div class="lm-pop">${localCard(x)}</div><div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const m = $("#modal"); m.classList.add("wide"); $("#modal-body").dataset.nodirty = "";
  m.addEventListener("close", () => { m.classList.remove("wide"); LM_POP = ""; }, { once: true });
  wireLocalCard($("#modal-body .lm-card"), x, kind);
}
function wireLocalCard(card, x, kind) {
    const run = async (what, btn, body) => {
      if (btn) { btn.disabled = true; btn.dataset.was = btn.textContent; btn.textContent = what === "test" ? "Testing…" : what === "start" ? "Starting…" : "…"; }
      const d = await call("POST", `local-models/${x.id}/${what}`, body || {}).catch(() => null);
      if (btn) { btn.disabled = false; btn.textContent = btn.dataset.was; }
      refresh(true);
      return d;
    };
    $(".lm-start", card)?.addEventListener("click", (e) => run(x.start ? "start" : "check", e.target));
    $(".lm-stop", card)?.addEventListener("click", (e) => run("stop", e.target));
    $(".lm-open", card)?.addEventListener("click", async (e) => { const d = await run("start", e.target); if (d) window.open(d.address, "pixelstudios-local-" + x.id); });
    $(".lm-test", card).addEventListener("click", (e) => x.role === "voice" && x.type !== "page" ? voiceTestDialog(x, (body) => run("test", e.target, body)) : run("test", e.target));
    const show = (t) => { LM_LOG[x.id] = t; const el = $("#modal-body .lm-log"); if (el) el.textContent = t; };   // the pop-up may have been drawn again meanwhile
    const log = () => fetch(`/api/local-models/${x.id}/log`).then((r) => r.json()).then((d) => show(d.log || "Nothing yet.")).catch(() => show("Couldn't read its log."));
    $$("[data-lmtab]", card).forEach((b) => b.onclick = () => {
      LM_TAB = b.dataset.lmtab;
      $$("[data-lmpane]", card).forEach((x) => { x.hidden = x.dataset.lmpane !== LM_TAB; });
      $$("[data-lmtab]", card).forEach((y) => y.classList.toggle("on", y === b));
      if (LM_TAB === "log") log();
    });
    if (LM_TAB === "log" && !card._logged) { card._logged = true; log(); }
    $(".lm-edit", card)?.addEventListener("click", () => localDialog(x, kind));
    $(".lm-marks", card)?.addEventListener("click", () => { const site = siteOf(x.id); if (site) siteModal(site); else toast("Reload the page, then try again."); });   // the same editor as a video site's
    $(".lm-folder", card)?.addEventListener("click", () => navigator.clipboard.writeText(x.folder_path).then(() => toast(`Copied its folder: ${x.folder_path}`)).catch(() => toast("Couldn't copy")));
    $(".lm-del", card)?.addEventListener("click", () => { if (confirm(`Remove “${x.name}” from Connections? It's stopped if the studio started it. Its folder and model files stay where they are.`)) call("DELETE", `local-models/${x.id}`).then(() => $("#modal").open && $("#modal").close()).catch(() => {}); });
}
// Try a voice: a line in a language and a voice of your choice.
function voiceTestDialog(x, go) {
  const langs = (x.languages || []).length ? x.languages : ["en"];
  modal(`<h2>Try “${esc(x.name)}”</h2>
    <label>Text</label><textarea name="text" rows="3" placeholder="Leave empty for a sample line">${esc(prefs.lmLine || "")}</textarea>
    <div class="muted" style="font-size:12px">Hindi in Devanagari, English in English letters.</div>
    <div class="row" style="gap:10px"><div><label>Language</label><select name="language">${langs.map((l) => `<option value="${esc(l)}">${esc(langName(l) || l)}</option>`).join("")}</select></div>
      <div><label>Voice</label><select name="voice"><option value="">Its default</option>${(x.voices || []).map((v) => `<option>${esc(v)}</option>`).join("")}</select></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Speak</button></div>`,
  (fd) => { prefs.lmLine = String(fd.get("text") || ""); savePrefs(); go({ text: prefs.lmLine, language: String(fd.get("language")), voice: String(fd.get("voice") || "") }); });
}
// Add or change a locally hosted entry. "Read pixel-host.json" fills the fields from the model's folder.
function localDialog(x, kind) {
  const st = x || { name: "", role: kind === "audio" ? "voice" : kind === "captions" ? "timing" : kind === "images" ? "image" : kind === "scoring" ? "score" : kind === "background-removal" ? "cutout" : "render", type: "service", folder: "", port: "", start: "", health: "/health", page_path: "/", idle_minutes: 10, start_timeout: 120, languages: [], voices: [], note: "" };
  const m = $("#modal");
  modal(`<h2>${x ? `Edit “${esc(x.name)}”` : "Add a locally hosted tool or model"}</h2>
    <label>Folder <span class="muted" style="font-weight:400">(its own folder: a path, or a name inside user-data/models/)</span></label>
    <div class="row" style="gap:6px"><input name="folder" value="${esc(st.folder || "")}" placeholder="e.g. goonj-voice  or  ~/my-models/piper" style="flex:1"><button type="button" class="ghost small lm-pick" data-tip="Choose the folder in a Finder window">📂 Choose…</button><button type="button" class="ghost small lm-read" data-tip="Read pixel-host.json in this folder and fill in the fields below">Autofill</button></div>
    <div class="muted lm-read-note" style="font-size:12px"></div>
    <label>Name</label><input name="name" maxlength="60" required value="${esc(st.name)}">
    <div class="row" style="gap:10px;flex-wrap:wrap">
      <div><label>Role ${help("What it does. This also decides where it's shown in Connections: voices and music in Audio, word timing in Captions, image makers in Images, scorers in Scoring, renderers and others in Video.")}</label><select name="role">${Object.entries(LM_ROLES).map(([k, [ic, l]]) => `<option value="${k}" ${k === st.role ? "selected" : ""}>${ic} ${l} · in ${esc(KIND_INFO[LM_SECTION(k)][0])}</option>`).join("")}</select></div>
      <div><label>Kind</label><select name="type"><option value="service" ${st.type === "service" ? "selected" : ""}>Service (answers the endpoints)</option><option value="page" ${st.type === "page" ? "selected" : ""}>Web page (open it in the browser)</option></select></div></div>
    <div class="row" style="gap:10px;flex-wrap:wrap">
      <div><label>Port <span class="muted" style="font-weight:400">(on 127.0.0.1)</span></label><input name="port" type="number" min="1024" max="65535" required value="${esc(st.port)}" style="width:110px"></div>
      <div><label>Health check</label><input name="health" value="${esc(st.health)}" style="width:120px"></div>
      <div class="lm-pagepath" ${st.type === "page" ? "" : "hidden"}><label>Page</label><input name="page_path" value="${esc(st.page_path || "/")}" style="width:100px"></div>
      <div><label>Stop when idle (min, 0 = never)</label><input name="idle_minutes" type="number" min="0" max="1440" value="${esc(st.idle_minutes)}" style="width:90px"></div>
      <div><label>Start time limit (s) ${help("How long the studio waits for it to be ready after starting it (until its health check answers). Big models take a while to load; if it isn't ready by then, the card shows a problem and the last lines it printed.")}</label><input name="start_timeout" type="number" min="5" max="900" value="${esc(st.start_timeout)}" style="width:90px"></div></div>
    <label>Start command <span class="muted" style="font-weight:400">(run in its folder; {port} is filled in; empty = you start it yourself)</span></label>
    <input name="start" value="${esc(st.start || "")}" placeholder="e.g. ./.venv/bin/python serve.py --port {port}" style="font-family:ui-monospace,Menlo,monospace">
    <div class="lm-media" ${["score", "cutout"].includes(st.role) ? "" : "hidden"}><label>Works on ${help("What it scores or removes the background of: it's listed under that group (Video, Image or Audio based) and offered for those files.")}</label><select name="media">${Object.entries(MEDIUM_WORD).map(([k, l]) => `<option value="${k}" ${((st.media || [])[0] || (st.role === "cutout" || st.role === "score" ? CONN_MEDIUM || "image" : "image")) === k ? "selected" : ""}>${l[0].toUpperCase() + l.slice(1)}</option>`).join("")}</select></div>
    <div class="row" style="gap:10px"><div class="grow"><label>Languages</label><input name="languages" value="${esc((st.languages || []).join(", "))}" placeholder="e.g. hi, en, hinglish"></div>
      <div class="grow"><label>Voices</label><input name="voices" value="${esc((st.voices || []).join(", "))}" placeholder="e.g. hi_meera, en_priya"></div></div>
    <label>Note</label><input name="note" maxlength="500" value="${esc(st.note || "")}">
    <div class="alert warn" style="font-size:12px;margin-top:10px">Only add commands you trust: the studio runs the start command on your Mac. It only ever connects to 127.0.0.1.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add"}</button></div>`,
  async (fd) => {
    const b = Object.fromEntries([...fd]);
    ["port", "idle_minutes", "start_timeout"].forEach((k) => { b[k] = Number(b[k]); });
    if (["score", "cutout"].includes(b.role)) b.media = [b.media]; else delete b.media;
    const d = await call("POST", "local-models", x ? { id: x.id, ...b } : b).catch(() => null);
    if (!d) return false;
    toast(x ? "Saved" : `Added “${d.name}”: press Test to try it`);
    const pg = connPageOf({ kind: d.show_in, media: d.media });
    if (pg !== view.page) go(pg);
  });
  const root = $("#modal-body");
  $("[name=type]", root).onchange = (e) => { $(".lm-pagepath", root).hidden = e.target.value !== "page"; };
  $("[name=role]", root).addEventListener("change", (e) => { $(".lm-media", root).hidden = !["score", "cutout"].includes(e.target.value); });
  $(".lm-pick", root).onclick = async (e) => {   // the Mac's own folder window; then fill in from its pixel-host.json
    e.target.disabled = true;
    $(".lm-read-note", root).textContent = "A Finder window is open: choose the model's folder there.";
    const d = await call("POST", "local-models/pick-folder", { folder: $("[name=folder]", root).value }).catch(() => null);
    e.target.disabled = false;
    $(".lm-read-note", root).textContent = "";
    if (!d || d.cancelled) return;
    $("[name=folder]", root).value = d.folder;
    MODAL.dirty = true;
    if (d.has_manifest) $(".lm-read", root).click();
    else $(".lm-read-note", root).textContent = "No pixel-host.json in that folder: fill in the fields yourself.";
  };
  $(".lm-read", root).onclick = async () => {
    const d = await call("POST", "local-models/read-folder", { folder: $("[name=folder]", root).value }).catch(() => null);
    if (!d) return;
    for (const [k, v] of Object.entries(d)) { const f = $(`[name=${k}]`, root); if (f && k !== "folder") f.value = Array.isArray(v) ? v.join(", ") : v; }
    $(".lm-pagepath", root).hidden = $("[name=type]", root).value !== "page";
    $(".lm-read-note", root).textContent = `Filled in from ${d.folder_path}/pixel-host.json`;
    MODAL.dirty = true;
  };
}

// ---- Catalog → Audios: your music and voiceovers (user-data/media/audio/). They play only when you press play.
const AUD_SORTS = { newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")], name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)],
  short: ["Shortest first", (a, b) => a.duration - b.duration], long: ["Longest first", (a, b) => b.duration - a.duration] };
const audKind = (a) => a.kind === "voice" ? ["🎙", "Voiceover"] : a.kind === "effect" ? ["🔊", "Sound effect"] : ["🎵", "Music"];
// Your audio as cards (the same files in Catalog → Audios): its kind, length, a play
// button (nothing loads until you press it), its licence and credit; ⋮ for the rest.
// A scene's voice made for a video (by the studio, or an agent: "<video> · scene n voice") is in the same list, tagged
// "scene voice"; searching a video's title finds its voices.
const isSceneVoice = (a) => a.kind === "voice" && (!!a.reel || / · scene \d+ voice$/.test(a.name || ""));
const sceneVoiceVideo = (a) => (a.reel && S.reels.find((r) => r.id === a.reel)?.title) || String(a.name || "").replace(/ · scene \d+ voice$/, "") || "Other";
const AUD_AUTO = ["music", "sound effect", "voiceover", "scene voice", "openverse", "needs credit"];
const audTagsOf = (a) => [audKind(a)[1].toLowerCase(), ...(isSceneVoice(a) ? ["scene voice"] : []), ...(a.source === "openverse" ? ["openverse"] : []),
  ...(a.license && !["cc0", "pdm"].includes(a.license) ? ["needs credit"] : []), ...(a.tags || [])];
let SHOW_HIDDEN_AUD = false, SHOW_HIDDEN_VID = false;   // Catalog → Audios / Videos: also the hidden ones
function audioLibrary() {
  const atab = mTab("audio"), every = (S.audio || []).filter((x) => inMTab("audio", atab, x)), hiddenN = every.filter((a) => a.hidden).length, everything = SHOW_HIDDEN_AUD ? every : every.filter((a) => !a.hidden), tf = tagFilter("aud", everything, audTagsOf);
  const sort = AUD_SORTS[prefs.audsort] ? prefs.audsort : "newest";
  const list = tf.list.filter((a) => matches("aud", [mediaText(a), a.note, a.license, ...audTagsOf(a), isSceneVoice(a) ? sceneVoiceVideo(a) : ""].join(" "))).sort(AUD_SORTS[sort][1]);
  const card = (a) => { const [ic, kn] = audKind(a); return `<div class="au-card" data-aud="${esc(a.id)}">
      <div class="au-top"><button type="button" class="au-play" data-tip="Play" aria-label="Play">▶</button>
        <div class="grow" style="min-width:0"><div class="au-title" data-tip="${esc(a.name)}">${esc(a.name)}${a.hidden ? ` <span class="badge im-hid">hidden</span>` : ""}</div><div class="muted au-sub">${ic} ${kn} · ${secs(a.duration)} s</div>${(a.tags || []).length ? `<div class="au-tags">${a.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}</div>
        <button type="button" class="ghost small au-edit" data-tip="Edit: details, accuracy score" aria-label="Edit ${esc(a.name)}">✎ Edit</button></div>
      <div class="au-bar"><i></i></div>
      ${a.license ? `<div class="au-lic"><a class="badge ${a.license_warning ? "waiting" : "ready"}" href="${esc(a.license_url || "#")}" target="_blank" rel="noopener" data-tip="${esc(a.license_warning || (a.license === "by" ? "Fine for monetised videos; credit the creator" : "Fine for monetised videos, no credit needed"))}">${esc(ovLicence(a))}</a>
        <span class="muted">${a.creator ? `by ${esc(a.creator)}` : ""} · Openverse</span></div>` : `<div class="au-lic muted">${esc(a.note || "your file")}</div>`}
      ${a.license_warning ? `<div class="ov-warn">⚠ ${esc(a.license_warning)}</div>` : ""}</div>`; };
  const pg = pageOf("aud", list), bar = pageBar("aud", pg, list.length);
  return `<div class="card nofold" id="aud-lib">${mTabsBar("audio")}<div class="row between" style="margin-top:10px"><h3>${atab ? esc(atab.name) : "Your audio"}</h3>
      <span class="row" style="gap:8px"><span class="muted" style="font-size:12px">${everything.length} file${everything.length === 1 ? "" : "s"}</span>
        <button type="button" class="small" id="au-add" data-tip="Upload audio files, or find free music and sounds on Openverse">＋ Add audio</button></span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden sounds"><input type="checkbox" id="au-hidden" ${SHOW_HIDDEN_AUD ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("aud", "Search names, descriptions, aliases, tags…")}
      <select class="au-sort" aria-label="Sort" style="width:auto">${Object.entries(AUD_SORTS).map(([k, [l]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${l}</option>`).join("")}</select></div>
    <span class="muted" id="au-note" style="font-size:12px"></span>
    ${tf.html}
    ${everything.length ? `<div data-pg-anchor="aud"></div>${bar}<div class="card-grid au-grid">${pg.items.map(card).join("") || `<div class="empty">Nothing matches.</div>`}</div>${bar}`
      : `<div class="empty">No audio yet. Press ＋ to add music you may use or a voiceover, or find free ones with Openverse.</div>`}</div>`;
}
let auPlaying = null;
// Stops a sound and lets its file go (memory too), so only the one being played is ever loaded.
function dropAudio(a) { if (!a) return; a.pause(); a.removeAttribute("src"); a.load(); }
function wireAudioLibrary() {
  const again = () => { dropAudio(auPlaying); auPlaying = null; delete PG.aud; render(); };   // a new tag, search or order starts at page 1
  wireTagFilter("aud", again);
  wireSearch("aud", again);
  $("#au-hidden")?.addEventListener("change", (e) => { SHOW_HIDDEN_AUD = e.target.checked; again(); });
  $(".au-sort")?.addEventListener("change", (e) => { prefs.audsort = e.target.value; savePrefs(); again(); });
  wirePageBars($("#aud-lib"), () => { dropAudio(auPlaying); auPlaying = null; render(); });
  wireSourceButtons($("#aud-lib"));
  $("#au-add").onclick = () => addDialog("audio");
  wireMTabs("audio", () => { dropAudio(auPlaying); auPlaying = null; render(); });
  $$(".au-card").forEach((card) => {
    const id = card.dataset.aud, a = (S.audio || []).find((x) => x.id === id);
    $(".au-play", card).onclick = (e) => {   // one at a time; the file loads only now
      const b = e.currentTarget;
      if (auPlaying?.dataset.id === id && !auPlaying.paused) { auPlaying.pause(); return; }
      dropAudio(auPlaying);
      auPlaying = new Audio("/" + a.url.split("/").map(encodeURIComponent).join("/")); auPlaying.dataset.id = id;
      const bar = $(".au-bar i", card);
      auPlaying.ontimeupdate = () => { bar.style.width = (auPlaying.currentTime / (auPlaying.duration || a.duration || 1) * 100) + "%"; };
      auPlaying.onplay = () => { $$(".au-play").forEach((x) => { x.textContent = "▶"; }); b.textContent = "⏸"; card.classList.add("playing"); };
      auPlaying.onpause = () => { b.textContent = "▶"; card.classList.remove("playing"); };
      auPlaying.onended = () => { b.textContent = "▶"; card.classList.remove("playing"); bar.style.width = "0"; const done = auPlaying; auPlaying = null; dropAudio(done); };
      auPlaying.play().catch(() => toast("Couldn't play it"));
    };
    $(".au-edit", card).onclick = () => mediaEdit("audio", id);
  });
}
// ---- Openverse (settings.txt → openverseApi): free, openly licensed music, sound effects and ambience. The studio
// searches and downloads (the page never talks to Openverse); saved files go into your audio with their licence and
// credit. Only licences that allow commercial use and changes are shown unless you tick "all licences".
const OV = { q: "", category: "", length: "", all: false, page: 1, results: null, busy: false, error: "", count: 0, pages: 0, source: "", exclude: "", ext: "", ltype: false, related: "" };
const ovLicence = (x) => `${String(x.license || "").toUpperCase()}${x.license_version && x.license !== "cc0" && x.license !== "pdm" ? " " + x.license_version : ""}`;
function openverseBox() {
  return `<div class="card" id="ov-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Openverse: free music &amp; sounds</h3>${help("Openverse is WordPress's free search of over 800,000 openly licensed audio files: music, sound effects, ambience. No account, no limit in the studio (Openverse itself allows a limited number of searches an hour). Press ▶ to listen; Save puts it in your audio with its licence and credit. By default only CC0, Public Domain and CC BY are shown: they allow monetised videos and changes. CC BY needs its credit line in your caption or description (it's kept with the file: Copy credit). Openverse asks you to double-check each licence on the source page (↗).")}</div></div>
    <div class="ov-ctl">${ovControls()}</div><div class="ov-res">${ovResults()}</div></div>`;
}
const ovControls = () => `<div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
    <input type="search" class="ov-q" value="${esc(OV.q)}" placeholder="e.g. temple bells, calm flute, whoosh" style="flex:1;min-width:200px" data-nodirty>
    <select class="ov-cat" style="width:auto"><option value="">Everything</option><option value="music" ${OV.category === "music" ? "selected" : ""}>Music</option><option value="sound_effect" ${OV.category === "sound_effect" ? "selected" : ""}>Sound effects</option></select>
    <select class="ov-len" style="width:auto"><option value="">Any length</option><option value="short" ${OV.length === "short" ? "selected" : ""}>Short (under 30 s)</option><option value="medium" ${OV.length === "medium" ? "selected" : ""}>Medium (30 s–2 min)</option><option value="long" ${OV.length === "long" ? "selected" : ""}>Long (over 2 min)</option></select>
    <label class="check" style="margin:0" data-tip="Also show licences with limits (non-commercial, no changes, share-alike). They're marked, and saving one asks first."><input type="checkbox" class="ov-all" ${OV.all ? "checked" : ""}> All licences</label>
    <button type="button" class="ov-go">Search</button></div>
  <details class="clip-prompt src-more"><summary>More filters${moreCount([OV.source, OV.exclude, OV.ext, OV.ltype])}</summary>
    <div class="src-grid">
      <label>From</label><span class="row" style="gap:6px;flex-wrap:wrap"><select class="ov-src" style="width:auto">${[["", "Any source"], ["jamendo", "Jamendo (music)"], ["freesound", "Freesound (sound effects)"], ["wikimedia_audio", "Wikimedia"]].map(([k, l]) => `<option value="${k}" ${OV.source === k ? "selected" : ""}>${l}</option>`).join("")}${OV.source && !["jamendo", "freesound", "wikimedia_audio"].includes(OV.source) ? `<option selected>${esc(OV.source)}</option>` : ""}</select>
        <input class="ov-ex" placeholder="leave out sources, e.g. freesound" value="${esc(OV.exclude)}" style="flex:1;min-width:150px"></span>
      <label>File type</label><select class="ov-ext" style="width:auto">${[["", "Any"], ["mp3", "MP3"], ["wav", "WAV"], ["ogg", "OGG"], ["flac", "FLAC"]].map(([k, l]) => `<option value="${k}" ${OV.ext === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label>Use</label><label class="check" style="margin:0" data-tip="Only licences that allow monetised videos and changes (matters when All licences is ticked)"><input type="checkbox" class="ov-lt" ${OV.ltype ? "checked" : ""}> commercial use and changes allowed</label>
    </div></details>`;
function ovResults() {
  if (OV.busy) return `<div class="muted" style="margin-top:10px">Searching Openverse…</div>`;
  if (OV.error) return `<div class="err" style="margin-top:10px">${esc(OV.error)}</div>`;
  if (!OV.results) return `<div class="muted" style="font-size:12px;margin-top:8px">Search to see results here.</div>`;
  if (!OV.results.length) return `<div class="empty">Nothing found. Try other words${OV.all ? "" : ", or tick All licences"}.</div>`;
  const saved = new Set((S.audio || []).map((a) => a.openverse_id).filter(Boolean));
  return `${OV.related ? `<div class="row" style="gap:8px;margin-top:8px"><span class="muted" style="font-size:12px">More like “${esc(OV.related)}”</span><button type="button" class="ghost small ov-back">← Back to the search</button></div>` : ""}
    <div class="muted" style="font-size:12px;margin:8px 0">${OV.related ? `${OV.results.length} like it` : `${OV.count} found · page ${OV.page} of ${OV.pages || 1}`}</div>
    ${OV.results.map((x) => `<div class="ov-row" data-ov="${esc(x.id)}">
      <button type="button" class="ghost small icon-only ov-play" data-tip="Listen" aria-label="Listen">▶</button>
      <div class="grow" style="min-width:0"><div class="ov-title">${esc(x.title)}</div>
        <div class="muted" style="font-size:12px">${x.creator ? `by ${esc(x.creator)} · ` : ""}${secs(x.duration)} s · ${esc(x.category ? x.category.replace("_", " ") : "audio")} · ${esc(x.source || "")}
          ${x.landing ? ` · <a href="${esc(x.landing)}" target="_blank" rel="noopener">source ↗</a>` : ""} · <a href="#" class="ov-like" data-tip="Find more like this one">more like this</a></div>
        ${(x.genres || []).length || (x.tags || []).length ? `<div class="ov-tags">${[...(x.genres || []).map((g) => `<span class="tag-chip small">${esc(g)}</span>`), ...(x.tags || []).slice(0, 5).map((t) => `<span class="tag-chip small muted-chip">${esc(t.name)}</span>`)].join("")}</div>` : ""}
        ${x.warning ? `<div class="ov-warn">⚠ ${esc(x.warning)}</div>` : ""}</div>
      <a class="badge ${x.safe ? "ready" : "waiting"}" href="${esc(x.license_url || "#")}" target="_blank" rel="noopener" data-tip="${x.safe ? (x.license === "by" ? "Fine for monetised videos; credit the creator" : "Fine for monetised videos, no credit needed") : "Has limits: check before using"}">${esc(ovLicence(x))}</a>
      ${saved.has(x.id) ? `<span class="badge ready">saved</span>` : `<button type="button" class="small ov-save">Save</button>`}</div>`).join("")}
    <div class="row" style="gap:6px;margin-top:8px">${OV.page > 1 ? `<button type="button" class="ghost small ov-prev">← Previous</button>` : ""}${OV.page < (OV.pages || 1) ? `<button type="button" class="ghost small ov-next">Next →</button>` : ""}</div>`;
}
let ovAudio = null;
function wireOpenverse() {
  const box = $("#ov-box");
  if (!box) return;
  const redraw = () => { $(".ov-res", box).innerHTML = ovResults(); wireRows(); };
  const search = async (page = 1) => {
    OV.q = $(".ov-q", box).value.trim(); OV.category = $(".ov-cat", box).value; OV.length = $(".ov-len", box).value; OV.all = $(".ov-all", box).checked;
    Object.assign(OV, { source: $(".ov-src", box).value, exclude: $(".ov-ex", box).value.trim(), ext: $(".ov-ext", box).value, ltype: $(".ov-lt", box).checked, related: "" });
    if (!OV.q) return toast("Type what to search for.");
    Object.assign(OV, { busy: true, error: "", page }); redraw();
    const qs = new URLSearchParams({ q: OV.q, page: String(page), ...(OV.category ? { category: OV.category } : {}), ...(OV.length ? { length: OV.length } : {}), ...(OV.all ? { all: "1" } : {}),
      ...(OV.source ? { source: OV.source } : {}), ...(OV.exclude ? { excluded_source: OV.exclude.replace(/\s+/g, "") } : {}), ...(OV.ext ? { extension: OV.ext } : {}), ...(OV.ltype ? { license_type: "commercial,modification" } : {}) });
    try {
      const r = await fetch("/api/openverse/search?" + qs), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(OV, { results: d.results, count: d.count, pages: d.pages });
    } catch (e) { OV.error = e.message; OV.results = null; }
    OV.busy = false; redraw();
  };
  $(".ov-go", box).onclick = () => search(1);
  $(".ov-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); search(1); } };
  const wireRows = () => {
    $(".ov-prev", box)?.addEventListener("click", () => search(OV.page - 1));
    $(".ov-back", box)?.addEventListener("click", () => search(OV.page));
    $$(".ov-like", box).forEach((a) => a.onclick = async (e) => {   // more like this one (Openverse's own "related")
      e.preventDefault();
      const x = OV.results.find((y) => y.id === a.closest(".ov-row").dataset.ov);
      Object.assign(OV, { busy: true, error: "" }); redraw();
      try { const r = await fetch("/api/openverse/related?" + new URLSearchParams({ kind: "audio", id: x.id })), d = await r.json(); if (!r.ok) throw new Error(d.error || "Couldn't ask Openverse");
        Object.assign(OV, { results: d.results, related: x.title }); } catch (err) { OV.error = err.message; }
      OV.busy = false; redraw();
    });
    $(".ov-next", box)?.addEventListener("click", () => search(OV.page + 1));
    $$(".ov-row", box).forEach((row) => {
      const x = OV.results.find((y) => y.id === row.dataset.ov);
      $(".ov-play", row).onclick = (e) => {   // one preview at a time, streamed from the source only when you press it
        const b = e.currentTarget;
        if (ovAudio && ovAudio.dataset.id === x.id && !ovAudio.paused) { ovAudio.pause(); b.textContent = "▶"; return; }
        dropAudio(ovAudio); $$(".ov-play", box).forEach((y) => { y.textContent = "▶"; });
        ovAudio = new Audio(x.preview); ovAudio.dataset.id = x.id;
        ovAudio.play().then(() => { b.textContent = "⏸"; }).catch(() => toast("Couldn't play it here; open its source page ↗"));
        ovAudio.onended = () => { b.textContent = "▶"; const done = ovAudio; ovAudio = null; dropAudio(done); };
      };
      $(".ov-save", row)?.addEventListener("click", async (e) => {
        if (!x.safe && !confirm(`“${x.title}” is ${ovLicence(x)}: ${x.warning}\n\nSave it anyway? Only if you've checked it's fine for how you'll use it.`)) return;
        e.target.disabled = true; e.target.textContent = "Saving…";
        const d = await call("POST", "openverse/save", { id: x.id, q: OV.q, ...(x.safe ? {} : { allow: true }) }).catch(() => null);
        if (!d) { e.target.disabled = false; e.target.textContent = "Save"; return; }
        toast(d.existing ? "Already in your audio" : `Saved “${d.audio.name}” to your audio${x.license === "by" ? " (credit line kept with it)" : ""}`);
        e.target.replaceWith(Object.assign(document.createElement("span"), { className: "badge ready", textContent: "saved" }));
      });
    });
  };
  wireRows();
}

// ---- Wikimedia Commons (Catalog → Images): free pictures and SVG drawings, saved
// into your images with their licence and credit. Only free-to-use licences; SVGs are kept as code.
const CM = { q: "", type: "svg", shape: "any", license: "free", logos: false, tags: "", offsets: [0], next: null, results: null, hidden: 0, busy: false, error: "",
  quality: "", minw: "", minh: "", cat: "", deep: false, depicts: "", depictsName: "", depictsList: [], plain: true, not: "", note: "", searched: "", bare: false };
// No background (for props): a search result's transparent, true | false | null (not checked).
const bareBadge = (x) => x.transparent === true ? `<span class="badge ready" data-tip="No background: it can be a prop (a scene's thing or character)">no background</span>` : x.transparent === false ? `<span class="badge" data-tip="It has a background: fine for a place, not for a prop">has background</span>` : "";

// How many of a box's narrower filters are set (shown beside "More filters").
const moreCount = (xs) => xs.filter(Boolean).length ? ` <span class="badge">${xs.filter(Boolean).length} set</span>` : "";
function commonsBox() {
  return `<div class="card" id="cm-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Wikimedia Commons: free pictures &amp; SVG drawings</h3>${help("Wikimedia Commons is the free media library behind Wikipedia: over 100 million pictures, photos and SVG drawings. Search it here and save what you need into your images, with its licence, author and credit line kept beside it. Only free-to-use licences are shown: CC0 and public domain (no credit needed) and CC BY (credit the author; the credit line is kept). The Licence list narrows it (no credit needed, CC0 only, CC BY only…); share-alike (CC BY-SA) and files that look like a brand's logo (Logos too) only when you choose them, and saving one asks first. Everything you save is tagged “wikimedia commons”. SVGs are saved as their code, so they stay sharp, can be tagged as characters, places or things, and a drawn character can be rigged.")}</div>
      <a href="https://commons.wikimedia.org" target="_blank" rel="noopener" class="small">commons.wikimedia.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="cm-q" value="${esc(CM.q)}" placeholder="e.g. moon, rocket, village house, cartoon cat" style="flex:1;min-width:200px" data-nodirty>
      <select class="cm-type" style="width:auto" data-tip="What kind of file">${[["svg", "SVG drawings"], ["png", "PNG pictures"], ["photo", "Photos (JPEG)"], ["any", "Any picture"]].map(([k, l]) => `<option value="${k}" ${CM.type === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cm-shape" style="width:auto" data-tip="Its shape: tall ones fit 9:16 backgrounds">${[["any", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square-ish"]].map(([k, l]) => `<option value="${k}" ${CM.shape === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cm-lic" style="width:auto" data-tip="Which licences to show. Only free-to-use ones are ever offered; share-alike is marked and asks before saving.">${[["free", "Free to use (CC0, public domain, CC BY)"], ["nocredit", "No credit needed (CC0, public domain)"], ["cc0", "CC0 only"], ["pd", "Public domain only"], ["by", "CC BY only (credit kept)"], ["by-sa", "Share-alike only (CC BY-SA)"], ["all", "All free, with share-alike"]].map(([k, l]) => `<option value="${k}" ${CM.license === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label class="check" style="margin:0" data-tip="Also show files that look like a brand's logo: a logo can be a trademark even when the file is free. They're marked, and saving one asks first."><input type="checkbox" class="cm-logos" ${CM.logos ? "checked" : ""}> Logos too</label>
      <button type="button" class="cm-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([CM.quality, CM.minw, CM.minh, CM.cat, CM.depicts, CM.not, CM.bare])}</summary>
      <div class="src-grid">
        <label>For props</label><label class="check" style="margin:0" data-tip="Only pictures without a background, to use as a scene's thing or character: SVG drawings, and PNGs whose edges are see-through (each is checked once; a slower search)"><input type="checkbox" class="cm-bare" ${CM.bare ? "checked" : ""}> Background-less only</label>
        <label>Quality</label><select class="cm-quality" data-tip="Pictures Commons' community has judged good">${[["", "Any"], ["quality", "Quality images"], ["featured", "Featured pictures (the very best)"]].map(([k, l]) => `<option value="${k}" ${CM.quality === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>At least</label><span class="row" style="gap:6px"><input class="cm-minw" type="number" min="0" max="99999" placeholder="width" value="${esc(CM.minw)}" style="width:90px"> × <input class="cm-minh" type="number" min="0" max="99999" placeholder="height" value="${esc(CM.minh)}" style="width:90px"> px
          <button type="button" class="ghost small cm-bgpreset" data-tip="Big enough for a 9:16 background: at least 1900 px high, a photo, quality images">Background preset</button></span>
        <label>Category</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-cat" placeholder="e.g. Moon drawings" value="${esc(CM.cat)}" style="flex:1;min-width:160px">
          <label class="check" style="margin:0" data-tip="Its sub-categories too (a very big tree falls back to the category alone)"><input type="checkbox" class="cm-deep" ${CM.deep ? "checked" : ""}> and its sub-categories</label></span>
        <label>Shows</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="cm-dep-q" placeholder="what the picture shows, e.g. cat" value="${esc(CM.depictsName)}" style="flex:1;min-width:160px">
          <button type="button" class="ghost small cm-dep-find" data-tip="Find it on Wikidata, then pick the right one">Find</button>
          <select class="cm-dep" style="width:auto"><option value="">Anything</option>${CM.depictsList.map((x) => `<option value="${esc(x.id)}" ${CM.depicts === x.id ? "selected" : ""}>${esc(x.label)}${x.description ? ` (${esc(short(x.description, 40))})` : ""}</option>`).join("")}${CM.depicts && !CM.depictsList.some((x) => x.id === CM.depicts) ? `<option value="${esc(CM.depicts)}" selected>${esc(CM.depicts)}</option>` : ""}</select></span>
        <label>Leave out</label><span class="row" style="gap:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" class="cm-plain" ${CM.plain ? "checked" : ""}> diagrams, maps, charts and logos</label>
          <input class="cm-not" placeholder="other words, with commas" value="${esc(CM.not)}" style="flex:1;min-width:140px"></span>
      </div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow cm-tags">${tagEditor("cm_tags", CM.tags)}</div></div>
    <div class="cm-res">${cmResults()}</div></div>`;
}
const cmLicence = (x) => x.license === "cc0" ? "CC0" : x.license === "pd" ? "Public domain" : x.license_name || x.license.toUpperCase();
function cmResults() {
  if (CM.busy) return `<div class="muted" style="margin-top:10px">Searching Wikimedia Commons…${CM.bare ? " (and checking which have no background)" : ""}</div>`;
  if (CM.error) return `<div class="err" style="margin-top:10px">${esc(CM.error)}</div>`;
  if (!CM.results) return `<div class="muted" style="font-size:12px;margin-top:8px">Search to see results here.</div>`;
  const saved = new Set((S.images || []).map((x) => x.commons_title).filter(Boolean));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${CM.results.length} shown${CM.hidden ? ` · ${CM.hidden} left out (licence${CM.bare ? ", shape or background" : " or shape"})` : ""}${CM.note && !/with a background/.test(CM.note) ? ` · ${esc(CM.note)}` : ""}</div>
    ${CM.results.length ? `<div class="cm-grid">${CM.results.map((x) => `<div class="cm-card ${x.mime === "image/svg+xml" ? "is-svg" : ""}" data-cm="${esc(x.title)}">
      <a href="${esc(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on Commons"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.name, x.description, (x.categories || []).length ? "Categories: " + x.categories.join(", ") : ""].filter(Boolean).join(" · "))}">${esc(x.name)}</div>
        <div class="muted cm-sub">${x.mime === "image/svg+xml" ? "SVG" : x.mime === "image/png" ? "PNG" : "JPEG"} · ${x.width}×${x.height}${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        ${bareBadge(x) ? `<div class="cm-sub">${bareBadge(x)}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto"><a class="badge ${x.safe ? "ready" : "waiting"}" href="${esc(x.license_url || x.landing)}" target="_blank" rel="noopener" data-tip="${esc(x.safe ? (x.license === "by" ? "Free to use; credit the author (the credit line is kept)" : "Free to use, no credit needed") : x.warning)}">${esc(cmLicence(x))}</a>
          <span class="grow"></span>${saved.has(x.title) ? `<span class="badge ready">saved</span>` : `<button type="button" class="small cm-save">Save</button>`}</div></div></div>`).join("")}</div>`
      : `<div class="empty">Nothing found. Try other words${CM.type === "svg" ? ", or another kind of file" : ""}${CM.license === "free" || CM.license === "all" ? "" : ", or another licence"}.</div>`}
    <div class="row" style="gap:6px;margin-top:8px">${CM.offsets.length > 1 ? `<button type="button" class="ghost small cm-prev">← Previous</button>` : ""}${CM.next != null ? `<button type="button" class="ghost small cm-next">More →</button>` : ""}</div>`;
}
function wireCommons() {
  const box = $("#cm-box");
  if (!box) return;
  wireTagEditors($(".cm-tags", box));
  $("[name=cm_tags]", box).addEventListener("input", (e) => { CM.tags = e.target.value; });
  const redraw = () => { $(".cm-res", box).innerHTML = cmResults(); wireRows(); };
  const search = async (offset) => {
    CM.q = $(".cm-q", box).value.trim(); CM.type = $(".cm-type", box).value; CM.shape = $(".cm-shape", box).value; CM.license = $(".cm-lic", box).value; CM.logos = $(".cm-logos", box).checked;
    Object.assign(CM, { quality: $(".cm-quality", box).value, minw: $(".cm-minw", box).value.trim(), minh: $(".cm-minh", box).value.trim(), cat: $(".cm-cat", box).value.trim(),
      deep: $(".cm-deep", box).checked, depicts: $(".cm-dep", box).value, plain: $(".cm-plain", box).checked, not: $(".cm-not", box).value.trim(), bare: $(".cm-bare", box).checked });
    if (!CM.q) return toast("Type what to search for.");
    Object.assign(CM, { busy: true, error: "" }); redraw();
    const qs = new URLSearchParams({ q: CM.q, type: CM.type, shape: CM.shape, license: CM.license, offset: String(offset), ...(CM.logos ? { logos: "1" } : {}),
      ...(CM.quality ? { quality: CM.quality } : {}), ...(CM.minw ? { minw: CM.minw } : {}), ...(CM.minh ? { minh: CM.minh } : {}), ...(CM.cat ? { cat: CM.cat } : {}),
      ...(CM.cat && CM.deep ? { deep: "1" } : {}), ...(CM.depicts ? { depicts: CM.depicts } : {}), ...(CM.plain ? { plain: "1" } : {}), ...(CM.not ? { not: CM.not } : {}), ...(CM.bare ? { transparent: "1" } : {}) });
    try {
      const r = await fetch("/api/commons/search?" + qs), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(CM, { results: d.results, hidden: d.hidden, next: d.next, note: d.note || "", searched: d.searched || "" });
    } catch (e) { CM.error = e.message; CM.results = null; }
    CM.busy = false; redraw();
  };
  $(".cm-go", box).onclick = () => { CM.offsets = [0]; search(0); };
  $(".cm-bgpreset", box).onclick = () => { $(".cm-minh", box).value = 1900; $(".cm-quality", box).value = "quality"; $(".cm-type", box).value = "photo"; $(".cm-shape", box).value = "tall"; };
  const findDepicts = async () => {   // Wikidata items by that name: pick the one meant
    const w = $(".cm-dep-q", box).value.trim(); if (!w) return;
    const r = await fetch("/api/commons/depicts?" + new URLSearchParams({ q: w })), d = await r.json().catch(() => ({}));
    if (!r.ok) return toast(d.error || "Couldn't look it up");
    CM.depictsName = w; CM.depictsList = d.results || [];
    const sel = $(".cm-dep", box);
    sel.innerHTML = `<option value="">Anything</option>${CM.depictsList.map((x) => `<option value="${esc(x.id)}">${esc(x.label)}${x.description ? ` (${esc(short(x.description, 40))})` : ""}</option>`).join("")}`;
    sel.value = "";   // never picked for you: Wikidata's matches are loose (an exact name can be an obscure item)
    if (CM.depictsList.length) { sel.focus(); sel.showPicker?.(); }
    toast(CM.depictsList.length ? `Found ${CM.depictsList.length}: pick the one you mean in the list` : "Nothing found by that name");
  };
  $(".cm-dep-find", box).onclick = findDepicts;
  $(".cm-dep-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); findDepicts(); } };
  $(".cm-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); CM.offsets = [0]; search(0); } };
  const wireRows = () => {
    $(".cm-next", box)?.addEventListener("click", () => { CM.offsets.push(CM.next); search(CM.next); });
    $(".cm-prev", box)?.addEventListener("click", () => { CM.offsets.pop(); search(CM.offsets.at(-1)); });
    $$(".cm-card", box).forEach((card) => {
      const x = CM.results.find((y) => y.title === card.dataset.cm);
      $(".cm-save", card)?.addEventListener("click", async (e) => {
        if (!x.safe && !confirm(`“${x.name}” is ${cmLicence(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`)) return;
        e.target.disabled = true; e.target.textContent = "Saving…";
        const d = await call("POST", "commons/save", { title: x.title, tags: CM.tags, q: CM.q, ...(x.safe ? {} : { allow: true }) }).catch(() => null);
        if (!d) { e.target.disabled = false; e.target.textContent = "Save"; return; }
        toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images${d.image.kind === "svg" ? " (as SVG code)" : ""}${x.license === "by" || x.license === "by-sa" ? ", credit line kept" : ""}`);
        e.target.replaceWith(Object.assign(document.createElement("span"), { className: "badge ready", textContent: "saved" }));
      });
    });
  };
  wireRows();
}

// ---- Openverse pictures (Catalog → Images): free photos, illustrations and artwork, saved into your images with their
// licence, credit and tags. Searched and saved by the studio (GET openverse/images/search, POST openverse/images/save).
const OI = { q: "", category: "", shape: "", size: "", ext: "", all: false, source: "", exclude: "", tags: "", page: 1, pages: 0, count: 0, results: null, busy: false, error: "", related: "", bare: false, hidden: 0 };
function ovImagesBox() {
  const opt = (v, list) => list.map(([k, l]) => `<option value="${k}" ${v === k ? "selected" : ""}>${l}</option>`).join("");
  return `<div class="card" id="oi-box"><div class="row between"><div class="row" style="gap:6px"><h3>Openverse: free photos &amp; illustrations</h3>${help("Openverse (by WordPress) searches hundreds of millions of openly licensed pictures from Flickr, museums, Wikimedia and more. By default only CC0, Public Domain and CC BY (free for monetised videos; CC BY needs its credit, which is kept) are shown. Save puts one in your images with its licence, credit and tags.")}</div>
      <a href="https://openverse.org" target="_blank" rel="noopener" class="small">openverse.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="oi-q" value="${esc(OI.q)}" placeholder="e.g. temple at night, banana, planet" style="flex:1;min-width:200px" data-nodirty>
      <select class="oi-cat" style="width:auto">${opt(OI.category, [["", "Any kind"], ["photograph", "Photos"], ["illustration", "Illustrations"], ["digitized_artwork", "Artwork"]])}</select>
      <select class="oi-shape" style="width:auto" data-tip="Tall ones fit 9:16 backgrounds">${opt(OI.shape, [["", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"], ["square", "Square"]])}</select>
      <select class="oi-size" style="width:auto">${opt(OI.size, [["", "Any size"], ["large", "Large"], ["medium", "Medium"], ["small", "Small"]])}</select>
      <label class="check" style="margin:0" data-tip="Also show licences with limits (non-commercial, no changes, share-alike). They're marked, and saving one asks first."><input type="checkbox" class="oi-all" ${OI.all ? "checked" : ""}> All licences</label>
      <button type="button" class="oi-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([OI.ext, OI.source, OI.exclude, OI.bare])}</summary>
      <div class="src-grid">
        <label>For props</label><label class="check" style="margin:0" data-tip="Only pictures without a background, to use as a scene's thing or character: SVGs, and PNGs whose edges are see-through (each is checked once; a slower search). Pick PNG or SVG as the file type for more of them."><input type="checkbox" class="oi-bare" ${OI.bare ? "checked" : ""}> Background-less only</label>
        <label>File type</label><select class="oi-ext" style="width:auto">${opt(OI.ext, [["", "Any"], ["jpg", "JPEG"], ["png", "PNG"], ["svg", "SVG"], ["gif", "GIF"]])}</select>
        <label>From</label><span class="row" style="gap:6px;flex-wrap:wrap"><input class="oi-src" placeholder="only these sources, e.g. flickr,wikimedia" value="${esc(OI.source)}" style="flex:1;min-width:150px">
          <input class="oi-ex" placeholder="leave out sources" value="${esc(OI.exclude)}" style="flex:1;min-width:120px"></span>
      </div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow oi-tags">${tagEditor("oi_tags", OI.tags)}</div></div>
    <div class="oi-res">${oiResults()}</div></div>`;
}
function oiResults() {
  if (OI.busy) return `<div class="muted" style="margin-top:10px">Searching Openverse…${OI.bare ? " (and checking which have no background)" : ""}</div>`;
  if (OI.error) return `<div class="err" style="margin-top:10px">${esc(OI.error)}</div>`;
  if (!OI.results) return `<div class="muted" style="font-size:12px;margin-top:8px">Search to see results here.</div>`;
  const saved = new Set((S.images || []).map((x) => x.openverse_id).filter(Boolean));
  return `${OI.related ? `<div class="row" style="gap:8px;margin-top:8px"><span class="muted" style="font-size:12px">More like “${esc(OI.related)}”</span><button type="button" class="ghost small oi-back">← Back to the search</button></div>` : ""}
    <div class="muted" style="font-size:12px;margin:8px 0">${OI.related ? `${OI.results.length} like it` : `${OI.count} found · page ${OI.page} of ${OI.pages || 1}${OI.hidden ? ` · ${OI.hidden} on this page left out (with a background, or couldn't be checked)` : ""}`}</div>
    ${OI.results.length ? `<div class="cm-grid">${OI.results.map((x) => `<div class="cm-card" data-oi="${esc(x.id)}">
      <a href="${esc(x.landing || x.url)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.title, (x.tags || []).map((t) => t.name).join(", ")].filter(Boolean).join(" · "))}">${esc(x.title)}</div>
        <div class="muted cm-sub">${esc((x.filetype || "").toUpperCase())}${x.width ? ` · ${x.width}×${x.height}` : ""}${x.source ? ` · ${esc(x.source)}` : ""}${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        <div class="muted cm-sub"><a href="#" class="oi-like" data-tip="Find more like this one">more like this</a>${bareBadge(x) ? ` ${bareBadge(x)}` : ""}</div>
        <div class="row" style="gap:4px;margin-top:auto"><a class="badge ${x.safe ? "ready" : "waiting"}" href="${esc(x.license_url || "#")}" target="_blank" rel="noopener" data-tip="${esc(x.safe ? (x.license === "by" ? "Free to use; credit the creator (the credit line is kept)" : "Free to use, no credit needed") : x.warning)}">${esc(ovLicence(x))}</a>
          <span class="grow"></span>${saved.has(x.id) ? `<span class="badge ready">saved</span>` : `<button type="button" class="small oi-save">Save</button>`}</div></div></div>`).join("")}</div>`
      : `<div class="empty">Nothing found. Try other words${OI.all ? "" : ", or tick All licences"}.</div>`}
    ${OI.related ? "" : `<div class="row" style="gap:6px;margin-top:8px">${OI.page > 1 ? `<button type="button" class="ghost small oi-prev">← Previous</button>` : ""}${OI.page < (OI.pages || 1) ? `<button type="button" class="ghost small oi-next">Next →</button>` : ""}</div>`}`;
}
function wireOvImages() {
  const box = $("#oi-box");
  if (!box) return;
  wireTagEditors($(".oi-tags", box));
  $("[name=oi_tags]", box).addEventListener("input", (e) => { OI.tags = e.target.value; });
  const redraw = () => { $(".oi-res", box).innerHTML = oiResults(); wireRows(); };
  const search = async (page = 1) => {
    Object.assign(OI, { q: $(".oi-q", box).value.trim(), category: $(".oi-cat", box).value, shape: $(".oi-shape", box).value, size: $(".oi-size", box).value, all: $(".oi-all", box).checked,
      ext: $(".oi-ext", box).value, source: $(".oi-src", box).value.replace(/\s+/g, ""), exclude: $(".oi-ex", box).value.replace(/\s+/g, ""), related: "", bare: $(".oi-bare", box).checked });
    if (!OI.q) return toast("Type what to search for.");
    Object.assign(OI, { busy: true, error: "", page }); redraw();
    const qs = new URLSearchParams({ q: OI.q, page: String(page), ...(OI.category ? { category: OI.category } : {}), ...(OI.shape ? { aspect_ratio: OI.shape } : {}), ...(OI.size ? { size: OI.size } : {}),
      ...(OI.ext ? { extension: OI.ext } : {}), ...(OI.source ? { source: OI.source } : {}), ...(OI.exclude ? { excluded_source: OI.exclude } : {}), ...(OI.all ? { all: "1" } : {}), ...(OI.bare ? { transparent: "1" } : {}) });
    try {
      const r = await fetch("/api/openverse/images/search?" + qs), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(OI, { results: d.results, count: d.count, pages: d.pages, hidden: d.hidden || 0 });
    } catch (e) { OI.error = e.message; OI.results = null; }
    OI.busy = false; redraw();
  };
  $(".oi-go", box).onclick = () => search(1);
  $(".oi-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); search(1); } };
  const wireRows = () => {
    $(".oi-next", box)?.addEventListener("click", () => search(OI.page + 1));
    $(".oi-prev", box)?.addEventListener("click", () => search(OI.page - 1));
    $(".oi-back", box)?.addEventListener("click", () => search(OI.page));
    $$(".cm-card", box).forEach((card) => {
      const x = OI.results.find((y) => y.id === card.dataset.oi);
      $(".oi-like", card)?.addEventListener("click", async (e) => {
        e.preventDefault();
        Object.assign(OI, { busy: true, error: "" }); redraw();
        try { const r = await fetch("/api/openverse/related?" + new URLSearchParams({ kind: "images", id: x.id, ...(OI.all ? { all: "1" } : {}) })), d = await r.json(); if (!r.ok) throw new Error(d.error || "Couldn't ask Openverse");
          Object.assign(OI, { results: d.results, related: x.title }); } catch (err) { OI.error = err.message; }
        OI.busy = false; redraw();
      });
      $(".oi-save", card)?.addEventListener("click", async (e) => {
        if (!x.safe && !confirm(`“${x.title}” is ${ovLicence(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`)) return;
        e.target.disabled = true; e.target.textContent = "Saving…";
        const d = await call("POST", "openverse/images/save", { id: x.id, tags: OI.tags, q: OI.q, ...(x.safe ? {} : { allow: true }) }).catch(() => null);
        if (!d) { e.target.disabled = false; e.target.textContent = "Save"; return; }
        toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images${x.license === "by" ? ", credit line kept" : ""}`);
        e.target.replaceWith(Object.assign(document.createElement("span"), { className: "badge ready", textContent: "saved" }));
      });
    });
  };
  wireRows();
}

// ---- LottieFiles: free animations made by animators (Catalog → Images). A saved one is a picture (its still) plus its
// animation file, and plays as a scene's thing. Searched and saved by the studio (GET lottie/search, POST lottie/save).
const LT = { q: "", sort: "best", ui: false, brands: false, tags: "", afters: [""], next: null, results: null, hidden: 0, busy: false, error: "", maxkb: "", minfps: "", creator: "" };
function lottieBox() {
  return `<div class="card" id="lt-box"><div class="row between"><div class="row" style="gap:6px"><h3>🎞 LottieFiles: free animations</h3>${help("LottieFiles holds thousands of small vector animations made by real animators: a walking elephant, a spinning planet, a launching rocket. Search it here and save what you need into your images: it's kept as a picture (its still) plus its animation, and plays as a scene's thing in previews and in videos made on this Mac. Free ones use the Lottie Simple License: free for commercial use and changes, credit not required (a credit line is kept anyway); the animation itself can't be resold. Hidden unless you ask: user-interface animations (loaders, buttons…) and ones that look like a brand, logo or famous character, since a file is only as safe as whoever uploaded it. Saving one of those asks first. Everything you save is tagged “lottiefiles” and “animated”. Search is fuzzy: only the first results are usually on-topic.")}</div>
      <a href="https://lottiefiles.com" target="_blank" rel="noopener" class="small">lottiefiles.com ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="lt-q" value="${esc(LT.q)}" placeholder="e.g. tiger, rocket, atom, octopus" style="flex:1;min-width:200px" data-nodirty>
      <select class="lt-sort" style="width:auto" data-tip="The order of the results on this page">${[["best", "Best match"], ["downloads", "Most downloaded"], ["likes", "Most liked"]].map(([k, l]) => `<option value="${k}" ${LT.sort === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <label class="check" style="margin:0" data-tip="Also show user-interface animations: loaders, spinners, buttons, ticks, progress bars."><input type="checkbox" class="lt-ui" ${LT.ui ? "checked" : ""}> UI animations too</label>
      <label class="check" style="margin:0" data-tip="Also show ones that look like a brand, logo or famous character. They're marked, and saving one asks first."><input type="checkbox" class="lt-brands" ${LT.brands ? "checked" : ""}> Brands too</label>
      <button type="button" class="lt-go">Search</button></div>
    <details class="clip-prompt src-more"><summary>More filters${moreCount([LT.maxkb, LT.minfps, LT.creator])}</summary>
      <div class="src-grid">
        <label>File size</label><select class="lt-max" style="width:auto" data-tip="Smaller files load and render faster">${[["", "Up to 3 MB"], ["1024", "Up to 1 MB"], ["300", "Up to 300 KB"], ["100", "Up to 100 KB"]].map(([k, l]) => `<option value="${k}" ${LT.maxkb === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Smoothness</label><select class="lt-fps" style="width:auto">${[["", "Any"], ["24", "24 frames a second or more"], ["30", "30 or more"], ["60", "60 (very smooth)"]].map(([k, l]) => `<option value="${k}" ${LT.minfps === k ? "selected" : ""}>${l}</option>`).join("")}</select>
        <label>Animator</label><span class="row" style="gap:6px"><input class="lt-creator" placeholder="only this animator's (username), for one style" value="${esc(LT.creator)}" style="flex:1;min-width:180px"></span>
      </div><div class="muted" style="font-size:11px;margin-top:4px">LottieFiles' search takes only words, so these are worked out by the studio from the results (fewer may be shown).</div></details>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow lt-tags">${tagEditor("lt_tags", LT.tags)}</div></div>
    <div class="lt-res">${ltResults()}</div></div>`;
}
const kb = (n) => n > 1e6 ? `${(n / 1e6).toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1e3))} KB`;
function ltResults() {
  if (LT.busy) return `<div class="muted" style="margin-top:10px">Searching LottieFiles…</div>`;
  if (LT.error) return `<div class="err" style="margin-top:10px">${esc(LT.error)}</div>`;
  if (!LT.results) return `<div class="muted" style="font-size:12px;margin-top:8px">Search to see results here.</div>`;
  const saved = new Set((S.images || []).map((x) => x.lottie_id).filter(Boolean).map(String));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${LT.results.length} shown${LT.hidden ? ` · ${LT.hidden} left out (user-interface, brands, or by the size, smoothness or animator filters)` : ""}</div>
    ${LT.results.length ? `<div class="cm-grid">${LT.results.map((x) => `<div class="cm-card" data-lt="${esc(String(x.id))}">
      <a href="${esc(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on LottieFiles"><img src="${esc(x.gif || x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc(x.name)}">${esc(x.name)}</div>
        <div class="muted cm-sub">${x.size ? kb(x.size) : ""}${x.fps ? ` · ${Math.round(x.fps)} fps` : ""}${x.downloads ? ` · ⬇ ${x.downloads}` : ""}${x.likes ? ` · ♥ ${x.likes}` : ""}</div>
        ${x.creator ? `<div class="muted cm-sub">by ${esc(x.creator)}${x.creator_username ? ` · <a href="#" class="lt-only" data-creator="${esc(x.creator_username)}" data-tip="Search only this animator's work, for one style">only theirs</a>` : ""}</div>` : ""}
        <div class="row" style="gap:4px;margin-top:auto"><a class="badge ${x.safe ? "ready" : "waiting"}" href="${esc(x.license_url)}" target="_blank" rel="noopener" data-tip="${esc(x.safe ? "Free to use in your videos, credit not required (a credit line is kept). Not to be resold as an animation." : x.warning)}">Lottie licence</a>
          ${x.ui ? `<span class="badge" data-tip="Looks like a user-interface animation">UI</span>` : ""}
          <span class="grow"></span>${saved.has(String(x.id)) ? `<span class="badge ready">saved</span>` : `<button type="button" class="small lt-save">Save</button>`}</div></div></div>`).join("")}</div>`
      : `<div class="empty">Nothing found. Try other or simpler words (one animal or object works best).</div>`}
    <div class="row" style="gap:6px;margin-top:8px">${LT.afters.length > 1 ? `<button type="button" class="ghost small lt-prev">← Previous</button>` : ""}${LT.next ? `<button type="button" class="ghost small lt-next">More →</button>` : ""}</div>`;
}
function wireLottie() {
  const box = $("#lt-box");
  if (!box) return;
  wireTagEditors($(".lt-tags", box));
  $("[name=lt_tags]", box).addEventListener("input", (e) => { LT.tags = e.target.value; });
  const redraw = () => { $(".lt-res", box).innerHTML = ltResults(); wireRows(); };
  const search = async (after) => {
    LT.q = $(".lt-q", box).value.trim(); LT.sort = $(".lt-sort", box).value; LT.ui = $(".lt-ui", box).checked; LT.brands = $(".lt-brands", box).checked;
    Object.assign(LT, { maxkb: $(".lt-max", box).value, minfps: $(".lt-fps", box).value, creator: $(".lt-creator", box).value.trim() });
    if (!LT.q) return toast("Type what to search for.");
    Object.assign(LT, { busy: true, error: "" }); redraw();
    const qs = new URLSearchParams({ q: LT.q, sort: LT.sort, ...(after ? { after } : {}), ...(LT.ui ? { ui: "1" } : {}), ...(LT.brands ? { brands: "1" } : {}),
      ...(LT.maxkb ? { maxkb: LT.maxkb } : {}), ...(LT.minfps ? { minfps: LT.minfps } : {}), ...(LT.creator ? { creator: LT.creator } : {}) });
    try {
      const r = await fetch("/api/lottie/search?" + qs), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(LT, { results: d.results, hidden: d.hidden, next: d.next });
    } catch (e) { LT.error = e.message; LT.results = null; }
    LT.busy = false; redraw();
  };
  $(".lt-go", box).onclick = () => { LT.afters = [""]; search(""); };
  $(".lt-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); LT.afters = [""]; search(""); } };
  const wireRows = () => {
    $(".lt-next", box)?.addEventListener("click", () => { LT.afters.push(LT.next); search(LT.next); });
    $(".lt-prev", box)?.addEventListener("click", () => { LT.afters.pop(); search(LT.afters.at(-1)); });
    $$(".lt-only", box).forEach((a) => a.onclick = (e) => { e.preventDefault(); $(".lt-creator", box).value = a.dataset.creator; box.querySelector(".src-more").open = true; LT.afters = [""]; search(""); });
    $$(".cm-card", box).forEach((card) => {
      const x = LT.results.find((y) => String(y.id) === card.dataset.lt);
      $(".lt-save", card)?.addEventListener("click", async (e) => {
        if (!x.safe && !confirm(`“${x.name}”: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`)) return;
        e.target.disabled = true; e.target.textContent = "Saving…";
        const d = await call("POST", "lottie/save", { id: x.id, tags: LT.tags, q: LT.q, ...(x.safe ? {} : { allow: true }) }).catch(() => null);
        if (!d) { e.target.disabled = false; e.target.textContent = "Save"; return; }
        toast(d.existing ? "Already in your images" : `Saved “${d.image.name}” to your images as an animation, credit line kept`);
        if (!d.existing) {   // looked at across its loop now: measured for scenes, and flagged if it goes blank
          S.images = [...(S.images || []).filter((y) => y.id !== d.image.id), d.image];
          const key = "/" + d.image.url; fitOf(key);
          Promise.resolve(FIT[key]).then((f) => { if (f?.blank >= 0.25) toast(`“${d.image.name}” shows next to nothing for about ${Math.round(f.blank * 100)}% of its loop. In scenes, set Things → “Animations play” to once or still.`); });
        }
        e.target.replaceWith(Object.assign(document.createElement("span"), { className: "badge ready", textContent: "saved" }));
      });
    });
  };
  wireRows();
}
// An animation that shows next to nothing for a good part of its loop (it draws in, then vanishes): flagged, with the fix.
const blankNote = (x) => x.fit?.blank >= 0.25 ? ` <span class="badge waiting" data-tip="It shows next to nothing for about ${Math.round(x.fit.blank * 100)}% of its loop (it draws in, then vanishes). In a scene, set the Things block's “Animations play” to once or still.">⚠ blank ${Math.round(x.fit.blank * 100)}% of its loop</span>` : "";
// The Lottie player (lottie-web's light build, MIT, in static/vendor/lottie/: never runs code from a file), loaded once.
let LOTTIE_LIB = null;
const loadLottie = () => LOTTIE_LIB || (LOTTIE_LIB = new Promise((ok, no) => {
  const sc = Object.assign(document.createElement("script"), { src: "/vendor/lottie/lottie_light.min.js" });
  sc.onload = () => ok(window.lottie); sc.onerror = () => { LOTTIE_LIB = null; no(new Error("The Lottie player didn't load")); };
  document.head.appendChild(sc);
}));
const LOTTIE_DATA = {};   // animation files, fetched once
const lottieData = (url) => LOTTIE_DATA[url] || (LOTTIE_DATA[url] = fetch(url).then((r) => r.ok ? r.json() : null).catch(() => null));
// The animation file of a picture that's a saved animation (by its address), or "".
const lottieOf = (u) => { const k = String(typeof u === "object" ? u?.url || "" : u || "").replace(/^\//, ""); const x = k && (S.images || []).find((y) => y.lottie_url && y.url === k); return x ? "/" + x.lottie_url : ""; };
// Many animations paint their own background: a shape as big as the whole frame. A thing sits on the scene, so such a
// shape is hidden once the animation is drawn (the same code runs in previews and inside renders).
function lottieNoBackground(a) {
  var once = function () {   // false while it can't be measured yet (not laid out): then it tries again on the next frame
    var svg = a.renderer && a.renderer.svgElement; if (!svg) return false;
    var W = svg.clientWidth, H = svg.clientHeight; if (!W || !H) return false;   // its own size, whatever the scene's transforms are
    svg.querySelectorAll("path").forEach(function (p) {   // filled or only outlined: a background's border goes too
      var bb, m;
      try { bb = p.getBBox(); m = p.getCTM(); } catch (e) { return; }
      if (!m) return;
      var xs = [], ys = [];
      [[bb.x, bb.y], [bb.x + bb.width, bb.y], [bb.x, bb.y + bb.height], [bb.x + bb.width, bb.y + bb.height]].forEach(function (c) { xs.push(m.a * c[0] + m.c * c[1] + m.e); ys.push(m.b * c[0] + m.d * c[1] + m.f); });
      var w = Math.max.apply(null, xs) - Math.min.apply(null, xs), h = Math.max.apply(null, ys) - Math.min.apply(null, ys);
      if (w >= W * 0.97 && h >= H * 0.97) p.style.display = "none";
    });
    return true;
  };
  if (once()) return;
  var again = function () { if (once()) { a.removeEventListener("drawnFrame", again); a.removeEventListener("enterFrame", again); } };
  a.addEventListener("drawnFrame", again); a.addEventListener("enterFrame", again);
}
// ---- Where the drawing really is in a picture (auto-trim). Many pictures have wide empty margins, so the same "38%"
// box made some look small. Each picture is measured once: the box around everything that isn't empty (see-through, or
// the colour of its corners), as parts of the picture {x, y, w, h} plus its shape ar (width / height). An animation is
// measured over its whole loop, so nothing is cut off as it moves. Kept with the image (fit) so it's done once; scenes
// then fit that box, not the picture's margins, to the size the template gives.
const FIT_V = 3;   // 2: animations also say how much of their loop is blank (blank) and their fullest moment (best); 3: a picture with a solid background is measured whole (it's seen whole)
const fitCurrent = (im) => im?.fit?.v === FIT_V || (im?.kind === "lottie" && im?.fit?.v === 2);   // animations didn't change in 3
const FIT = {};   // address → fit, null (couldn't be measured: shown as before) or a Promise while measuring
const fitKey = (u) => String(typeof u === "object" ? u?.url || "" : u || "");
const fitImg = (key) => (S.images || []).find((x) => "/" + x.url === key || x.url === key.replace(/^\//, ""));
function fitOf(u) {   // the fit when known; starts measuring when it isn't (draw again once fitReady resolves)
  const key = fitKey(u);
  if (!key) return null;
  if (!(key in FIT)) { const im = fitImg(key); if (fitCurrent(im)) FIT[key] = im.fit; else FIT[key] = measureFit(key).then((f) => (FIT[key] = f)); }
  return FIT[key] instanceof Promise ? null : FIT[key];
}
const fitsReady = (us) => Promise.all((us || []).map((u) => (fitOf(u), FIT[fitKey(u)])).filter((v) => v instanceof Promise));
const FIT_LIMIT = (f) => {   // a little air round it, and never blown up from a speck
  const pad = 0.02, w = Math.min(1, f.w + 2 * pad), h = Math.min(1, f.h + 2 * pad);
  const x = Math.max(0, Math.min(1 - w, f.x - pad)), y = Math.max(0, Math.min(1 - h, f.y - pad));
  return w < 0.12 && h < 0.12 ? null : { x, y, w, h, ar: f.ar, v: FIT_V, ...(f.blank != null ? { blank: f.blank, best: f.best } : {}) };
};
async function measureFit(key) {
  let f = null;
  try {
    const im = fitImg(key), anim = lottieOf(key);
    f = anim ? await measureLottie(anim) : await measurePicture(key);
    f = f && FIT_LIMIT(f);
    if (f && im) fetch(`/api/images/${encodeURIComponent(im.id)}`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ fit: f }) })
      .then((r) => r.ok && (im.fit = f)).catch(() => {});   // kept with the image: measured once
  } catch (e) { f = null; }
  return f;
}
// A picture or SVG: drawn small on a canvas; the box round every pixel that isn't see-through (or, for a picture with
// no see-through parts, every pixel unlike its corners).
async function measurePicture(url) {
  const img = new Image();
  img.src = url;
  await img.decode();
  const ar = (img.naturalWidth || 1) / (img.naturalHeight || 1), W = ar >= 1 ? 240 : Math.max(8, Math.round(240 * ar)), H = ar >= 1 ? Math.max(8, Math.round(240 / ar)) : 240;
  const cv = Object.assign(document.createElement("canvas"), { width: W, height: H }), g = cv.getContext("2d", { willReadFrequently: true });
  g.drawImage(img, 0, 0, W, H);
  const d = g.getImageData(0, 0, W, H).data, at = (x, y) => (y * W + x) * 4;
  let clear = false;
  for (let i = 3; i < d.length; i += 16) if (d[i] < 245) { clear = true; break; }
  // no see-through parts: its background shows, so the whole picture is what's seen (trimming to the drawing inside
  // would blow it up and let its background spill over whatever is next to it)
  if (!clear) return { x: 0, y: 0, w: 1, h: 1, ar };
  const corners = [[0, 0], [W - 1, 0], [0, H - 1], [W - 1, H - 1]].map(([x, y]) => at(x, y));
  const bg = [0, 1, 2].map((c) => corners.reduce((n, i) => n + d[i + c], 0) / 4);
  const full = (i) => clear ? d[i + 3] > 24 : Math.abs(d[i] - bg[0]) + Math.abs(d[i + 1] - bg[1]) + Math.abs(d[i + 2] - bg[2]) > 60;
  let x0 = W, y0 = H, x1 = -1, y1 = -1;
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) if (full(at(x, y))) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
  if (x1 < 0) return null;
  return { x: x0 / W, y: y0 / H, w: (x1 - x0 + 1) / W, h: (y1 - y0 + 1) / H, ar };
}
// An animation: played off screen and looked at on 16 frames across its loop; the box round everything drawn on any of
// them (a background that fills the whole frame is left out, as in scenes).
async function measureLottie(url) {
  const lib = await loadLottie(), data = await lottieData(url);
  if (!lib || !data?.w || !data?.h) return null;
  const ar = data.w / data.h, W = 360, H = Math.round(360 / ar);
  const box = Object.assign(document.createElement("div"), { style: `position:fixed;left:-9999px;top:0;width:${W}px;height:${H}px;pointer-events:none` });
  document.body.appendChild(box);
  try {
    const a = lib.loadAnimation({ container: box, renderer: "svg", loop: false, autoplay: false, animationData: structuredClone(data), rendererSettings: { preserveAspectRatio: "xMidYMid meet" } });
    await new Promise((ok) => { a.addEventListener("DOMLoaded", ok); setTimeout(ok, 3000); });
    lottieNoBackground(a);
    const svg = a.renderer?.svgElement;
    if (!svg) { a.destroy(); return null; }
    let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity, blanks = 0, best = 0, bestArea = -1;
    const n = Math.max(1, Math.floor(a.totalFrames || 1)), K = 16;
    const shown = (el) => { for (let e = el; e && e !== svg; e = e.parentElement) { if (e.style?.display === "none" || e.getAttribute("display") === "none" || e.getAttribute("opacity") === "0" || e.style?.opacity === "0") return false; } return true; };
    for (let k = 0; k < K; k++) {
      a.goToAndStop(Math.min(n - 1, Math.floor(k * n / K)), true);
      let fx0 = Infinity, fy0 = Infinity, fx1 = -Infinity, fy1 = -Infinity;
      svg.querySelectorAll("path").forEach((p) => {
        if (!p.getAttribute("d") || !shown(p)) return;
        if (p.getAttribute("fill-opacity") === "0" && (p.getAttribute("stroke-opacity") === "0" || !p.getAttribute("stroke") || p.getAttribute("stroke") === "none")) return;
        let bb, m; try { bb = p.getBBox(); m = p.getCTM(); } catch (e) { return; }
        if (!m || (!bb.width && !bb.height)) return;
        [[bb.x, bb.y], [bb.x + bb.width, bb.y], [bb.x, bb.y + bb.height], [bb.x + bb.width, bb.y + bb.height]].forEach(([px, py]) => {
          const X = m.a * px + m.c * py + m.e, Y = m.b * px + m.d * py + m.f;
          fx0 = Math.min(fx0, X); fx1 = Math.max(fx1, X); fy0 = Math.min(fy0, Y); fy1 = Math.max(fy1, Y);
        });
      });
      const area = fx1 > fx0 && fy1 > fy0 ? (Math.min(W, fx1) - Math.max(0, fx0)) * (Math.min(H, fy1) - Math.max(0, fy0)) : 0;
      if (area < W * H * 0.004) blanks++;   // next to nothing drawn on this frame
      if (area > bestArea) { bestArea = area; best = k / K; }
      if (area > 0) { x0 = Math.min(x0, fx0); x1 = Math.max(x1, fx1); y0 = Math.min(y0, fy0); y1 = Math.max(y1, fy1); }
    }
    a.destroy();
    if (!(x1 > x0 && y1 > y0)) return null;
    const cx = (v, M) => Math.max(0, Math.min(M, v));
    x0 = cx(x0, W); x1 = cx(x1, W); y0 = cx(y0, H); y1 = cx(y1, H);
    return { x: x0 / W, y: y0 / H, w: (x1 - x0) / W, h: (y1 - y0) / H, ar, blank: Math.round(blanks / K * 100) / 100, best: Math.round(best * 1000) / 1000 };
  } finally { box.remove(); }
}
// Measures your images that are used as things and not measured yet, one at a time in the background.
let fitQueueOn = false;
async function measureLibrary() {
  if (fitQueueOn) return;
  fitQueueOn = true;
  try {
    for (const im of (S.images || []).filter((x) => !fitCurrent(x) && ((x.tags || []).some((t) => ["thing", "prop", "animated", "lottiefiles"].includes(t)) || x.kind === "lottie"))) {
      const key = "/" + im.url;
      if (key in FIT) continue;
      fitOf(key);
      await FIT[key];
      await new Promise((ok) => setTimeout(ok, 50));
    }
  } finally { fitQueueOn = false; }
}
// Plays every [data-lottie] spot inside el (looping; paused at its middle when play is false). Returns a stop function.
async function playLotties(el, play = true) {
  const spots = [...el.querySelectorAll("[data-lottie]")];
  if (!spots.length) return () => {};
  const lib = await loadLottie().catch(() => null), anims = [];
  if (!lib) return () => {};
  for (const sp of spots) {
    const data = await lottieData(sp.dataset.lottie);
    if (!data || !sp.isConnected) continue;
    sp.innerHTML = "";
    const how = sp.dataset.plays || "loop", best = Number(sp.dataset.best || 0.5);
    const a = lib.loadAnimation({ container: sp, renderer: "svg", loop: how === "loop", autoplay: play && how !== "still", animationData: structuredClone(data), rendererSettings: { preserveAspectRatio: "xMidYMid meet" } });
    a.addEventListener("DOMLoaded", () => { if (!play || how === "still") a.goToAndStop(Math.floor(a.totalFrames * best), true); lottieNoBackground(a); });
    anims.push(a);
  }
  return () => anims.forEach((a) => a.destroy());
}
// For a render: puts the player and each animation inside the scene's HTML, so the renderer needs nothing else. HyperFrames
// finds lottie-web's animations by itself and draws each frame at its exact time.
async function withLottie(html) {
  const urls = [...new Set([...html.matchAll(/data-lottie="([^"]+)"/g)].map((m) => m[1]))];
  if (!urls.length) return html;
  const lib = await fetch("/vendor/lottie/lottie_light.min.js").then((r) => r.text()), data = {};
  for (const u of urls) data[u] = await lottieData(u);
  const safe = (t) => t.replace(/</g, "\\u003c");
  return html + `<script>${lib}</script><script>(function(){var D=${safe(JSON.stringify(data))};var noBg=${lottieNoBackground.toString()};window.__hfLottie=window.__hfLottie||[];document.querySelectorAll("[data-lottie]").forEach(function(el){var d=D[el.getAttribute("data-lottie")];if(!d)return;el.innerHTML="";var how=el.getAttribute("data-plays")||"loop",best=Number(el.getAttribute("data-best")||0.5);var a=lottie.loadAnimation({container:el,renderer:"svg",loop:how==="loop",autoplay:false,animationData:d,rendererSettings:{preserveAspectRatio:"xMidYMid meet"}});a.addEventListener("DOMLoaded",function(){noBg(a);if(how==="still")a.goToAndStop(Math.floor(a.totalFrames*best),true);});if(how!=="still")window.__hfLottie.push(a);});})();</script>`;
}

// ---- Catalog → Images: your pictures (user-data/media/images/library/), for thumbnails
// ------------------------------------------------------------ Pickers in a pop-up (images, audio) and the tag editor
// pickImage: your images as cards in a pop-up (search, tag filter; ones tagged with `kind` first). Resolves with the
// chosen image id, "" for the none option, or null when closed.
// only: the ids of the only images to offer (a scene's Images tab: the project's and video's); onlyEmpty: what to say when there are none.
function pickImage({ title = "Choose one of your images", kind = "", noneLabel = "", only = null, onlyEmpty = "" } = {}) {
  return new Promise((resolve) => {
    let done = false, tag = "", q = "";
    const finish = (v) => { if (done) return; done = true; resolve(v); if ($("#modal").open) $("#modal").close(); };
    const all = (S.images || []).filter((x) => !x.hidden && (!only || only.includes(x.id))), tags = [...new Set(all.flatMap((x) => x.tags || []))].sort();
    const grid = () => {
      const ok = all.filter((x) => (!tag || (x.tags || []).includes(tag)) && (!q || mediaText(x).toLowerCase().includes(q)));
      const first = kind ? ok.filter((x) => (x.tags || []).includes(kind)) : [], rest = ok.filter((x) => !first.includes(x));
      const prop = kind === "thing" || kind === "character";   // a prop: a picture with a background is marked
      const card = (x) => `<button type="button" class="ip-card ${x.kind === "svg" ? "is-svg" : ""}" data-ip="${esc(x.id)}" data-tip="${esc(x.name)}${prop && x.transparent === false ? ": it has a background, so it shows as a box (a picture without one fits a thing or character better)" : ""}"><img src="/${esc(x.url)}" alt="" loading="lazy"><span class="ip-name">${x.rig ? "🦴 " : x.kind === "lottie" ? (x.fit?.blank >= 0.25 ? "⚠ ▶ " : "▶ ") : ""}${esc(x.name)}</span>${prop && x.transparent === false ? `<span class="ip-bg">has background</span>` : ""}</button>`;
      return (first.length ? `<div class="im-sec">Tagged ${esc(kind)}</div><div class="ip-grid">${first.map(card).join("")}</div>` : "")
        + (rest.length ? `${first.length ? `<div class="im-sec">Others</div>` : ""}<div class="ip-grid">${rest.map(card).join("")}</div>` : "")
        + (ok.length ? "" : `<div class="empty">Nothing matches.</div>`);
    };
    modal(`<h2>${esc(title)}</h2>
      <div class="row" style="gap:8px;margin-top:6px"><input id="ip-q" placeholder="Search names, descriptions, aliases, tags…" style="flex:1">
        <label class="check" style="margin:0" data-tip="Use it without its background (a prop). Its copy without one is used; with none yet, you're asked how to remove it."><input type="checkbox" id="ip-nobg" ${kind === "thing" || kind === "character" ? "checked" : ""}> Without its background</label>
        ${noneLabel ? `<button type="button" class="ghost small" id="ip-none">${esc(noneLabel)}</button>` : ""}<a href="/catalog/images" class="small">Add images ↗</a></div>
      ${tags.length ? `<div class="im-tagbar">${tagFind(tags.length)}<button type="button" class="tog" data-ipt="" aria-pressed="true">All</button>${tags.map((t) => `<button type="button" class="tog" data-ipt="${esc(t)}" aria-pressed="false">${esc(t)}</button>`).join("")}</div>` : ""}
      <div id="ip-list" class="ip-list">${all.length ? grid() : `<div class="empty">${esc(only ? onlyEmpty || "None to choose from." : "No images yet: add some in Catalog → Images.")}</div>`}</div>
      <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
    const m = $("#modal"), root = $("#modal-body");
    root.dataset.nodirty = "1";
    m.classList.add("wide");
    m.addEventListener("close", () => { m.classList.remove("wide"); finish(null); }, { once: true });
    const redraw = () => { $("#ip-list", root).innerHTML = grid(); };
    $("#ip-q", root).oninput = (e) => { q = e.target.value.trim().toLowerCase(); redraw(); };
    $$("[data-ipt]", root).forEach((b) => b.onclick = () => { tag = b.dataset.ipt; $$("[data-ipt]", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); redraw(); });
    $("#ip-none", root)?.addEventListener("click", () => finish(""));
    $("#ip-list", root).addEventListener("click", async (e) => {
      const c = e.target.closest("[data-ip]");
      if (!c) return;
      if (!$("#ip-nobg", root).checked) return finish(c.dataset.ip);
      done = true;   // without its background: its cut-out (made now if needed), once this pop-up has closed
      m.addEventListener("close", () => noBgOf(c.dataset.ip).then(resolve), { once: true });
      m.close();
    });
    setTimeout(() => $("#ip-q", root)?.focus(), 0);
  });
}
// pickAudio: your audio as cards (▶ to listen first), filter by kind. Resolves with the id, or null.
function pickAudio({ title = "Choose a sound" } = {}) {
  return new Promise((resolve) => {
    let done = false, kindF = "", q = "", player = null;
    const finish = (v) => { if (done) return; done = true; player?.pause(); resolve(v); if ($("#modal").open) $("#modal").close(); };
    const all = (S.audio || []).filter((a) => !a.hidden);
    const list = () => {
      const ok = all.filter((a) => (!kindF || (a.kind || "music") === kindF) && (!q || `${a.name} ${a.note || ""} ${a.creator || ""}`.toLowerCase().includes(q)));
      return ok.length ? `<div class="card-grid au-grid">${ok.map((a) => { const [ic, kn] = audKind(a); return `<div class="au-card ap-card" data-ap="${esc(a.id)}">
          <div class="au-top"><button type="button" class="au-play ap-play" aria-label="Listen">▶</button>
            <div class="grow" style="min-width:0"><div class="au-title">${esc(a.name)}</div><div class="muted au-sub">${ic} ${kn} · ${secs(a.duration)} s${a.license ? ` · ${esc(a.license.toUpperCase())}` : ""}</div></div>
            <button type="button" class="small ap-use">Use</button></div></div>`; }).join("")}</div>` : `<div class="empty">Nothing matches.</div>`;
    };
    modal(`<h2>${esc(title)}</h2>
      <div class="row" style="gap:8px;margin-top:6px"><input id="ap-q" placeholder="Search…" style="flex:1"><a href="/catalog/audios" class="small">Add audio ↗</a></div>
      <div class="im-tagbar">${[["", "All"], ["music", "🎵 Music"], ["voice", "🎙 Voiceovers"], ["effect", "🔊 Effects"]].map(([k, l]) => `<button type="button" class="tog" data-apk="${k}" aria-pressed="${k === ""}">${l}</button>`).join("")}</div>
      <div id="ap-list" style="margin-top:8px">${all.length ? list() : `<div class="empty">No audio yet: add some in Catalog → Audios.</div>`}</div>
      <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
    const m = $("#modal"), root = $("#modal-body");
    root.dataset.nodirty = "1";
    m.classList.add("wide");
    m.addEventListener("close", () => { m.classList.remove("wide"); dropAudio(player); player = null; finish(null); }, { once: true });
    const redraw = () => { $("#ap-list", root).innerHTML = list(); };
    $("#ap-q", root).oninput = (e) => { q = e.target.value.trim().toLowerCase(); redraw(); };
    $$("[data-apk]", root).forEach((b) => b.onclick = () => { kindF = b.dataset.apk; $$("[data-apk]", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); redraw(); });
    $("#ap-list", root).addEventListener("click", (e) => {
      const card = e.target.closest("[data-ap]"); if (!card) return;
      const a = all.find((x) => x.id === card.dataset.ap);
      if (e.target.closest(".ap-play")) {   // listen first (one at a time)
        const b = e.target.closest(".ap-play");
        if (player && player.dataset.id === a.id && !player.paused) { player.pause(); return; }
        dropAudio(player);
        player = new Audio("/" + a.url.split("/").map(encodeURIComponent).join("/")); player.dataset.id = a.id;
        player.onplay = () => { $$(".ap-play", root).forEach((x) => { x.textContent = "▶"; }); b.textContent = "⏸"; };
        player.onpause = player.onended = () => { b.textContent = "▶"; };
        player.play().catch(() => toast("Couldn't play it"));
        return;
      }
      finish(a.id);
    });
  });
}
// The tag editor: tags as chips, a box to type a new one (Enter or comma adds it; Backspace on an empty box takes the
// last one off), and suggestions (common tags and the ones already used) that add themselves when clicked. The tags go
// in a hidden field `name`, comma-separated.
const knownTags = () => [...new Set([...IMG_TAGS, ...(S.images || []).flatMap((x) => x.tags || [])])].sort();
function tagEditor(name, value = "") {
  const tags = String(value || "").split(",").map((t) => t.trim().toLowerCase()).filter(Boolean);
  return `<div class="tag-ed" data-tag-ed><span class="tag-chips">${tags.map((t) => `<span class="tag-chip" data-t="${esc(t)}">${esc(t)}<button type="button" aria-label="Remove ${esc(t)}">×</button></span>`).join("")}</span>
      <input class="tag-in" placeholder="Add a tag, then Enter…" maxlength="30" aria-label="Add a tag"><input type="hidden" name="${esc(name)}" value="${esc(tags.join(", "))}"></div>
    <div class="tag-sugs"></div>`;
}
function wireTagEditors(root) {
  $$("[data-tag-ed]", root).forEach((ed) => {
    const inp = $(".tag-in", ed), hidden = $("input[type=hidden]", ed), sugs = ed.nextElementSibling;
    const cur = () => $$(".tag-chip", ed).map((c) => c.dataset.t);
    const sync = () => { hidden.value = cur().join(", "); hidden.dispatchEvent(new Event("input", { bubbles: true })); drawSugs(); };
    const add = (t) => {
      t = String(t || "").trim().toLowerCase().replace(/\s+/g, " ").replace(/,/g, "");
      if (!t || cur().includes(t)) return;
      if (t.length > 30 || cur().length >= 12) { toast("At most 12 tags, each at most 30 characters."); return; }
      $(".tag-chips", ed).insertAdjacentHTML("beforeend", `<span class="tag-chip" data-t="${esc(t)}">${esc(t)}<button type="button" aria-label="Remove ${esc(t)}">×</button></span>`);
      sync();
    };
    const drawSugs = () => {
      const typed = inp.value.trim().toLowerCase(), have = cur();
      const list = knownTags().filter((t) => !have.includes(t) && (!typed || t.includes(typed))).slice(0, 18);
      sugs.innerHTML = list.map((t) => `<button type="button" class="tag-sug" data-sug="${esc(t)}">+ ${esc(t)}</button>`).join("")
        + (typed && !knownTags().includes(typed) && !have.includes(typed) ? `<button type="button" class="tag-sug new" data-sug="${esc(typed)}">+ “${esc(typed)}” (new)</button>` : "");
    };
    inp.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === ",") { e.preventDefault(); add(inp.value); inp.value = ""; drawSugs(); }
      else if (e.key === "Backspace" && !inp.value) { $$(".tag-chip", ed).at(-1)?.remove(); sync(); }
    });
    inp.addEventListener("input", (e) => { e.stopPropagation(); if (inp.value.includes(",")) { inp.value.split(",").forEach(add); inp.value = ""; } drawSugs(); });
    inp.addEventListener("blur", () => { if (inp.value.trim()) { add(inp.value); inp.value = ""; } });
    ed.addEventListener("click", (e) => { const x = e.target.closest(".tag-chip button"); if (x) { x.parentElement.remove(); sync(); } else if (e.target === ed) inp.focus(); });
    sugs.addEventListener("click", (e) => { const s = e.target.closest("[data-sug]"); if (s) { add(s.dataset.sug); inp.value = ""; drawSugs(); inp.focus(); } });
    drawSugs();
  });
}
// The rig parts, for making a pasted SVG move: [part, what it does]
const RIG_PARTS = [["head", "Head (nods; turns at its bottom)"], ["eyes", "Eyes (blink)"], ["mouth-closed", "Mouth, closed"], ["mouth-open", "Mouth, open (shown while talking)"],
  ["arm-l", "Arm on the left (waves; turns at its top)"], ["arm-r", "Arm on the right"], ["leg-l", "Leg on the left (walks)"], ["leg-r", "Leg on the right"]];
// The layers of an SVG a part can be: elements with an id, and groups (numbered when unnamed).
function svgLayers(code) {
  const doc = new DOMParser().parseFromString(code, "image/svg+xml");
  if (doc.documentElement.nodeName !== "svg" || doc.querySelector("parsererror")) return { doc: null, layers: [] };
  const layers = [];
  let n = 0;
  doc.querySelectorAll("*").forEach((el, i) => {
    if (el === doc.documentElement || ["defs", "title", "desc", "style", "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern", "filter"].includes(el.nodeName) || el.closest("defs")) return;
    if (!el.id && el.nodeName !== "g") return;
    el.setAttribute("data-layer", String(i));
    const fill = el.getAttribute("fill") || el.querySelector("[fill]")?.getAttribute("fill") || "";
    layers.push({ key: String(i), label: el.id ? el.id : `group ${++n}${fill && fill !== "none" ? ` (${fill})` : ""} · ${el.childElementCount} shape${el.childElementCount === 1 ? "" : "s"}`, part: (el.id.match(/^ps-([a-z-]+)$/) || [])[1] || "" });
  });
  return { doc, layers };
}

// Your images (Catalog → Images: one library). Two sections: pictures, and SVG and
// code images (drawn in code: uploaded .svg files or pasted SVG code; a rigged one is a character that can talk, blink
// and move). Every image can have tags (character, place, thing…), and the bar above filters by tag.
const IMG_TAGS = ["character", "place", "thing", "person", "kid", "elder", "animal", "vehicle", "building", "nature", "city", "village",
  "space", "sky", "sea", "night", "day", "indoor", "outdoor", "science", "food", "prop", "background", "rigged"];
// A dropdown that filters a list to one tag (images, audio, templates, Template blocks): automatic tags (what a thing
// is, yours or built in, what a template needs) and your own. TAGF[key] = the tag picked ("" = all); it folds again after
// picking. tagsOf(x) = all of a thing's tags.
const TAGF = {}, TAGF_OPEN = {};
// A box at the start of a row of tag buttons: typing keeps only the tags that match (Enter picks the only one left).
const tagFind = (n) => n > 6 ? `<input type="search" class="tag-q" placeholder="Find a tag (${n})…" aria-label="Find a tag" data-nodirty>` : "";
document.addEventListener("input", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q) return;
  const want = q.value.trim().toLowerCase();
  $$(".tog", q.parentElement).forEach((b) => {
    const t = (b.dataset.tftag ?? b.dataset.ipt ?? "").toLowerCase();
    b.hidden = !!want && !!t && !t.includes(want);   // "All" always stays
  });
});
document.addEventListener("keydown", (e) => {
  const q = e.target.closest?.(".tag-q");
  if (!q || e.key !== "Enter") return;
  e.preventDefault();
  const left = $$(".tog", q.parentElement).filter((b) => !b.hidden && (b.dataset.tftag || b.dataset.ipt));
  if (left.length === 1) left[0].click();
});
function tagFilter(key, items, tagsOf) {
  const count = {};
  items.forEach((x) => new Set(tagsOf(x)).forEach((t) => { count[t] = (count[t] || 0) + 1; }));
  const tags = Object.keys(count).sort((a, b) => count[b] - count[a] || a.localeCompare(b));
  if (TAGF[key] && !count[TAGF[key]]) TAGF[key] = "";
  const on = TAGF[key] || "";
  return { on, list: on ? items.filter((x) => tagsOf(x).includes(on)) : items,
    html: tags.length ? `<details class="im-filter" data-tf="${esc(key)}" ${TAGF_OPEN[key] ? "open" : ""}><summary>🏷 Filter by tag: <b>${on ? esc(on) : "All"}</b> <span class="muted">${on ? count[on] : items.length}</span>${on ? `<button type="button" class="ghost small im-filter-clear" data-tip="Show all again">✕ Clear</button>` : ""}</summary>
      <div class="im-tagbar">${tagFind(tags.length)}<button type="button" class="tog" data-tftag="" aria-pressed="${!on}">All <span class="muted">${items.length}</span></button>${tags.map((t) => `<button type="button" class="tog" data-tftag="${esc(t)}" aria-pressed="${on === t}">${esc(t)} <span class="muted">${count[t]}</span></button>`).join("")}</div></details>` : "" };
}
function wireTagFilter(key, redraw) {
  const d = $(`.im-filter[data-tf="${CSS.escape(key)}"]`);
  if (!d) return;
  const pick = (t) => { TAGF[key] = t; TAGF_OPEN[key] = false; redraw(); };
  $$("[data-tftag]", d).forEach((b) => b.onclick = () => pick(b.dataset.tftag));
  $(".im-filter-clear", d)?.addEventListener("click", (e) => { e.preventDefault(); e.stopPropagation(); pick(""); });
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
// The free sources (Openverse, Wikimedia Commons, LottieFiles) open as pop-ups from small buttons beside your files.
const SOURCES = { openverse: ["🔎 Openverse", "Free music and sounds", () => openverseBox(), () => wireOpenverse()],
  commons: ["🔎 Wikimedia Commons", "Free pictures and SVG drawings", () => commonsBox(), () => wireCommons()],
  ovimages: ["🔎 Openverse", "Free photos, illustrations and artwork", () => ovImagesBox(), () => wireOvImages()],
  lottie: ["▶ LottieFiles", "Free animations", () => lottieBox(), () => wireLottie()] };
const sourceButtons = (ks) => ks.map((k) => `<button type="button" class="ghost small src-btn" data-source="${k}" data-tip="${esc(SOURCES[k][1])}: search and save into your files">${SOURCES[k][0]}</button>`).join("");
function wireSourceButtons(root) {
  $$("[data-source]", root).forEach((b) => b.onclick = () => {
    const [, , box, wire] = SOURCES[b.dataset.source];
    modal(`${box()}<div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
    const m = $("#modal"); m.classList.add("wide", "src-pop");
    m.addEventListener("close", () => m.classList.remove("wide", "src-pop"), { once: true });
    $("#modal-body").dataset.nodirty = "";   // searching isn't a change to save
    wire();
  });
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
function pageOf(key, xs) {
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
const resetPages = (prefix) => Object.keys(PG).forEach((k) => { if (k.startsWith(prefix)) delete PG[k]; });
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
  return `<nav class="re-tabs img-tabs" role="tablist" aria-label="Tabs" data-mtabs="${m}"><button type="button" role="tab" class="re-tab ${on ? "" : "on"}" data-mtab="" aria-selected="${!on}">All ${MTAB[m].word} <span class="muted">${all.length}</span></button>
    ${tabs.map((t) => `<button type="button" role="tab" class="re-tab ${on?.id === t.id ? "on" : ""}" data-mtab="${esc(t.id)}" aria-selected="${on?.id === t.id}" data-tip="${esc(mTabText(m, t))}">${esc(t.name)} <span class="muted">${all.filter((x) => inMTab(m, t, x)).length}</span></button>`).join("")}
    ${on ? `<button type="button" class="re-tab img-tab-ed" data-tip="Change this tab: its name and what it shows" aria-label="Change this tab">✎</button>` : ""}<button type="button" class="re-tab img-tab-add" data-tip="A new tab: all ${MTAB[m].word}, filtered by tags, words${MTAB[m].kinds.length ? " or kind" : ""}" aria-label="New tab">＋ Tab</button></nav>`;
}
const imgTabsBar = () => mTabsBar("images");
function wireMTabs(m, redraw) {
  const bar = $(`[data-mtabs="${m}"]`);
  if (!bar) return;
  $$("[data-mtab]", bar).forEach((b) => b.onclick = () => { prefs[MTAB[m].pref] = b.dataset.mtab; savePrefs(); delete PG[MTAB[m].pg]; TAGF[MTAB[m].pg] = ""; redraw(); });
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
const ADD_TABS = { images: [["upload", "Upload files"], ["svg", "Make an SVG"], ["commons", "Wikimedia Commons"], ["ovimages", "Openverse"], ["lottie", "LottieFiles"]],
  audio: [["upload", "Upload files"], ["openverse", "Openverse"]], videos: [["upload", "Upload files"], ["commonsv", "Wikimedia Commons"]] };
const ADD_ON = {};
const addNav = (kind, on) => `<nav class="re-tabs imp-tabs add-tabs" role="tablist" aria-label="Ways to add">${ADD_TABS[kind].map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === on ? "on" : ""}" data-addtab="${k}" aria-selected="${k === on}">${esc(l)}</button>`).join("")}</nav>`;
function addUploadBox(kind) {
  const tag = kind === "images" ? userTag(TAGF.img, IMG_AUTO) && TAGF.img : kind === "videos" ? userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons"]) && TAGF.vid : "";
  return `<div class="card add-up"><label class="add-drop">${kind === "images" ? "Choose pictures or SVG files" : kind === "audio" ? "Choose audio files (MP3, M4A, WAV, AAC, OGG or FLAC)" : "Choose video files (MP4, MOV, WebM)"}…
      <input type="file" class="add-file" multiple hidden accept="${kind === "images" ? "image/*,.heic,.heif,.svg" : kind === "audio" ? ".mp3,.m4a,.wav,.aac,.ogg,.flac,audio/*" : "video/mp4,video/quicktime,video/webm,.m4v"}"></label>
    ${kind === "audio" ? `<div class="row" style="gap:8px;margin-top:10px"><span class="muted" style="font-size:12px">They are</span><select class="add-akind" style="width:auto"><option value="music">Music</option><option value="effect">Sound effects</option><option value="voice">Voiceovers</option></select></div>` : ""}
    ${kind === "videos" ? `<div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><span class="muted" style="font-size:12px">They come in at</span>${qualitySelect("vq-q", VQ.quality, "Its short side at most this. A background that's darkened or blurred needs only 480 or 720, and takes far less space.")}${spanFields("vq")}
      ${help("Videos are kept without sound (backgrounds play muted) as MP4, at the quality chosen here. Lower is smaller on disk and quicker to render. Only the part you keep (From, keep … s) is saved.")}</div>` : ""}
    ${tag ? `<div class="muted" style="font-size:12px;margin-top:8px">They're tagged “${esc(tag)}” (the tag you're filtering by).</div>` : ""}
    <div class="muted add-note" style="font-size:12px;margin-top:8px"></div></div>`;
}
function addDialog(kind, tab) {
  const on = tab || ADD_ON[kind] || "upload";
  ADD_ON[kind] = on;
  const wireNav = () => $$("[data-addtab]", $("#modal-body")).forEach((b) => b.onclick = () => { if (b.dataset.addtab !== on) addDialog(kind, b.dataset.addtab); });
  if (on === "svg") {   // its own pop-up (with its own tabs), with these tabs above
    newSvgDialog();
    $("#modal-body").insertAdjacentHTML("afterbegin", addNav(kind, on));
    wireNav();
    return;
  }
  const src = on === "upload" ? null : kind === "videos" ? SOURCES_VIDEO[on] : SOURCES[on];
  modal(`<h2>Add ${kind === "audio" ? "audio" : kind}</h2>${addNav(kind, on)}${src ? src[2]() : addUploadBox(kind)}<div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide", "src-pop");
  m.addEventListener("close", () => m.classList.remove("wide", "src-pop"), { once: true });
  root.dataset.nodirty = "";   // adding saves at once: nothing to save on close
  wireNav();
  if (src) { src[3](); return; }
  $(".vq-q", root)?.addEventListener("change", (e) => { VQ.quality = e.target.value; });
  $(".add-file", root).onchange = async (e) => {
    const note = $(".add-note", root), files = [...e.target.files], span = kind === "videos" ? readSpan(root, "vq") : null;
    for (const f of files) {
      const name = f.name.replace(/\.[^.]*$/, "");
      note.textContent = kind === "videos" ? `Adding ${f.name} at ${vqName(VQ.quality)} (converting can take a minute)…` : `Adding ${f.name}…`;
      const path = kind === "images" ? `images/upload?name=${encodeURIComponent(name)}${userTag(TAGF.img, IMG_AUTO) ? `&tags=${encodeURIComponent(TAGF.img)}` : ""}`
        : kind === "audio" ? `audio/upload?kind=${$(".add-akind", root).value}&name=${encodeURIComponent(name)}`
        : `videos/upload?${new URLSearchParams({ name, quality: VQ.quality, ...span, ...(userTag(TAGF.vid, ["video", "uploaded", "wikimedia commons"]) ? { tags: TAGF.vid } : {}) })}`;
      await call("POST", path, f, { "X-Filename": encodeURIComponent(f.name) }).catch(() => {});
    }
    note.textContent = files.length ? `Added ${files.length} file${files.length === 1 ? "" : "s"}.` : "";
    e.target.value = "";
    toast(`Added to your ${kind === "audio" ? "audio" : kind}`);
  };
}
function imgTabDialog(t) { mTabDialog("images", t, () => { renderPage(); lazyMedia(); }); }
function imageLibrary() {
  const tab = imgTab(), every = (S.images || []).filter((x) => inImgTab(tab, x)), hiddenN = every.filter((x) => x.hidden).length, all = SHOW_HIDDEN ? every : every.filter((x) => !x.hidden), tf = tagFilter("img", all, imgTagsOf);
  const shown = tf.list.filter((x) => matches("img", [mediaText(x), ...imgTagsOf(x)].join(" ")));
  const item = (x) => `<figure class="img-item ${x.kind === "svg" ? "is-svg" : ""} ${x.hidden ? "is-hidden" : ""} ${x.transparent && x.kind === "picture" ? "is-bare" : ""}" data-img="${esc(x.id)}" ${x.lottie_url ? `data-anim="/${esc(x.lottie_url)}"` : ""}><img data-src="/${esc(x.url)}" alt="">
      <figcaption><span class="im-nm" data-tip="${esc(x.name)}">${esc(x.name)}</span>
        <button type="button" class="ghost small im-edit" data-tip="Edit: details, remove background, accuracy score" aria-label="Edit ${esc(x.name)}">✎ Edit</button>
        ${x.hidden ? (x.parent ? `<span class="badge im-hid" data-tip="Hidden: a copy without its background, made from “${esc(mediaOf("images", x.parent)?.name || "another picture")}”. Lists show only the main picture.">hidden · no background</span>` : `<span class="badge im-hid">hidden</span>`) : ""}
        <span class="im-tagline">${(x.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("") || `<span class="muted">no tags of yours</span>`}</span>
        <span class="muted im-src" ${x.rig ? `data-tip="🦴 = rigged: its parts (head, eyes, mouth, arms, legs) are named, so scenes can move them"` : ""}>${x.rig ? `🦴 rigged: ${esc(rigSummary(x.rig))}` : x.kind === "lottie" ? `<span data-tip="${esc(x.credit || "")}">▶ animation · LottieFiles</span>${blankNote(x)}` : x.kind === "svg" ? (x.source === "code" ? "SVG code" : "SVG file") : x.parent ? `no background · ${esc(x.tags?.[1] || "removed here")}` : esc(sourceName(x).toLowerCase() || "uploaded")}</span></figcaption></figure>`;
  const pg = pageOf("img", shown), bar = pageBar("img", pg, shown.length);
  return `<div class="card nofold" id="img-lib">${imgTabsBar()}<div class="row between" style="margin-top:10px"><h3>${tab ? esc(tab.name) : "Your images"}</h3><span class="muted" style="font-size:12px">${all.length} image${all.length === 1 ? "" : "s"}${tab ? ` · ${esc(imgTabText(tab))}` : ""}</span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="small" id="im-add" data-tip="Upload pictures or SVG files, make an SVG, or find free ones (Wikimedia Commons, Openverse, LottieFiles)">＋ Add images</button>
      <span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden pictures: copies without their background, made from another picture"><input type="checkbox" id="im-hidden" ${SHOW_HIDDEN ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("img", "Search names, descriptions, aliases, tags…")}</div>
    <span class="muted" id="im-note" style="font-size:12px"></span>
    ${tf.html}
    <div data-pg-anchor="img"></div>${bar}<div class="img-grid">${pg.items.map(item).join("") || `<div class="empty">${all.length ? "Nothing matches." : "No images yet: add some, make an SVG with ＋, or find free ones with the buttons above."}</div>`}</div>${bar}</div>`;
}
// ---- Movements (2026-11-30). Catalog → Templates → Movements keeps one shared set: the studio's own actions (talk,
// blink, nod, wave, walk, idle loops) and movements made of steps (a named part and one move each; several steps make a
// complex movement). ✎ Edit → Movements on a rigged picture picks from that set only: each with its own on/off, speed,
// amount, when and note; a new one goes into the catalog first, then onto the picture.
const MOVE_KIND_NAMES = { swing: "Swing", nod: "Nod", bob: "Bob up and down", pulse: "Pulse (grow a little)", spin: "Spin", blink: "Blink (squash)", glow: "Glow (fade in and out)", shake: "Shake" };
const MOVE_WHEN = [["always", "Always"], ["talking", "While talking"], ["still", "When not talking"]];
const COMMON_PARTS = ["head", "eyes", "eye-l", "eye-r", "mouth-open", "mouth-closed", "arm-l", "arm-r", "leg-l", "leg-r", "tail", "wing-l", "wing-r", "ear-l", "ear-r", "fin", "petals", "leaves", "spin", "glow", "flame"];
// What a built-in action needs, and which picture setting it is.
const MOVE_ACTS = { talk: [["mouth-open"], "Talk"], blink: [["eyes", "eye-l", "eye-r"], "Blink"], nod: [["head"], "Nod while talking"], wave: [["arm-l", "arm-r"], "Wave hello"],
  walk: [["leg-l", "leg-r"], "Walk in"], idle: [["tail", "wing-l", "wing-r", "ear-l", "ear-r", "fin", "petals", "leaves", "spin", "glow", "flame"], "Idle loops"] };
const moveParts = (m) => m.action ? MOVE_ACTS[m.action][0] : [...new Set((m.steps || []).map((x) => x.part))];
const moveFits = (m, parts) => m.action ? MOVE_ACTS[m.action][0].some((p) => parts.includes(p)) : (m.steps || []).some((x) => parts.includes(x.part));
function movementForm(m = {}, ro = false) {
  const steps = m.steps?.length ? m.steps : [{ part: "head", kind: "nod" }], d = ro ? "disabled" : "";
  const step = (x) => `<div class="mf-step"><input class="mf-part" list="mf-parts" maxlength="31" value="${esc(x.part || "")}" placeholder="part, e.g. head" aria-label="Part" ${d}>
      <select class="mf-kind" aria-label="Move" ${d}>${Object.entries(MOVE_KIND_NAMES).map(([k, l]) => `<option value="${k}" ${x.kind === k ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>
      <label class="mo-n">Amount <input type="number" class="mf-amount" min="0" max="3" step="0.1" value="${x.amount ?? 1}" ${d}></label><label class="mo-n">Speed <input type="number" class="mf-speed" min="0.25" max="4" step="0.25" value="${x.speed ?? 1}" ${d}></label>
      <label class="check mo-n" data-tip="The other way round (for the second of a pair: the right wing of two)"><input type="checkbox" class="mf-mirror" ${x.mirror ? "checked" : ""} ${d}> Mirror</label>
      ${ro ? "" : `<button type="button" class="ghost small icon-only mf-del" aria-label="Remove this step" data-tip="Remove this step">✕</button>`}</div>`;
  return `<div class="mf"><datalist id="mf-parts">${COMMON_PARTS.map((p) => `<option value="${p}">`).join("")}</datalist>
    <label>Name</label><input class="mf-name" maxlength="40" value="${esc(m.name || "")}" placeholder="e.g. Happy bounce" ${d}>
    <label>Description <span class="muted" style="font-weight:400">what it looks like and when to use it (agents read it)</span></label><textarea class="mf-desc" rows="2" maxlength="300" ${d}>${esc(m.description || "")}</textarea>
    <label>Tags</label>${ro ? `<div>${(m.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join(" ") || `<span class="muted">none</span>`}</div>` : tagEditor("mf_tags", (m.tags || []).join(", "))}
    <label>When</label><select class="mf-when" ${d}>${MOVE_WHEN.map(([k, l]) => `<option value="${k}" ${(m.when || "always") === k ? "selected" : ""}>${l}</option>`).join("")}</select>
    <div class="row between" style="margin-top:10px"><b style="font-size:13px">Steps</b><span class="muted" style="font-size:12px">each moves one part; several make a complex movement, and a part can have two (swing and pulse)</span></div>
    <div class="mf-steps">${steps.map(step).join("")}</div>${ro ? "" : `<button type="button" class="ghost small mf-add" style="margin-top:6px">＋ A step</button>`}</div>`;
}
function readMovementForm(root) {
  const tags = root.querySelector('[name="mf_tags"]')?.value || "";
  return { name: $(".mf-name", root).value.trim(), description: $(".mf-desc", root).value.trim(), tags: tags.split(",").map((t) => t.trim()).filter(Boolean), when: $(".mf-when", root).value,
    steps: $$(".mf-step", root).map((r) => ({ part: $(".mf-part", r).value.trim().replace(/^ps-/, ""), kind: $(".mf-kind", r).value, amount: Math.min(3, Math.max(0, Number($(".mf-amount", r).value) || 0)),
      speed: Math.min(4, Math.max(0.25, Number($(".mf-speed", r).value) || 1)), ...($(".mf-mirror", r).checked ? { mirror: true } : {}) })).filter((x) => x.part) };
}
function wireMovementForm(root, changed = () => {}) {
  wireTagEditors(root);
  root.addEventListener("input", changed);
  root.addEventListener("change", changed);
  root.addEventListener("click", (e) => {
    if (e.target.closest(".mf-del")) { const all = $$(".mf-step", root); if (all.length > 1) { e.target.closest(".mf-step").remove(); changed(); } }
    if (e.target.closest(".mf-add")) { const tmp = document.createElement("div"); tmp.innerHTML = movementForm({ steps: [{ part: "", kind: "swing" }] }); $(".mf-steps", root).append($(".mf-step", tmp)); changed(); }
  });
}
// Plays moves on a picture (its SVG code, or a sample character) in a sample scene: talking, waving, walking in or still.
async function playMoves(stage, pic, moves, motion = "talk", text = "") {
  const svg = pic?.svg ?? (pic?.url ? (SVG_TEXT[pic.url] && typeof SVG_TEXT[pic.url] === "string" ? SVG_TEXT[pic.url] : await fetch(pic.url).then((r) => r.text()).catch(() => "")) : "");
  const cb = TPL().blocks.find((b) => b.kind === "character" && b.motion === motion) || blockOf("wave-hello");
  tplPreview(stage, { ...soloSlots(cb), layout: "one-centre" }, {}, true, { place: SAMPLE.place, chars: [{ svg, url: "", moves }], text: text || "Moves", narration: "Hello! This is how I move in a scene, talking for a few seconds." });
}
const tryWith = (sel = "talk") => `<select class="mv-with" style="width:auto" aria-label="Play it">${[["talk", "Talking"], ["wave", "Waving hello"], ["walk-in", "Walking in"], ["still", "Standing still"]].map(([k, l]) => `<option value="${k}" ${k === sel ? "selected" : ""}>${l}</option>`).join("")}</select>`;

// ---- ✎ Edit → Movements (a rigged picture): its movements as cards on the left, the player and the chosen one's
// settings on the right. Only movements from the catalog: ＋ Add one, or ＋ New (into the catalog first, then here).
const MV = { id: "", st: null, sel: "talk", mode: "" };
function movesPanel(x) {
  if (MV.id !== x.id) Object.assign(MV, { id: x.id, st: JSON.parse(JSON.stringify(x.moves || {})), sel: "talk", mode: "" });
  return `<div class="mv-box"><div class="mv-grid"><div class="mv-left"></div>
      <div class="mv-right"><div class="row" style="gap:8px;flex-wrap:wrap"><b>Try it</b>${tryWith()}<button type="button" class="ghost small mv-go">▶ Play</button></div>
        <div class="mv-stage tp-stage"></div><div class="mv-sel"></div></div></div>
    <div class="row" style="justify-content:flex-end;gap:8px;margin-top:14px"><button type="button" class="ghost mv-reset">Back to as built</button><button type="button" class="mv-save">Save movements</button></div></div>`;
}
function wireMovesPanel(root, x) {
  const box = $(".mv-box", root), parts = x.rig || [], st = MV.st;
  st.moves ||= {}; st.custom ||= [];
  const acts = Object.entries(MOVE_ACTS).filter(([, [need]]) => need.some((p) => parts.includes(p)));
  const draw = () => {
    const cardA = ([k, [, l]]) => { const m = st.moves[k] || {}; return `<button type="button" class="mv-card ${MV.sel === k ? "on" : ""} ${m.on === false ? "off" : ""}" data-sel="${k}"><b>${esc(l)}</b><span class="muted">${m.on === false ? "off" : [m.speed && m.speed !== 1 ? `speed ${m.speed}×` : "", m.amount != null && m.amount !== 1 ? `amount ${m.amount}×` : ""].filter(Boolean).join(" · ") || "as built"}</span><span class="badge">built in</span></button>`; };
    const cardC = (c, n) => { const mv = movementOf(c.movement), name = mv?.name || c.name || "Move"; const miss = mv && !moveFits(mv, parts);
      return `<button type="button" class="mv-card ${MV.sel === "c" + n ? "on" : ""} ${c.on === false ? "off" : ""}" data-sel="c${n}"><b>${esc(name)}</b><span class="muted">${c.on === false ? "off" : esc(short(mv?.description || "", 70))}</span>${miss ? `<span class="badge waiting" data-tip="It moves parts this drawing doesn't have">no such part</span>` : ""}</button>`; };
    $(".mv-left", box).innerHTML = `<div class="muted" style="font-size:12px;margin-bottom:6px">Parts: ${esc(parts.join(", "))}</div>
      <div class="mv-cards">${acts.map(cardA).join("")}${st.custom.map(cardC).join("")}</div>
      <div class="row" style="gap:6px;margin-top:8px;flex-wrap:wrap"><button type="button" class="ghost small mv-add">＋ Add a movement</button><button type="button" class="ghost small mv-new">＋ New movement</button></div>`;
    drawSel();
  };
  const drawSel = () => {
    const sel = $(".mv-sel", box);
    if (MV.mode === "add") {
      const have = new Set(st.custom.map((c) => c.movement)), list = (S.movements || []).filter((m) => !m.action && !have.has(m.id));
      sel.innerHTML = `<div class="row between"><b>Add a movement</b><button type="button" class="ghost small mv-back">Cancel</button></div><input type="search" class="mv-q" placeholder="Search movements…" style="margin-top:6px">
        <div class="mv-pick">${list.map((m) => `<button type="button" class="mv-card" data-add="${esc(m.id)}" data-text="${esc([m.name, m.description, ...(m.tags || [])].join(" ").toLowerCase())}"><b>${esc(m.name)}</b><span class="muted">${esc(short(m.description || "", 90))}</span>
          <span class="muted" style="font-size:11px">${moveParts(m).map((p) => `${parts.includes(p) ? "✓" : "✕"} ${esc(p)}`).join(" · ")}</span></button>`).join("") || `<div class="muted">All the catalog's movements are on it. Make a new one with ＋ New movement.</div>`}</div>`;
      return;
    }
    if (MV.mode === "new") {
      sel.innerHTML = `<div class="row between"><b>A new movement</b><button type="button" class="ghost small mv-back">Cancel</button></div><div class="muted" style="font-size:12px">It goes into Catalog → Templates → Movements first (so any picture can use it), then onto this one. It plays above as you change it.</div>
        ${movementForm({ steps: [{ part: parts.find((p) => !p.startsWith("mouth")) || parts[0] || "head", kind: "swing" }] })}<div class="row" style="justify-content:flex-end;margin-top:8px"><button type="button" class="small mv-new-save">Save to the catalog and add</button></div>`;
      wireMovementForm(sel, () => { clearTimeout(drawSel.t); drawSel.t = setTimeout(play, 400); });
      return;
    }
    const isAct = !MV.sel.startsWith("c"), c = isAct ? (st.moves[MV.sel] || {}) : st.custom[Number(MV.sel.slice(1))];
    if (!c) { sel.innerHTML = ""; return; }
    const mv = isAct ? null : movementOf(c.movement), title = isAct ? MOVE_ACTS[MV.sel][1] : mv?.name || c.name || "Move";
    const num = (k, l, min, max, stp) => `<label>${l}</label><span class="row" style="gap:8px"><input type="range" class="mvs-${k}" min="${min}" max="${max}" step="${stp}" value="${c[k] ?? 1}" style="flex:1"><span class="mvs-v">${Number(c[k] ?? 1).toFixed(2)}×</span></span>`;
    sel.innerHTML = `<div class="row between"><b>${esc(title)}</b>${isAct ? "" : `<button type="button" class="ghost small danger mvs-del">Take it off</button>`}</div>
      <div class="muted" style="font-size:12px">${esc(isAct ? (S.movements || []).find((m) => m.action === MV.sel)?.description || "" : mv?.description || "")}</div>
      <div class="ss-grid" style="margin-top:8px"><label>On</label><label class="check" style="margin:0"><input type="checkbox" class="mvs-on" ${c.on !== false ? "checked" : ""}> It does this</label>
        ${num("speed", "Speed", 0.25, 4, 0.05)}${["talk", "blink", "idle"].includes(MV.sel) ? "" : num("amount", "Amount", 0, 3, 0.05)}
        ${MV.sel === "wave" ? `<label>Arm</label><select class="mvs-part"><option value="">The outer one</option>${["arm-l", "arm-r"].filter((p) => parts.includes(p)).map((p) => `<option value="${p}" ${c.part === p ? "selected" : ""}>${p === "arm-l" ? "Left" : "Right"}</option>`).join("")}</select>` : ""}
        ${isAct ? "" : `<label>When</label><select class="mvs-when"><option value="">As the movement says (${esc((MOVE_WHEN.find(([k]) => k === (mv?.when || "always")) || MOVE_WHEN[0])[1].toLowerCase())})</option>${MOVE_WHEN.map(([k, l]) => `<option value="${k}" ${c.when === k ? "selected" : ""}>${l}</option>`).join("")}</select>`}
        <label>Note</label><input class="mvs-note" maxlength="300" value="${esc(c.note || "")}" placeholder="How it should look on this one (agents read it)"></div>
      ${mv && !mv.builtin ? `<a href="${addr("templates", "movements")}" class="small mvs-open" style="display:inline-block;margin-top:6px">Change the movement itself in the catalog ↗</a>` : ""}`;
  };
  const cur = () => (MV.sel.startsWith("c") ? st.custom[Number(MV.sel.slice(1))] : (st.moves[MV.sel] ||= {}));
  const tidy = () => { Object.keys(st.moves).forEach((k) => { if (!Object.keys(st.moves[k]).length) delete st.moves[k]; }); };
  const play = () => {
    let moves = JSON.parse(JSON.stringify(st));
    if (MV.mode === "new") { const f = readMovementForm($(".mv-sel", box)); moves = { ...moves, custom: [...(moves.custom || []), { steps: f.steps, when: f.when }] }; }
    playMoves($(".mv-stage", box), { url: "/" + x.url }, moves, $(".mv-with", box).value, x.name);
  };
  box.addEventListener("click", async (e) => {
    const card = e.target.closest("[data-sel]"), add = e.target.closest("[data-add]");
    if (card) { MV.sel = card.dataset.sel; MV.mode = ""; draw(); return; }
    if (add) { st.custom.push({ movement: add.dataset.add }); MV.sel = "c" + (st.custom.length - 1); MV.mode = ""; draw(); play(); return; }
    if (e.target.closest(".mv-add")) { MV.mode = "add"; drawSel(); return; }
    if (e.target.closest(".mv-new")) { MV.mode = "new"; drawSel(); play(); return; }
    if (e.target.closest(".mv-back")) { MV.mode = ""; drawSel(); return; }
    if (e.target.closest(".mvs-del")) { st.custom.splice(Number(MV.sel.slice(1)), 1); MV.sel = "talk"; draw(); play(); return; }
    if (e.target.closest(".mv-new-save")) {
      const f = readMovementForm($(".mv-sel", box));
      if (!f.name) return toast("Give the movement a name.");
      const d = await call("POST", "movements", f).catch(() => null);
      if (!d) return;
      S.movements = [d, ...(S.movements || [])];
      st.custom.push({ movement: d.id }); MV.sel = "c" + (st.custom.length - 1); MV.mode = "";
      toast(`“${d.name}” is in Catalog → Templates → Movements, and on “${x.name}”`);
      draw(); play();
    }
  });
  box.addEventListener("input", (e) => {
    const c = cur(), t = e.target;
    if (t.matches(".mvs-speed, .mvs-amount")) { const k = t.matches(".mvs-speed") ? "speed" : "amount"; c[k] = Number(t.value); if (c[k] === 1) delete c[k]; t.parentElement.querySelector(".mvs-v").textContent = Number(t.value).toFixed(2) + "×"; }
    else if (t.matches(".mvs-note")) { if (t.value.trim()) c.note = t.value.trim(); else delete c.note; }
    else if (t.matches(".mv-q")) { const q = t.value.trim().toLowerCase(); $$("[data-add]", box).forEach((b) => { b.hidden = !!q && !b.dataset.text.includes(q); }); return; }
    else return;
    tidy(); clearTimeout(play.t); play.t = setTimeout(() => { draw(); play(); }, 350);
  });
  box.addEventListener("change", (e) => {
    const c = cur(), t = e.target;
    if (t.matches(".mvs-on")) { if (t.checked) delete c.on; else c.on = false; }
    else if (t.matches(".mvs-part")) { if (t.value) c.part = t.value; else delete c.part; }
    else if (t.matches(".mvs-when")) { if (t.value) c.when = t.value; else delete c.when; }
    else return;
    tidy(); draw(); play();
  });
  $(".mv-go", box).onclick = play;
  $(".mv-with", box).onchange = play;
  const save = async (mv) => {
    const d = await call("POST", `images/${x.id}`, { moves: (mv.custom || []).length || Object.keys(mv.moves || {}).length ? mv : null }).catch(() => null);
    if (!d) return;
    Object.assign(x, { moves: d.moves }); MV.id = "";
    const at = (S.images || []).findIndex((y) => y.id === x.id); if (at >= 0) S.images[at] = { ...S.images[at], moves: d.moves };
    toast("Movements saved: scenes use them from now on");
    $("#modal").close();
  };
  $(".mv-save", box).onclick = () => { tidy(); save({ ...(Object.keys(st.moves).length ? { moves: st.moves } : {}), ...(st.custom.length ? { custom: st.custom } : {}) }); };
  $(".mv-reset", box).onclick = () => { if (confirm("Back to how it moves as built (every change here goes)?")) save({}); };
  $("#modal").addEventListener("close", () => { $(".mv-stage", box)?._stop?.(); MV.id = ""; }, { once: true });
  draw(); play();
}
const RIG_ACTS = [["mouth-open", "talks"], ["eyes", "blinks"], ["eye-l", "blinks"], ["arm-r", "waves"], ["arm-l", "waves"], ["leg-l", "walks"], ["head", "nods"]];
const rigSummary = (rig) => [...new Set(RIG_ACTS.filter(([p]) => rig.includes(p)).map(([, a]) => a))].join(", ") || `${rig.length} parts`;
function wireImageLibrary() {
  setTimeout(measureLibrary, 1500);   // things not measured yet (new ones) are measured in the background
  $$("#img-lib .img-item[data-anim]").forEach((fig) => {   // an animation plays while the pointer is on it
    let stop = null;
    fig.addEventListener("mouseenter", async () => {
      if (stop || $(".lt-hover", fig)) return;
      const spot = Object.assign(document.createElement("div"), { className: "lt-hover" });
      spot.dataset.lottie = fig.dataset.anim;
      fig.prepend(spot);
      stop = await playLotties(fig);
    });
    fig.addEventListener("mouseleave", () => { stop?.(); stop = null; $(".lt-hover", fig)?.remove(); });
  });
  $("#im-add").onclick = () => addDialog("images");
  wireMTabs("images", () => { renderPage(); lazyMedia(); });
  const again = () => { delete PG.img; renderPage(); lazyMedia(); };
  wireTagFilter("img", again);
  wireSearch("img", again);
  wireSourceButtons($("#img-lib"));
  wirePageBars($("#img-lib"), () => {   // another page: the shown pictures are let go first
    $$("#img-lib .img-item img").forEach((im) => { im.removeAttribute("src"); im.removeAttribute("data-src"); });
    renderPage();
    lazyMedia();
  });
  $("#im-hidden").onchange = (e) => { SHOW_HIDDEN = e.target.checked; again(); };
  $$(".img-item").forEach((fig) => { $(".im-edit", fig).onclick = () => mediaEdit("images", fig.dataset.img); });
}
// ---- ＋ (Images): make an SVG image here. A character is built from choices (skin, hair, clothes, extras) and
// comes out rigged (ps-head, ps-eyes, ps-mouth-*, ps-arm-*, ps-leg-*), so it talks, blinks, waves and walks in scenes.
const CB_SKIN = { light: "#f2c9a0", wheat: "#e3ad78", brown: "#c68642", deep: "#8d5524" };
const CB_HAIR = [["short", "Short"], ["long", "Long"], ["braid", "Braid"], ["bun", "Bun"], ["curly", "Curly"], ["bald", "Bald on top"], ["none", "None"]];
const CB_OUTFIT = [["plain", "T-shirt or top"], ["kurta", "Kurta (long top)"], ["coat", "Lab coat"], ["vest", "Top with a vest"], ["sash", "Saree drape"], ["space", "Space suit"]];
const cbShade = (hex, f) => "#" + [1, 3, 5].map((i) => Math.max(0, Math.min(255, Math.round(parseInt(hex.slice(i, i + 2), 16) * f))).toString(16).padStart(2, "0")).join("");
function characterSvg(o) {
  const s = CB_SKIN[o.skin] || o.skin || CB_SKIN.wheat, sd = cbShade(s, 0.86), hair = o.hair || "#1d1410", hs = o.hair_style || "short", INK = "#2b1d14";
  const long = o.outfit === "kurta" || o.outfit === "coat" || o.outfit === "sash", coat = o.outfit === "coat", helmet = o.outfit === "space";
  const top = o.top || "#3f7fd9", bottom = o.bottom || "#4a4f63", shoes = o.shoes || "#2e2a2a";
  const out = [`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 400" width="200" height="400"><title>${esc(o.name || "Character")}</title>`];
  if (hs === "long") out.push(`<path d="M50 96 Q46 30 100 34 Q154 30 150 96 L156 210 Q100 232 44 210 Z" fill="${hair}"/>`);
  if (hs === "braid") out.push(`<path d="M52 96 Q48 32 100 36 Q152 32 148 96 L150 150 Q100 160 50 150 Z" fill="${hair}"/><g fill="${hair}">${[0, 2, 3, 3, 2].map((k, i) => `<ellipse cx="${146 - k}" cy="${150 + i * 20}" rx="11" ry="12"/>`).join("")}</g><rect x="136" y="246" width="16" height="7" rx="3" fill="#d8443c"/>`);
  if (helmet) out.push(`<rect x="66" y="150" width="68" height="90" rx="12" fill="#c9d1db"/>`);
  for (const [side, x] of [["l", 79], ["r", 101]]) {
    out.push(`<g id="ps-leg-${side}" data-pivot="${x + 10} 252"><rect x="${x}" y="248" width="20" height="132" rx="9" fill="${o.shorts ? s : bottom}"/>${o.shorts ? `<rect x="${x - 2}" y="246" width="24" height="52" rx="8" fill="${bottom}"/>` : ""}<path d="M${x - 4} 380 Q${x - 4} 366 ${x + 10} 366 Q${x + 26} 366 ${x + 28} 380 Z" fill="${shoes}"/></g>`);
  }
  out.push(`<rect x="62" y="148" width="76" height="${long ? 160 : 108}" rx="24" fill="${coat || helmet ? "#f4f6f8" : top}"/>`);
  if (coat) out.push(`<path d="M86 150 L100 196 L114 150 Z" fill="${top}"/><path d="M86 150 L96 200 L92 300 M114 150 L104 200 L108 300" stroke="#c9ced6" stroke-width="2" fill="none"/><rect x="112" y="214" width="16" height="12" rx="2" fill="#dfe3e8"/>`);
  if (helmet) out.push(`<rect x="88" y="176" width="24" height="16" rx="3" fill="#3c6fd1"/><circle cx="94" cy="184" r="3" fill="#e05252"/><circle cx="104" cy="184" r="3" fill="#f2c14e"/><path d="M62 232 H138" stroke="#c9d1db" stroke-width="6"/>`);
  if (o.outfit === "vest") out.push(`<path d="M66 160 Q62 230 68 262 L94 262 L96 158 Z M134 160 Q138 230 132 262 L106 262 L104 158 Z" fill="${o.extra || "#7a4b2a"}"/>`);
  if (o.outfit === "sash") out.push(`<path d="M66 156 L136 252 L136 290 L120 290 L62 196 Z" fill="${o.extra || "#3b6fb6"}"/><path d="M66 156 L136 252" stroke="#f2c14e" stroke-width="3"/>`);
  if (o.outfit === "kurta") out.push(`<path d="M84 150 L100 166 L116 150" stroke="${o.extra || "#d8443c"}" stroke-width="5" fill="none" stroke-linecap="round"/>`);
  const sleeve = coat || helmet ? "#f4f6f8" : top;
  for (const [side, x] of [["l", 46], ["r", 137]]) {
    out.push(`<g id="ps-arm-${side}" data-pivot="${x + 8.5} 162"><rect x="${x}" y="156" width="17" height="98" rx="8.5" fill="${s}"/><rect x="${x - 1}" y="154" width="19" height="${helmet ? 92 : 58}" rx="9" fill="${sleeve}"/><circle cx="${x + 8.5}" cy="256" r="10" fill="${helmet ? "#e8ecf0" : s}"/></g>`);
  }
  out.push(`<g id="ps-head" data-pivot="100 146">`);
  if (helmet) out.push(`<circle cx="100" cy="92" r="60" fill="#e9eef3" stroke="#b9c3cf" stroke-width="4"/>`);
  out.push(`<rect x="92" y="124" width="16" height="30" rx="6" fill="${sd}"/><circle cx="55" cy="97" r="9" fill="${sd}"/><circle cx="145" cy="97" r="9" fill="${sd}"/><circle cx="100" cy="92" r="46" fill="${s}"/>`);
  out.push({
    short: `<path d="M54 94 Q50 38 100 38 Q150 38 146 94 Q138 60 104 58 Q84 70 60 66 Q56 78 54 94Z" fill="${hair}"/>`,
    long: `<path d="M54 96 Q52 40 100 40 Q148 40 146 96 Q140 66 100 60 Q64 64 54 96Z" fill="${hair}"/>`,
    braid: `<path d="M54 94 Q52 40 100 40 Q148 40 146 94 Q132 60 100 62 Q70 60 54 94Z" fill="${hair}"/>`,
    bun: `<circle cx="100" cy="44" r="17" fill="${hair}"/><path d="M54 94 Q52 44 100 44 Q148 44 146 94 Q136 64 100 62 Q64 64 54 94Z" fill="${hair}"/>`,
    bald: `<path d="M54 100 Q52 74 64 64 Q60 84 62 104Z M146 100 Q148 74 136 64 Q140 84 138 104Z" fill="${hair}"/>`,
    curly: `<g fill="${hair}">${[[-1, .1], [-.9, .5], [-.6, .85], [-.2, 1], [.2, 1], [.6, .85], [.9, .5], [1, .1]].map(([c, sn]) => `<circle cx="${100 + 44 * c}" cy="${86 - 40 * sn}" r="15"/>`).join("")}</g>`,
    none: "",
  }[hs] || "");
  out.push(`<circle cx="74" cy="110" r="7" fill="#e88" opacity=".28"/><circle cx="126" cy="110" r="7" fill="#e88" opacity=".28"/>`);
  out.push(`<path d="M74 80 Q83 75 92 80 M108 80 Q117 75 126 80" stroke="${hs === "bald" || hs === "none" ? "#9a9a9a" : cbShade(hair, 1.2)}" stroke-width="3.5" fill="none" stroke-linecap="round"/>`);
  out.push(`<g id="ps-eyes"><ellipse cx="83" cy="95" rx="5.5" ry="7" fill="${INK}"/><ellipse cx="117" cy="95" rx="5.5" ry="7" fill="${INK}"/><circle cx="85" cy="92" r="1.8" fill="#fff"/><circle cx="119" cy="92" r="1.8" fill="#fff"/></g>`);
  if (o.glasses) out.push(`<g fill="none" stroke="#3a3a3a" stroke-width="2.5"><circle cx="83" cy="95" r="12"/><circle cx="117" cy="95" r="12"/><path d="M95 95 H105 M71 93 L58 90 M129 93 L142 90"/></g>`);
  out.push(`<path d="M100 99 Q96 108 100 110" stroke="${cbShade(s, 0.7)}" stroke-width="2.5" fill="none" stroke-linecap="round"/>`);
  if (o.bindi) out.push(`<circle cx="100" cy="74" r="3" fill="#d8443c"/>`);
  if (o.mustache) out.push(`<path d="M84 114 Q92 108 100 113 Q108 108 116 114 Q108 118 100 115 Q92 118 84 114Z" fill="${hs === "bald" || hs === "none" ? "#e6e6e6" : hair}"/>`);
  if (o.beard) out.push(`<path d="M60 104 Q62 146 100 148 Q138 146 140 104 Q126 132 100 132 Q74 132 60 104Z" fill="${hs === "bald" || hs === "none" ? "#ececec" : hair}"/>`);
  out.push(`<path id="ps-mouth-closed" d="M89 119 Q100 128 111 119" stroke="${INK}" stroke-width="3" fill="none" stroke-linecap="round"/>`);
  out.push(`<g id="ps-mouth-open" style="opacity:0"><ellipse cx="100" cy="121" rx="9" ry="7.5" fill="#5e1a1a"/><ellipse cx="100" cy="125" rx="5.5" ry="3" fill="#e46a6a"/></g>`);
  if (helmet) out.push(`<path d="M46 70 Q100 20 154 70" stroke="#ffffff" stroke-width="5" fill="none" opacity=".55"/><circle cx="100" cy="92" r="60" fill="#9fd3ff" opacity=".12"/>`);
  out.push(`</g></svg>`);
  return out.join("");
}
// ---- ＋ → Draw a character / a scene / an object: one drawing board in three modes. Layers keep parts apart (for a
// character, the layers are its rig: whatever is on "Arm, left" moves as the left arm). Ready-made shapes for each
// mode, plus ellipse, box, pen and line; every shape can be moved, resized, flipped, recoloured, copied and mirrored.
// Saved as SVG code in your images (a character comes out rigged; a scene is a 9:16 place; an object a thing).
const SKIN0 = "#e3ad78", SKIN1 = "#c99567", INK0 = "#2b1d14", HAIR0 = "#1d1410";
const dcArm = (x, sleeve, len, hand = SKIN0) => `<rect x="${x}" y="156" width="17" height="98" rx="8.5" fill="${SKIN0}"/><rect x="${x - 1}" y="154" width="19" height="${len}" rx="9" fill="${sleeve}"/><circle cx="${x + 8.5}" cy="256" r="10" fill="${hand}"/>`;
const dcLeg = (x, trousers, shoe, shortsTo = 0) => `<rect x="${x}" y="248" width="20" height="132" rx="9" fill="${shortsTo ? SKIN0 : trousers}"/>${shortsTo ? `<rect x="${x - 2}" y="246" width="24" height="${shortsTo}" rx="8" fill="${trousers}"/>` : ""}<path d="M${x - 4} 380 Q${x - 4} 366 ${x + 10} 366 Q${x + 26} 366 ${x + 28} 380 Z" fill="${shoe}"/>`;
const dcPair = (fn) => [["arm-l", fn(46)], ["arm-r", fn(137)]];
const dcLegs = (fn) => [["leg-l", fn(79)], ["leg-r", fn(101)]];
const dcEars = (l, r, y = 97) => `<circle cx="${l}" cy="${y}" r="9" fill="${SKIN1}"/><circle cx="${r}" cy="${y}" r="9" fill="${SKIN1}"/>`;
const dcNeck = `<rect x="92" y="124" width="16" height="30" rx="6" fill="${SKIN1}"/>`;
// [category, [[name, [[layer, svg], …]], …], thumbnail viewBox]
const DC_PRESETS = {
  character: [
    ["Faces", [["Round", [["head", dcNeck + dcEars(55, 145) + `<circle cx="100" cy="92" r="46" fill="${SKIN0}"/>`]]],
      ["Oval", [["head", dcNeck + dcEars(61, 139) + `<ellipse cx="100" cy="90" rx="40" ry="50" fill="${SKIN0}"/>`]]],
      ["Square", [["head", dcNeck + dcEars(56, 144) + `<rect x="56" y="48" width="88" height="90" rx="26" fill="${SKIN0}"/>`]]],
      ["Long", [["head", dcNeck + dcEars(65, 135, 92) + `<ellipse cx="100" cy="88" rx="35" ry="54" fill="${SKIN0}"/>`]]],
      ["Pointed chin", [["head", dcNeck + dcEars(57, 143, 90) + `<path d="M56 82 Q56 40 100 40 Q144 40 144 82 Q144 122 100 142 Q56 122 56 82Z" fill="${SKIN0}"/>`]]]], "30 30 140 130"],
    ["Hair", [["Short", [["head", `<path d="M54 94 Q50 38 100 38 Q150 38 146 94 Q138 60 104 58 Q84 70 60 66 Q56 78 54 94Z" fill="${HAIR0}"/>`]]],
      ["Spiky", [["head", `<path d="M54 92 L58 56 L70 66 L74 40 L88 56 L98 32 L108 56 L122 40 L126 66 L140 56 L146 92 Q140 62 100 60 Q60 62 54 92Z" fill="${HAIR0}"/>`]]],
      ["Side part", [["head", `<path d="M54 96 Q50 38 104 40 Q150 42 146 96 Q144 64 120 58 Q96 74 62 68 Q56 80 54 96Z" fill="${HAIR0}"/>`]]],
      ["Long", [["hair-back", `<path d="M50 96 Q46 30 100 34 Q154 30 150 96 L156 210 Q100 232 44 210 Z" fill="${HAIR0}"/>`], ["head", `<path d="M54 96 Q52 40 100 40 Q148 40 146 96 Q140 66 100 60 Q64 64 54 96Z" fill="${HAIR0}"/>`]]],
      ["Bob", [["hair-back", `<path d="M48 100 Q44 36 100 36 Q156 36 152 100 L152 138 Q100 148 48 138Z" fill="${HAIR0}"/>`], ["head", `<path d="M54 92 Q52 40 100 40 Q148 40 146 92 Q140 70 100 72 Q60 70 54 92Z" fill="${HAIR0}"/>`]]],
      ["Braid", [["hair-back", `<path d="M52 96 Q48 32 100 36 Q152 32 148 96 L150 150 Q100 160 50 150 Z" fill="${HAIR0}"/><g fill="${HAIR0}">${[0, 2, 3, 3, 2].map((k, i) => `<ellipse cx="${146 - k}" cy="${150 + i * 20}" rx="11" ry="12"/>`).join("")}</g><rect x="136" y="246" width="16" height="7" rx="3" fill="#d8443c"/>`], ["head", `<path d="M54 94 Q52 40 100 40 Q148 40 146 94 Q132 60 100 62 Q70 60 54 94Z" fill="${HAIR0}"/>`]]],
      ["Ponytail", [["hair-back", `<path d="M140 70 Q176 84 168 150 Q162 176 150 190 Q156 150 146 110Z" fill="${HAIR0}"/>`], ["head", `<path d="M54 94 Q52 40 100 40 Q148 40 146 94 Q136 62 100 62 Q66 62 54 94Z" fill="${HAIR0}"/>`]]],
      ["Bun", [["head", `<circle cx="100" cy="44" r="17" fill="#b9b9b9"/><path d="M54 94 Q52 44 100 44 Q148 44 146 94 Q136 64 100 62 Q64 64 54 94Z" fill="#b9b9b9"/>`]]],
      ["Curly", [["head", `<g fill="${HAIR0}">${[[-1, .1], [-.9, .5], [-.6, .85], [-.2, 1], [.2, 1], [.6, .85], [.9, .5], [1, .1]].map(([c, sn]) => `<circle cx="${100 + 44 * c}" cy="${86 - 40 * sn}" r="15"/>`).join("")}</g>`]]],
      ["Bald on top", [["head", `<path d="M54 100 Q52 74 64 64 Q60 84 62 104Z M146 100 Q148 74 136 64 Q140 84 138 104Z" fill="#e6e6e6"/>`]]],
      ["Cap", [["head", `<path d="M52 78 Q52 32 100 32 Q148 32 148 78Z" fill="#d8443c"/><rect x="40" y="70" width="104" height="11" rx="5" fill="#b8352f"/>`]]]], "30 20 140 150"],
    ["Eyes", [["Dots", [["eyes", `<circle cx="83" cy="95" r="5" fill="${INK0}"/><circle cx="117" cy="95" r="5" fill="${INK0}"/>`]]],
      ["Shiny", [["eyes", `<ellipse cx="83" cy="95" rx="5.5" ry="7" fill="${INK0}"/><ellipse cx="117" cy="95" rx="5.5" ry="7" fill="${INK0}"/><circle cx="85" cy="92" r="1.8" fill="#fff"/><circle cx="119" cy="92" r="1.8" fill="#fff"/>`]]],
      ["Big", [["eyes", `<ellipse cx="83" cy="94" rx="9" ry="11" fill="#fff"/><ellipse cx="117" cy="94" rx="9" ry="11" fill="#fff"/><ellipse cx="84" cy="96" rx="6" ry="8" fill="#3b6fb6"/><ellipse cx="116" cy="96" rx="6" ry="8" fill="#3b6fb6"/><circle cx="84" cy="96" r="3.5" fill="${INK0}"/><circle cx="116" cy="96" r="3.5" fill="${INK0}"/><circle cx="86" cy="92" r="2" fill="#fff"/><circle cx="118" cy="92" r="2" fill="#fff"/>`]]],
      ["Happy", [["eyes", `<path d="M76 98 Q83 88 90 98 M110 98 Q117 88 124 98" stroke="${INK0}" stroke-width="3.5" fill="none" stroke-linecap="round"/>`]]],
      ["Sleepy", [["eyes", `<ellipse cx="83" cy="96" rx="6" ry="5" fill="${INK0}"/><ellipse cx="117" cy="96" rx="6" ry="5" fill="${INK0}"/><path d="M75 94 Q83 88 91 94 M109 94 Q117 88 125 94" stroke="${SKIN0}" stroke-width="5" fill="none"/>`]]]], "66 76 68 36"],
    ["Mouths (closed)", [["Smile", [["mouth-closed", `<path d="M89 119 Q100 128 111 119" stroke="${INK0}" stroke-width="3" fill="none" stroke-linecap="round"/>`]]],
      ["Straight", [["mouth-closed", `<path d="M90 121 H110" stroke="${INK0}" stroke-width="3" stroke-linecap="round"/>`]]],
      ["Grin", [["mouth-closed", `<path d="M86 116 Q100 132 114 116 Z" fill="#fff" stroke="${INK0}" stroke-width="2.5" stroke-linejoin="round"/>`]]],
      ["Smirk", [["mouth-closed", `<path d="M90 121 Q102 124 112 115" stroke="${INK0}" stroke-width="3" fill="none" stroke-linecap="round"/>`]]]], "80 106 40 28"],
    ["Mouths (open, talking)", [["Open", [["mouth-open", `<ellipse cx="100" cy="121" rx="9" ry="7.5" fill="#5e1a1a"/><ellipse cx="100" cy="125" rx="5.5" ry="3" fill="#e46a6a"/>`]]],
      ["Big open", [["mouth-open", `<path d="M87 115 Q100 140 113 115 Z" fill="#5e1a1a"/><path d="M88 116 H112" stroke="#fff" stroke-width="3"/><ellipse cx="100" cy="128" rx="6" ry="3" fill="#e46a6a"/>`]]],
      ["Small o", [["mouth-open", `<ellipse cx="100" cy="121" rx="5" ry="6" fill="#5e1a1a"/>`]]]], "80 106 40 28"],
    ["Face details", [["Eyebrows", [["face", `<path d="M74 80 Q83 75 92 80 M108 80 Q117 75 126 80" stroke="${HAIR0}" stroke-width="3.5" fill="none" stroke-linecap="round"/>`]]],
      ["Cross eyebrows", [["face", `<path d="M74 76 L92 82 M108 82 L126 76" stroke="${HAIR0}" stroke-width="4" fill="none" stroke-linecap="round"/>`]]],
      ["Nose", [["face", `<path d="M100 99 Q96 108 100 110" stroke="${SKIN1}" stroke-width="2.5" fill="none" stroke-linecap="round"/>`]]],
      ["Button nose", [["face", `<ellipse cx="100" cy="106" rx="5" ry="4" fill="${SKIN1}"/>`]]],
      ["Round glasses", [["face", `<g fill="none" stroke="#3a3a3a" stroke-width="2.5"><circle cx="83" cy="95" r="12"/><circle cx="117" cy="95" r="12"/><path d="M95 95 H105 M71 93 L58 90 M129 93 L142 90"/></g>`]]],
      ["Square glasses", [["face", `<g fill="none" stroke="#3a3a3a" stroke-width="2.5"><rect x="70" y="85" width="26" height="19" rx="4"/><rect x="104" y="85" width="26" height="19" rx="4"/><path d="M96 93 H104 M70 92 L58 89 M130 92 L142 89"/></g>`]]],
      ["Moustache", [["face", `<path d="M84 114 Q92 108 100 113 Q108 108 116 114 Q108 118 100 115 Q92 118 84 114Z" fill="${HAIR0}"/>`]]],
      ["Beard", [["face", `<path d="M60 104 Q62 146 100 148 Q138 146 140 104 Q126 132 100 132 Q74 132 60 104Z" fill="${HAIR0}"/>`]]],
      ["Bindi", [["face", `<circle cx="100" cy="74" r="3" fill="#d8443c"/>`]]],
      ["Rosy cheeks", [["face", `<circle cx="74" cy="110" r="7" fill="#e88" opacity=".35"/><circle cx="126" cy="110" r="7" fill="#e88" opacity=".35"/>`]]],
      ["Freckles", [["face", `<g fill="#9a5a3a">${[[76, 106], [80, 110], [72, 110], [124, 106], [120, 110], [128, 110]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="1.4"/>`).join("")}</g>`]]]], "50 60 100 96"],
    ["Bodies", [["T-shirt", [["body", `<rect x="62" y="148" width="76" height="108" rx="24" fill="#3f7fd9"/><path d="M86 150 Q100 162 114 150" stroke="#2f62ad" stroke-width="4" fill="none"/>`]]],
      ["Kurta", [["body", `<rect x="62" y="148" width="76" height="160" rx="24" fill="#f2b632"/><path d="M84 150 L100 166 L116 150" stroke="#d8443c" stroke-width="5" fill="none" stroke-linecap="round"/>`]]],
      ["Dress", [["body", `<path d="M66 152 Q100 140 134 152 L156 300 Q100 314 44 300Z" fill="#e05a8a"/><path d="M66 200 H134" stroke="#fff" stroke-width="4" opacity=".6"/>`]]],
      ["Lab coat", [["body", `<rect x="62" y="148" width="76" height="160" rx="24" fill="#f4f6f8"/><path d="M86 150 L100 196 L114 150 Z" fill="#3a6fd8"/><path d="M86 150 L96 200 L92 300 M114 150 L104 200 L108 300" stroke="#c9ced6" stroke-width="2" fill="none"/>`]]],
      ["Hoodie", [["body", `<path d="M76 146 Q100 132 124 146 L120 160 Q100 152 80 160Z" fill="#6a8f3a"/><rect x="62" y="150" width="76" height="110" rx="24" fill="#7aa344"/><rect x="78" y="214" width="44" height="22" rx="8" fill="#6a8f3a"/>`]]],
      ["Robot", [["body", `<rect x="60" y="148" width="80" height="108" rx="8" fill="#9aa3b2"/><rect x="76" y="168" width="48" height="36" rx="4" fill="#3c4a5e"/><circle cx="88" cy="186" r="5" fill="#4fd1c5"/><circle cx="112" cy="186" r="5" fill="#f2c14e"/>`]]]], "36 136 128 180"],
    ["Arms (both)", [["Short sleeves", dcPair((x) => dcArm(x, "#3f7fd9", 58))], ["Long sleeves", dcPair((x) => dcArm(x, "#3f7fd9", 96))], ["Bare arms", dcPair((x) => dcArm(x, SKIN0, 20))],
      ["Robot arms", dcPair((x) => `<rect x="${x}" y="154" width="17" height="100" rx="4" fill="#9aa3b2"/><circle cx="${x + 8.5}" cy="204" r="6" fill="#3c4a5e"/><rect x="${x - 2}" y="250" width="21" height="14" rx="4" fill="#3c4a5e"/>`)]], "36 146 128 126"],
    ["Legs (both)", [["Trousers", dcLegs((x) => dcLeg(x, "#4a4f63", "#2e2a2a"))], ["Shorts", dcLegs((x) => dcLeg(x, "#c8a46a", "#2e2a2a", 52))],
      ["Boots", dcLegs((x) => dcLeg(x, "#4a4f63", "#7a4b2a") + `<rect x="${x - 2}" y="330" width="24" height="44" rx="5" fill="#7a4b2a"/>`)],
      ["Robot legs", dcLegs((x) => `<rect x="${x}" y="248" width="20" height="128" rx="4" fill="#9aa3b2"/><circle cx="${x + 10}" cy="312" r="6" fill="#3c4a5e"/><rect x="${x - 6}" y="368" width="32" height="12" rx="3" fill="#3c4a5e"/>`)]], "60 240 80 146"],
  ],
  scene: [
    ["Skies", [["Day sky", [["sky", `<defs><linearGradient id="{ID}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#6fb3ea"/><stop offset="1" stop-color="#d7ecf8"/></linearGradient></defs><rect width="540" height="960" fill="url(#{ID})"/>`]]],
      ["Sunset", [["sky", `<defs><linearGradient id="{ID}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3d2c6b"/><stop offset=".55" stop-color="#e7795b"/><stop offset="1" stop-color="#f7c473"/></linearGradient></defs><rect width="540" height="960" fill="url(#{ID})"/>`]]],
      ["Night", [["sky", `<defs><linearGradient id="{ID}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#070b1f"/><stop offset="1" stop-color="#2b3a75"/></linearGradient></defs><rect width="540" height="960" fill="url(#{ID})"/><g fill="#fff">${Array.from({ length: 70 }, (_, i) => `<circle cx="${(i * 97) % 540}" cy="${(i * 53) % 560}" r="${i % 5 ? 1.2 : 2}" opacity="${.4 + (i % 6) / 10}"/>`).join("")}</g>`]]],
      ["Room wall", [["sky", `<rect width="540" height="960" fill="#efe3c8"/><rect y="690" width="540" height="14" fill="#c8b48e"/>`]]]], "0 0 540 960"],
    ["Sun, moon, clouds", [["Sun", [["sky", `<circle cx="400" cy="230" r="70" fill="#ffd27f"/><circle cx="400" cy="230" r="110" fill="#ffd27f" opacity=".25"/>`]]],
      ["Moon", [["sky", `<circle cx="150" cy="220" r="64" fill="#f6ecc8"/><g fill="#e3d6a8" opacity=".7"><circle cx="132" cy="206" r="11"/><circle cx="170" cy="238" r="8"/></g>`]]],
      ["Cloud", [["sky", `<g fill="#fff" opacity=".9"><ellipse cx="260" cy="300" rx="80" ry="34"/><ellipse cx="220" cy="284" rx="46" ry="34"/><ellipse cx="300" cy="278" rx="52" ry="40"/></g>`]]],
      ["Birds", [["sky", `<g stroke="#3b3550" stroke-width="4" fill="none" stroke-linecap="round">${[[120, 250], [170, 220], [215, 262]].map(([x, y]) => `<path d="M${x} ${y} q12 -12 24 0 q12 -12 24 0"/>`).join("")}</g>`]]]], "0 100 540 400"],
    ["Far away", [["Mountains", [["far", `<path d="M-20 640 L120 380 L220 520 L330 330 L460 560 L560 440 V700 H-20Z" fill="#6c6a9c"/><path d="M120 380 L150 436 L132 430 L110 446 L96 424Z M330 330 L366 396 L344 386 L322 404 L304 382Z" fill="#fff"/>`]]],
      ["Hills", [["far", `<path d="M-20 650 Q120 520 270 610 T560 600 V720 H-20Z" fill="#7fae6a"/><path d="M-20 700 Q200 600 380 680 T560 660 V760 H-20Z" fill="#5f9455"/>`]]],
      ["City skyline", [["far", `<g fill="#5c6f8f">${[[0, 120, 300], [110, 90, 380], [195, 120, 260], [305, 100, 420], [400, 140, 330]].map(([x, w, h]) => `<rect x="${x}" y="${700 - h}" width="${w}" height="${h}"/>`).join("")}</g><g fill="#fff6c8" opacity=".7">${Array.from({ length: 40 }, (_, i) => `<rect x="${12 + (i * 37) % 520}" y="${360 + (i * 61) % 320}" width="10" height="14"/>`).join("")}</g>`]]],
      ["Sea far away", [["far", `<rect y="560" width="540" height="60" fill="#5a7fa6"/><path d="M0 560 H540" stroke="#a9c3df" stroke-width="3"/>`]]]], "0 260 540 520"],
    ["Middle", [["Tree", [["middle", `<rect x="250" y="560" width="26" height="150" rx="6" fill="#7a4b2a"/><circle cx="263" cy="520" r="70" fill="#3f8a4a"/><circle cx="215" cy="560" r="44" fill="#4f9d58"/><circle cx="312" cy="556" r="46" fill="#4f9d58"/>`]]],
      ["Pine trees", [["middle", `<g fill="#2f6b3d">${[[120, 520], [200, 480], [400, 540]].map(([x, y]) => `<path d="M${x} ${y} L${x + 50} ${y + 200} H${x - 50}Z"/>`).join("")}</g><g fill="#5a3a20">${[[120, 520], [200, 480], [400, 540]].map(([x, y]) => `<rect x="${x - 7}" y="${y + 200}" width="14" height="30"/>`).join("")}</g>`]]],
      ["House", [["middle", `<rect x="170" y="540" width="200" height="160" fill="#e8d7b9"/><path d="M150 545 L270 450 L390 545Z" fill="#b8473c"/><rect x="248" y="610" width="44" height="90" fill="#7a4b2a"/><rect x="190" y="580" width="40" height="36" fill="#9fd3ff" stroke="#fff" stroke-width="4"/><rect x="310" y="580" width="40" height="36" fill="#9fd3ff" stroke="#fff" stroke-width="4"/>`]]],
      ["Hut", [["middle", `<rect x="200" y="590" width="140" height="100" fill="#c98b5a"/><path d="M186 594 L270 510 L354 594Z" fill="#7a4b2a"/><rect x="256" y="640" width="28" height="50" fill="#4a2c18"/>`]]],
      ["Palm tree", [["middle", `<path d="M300 700 Q290 600 320 500" stroke="#8a5a32" stroke-width="16" fill="none"/><g fill="#3f8a4a">${[-60, -20, 20, 60, 100].map((a) => `<ellipse cx="320" cy="500" rx="70" ry="16" transform="rotate(${a} 320 500) translate(50 0)"/>`).join("")}</g>`]]],
      ["Street lamp", [["middle", `<rect x="96" y="480" width="10" height="230" fill="#3a3d44"/><path d="M80 480 H122 L114 466 H88Z" fill="#3a3d44"/><circle cx="101" cy="490" r="12" fill="#ffe9a8"/>`]]]], "60 420 420 320"],
    ["Ground and water", [["Grass", [["ground", `<path d="M0 690 Q270 650 540 690 V960 H0Z" fill="#5d8f3a"/><path d="M0 760 Q270 720 540 770 V960 H0Z" fill="#4c7a2f"/>`]]],
      ["Sand", [["ground", `<path d="M0 680 Q270 650 540 680 V960 H0Z" fill="#e3c49b"/>`]]],
      ["Sea", [["ground", `<rect y="620" width="540" height="340" fill="#1f4f86"/><g stroke="#8ec0f0" stroke-width="3" fill="none" opacity=".5">${Array.from({ length: 14 }, (_, i) => `<path d="M${(i * 83) % 500} ${650 + (i * 37) % 290} q16 -8 32 0"/>`).join("")}</g>`]]],
      ["Road", [["ground", `<rect y="700" width="540" height="60" fill="#b8b3aa"/><rect y="760" width="540" height="200" fill="#4a4d55"/><g fill="#f2e6b8">${[10, 130, 250, 370, 490].map((x) => `<rect x="${x}" y="852" width="60" height="10" rx="3"/>`).join("")}</g>`]]],
      ["Floor", [["ground", `<rect y="700" width="540" height="260" fill="#9c7350"/><g fill="#7f5c3f">${[752, 804, 856, 908].map((y) => `<rect y="${y}" width="540" height="2"/>`).join("")}</g>`]]]], "0 600 540 360"],
    ["In front", [["Bushes", [["front", `<g fill="#3e7a3a"><circle cx="60" cy="900" r="70"/><circle cx="150" cy="920" r="60"/><circle cx="470" cy="910" r="75"/></g>`]]],
      ["Flowers", [["front", `${[[90, 880], [150, 900], [400, 890], [460, 870]].map(([x, y]) => `<path d="M${x} ${y} V${y + 60}" stroke="#3f8a4a" stroke-width="4"/><g fill="#f2789a"><circle cx="${x - 8}" cy="${y}" r="8"/><circle cx="${x + 8}" cy="${y}" r="8"/><circle cx="${x}" cy="${y - 8}" r="8"/><circle cx="${x}" cy="${y + 8}" r="8"/></g><circle cx="${x}" cy="${y}" r="6" fill="#f2c14e"/>`).join("")}`]]],
      ["Fence", [["front", `<g fill="#d9b98a">${Array.from({ length: 10 }, (_, i) => `<path d="M${i * 56 + 8} 960 V840 L${i * 56 + 22} 824 L${i * 56 + 36} 840 V960Z"/>`).join("")}<rect y="870" width="540" height="12"/><rect y="920" width="540" height="12"/></g>`]]],
      ["Rocks", [["front", `<g fill="#8a8f98"><path d="M30 960 Q40 880 110 890 Q170 900 170 960Z"/><path d="M400 960 Q410 900 470 905 Q530 915 530 960Z"/></g>`]]]], "0 780 540 180"],
  ],
  object: [
    ["Shapes", [["Circle", [["main", `<circle cx="100" cy="100" r="70" fill="#3f7fd9"/>`]]], ["Square", [["main", `<rect x="35" y="35" width="130" height="130" rx="14" fill="#3f7fd9"/>`]]],
      ["Triangle", [["main", `<path d="M100 28 L172 160 H28Z" fill="#3f7fd9"/>`]]], ["Star", [["main", `<path d="M100 22 L120 76 L178 78 L132 114 L148 170 L100 138 L52 170 L68 114 L22 78 L80 76Z" fill="#f2c14e"/>`]]],
      ["Heart", [["main", `<path d="M100 166 Q30 118 30 76 Q30 40 64 40 Q88 40 100 64 Q112 40 136 40 Q170 40 170 76 Q170 118 100 166Z" fill="#e0445a"/>`]]],
      ["Speech bubble", [["main", `<path d="M30 50 Q30 30 50 30 H150 Q170 30 170 50 V120 Q170 140 150 140 H90 L60 168 L66 140 H50 Q30 140 30 120Z" fill="#fff" stroke="#2b1d14" stroke-width="4"/>`]]],
      ["Arrow", [["main", `<path d="M24 86 H120 V54 L176 100 L120 146 V114 H24Z" fill="#d8443c"/>`]]]], "0 0 200 200"],
    ["Things", [["Ball", [["main", `<circle cx="100" cy="100" r="70" fill="#f05a4a"/><path d="M30 100 Q100 60 170 100 M100 30 Q70 100 100 170" stroke="#fff" stroke-width="8" fill="none"/>`]]],
      ["Book", [["main", `<path d="M100 50 Q60 34 20 44 V160 Q60 150 100 166Z" fill="#3f7fd9"/><path d="M100 50 Q140 34 180 44 V160 Q140 150 100 166Z" fill="#336bba"/><path d="M100 54 Q64 40 28 50 V152 Q64 144 100 158Z" fill="#fffaf0"/><path d="M100 54 Q136 40 172 50 V152 Q136 144 100 158Z" fill="#f6efdf"/>`]]],
      ["Gift box", [["main", `<rect x="36" y="80" width="128" height="94" rx="6" fill="#d8443c"/><rect x="28" y="62" width="144" height="26" rx="5" fill="#e85a4f"/><rect x="92" y="62" width="16" height="112" fill="#f2c14e"/><path d="M100 62 Q70 30 60 50 Q58 62 100 62 Q142 62 140 50 Q130 30 100 62Z" fill="#f2c14e"/>`]]],
      ["Cup", [["main", `<path d="M46 60 H140 L130 170 Q128 180 118 180 H68 Q58 180 56 170Z" fill="#f4f6f8" stroke="#9aa3b2" stroke-width="3"/><path d="M140 84 Q176 84 172 116 Q168 140 136 138" stroke="#9aa3b2" stroke-width="10" fill="none"/><path d="M76 40 Q70 26 80 16 M100 40 Q94 26 104 16" stroke="#c9ced6" stroke-width="4" fill="none"/>`]]],
      ["Apple", [["main", `<path d="M100 60 Q60 40 42 80 Q30 120 60 160 Q80 182 100 166 Q120 182 140 160 Q170 120 158 80 Q140 40 100 60Z" fill="#d83a3a"/><path d="M100 60 Q102 40 112 28" stroke="#6b3e1f" stroke-width="6" fill="none"/><path d="M106 44 Q128 30 140 44 Q124 56 106 44Z" fill="#4f9d58"/>`]]],
      ["Flower", [["main", `<path d="M100 110 V186" stroke="#3f8a4a" stroke-width="8"/><g fill="#f2789a">${[0, 72, 144, 216, 288].map((a) => `<ellipse cx="100" cy="66" rx="20" ry="32" transform="rotate(${a} 100 90)"/>`).join("")}</g><circle cx="100" cy="90" r="18" fill="#f2c14e"/>`]]],
      ["Key", [["main", `<circle cx="64" cy="100" r="34" fill="none" stroke="#e0a33a" stroke-width="14"/><path d="M96 100 H178 M150 100 V128 M168 100 V120" stroke="#e0a33a" stroke-width="14" stroke-linecap="round"/>`]]],
      ["Bottle", [["main", `<rect x="84" y="20" width="32" height="20" rx="4" fill="#3a6fd8"/><path d="M86 40 H114 V64 Q140 76 140 104 V170 Q140 182 128 182 H72 Q60 182 60 170 V104 Q60 76 86 64Z" fill="#9fd3ff" opacity=".85"/>`]]],
      ["Light bulb", [["main", `<circle cx="100" cy="82" r="52" fill="#fff1a8"/><path d="M72 112 Q78 134 80 150 H120 Q122 134 128 112Z" fill="#fff1a8"/><rect x="80" y="150" width="40" height="30" rx="6" fill="#9aa3b2"/>`]]]], "0 0 200 200"],
  ],
};
const DC_MODES = {
  character: { title: "Draw a character", w: 200, h: 400, layer: "head", tags: "character, rigged",
    layers: [["hair-back", "Hair (behind)", "", "Hair"], ["leg-l", "Leg, left", "leg-l"], ["leg-r", "Leg, right", "leg-r"], ["body", "Body", ""], ["arm-l", "Arm, left", "arm-l"], ["arm-r", "Arm, right", "arm-r"],
      ["head", "Head and hair", "head"], ["face", "Face details (brows, nose, glasses)", "head"], ["eyes", "Eyes (blink)", "eyes"], ["mouth-closed", "Mouth, closed", "mouth-closed"], ["mouth-open", "Mouth, open (while talking)", "mouth-open"]],
    note: "Draw each part on its own layer: arms hang down from the shoulder, legs from the hip, the head sits on the neck. The open mouth is hidden except while talking (pick its layer to see it).",
    guide: `<circle cx="100" cy="92" r="46" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="62" y="148" width="76" height="108" rx="24" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="46" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="137" y="156" width="17" height="100" rx="8" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="79" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><rect x="101" y="248" width="20" height="132" rx="9" fill="none" stroke="#88a" stroke-dasharray="3 3"/><path d="M0 380 H200" stroke="#88a"/>` },
  scene: { title: "Draw a scene (a place)", w: 540, h: 960, layer: "middle", tags: "place, background",
    layers: [["sky", "Sky (and walls)", ""], ["far", "Far away", ""], ["middle", "Middle", ""], ["ground", "Ground and water", ""], ["front", "In front", ""]],
    note: "A 9:16 place to stand characters in front of: sky at the back, things further away on the layers below it, the ground, then anything in front. It's used as a scene's place picture (background).",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="6 6"><path d="M180 0 V960 M360 0 V960 M0 320 H540 M0 640 H540"/><rect x="0" y="0" width="540" height="960"/></g>` },
  object: { title: "Draw an object (a thing)", w: 200, h: 200, layer: "main", tags: "thing",
    layers: [["back", "Behind", ""], ["main", "Main", ""], ["details", "Details", ""], ["front", "In front", ""]],
    note: "A thing for scenes (a prop at the bottom corners, or anything in Pictures in this scene). Keep it centred with a little room around it.",
    guide: `<g fill="none" stroke="#88a" stroke-dasharray="4 4"><rect x="10" y="10" width="180" height="180"/><path d="M100 0 V200 M0 100 H200"/></g>` },
};
const DC_MIRROR = { "leg-l": "leg-r", "leg-r": "leg-l", "arm-l": "arm-r", "arm-r": "arm-l" };
const DC_TOOLS = [["select", "↖", "Select and drag (Delete removes, arrows nudge)"], ["ellipse", "◯", "Ellipse"], ["rect", "▭", "Rectangle"], ["round", "▢", "Rounded box"], ["pen", "✎", "Draw freehand"], ["line", "╱", "Line"]];
function drawBoard(mode = "character") {
  const M = DC_MODES[mode], W = M.w, H = M.h, LAYERS = M.layers, PRE = DC_PRESETS[mode];
  const st = { tool: "select", layer: M.layer, fill: mode === "scene" ? "#5d8f3a" : "#e3ad78", stroke: "#2b1d14", sw: 0, sel: null, undo: [], redo: [], cat: 0 };
  const thumb = (parts, vb) => `<svg viewBox="${vb}" xmlns="http://www.w3.org/2000/svg">${parts.map(([, svgs]) => svgs.replaceAll("{ID}", "t" + Math.random().toString(36).slice(2, 7))).join("")}</svg>`;
  modal(`<h2>${esc(M.title)}</h2>
    <div class="dc-wrap"><div class="dc-left">
      <div class="dc-tools">${DC_TOOLS.map(([k, ic, tip]) => `<button type="button" class="tog dc-tool" data-tool="${k}" aria-pressed="${k === st.tool}" data-tip="${esc(tip)}">${ic}</button>`).join("")}
        <span class="dc-sep"></span><label class="dc-col" data-tip="Fill colour (of new shapes, and of the selected one)">Fill<input type="color" class="dc-fill" value="${st.fill}"></label>
        <label class="dc-col" data-tip="Line colour">Line<input type="color" class="dc-stroke" value="${st.stroke}"></label>
        <label class="dc-col" data-tip="Line width (0 = no line)">Width<input type="number" class="dc-sw" min="0" max="20" step="0.5" value="${st.sw}" style="width:52px"></label>
        <span class="dc-sep"></span><button type="button" class="ghost small dc-undo" data-tip="Undo (⌘Z)" disabled>↶</button><button type="button" class="ghost small dc-redo" data-tip="Redo (⌘⇧Z)" disabled>↷</button>
        <span class="dc-selbtns"><button type="button" class="ghost small dc-smaller" data-tip="Smaller" disabled>−</button><button type="button" class="ghost small dc-bigger" data-tip="Bigger" disabled>＋</button>
          <button type="button" class="ghost small dc-flip" data-tip="Flip left ↔ right" disabled>⇆</button><button type="button" class="ghost small dc-dup" data-tip="Duplicate" disabled>⧉</button>
          ${mode === "character" ? `<button type="button" class="ghost small dc-mirror" data-tip="Copy to the other side (left ↔ right arm or leg)" disabled>⇋</button>` : ""}
          <button type="button" class="ghost small dc-front" data-tip="Bring to front in its layer" disabled>⤒</button><button type="button" class="ghost small dc-del" data-tip="Remove" disabled>🗑</button></span></div>
      <div class="dc-board"><svg class="dc-svg mode-${mode}" tabindex="0" viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg">
        <g class="dc-guide" pointer-events="none" opacity=".2">${M.guide}</g>${LAYERS.map(([k]) => `<g data-layer="${k}"></g>`).join("")}</svg></div>
      <div class="row" style="gap:10px;margin-top:6px;flex-wrap:wrap"><label class="check" style="margin:0"><input type="checkbox" class="dc-guide-on" checked> Show the guide</label>
        ${mode === "character" ? `<button type="button" class="ghost small dc-start" data-tip="Start from a built character (its shapes go on the right layers), to change it">Start from a built character</button>` : ""}
        <button type="button" class="ghost small dc-clear">Clear all</button></div></div>
    <div class="dc-right">
      <label>Ready-made shapes <span class="muted" style="font-weight:400">(click to add, then move, resize or recolour)</span></label>
      <div class="dc-cats">${PRE.map(([c], i) => `<button type="button" class="tog dc-cat" data-cat="${i}" aria-pressed="${i === 0}">${esc(c)}</button>`).join("")}</div>
      <div class="dc-presets"></div>
      <label>Layer you draw on</label><div class="dc-layers">${LAYERS.map(([k, l, part]) => `<button type="button" class="dc-layer" data-l="${k}" aria-pressed="${k === st.layer}"><span>${esc(l)}</span>${part ? `<span class="dc-rig" data-tip="Moves as the ${esc(part)}">🦴</span>` : ""}<span class="dc-n muted">0</span></button>`).join("")}</div>
      <div class="muted" style="font-size:12px;margin-top:6px">${esc(M.note)}</div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="${mode === "character" ? "e.g. Robo the robot" : mode === "scene" ? "e.g. Village by the river" : "e.g. Red gift box"}">
      <label>Tags</label>${tagEditor("tags", M.tags)}
      <div style="margin-top:8px">${mode === "object" ? `<div class="dc-objpv"></div>` : previewBox("tp-mid")}</div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add to my images</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim();
    if (!name) { toast("Give it a name."); return false; }
    if (!$$("[data-shape]", root).length) { toast("Draw something first."); return false; }
    const d = await call("POST", "images/code", { name, tags: String(fd.get("tags") || ""), svg: exportSvg(name) }).catch(() => null);
    if (!d) return false;
    toast(d.rig ? `“${d.name}” added: a rigged character (${rigSummary(d.rig)})` : `“${d.name}” added to SVG and code images`);
  });
  const m = $("#modal"), root = $("#modal-body"), svg = $(".dc-svg", root), L = (k) => $(`g[data-layer="${k}"]`, svg);
  m.classList.add("wide", "xwide");
  wireTagEditors(root);
  // every shape keeps its moves as a list (outermost first, in page units): [t,x,y] move, [s,f,cx,cy] resize, [f,cx] flip, [m] mirror
  const ops = (el) => { try { return JSON.parse(el.dataset.ops || "[]"); } catch { return []; } };
  const setOps = (el, o) => { el.dataset.ops = JSON.stringify(o); el.setAttribute("transform", o.map((x) => x[0] === "t" ? `translate(${x[1]} ${x[2]})` : x[0] === "s" ? `translate(${x[2]} ${x[3]}) scale(${x[1]}) translate(${-x[2]} ${-x[3]})` : x[0] === "f" ? `translate(${2 * x[1]} 0) scale(-1 1)` : `translate(${W} 0) scale(-1 1)`).join(" ")); };
  const centre = (el) => { const r = el.getBoundingClientRect(), p = svg.createSVGPoint(), inv = svg.getScreenCTM().inverse(); p.x = r.left + r.width / 2; p.y = r.top + r.height / 2; const q = p.matrixTransform(inv); return [Math.round(q.x * 10) / 10, Math.round(q.y * 10) / 10]; };
  const snapshot = () => LAYERS.map(([k]) => L(k).innerHTML);
  const histBtns = () => { $(".dc-undo", root).disabled = !st.undo.length; $(".dc-redo", root).disabled = !st.redo.length; };
  const pushUndo = () => { st.undo.push(snapshot()); if (st.undo.length > 80) st.undo.shift(); st.redo = []; MODAL.dirty = true; histBtns(); };
  const counts = () => LAYERS.forEach(([k]) => { $(`.dc-layer[data-l="${k}"] .dc-n`, root).textContent = L(k).childElementCount; });
  const showMouth = () => { if (mode !== "character") return; L("mouth-open").style.opacity = st.layer === "mouth-open" ? "1" : "0"; L("mouth-closed").style.opacity = st.layer === "mouth-open" ? ".25" : "1"; };
  const select = (el) => {
    $$("[data-shape].dc-on", svg).forEach((x) => x.classList.remove("dc-on"));
    st.sel = el; el?.classList.add("dc-on");
    $$(".dc-selbtns button", root).forEach((b) => { b.disabled = !el; });
  };
  const pt = (e) => { const p = svg.createSVGPoint(); p.x = e.clientX; p.y = e.clientY; const q = p.matrixTransform(svg.getScreenCTM().inverse()); return { x: Math.round(q.x * 10) / 10, y: Math.round(q.y * 10) / 10 }; };
  const style = (el, closed = true) => { el.setAttribute("fill", closed ? st.fill : "none"); if (st.sw > 0 || !closed) { el.setAttribute("stroke", st.stroke); el.setAttribute("stroke-width", String(st.sw > 0 ? st.sw : 3)); el.setAttribute("stroke-linecap", "round"); el.setAttribute("stroke-linejoin", "round"); } el.dataset.shape = "1"; };
  const refresh = () => { counts(); pv?.refresh(); objPv(); };
  // ready-made shapes: each goes onto its own layer(s); the layer you're on switches to the first one
  const drawPresets = () => {
    const [, list, vb] = PRE[st.cat];
    $(".dc-presets", root).innerHTML = list.map(([name, parts], i) => `<button type="button" class="dc-pre" data-pre="${i}" data-tip="${esc(name)}">${thumb(parts, vb)}<span>${esc(name)}</span></button>`).join("");
  };
  $(".dc-cats", root).addEventListener("click", (e) => { const b = e.target.closest("[data-cat]"); if (!b) return; st.cat = Number(b.dataset.cat); $$(".dc-cat", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); drawPresets(); });
  $(".dc-presets", root).addEventListener("click", (e) => {
    const b = e.target.closest("[data-pre]"); if (!b) return;
    pushUndo();
    const [, parts] = PRE[st.cat][1][Number(b.dataset.pre)];
    let last = null;
    for (const [layer, markup] of parts) {
      const g = document.createElementNS("http://www.w3.org/2000/svg", "g");
      g.innerHTML = markup.replaceAll("{ID}", "g" + Math.random().toString(36).slice(2, 8));
      g.dataset.shape = "1"; setOps(g, []);
      L(layer).appendChild(g); last = g;
    }
    const layer = parts[0][0];
    st.layer = layer; $$(".dc-layer", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.l === layer)));
    $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x.dataset.tool === "select"))); st.tool = "select"; svg.style.cursor = "default";
    showMouth(); select(last); refresh();
  });
  let drag = null;
  svg.addEventListener("pointerdown", (e) => {
    svg.focus({ preventScroll: true });   // so ⌘Z, ⌘⇧Z, Delete and the arrow keys reach the board
    const p = pt(e), target = e.target.closest("[data-shape]");
    const top = target && target.parentNode.closest?.("[data-shape]") ? target.parentNode.closest("[data-shape]") : target;   // a ready-made shape moves as one
    if (st.tool === "select") {
      if (!top) return select(null);
      select(top); pushUndo();
      const o = ops(top); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]);
      drag = { mode: "move", el: top, x: p.x, y: p.y, o, tx: o[0][1], ty: o[0][2] };
    } else {
      pushUndo();
      const el = document.createElementNS("http://www.w3.org/2000/svg", st.tool === "ellipse" ? "ellipse" : st.tool === "pen" || st.tool === "line" ? "path" : "rect");
      style(el, !["pen", "line"].includes(st.tool));
      if (st.tool === "round") el.setAttribute("rx", "8");
      L(st.layer).appendChild(el);
      drag = { mode: st.tool, el, x: p.x, y: p.y, pts: [p] };
    }
    try { svg.setPointerCapture(e.pointerId); } catch { /* a synthetic pointer */ }
    e.preventDefault();
  });
  svg.addEventListener("pointermove", (e) => {
    if (!drag) return;
    const p = pt(e), { el } = drag, x0 = Math.min(drag.x, p.x), y0 = Math.min(drag.y, p.y), w = Math.abs(p.x - drag.x), h = Math.abs(p.y - drag.y);
    if (drag.mode === "move") { drag.o[0] = ["t", Math.round((drag.tx + p.x - drag.x) * 10) / 10, Math.round((drag.ty + p.y - drag.y) * 10) / 10]; setOps(el, drag.o); }
    else if (drag.mode === "ellipse") { el.setAttribute("cx", (drag.x + p.x) / 2); el.setAttribute("cy", (drag.y + p.y) / 2); el.setAttribute("rx", w / 2); el.setAttribute("ry", h / 2); }
    else if (drag.mode === "rect" || drag.mode === "round") { el.setAttribute("x", x0); el.setAttribute("y", y0); el.setAttribute("width", w); el.setAttribute("height", h); if (drag.mode === "round") el.setAttribute("rx", Math.min(w, h) / 2.5); }
    else if (drag.mode === "line") el.setAttribute("d", `M${drag.x} ${drag.y} L${p.x} ${p.y}`);
    else if (drag.mode === "pen") {   // smoothed through the midpoints of the points drawn
      drag.pts.push(p);
      const ps = drag.pts; let d = `M${ps[0].x} ${ps[0].y}`;
      for (let i = 1; i < ps.length - 1; i++) d += ` Q${ps[i].x} ${ps[i].y} ${((ps[i].x + ps[i + 1].x) / 2).toFixed(1)} ${((ps[i].y + ps[i + 1].y) / 2).toFixed(1)}`;
      el.setAttribute("d", d + (ps.length > 1 ? ` L${ps.at(-1).x} ${ps.at(-1).y}` : ""));
    }
  });
  svg.addEventListener("pointerup", () => {
    if (!drag) return;
    const { el, mode: dm } = drag; drag = null;
    if (dm !== "move") {
      const b = el.getBBox();
      if (b.width < 1.5 && b.height < 1.5) { el.remove(); st.undo.pop(); histBtns(); }   // a click, not a shape
      else { setOps(el, []); select(null); }   // not kept selected: a colour picked next is for the next shape
    }
    refresh();
  });
  const recolour = (el, attr, value) => {   // a drawn shape, or the main colour of a ready-made one (the colour most of it uses)
    if (el.tagName !== "g") { if (el.getAttribute(attr) && el.getAttribute(attr) !== "none") el.setAttribute(attr, value); return; }
    const all = [...el.querySelectorAll(`[${attr}]`)].filter((x) => !/^(none|url)/.test(x.getAttribute(attr)));
    if (!all.length) return;
    const tally = {}; all.forEach((x) => { const c = x.getAttribute(attr); tally[c] = (tally[c] || 0) + 1; });
    const main = el.dataset[`main${attr}`] || Object.entries(tally).sort((a, b) => b[1] - a[1])[0][0];
    all.filter((x) => x.getAttribute(attr) === main).forEach((x) => x.setAttribute(attr, value));
    el.dataset[`main${attr}`] = value;
  };
  root.addEventListener("keydown", (e) => {
    if (e.target.matches("input, textarea")) return;
    if ((e.metaKey || e.ctrlKey) && (e.key === "y" || (e.key.toLowerCase() === "z" && e.shiftKey))) { e.preventDefault(); redo(); return; }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "z") { e.preventDefault(); undo(); return; }
    if (!st.sel) return;
    if (e.key === "Delete" || e.key === "Backspace") { e.preventDefault(); pushUndo(); st.sel.remove(); select(null); refresh(); }
    const nudge = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key];
    if (nudge) { e.preventDefault(); pushUndo(); const o = ops(st.sel); if (o[0]?.[0] !== "t") o.unshift(["t", 0, 0]); const k = e.shiftKey ? 5 : 1; o[0] = ["t", o[0][1] + nudge[0] * k, o[0][2] + nudge[1] * k]; setOps(st.sel, o); refresh(); }
  });
  const restore = (snap) => { LAYERS.forEach(([k], i) => { L(k).innerHTML = snap[i]; }); select(null); refresh(); histBtns(); };
  const undo = () => { const snap = st.undo.pop(); if (!snap) return; st.redo.push(snapshot()); restore(snap); };   // ↶ and ↷ step through every change
  const redo = () => { const snap = st.redo.pop(); if (!snap) return; st.undo.push(snapshot()); restore(snap); };
  $$(".dc-tool", root).forEach((b) => b.onclick = () => {   // a drawing tool lets go of the selection, so new colours are for new shapes
    st.tool = b.dataset.tool; $$(".dc-tool", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
    svg.style.cursor = st.tool === "select" ? "default" : "crosshair";
    if (st.tool !== "select") select(null);
  });
  $$(".dc-layer", root).forEach((b) => b.onclick = () => { st.layer = b.dataset.l; $$(".dc-layer", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); showMouth(); });
  $(".dc-fill", root).oninput = (e) => { st.fill = e.target.value; if (st.sel) { recolour(st.sel, "fill", st.fill); refresh(); } };
  $(".dc-stroke", root).oninput = (e) => { st.stroke = e.target.value; if (st.sel) { recolour(st.sel, "stroke", st.stroke); refresh(); } };
  $(".dc-sw", root).oninput = (e) => { st.sw = Number(e.target.value) || 0; if (st.sel && st.sel.tagName !== "g") { if (st.sw > 0) { st.sel.setAttribute("stroke", st.stroke); st.sel.setAttribute("stroke-width", String(st.sw)); } else if (st.sel.getAttribute("fill") !== "none") st.sel.removeAttribute("stroke"); refresh(); } };
  const around = (k) => { if (!st.sel) return; pushUndo(); const [cx, cy] = centre(st.sel); const o = ops(st.sel); o.unshift(k === "f" ? ["f", cx] : ["s", k, cx, cy]); setOps(st.sel, o); refresh(); };
  $(".dc-bigger", root).onclick = () => around(1.12);
  $(".dc-smaller", root).onclick = () => around(1 / 1.12);
  $(".dc-flip", root).onclick = () => around("f");
  $(".dc-undo", root).onclick = undo;
  $(".dc-redo", root).onclick = redo;
  $(".dc-del", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.remove(); select(null); refresh(); };
  $(".dc-front", root).onclick = () => { if (!st.sel) return; pushUndo(); st.sel.parentNode.appendChild(st.sel); refresh(); };
  $(".dc-dup", root).onclick = () => { if (!st.sel) return; pushUndo(); const c = st.sel.cloneNode(true); const o = ops(c); o.unshift(["t", 6, 6]); setOps(c, o); st.sel.after(c); select(c); refresh(); };
  $(".dc-mirror", root)?.addEventListener("click", () => {   // a copy flipped across the middle, on the other side's layer (left arm ↔ right arm)
    if (!st.sel) return; pushUndo();
    const c = st.sel.cloneNode(true), from = st.sel.parentNode.dataset.layer, o = ops(c);
    c.classList.remove("dc-on"); o.unshift(["m"]); setOps(c, o);
    L(DC_MIRROR[from] || from).appendChild(c); select(c); refresh();
  });
  $(".dc-guide-on", root).onchange = (e) => { $(".dc-guide", svg).style.display = e.target.checked ? "" : "none"; };
  $(".dc-clear", root).onclick = () => { if (!$$("[data-shape]", svg).length || !confirm("Clear the whole drawing?")) return; pushUndo(); LAYERS.forEach(([k]) => { L(k).innerHTML = ""; }); select(null); refresh(); };
  $(".dc-start", root)?.addEventListener("click", () => {   // a built character's shapes, sorted onto the layers
    if ($$("[data-shape]", svg).length && !confirm("Replace the drawing with a built character?")) return;
    pushUndo();
    const doc = new DOMParser().parseFromString(characterSvg({}), "image/svg+xml");
    LAYERS.forEach(([k]) => { L(k).innerHTML = ""; });
    const put = (k, el) => { const c = document.importNode(el, true); c.removeAttribute("id"); c.dataset.shape = "1"; if (c.getAttribute("style")) c.removeAttribute("style"); setOps(c, []); L(k).appendChild(c); };
    let legsSeen = false;
    [...doc.documentElement.children].forEach((el) => {
      const id = el.id || "";
      if (el.nodeName === "title") return;
      if (id.startsWith("ps-leg-") || id.startsWith("ps-arm-")) { legsSeen = true; [...el.children].forEach((x) => put(id.slice(3), x)); return; }
      if (id === "ps-head") {
        [...el.children].forEach((x) => { const xid = x.id || "";
          if (xid === "ps-eyes") [...x.children].forEach((y) => put("eyes", y));
          else if (xid === "ps-mouth-open") [...x.children].forEach((y) => put("mouth-open", y));
          else if (xid === "ps-mouth-closed") put("mouth-closed", x);
          else put(x.matches("path[stroke]") && !x.getAttribute("fill")?.startsWith("#") ? "face" : "head", x); });
        return;
      }
      put(legsSeen ? "body" : "hair-back", el);
    });
    select(null); showMouth(); refresh();
  });
  // the drawing as SVG code. A character: layers become its rig parts (ps-…), each turning where it joins the body.
  const inner = (k) => [...L(k).children].map((x) => { const c = x.cloneNode(true); c.classList.remove("dc-on"); c.removeAttribute("class"); [c, ...c.querySelectorAll("[data-shape]")].forEach((y) => { delete y.dataset.shape; delete y.dataset.ops; delete y.dataset.mainfill; delete y.dataset.mainstroke; }); return c.outerHTML; }).join("");
  const exportSvg = (name) => {
    const head = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" width="${W}" height="${H}"><title>${esc(name || M.title)}</title>`;
    if (mode !== "character") return head + LAYERS.map(([k]) => inner(k)).join("") + "</svg>";
    const box = (k) => { try { const b = L(k).getBBox(); return b.width || b.height ? b : null; } catch { return null; } };
    const grp = (id, k, pivot) => { const b = box(k); if (!b) return ""; const pv = pivot(b); return `<g id="ps-${id}" data-pivot="${pv[0].toFixed(1)} ${pv[1].toFixed(1)}">${inner(k)}</g>`; };
    const limb = (b) => [b.x + b.width / 2, b.y + Math.min(8, b.height * 0.08)];
    const hb = box("head") || box("face") || box("eyes");
    const headG = hb ? `<g id="ps-head" data-pivot="${(hb.x + hb.width / 2).toFixed(1)} ${(hb.y + hb.height).toFixed(1)}">${inner("head")}${inner("face")}${L("eyes").childElementCount ? `<g id="ps-eyes">${inner("eyes")}</g>` : ""}${L("mouth-closed").childElementCount ? `<g id="ps-mouth-closed">${inner("mouth-closed")}</g>` : ""}${L("mouth-open").childElementCount ? `<g id="ps-mouth-open" style="opacity:0">${inner("mouth-open")}</g>` : ""}</g>` : "";
    return `${head}${inner("hair-back")}${grp("leg-l", "leg-l", limb)}${grp("leg-r", "leg-r", limb)}${inner("body")}${grp("arm-l", "arm-l", limb)}${grp("arm-r", "arm-r", limb)}${headG}</svg>`;
  };
  // preview: a character waving and talking; a scene as a place being revealed; an object on its own
  const dataUrl = () => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(exportSvg($("[name=name]", root).value));
  const pv = mode === "object" ? null : wirePreviewBox($(".tp-pv", root), () => mode === "character"
    ? [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg: exportSvg($("[name=name]", root).value), url: "" }], text: $("[name=name]", root).value || "Hello!", narration: "Hello! I was drawn from scratch, and I can talk, blink and wave." }, 5]
    : [{ ...(tplOf("place-reveal")?.slots || soloSlots(blockOf("slow-zoom-in") || {})) }, {}, { place: dataUrl(), chars: [], text: $("[name=name]", root).value || "", narration: "" }, 5]);
  const objPv = () => { const b = $(".dc-objpv", root); if (b) b.innerHTML = $$("[data-shape]", svg).length ? `<img alt="" src="${dataUrl()}">` : `<span class="muted">Your object shows here.</span>`; };
  m.addEventListener("close", () => { m.classList.remove("wide", "xwide"); $(".tp-stage", root)?._stop?.(); }, { once: true });
  drawPresets(); showMouth(); counts(); objPv();
}
const drawCharacter = () => drawBoard("character");
// ＋: what to make
function newSvgDialog() {
  modal(`<h2>Make an SVG image</h2>
    <div class="nsv-choices">
      <button type="button" class="nsv-choice" data-nsv="character"><span class="nsv-ic">🧍</span><b>Build a character</b><span class="muted">Quick: pick skin, hair, clothes and extras on a ready body. It comes out rigged: it talks, blinks, waves and walks in scenes.</span></button>
      <button type="button" class="nsv-choice" data-nsv="draw"><span class="nsv-ic">✏️</span><b>Draw a character</b><span class="muted">From scratch or from ready-made faces, hair, eyes, mouths, bodies, arms and legs, each on its own layer. The layers become the rig, so it moves too.</span></button>
      <button type="button" class="nsv-choice" data-nsv="scene"><span class="nsv-ic">🏞</span><b>Draw a scene</b><span class="muted">A 9:16 place: skies, sun and moon, mountains, houses, trees, ground and water, in layers from the back to the front.</span></button>
      <button type="button" class="nsv-choice" data-nsv="object"><span class="nsv-ic">🎁</span><b>Draw an object</b><span class="muted">A thing for scenes: shapes (star, heart, arrow, speech bubble) and things (ball, book, gift, cup, apple, flower, key…).</span></button>
      <button type="button" class="nsv-choice" data-nsv="code"><span class="nsv-ic">&lt;/&gt;</span><b>Paste SVG code</b><span class="muted">A drawing from a design app, an AI agent, or written by hand: a place, a thing, a logo, or your own rigged character.</span></button>
    </div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $$("[data-nsv]", $("#modal-body")).forEach((b) => b.onclick = () => { const k = b.dataset.nsv; $("#modal").close(); setTimeout(() => k === "code" ? svgCodeDialog() : k === "draw" ? drawBoard("character") : k === "scene" ? drawBoard("scene") : k === "object" ? drawBoard("object") : characterBuilder(), 0); });
}
// Build a character: choices on the left, the character talking on the right (the same as in a scene).
function characterBuilder() {
  const st = { name: "", tags: "character, person, rigged", skin: "wheat", hair_style: "short", hair: "#1d1410", outfit: "plain", top: "#3f7fd9", extra: "#d8443c", bottom: "#4a4f63", shorts: false, shoes: "#2e2a2a", glasses: false, bindi: false, mustache: false, beard: false };
  const col = (k, label) => `<label class="cb-col">${label}<input type="color" name="${k}" value="${st[k]}"></label>`;
  const chk = (k, label) => `<label class="check" style="margin:0"><input type="checkbox" name="${k}"> ${label}</label>`;
  modal(`<h2>Build a character</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Rohan, boy in a green t-shirt">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter, or click a suggestion)</span></label>${tagEditor("tags", st.tags)}
      <label>Skin</label><div class="cb-skins">${Object.entries(CB_SKIN).map(([k, c]) => `<label class="cb-skin" style="background:${c}" data-tip="${k}"><input type="radio" name="skin" value="${k}" ${k === st.skin ? "checked" : ""}></label>`).join("")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Hair</label><select name="hair_style">${CB_HAIR.map(([k, l]) => `<option value="${k}" ${k === st.hair_style ? "selected" : ""}>${l}</option>`).join("")}</select></div>${col("hair", "Hair colour")}</div>
      <div class="row" style="gap:10px;flex-wrap:wrap;align-items:flex-end">
        <div><label>Clothes</label><select name="outfit">${CB_OUTFIT.map(([k, l]) => `<option value="${k}" ${k === st.outfit ? "selected" : ""}>${l}</option>`).join("")}</select></div>
        ${col("top", "Top")}${col("extra", "Trim, vest or drape")}${col("bottom", "Trousers")}${col("shoes", "Shoes")}</div>
      <div class="row" style="gap:12px;flex-wrap:wrap;margin-top:8px">${chk("shorts", "Shorts")}${chk("glasses", "Glasses")}${chk("bindi", "Bindi")}${chk("mustache", "Moustache")}${chk("beard", "Beard")}</div>
    </div>
    <div><label>Talking, as in a scene</label>${previewBox("tp-mid")}<div class="muted" style="font-size:12px;margin-top:6px">Rigged: talks, blinks, nods, waves and walks. You can change it later as SVG code (its file is in your images).</div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add to my images</button></div>`,
  async () => {
    const o = read();
    if (!o.name) { toast("Give it a name."); return false; }
    const d = await call("POST", "images/code", { name: o.name, tags: o.tags, svg: characterSvg(o) }).catch(() => null);
    if (!d) return false;
    toast(`“${d.name}” added: a rigged character (${rigSummary(d.rig || [])})`);
  });
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide");
  wireTagEditors(root);
  const read = () => { const f = new FormData(root.closest("form") || undefined); const o = { ...st };
    $$("input, select", root).forEach((x) => { if (!x.name || x.classList.contains("tag-in")) return; if (x.type === "checkbox") o[x.name] = x.checked; else if (x.type === "radio") { if (x.checked) o[x.name] = x.value; } else o[x.name] = x.value.trim(); });
    return o; };
  const pv = wirePreviewBox($(".tp-pv", root), () => {
    const o = read(), svg = characterSvg(o);
    return [{ ...soloSlots(blockOf("wave-hello")), layout: "one-centre" }, {}, { place: SAMPLE.place, chars: [{ svg, url: "" }], text: o.name || "Hello!", narration: "Hello! I'm a new character, and I can talk, blink and wave." }, 5];
  });
  $(".tp-pv-play", root).click();
  m.addEventListener("close", () => { m.classList.remove("wide"); $(".tp-stage", root)?._stop?.(); }, { once: true });
  root.addEventListener("input", () => pv.refresh());
  root.addEventListener("change", () => pv.refresh());
}
// ＋ SVG code: paste a drawing made in code (or a rigged character); it's cleaned of anything that could run.
function svgCodeDialog() {
  let layers = [];   // the pasted SVG's layers (ids and groups), for the rig step
  modal(`<h2>Add SVG code</h2>
    <div class="muted" style="font-size:12px">Paste an SVG: a drawing in code, from a design app (Export → SVG), or written by an AI agent. Scripts and outside links are taken out.</div>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="80" required placeholder="e.g. Meera, girl in a yellow kurta">
      <label>Tags <span class="muted" style="font-weight:400">(type any tag and press Enter, or click a suggestion)</span></label>${tagEditor("tags", userTag(TAGF.img, IMG_AUTO))}
      <label>SVG code</label><textarea name="svg" rows="11" required placeholder="<svg viewBox=&quot;0 0 200 400&quot; …>…</svg>" style="font-family:ui-monospace,Menlo,monospace;font-size:11px"></textarea>
      <details class="clip-prompt rig-box"><summary>🦴 Make it move (rig) <span class="ep-hint rig-state">paste a character first</span></summary>
        <div class="muted" style="font-size:12px;margin:4px 0">A rigged character talks, blinks, nods, waves and walks in scenes. Point each part at the layer (group) of your drawing that is that part; leave the rest on “—”. Layers already named <code>ps-head</code>, <code>ps-eyes</code>… are found by themselves.</div>
        <div class="ss-grid rig-parts"></div></details></div>
      <div><label>Looks like</label><div class="svg-pv"><span class="muted">Paste code to see it</span></div><div class="muted svg-rig" style="font-size:12px;margin-top:6px"></div></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Add</button></div>`,
  async (fd) => {
    let code = String(fd.get("svg") || "");
    const chosen = $$("[data-rig]", $("#modal-body")).filter((x) => x.value);
    if (chosen.length) {   // name the chosen layers ps-<part> (the open mouth hidden until it talks)
      const { doc } = svgLayers(code);
      if (doc) {
        chosen.forEach((sel) => { const part = sel.dataset.rig; doc.querySelectorAll(`[id="ps-${part}"]`).forEach((o) => o.removeAttribute("id")); });
        chosen.forEach((sel) => { const el = doc.querySelector(`[data-layer="${sel.value}"]`); if (!el) return; el.id = `ps-${sel.dataset.rig}`;
          if (sel.dataset.rig === "mouth-open" && !/opacity\s*:\s*0/.test(el.getAttribute("style") || "")) el.setAttribute("style", `${el.getAttribute("style") || ""};opacity:0`); });
        doc.querySelectorAll("[data-layer]").forEach((el) => el.removeAttribute("data-layer"));
        code = new XMLSerializer().serializeToString(doc.documentElement);
      }
    }
    const d = await call("POST", "images/code", { name: String(fd.get("name") || "").trim(), tags: String(fd.get("tags") || ""), svg: code }).catch(() => null);
    if (!d) return false;
    toast(d.rig ? `“${d.name}” added: a rigged character (${rigSummary(d.rig)})` : `“${d.name}” added to SVG and code images`);
  });
  $("#modal").classList.add("wide");
  $("#modal").addEventListener("close", () => $("#modal").classList.remove("wide"), { once: true });
  const root = $("#modal-body"), ta = $("[name=svg]", root);
  wireTagEditors(root);
  const showRig = () => {
    const found = new Set($$("[data-rig]", root).filter((x) => x.value).map((x) => x.dataset.rig));
    $(".svg-rig", root).textContent = found.size ? `🦴 Rigged character: ${rigSummary([...found])}` : "";
    $(".rig-state", root).textContent = !layers.length ? "paste a character first" : found.size ? `${found.size} of 8 parts` : `${layers.length} layers found`;
  };
  ta.addEventListener("input", () => {   // shown as a picture (an <img> never runs anything inside it)
    const code = ta.value.trim(), ok = /^<svg[\s>][\s\S]*<\/svg>$/i.test(code.replace(/^<\?xml[\s\S]*?\?>\s*/i, ""));
    $(".svg-pv", root).innerHTML = ok ? `<img alt="" src="data:image/svg+xml;charset=utf-8,${encodeURIComponent(code)}">` : `<span class="muted">${code ? "That doesn't look like SVG code yet (it starts with <svg and ends with </svg>)." : "Paste code to see it"}</span>`;
    layers = ok ? svgLayers(code).layers : [];
    $(".rig-parts", root).innerHTML = layers.length ? RIG_PARTS.map(([part, label]) => `<label>${esc(label)}</label><select data-rig="${part}"><option value="">—</option>${layers.map((l) => `<option value="${l.key}" ${l.part === part ? "selected" : ""}>${esc(l.label)}</option>`).join("")}</select>`).join("")
      : `<span class="muted" style="font-size:12px">${ok ? "This drawing has no named layers or groups to move." : ""}</span>`;
    showRig();
  });
  root.addEventListener("change", (e) => { if (e.target.matches("[data-rig]")) showRig(); });
}

function editSite(x, kind = "video", medium = "") {
  const st = x || { name: "", url: "https://", note: "", domains: [], plan: "free + paid", kind, type: "website", ...(medium ? { media: [medium] } : {}) };
  modal(`
    <h2>${x ? `Edit your ${x.type === "api" ? "open API" : "website"}` : "Add your own website or open API"}</h2>
    <div class="muted">A website you use (free or paid), or an open API (a free service asked directly, with no account). It's kept in <code>user-data/connections/sites/</code>.</div>
    <label>Type</label><select name="type"><option value="website" ${st.type === "api" ? "" : "selected"}>Website: a page you open and use</option><option value="api" ${st.type === "api" ? "selected" : ""}>Open API: a free service asked directly (no account)</option></select>
    <label>Name</label><input name="name" required value="${esc(st.name)}" ${x ? "readonly" : ""} placeholder="e.g. My favourite generator">
    <label>Address (the page the studio opens, or the API's documentation)</label><input name="url" required type="url" pattern="https?://.+" value="${esc(st.url)}">
    <label>Kind</label>
    <select name="kind">${[["video", "Video (makes video from words)"], ["clipping", "Clipping (cuts long videos into shorts)"], ["captions", "Captions (adds captions to a finished video)"],
      ["audio", "Audio (music or voiceovers)"], ["images", "Images (makes pictures)"], ["scoring", "Scoring (rates a generation)"], ["background-removal", "Background removal (cuts a subject out)"]].map(([k, l]) => `<option value="${k}" ${siteKind(st) === k ? "selected" : ""}>${l}</option>`).join("")}</select>
    <div class="site-media" ${["scoring", "background-removal"].includes(siteKind(st)) ? "" : "hidden"}><label>Works on</label><select name="media">${Object.entries(MEDIUM_WORD).map(([k, l]) => `<option value="${k}" ${siteMedia(st)[0] === k ? "selected" : ""}>${l[0].toUpperCase() + l.slice(1)}</option>`).join("")}</select></div>
    <div class="api-only" ${st.type === "api" ? "" : "hidden"}><label>Test address (optional: a small search that answers quickly; empty = the address above)</label><input name="test" type="url" value="${esc(st.test || "")}" placeholder="https://api.example.org/search?q=cat&limit=1"></div>
    <label>Plan</label>
    <select name="plan">${["free", "free + paid", "paid"].map((p) => `<option ${p === (st.plan || "free + paid") ? "selected" : ""}>${p}</option>`).join("")}</select>
    <label>Notes (price, credits, watermark, what it's good at)</label><textarea name="note" rows="2">${esc(st.note)}</textarea>
    <label>Extra download domains (optional, comma-separated)</label><input name="domains" value="${esc((st.domains || []).join(", "))}" placeholder="e.g. cdn.example-video.com">
    <div class="muted" style="font-size:12px">Only needed if the site's videos come from a different domain than its address, and downloads stay <i>waiting</i>. Open the video in Finder → Get Info → "Where from" shows it.</div>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${x ? `<button type="button" class="danger" id="site-del">Remove</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries(fd);
    if (x) body.id = x.id;
    if (!["scoring", "background-removal"].includes(body.kind)) delete body.media;
    const page = connPageOf(body);   // show it in its own part of Connections
    const was = x && { id: x.id, name: x.name, url: x.url, note: x.note || "", plan: x.plan, kind: siteKind(x), type: x.type || "website", test: x.test || "", domains: (x.domains || []).join(", ") };
    let sid = x?.id;
    const saved = await act(x ? `Edited the site “${x.name}”` : `Added the site “${body.name}”`,
      async () => { const d = await call("POST", "sites", sid ? { ...body, id: sid } : body); sid = d.id; return d; },
      () => x ? call("POST", "sites", was) : call("DELETE", `sites/${sid}`), addr(page)).catch(() => null);
    if (!saved) return false;
    toast(`${saved.name} saved in ${KIND_INFO[siteKind(saved)][0]}`);
    go(page);
    setTimeout(() => { const card = $(`[data-site-tile="${CSS.escape(saved.id)}"]`); card?.scrollIntoView({ block: "center" }); card?.classList.add("flash"); }, 60);
  });
  $('#modal-body [name="type"]').onchange = (e) => { $("#modal-body .api-only").hidden = e.target.value !== "api"; };
  $('#modal-body [name="kind"]').addEventListener("change", (e) => { $("#modal-body .site-media").hidden = !["scoring", "background-removal"].includes(e.target.value); });
  $("#site-del")?.addEventListener("click", async () => {
    if (!confirm(`Remove "${x.name}"?`)) return;
    await call("DELETE", `sites/${x.id}`).then(() => $("#modal").close()).catch(() => {});
  });
}

// ------------------------------------------------------------ Project

// Crop & formats (cutting off watermarks, and the shapes a video is made in), drawn: drag the box's edges or corners (or the middle to move it); red is cut off. The numbers stay
// in step. Percentages are of the downloaded video, so the box sits on a frame in the project's shape (the shape the
// sites make), or on one of the project's own clips after "Show a clip behind".
// "Lock shape" keeps the box in the version's shape (9:16, 16:9, 1:1, 4:5), so what you frame is exactly what's kept.
// A project has its main crop (its own shape, used for posting) and up to 4 extra versions, each made from every clip
// and built into its own finished video, for posting the same video in other shapes.
const EDGES = ["top", "bottom", "left", "right"];
const SHAPES = { vertical: ["Vertical 9:16", 9 / 16], landscape: ["Landscape 16:9", 16 / 9], square: ["Square 1:1", 1], portrait: ["Portrait 4:5", 4 / 5],
  pin: ["Tall 2:3", 2 / 3], classic: ["Classic 4:3", 4 / 3] };
// What each version is for: [id, name, shape], grouped by where it's posted. The plain shapes are presets too (id = shape).
const PRESET_GROUPS = [
  ["Instagram", [["ig-reel", "Instagram Reel", "vertical"], ["ig-story", "Instagram Story", "vertical"], ["ig-post-portrait", "Instagram post, portrait", "portrait"], ["ig-post-square", "Instagram post, square", "square"]]],
  ["YouTube", [["yt-short", "YouTube Short", "vertical"], ["yt-video", "YouTube video", "landscape"]]],
  ["TikTok", [["tiktok", "TikTok video", "vertical"]]],
  ["Facebook", [["fb-reel", "Facebook Reel", "vertical"], ["fb-post", "Facebook feed post", "portrait"], ["fb-square", "Facebook post, square", "square"]]],
  ["X (Twitter)", [["x-video", "X video, wide", "landscape"], ["x-square", "X video, square", "square"]]],
  ["LinkedIn", [["li-square", "LinkedIn post, square", "square"], ["li-portrait", "LinkedIn post, portrait", "portrait"], ["li-wide", "LinkedIn video, wide", "landscape"]]],
  ["Pinterest", [["pinterest-pin", "Pinterest pin", "pin"], ["pin-video", "Pinterest video, tall", "vertical"]]],
  ["Snapchat", [["snap", "Snapchat Spotlight", "vertical"]]],
  ["Plain shapes", Object.entries(SHAPES).map(([k, [label]]) => [k, label, k])],
];
const PRESETS = Object.fromEntries(PRESET_GROUPS.flatMap(([, list]) => list.map(([id, name, shape]) => [id, { name, shape }])));
const ratioTag = (shape) => SHAPES[shape][0].split(" ")[1];
// Everything about one size choice: a preset ("ig-post-square"), one of your saved sizes ("c-<id>", kept in settings),
// or the size a version already has when its saved size was removed ("own-1200x628").
function sizeInfo(id) {
  if (PRESETS[id]) { const { name, shape } = PRESETS[id]; return { id, name, shape, ratio: SHAPES[shape][1], tag: ratioTag(shape) }; }
  const own = (id || "").match(/^own-(\d+)x(\d+)$/);
  const c = own ? { name: `Custom ${own[1]}×${own[2]}`, width: +own[1], height: +own[2] } : customSizes().find((x) => "c-" + x.id === id);
  if (c) return { id, name: c.name, shape: "custom", width: c.width, height: c.height, ratio: c.width / c.height, tag: `${c.width}×${c.height}` };
  return sizeInfo("square");
}
const sizeIdOf = (v) => v.shape === "custom" ? (customSizes().some((x) => "c-" + x.id === v.preset) ? v.preset : `own-${v.width}x${v.height}`)
  : PRESETS[v.preset]?.shape === v.shape ? v.preset : v.shape;
const customSizes = () => S.config?.custom_sizes || [];
// Saved without redrawing the page, so a crop being edited (not saved yet) stays as it is.
async function saveSizes(list) {
  const res = await fetch("/api/settings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ custom_sizes: list }) })
    .catch(() => null);
  const d = res ? await res.json().catch(() => ({})) : {};
  if (!res?.ok) { showError(d.error || "Pixel Studios didn't answer, so the size wasn't saved."); throw new Error(d.error || "offline"); }
  S.config = { ...S.config, custom_sizes: d.custom_sizes || [] };
  return d;
}
const MAX_VERSIONS = 4;
const mainShapeNote = (fmt) => SHAPES[fmt][0] + (fmt === "landscape" ? " · YouTube videos" : " · Instagram Reels, YouTube Shorts") + " · the project's shape, used for posting";
const cropSummary = (c = {}) => EDGES.some((k) => Number(c[k] || 0)) ? EDGES.map((k) => `${k} ${+Number(c[k] || 0).toFixed(1)}%`).join(" · ") : "nothing cut off";
const cropsSummary = (crop, crops = []) => cropSummary(crop) + (crops.length ? ` · +${crops.length} version${crops.length === 1 ? "" : "s"}` : "");
// ---- Your own watermarks: saved pictures or lines of text, made in Resources → Watermarks and stamped on at Build.
// A setting lists which go on a video: {marks: [{mark, x?, y?, size?, opacity?}, …]} (what's left out comes from the
// watermark's own place for the video's shape), {off: true} = none, and "not set" = the same as the level up
// (clip → video → project). Older settings were one {mark, x, y, size, opacity}; they still work.
const BRAND_DEFAULT = { x: 85, y: 90, size: 18, opacity: 80 };
const MAX_MARKS = 6;
const marksList = () => S.watermarks || [];
const markOf = (id) => marksList().find((m) => m.id === id);
const brandItems = (b) => !b || b.off ? [] : Array.isArray(b.marks) ? b.marks : b.mark ? [b] : [];
const brandActive = (b) => brandItems(b).some((m) => markOf(m.mark));
function brandOf(project, reel, clip) {
  for (const o of [clip, reel]) if (o && o.brand !== undefined && o.brand !== null) return o.brand;
  return project?.brand || null;
}
const cropOf = (project, reel, clip) => (clip?.crop) || (reel?.crop) || project?.crop || {};
const brandSummary = (b) => { const xs = brandItems(b).filter((m) => markOf(m.mark)); return xs.length ? xs.map((m) => markOf(m.mark).name).join(", ") : "no watermark"; };
// The shape closest to a width / height (as the studio picks it at Build), and where a watermark sits on it.
const shapeOfRatio = (r) => Object.keys(SHAPES).reduce((best, k) => Math.abs(Math.log(r / SHAPES[k][1])) < Math.abs(Math.log(r / SHAPES[best][1])) ? k : best, "vertical");
const PLACE_KEYS = ["x", "y", "size", "opacity"];
function placeFor(item, m, shape) {
  const own = (m?.places || {})[shape] || {}, gen = m?.place || {};
  return Object.fromEntries(PLACE_KEYS.map((k) => [k, typeof item?.[k] === "number" ? item[k] : typeof own[k] === "number" ? own[k] : typeof gen[k] === "number" ? gen[k] : BRAND_DEFAULT[k]]));
}
const fontOf = (id) => (S.watermark_fonts || []).find((f) => f.id === id) || (S.watermark_fonts || [])[0] || { id: "", name: "Arial Bold", css: "Arial", weight: 700 };
const TEXT_STYLES = { shadow: "Shadow", outline: "Outline", box: "Dark box", plain: "Plain" };
// A text watermark in the browser: the same Mac font, colour and style the build uses.
function markTextCss(m) {
  const f = fontOf(m.font), st = m.style || "shadow";
  return `font-family:'${f.css}';font-weight:${f.weight};color:${m.color || "#fff"};`
    + ({ outline: "-webkit-text-stroke:0.07em #000;paint-order:stroke fill;", box: "background:rgba(0,0,0,.5);padding:.15em .25em;", plain: "" }[st] ?? "text-shadow:0.06em 0.06em 0.08em rgba(0,0,0,.6);");
}
const markThumb = (m) => m.kind === "text" ? `<span class="b-thumb" style="${esc(markTextCss(m))};font-size:12px">Aa</span>`
  : m.file || m._url ? `<img class="b-thumb" src="${esc(m._url || "/" + m.file)}" alt="">` : `<span class="b-thumb">?</span>`;
// One watermark drawn on a picture: a picture as wide as `size` % of it, text as tall.
function markEl(m, pl, draggable) {
  const el = document.createElement("div");
  el.className = "brand-mark" + (draggable ? " draggable" : "");
  el.style.cssText = `left:${pl.x}%;top:${pl.y}%;opacity:${pl.opacity / 100};` + (m.kind === "text" ? `font-size:${pl.size}cqh;` : `width:${pl.size}%`);
  el.innerHTML = m.kind === "text" ? `<span style="${esc(markTextCss(m))}">${esc(m.text || "Your text")}</span>`
    : m.file || m._url ? `<img src="${esc(m._url || "/" + m.file)}" alt="">` : `<span>${esc(m.name || "Picture")}</span>`;
  if (draggable) el.dataset.tip = "Drag to move it";
  return el;
}
// Kept inside the picture, as the build does (a mark near an edge sits against it instead of running off).
function fitInside(el, box) {
  const b = box.getBoundingClientRect(), r = el.getBoundingClientRect();
  if (!b.width || !r.width) return;
  const cx = parseFloat(el.style.left) / 100 * b.width, cy = parseFloat(el.style.top) / 100 * b.height;
  const x = Math.max(r.width / 2, Math.min(b.width - r.width / 2, cx)), y = Math.max(r.height / 2, Math.min(b.height - r.height / 2, cy));
  el.style.left = (x / b.width * 100) + "%"; el.style.top = (y / b.height * 100) + "%";
}
function dragMark(el, box, onMove) {
  el.addEventListener("pointerdown", (e) => {   // moving the watermark, not the crop box under it
    e.preventDefault(); e.stopPropagation(); hideTip();
    const kr = box.getBoundingClientRect();
    el.setPointerCapture(e.pointerId);
    const move = (ev) => {
      const nx = Math.round(Math.max(0, Math.min(100, (ev.clientX - kr.left) / kr.width * 100)) * 10) / 10;
      const ny = Math.round(Math.max(0, Math.min(100, (ev.clientY - kr.top) / kr.height * 100)) * 10) / 10;
      el.style.left = nx + "%"; el.style.top = ny + "%"; fitInside(el, box);
      onMove?.(nx, ny);
    };
    const up = () => { el.removeEventListener("pointermove", move); el.removeEventListener("pointerup", up); el.removeEventListener("pointercancel", up); };
    el.addEventListener("pointermove", move);
    el.addEventListener("pointerup", up);
    el.addEventListener("pointercancel", up);
  });
}
// Every watermark of a setting drawn on a crop box, inside the part that's kept.
// Editable (draggable): the picked one (sel) can be dragged; clicking another picks it (onPick).
function drawBrand(ed, b, draggable, onMove, sel = 0, onPick = null) {
  const keep = $(".crop-keep", ed);
  if (!keep) return;
  $$(".brand-mark", keep).forEach((x) => x.remove());
  const shape = shapeOfRatio(Number(ed.dataset.ratio) || 9 / 16);
  brandItems(b).forEach((item, i) => {
    const m = markOf(item.mark);
    if (!m) return;
    const live = draggable && (i === sel || !onPick);
    const el = markEl(m, placeFor(item, m, shape), live);
    if (draggable && onPick && i !== sel) {
      el.classList.add("pickable"); el.dataset.tip = `${m.name}: click to pick it`;
      el.addEventListener("pointerdown", (e) => { e.preventDefault(); e.stopPropagation(); onPick(i); });
    }
    if (live && onPick) el.classList.add("picked");
    keep.append(el); fitInside(el, keep);
    if (live) dragMark(el, keep, (x, y) => onMove?.(i, x, y));
  });
}
const POSITIONS = [["↖", 12, 8], ["↑", 50, 8], ["↗", 88, 8], ["←", 12, 50], ["·", 50, 50], ["→", 88, 50], ["↙", 12, 92], ["↓", 50, 92], ["↘", 88, 92]];
const posGrid = () => `<div class="b-pos" aria-label="Place">${POSITIONS.map(([g, x, y]) => `<button type="button" class="ghost small" data-pos="${x},${y}" aria-label="Place it ${g}">${g}</button>`).join("")}</div>`;
// "+ Add a watermark…": the ones outside folders first, then one group per folder.
function markPicker() {
  const folders = S.watermark_folders || [], opt = (m) => `<option value="${esc(m.id)}">${m.kind === "text" ? "Aa" : "🖼"} ${esc(m.name)}</option>`;
  if (!marksList().length) return `<span class="muted" style="font-size:12px">No watermarks yet.</span>`;
  return `<select class="b-add" aria-label="Add a watermark"><option value="">+ Add a watermark…</option>
    ${marksList().filter((m) => !folders.includes(m.folder || "")).map(opt).join("")}
    ${folders.map((f) => { const xs = marksList().filter((m) => m.folder === f); return xs.length ? `<optgroup label="📁 ${esc(f)}">${xs.map(opt).join("")}</optgroup>` : ""; }).join("")}</select>`;
}
// The panel on a project, video or clip: which watermarks go on (several allowed), each with its size, see-through-ness
// and place. Watermarks themselves are made in Resources → Watermarks.
function brandPanel(b, inheritLabel = "") {
  const mode = (b === undefined || b === null) && inheritLabel ? "inherit" : b?.off ? "off" : "own";
  return `<div class="brand-panel">
    <div class="row" style="gap:8px;align-items:center"><b style="font-size:13px">Your watermarks</b>
      ${help("Watermarks you made in Resources → Watermarks, stamped on at Build, in this order. Add several if you like. Each starts at its own place for this shape (set in Resources → Watermarks); drag it on the picture, use the arrows, or change its size and opacity to place it differently here. ↺ puts it back at its own place.")}
      ${inheritLabel ? `<select class="b-mode" aria-label="Whose watermarks"><option value="inherit" ${mode === "inherit" ? "selected" : ""}>${esc(inheritLabel)}</option>
        <option value="own" ${mode === "own" ? "selected" : ""}>Its own</option><option value="off" ${mode === "off" ? "selected" : ""}>None</option></select>` : ""}</div>
    <div class="b-list"></div>
    <div class="row b-addrow" style="gap:8px">${markPicker()}<a href="/watermarks" class="small" data-tip="Make, edit or sort your watermarks into folders">Manage watermarks</a></div>
  </div>`;
}
// Wire a panel. stageEd = the crop box it's drawn on; panel.value() = the setting (undefined = the level above).
function wireBrandPanel(panel, stageEd, initial, inherited, onChange = () => {}) {
  const modeSel = $(".b-mode", panel);
  let mode = modeSel ? modeSel.value : "own", touched = false;
  let items = mode === "own" ? brandItems(initial).map((x) => ({ ...x })) : [];
  let sel = -1;   // the watermark being edited: its controls show and it can be dragged
  const shape = () => shapeOfRatio(Number(stageEd?.dataset.ratio) || 9 / 16);
  panel.value = () => {
    if (!touched) return initial === null ? undefined : initial;
    if (mode === "inherit") return undefined;
    if (mode === "off") return { off: true };
    return { marks: items.map((it) => Object.fromEntries(Object.entries(it).filter(([k, v]) => k === "mark" || (PLACE_KEYS.includes(k) && typeof v === "number")))) };
  };
  const row = (it, i, editable) => {
    const m = markOf(it.mark);
    if (!m) return "";
    const pl = placeFor(it, m, shape()), own = PLACE_KEYS.some((k) => typeof it[k] === "number");
    const open = editable && i === sel;
    return `<div class="b-row ${open ? "on" : ""} ${editable ? "pickable" : ""}" data-i="${i}" ${editable && !open ? `data-tip="Click to edit it"` : ""}>${markThumb(m)}<span class="b-name">${esc(m.name)}</span>
      ${editable && !open ? `<span class="muted" style="font-size:11px">${own ? "placed here" : "its own place"} · ${Math.round(pl.size)}%</span>
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>` : ""}
      ${open ? `<label class="b-range">Size <input type="range" class="b-size" min="2" max="60" step="1" value="${pl.size}"><span class="b-v">${Math.round(pl.size)}%</span></label>
        <label class="b-range">Opacity <input type="range" class="b-op" min="5" max="100" step="5" value="${pl.opacity}"><span class="b-v">${Math.round(pl.opacity)}%</span></label>
        ${posGrid()}
        ${own ? `<button type="button" class="mini-btn b-back" data-tip="Back to its own place (Resources → Watermarks)" aria-label="Its own place">↺</button>` : `<span class="muted" style="font-size:11px">its own place</span>`}
        <button type="button" class="mini-btn b-rm" data-tip="Take it off" aria-label="Take it off">${ICON.cross}</button>`
        : editable ? "" : `<span class="muted" style="font-size:11px">${Math.round(pl.size)}% · ${Math.round(pl.opacity)}% opaque</span>`}</div>`;
  };
  const pick = (i) => { sel = i; rows(); };
  const onMove = (i, x, y) => { Object.assign(items[i], { x, y }); touched = true; rows(false); onChange(); };
  const redraw = () => drawBrand(stageEd, mode === "own" ? { marks: items } : mode === "inherit" ? inherited : null, mode === "own", onMove, sel, pick);
  const rows = (draw = true) => {
    const show = mode === "own" ? items : mode === "inherit" ? brandItems(inherited) : [];
    $(".b-list", panel).innerHTML = mode === "off" ? `<span class="muted" style="font-size:12px">No watermark.</span>`
      : show.some((x) => markOf(x.mark)) ? show.map((it, i) => row(it, i, mode === "own")).join("")
      : `<span class="muted" style="font-size:12px">${mode === "inherit" ? "None there." : "None yet: add one below."}</span>`;
    $(".b-addrow", panel).hidden = mode === "off" || (mode === "own" && items.length >= MAX_MARKS);
    if (draw) redraw();
  };
  const change = () => { touched = true; rows(); onChange(); };
  modeSel?.addEventListener("change", () => {
    mode = modeSel.value;
    if (mode === "own" && !items.length) items = brandItems(inherited).map((x) => ({ ...x }));
    change();
  });
  panel.addEventListener("change", (e) => {
    if (!e.target.matches(".b-add") || !e.target.value) return;
    if (mode !== "own") { items = mode === "inherit" ? brandItems(inherited).map((x) => ({ ...x })) : []; mode = "own"; if (modeSel) modeSel.value = "own"; }
    items.push({ mark: e.target.value });
    sel = items.length - 1;
    e.target.value = "";
    change();
  });
  panel.addEventListener("input", (e) => {
    const r = e.target.closest(".b-row"), k = e.target.matches(".b-size") ? "size" : e.target.matches(".b-op") ? "opacity" : "";
    if (!r || !k) return;
    items[Number(r.dataset.i)][k] = Number(e.target.value);
    e.target.nextElementSibling.textContent = e.target.value + "%";
    touched = true; redraw(); onChange();
  });
  panel.addEventListener("click", (e) => {
    const r = e.target.closest(".b-row");
    if (!r) return;
    const it = items[Number(r.dataset.i)], pos = e.target.closest("[data-pos]");
    if (r.classList.contains("pickable") && !r.classList.contains("on") && !e.target.closest(".b-rm")) return pick(Number(r.dataset.i));
    if (pos) { const [x, y] = pos.dataset.pos.split(",").map(Number); Object.assign(it, { x, y }); change(); }
    if (e.target.closest(".b-back")) { PLACE_KEYS.forEach((k) => delete it[k]); change(); }
    if (e.target.closest(".b-rm")) { items.splice(Number(r.dataset.i), 1); sel = -1; change(); }
  });
  rows();
}

// ------------------------------------------------------------ Resources → Watermarks: make, edit and sort them
// Each has its own place for every shape (and may have a different one per shape), used wherever it's added.
// Pictures are kept in user-data/branding/watermarks/pictures/, apart from the image catalog.
const WM_TABS = ["vertical", "portrait", "square", "landscape", "pin", "classic"];
const WM_SORTS = { name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)], newest: ["Newest first", (a, b) => (b.created || "").localeCompare(a.created || "")],
  kind: ["Kind", (a, b) => (a.kind || "").localeCompare(b.kind || "") || a.name.localeCompare(b.name)] };
const WM_FILTERS = { all: ["All", () => true], text: ["Text", (m) => m.kind === "text"], picture: ["Pictures", (m) => m.kind !== "text"], waiting: ["Waiting", (m) => !!m.waiting] };
function renderWatermarks() {
  if (view.reelId) return renderMarkPage(view.reelId);
  const folders = S.watermark_folders || [], ctl = cardControls("wm", WM_SORTS, WM_FILTERS, marksList(), (m) => [m.name, m.text, m.folder].join(" "));
  const list = ctl.list;
  const card = (m) => `<div class="wm-card" data-wm="${esc(m.id)}" draggable="true" data-tip="Click to edit; drag it into a folder or out of one">
      <div class="wm-card-pic">${m.waiting ? `<span class="wm-wait">⏳</span>` : m.kind === "text" ? `<span style="${esc(markTextCss(m))};font-size:20px">${esc(m.text || m.name)}</span>`
        : m.file ? `<img src="/${esc(m.file)}" alt="">` : `<span class="muted">no picture</span>`}</div>
      <div class="wm-card-name">${esc(m.name)}</div>
      <div class="muted wm-card-sub">${m.waiting ? `waiting for ${esc(siteOf(m.waiting.site)?.name || m.waiting.site)} <button type="button" class="ghost small wm-cancel">Stop</button>`
        : m.kind === "text" ? `${esc(fontOf(m.font).name)} · ${esc(TEXT_STYLES[m.style || "shadow"])}` : "picture"}${Object.keys(m.places || {}).length ? ` · ${Object.keys(m.places).length} own place${Object.keys(m.places).length === 1 ? "" : "s"}` : ""}</div>
      <div class="wm-card-acts"><select class="wm-move" aria-label="Folder" data-tip="Move it to a folder"><option value="">No folder</option>${folders.map((f) => `<option ${f === (m.folder || "") ? "selected" : ""}>${esc(f)}</option>`).join("")}</select>
        <button type="button" class="danger small icon-only wm-del" data-tip="Delete it" aria-label="Delete">🗑</button></div></div>`;
  const loose = list.filter((m) => !folders.includes(m.folder || ""));
  const searching = ctl.searching;
  $("#main").innerHTML = `
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Watermarks</h2>${help("Make your watermarks here: a picture (a PNG with a see-through background works best) or a line of text in a font, colour and style of your choice, with a live preview. Set where each sits for every video shape. Projects, videos and clips then add them in their Crop & watermark section (several at once if you like). Pictures are kept in user-data/branding/watermarks/pictures/, apart from Catalog → Images.")}</div>
      <span class="row" style="gap:6px"><button type="button" class="icon-only" id="wm-new" data-tip="New watermark" aria-label="New watermark">＋</button>
        <button type="button" class="ghost" id="wm-gen" data-tip="Describe a logo and have an image site from Connections draw it">🎨 Make on a site</button>
        <button type="button" class="ghost icon-btn" id="wm-newfolder" data-tip="New folder" aria-label="New folder">${ICON.folderPlus}</button></span></div></div>
    ${marksList().length ? ctl.html : ""}
    <div class="wm-list">
      ${!marksList().length && !folders.length ? `<div class="empty">No watermarks yet: press <b>＋</b>.</div>` : !list.length ? `<div class="empty">Nothing matches.</div>` : ""}
      <div class="card-grid wm-grid">${loose.map(card).join("")}</div>
      ${folders.map((f, n) => { const xs = list.filter((m) => m.folder === f); if (searching && !xs.length) return ""; return `<details class="wm-folder" id="wmf-${n}-${esc(f.replace(/[^a-z0-9]+/gi, "-"))}" data-folder="${esc(f)}" ${searching ? "open" : ""}>
        <summary>📁 <span class="grow">${esc(f)}</span><span class="side-count">${xs.length}</span>
          <span class="folder-acts"><button type="button" class="mini-btn wmf-rename" data-tip="Rename folder" aria-label="Rename folder">${ICON.pen}</button><button type="button" class="mini-btn wmf-remove" data-tip="Remove folder (its watermarks stay, outside folders)" aria-label="Remove folder">${ICON.cross}</button></span></summary>
        ${xs.length ? `<div class="card-grid wm-grid">${xs.map(card).join("")}</div>` : `<div class="folder-empty">Empty: drag watermarks here</div>`}</details>`; }).join("")}
    </div>`;
  pageTabs();
  ctl.wire();
  $("#wm-new").onclick = () => go("watermarks", "new");
  $("#wm-gen").onclick = () => markFromSite();
  // drag a watermark onto a folder (or onto the list outside folders) to move it
  const listBox = $(".wm-list");
  listBox.addEventListener("dragstart", (e) => { const r = e.target.closest?.(".wm-card"); if (!r) return; e.dataTransfer.setData("text/x-wm", r.dataset.wm); e.dataTransfer.effectAllowed = "move"; r.classList.add("dragging"); hideTip(); });
  listBox.addEventListener("dragend", () => $$(".wm-card.dragging, .drop-on").forEach((x) => x.classList.remove("dragging", "drop-on")));
  listBox.addEventListener("dragover", (e) => {
    if (!e.dataTransfer.types.includes("text/x-wm")) return;
    e.preventDefault();
    const t = e.target.closest(".wm-folder") || listBox;
    $$(".drop-on").forEach((x) => x !== t && x.classList.remove("drop-on"));
    t.classList.add("drop-on");
    if (t.matches(".wm-folder") && !t.open) { clearTimeout(t._o); t._o = setTimeout(() => { t.open = true; }, 600); }
  });
  listBox.addEventListener("drop", (e) => {
    const id = e.dataTransfer.getData("text/x-wm"), m = markOf(id);
    if (!m) return;
    e.preventDefault();
    const f = e.target.closest(".wm-folder")?.dataset.folder || "";
    $$(".drop-on").forEach((x) => x.classList.remove("drop-on"));
    if ((m.folder || "") === f) return;
    editStep(`Moved the watermark “${m.name}” ${f ? `to “${f}”` : "out of its folder"}`, "watermarks", { id, folder: f }, { id, folder: m.folder || "" }, pagePath(), false).catch(() => {});
  });
  $("#wm-newfolder").onclick = () => markFolderDialog();
  $$(".wmf-rename, .wmf-remove").forEach((b) => b.onclick = (e) => {
    e.preventDefault(); e.stopPropagation();
    const f = b.closest(".wm-folder").dataset.folder;
    if (b.matches(".wmf-rename")) return markFolderDialog(f);
    const inside = marksList().filter((m) => m.folder === f).map((m) => m.id);
    act(`Removed the watermark folder “${f}”`, () => call("DELETE", `watermarks/folders/${encodeURIComponent(f)}`),
      async () => { await call("POST", "watermarks/folders", { name: f }); for (const id of inside) await call("POST", "watermarks", { id, folder: f }); }).catch(() => {});
  });
  $$("[data-wm]").forEach((el) => {
    const m = markOf(el.dataset.wm);
    el.onclick = (e) => { if (!e.target.closest("select, button")) go("watermarks", m.id); };
    $(".wm-move", el).onchange = (e) => editStep(`Moved the watermark “${m.name}” ${e.target.value ? `to “${e.target.value}”` : "out of its folder"}`, "watermarks", { id: m.id, folder: e.target.value }, { id: m.id, folder: m.folder || "" }, pagePath(), false).catch(() => {});
    $(".wm-cancel", el)?.addEventListener("click", () => call("POST", `watermarks/${m.id}/cancel`).catch(() => {}));
    $(".wm-del", el).onclick = async () => {
      if (!confirm(`Delete the watermark “${m.name}”? Videos already built keep it; new builds leave it off. It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
      await call("DELETE", `watermarks/${m.id}`).catch(() => null);
      toast(`Deleted “${m.name}”`);
    };
  });
}
// 🎨 Make on a site: describe the logo; the prompt is copied and an image site opens. The first picture you download
// from that site becomes the watermark (white made see-through, if ticked).
function markFromSite() {
  const sites = pageSites("images");
  if (!sites.length) return toast("Add an image site in Catalog → Images first.");
  modal(`<h2>Make a watermark on a site</h2>
    <label>Name</label><input name="name" maxlength="40" required placeholder="e.g. Fox logo">
    <label>Describe it</label><textarea name="desc" rows="3" required placeholder="e.g. a minimal orange fox head, flat vector style"></textarea>
    <label>Site</label><select name="site">${byPlace(sites, (x) => `<option value="${esc(x.id)}" ${atLimit(x) ? "" : ""}>${esc(x.name)}${limitOf(x) ? ` (${esc(limitText(x))})` : ""}</option>`)}</select>
    <label>Folder</label><select name="folder"><option value="">No folder</option>${(S.watermark_folders || []).map((f) => `<option>${esc(f)}</option>`).join("")}</select>
    <label class="check"><input type="checkbox" name="see_through" checked> Make white see-through (image sites rarely give a transparent background)</label>
    <div class="muted" style="font-size:12px;margin-top:6px">The prompt is copied and the site opens. Make the picture there and download it: the first picture downloaded from that site becomes this watermark.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Copy prompt &amp; open the site</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim(), desc = String(fd.get("desc") || "").trim(), site = siteOf(fd.get("site"));
    if (!name || !desc || !site) return false;
    if (atLimit(site) && !confirm(`${site.name}: ${limitText(site)}, which is its limit. Make another anyway?`)) return false;
    const prompt = `Logo for a video watermark: ${desc}. Centred, simple shapes, bold and readable when small, on a plain pure white background, no text unless asked, no frame.`;
    let id = "";
    try {
      await act(`Started making the watermark “${name}” on ${site.name}`, async () => {
        const w = await call("POST", "watermarks", { name, kind: "picture", folder: String(fd.get("folder") || "") }); id = w.id;
        await call("POST", `watermarks/${id}/await`, { site: site.id, see_through: fd.get("see_through") === "on" });
      }, () => call("DELETE", `watermarks/${id}`));
    } catch { return false; }
    try { await navigator.clipboard.writeText(prompt); toast(`Prompt copied: paste it into ${site.name}, then download the picture`); } catch { toast("Couldn't copy the prompt"); }
    window.open(site.url, "pixelstudios-" + site.id);
  });
}
function markFolderDialog(old = "") {
  modal(`<h2>${old ? "Rename folder" : "New watermark folder"}</h2>
    <label>Name</label><input name="name" required maxlength="40" value="${esc(old)}" autofocus>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${old ? "Rename" : "Create folder"}</button></div>`,
  async (fd) => {
    const name = String(fd.get("name") || "").trim();
    if (!name || name === old) return;
    if (old) await act(`Renamed the watermark folder “${old}” to “${name}”`, () => call("POST", "watermarks/folders", { name, from: old }), () => call("POST", "watermarks/folders", { name: old, from: name })).catch(() => {});
    else await act(`Made the watermark folder “${name}”`, () => call("POST", "watermarks/folders", { name }), () => call("DELETE", `watermarks/folders/${encodeURIComponent(name)}`)).catch(() => {});
  });
}
// Make or edit one watermark on a page of its own (/watermarks/<id> or /watermarks/new), laid out like the video editor:
// the form on the left, a large preview canvas in the middle with the shapes above it, its place on the right. Text uses
// the same Mac font the build uses, so what you see is what's stamped. Its place: one for every shape, and optionally its
// own for a shape ("Only for this shape"). Changes wait in memory (WMED) until Save, so a redraw or a visit elsewhere keeps them.
const WMED = { id: "", st: null, file: null, tab: "vertical", dirty: false };
function renderMarkPage(id) {
  const m = id === "new" ? null : markOf(id);
  if (id !== "new" && !m) { $("#main").innerHTML = `<div class="empty">That watermark isn't here any more. <a href="/watermarks">Back to the watermarks</a></div>`; return; }
  const fonts = S.watermark_fonts || [];
  if (WMED.id !== id || !WMED.st) Object.assign(WMED, { id, file: null, tab: "vertical", dirty: false,
    st: m ? { ...m, place: { ...BRAND_DEFAULT, ...(m.place || {}) }, places: JSON.parse(JSON.stringify(m.places || {})) }
      : { kind: "text", name: "", text: "", color: "#ffffff", font: fonts[0]?.id || "", style: "shadow", folder: "", place: { ...BRAND_DEFAULT, size: 5 }, places: {} } });
  const st = WMED.st;
  $("#main").innerHTML = `<div class="wm-page ${WMED.dirty ? "dirty" : ""}">
    <div class="re-top">
      <a href="/watermarks" class="re-back" data-tip="Back to the watermarks">←</a>
      <input class="re-title we-name" maxlength="40" value="${esc(st.name)}" placeholder="Name, e.g. My logo" aria-label="Name">
      <span class="badge">${m ? "editing" : "new"}</span><span class="grow"></span>
      <span class="muted we-state" style="font-size:12px">${WMED.dirty ? "not saved yet" : ""}</span>
      ${m ? `<button type="button" class="danger small icon-only we-del" data-tip="Delete it" aria-label="Delete">🗑</button>` : ""}
      <button type="button" class="ghost we-cancel">${WMED.dirty ? "Discard changes" : "Close"}</button><button type="button" class="we-save">Save watermark</button>
    </div>
    <div class="wm-ed-grid">
      <section class="re-desk wm-form">
        <div class="re-pane-h">What it is</div>
        <div class="row" style="gap:14px">${[["text", "Aa Text"], ["picture", "🖼 Picture"]].map(([k, l]) => `<label class="check" style="margin:0"><input type="radio" name="we-kind" value="${k}" ${st.kind === k ? "checked" : ""}> ${l}</label>`).join("")}</div>
        <div class="we-text" ${st.kind === "text" ? "" : "hidden"}>
          <label>Text</label><input class="we-words" maxlength="60" value="${esc(st.text || "")}" placeholder="e.g. @pixel.studios">
          <label>Font</label><select class="we-font">${fonts.map((f) => `<option value="${esc(f.id)}" ${f.id === st.font ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>
          <div class="row" style="gap:10px;margin-top:8px"><label class="b-range">Colour <input type="color" class="we-color" value="${esc(st.color || "#ffffff")}" style="width:44px;height:30px;padding:2px"></label>
            <label class="b-range">Style <select class="we-style">${Object.entries(TEXT_STYLES).map(([k, l]) => `<option value="${k}" ${k === (st.style || "shadow") ? "selected" : ""}>${l}</option>`).join("")}</select></label></div>
        </div>
        <div class="we-pic" ${st.kind === "picture" ? "" : "hidden"}>
          <label>Picture</label>
          <label class="ghost-btn small" style="cursor:pointer">${m?.file || WMED.file ? "Replace the picture…" : "Choose a picture…"}<input type="file" class="we-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
          <span class="muted we-file-name" style="font-size:12px">${WMED.file ? esc(WMED.file.name) : m?.file ? "" : "a PNG with a see-through background works best"}</span>
        </div>
        <label>Folder</label><select class="we-folder"><option value="">No folder</option>${(S.watermark_folders || []).map((f) => `<option ${f === st.folder ? "selected" : ""}>${esc(f)}</option>`).join("")}</select>
      </section>
      <section class="re-stage wm-canvas">
        <div class="we-tabs">${WM_TABS.map((k) => `<button type="button" class="ghost small we-tab" data-shape="${k}">${esc(SHAPES[k][0])}</button>`).join("")}</div>
        <div class="we-stage-box"><div class="we-stage"><div class="we-sample"><span>Your video</span></div></div></div>
      </section>
      <section class="re-insp wm-place">
        <div class="re-pane-h">Where it sits ${help("Its place on every video it's added to: drag it on the canvas, use the arrows, and set its size (a picture: % of the width; text: % of the height) and opacity. Pick a shape above the canvas to see it there. Tick “Only for this shape” to give that shape a place of its own (a dot on its tab); the others keep the shared one. Projects, videos and clips can still move it for themselves.")}</div>
        <div class="muted we-for" style="font-size:12px"></div>
        <label class="check" style="margin:6px 0 0"><input type="checkbox" class="we-own"> Only for this shape</label>
        <label class="b-range" style="margin-top:10px">Size <input type="range" class="we-size" min="2" max="60" step="1"><span class="b-v"></span></label>
        <label class="b-range">Opacity <input type="range" class="we-op" min="5" max="100" step="5"><span class="b-v"></span></label>
        <div style="margin-top:8px">${posGrid()}</div>
      </section>
    </div></div>`;
  const root = $("#main .wm-page"), stage = $(".we-stage", root);
  const cur = () => st.places[WMED.tab] || st.place;
  const dirty = () => { if (!WMED.dirty) { WMED.dirty = true; root.classList.add("dirty"); $(".we-state", root).textContent = "not saved yet"; $(".we-cancel", root).textContent = "Discard changes"; } };
  const draw = () => {
    const tab = WMED.tab, R = SHAPES[tab][1];
    $(".we-text", root).hidden = st.kind !== "text";
    $(".we-pic", root).hidden = st.kind !== "picture";
    stage.style.aspectRatio = String(R);
    stage.style.width = R >= 1 ? "min(520px, 100%)" : `min(${Math.round(440 * R)}px, 100%)`;
    $$(".we-tab", root).forEach((b) => { b.classList.toggle("on", b.dataset.shape === tab); b.classList.toggle("own", !!st.places[b.dataset.shape]); });
    $(".we-own", root).checked = !!st.places[tab];
    $(".we-for", root).textContent = `${SHAPES[tab][0]}: ${st.places[tab] ? "its own place" : "the place it has in every shape"}`;
    const pl = cur();
    $(".we-size", root).value = pl.size; $(".we-size", root).nextElementSibling.textContent = Math.round(pl.size) + "%";
    $(".we-op", root).value = pl.opacity; $(".we-op", root).nextElementSibling.textContent = Math.round(pl.opacity) + "%";
    $$(".brand-mark", stage).forEach((x) => x.remove());
    const el = markEl(st, pl, true);
    stage.append(el); fitInside(el, stage);
    dragMark(el, stage, (x, y) => { Object.assign(cur(), { x, y }); dirty(); });
  };
  $(".we-name", root).addEventListener("input", (e) => { st.name = e.target.value; dirty(); });
  root.addEventListener("change", (e) => {
    const t = e.target;
    if (t.name === "we-kind") { st.kind = t.value; if (!m) st.place.size = st.kind === "text" ? 5 : 18; }
    else if (t.matches(".we-font")) st.font = t.value;
    else if (t.matches(".we-style")) st.style = t.value;
    else if (t.matches(".we-folder")) st.folder = t.value;
    else if (t.matches(".we-own")) { if (t.checked) st.places[WMED.tab] = { ...st.place }; else delete st.places[WMED.tab]; }
    else if (t.matches(".we-file") && t.files[0]) {
      WMED.file = t.files[0]; st._url = URL.createObjectURL(WMED.file); st.kind = "picture";
      $(".we-file-name", root).textContent = WMED.file.name;
      $$("input[name=we-kind]", root).forEach((x) => { x.checked = x.value === "picture"; });
    } else return;
    dirty(); draw();
  });
  root.addEventListener("input", (e) => {
    const t = e.target;
    if (t.matches(".we-words")) st.text = t.value;
    else if (t.matches(".we-color")) st.color = t.value;
    else if (t.matches(".we-size")) cur().size = Number(t.value);
    else if (t.matches(".we-op")) cur().opacity = Number(t.value);
    else return;
    dirty(); draw();
  });
  root.addEventListener("click", (e) => {
    const tb = e.target.closest(".we-tab"), pos = e.target.closest("[data-pos]");
    if (tb) { WMED.tab = tb.dataset.shape; draw(); }
    if (pos) { const [x, y] = pos.dataset.pos.split(",").map(Number); Object.assign(cur(), { x, y }); dirty(); draw(); }
  });
  const close = () => { Object.assign(WMED, { id: "", st: null, file: null, dirty: false }); go("watermarks"); };
  $(".we-cancel", root).onclick = () => { if (!WMED.dirty || confirm("Discard your changes to this watermark?")) close(); };
  $(".we-del", root)?.addEventListener("click", async () => {
    if (!confirm(`Delete the watermark “${m.name}”? Videos already built keep it; new builds leave it off. It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    if (await call("DELETE", `watermarks/${m.id}`).catch(() => null)) { toast(`Deleted “${m.name}”`); close(); }
  });
  $(".we-save", root).onclick = async () => {
    const name = String(st.name || "").trim();
    if (!name) { $(".we-name", root).focus(); return toast("Give the watermark a name."); }
    if (st.kind === "text" && !String(st.text || "").trim()) return toast("Write its text.");
    if (st.kind === "picture" && !WMED.file && !m?.file) return toast("Choose a picture for it.");
    const body = { name, kind: st.kind, text: st.text || "", color: st.color, font: st.font, style: st.style, folder: st.folder || "", place: st.place, places: st.places };
    const file = WMED.file, upload = (wid) => file ? call("POST", `watermarks/${wid}/image`, file, { "X-Filename": encodeURIComponent(file.name) }) : null;
    try {
      if (m) {
        const before = { id: m.id, name: m.name, kind: m.kind, text: m.text || "", color: m.color || "#ffffff", font: m.font || fonts[0]?.id, style: m.style || "shadow", folder: m.folder || "", place: m.place || { ...BRAND_DEFAULT }, places: m.places || {} };
        await editStep(`Changed the watermark “${name}”`, "watermarks", { id: m.id, ...body }, before, "/watermarks", false);
        await upload(m.id);
      } else {
        let nid = "";
        await act(`Made the watermark “${name}”`, async () => { const w = await call("POST", "watermarks", body); nid = w.id; await upload(nid); return w; },
          () => call("DELETE", `watermarks/${nid}`), "/watermarks");
      }
      toast(`Watermark “${name}” saved. Add it in any project's, video's or clip's Crop & watermark section.`);
      close();
    } catch { /* the error is shown */ }
  };
  draw();
}

// Where a site puts its watermark, drawn over a picture: shaded boxes marked "watermark" (Connections → the site → Watermark areas).
const siteMarksFor = (site, shape) => (shape && site?.watermarks_by_shape?.[shape]) || site?.watermarks || [];
const wmAreas = (siteId, shape) => siteMarksFor(siteOf(siteId), shape).map((a) =>
  `<div class="wm-area" style="left:${a.x}%;top:${a.y}%;width:${a.w}%;height:${a.h}%"><span>${esc(a.label || "watermark")}</span></div>`).join("");
const fillMarks = (root, siteId) => $$(".wm-layer", root).forEach((l) => l.innerHTML = wmAreas(siteId, l.closest("[data-src]")?.dataset.src));

// The size picker of a version: a button, and a menu whose groups (Instagram, YouTube, …, Your sizes, Plain shapes)
// open and close, ending with "+ Add a custom size…" (saved in settings, for every project).
function sizePicker(id) {
  const x = sizeInfo(id);
  return `<div class="size-pick" data-value="${esc(x.id)}">
    <button type="button" class="ghost size-btn" aria-haspopup="true" aria-expanded="false"><span class="size-cur">${esc(x.name)}</span><span class="size-tag">${esc(x.tag)}</span><span class="size-caret">▾</span></button>
    <div class="size-menu" hidden></div></div>`;
}
function sizeMenu(cur) {
  const groups = [...PRESET_GROUPS.slice(0, -1).map(([g, list]) => [g, list.map(([id]) => id)]),
    ["Your sizes", customSizes().map((c) => "c-" + c.id)], [PRESET_GROUPS.at(-1)[0], PRESET_GROUPS.at(-1)[1].map(([id]) => id)]];
  return groups.map(([g, ids]) => `<details class="size-grp"><summary>${esc(g)}<span class="size-n">${ids.length}</span></summary>
      ${ids.map((id) => { const x = sizeInfo(id); return `<div class="size-item ${id === cur ? "on" : ""}"><button type="button" data-pick="${esc(id)}">${esc(x.name)}<span class="size-tag">${esc(x.tag)}</span></button>
        ${id.startsWith("c-") ? `<button type="button" class="mini-btn" data-unsize="${esc(id.slice(2))}" data-tip="Remove this size from the list (versions using it keep it)" aria-label="Remove">${ICON.cross}</button>` : ""}</div>`; }).join("")
        || `<div class="muted" style="font-size:12px;padding:4px 10px">None yet: add one below.</div>`}</details>`).join("")
    + `<div class="size-new"><button type="button" class="ghost small" data-size-new>+ Add a custom size…</button>
      <div class="size-form" hidden><input data-sn="name" maxlength="40" placeholder="Name, e.g. Twitch clip"><div class="row" style="gap:6px;flex-wrap:nowrap">
        <input data-sn="width" type="number" min="64" max="4096" step="2" placeholder="width px"><span>×</span><input data-sn="height" type="number" min="64" max="4096" step="2" placeholder="height px"></div>
        <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="small" data-size-save>Save size</button><span class="muted" style="font-size:11px">even numbers, 64–4096</span></div></div></div>`;
}
const stageSize = (fmt) => fmt === "landscape" ? "aspect-ratio:16/9;width:300px" : "aspect-ratio:9/16;width:170px";

// One crop: the main one (v = null; its shape is the project's) or an extra version v = {id, name, shape, lock}.
function cropEditor(c = {}, srcFmt = "vertical", projectId = "", v = null) {
  const shape = v ? v.shape : srcFmt, pick = v ? sizeIdOf(v) : "";
  const ratio = v ? sizeInfo(pick).ratio : SHAPES[srcFmt][1];
  const num = (k) => +Math.max(0, Math.min(90, Number(c[k] || 0))).toFixed(1);
  const has = projectId && reelsOf(projectId).some((r) => r.clips.some((x) => x.status === "ready"));
  return `<div class="crop-ed" data-project="${esc(projectId)}" data-shape="${esc(shape)}" data-src="${esc(srcFmt)}" data-ratio="${ratio}" ${v ? `data-vid="${esc(v.id || "")}"` : "data-main"}>
    <div class="crop-head">
      ${v ? `<input class="crop-name" maxlength="40" value="${esc(v.name || "")}" placeholder="Name, e.g. Square for the feed" aria-label="Version name">
        ${sizePicker(pick)}`
        : `<b>Main</b><span class="muted crop-main-shape" style="font-size:12px">${esc(mainShapeNote(shape))}</span>`}
      <label class="check crop-lock-label" data-tip="Keep the box in this shape, so exactly what you frame is kept (nothing more is cut when it's fitted)"><input type="checkbox" class="crop-lock" ${(v ? v.lock : c.lock) ? "checked" : ""}> Lock shape</label>
      ${v ? `<button type="button" class="mini-btn crop-del" data-tip="Remove this version" aria-label="Remove this version">${ICON.cross}</button>` : ""}
    </div>
    <div class="crop-row">
      <div class="crop-stage" style="${stageSize(srcFmt)}">
        <div class="crop-under"><span>Your video</span></div>
        <div class="crop-keep" data-tip="Drag the edges or corners; drag the middle to move the box">
          ${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((h) => `<i class="h h-${h}" data-h="${h}"></i>`).join("")}</div>
        <div class="wm-layer">${wmAreas(projectOf(projectId)?.site, srcFmt)}</div>
      </div>
      <div class="crop-side">
        <div class="crop-grid">${EDGES.map((k) => `<div><span class="muted" style="font-size:11px">${k} %</span><input type="number" min="0" max="90" step="0.5" data-edge="${k}" value="${num(k)}"></div>`).join("")}</div>
        <div class="row" style="margin-top:8px;gap:6px">
          ${projectOf(projectId) || !projectId ? `<button type="button" class="ghost small crop-site" data-tip="Set the box so it cuts away the site's watermark areas (Connections → the site → Watermark areas)">⌖ Site's marks</button>` : ""}
          <button type="button" class="ghost small icon-only crop-reset" data-tip="Reset: cut nothing off (or, locked, the biggest box in this shape)" aria-label="Reset">↺</button>
          <button type="button" class="ghost small crop-corner" data-tip="A typical corner watermark: 8% off the bottom">Bottom 8%</button>
          ${has ? `<button type="button" class="ghost small crop-show" data-tip="Load one of this project's downloaded clips behind the box, to see where its watermark is">▶ Show a clip behind</button>` : ""}
        </div>
      </div>
    </div></div>`;
}

// The whole crop area: the main crop, the extra versions, and "+ Add another version".
function cropVersions(crop = {}, crops = [], srcFmt = "vertical", projectId = "") {
  return `<div class="crop-versions" data-project="${esc(projectId)}" data-src="${esc(srcFmt)}">
    <div class="row" style="gap:6px"><span class="muted" style="font-size:12px">The box is what's kept</span>${help("Drag the box so the watermark falls in the red part; everything in red is cut off. Turn on Lock shape to frame exactly what you'll post. Add a version for each other shape you plan to post (for example square for the feed, 16:9 for YouTube): every clip and the finished video are also made in it.")}</div>
    <div class="crop-list">${cropEditor(crop, srcFmt, projectId)}${crops.map((v) => cropEditor(v, srcFmt, projectId, v)).join("")}</div>
    <button type="button" class="ghost small crop-add" ${crops.length >= MAX_VERSIONS ? "hidden" : ""}>+ Add another version</button>
  </div>`;
}

// What the crop area holds now: {crop, crops} for POST /api/projects.
function collectCrops(box) {
  const edges = (ed) => Object.fromEntries(EDGES.map((k) => [k, +Math.max(0, Math.min(90, Number($(`[data-edge=${k}]`, ed).value) || 0)).toFixed(1)]));
  const main = $(".crop-ed[data-main]", box);
  return {
    crop: { ...edges(main), lock: $(".crop-lock", main).checked },
    crops: $$(".crop-ed[data-vid]", box).map((ed) => {
      const x = sizeInfo($(".size-pick", ed).dataset.value);
      return { id: ed.dataset.vid || undefined, name: $(".crop-name", ed).value.trim(), preset: x.id, shape: x.shape,
        ...(x.shape === "custom" ? { width: x.width, height: x.height } : {}), lock: $(".crop-lock", ed).checked, ...edges(ed) };
    }),
  };
}

function wireCropVersions(box, onChange = () => {}) {
  if (!box) return;
  const changed = () => onChange(collectCrops(box));
  $$(".crop-ed", box).forEach((ed) => wireCrop(ed, changed));
  const add = $(".crop-add", box);
  add.onclick = () => {
    const used = $$(".crop-ed", box).map((ed) => ed.dataset.shape);
    const preset = ["yt-video", "ig-post-portrait", "ig-post-square", "pinterest-pin"].find((k) => !used.includes(PRESETS[k].shape)) || "ig-post-square";
    const { name, shape } = PRESETS[preset];
    $(".crop-list", box).insertAdjacentHTML("beforeend", cropEditor({}, box.dataset.src, box.dataset.project, { id: "", name, shape, preset, lock: true }));
    const ed = $(".crop-list", box).lastElementChild;
    wireCrop(ed, changed);
    ed.fit("");   // locked: start from the biggest box in its shape
    add.hidden = $$(".crop-ed[data-vid]", box).length >= MAX_VERSIONS;
    changed();
  };
  box.addEventListener("click", (e) => {
    const del = e.target.closest(".crop-del");
    if (!del) return;
    del.closest(".crop-ed").remove();
    add.hidden = false;
    changed();
  });
  // the source shape changed (the project's shape in the New/Edit box): show the frame in it, keep locked boxes in shape
  box.setSource = (fmt) => {
    box.dataset.src = fmt;
    $$(".crop-ed", box).forEach((ed) => {
      ed.dataset.src = fmt;
      if (ed.hasAttribute("data-main")) { ed.dataset.shape = fmt; ed.dataset.ratio = SHAPES[fmt][1]; $(".crop-main-shape", ed).textContent = mainShapeNote(fmt); }
      const st = $(".crop-stage", ed);
      if (!$("video", st)) st.style.cssText = stageSize(fmt);
      ed.refit();
    });
    changed();
  };
}

function wireCrop(ed, onChange = () => {}) {
  const Q = (sel) => $(sel, ed) || (ed.ctl ? $(sel, ed.ctl) : null);   // ed.ctl: its controls when they sit apart from the picture (a video's Branding tab)
  const stage = $(".crop-stage", ed), keep = $(".crop-keep", ed), inp = (k) => Q(`[data-edge=${k}]`);
  const locked = () => Q(".crop-lock").checked;
  const round = (x) => Math.round(Math.max(0, Math.min(90, Number(x) || 0)) * 10) / 10;
  const get = () => Object.fromEntries(EDGES.map((k) => [k, round(inp(k).value)]));
  const draw = () => { const c = get(); EDGES.forEach((k) => keep.style[k] = c[k] + "%"); };
  const set = (c) => { EDGES.forEach((k) => inp(k).value = round(c[k])); draw(); onChange(); };
  // Keep the box in the version's shape. h = the handle being dragged: its edges move, the opposite ones stay put;
  // "" = shrink to the biggest box of that shape inside the current one, centred.
  const fit = (c, h = "") => {
    const r = stage.getBoundingClientRect(), W = r.width, H = r.height, R = Number(ed.dataset.ratio) || 1;
    if (!W || !H) return c;
    let kw = (100 - c.left - c.right) / 100 * W, kh = (100 - c.top - c.bottom) / 100 * H;
    if (!h) { if (kw / kh > R) kw = kh * R; else kh = kw / R; }
    else if (/[ew]/.test(h)) kh = kw / R; else kw = kh * R;
    if (kw > W) { kw = W; kh = kw / R; }
    if (kh > H) { kh = H; kw = kh * R; }
    const L = c.left / 100 * W, Rr = W - c.right / 100 * W, T = c.top / 100 * H, B = H - c.bottom / 100 * H;
    let x = h.includes("w") ? Rr - kw : h.includes("e") ? L : (L + Rr - kw) / 2;
    let y = h.includes("n") ? B - kh : h.includes("s") ? T : (T + B - kh) / 2;
    x = Math.max(0, Math.min(W - kw, x)); y = Math.max(0, Math.min(H - kh, y));
    return { left: x / W * 100, right: (W - x - kw) / W * 100, top: y / H * 100, bottom: (H - y - kh) / H * 100 };
  };
  ed.fit = (h) => set(fit(get(), h));
  ed.refit = () => { draw(); if (locked()) ed.fit(""); };
  EDGES.forEach((k) => inp(k).addEventListener("change", () => {
    if (locked()) ed.fit({ top: "n", bottom: "s", left: "w", right: "e" }[k]); else { draw(); onChange(); }
  }));
  EDGES.forEach((k) => inp(k).addEventListener("input", () => { if (!locked()) { draw(); onChange(); } }));
  Q(".crop-lock").addEventListener("change", () => { if (locked()) ed.fit(""); else onChange(); });
  const picker = Q(".size-pick");
  if (picker) {
    const menu = $(".size-menu", picker), btn = $(".size-btn", picker);
    const open = (yes) => { menu.hidden = !yes; btn.setAttribute("aria-expanded", String(yes)); if (yes) menu.innerHTML = sizeMenu(picker.dataset.value); };
    btn.onclick = () => open(menu.hidden);
    document.addEventListener("click", (e) => { if (!menu.hidden && !picker.contains(e.target)) open(false); });
    const choose = (id) => {
      const was = sizeInfo(picker.dataset.value), x = sizeInfo(id), name = $(".crop-name", ed);
      if (!name.value.trim() || name.value.trim() === was.name) name.value = x.name;   // a name you typed stays
      picker.dataset.value = id;
      $(".size-cur", picker).textContent = x.name;
      $(".size-tag", picker).textContent = x.tag;
      ed.dataset.shape = x.shape;
      ed.dataset.ratio = x.ratio;
      open(false);
      if (locked()) { set({ top: 0, bottom: 0, left: 0, right: 0 }); ed.fit(""); } else onChange();   // a new shape: its biggest box
    };
    menu.addEventListener("click", async (e) => {
      const pickB = e.target.closest("[data-pick]"), un = e.target.closest("[data-unsize]");
      if (pickB) return choose(pickB.dataset.pick);
      if (un) {
        const gone = customSizes().find((c) => c.id === un.dataset.unsize);
        await act(`Removed the custom size “${gone?.name}”`, () => saveSizes(customSizes().filter((c) => c.id !== un.dataset.unsize)), () => saveSizes(customSizes().concat(gone || [])), "");
        return menu.innerHTML = sizeMenu(picker.dataset.value);
      }
      if (e.target.closest("[data-size-new]")) { $(".size-form", menu).hidden = false; $("[data-sn=name]", menu).focus(); return; }
      if (e.target.closest("[data-size-save]")) {
        const v = (k) => $(`[data-sn=${k}]`, menu).value.trim(), w = Number(v("width")), h = Number(v("height"));
        if (!v("name") || !w || !h) return toast("Give the size a name, a width and a height.");
        const before = customSizes();
        const cfg = await act(`Added the custom size “${v("name")}” (${w}×${h})`, () => saveSizes([...before, { name: v("name"), width: w, height: h }]), () => saveSizes(before), "").catch(() => null);
        const added = cfg?.custom_sizes?.at(-1);
        if (added) choose("c-" + added.id);
      }
    });
  }
  Q(".crop-name")?.addEventListener("input", () => onChange());
  keep.addEventListener("pointerdown", (e) => {
    if (e.button !== 0) return;
    e.preventDefault();
    hideTip();
    const h = e.target.dataset.h || "move", r = stage.getBoundingClientRect(), s = get(), x0 = e.clientX, y0 = e.clientY;
    const max = locked() ? 90 : 40, minKeep = 10;   // unlocked boxes cut at most 40% per edge, as before
    const lim = (x, room) => Math.max(0, Math.min(max, room, x));
    keep.setPointerCapture(e.pointerId);
    keep.classList.add("dragging");
    const move = (ev) => {
      const dx = (ev.clientX - x0) / r.width * 100, dy = (ev.clientY - y0) / r.height * 100;
      let c = { ...s };
      if (h === "move") {   // slide the box: what one edge gains the other gives back
        const mx = Math.max(-s.left, Math.min(s.right, dx)), my = Math.max(-s.top, Math.min(s.bottom, dy));
        c = { left: s.left + mx, right: s.right - mx, top: s.top + my, bottom: s.bottom - my };
      } else {
        if (h.includes("n")) c.top = lim(s.top + dy, 100 - s.bottom - minKeep);
        if (h.includes("s")) c.bottom = lim(s.bottom - dy, 100 - s.top - minKeep);
        if (h.includes("w")) c.left = lim(s.left + dx, 100 - s.right - minKeep);
        if (h.includes("e")) c.right = lim(s.right - dx, 100 - s.left - minKeep);
        if (locked()) c = fit(c, h);
      }
      set(c);
    };
    const up = () => { keep.classList.remove("dragging"); keep.removeEventListener("pointermove", move); keep.removeEventListener("pointerup", up); keep.removeEventListener("pointercancel", up); };
    keep.addEventListener("pointermove", move);
    keep.addEventListener("pointerup", up);
    keep.addEventListener("pointercancel", up);
  });
  Q(".crop-site")?.addEventListener("click", () => {
    const pr = projectOf(ed.dataset.project), sid = pr?.site || $("#ep-site")?.value;
    const c = siteAreasCrop(siteOf(sid), ed.dataset.src || "vertical");
    if (!EDGES.some((k) => c[k])) return toast(`${siteOf(sid)?.name || "This site"} has no watermark areas in Connections yet.`);
    set(c);
  });
  Q(".crop-reset").onclick = () => { set({ top: 0, bottom: 0, left: 0, right: 0 }); if (locked()) ed.fit(""); };
  Q(".crop-corner").onclick = () => { set({ ...get(), bottom: 8 }); if (locked()) ed.fit("s"); };
  const show = Q(".crop-show");
  if (show) show.onclick = async () => {   // only now is a video loaded
    show.disabled = true; show.textContent = "Loading…";
    for (const lr of reelsOf(ed.dataset.project)) {
      if (!lr.clips.some((x) => x.status === "ready")) continue;
      const full = await fetch(`/api/reels/${encodeURIComponent(lr.id)}`).then((x) => x.ok ? x.json() : null).catch(() => null);
      const c = full?.clips.find((x) => x.original);
      if (!c) continue;
      const vid = document.createElement("video");
      Object.assign(vid, { muted: true, playsInline: true, preload: "auto", src: `/${c.original}#t=1` });
      vid.onloadedmetadata = () => {
        if (!vid.videoWidth) return;
        stage.style.aspectRatio = `${vid.videoWidth}/${vid.videoHeight}`;
        stage.style.width = vid.videoWidth > vid.videoHeight ? "300px" : vid.videoWidth === vid.videoHeight ? "220px" : "170px";
        requestAnimationFrame(() => ed.refit());
      };
      $(".crop-under", ed).replaceChildren(vid);
      show.textContent = "Clip loaded";
      return;
    }
    show.textContent = "No downloaded clip yet";
  };
  draw();
}

let PJ_TAB = "videos";   // the project page's tab: videos, defaults, crop, images
function renderProject(p) {
  const reels = reelsOf(p.id);
  if (PJ_TAB === "images" && isClipping(p)) PJ_TAB = "videos";
  const site = siteOf(p.site);
  const fmt = p.format === "landscape" ? "landscape" : "vertical";
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between">
        <div class="row" style="gap:14px"><span id="proj-avatar" style="cursor:pointer" title="Change the project's picture">${avatar(p, 52)}</span>
          <div><h2>${esc(p.name)}</h2><div class="muted">${esc(p.topic)}</div></div></div>
        <div class="row"><button class="icon-only" id="new-video" data-tip="New video" aria-label="New video">＋</button>
          <button class="ghost small" id="edit-project">Edit project</button></div>
      </div>
      <div class="project-desc ${p.description ? "" : "muted"}">${p.description ? linkify(p.description) : "No description yet. Add one with <b>Edit project</b>."}</div>
      <dl class="pj-facts">
        <dt>Made by</dt><dd>${site?.local ? `On this Mac, by <a href="/sites">${esc(site.name)}</a>` : site ? `<a href="${esc(site.url)}" target="_blank" rel="noopener">${esc(site.name)} ↗</a>${site.plan || site.note ? `<div class="muted pj-note">${esc(site.plan || "")}${site.plan && site.note ? ": " : ""}${esc(site.note || "")}</div>` : ""}` : `<span class="err">Site “${esc(p.site)}” is missing</span>`}</dd>
        <dt>Shape</dt><dd>${esc(FORMATS[fmt])} <span class="muted">${fmt === "vertical" ? "· Instagram Reels, and YouTube Shorts (up to 3 min) or videos" : "· normal YouTube videos"}</span></dd>
        <dt>Publishes to</dt><dd><div class="row" style="gap:6px">${PLATFORMS().flatMap((pl) => (p.accounts?.[pl] || []).filter((id) => accountOf(pl, id)).map((id) =>
            `<button class="ghost small" data-pdash="${pl}" data-acc="${esc(id)}">${platformIcon(pl, 14)} ${esc(accLabel(pl, id))}</button>`)).join("")
            || `<span class="muted">No accounts yet: choose them in <b>Edit project → Publish to</b>.</span>`}</div></dd>
        ${isClipping(p) ? `<dt>Long videos from</dt><dd>${p.source_url ? `<a href="${esc(p.source_url)}" target="_blank" rel="noopener">${esc(p.source_url)} ↗</a>` : `<span class="muted">not set (Edit project)</span>`}</dd>
        <dt>Credit · length</dt><dd>${esc(p.credit || "no credit line")} · about ${esc(p.clip_length || 30)} s</dd>`
          : `<dt>Every prompt</dt><dd><span class="pj-prompt"><b>${esc(p.prompt_prefix)}</b>, <i>your idea</i>, <b>${esc(p.prompt_suffix)}</b></span></dd>`}
      </dl>
      </div>
    </div>
    <nav class="re-tabs pj-tabs" role="tablist" aria-label="The project">${[["videos", `Videos <span class="muted">${reels.length}</span>`], ["defaults", "Default settings"], ["crop", "Branding"], ...(isClipping(p) ? [] : [["images", "Components"]])]
      .concat([["instructions", `User instructions <span class="muted">${(S.instructions || []).filter((x) => x.project === p.id).length}</span>`]])
      .map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === PJ_TAB ? "on" : ""}" data-pj-tab="${k}" aria-selected="${k === PJ_TAB}">${l}</button>`).join("")}</nav>
    <div class="card nofold pj-pane" id="proj-ui" data-pj="instructions" ${PJ_TAB === "instructions" ? "" : "hidden"}>${projectInstructions(p)}</div>
    <div class="card nofold pj-pane" id="proj-crop" data-pj="crop" ${PJ_TAB === "crop" ? "" : "hidden"}>
      <div class="row between"><h3>Branding</h3><span class="muted crop-sum" style="font-size:12px">${esc(cropsSummary(p.crop, p.crops))}</span></div>
      ${cropVersions(p.crop, p.crops || [], fmt, p.id)}
      ${brandPanel(p.brand)}
      <div class="row" style="margin-top:12px"><button type="button" id="crop-save" data-save disabled>Save crop</button>
        <span class="muted" style="font-size:12px">Clips are kept as downloaded and cropped when a video is built, so a saved change applies at the next <b>Build</b>.</span></div>
    </div>
    ${defaultsCard(p).replace('<div class="card" id="proj-defaults">', `<div class="card nofold pj-pane" id="proj-defaults" data-pj="defaults" ${PJ_TAB === "defaults" ? "" : "hidden"}>`)}
    ${isClipping(p) ? "" : `<div class="card nofold pj-pane" id="proj-media" data-pj="images" ${PJ_TAB === "images" ? "" : "hidden"}><details class="pd-sec" id="pj-imgs"><summary>Images</summary><div id="proj-story"><div class="row between"><h3>Images: characters, places &amp; things for every video</h3><span class="muted" style="font-size:12px">${(p.images || []).length || "none yet"}</span></div>
      <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small pj-from-img" data-tip="Add one of your images (Catalog → Images) to this project: every video's scenes can then use it">＋ From your images</button>
        <span class="muted" style="font-size:12px">Every video in this project can use these, next to its own (its Components → Images).</span></div>
      ${storyPanel(p.images || [], { project: true })}</div></details>
      <details class="pd-sec" id="pj-vids"><summary>Videos</summary>${videoCardsPanel(Cards_videos(p), { project: true, id: "proj-vcards" })}</details>
      <details class="pd-sec" id="pj-auds"><summary>Audio</summary>${projectAudios(p)}</details></div>`}
    <div class="card nofold pj-pane" data-pj="videos" ${PJ_TAB === "videos" ? "" : "hidden"}>
      <div class="row between"><h3>Videos in this project</h3><span class="muted" style="font-size:12px">${reels.length}</span></div>
      ${reels.length ? (() => {
        const c = cardControls("proj" + p.id, PROJ_SORTS, FILTERS, reels, (r) => r.title + " " + (r.script || "").slice(0, 400));
        const key = "proj" + p.id, pg = pageOf(key, c.list), bar = pageBar(key, pg, c.list.length);
        projCtl = c;
        return c.html + `<div class="tp-layout"><div class="tp-list" data-pg-anchor="${esc(key)}">${pg.items.length ? `${bar}<div class="card-grid vcard-grid">${pg.items.map((r) => videoCard(r)).join("")}</div>${bar}` : `<div class="empty">Nothing matches.</div>`}</div>${videoPlayer()}</div>`;
      })() : `<div class="empty">No videos yet: press <b>＋</b> at the top to make one.</div>`}
    </div>`;
  $$("[data-pj-tab]").forEach((b) => b.onclick = () => {   // shown at once: nothing is drawn again, so changes not saved stay
    PJ_TAB = b.dataset.pjTab;
    $$(".pj-pane").forEach((x) => { x.hidden = x.dataset.pj !== PJ_TAB; });
    $$("[data-pj-tab]").forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); });
    $$(`.pj-pane[data-pj="${PJ_TAB}"] .crop-ed`).forEach((ed) => ed.refit?.());   // a crop box drawn while hidden is sized now
    foldsButton();
  });
  wireMore();
  wireProjectInstructions(p);
  wireProjectAudios(p);
  projCtl?.wire(() => { delete PG["proj" + p.id]; render(); }); projCtl = null;   // a new filter, search or order starts at page 1
  wirePageBars($("#main"), () => render());
  wireVideoPlayer($("#main"));
  wireDefaults(p);
  wireStory($("#proj-story"), `projects/${p.id}/images`, p.images || [], `the project “${p.name}”`);
  wireVideoCards($("#proj-vcards"), `projects/${p.id}/videos`, Cards_videos(p), `the project “${p.name}”`);
  $(".pj-from-img")?.addEventListener("click", () => addFromImages(`projects/${p.id}/images`, `the project “${p.name}”`));
  const cropBox = $("#proj-crop .crop-versions"), projPanel = $("#proj-crop .brand-panel");
  const projLook = () => ({ ...collectCrops(cropBox), brand: projPanel.value?.() ?? null });
  const cropStart = JSON.stringify({ ...collectCrops(cropBox), brand: p.brand ?? null });
  wireBrandPanel(projPanel, $(".crop-ed[data-main]", cropBox), p.brand, null, () => { $("#crop-save").disabled = JSON.stringify(projLook()) === cropStart; });
  wireCropVersions(cropBox, (x) => {
    $("#crop-save").disabled = JSON.stringify(projLook()) === cropStart;
    $("#proj-crop .crop-sum").textContent = cropsSummary(x.crop, x.crops);
  });
  $("#crop-save").onclick = async () => {
    $("#crop-save").disabled = true;   // saved: a redraw may come now
    const saved = await editStep(`Changed the crop, formats & watermark of “${p.name}”`, "projects", { id: p.id, ...projLook() },
      { id: p.id, crop: p.crop || {}, crops: p.crops || [], brand: p.brand ?? null }, pagePath(), false).catch(() => null);
    if (saved) toast(reelsOf(p.id).some((r) => r.final_file) ? "Crop saved. Rebuild a video to use it there." : "Crop saved. Videos use it when they're built.");
  };
  $("#edit-project").onclick = $("#proj-avatar").onclick = () => editProject(p);
  $$("[data-pdash]").forEach((b) => b.onclick = () => openDash(b.dataset.pdash, b.dataset.acc));
  $("#new-video").onclick = () => newVideoDialog(p);
}
const PROJ_SORTS = Object.fromEntries(Object.entries(SORTS).filter(([k]) => k !== "project"));
let projCtl = null;
// ＋ New video (beside Edit project): a pop-up with its title, script and clip ideas.
function newVideoDialog(p) {
  const site = siteOf(p.site);
  modal(`<h2>New video in “${esc(p.name)}”</h2>
    <nav class="re-tabs imp-tabs" role="tablist" aria-label="How to make it"><button type="button" role="tab" class="re-tab on" aria-selected="true">Set it up</button><button type="button" role="tab" class="re-tab nv-import" data-pid="${esc(p.id)}" aria-selected="false" data-tip="A whole video from JSON: its setup, images, music and every scene (made by an AI agent, exported from another video, or written by hand)">Import from JSON</button></nav>
    <label>Title / idea</label><input name="title" required placeholder="e.g. Snow leopard hunting at dawn">
    <label>Script (optional): voiceover, on-screen text, notes</label>
    <textarea name="script" rows="4" placeholder="Hook: Did you know snow leopards can't roar?&#10;…"></textarea>
    ${isClipping(p) ? `
    <label>Long video to clip (link)</label><input name="source_url" type="url" placeholder="${esc(p.source_url || "https://…")}">
    <label>Credit line</label><input name="credit" value="${esc(p.credit || "")}">
    <label>Moments to cut, one per line (each becomes one clip on ${esc(site?.name || "the site")})</label>
    <textarea name="prompts" rows="4" placeholder="about 12:30–13:05: the booster lands&#10;timestamp: find it — the crowd cheering"></textarea>`
    : `<label>Clip ideas, one per line (each becomes one ${esc(site?.name || "site")} generation)</label>
    <textarea name="prompts" rows="4" placeholder="snow leopard stalking across a ridge&#10;close-up of its eyes&#10;leap towards camera"></textarea>`}
    <div class="row" style="margin-top:16px;justify-content:flex-end;gap:8px">
      <button value="cancel" class="ghost" formnovalidate>Cancel</button>
      <button value="script" class="ghost" data-tip="Keeps the title, script and clip ideas without starting any videos">Save script for later</button>
      <button value="making">Create &amp; start making clips</button></div>`, async (fd) => {
    const stage = $("#modal-body").dataset.submitter === "script" ? "script" : "making";
    const prompts = String(fd.get("prompts") || "").split("\n").map((x) => x.trim()).filter(Boolean);
    const extra = isClipping(p) ? { source_url: String(fd.get("source_url") || "").trim(), credit: String(fd.get("credit") || "").trim() } : {};
    const body = { project_id: p.id, title: String(fd.get("title") || ""), script: String(fd.get("script") || ""), prompts, stage, ...extra };
    let rid = "";
    const r = await act(`Made the video “${short(body.title)}”`, async () => { const d = await call("POST", "reels", body); rid = d.id; return d; },
      async () => {   // only while nothing was downloaded for it: deleting a video deletes its downloads
        const full = await fetch(`/api/reels/${encodeURIComponent(rid)}`).then((x) => x.json());
        if ((full.clips || []).some((c) => c.original)) throw new Error("it already has downloaded clips; delete it on its page if you mean to");
        await call("DELETE", `reels/${rid}`);
      }, "/" + p.id).catch(() => null);
    if (!r) return false;
    if (stage === "script") toast("Script saved");
    $("#modal").close();
    go(p.id, r.id);
  });
}

// A copy to keep or share without posting: saved in user-data/work/exports/ under a readable name and shown in Finder.
async function exportCopy(r, what, btn) {
  const label = btn?.textContent;
  if (btn) { btn.disabled = true; btn.textContent = "Exporting…"; }
  const d = await call("POST", `reels/${r.id}/export`, { what }).catch(() => null);
  if (btn?.isConnected) { btn.disabled = false; btn.textContent = label; }
  if (d) toast(`Saved a copy: ${d.name} (in user-data/work/exports/)`);
}

// ------------------------------------------------------------ Reel
function sourceLine(c) {
  const host = (u) => { try { return new URL(u.replace(/^blob:/, "")).hostname; } catch { return ""; } };
  if (c.source_manual) return `<div class="muted" style="font-size:12px;margin-top:6px">Source: added by hand</div>`;
  if (c.source_site) return `<div style="font-size:12px;margin-top:6px;color:var(--ok)">✓ Downloaded from ${esc(siteOf(c.source_site)?.name || c.source_site)} (${esc(host(c.source_page || c.source_url))})</div>`;
  return `<div class="err">Source unknown: your Mac didn't record where this came from. Check it's the right video.</div>`;
}

let clippingView = false;   // the video on screen belongs to a clipping project
// A clip's video as it was downloaded, with what the crop cuts off greyed out. "✎ Crop this clip" lets you drag the box
// for this clip alone (it then wins over the project's crop); the site's watermark areas are marked on it.
function clipView(c, project, fmt) {
  const crop = cropOf(project, clipReel, c), w = c.width || (fmt === "landscape" ? 16 : 9), h = c.height || (fmt === "landscape" ? 9 : 16);
  const width = w > h ? 240 : w === h ? 190 : 150;
  const src = shapeOfRatio(w / h);
  return `<div class="crop-ed clip-ed" data-ratio="${SHAPES[fmt][1]}" data-src="${src}">
    <div class="crop-stage" style="aspect-ratio:${w}/${h};width:${width}px">
      <div class="crop-under">${videoBox(`/${c.file}?d=${c.duration}`, "width:100%;height:100%", true)}</div>
      <div class="crop-keep">${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((x) => `<i class="h h-${x}" data-h="${x}"></i>`).join("")}</div>
      <div class="wm-layer">${wmAreas(project?.site, src)}</div>
    </div>
    <div hidden>${EDGES.map((k) => `<input type="number" data-edge="${k}" value="${Number(crop[k] || 0)}">`).join("")}<input type="checkbox" class="crop-lock">
      <button type="button" class="crop-reset"></button><button type="button" class="crop-corner"></button></div>
    <div class="clip-crop-bar">
      <span class="muted" style="font-size:11px">${c.crop ? "Its own crop" : clipReel?.crop ? "The video's crop" : "Project's crop"}${c.brand !== undefined ? ` · ${brandActive(c.brand) ? "its own watermarks" : "no watermark"}` : ""}</span>
      <span class="row" style="gap:4px"><button type="button" class="ghost small icon-only c-cropedit" data-tip="Crop and watermark for this clip (it then uses its own)" aria-label="Crop and watermark">✂</button>
        ${c.crop || c.brand !== undefined ? `<button type="button" class="ghost small icon-only c-cropreset" data-tip="Reset: use the video's (or project's) crop and watermark again" aria-label="Reset">↺</button>` : ""}
        <button type="button" class="small c-cropsave" hidden>Save</button><button type="button" class="ghost small c-cropcancel" hidden>Cancel</button>
        <button type="button" class="ghost small icon-only c-export" data-tip="Export this clip, cropped and fitted, to user-data/work/exports/ (shown in Finder)" aria-label="Export">⬇</button></span>
    </div>
    <div class="clip-brand" hidden>${brandPanel(c.brand, "Same as the video")}</div></div>`;
}

// The card on a video's page: one crop for every clip of this video (so all its clips come out the same), and its own
// watermark; both start as the project's.
let clipReel = null;
// The monitor in the Branding tab (Crop & watermark): a clip of this video (the picked one, else the first with a video) with the
// video's crop box, the site's watermark areas and your watermarks drawn on it. The tab beside it holds the controls.
function lookStage(r, p, fmt, c) {
  const src = c?.file && c.status !== "processing" ? c : r.clips.find((x) => x.file && x.status !== "processing");
  const w = src?.width || (fmt === "landscape" ? 16 : 9), h = src?.height || (fmt === "landscape" ? 9 : 16);
  const width = w > h ? 300 : w === h ? 230 : 190;
  return `<div class="crop-stage" style="aspect-ratio:${w}/${h};width:${width}px">
      <div class="crop-under">${src ? videoBox(`/${src.file}?d=${src.duration}`, "width:100%;height:100%", true) : `<span>Your video</span>`}</div>
      <div class="crop-keep" data-tip="Drag the edges or corners; drag the middle to move the box">${["n", "s", "e", "w", "ne", "nw", "se", "sw"].map((x) => `<i class="h h-${x}" data-h="${x}"></i>`).join("")}</div>
      <div class="wm-layer">${wmAreas(p.site, shapeOfRatio(w / h))}</div></div>
    <div class="muted re-stage-note">${src ? `On ${esc(clipLabel(src, r.clips.indexOf(src)))}` : "No clip has a video yet"} · the box is what's kept</div>`;
}
function reelLookCard(r, p, fmt) {
  const own = !!r.crop, c = cropOf(p, r, null), num = (k) => +Math.max(0, Math.min(90, Number(c[k] || 0))).toFixed(1);
  return `<div class="re-sec" id="reel-look">
    <div class="row between"><span class="row" style="gap:6px"><h3 class="re-h">Crop &amp; watermark for this video</h3>${help("Drag the box on the video: everything outside it (red) is cut off. Set one crop here and every clip of this video is cut the same way (a clip's own crop still wins). Both start as the project's. Your watermarks show on the video too: click one to pick it, then drag it. 👁 on the video hides or shows all of this.")}</span></div>
    <div class="muted crop-sum" style="font-size:12px">${own ? "its own crop" : "project's crop"} · ${esc(r.brand ? brandSummary(r.brand) : "project's watermark")}</div>
    <div style="display:grid;gap:4px;margin-top:8px">
      <label class="check" style="margin:0"><input type="radio" name="rl-crop" value="project" ${own ? "" : "checked"}> The project's crop</label>
      <label class="check" style="margin:0"><input type="radio" name="rl-crop" value="own" ${own ? "checked" : ""}> One crop for every clip of this video</label></div>
    <div class="crop-grid" style="margin-top:8px">${EDGES.map((k) => `<div><span class="muted" style="font-size:11px">${k} %</span><input type="number" min="0" max="90" step="0.5" data-edge="${k}" value="${num(k)}"></div>`).join("")}</div>
    <div class="row" style="margin-top:8px;gap:6px">
      <label class="check" style="margin:0" data-tip="Keep the box in the video's shape"><input type="checkbox" class="crop-lock" ${c.lock ? "checked" : ""}> Lock shape</label>
      <button type="button" class="ghost small crop-site" data-tip="Set the box so it cuts away the site's watermark areas">⌖ Site's marks</button>
      <button type="button" class="ghost small icon-only crop-reset" data-tip="Reset: cut nothing off" aria-label="Reset">↺</button>
      <button type="button" class="ghost small crop-corner" data-tip="A typical corner watermark: 8% off the bottom">Bottom 8%</button></div>
    ${brandPanel(r.brand, "Same as the project")}
    <div class="row" style="margin-top:10px"><button type="button" id="rl-save" disabled>Save</button>
      <span class="muted" style="font-size:12px">Applies at the next <b>Build</b>.</span></div>
  </div>`;
}
function wireReelLook(r, p) {
  const card = $("#reel-look");
  if (!card) return;
  const ed = card.closest(".crop-ed") || $(".re-clip.crop-ed"), panel = $(".brand-panel", card);   // the box is drawn on the video above; its controls are in the tab below
  if (!ed) return;
  if (!card.closest(".crop-ed")) ed.ctl = card;
  const mode = () => $("input[name=rl-crop]:checked", card).value;
  const crop = () => Object.fromEntries(EDGES.map((k) => [k, Number($(`[data-edge=${k}]`, card).value) || 0]));
  const look = () => ({ crop: mode() === "own" ? crop() : null, brand: panel.value() ?? null });
  const start = JSON.stringify({ crop: r.crop ?? null, brand: r.brand ?? null });
  const changed = () => { $("#rl-save").disabled = JSON.stringify(look()) === start; card.classList.toggle("dirty", !$("#rl-save").disabled); };
  wireCrop(ed, () => { if (mode() !== "own") $("input[value=own]", card).checked = true; changed(); });
  $$("input[name=rl-crop]", card).forEach((x) => x.onchange = () => {
    if (mode() === "project") { const c = p.crop || {}; EDGES.forEach((k) => $(`[data-edge=${k}]`, card).value = Number(c[k] || 0)); ed.refit(); }
    changed();
  });
  wireBrandPanel(panel, ed, r.brand, p.brand, changed);
  $("#rl-save").onclick = () => {
    card.classList.remove("dirty");
    editStep(`Changed the crop & watermark of “${short(r.title)}”`, `reels/${r.id}`, look(), { crop: r.crop ?? null, brand: r.brand ?? null }, pagePath(), false)
      .then(() => toast("Saved. Rebuild to use it.")).catch(() => {});
  };
}

// ---- A project's defaults: every new video starts with them (trims of its clips, its sound, caption site, thumbnail),
// and each video or clip can change its own later. Trims start from the site's start/end marks in Connections.
const siteAreasCrop = (site, shape) => {   // the smallest crop that cuts the site's watermark areas away (as the server does)
  const cut = { top: 0, bottom: 0, left: 0, right: 0 };
  for (const a of siteMarksFor(site, shape)) {
    const need = { top: a.y + a.h, bottom: 100 - a.y, left: a.x + a.w, right: 100 - a.x };
    const k = Object.keys(need).reduce((m, x) => need[x] < need[m] ? x : m, "top");
    cut[k] = Math.max(cut[k], Math.min(40, Math.ceil(need[k] * 2) / 2));
  }
  return cut;
};
function defaultsCard(p) {
  const site = siteOf(p.site), times = projectTimes(p);
  const a = p.audio || {}, mode = a.mode || "clips", mine = p.audios || [], aud = [...(S.audio || [])].sort((x, y) => (mine.includes(y.id) ? 1 : 0) - (mine.includes(x.id) ? 1 : 0)), imgs = S.images || [];   // Components → Audio first
  const tmode = p.thumb_mode || "template";
  const pdf = styleFields(p, SS_DEFAULTS, null, p.templates || [], true);   // its settings' rows, for the Voice and Style sections
  return `<div class="card" id="proj-defaults">
    <div class="row between"><h3>Default settings</h3>${help("Every new video in this project starts with these. Each video (and each clip) can still change its own on its page.")}</div>
    <details class="pd-sec" id="pd-trim"><summary>Cuts<span class="ep-hint">${esc(timesText(times))}</span></summary>
      <div class="row" style="gap:6px;margin-top:4px"><span class="muted" style="font-size:12px">Parts cut out of every new clip</span>
        ${help(`Parts of each clip with a mark on the whole picture, cut out when its video arrives: an intro, an end card, a flash in the middle. They start as ${site?.name || "the site"}'s timed marks in Connections (↺ goes back to them).`)}
        <button type="button" class="ghost small icon-only pd-trim-site" data-tip="Back to ${esc(site?.name || "the site")}'s timed marks from Connections" aria-label="Use the site's marks">↺</button></div>
      ${timesEditor(times, "pd-times")}</details>
    <details class="pd-sec" id="pd-sound"><summary>Sound<span class="ep-hint">${esc(mode === "clips" ? "the clips' own sound" : `${(a.pool || []).length} track${(a.pool || []).length === 1 ? "" : "s"} in turn`)}</span></summary>
      <div class="pd-modes">
        ${[["clips", "🎬", "The clips' own sound only"], ["music", "🎵", "Music instead (new clips start muted)"], ["mix", "🎶", "Music over the clips' sound"]].map(([k, ic, l]) =>
          `<label class="check" style="margin:0"><input type="radio" name="pd-mode" value="${k}" ${mode === k ? "checked" : ""}> ${ic} ${l}</label>`).join("")}</div>
      <div class="pd-music" ${mode === "clips" ? "hidden" : ""}>
        <div class="row" style="gap:6px"><span class="muted" style="font-size:12px">Tracks, in turn</span>${help("Tracks given out in turn to new videos (round robin): the 1st video gets the 1st, the 2nd the 2nd, and so on.")}</div>
        <div class="pd-pool">${aud.length ? aud.map((x) => `<label class="check" style="margin:0"><input type="checkbox" class="pd-aud" value="${esc(x.id)}" ${(a.pool || []).includes(x.id) ? "checked" : ""}> ${x.kind === "voice" ? "🎙" : x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)} <span class="muted">${secs(x.duration)} s</span></label>`).join("")
          : `<span class="muted" style="font-size:12px">No audio yet: add some in <a href="/catalog/audios">Catalog → Audios</a>.</span>`}</div>
        <div class="row" style="gap:12px">
          <label class="b-range">Volume <input type="range" class="pd-vol" min="0" max="200" step="5" value="${a.volume ?? (mode === "mix" ? 35 : 100)}"><span class="pd-vol-v">${a.volume ?? (mode === "mix" ? 35 : 100)}%</span></label>
          <label class="b-range">Fade in <input type="number" class="pd-fi" min="0" max="10" step="0.5" value="${secs(a.fade_in || 0)}" style="width:56px"> s</label>
          <label class="b-range">Fade out <input type="number" class="pd-fo" min="0" max="10" step="0.5" value="${secs(a.fade_out ?? 1)}" style="width:56px"> s</label>
          <button type="button" class="tog pd-loop" aria-pressed="${a.loop !== false}" data-tip="Loop music shorter than the video" aria-label="Loop">🔁</button></div>
        <label class="b-range">Or make one for each video on <select class="pd-asite"><option value="">—</option>${byPlace(pageSites("audio"), (x) => `<option value="${esc(x.id)}" ${x.id === a.site ? "selected" : ""}>${esc(x.name)}</option>`)}</select></label>
      </div></details>
    <details class="pd-sec" id="pd-cap"><summary>Captions<span class="ep-hint">${esc(p.caption_site === "none" ? "no captions" : siteOf(p.caption_site)?.name || "none chosen")}</span></summary>
      <label class="b-range" style="margin-top:6px">Caption site for this project's videos <select class="pd-capsite"><option value="">—</option><option value="none" ${p.caption_site === "none" ? "selected" : ""}>No captions</option>${byPlace(pageSites("captions"), (x) => `<option value="${esc(x.id)}" ${x.id === p.caption_site ? "selected" : ""}>${esc(x.name)}</option>`)}</select></label></details>
    <details class="pd-sec" id="pd-voice"><summary>Voice<span class="ep-hint">${esc([langName(p.language), p.voice, p.voice_style === "expressive" ? "expressive" : ""].filter(Boolean).join(" · ") || "the studio's")}</span></summary>
      <div class="row" style="gap:6px;margin-top:6px"><span class="muted" style="font-size:12px">Every video starts with these; each video (and each scene's maker and camera) can change its own.</span>
        ${help("For videos the studio makes itself: the language and voice of the narration, words on the video, the template, the music's mood, and how scenes are made (on the video site, from a template, or a custom scene by Claude) with their camera move. The camera also goes into prompts copied to video sites.")}</div>
      <div class="ss-grid">${pdf.language}${pdf.voice}${pdf.voice_style}${pdf.voice_model}</div>
      ${emotionTable(p)}</details>
    <details class="pd-sec" id="pd-style"><summary>Style<span class="ep-hint">${esc([tplOf(p.template)?.name, p.music_mood].filter(Boolean).join(" · ") || "how its scenes look")}</span></summary>
      <div class="ss-grid">${pdf.subtitles}${pdf.template}${pdf.camera}${pdf.maker}${pdf.music_mood}</div>
      <div class="row" style="gap:6px;margin-top:10px"><b style="font-size:13px">Templates this project uses</b>${help("They're offered first in its videos and scenes, so the project keeps one look; the default (above) is always one of them. All templates are in Resources → Templates.")}</div>
      ${tplChosen("data-ptpl", p.templates || [])}</details>
    <details class="pd-sec" id="pd-thumb"><summary>Thumbnails<span class="ep-hint">${tmode === "pool" ? `${(p.thumb_pool || []).length} pictures in turn` : tmode === "none" ? "YouTube picks" : "the project's template"}</span></summary>
      <div class="pd-modes">${[["template", "The template with each video's title (Edit project → YouTube)"], ["pool", "Pictures from Catalog → Images, in turn"], ["none", "None: YouTube picks one"]].map(([k, l]) =>
        `<label class="check" style="margin:0"><input type="radio" name="pd-tmode" value="${k}" ${tmode === k ? "checked" : ""}> ${l}</label>`).join("")}</div>
      <div class="img-pick pd-tpool" ${tmode === "pool" ? "" : "hidden"}>${imgs.length ? imgs.map((x) => `<button type="button" class="img-pick-b pd-img ${(p.thumb_pool || []).includes(x.id) ? "on" : ""}" data-img="${esc(x.id)}" data-tip="${esc(x.name)}"><img data-src="/${esc(x.url)}" alt=""></button>`).join("")
        : `<span class="muted" style="font-size:12px">No pictures yet: add or make some in <a href="/catalog/images">Catalog → Images</a>.</span>`}</div></details>
    <div class="row" style="margin-top:10px"><button type="button" id="pd-save" data-save disabled>Save defaults</button><span class="muted" style="font-size:12px">New videos use them; videos already made keep what they have unless they follow the project (sound does).</span></div>
  </div>`;
}
function wireDefaults(p) {
  const card = $("#proj-defaults");
  if (!card) return;
  const site = siteOf(p.site);
  const dirty = () => { $("#pd-save").disabled = false; card.classList.add("dirty"); };
  card.addEventListener("input", (e) => { if (e.target.matches(".pd-vol")) $(".pd-vol-v", card).textContent = e.target.value + "%"; dirty(); });
  card.addEventListener("change", (e) => {
    if (e.target.name === "pd-mode") {
      $(".pd-music", card).hidden = e.target.value === "clips";
      if (e.target.value === "mix" && !p.audio?.volume) { $(".pd-vol", card).value = 35; $(".pd-vol-v", card).textContent = "35%"; }
      if (e.target.value === "music" && !p.audio?.volume) { $(".pd-vol", card).value = 100; $(".pd-vol-v", card).textContent = "100%"; }
    }
    if (e.target.name === "pd-tmode") $(".pd-tpool", card).hidden = e.target.value !== "pool";
    dirty();
  });
  wireTimes($(".pd-times", card), dirty);
  $(".pd-trim-site", card).onclick = () => { $$(".pd-times .t-row", card).forEach((x) => x.remove()); (site?.times || []).forEach((t) => $(".pd-times .t-add", card).insertAdjacentHTML("beforebegin", timeRow(t))); dirty(); };
  $(".pd-loop", card)?.addEventListener("click", (e) => { const t = e.currentTarget; t.setAttribute("aria-pressed", String(t.getAttribute("aria-pressed") !== "true")); dirty(); });
  $$(".pd-img", card).forEach((b) => b.onclick = () => { b.classList.toggle("on"); dirty(); });
  const read = () => ({
    times: readTimes($(".pd-times", card)),
    audio: { mode: $("input[name=pd-mode]:checked", card).value, pool: $$(".pd-aud:checked", card).map((x) => x.value), volume: Number($(".pd-vol", card)?.value ?? 100),
      fade_in: Number($(".pd-fi", card)?.value) || 0, fade_out: Number($(".pd-fo", card)?.value) || 0, loop: $(".pd-loop", card)?.getAttribute("aria-pressed") !== "false", site: $(".pd-asite", card)?.value || "" },
    caption_site: $(".pd-capsite", card).value,
    thumb_mode: $("input[name=pd-tmode]:checked", card).value,
    thumb_pool: $$(".pd-img.on", card).map((x) => x.dataset.img),
    ...readStyle(card),
    ...(EMO_EDITED.has(p.id) ? { emotions: readEmotions($("#pd-voice", card)) } : {}),
    templates: $$("[data-ptpl]:checked", card).map((x) => x.value),
  });
  wireEmotionTable($("#pd-voice", card), p, dirty);
  wireTplChosen(card);
  $("#pd-save").onclick = () => {
    card.classList.remove("dirty");
    const was = { times: projectTimes(p), audio: p.audio ?? null, caption_site: p.caption_site ?? "", thumb_mode: p.thumb_mode ?? "template", thumb_pool: p.thumb_pool ?? [],
      ...Object.fromEntries(SS_KEYS.map((k) => [k, p[k] ?? null])), ...(EMO_EDITED.has(p.id) ? { emotions: p.emotions || null } : {}), templates: p.templates || [] };
    EMO_EDITED.delete(p.id);
    editStep(`Changed the defaults of “${p.name}”`, "projects", { id: p.id, ...read() }, { id: p.id, ...was }, pagePath(), false).then(() => toast("Defaults saved")).catch(() => card.classList.add("dirty"));
  };
}

// ---- Sound: music and voiceovers from Catalog → Audios mixed in at Build, and how loud the clips' own sound is.
function soundSection(r) {
  if (!r.clips.some((c) => c.file)) return "";
  const own = !!r.audio, a = r.audio || r.audio_effective || {}, tracks = a.tracks || [], lib = S.audio || [];
  const pa = reelProject(r)?.audio, asite = siteOf(pa?.site);
  const name = (id) => lib.find((x) => x.id === id)?.name || "(deleted)";
  return `<details class="join-ed" id="snd-ed"><summary>Audio<span class="ep-hint">${own ? "" : "the project's: "}${tracks.length ? tracks.map((t) => esc(name(t.id))).join(", ") : "only the clips' own sound"}${a.clip_volume != null && a.clip_volume !== 100 ? ` · clips at ${a.clip_volume}%` : ""}</span></summary>
    <div class="snd-body">
      <div class="row" style="gap:10px"><span class="badge">${own ? "Its own sound" : "Same as the project"}</span>
        ${own ? `<button type="button" class="ghost small icon-only sn-proj" data-tip="Go back to the project's sound" aria-label="Use the project's sound">↺</button>` : `<span class="muted" style="font-size:12px">Change anything below to give this video its own.</span>`}
        ${asite ? `<a href="${esc(asite.url)}" target="_blank" rel="noopener" class="small">Make one on ${esc(asite.name)} ↗</a>` : ""}</div>
      <label class="b-range">The clips' own sound <input type="range" class="sn-cv" min="0" max="200" step="5" value="${a.clip_volume ?? 100}"><span class="sn-cv-v">${a.clip_volume ?? 100}%</span></label>
      <div class="sn-tracks card-grid au-grid">${tracks.map((t, i) => trackRow(t, i)).join("")}</div>
      ${lib.length ? `<button type="button" class="ghost small sn-add" ${tracks.length >= 8 ? "hidden" : ""}>+ Add a sound</button>`
        : `<div class="muted" style="font-size:12px">Add music or voiceovers in <a href="/catalog/audios">Catalog → Audios</a> first.</div>`}
      <div class="row" style="gap:8px"><button type="button" class="small sn-save" disabled>Save</button>${help("Mixed in at the next Build; the whole sound fades out over the last second. Each sound plays from its start to its end time (empty = to the end of the video), with its own fades.")}</div>
    </div></details>`;
}
function trackRow(t, i) {
  const a = (S.audio || []).find((x) => x.id === t.id), [ic, kn] = a ? audKind(a) : ["🎵", "missing"];
  return `<div class="au-card sn-track" data-i="${i}"><input type="hidden" class="sn-id" value="${esc(t.id)}">
    <div class="au-top"><button type="button" class="au-play sn-play" aria-label="Listen">▶</button>
      <div class="grow" style="min-width:0"><div class="au-title" data-tip="${esc(a?.name || "")}">${esc(a?.name || "(deleted)")}</div><div class="muted au-sub">${ic} ${kn} · ${secs(a?.duration || 0)} s</div></div>
      <button type="button" class="ghost small sn-change" data-tip="Choose another sound">Change</button>
      <button type="button" class="mini-btn sn-del" aria-label="Remove this sound" data-tip="Remove this sound">${ICON.cross}</button></div>
    <div class="au-bar"><i></i></div>
    <div class="sn-grid">
      <label>Volume</label><span class="row" style="gap:6px"><input type="range" class="sn-vol" min="0" max="300" step="5" value="${t.volume ?? 100}" style="flex:1"><span class="sn-vol-v">${t.volume ?? 100}%</span></span>
      <label data-tip="When it starts and stops in the video (empty = to the end)">Plays</label><span class="row" style="gap:4px">from <input type="number" class="sn-start" min="0" step="${tstep()}" value="${secs(t.start)}" style="width:62px"> to <input type="number" class="sn-end" min="0" step="${tstep()}" value="${t.end ? secs(t.end) : ""}" placeholder="end" style="width:62px"> s</span>
      <label>Fades</label><span class="row" style="gap:4px">in <input type="number" class="sn-fi" min="0" step="0.5" value="${secs(t.fade_in || 0)}" style="width:52px"> out <input type="number" class="sn-fo" min="0" step="0.5" value="${secs(t.fade_out || 0)}" style="width:52px"> s</span>
      <label>Starts from</label><span class="row" style="gap:6px"><input type="number" class="sn-off" min="0" step="${tstep()}" value="${secs(t.offset)}" style="width:62px"> s into it
        <button type="button" class="tog sn-loop" aria-pressed="${!!t.loop}" data-tip="Loop it (for music shorter than its time)" aria-label="Loop">🔁 Loop</button></span>
    </div></div>`;
}
function wireSound(r) {
  const box = $("#snd-ed");
  if (!box || !$(".sn-save", box)) return;   // none yet (the clips have no videos): just its note
  const read = () => ({ clip_volume: Number($(".sn-cv", box).value), tracks: $$(".sn-track", box).map((row) => ({ id: $(".sn-id", row).value,
    volume: Number($(".sn-vol", row).value), start: Number($(".sn-start", row).value) || 0, end: Number($(".sn-end", row).value) || 0, offset: Number($(".sn-off", row).value) || 0,
    fade_in: Number($(".sn-fi", row).value) || 0, fade_out: Number($(".sn-fo", row).value) || 0, loop: $(".sn-loop", row).getAttribute("aria-pressed") === "true" })) });
  const dirty = () => { $(".sn-save", box).disabled = false; box.classList.add("dirty"); };
  box.addEventListener("input", (e) => {
    if (e.target.matches(".sn-cv")) $(".sn-cv-v", box).textContent = e.target.value + "%";
    if (e.target.matches(".sn-vol")) $(".sn-vol-v", e.target.closest(".sn-track")).textContent = e.target.value + "%";
    dirty();
  });
  box.addEventListener("change", dirty);
  box.addEventListener("click", (e) => {
    const t = e.target.closest(".sn-loop");
    if (t) { t.setAttribute("aria-pressed", String(t.getAttribute("aria-pressed") !== "true")); dirty(); }
  });
  $(".sn-proj", box)?.addEventListener("click", () => editStep(`Gave “${short(r.title)}” the project's sound again`, `reels/${r.id}`, { audio: null }, { audio: r.audio }, pagePath(), false).catch(() => {}));
  box.addEventListener("click", (e) => { if (e.target.closest(".sn-del")) { e.target.closest(".sn-track").remove(); $(".sn-add", box)?.removeAttribute("hidden"); dirty(); } });
  box.addEventListener("click", async (e) => {   // listen to a sound, or choose another one
    const play = e.target.closest(".sn-play"), change = e.target.closest(".sn-change");
    if (play) {
      const row = play.closest(".sn-track"), a = (S.audio || []).find((x) => x.id === $(".sn-id", row).value);
      if (!a) return;
      if (auPlaying?.dataset.id === a.id && !auPlaying.paused) { auPlaying.pause(); return; }
      dropAudio(auPlaying);
      auPlaying = new Audio("/" + a.url.split("/").map(encodeURIComponent).join("/")); auPlaying.dataset.id = a.id;
      const bar = $(".au-bar i", row);
      auPlaying.ontimeupdate = () => { bar.style.width = (auPlaying.currentTime / (auPlaying.duration || a.duration || 1) * 100) + "%"; };
      auPlaying.onplay = () => { $$(".sn-play", box).forEach((x) => { x.textContent = "▶"; }); play.textContent = "⏸"; };
      auPlaying.onpause = () => { play.textContent = "▶"; };
      auPlaying.onended = () => { play.textContent = "▶"; const done = auPlaying; auPlaying = null; dropAudio(done); };
      auPlaying.play().catch(() => toast("Couldn't play it"));
    }
    if (change) {
      const row = change.closest(".sn-track"), id = await pickAudio({ title: "Choose another sound" });
      if (!id) return;
      const t = { ...read().tracks[$$(".sn-track", box).indexOf(row)], id };
      row.outerHTML = trackRow(t, Number(row.dataset.i));
      dirty();
    }
  });
  $(".sn-add", box)?.addEventListener("click", async () => {
    const pickedId = await pickAudio({ title: "Add a sound" });
    if (!pickedId) return;
    const first = (S.audio || []).find((x) => x.id === pickedId);
    $(".sn-tracks", box).insertAdjacentHTML("beforeend", trackRow({ id: first.id, volume: first.kind === "voice" ? 100 : 35, start: 0, offset: 0, fade_in: 0, fade_out: first.kind === "voice" ? 0 : 1, loop: first.kind !== "voice" }, $$(".sn-track", box).length));
    if ($$(".sn-track", box).length >= 8) $(".sn-add", box).hidden = true;
    dirty();
  });
  $(".sn-save", box).onclick = () => { box.classList.remove("dirty");
    editStep(`Changed the sound of “${short(r.title)}”`, `reels/${r.id}`, { audio: read() }, { audio: r.audio ?? null }, pagePath(), false).then(() => toast("Saved. Rebuild to hear it.")).catch(() => {}); };
}

// ---- Voice & style: how a video is made by the studio (and the defaults for its scenes). Set on the project (every
// video's default), on a video (its own, else the project's) and partly on a scene (maker and camera). Any text is
// allowed for voice, template, music mood and camera; the lists are only suggestions (defaults/render-options.json).
const SS_KEYS = ["language", "voice", "subtitles", "template", "music_mood", "maker", "camera", "voice_style", "voice_model"];
const SS_DEFAULTS = { language: "", voice: "", subtitles: null, template: "", music_mood: "", maker: "site", camera: "", voice_style: "plain", voice_model: "" };
const RO = () => S.render_options || {};
const langName = (v) => (RO().languages || []).find(([k]) => k === v)?.[1] || v || "";
const makerName = (v) => v === "site" ? "on the project's site" : v === "render" ? "from a template" : v === "custom" ? "custom (Claude)" : String(v || "").startsWith("site:") ? `on ${siteOf(v.slice(5))?.name || v.slice(5)}` : v || "";
const ssShow = (k, v) => k === "voice_style" ? (v === "expressive" ? "expressive" : "plain") : k === "voice_model" ? (S.local_models || []).find((x) => x.id === v)?.name || "the first voice model" : k === "template" ? tplOf(v)?.name || "none" : k === "language" ? langName(v) || "none" : k === "subtitles" ? (v === false ? "off" : v === true ? "on" : "none") : k === "maker" ? makerName(v) : v || "none";
const projectSS = (p) => Object.fromEntries(SS_KEYS.map((k) => [k, p?.[k] ?? SS_DEFAULTS[k]]));
// A template picker: the given ones first (a project's), then the rest, built in and yours. attr = its data attribute.
// onlyPreferred: just the given ones (a scene: its project's and video's templates), plus the one it has if that's another.
function tplSelect(attr, cur, first, preferred = [], onlyPreferred = false) {
  const all = TPL().templates, pref = all.filter((t) => preferred.includes(t.id)), rest = all.filter((t) => !preferred.includes(t.id));
  const opt = (t) => `<option value="${esc(t.id)}" ${t.id === cur ? "selected" : ""}>${esc(t.name)}${t.builtin ? "" : " (yours)"}</option>`;
  if (onlyPreferred) return `<select ${attr}><option value="">${esc(first)}</option>${pref.map(opt).join("")}${cur && !preferred.includes(cur) && tplOf(cur) ? opt(tplOf(cur)) : ""}</select>`;
  return `<select ${attr}><option value="">${esc(first)}</option>${pref.length ? `<optgroup label="This project's">${pref.map(opt).join("")}</optgroup><optgroup label="Others">${rest.map(opt).join("")}</optgroup>` : rest.map(opt).join("")}</select>`;
}
// Components → Background music: one track that plays through the whole video, quietly under the voices
// (reel.background_music = {id, volume, fade_in, fade_out}; mixed in at Compile, looped).
function bgmSection(r) {
  const b = r.background_music || {}, music = (S.audio || []).filter((a) => (a.kind || "music") === "music");
  const vol = b.volume ?? 12, fi = b.fade_in ?? 1, fo = b.fade_out ?? 2;
  return `<details class="pd-sec" id="cmp-bgm"><summary>Background music</summary>
    <div class="bgm" data-nodirty>
      <div class="muted" style="font-size:12px;margin-top:8px">One track that plays through the whole video, quietly in the background (looped if it's shorter), mixed in when you compile the video.</div>
      <div class="ss-grid" style="margin-top:8px">
        <label>Track</label><span class="row" style="gap:6px"><select class="bgm-id" style="flex:1"><option value="">None</option>${music.map((a) => `<option value="${esc(a.id)}" ${a.id === b.id ? "selected" : ""}>${esc(a.name)} · ${secs(a.duration)} s</option>`).join("")}</select>
          <button type="button" class="ghost small icon-only bgm-play" data-tip="Listen" aria-label="Listen">▶</button></span>
        <label>Volume</label><span class="row" style="gap:8px"><input type="range" class="bgm-vol" min="0" max="40" step="1" value="${vol}" style="flex:1"><span class="bgm-vv">${vol}%</span></span>
        <label>Fade in</label><span class="row" style="gap:6px"><input type="number" class="bgm-fi" min="0" max="10" step="0.5" value="${fi}" style="width:80px"><span class="muted" style="font-size:12px">s</span></span>
        <label>Fade out</label><span class="row" style="gap:6px"><input type="number" class="bgm-fo" min="0" max="10" step="0.5" value="${fo}" style="width:80px"><span class="muted" style="font-size:12px">s</span></span>
      </div>
      ${music.length ? "" : `<div class="muted" style="font-size:12px">No music yet: add some in <a href="/catalog/audios">Catalog → Audios</a> (or find free music with Openverse there).</div>`}
      <div class="row" style="margin-top:10px"><button type="button" class="bgm-save" disabled>Save</button></div>
    </div></details>`;
}
function wireBgm(r) {
  const box = $("#cmp-bgm .bgm");
  if (!box) return;
  const now = () => { const id = $(".bgm-id", box).value; return id ? { id, volume: Number($(".bgm-vol", box).value), fade_in: Number($(".bgm-fi", box).value) || 0, fade_out: Number($(".bgm-fo", box).value) || 0 } : null; };
  const was = JSON.stringify(r.background_music ?? null);
  const changed = () => { $(".bgm-vv", box).textContent = $(".bgm-vol", box).value + "%"; $(".bgm-save", box).disabled = JSON.stringify(now()) === was; box.closest("details").classList.toggle("dirty", JSON.stringify(now()) !== was); };
  box.addEventListener("input", changed); box.addEventListener("change", changed);
  $(".bgm-play", box).onclick = (e) => {   // listen at the chosen volume (one at a time; let go when stopped)
    const b = e.currentTarget, a = (S.audio || []).find((x) => x.id === $(".bgm-id", box).value);
    if (auPlaying && !auPlaying.paused && auPlaying.dataset.id === "bgm") { dropAudio(auPlaying); auPlaying = null; b.textContent = "▶"; return; }
    if (!a) return toast("Pick a track first.");
    dropAudio(auPlaying);
    auPlaying = new Audio("/" + a.url.split("/").map(encodeURIComponent).join("/")); auPlaying.dataset.id = "bgm";
    auPlaying.volume = Math.min(1, Number($(".bgm-vol", box).value) / 100);
    auPlaying.onended = () => { b.textContent = "▶"; };
    auPlaying.play().then(() => { b.textContent = "⏹"; }).catch(() => toast("Couldn't play it"));
  };
  $(".bgm-save", box).onclick = () => { box.closest("details").classList.remove("dirty");
    editStep(`Changed the background music of “${short(r.title)}”`, `reels/${r.id}`, { background_music: now() }, { background_music: r.background_music ?? null }, pagePath(), false)
      .then(() => toast(now() ? "Saved: it plays under the whole video when you compile it" : "No background music")).catch(() => {}); };
}
// A video's template (Setup → Scene Settings): its project's own templates, and under Others only ＋ Add custom
// template…, which opens a pop-up of every template (pickTemplate). A template chosen there is shown under Others.
function setupTemplate(r, p) {
  const ids = [...new Set([...(p.templates || []), ...(p.template ? [p.template] : [])])], mine = ids.map(tplOf).filter(Boolean);
  const cur = r.template || "", other = cur && !ids.includes(cur) ? tplOf(cur) : null;
  const opt = (t) => `<option value="${esc(t.id)}" ${t.id === cur ? "selected" : ""}>${esc(t.name)}${t.builtin ? "" : " (yours)"}</option>`;
  return `<label>Template</label><select data-ss="template" class="su-tpl-pick" data-prev="${esc(cur)}"><option value="">${esc(`Same as the project (${ssShow("template", projectSS(p).template)})`)}</option>
    ${mine.length ? `<optgroup label="This project's">${mine.map(opt).join("")}</optgroup>` : ""}
    <optgroup label="Others">${other ? opt(other) : ""}<option value="__pick">＋ Add custom template…</option></optgroup></select>`;
}
// A pop-up of every template (built in and yours) to choose one, with a search; resolves to its id, or null.
function pickTemplate(title) {
  return new Promise((done) => {
    let chosen = null;
    const card = (t) => `<button type="button" class="tp-pick" data-tid="${esc(t.id)}"><b>${esc(t.name)}</b><span class="muted">${esc(t.note || "")}</span>
      <span class="row" style="gap:4px"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span><span class="muted" style="font-size:11px">Needs: ${esc(needsText(t.needs))}</span></span></button>`;
    modal(`<h2>${esc(title)}</h2><input type="search" class="tp-pick-q" placeholder="Search templates…" aria-label="Search templates">
      <div class="tp-pick-grid">${TPL().templates.map(card).join("")}</div>
      <div class="row between" style="margin-top:12px"><a href="/template/new" class="small">＋ Make a new template</a><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
    const m = $("#modal"), root = $("#modal-body");
    m.classList.add("wide"); root.dataset.nodirty = "";
    m.addEventListener("close", () => { m.classList.remove("wide"); done(chosen); }, { once: true });
    $$(".tp-pick", root).forEach((b) => b.onclick = () => { chosen = b.dataset.tid; m.close(); });
    $(".tp-pick-q", root).oninput = (e) => { const q = e.target.value.toLowerCase(); $$(".tp-pick", root).forEach((b) => { b.hidden = !b.textContent.toLowerCase().includes(q); }); };
    setTimeout(() => $(".tp-pick-q", root)?.focus(), 0);
  });
}
// The templates a project uses, as a list of the chosen ones (✕ takes one off) and ＋ Add templates (a pop-up with a
// tick for each). Each chosen one carries a hidden ticked box [attr], so saving reads them as before.
function tplChosen(attr, ids = [], title = "Templates this project uses") {
  const item = (t) => `<span class="tpl-chip" data-tid="${esc(t.id)}"><input type="checkbox" ${attr} value="${esc(t.id)}" checked hidden>${esc(t.name)}${t.builtin ? "" : ` <span class="muted">(yours)</span>`}<button type="button" class="mini-btn tpl-x" data-tip="Take it off" aria-label="Take ${esc(t.name)} off">✕</button></span>`;
  return `<div class="tpl-chosen" data-attr="${attr}" data-title="${esc(title)}">${ids.map(tplOf).filter(Boolean).map(item).join("") || `<span class="muted tpl-none" style="font-size:12px">None chosen yet.</span>`}
    <button type="button" class="ghost small tpl-add">＋ Add templates</button></div>`;
}
function wireTplChosen(root) {
  $$(".tpl-chosen", root).forEach((box) => {
    const attr = box.dataset.attr;
    const ids = () => $$(`[${attr}]`, box).map((x) => x.value);
    const draw = (list) => { const fresh = document.createElement("div"); fresh.innerHTML = tplChosen(attr, list, box.dataset.title); const nb = fresh.firstElementChild; box.replaceWith(nb); wireTplChosen(nb.parentElement); nb.dispatchEvent(new Event("change", { bubbles: true })); };
    box.addEventListener("click", async (e) => {
      const x = e.target.closest(".tpl-x");
      if (x) { draw(ids().filter((id) => id !== x.closest(".tpl-chip").dataset.tid)); return; }
      if (e.target.closest(".tpl-add")) { const got = await pickTemplates(box.dataset.title, ids()); if (got) draw(got); }
    });
  });
}
// A pop-up of every template with a tick each (and a search); resolves to the ticked ids, or null when cancelled.
function pickTemplates(title, ids = []) {
  return new Promise((done) => {
    let result = null;
    modal(`<h2>${esc(title)}</h2><input type="search" class="tp-pick-q" placeholder="Search templates…" aria-label="Search templates">
      <div class="tp-pick-grid">${TPL().templates.map((t) => `<label class="tp-pick tp-tick"><span class="row" style="gap:8px"><input type="checkbox" value="${esc(t.id)}" ${ids.includes(t.id) ? "checked" : ""}><b>${esc(t.name)}</b></span>
        <span class="muted">${esc(t.note || "")}</span><span class="row" style="gap:4px"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span><span class="muted" style="font-size:11px">Needs: ${esc(needsText(t.needs))}</span></span></label>`).join("")}</div>
      <div class="row between" style="margin-top:12px"><span class="muted tp-n" style="font-size:12px"></span><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Done</button></span></div>`,
    () => { result = $$("#modal-body .tp-tick input:checked").map((x) => x.value); return true; });
    const m = $("#modal"), root = $("#modal-body");
    m.classList.add("wide"); root.dataset.nodirty = "";
    m.addEventListener("close", () => { m.classList.remove("wide"); done(result); }, { once: true });
    const count = () => { $(".tp-n", root).textContent = `${$$(".tp-tick input:checked", root).length} chosen`; };
    root.addEventListener("change", count); count();
    $(".tp-pick-q", root).oninput = (e) => { const q = e.target.value.toLowerCase(); $$(".tp-tick", root).forEach((b) => { b.hidden = !b.textContent.toLowerCase().includes(q); }); };
    setTimeout(() => $(".tp-pick-q", root)?.focus(), 0);
  });
}
// Which templates something uses (a project's list, a video's extra ones): one tick each.
const tplTicks = (attr, ids = []) => `<div class="tp-ticks">${TPL().templates.map((t) => `<label class="check" style="margin:0"><input type="checkbox" ${attr} value="${esc(t.id)}" ${ids.includes(t.id) ? "checked" : ""}> ${esc(t.name)}${t.builtin ? "" : " <span class='muted'>(yours)</span>"}</label>`).join("")}</div>`;
// A scene's own parts of its template (one per slot; empty = the template's own).
function overrideFields(attr, overrides = {}, tplId = "") {
  const t = tplOf(tplId);
  return `<div class="ss-grid">${TPL_SLOTS.map((k) => `<label>${KIND_ICON[k]} ${esc(kindName(k))}</label><select ${attr}="${k}"><option value="">${esc(t ? `The template's: ${blockOf(t.slots[k])?.name || "?"}` : "The template's")}</option>${TPL().blocks.filter((b) => b.kind === k).map((b) => `<option value="${esc(b.id)}" ${overrides[k] === b.id ? "selected" : ""}>${esc(b.name)}${b.builtin ? "" : " (yours)"}</option>`).join("")}</select>`).join("")}</div>`;
}
let dlN = 0;
const suggest = (list) => { const id = "dl-" + (++dlN); return [id, `<datalist id="${id}">${(list || []).map((x) => `<option value="${esc(x)}">`).join("")}</datalist>`]; };
// Who makes the scenes: one dropdown, and "Another video site…" opens a second one with the sites.
// The value ("site", "render", "custom", "site:<id>" or empty) lives in a hidden field with the given attributes.
function makerPick(attrs, cur, firstLabel) {
  const sites = S.sites.filter((x) => ["video", "clipping"].includes(siteKind(x)));
  const other = String(cur || "").startsWith("site:");
  const makers = RO().makers || [["site", "On the project's video site"], ["render", "Made by the studio from a template"], ["custom", "Custom scene written by Claude"]];
  return `<span class="maker-pick"><select class="mk-main"><option value="">${esc(firstLabel)}</option>${makers.map(([k, l]) => `<option value="${k}" ${cur === k ? "selected" : ""}>${esc(l)}</option>`).join("")}
      <option value="other" ${other ? "selected" : ""}>Another video site or model…</option></select>
    <select class="mk-site" ${other ? "" : "hidden"}>${sites.length ? byPlace(sites, (x) => `<option value="site:${esc(x.id)}" ${cur === "site:" + x.id ? "selected" : ""}>${esc(x.name)}</option>`) : `<option value="" disabled selected>No video sites in Connections yet</option>`}</select>
    <input type="hidden" ${attrs} value="${esc(cur || "")}"></span>`;
}
document.addEventListener("change", (e) => {
  const box = e.target.closest?.(".maker-pick");
  if (!box || !e.target.matches(".mk-main, .mk-site")) return;
  const main = $(".mk-main", box), site = $(".mk-site", box), out = $("input[type=hidden]", box);
  site.hidden = main.value !== "other";
  out.value = main.value === "other" ? site.value : main.value;
  ["input", "change"].forEach((ev) => out.dispatchEvent(new Event(ev, { bubbles: true })));
});
// The fields for a project's or video's settings. own = its own values; above = what applies when one is left empty
// (the project's for a video, the studio's defaults for a project); aboveName = "the project" / "the studio's default".
// aboveName = null: a project's own settings, where empty means "none: decided when it's made" (maker: the site).
function styleFields(own = {}, above = SS_DEFAULTS, aboveName = "the project", preferred = [], grouped = false) {
  const same = (k) => aboveName === null ? (k === "maker" ? "On the project's video site (default)" : "None: decided when it's made") : `Same as ${aboveName} (${esc(ssShow(k, above[k]))})`;
  const txt = (k, list, ph) => { const [id, dl] = suggest(list); return `<input data-ss="${k}" list="${id}" maxlength="80" value="${esc(own[k] ?? "")}" placeholder="${aboveName === null ? esc(same(k) + ", or pick or type one") : above[k] ? esc(same(k)) : esc(ph)}">${dl}`; };
  const rows = {
    language: `<label>Language</label><select data-ss="language"><option value="">${same("language")}</option>${(RO().languages || []).map(([k, l]) => `<option value="${k}" ${own.language === k ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>`,
    voice: `<label>Voice</label>${txt("voice", [...(RO().voices || []), ...localVoices()], "Pick or type a voice")}`,
    subtitles: `<label>Subtitles</label><select data-ss="subtitles"><option value="">${same("subtitles")}</option><option value="on" ${own.subtitles === true ? "selected" : ""}>On: the narration is shown as it's spoken</option><option value="off" ${own.subtitles === false ? "selected" : ""}>Off</option></select>`,
    template: `<label>Template</label>${tplSelect('data-ss="template"', own.template, aboveName === null ? "None: decided when it's made" : `Same as ${aboveName} (${ssShow("template", above.template)})`, preferred)}`,
    music_mood: `<label>Music mood</label>${txt("music_mood", RO().music_moods, "Pick or type a mood")}`,
    maker: `<label>Scenes are made</label>${makerPick('data-ss="maker"', own.maker, same("maker"))}`,
    camera: `<label>Camera</label>${txt("camera", RO().cameras, "Pick or type a camera move")}`,
    voice_style: `<label>Voice made</label><select data-ss="voice_style"><option value="">${aboveName === null ? "Plain (default): the narration read in one go" : esc(same("voice_style"))}</option>
      <option value="plain" ${own.voice_style === "plain" ? "selected" : ""}>Plain: the narration read in one go</option>
      <option value="expressive" ${own.voice_style === "expressive" ? "selected" : ""}>Expressive: line by line, with emotions and pauses (new projects start with it)</option></select>`,
    voice_model: `<label>Voice model</label><select data-ss="voice_model"><option value="">${aboveName === null ? "The first voice model in Connections" : esc(same("voice_model"))}</option>${(S.local_models || []).filter((x) => x.role === "voice").map((x) => `<option value="${esc(x.id)}" ${own.voice_model === x.id ? "selected" : ""}>${esc(x.name)}</option>`).join("")}</select>` };
  if (grouped) return rows;   // the caller puts them in its own sections (a video's Setup tab)
  return `<div class="ss-grid">${["language", "voice", "subtitles", "template", "music_mood", "maker", "camera", "voice_style", "voice_model"].map((k) => rows[k]).join("")}</div>`;
}
// What the fields say: {key: value}; an empty one is null (= the level above's).
function readStyle(root) {
  return Object.fromEntries($$("[data-ss]", root).map((f) => {
    const v = f.value.trim();
    return [f.dataset.ss, f.dataset.ss === "subtitles" ? (v === "on" ? true : v === "off" ? false : null) : v || null];
  }));
}
// A scene's own fields: what's spoken, the words shown, its camera, length and maker. above = the video's settings.
function sceneFields(c = {}, above = SS_DEFAULTS, preferred = []) {
  const [id, dl] = suggest(RO().cameras);
  return `<div class="ss-grid">
    <label>Narration</label><textarea data-sc="narration" rows="3" maxlength="3000" placeholder="The words spoken in this scene (Hindi in Devanagari, English in English letters)">${esc(c.narration || "")}</textarea>
    <label>On-screen text</label><input data-sc="on_screen_text" maxlength="300" value="${esc(c.on_screen_text || "")}" placeholder="Big words or a caption to show, if any">
    <label>Camera</label><input data-sc="camera" list="${id}" maxlength="80" value="${esc(c.camera || "")}" placeholder="${above.camera ? esc(`Same as the video (${above.camera})`) : "e.g. slow push-in"}">${dl}
    <label>Length</label><span class="row" style="gap:6px"><input data-sc="length" type="number" min="0.5" max="600" step="0.5" value="${c.length ?? ""}" style="width:90px" placeholder="auto"><span class="muted" style="font-size:12px">seconds (empty = as long as the narration)</span></span>
    <label>Made</label>${makerPick('data-sc="maker"', c.maker, `Same as the video (${makerName(above.maker)})`)}
    <label>Template ${help("Only this video's and its project's templates are listed. For more here, add them first: this video's Components → Templates, or the project's page → Default settings → Templates.")}</label>${tplSelect('data-sc="template"', c.template, `Same as the video (${ssShow("template", above.template)})`, preferred, true)}
  </div>
  ${(c.template_check || []).length ? `<div class="tp-check">⚠ ${esc(tplOf(c.template_effective)?.name || "The template")}: ${c.template_check.map(esc).join("; ")}</div>` : c.template_effective ? `<div class="tp-ok">✓ It has what “${esc(tplOf(c.template_effective)?.name || "")}” needs.</div>` : ""}
  <details class="clip-prompt"><summary>Change the template for this scene only${Object.keys({ ...(c.overrides || {}), ...(c.template_settings || {}) }).length ? ` (${[...new Set([...Object.keys(c.overrides || {}), ...Object.keys(c.template_settings || {})])].map(kindName).join(", ")})` : ""}</summary>
    <div class="muted" style="font-size:12px;margin:4px 0">Start from the template, then swap a block or change its settings here: only this scene changes.</div>
    ${overrideFields("data-ov", c.overrides || {}, c.template_effective)}
    ${sceneTweaks(c)}</details>`;
}
// A scene's own settings for each part of its template (its blocks as the template sets them, then changed here).
function sceneTweaks(c) {
  const t = tplOf(c.template_effective);
  if (!t) return `<div class="muted" style="font-size:12px;margin-top:6px">Pick a template (above, or for the video) to change its settings here.</div>`;
  const ov = c.overrides || {};
  return `<div class="ct-box"><div style="margin-top:10px"><b style="font-size:13px">Settings for this scene</b></div>
    ${TPL_SLOTS.map((k) => { const b = blockOf(ov[k] || t.slots[k]); if (!b || !(b.settings || []).length) return "";
      const vals = { ...(ov[k] ? {} : t.settings?.[k] || {}), ...(c.template_settings?.[k] || {}) };
      return `<details class="tp-slot"><summary><span class="tp-k">${KIND_ICON[k]} ${esc(kindName(k))}</span><span class="ep-hint">${esc(b.name)}${c.template_settings?.[k] ? " · changed here" : ""}</span></summary>${blockSettingsFields(b, vals, `data-ct-${k}`)}</details>`; }).join("")}
    <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="small ct-save" data-save disabled>Save for this scene</button>
      ${Object.keys(c.template_settings || {}).length ? `<button type="button" class="ghost small ct-reset" data-tip="Use the template's own settings again">↺ The template's settings</button>` : ""}</div>
    <div style="margin-top:8px">${previewBox("tp-mid")}</div>
    <details class="clip-prompt ct-spec-box"><summary>Instructions for this scene ${help("Exactly what a renderer (or an AI model) is given to make this scene: the frame, its words and pictures, and each part of the template with this scene's values.")}</summary><pre class="tp-instr ct-spec">Loading…</pre></details></div>`;
}
const SC_NUM = ["length", "intensity", "speed", "pause_after"];
const readScene = (root) => Object.fromEntries($$("[data-sc]", root).map((f) => [f.dataset.sc, SC_NUM.includes(f.dataset.sc) ? (f.value === "" ? null : Number(f.value)) : f.value.trim() || null]));
const sceneSummary = (c) => [c.template ? tplOf(c.template)?.name : "", (c.template_check || []).length ? "⚠" : "", c.narration ? "narration" : "", c.on_screen_text ? "text" : "", c.camera ? c.camera : "", c.length ? `${c.length} s` : "", c.maker ? makerName(c.maker) : ""].filter(Boolean).join(" · ");

// ---- Captions: send the finished video to a caption site, and post the captioned version it gives back.
function captionSection(r) {
  const proj = reelProject(r), projOff = proj?.caption_site === "none", own = r.captions || "";
  const choice = `<div class="row" style="gap:8px;margin-top:4px"><label class="b-range">Captions <select id="cap-mode">
      <option value="" ${own ? "" : "selected"}>Same as the project (${projOff ? "no captions" : "caption it on a site"})</option>
      <option value="none" ${own === "none" ? "selected" : ""}>No captions</option>
      <option value="site" ${own === "site" ? "selected" : ""}>Caption it on a site</option></select></label>
      ${help("No captions: the plain video is posted, even if a captioned version was made. The project's default is in its page → Default settings → Captions.")}</div>`;
  if (r.captions_off) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">no captions</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:12px">The plain video is posted.</div></div></details>`;
  if (!r.final) return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">build first</span></summary><div class="snd-body">${choice}
    <div class="muted" style="font-size:12px">Build the video first: the caption site needs the finished video.</div></div></details>`;
  const c = r.captioned || {}, sites = pageSites("captions"), site = siteOf(c.site);
  const status = c.status === "ready" ? (c.stale ? "out of date: the video was rebuilt" : c.use ? "captioned version is posted" : "captioned version not used")
    : c.status === "waiting" ? `waiting for it from ${esc(site?.name || "the site")}` : "none";
  return `<details class="join-ed" id="cap-ed"><summary>Captions<span class="ep-hint">${status}</span></summary>
    <div class="snd-body">${choice}
      ${c.status === "ready" ? `<div class="row" style="align-items:flex-start;gap:12px">${videoBox(`/user-data/${c.file}?m=${c.made}`, r.final_format === "landscape" ? "width:240px;aspect-ratio:16/9" : "width:130px;aspect-ratio:9/16", true)}
        <div style="display:grid;gap:6px"><div class="muted" style="font-size:12px">From ${esc(site?.name || "a caption site")} · ${secs(c.duration)} s</div>
          ${c.stale ? `<div class="err">The video was rebuilt after this was made, so it's not posted. Caption the new build, or rebuild nothing and add it again.</div>` : ""}
          <label class="check" style="margin:0"><input type="checkbox" id="cap-use" ${c.use ? "checked" : ""} ${c.stale ? "disabled" : ""}> Post the captioned version (instead of the plain one)</label>
          <span><button type="button" class="ghost small" id="cap-del">Remove it</button></span></div></div>` : ""}
      ${sites.length ? `<div class="row" style="gap:8px"><select id="cap-site">${byPlace(sites, (x) => `<option value="${esc(x.id)}" ${x.id === (c.site || reelProject(r)?.caption_site) ? "selected" : ""}>${esc(x.name)} · ${esc(x.plan || "")}</option>`)}</select>
        <button type="button" class="small" id="cap-go" data-tip="Saves a copy of the finished video (shown in Finder), opens the site, and waits for the captioned video in your downloads">Export &amp; open the site</button>
        ${help("Export & open saves a copy of the finished video (shown in Finder) and opens the site. Upload the copy there, add captions, and download the result: it's picked up by itself. The captioned version is then the one posted.")}</div>${c.status === "waiting" ? `<span class="badge waiting">waiting for it</span>` : ""}`
        : `<div class="muted" style="font-size:12px">Add caption sites in <a href="/cap-sites">Connections → Captions</a>.</div>`}
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">or add the captioned file yourself…<input type="file" id="cap-file" accept="video/*" hidden></label>
    </div></details>`;
}
function wireCaptions(r) {
  if (!$("#cap-ed")) return;
  $("#cap-mode")?.addEventListener("change", (e) => editStep(`Set the captions of “${short(r.title)}” to ${e.target.value === "none" ? "none" : e.target.value === "site" ? "a caption site" : "the project's choice"}`,
    `reels/${r.id}`, { captions: e.target.value || null }, { captions: r.captions || null }, pagePath(), false).catch(() => {}));
  $("#cap-go")?.addEventListener("click", async (e) => {
    const site = siteOf($("#cap-site").value);
    e.target.disabled = true;
    const exp = await call("POST", `reels/${r.id}/export`, { what: "final" }).catch(() => null);
    e.target.disabled = false;
    if (!exp) return;
    window.open(site.url, "pixelstudios-" + site.id);
    await call("POST", `reels/${r.id}/captions`, { site: site.id }).catch(() => {});
    toast(`Saved ${exp.name} (shown in Finder). Upload it to ${site.name}; the captioned download is picked up by itself.`);
  });
  $("#cap-use")?.addEventListener("change", (e) => editStep(`${e.target.checked ? "Posting" : "Not posting"} the captioned version of “${short(r.title)}”`, `reels/${r.id}/captions`,
    { use: e.target.checked }, { use: !e.target.checked }, pagePath(), false).catch(() => {}));
  $("#cap-del")?.addEventListener("click", () => confirm("Remove the captioned version? Its file is deleted.") && call("DELETE", `reels/${r.id}/captions`).catch(() => {}));
  $("#cap-file") && ($("#cap-file").onchange = (e) => { const f = e.target.files[0]; if (f) call("POST", `reels/${r.id}/captions/upload`, f, { "X-Filename": encodeURIComponent(f.name) }).then(() => toast("Captioned version added")).catch(() => {}); });
}

// YouTube thumbnail: a frame of the finished video, a picture of yours, or the project's template with the title written on it.
function thumbSection(r, p) {
  const t = r.thumb, tpl = p?.yt_thumb?.image;
  return `<details class="thumb-ed" id="thumb-ed"><summary>YouTube thumbnail<span class="ep-hint">${t ? { frame: "a frame of the video", upload: "your picture", project: "the project's template" }[t.kind] || "set" : tpl && p.yt_thumb.auto !== false ? "the project's template (made at upload)" : "YouTube picks one"}</span></summary>
    <div class="row" style="align-items:flex-start;gap:14px;margin-top:8px">
      ${t ? `<img class="thumb-pre" src="/user-data/${esc(t.file)}?m=${esc(t.made || "")}" alt="The thumbnail">` : `<div class="thumb-pre empty">No thumbnail chosen</div>`}
      <div class="grow" style="display:grid;gap:8px">
        <div><b style="font-size:13px">A frame of the video</b>
          <div class="row" style="gap:8px"><input type="range" id="th-t" min="0" max="${Number(r.final_duration) || 0}" step="${tstep()}" value="${t?.at ?? 0}" style="flex:1">
            <span class="muted" id="th-tv" style="font-size:12px">${secs(t?.at ?? 0)} s</span><button type="button" class="small" id="th-frame">Use this frame</button></div>
</div>
        ${(S.images || []).length ? `<div class="row" style="gap:8px"><button type="button" class="ghost small" id="th-pick" data-tip="Choose a picture from your images (Catalog → Images)">🖼 From your images…</button></div>` : ""}
        <div class="row" style="gap:8px"><a href="/images" class="small">Make one on an image site ↗</a>
          ${t ? `<button type="button" class="ghost small" id="th-keep" data-tip="Save this thumbnail in Catalog → Images, to use again later">Keep in Images</button>` : ""}</div>
        <div class="row" style="gap:8px"><label class="small" style="margin:0;cursor:pointer;color:var(--accent)">Upload a picture…<input type="file" id="th-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
          ${tpl ? `<button type="button" class="ghost small" id="th-tpl" data-tip="The project's template with this video's title written over it">Use the project's template</button>` : `<span class="muted" style="font-size:12px">A project-wide template: Edit project → YouTube.</span>`}
          ${t ? `<button type="button" class="ghost small" id="th-del">Remove</button>` : ""}${help("Sent with the YouTube upload. Load the video above to see the frame while you slide. YouTube takes custom thumbnails only from verified channels, and Shorts mostly ignore them; if it refuses, the video is still posted and the dashboard says so.")}</div>
        ${!t && reelProject(r)?.thumb_mode === "pool" && r.thumb_pick ? `<div class="muted" style="font-size:12px">From the project: <b>${esc((S.images || []).find((x) => x.id === r.thumb_pick)?.name || "a picture")}</b> (given in turn) is used at upload, unless you choose another here.</div>` : ""}
      </div></div></details>`;
}
function wireThumb(r) {
  const box = $("#thumb-ed");
  if (!box || !$("#th-t")) return;   // not built yet: nothing to wire
  const v = () => $(".final video");
  $("#th-t").oninput = (e) => { $("#th-tv").textContent = secs(e.target.value) + " s"; if (v()) v().currentTime = Number(e.target.value); };
  const step = (label, run) => act(label, run, async () => { await call("DELETE", `reels/${r.id}/thumbnail`); }, pagePath()).catch(() => {});
  $("#th-frame").onclick = () => step(`Set the YouTube thumbnail of “${short(r.title)}” to a frame`, () => call("POST", `reels/${r.id}/thumbnail`, { frame: Number($("#th-t").value) }));
  $("#th-tpl")?.addEventListener("click", () => step(`Made the YouTube thumbnail of “${short(r.title)}” from the project's template`, () => call("POST", `reels/${r.id}/thumbnail`, { project: true })));
  $("#th-file").onchange = (e) => { const f = e.target.files[0]; if (f) step(`Uploaded a YouTube thumbnail for “${short(r.title)}”`, () => call("POST", `reels/${r.id}/thumbnail/upload`, f, { "X-Filename": encodeURIComponent(f.name) })); };
  $("#th-del")?.addEventListener("click", () => call("DELETE", `reels/${r.id}/thumbnail`).catch(() => {}));
  $("#th-pick")?.addEventListener("click", async () => {
    const id = await pickImage({ title: "A thumbnail from your images", kind: "thumbnail" });
    if (id) step(`Set the YouTube thumbnail of “${short(r.title)}” from your images`, () => call("POST", `reels/${r.id}/thumbnail`, { image: id }));
  });
  $("#th-keep")?.addEventListener("click", () => call("POST", `reels/${r.id}/thumbnail/keep`).then(() => toast("Kept in Catalog → Images")).catch(() => {}));
}

// Panels you opened (they have an id) stay open when the page is redrawn after a change.
const KEEP_OPEN = new Set();
function keepOpen() {
  $$("#main details[id]").forEach((d) => {
    if (KEEP_OPEN.has(d.id)) d.open = true;
    d.addEventListener("toggle", () => { if (d.open) KEEP_OPEN.add(d.id); else KEEP_OPEN.delete(d.id); });
  });
}

// ---- "?" buttons: the explanations live here instead of on the page. Hover shows it; click keeps it open as a small pop-up.
// A link to a How to use page: "? Instructions".
const guideLink = (page, tip) => `<a class="guide-link" href="/${page}" data-tip="${esc(tip)}"><span class="help-i" aria-hidden="true">?</span>Instructions</a>`;
const help = (text) => `<button type="button" class="help-i" data-help="${esc(text)}" aria-label="How this works">?</button>`;
const HELP_POP = document.createElement("div");
HELP_POP.id = "help-pop"; HELP_POP.hidden = true;
document.body.append(HELP_POP);
document.addEventListener("click", (e) => {
  const b = e.target.closest(".help-i");
  if (!b) { if (!e.target.closest("#help-pop")) HELP_POP.hidden = true; return; }
  e.preventDefault(); e.stopPropagation();
  if (!HELP_POP.hidden && HELP_POP.dataset.for === b.dataset.help) { HELP_POP.hidden = true; return; }
  HELP_POP.textContent = b.dataset.help; HELP_POP.dataset.for = b.dataset.help; HELP_POP.hidden = false; onTop(HELP_POP); hideTip();
  const rr = b.getBoundingClientRect(), w = Math.min(340, innerWidth - 20);
  HELP_POP.style.width = w + "px";
  HELP_POP.style.left = Math.max(10, Math.min(innerWidth - w - 10, rr.left - w / 2)) + "px";
  const below = rr.bottom + 8 + HELP_POP.offsetHeight < innerHeight;
  HELP_POP.style.top = (below ? rr.bottom + 8 : rr.top - HELP_POP.offsetHeight - 8) + "px";
}, true);
document.addEventListener("mouseover", (e) => { const b = e.target.closest?.(".help-i"); if (b && !b.dataset.tip) b.dataset.tip = b.dataset.help.length > 140 ? b.dataset.help.slice(0, 137) + "… (click for all)" : b.dataset.help; });
addEventListener("scroll", () => { HELP_POP.hidden = true; }, true);

// ---- Timed marks: parts of a video with a logo on the whole picture (an intro, an end card, a flash), as
// {from, to, end} in seconds; end = counted back from the end (from 2 to 0 = the last 2 s). Several are allowed.
function timesEditor(list, cls) {
  return `<div class="times-ed ${cls}">${(list || []).map(timeRow).join("")}
    <button type="button" class="ghost small t-add" data-tip="Add a part with a mark">+ Add a time</button></div>`;
}
const timeRow = (t) => `<div class="t-row"><input type="number" class="t-from" min="0" step="${tstep()}" value="${secs(t.from)}"> to <input type="number" class="t-to" min="0" step="${tstep()}" value="${secs(t.to)}"> s
  <select class="t-end"><option value="">from the start</option><option value="1" ${t.end ? "selected" : ""}>before the end</option></select>
  <button type="button" class="mini-btn t-del" aria-label="Remove this time" data-tip="Remove">${ICON.cross}</button></div>`;
function wireTimes(box, onChange) {
  if (!box) return;
  box.addEventListener("click", (e) => {
    if (e.target.closest(".t-add")) { e.target.closest(".t-add").insertAdjacentHTML("beforebegin", timeRow({ from: 0, to: 1, end: false })); onChange(); }
    if (e.target.closest(".t-del")) { e.target.closest(".t-row").remove(); onChange(); }
  });
  box.addEventListener("input", onChange);
  box.addEventListener("change", onChange);
}
const readTimes = (box) => $$(".t-row", box).map((r) => ({ from: Number($(".t-from", r).value) || 0, to: Number($(".t-to", r).value) || 0, end: !!$(".t-end", r).value }));
const timesText = (list) => (list || []).length ? list.map((t) => t.end ? (Number(t.to) ? `${secs(t.from)}–${secs(t.to)} s before the end` : `last ${secs(t.from)} s`) : `${secs(t.from)}–${secs(t.to)} s`).join(", ") : "none";
const projectTimes = (p) => p.times || (p.trim ? [...(p.trim.start ? [{ from: 0, to: p.trim.start, end: false }] : []), ...(p.trim.end ? [{ from: p.trim.end, to: 0, end: true }] : [])] : siteOf(p.site)?.times || []);

// ---- Captions & hashtags: texts you reuse (user-data/branding/library/). Any caption, description or tags box has "＃ Insert ▾".
const libList = () => S.library || [];
const LIB_SORTS = { name: ["Name A–Z", (a, b) => a.name.localeCompare(b.name)], newest: ["Newest first", (a, b) => (b.created || b.updated || "").localeCompare(a.created || a.updated || "")] };
const LIB_FILTERS = { all: ["All", () => true], mine: ["Yours", (x) => !x.demo], demo: ["Examples", (x) => !!x.demo] };
function renderLibrary(kind = "hashtags") {
  const items = libList().filter((x) => x.kind === kind), word = kind === "hashtags" ? "hashtag set" : "caption";
  const ctl = cardControls("lib-" + kind, LIB_SORTS, LIB_FILTERS, items, (x) => x.name + " " + x.text);
  const group = (kind) => ctl.list.filter((x) => x.kind === kind);
  const demos = items.filter((x) => x.demo);
  const item = (x) => `<div class="lib-card" data-lib-id="${esc(x.id)}">
    <div class="row between"><b class="lib-name">${esc(x.name)}</b><span class="row" style="gap:4px">${x.demo ? `<span class="badge" data-tip="An example to show how it works: edit it or remove it">example</span>` : ""}
      ${kebab([["copy", "📋 Copy"], ["edit", "✎ Edit"], ["del", "🗑 Delete", "danger"]])}</span></div>
    <div class="lib-text">${esc(x.text)}</div>
    </div>`;
  $("#main").innerHTML = `
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${kind === "hashtags" ? "Hashtags" : "Captions"}</h2>${help(kind === "hashtags" ? "Hashtag sets you reuse. Every caption, description and tags box in the studio has ＃ Insert ▾ to add one where the cursor is (in a tags box, as plain comma-separated tags). Kept in user-data/branding/library/." : "Captions and lines you reuse: sign-offs, calls to follow, whole captions. Every caption and description box in the studio has ＃ Insert ▾ to add one where the cursor is. Kept in user-data/branding/library/.")}</div>
      <span class="row" style="gap:6px">${demos.length ? `<button type="button" class="ghost small" id="l-undemo" data-tip="Remove the ${demos.length} example ${word}s the studio started with">Remove examples</button>` : ""}
        <button type="button" class="icon-only" id="l-new" data-tip="Add a ${word}" aria-label="Add a ${word}">＋</button></span></div></div>
    ${items.length ? ctl.html : ""}
    ${!items.length ? `<div class="empty">No ${word}s yet: press <b>＋</b> to add one.</div>`
      : !ctl.list.length ? `<div class="empty">Nothing matches.</div>` : `<div class="card-grid lib-grid">${ctl.list.map(item).join("")}</div>`}`;
  pageTabs();
  ctl.wire();
  $("#l-new").onclick = () => libDialog(null, kind);
  $("#l-undemo")?.addEventListener("click", () => act(`Removed the ${demos.length} example ${word}s`, async () => { for (const x of demos) await call("DELETE", `library/${x.id}`); },
    async () => { for (const x of demos) await call("POST", "library", { kind: x.kind, name: x.name, text: x.text, demo: true }); }, pagePath()).catch(() => {}));
  $$(".lib-card").forEach((card) => {
    const x = libList().find((y) => y.id === card.dataset.libId);
    card.addEventListener("kebab", (e) => {
      if (e.detail === "copy") navigator.clipboard.writeText(x.text).then(() => toast("Copied")).catch(() => toast("Couldn't copy"));
      if (e.detail === "edit") libDialog(x);
      if (e.detail === "del") act(`Deleted “${x.name}” from the library`, () => call("DELETE", `library/${x.id}`),
        () => call("POST", "library", { kind: x.kind, name: x.name, text: x.text, ...(x.demo ? { demo: true } : {}) }), pagePath()).catch(() => {});
    });
  });
}
// ＋ (Captions & hashtags) adds one; Edit changes one. Same pop-up.
function libDialog(x, kind = "hashtags") {
  const k0 = x?.kind || kind;
  modal(`<h2>${x ? `Edit “${esc(x.name)}”` : k0 === "caption" ? "Add a caption" : "Add a hashtag set"}</h2>
    <label>Kind</label><select name="kind"><option value="hashtags" ${k0 === "caption" ? "" : "selected"}>Hashtag set</option><option value="caption" ${k0 === "caption" ? "selected" : ""}>Caption or line</option></select>
    <label>Name</label><input name="name" maxlength="60" required value="${esc(x?.name || "")}" placeholder="e.g. Nature hashtags">
    <label>Text</label><textarea name="text" rows="5" required placeholder="#wildlife #nature #shorts">${esc(x?.text || "")}</textarea>
    <div class="muted l-count" style="font-size:12px"></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></div>`,
  async (fd) => {
    const body = { kind: String(fd.get("kind")), name: String(fd.get("name") || "").trim(), text: String(fd.get("text") || "").trim() };
    if (x) return editStep(`Edited “${x.name}” in the library`, "library", { id: x.id, ...body, demo: false }, { id: x.id, kind: x.kind, name: x.name, text: x.text, demo: !!x.demo }, pagePath(), false).then(() => true).catch(() => false);
    let id = "";
    return act(`Saved “${body.name}” in the library`, async () => { const d = await call("POST", "library", id ? { ...body, id } : body); id = d.id; },
      () => call("DELETE", `library/${id}`), pagePath()).then(() => { toast("Saved"); return true; }).catch(() => false);
  });
  const root = $("#modal-body"), t = $("[name=text]", root), k = $("[name=kind]", root);
  const count = () => { $(".l-count", root).textContent = `${t.value.length} characters${k.value === "hashtags" ? ` · ${(t.value.match(/#[\p{L}\p{N}_]+/gu) || []).length} hashtags (Instagram allows 30, about 5 work best)` : ""}`; };
  t.oninput = count; k.onchange = count; count();
}
// "＃ Insert ▾" next to every box marked data-lib: pick a saved text and it's added where the cursor is.
function libButtons(root = document) {
  $$("[data-lib]", root).forEach((f) => {
    if (f.nextElementSibling?.classList.contains("lib-ins")) return;
    f.insertAdjacentHTML("afterend", `<div class="lib-ins"><button type="button" class="ghost small lib-btn" data-tip="Add a saved caption or hashtag set">＃ Insert ▾</button><div class="lib-menu" hidden></div></div>`);
  });
}
document.addEventListener("click", (e) => {
  const btn = e.target.closest(".lib-btn"), pick = e.target.closest("[data-lib-pick]");
  $$(".lib-menu").forEach((m) => { if (!m.parentElement.contains(e.target)) m.hidden = true; });
  if (btn) {
    const m = btn.nextElementSibling;
    m.innerHTML = libList().length ? ["hashtags", "caption"].map((k) => { const xs = libList().filter((x) => x.kind === k); return xs.length ? `<div class="menu-label">${k === "hashtags" ? "Hashtag sets" : "Captions and lines"}</div>`
      + xs.map((x) => `<button type="button" data-lib-pick="${esc(x.id)}">${esc(x.name)}<span class="menu-hint">${esc(short(x.text, 28))}</span></button>`).join("") : ""; }).join("")
      : `<div class="muted" style="font-size:12px;padding:6px 8px">Nothing saved yet: add some in <a href="/hashtags">Resources → Branding</a>.</div>`;
    m.hidden = !m.hidden;
  }
  if (pick) {
    const x = libList().find((y) => y.id === pick.dataset.libPick), f = pick.closest(".lib-ins").previousElementSibling;
    const at = f.selectionStart ?? f.value.length, before = f.value.slice(0, at), after = f.value.slice(f.selectionEnd ?? at);
    const sep = f.tagName === "INPUT" ? (before && !/[,\s]$/.test(before) ? ", " : "") : (before && !/\s$/.test(before) ? "\n\n" : "");
    const add = f.tagName === "INPUT" && /tags/.test(f.name + (f.dataset.k || "")) ? x.text.replace(/#/g, "").split(/[\s,]+/).filter(Boolean).join(", ") : x.text;
    f.value = before + sep + add + after;
    f.focus();
    f.dispatchEvent(new Event("input", { bubbles: true }));
    f.dispatchEvent(new Event("change", { bubbles: true }));
    pick.closest(".lib-menu").hidden = true;
  }
});

// ---- Basic editing before the clips are joined (applied at Build, nothing copied): where the clip starts and ends, its
// speed, its sound, and whether it's in the video at all. A site's start/end marks (Connections) are trimmed off new clips.
const SPEEDS = [0.5, 0.75, 1, 1.25, 1.5, 2];
const timePlaces = () => [1, 2, 3].includes(prefs.timePlaces) ? prefs.timePlaces : 2;
const tstep = () => (10 ** -timePlaces()).toFixed(timePlaces());   // the step of every time box
const secs = (x) => String(+Number(x || 0).toFixed(timePlaces()));
function editLength(c) {
  const e = c.edit || {}, full = Number(c.duration) || 0, st = Math.max(0, Number(e.start) || 0);
  const en = Number(e.end) > st ? Math.min(Number(e.end), full || Infinity) : full;
  const cut = (e.cuts || []).reduce((n, k) => n + Math.max(0, Math.min(en, k.to) - Math.max(st, k.from)), 0);
  return e.skip ? 0 : Math.max(0, (en - st - cut) / (Number(e.speed) || 1));
}
function editSummary(c) {
  const e = c.edit || {};
  if (e.skip) return "left out";
  const bits = [];
  if (Number(e.start) > 0 || (Number(e.end) > 0 && Number(e.end) < Number(c.duration) - 0.05)) bits.push(`${secs(e.start)}–${Number(e.end) > 0 ? secs(e.end) : secs(c.duration)} s`);
  if (e.speed && Number(e.speed) !== 1) bits.push(e.speed + "×");
  if (e.mute) bits.push("muted");
  if ((e.cuts || []).length) bits.push(`${e.cuts.length} cut${e.cuts.length === 1 ? "" : "s"}`);
  if (e.from_site) bits.push("site's marks cut");
  return bits.length ? bits.join(" · ") + ` → ${secs(editLength(c))} s` : `whole clip, ${secs(c.duration)} s`;
}
const cutRow = (a, b) => `<span class="cut-row"><span class="muted">✂</span><input type="number" class="k-from" min="0" step="${tstep()}" value="${secs(a)}"> to <input type="number" class="k-to" min="0" step="${tstep()}" value="${secs(b)}"> s
  <button type="button" class="mini-btn k-del" aria-label="Keep this part" data-tip="Keep this part again">${ICON.cross}</button></span>`;
// The parts of a clip with the site's watermark on the whole picture ([from, to] in seconds of this clip), from the
// project's timed marks (Defaults → Cuts), worked out the way the studio does when a video arrives.
function markWindows(p, c) {
  const d = Number(c.duration) || 0;
  if (!p || !d) return [];
  return projectTimes(p).map((t) => {
    const a = Math.max(0, Math.min(d, t.end ? d - t.from : t.from)), b = Math.max(0, Math.min(d, t.end ? d - t.to : t.to));
    return [Math.min(a, b), Math.max(a, b)];
  }).filter(([a, b]) => b - a >= 0.05);
}
function editFields(c, withPlayer) {
  const e = c.edit || {};
  return `<div class="edit-fields" data-cid="${esc(c.id)}">
    <label class="ef">Start <input type="number" class="e-start" min="0" step="${tstep()}" value="${secs(e.start)}"> s</label>
    <label class="ef">End <input type="number" class="e-end" min="0" step="${tstep()}" max="${secs(c.duration)}" value="${secs(Number(e.end) > 0 ? e.end : c.duration)}"> s <span class="muted" style="font-size:11px">of ${secs(c.duration)}</span></label>
    ${withPlayer ? `<button type="button" class="ghost small icon-only e-from" data-k="start" data-tip="Start here: where the clip's player is now" aria-label="Start here">⇤</button>
      <button type="button" class="ghost small icon-only e-from" data-k="end" data-tip="End here: where the clip's player is now" aria-label="End here">⇥</button>
      <button type="button" class="ghost small e-copy" data-tip="Copy the player's time, to paste into Start or End">📋 <span class="e-now">${exactTime(0)}</span> s</button>` : ""}
    <label class="ef">Speed <select class="e-speed">${SPEEDS.map((x) => `<option value="${x}" ${Number(e.speed || 1) === x ? "selected" : ""}>${x}×</option>`).join("")}</select></label>
    <button type="button" class="tog e-mute" aria-pressed="${!!e.mute}" data-tip="${e.mute ? "Its sound is muted: press to hear it" : "Mute its sound"}" aria-label="Mute its sound">${e.mute ? "🔇" : "🔊"}</button>
    <button type="button" class="tog e-skip" aria-pressed="${!!e.skip}" data-tip="${e.skip ? "Left out of the video: press to put it back" : "Leave it out of the video"}" aria-label="Leave it out">${e.skip ? "🚫" : "🎬"}</button>
    ${Number(e.start) > 0 || (Number(e.end) > 0 && Number(e.end) < Number(c.duration) - 0.05) || (e.speed && Number(e.speed) !== 1) || e.mute || e.skip || (e.cuts || []).length ? `<button type="button" class="ghost small icon-only e-reset" data-tip="Reset: the whole clip, normal speed, with sound" aria-label="Reset">↺</button>` : ""}
    <div class="e-cuts">${(e.cuts || []).map((k) => cutRow(k.from, k.to)).join("")}
      <button type="button" class="ghost small e-cut" data-tip="Cut a part out: first the times the site's watermark shows (Defaults → Cuts), then${withPlayer ? " one where the clip's player is" : " one more"}">✂ Cut a part</button></div>
    <span class="muted e-len" style="font-size:12px">${e.skip ? "not in the video" : `${secs(editLength(c))} s in the video`}</span>
  </div>`;
}
function wireEditFields(box, r, c, i) {
  if (!box) return;
  const base = `reels/${r.id}/clips/${c.id}`;
  const read = () => {
    const e = { start: Number($(".e-start", box).value) || 0, end: Number($(".e-end", box).value) || 0, speed: Number($(".e-speed", box).value) || 1,
      mute: $(".e-mute", box).getAttribute("aria-pressed") === "true", skip: $(".e-skip", box).getAttribute("aria-pressed") === "true",
      cuts: $$(".cut-row", box).map((k) => ({ from: Number($(".k-from", k).value) || 0, to: Number($(".k-to", k).value) || 0 })).filter((k) => k.to > k.from) };
    if (!e.cuts.length) delete e.cuts;
    if (!e.mute) delete e.mute;
    if (!e.skip) delete e.skip;
    return e;
  };
  const send = (body, label) => editStep(label, base, body, { edit: c.edit ?? null }, pagePath(), false).catch(() => {});
  $$(".tog", box).forEach((t) => t.addEventListener("click", () => {   // the toggles flip, then send like the other fields
    t.setAttribute("aria-pressed", String(t.getAttribute("aria-pressed") !== "true"));
    send({ edit: read() }, `${t.classList.contains("e-mute") ? "Muted or unmuted" : "Left out or put back"} clip ${i + 1} of “${short(r.title)}”`);
  }));
  $$("input, select", box).forEach((x) => x.addEventListener("change", () => send({ edit: read() }, `Edited clip ${i + 1} of “${short(r.title)}” (${x.closest(".ef")?.textContent.trim().split(/\s/)[0] || "trim"})`)));
  $(".e-cut", box).onclick = () => {   // the watermark's times not cut yet; when they all are, one second from where the player is
    const e = read(), missing = markWindows(reelProject(r), c).filter(([a, b]) => !(b <= e.start + 0.05 || a >= (e.end || Infinity) - 0.05
      || (e.cuts || []).some((k) => k.from <= a + 0.05 && k.to >= b - 0.05)));
    const v = $("video", box.closest(".clip, .re-clip") || document), at = v ? v.currentTime : (Number(c.duration) || 2) / 2;
    const add = missing.length ? missing : [[at, Math.min(Number(c.duration) || at + 1, at + 1)]];
    add.forEach(([a, b]) => $(".e-cut", box).insertAdjacentHTML("beforebegin", cutRow(a, b)));
    send({ edit: read() }, missing.length ? `Cut the watermark's times out of clip ${i + 1} of “${short(r.title)}”` : `Cut a part out of clip ${i + 1} of “${short(r.title)}”`);
  };
  box.addEventListener("click", (ev) => { if (ev.target.closest(".k-del")) { ev.target.closest(".cut-row").remove(); send({ edit: read() }, `Kept a part of clip ${i + 1} of “${short(r.title)}” again`); } });
  $(".e-reset", box)?.addEventListener("click", () => send({ edit: null }, `Reset clip ${i + 1}'s trim and speed in “${short(r.title)}”`));
  const player = () => $("video", box.closest(".clip, .re-clip") || document);
  const tick = () => { const v = player(); if ($(".e-now", box)) $(".e-now", box).textContent = exactTime(v ? v.currentTime : 0); };
  box.closest(".clip, .re-clip")?.addEventListener("timeupdate", tick, true);   // the clip's player, once loaded
  $(".e-copy", box)?.addEventListener("click", () => {
    const v = player();
    if (!v) return toast("Load the clip's video and play it to the moment first.");
    const t = exactTime(v.currentTime);   // to the millisecond
    navigator.clipboard.writeText(t).then(() => toast(`Copied ${t} s: paste it into Start or End`)).catch(() => toast("Couldn't copy"));
  });
  $$(".e-from", box).forEach((b) => b.onclick = () => {
    const v = $("video", b.closest(".clip, .re-clip") || document);
    if (!v) return toast("Load the clip's video and play it to the moment first.");
    $(b.dataset.k === "start" ? ".e-start" : ".e-end", box).value = exactTime(v.currentTime);
    send({ edit: read() }, `Set clip ${i + 1}'s ${b.dataset.k} in “${short(r.title)}”`);
  });
}

// ------------------------------------------------------------ Reel: a video, laid out like an editor
// Top: title, phase and the main action. Left: the script, like a writing desk. Middle: the monitor (the picked clip
// with its crop, or the finished video). Right: the inspector, in tabs. Bottom: the scene board, one card per clip in
// order (drag to reorder, click to pick), then the finished video.
// The editor: the monitor and the picked clip's panel on top; below, the video's own things as tabs: Scenes (the board,
// to pick and reorder), Script, Setup (was Voice & style), Branding (crop & watermark, captions, thumbnail), Components
// (sound, story) and Publish. Their sections fold, closed at first; the ones you open stay open (KEEP_OPEN).
const RE = { reel: "", sel: "", btab: "scenes" };
const RE_TABS = [["scenes", "Scenes"], ["script", "Script"], ["style", "Setup"], ["look", "Branding"], ["parts", "Components"], ["publish", "Publish"]];
const exactTime = (t) => Number(t || 0).toFixed(3);   // copied and shown to the millisecond
const clipLabel = (c, i) => c.name || `Clip ${i + 1}`;
function sceneCard(c, i, r) {
  const len = c.file ? editLength(c) : 0;
  return `<button type="button" class="rb-card st-${esc(c.status)} ${RE.sel === c.id ? "on" : ""} ${c.edit?.skip ? "skipped" : ""}" data-pick="${esc(c.id)}" draggable="true"
      data-tip="${esc(clipLabel(c, i) + (c.prompt ? ": " + c.prompt : ""))}">
    <span class="rb-thumb">${c.file && c.status !== "processing" ? `<video data-src="/${esc(c.file)}#t=0.5" muted preload="none" playsinline></video>` : `<span class="rb-empty">${c.status === "waiting" ? "⏳" : c.status === "processing" ? "…" : "＋"}</span>`}</span>
    <span class="rb-n">${i + 1}</span>
    <span class="rb-name">${esc(clipLabel(c, i))}</span>
    <span class="rb-sub">${c.rendering ? "making on this Mac…" : c.edit?.skip ? "left out" : c.file ? `${secs(len)} s` : esc(c.status === "waiting" ? "waiting" : c.prompt ? short(c.prompt, 26) : "no idea yet")}</span>
  </button>`;
}
// Everything needed to draw a scene: its template's blocks (with this scene's own changes), its pictures and words, and
// its length. Null when it has no template. missing: what it would show but has no picture for.
// ---- Morphs: how one of a scene's own pictures looks, applied while the scene is drawn (nothing is copied, and it
// works with zoom and pan): brighten or darken, soften (blur), colour (saturation), contrast, black & white, a tint
// in a colour, dark edges (vignette, the place only), flip, and the focus point (which part of the place stays in the
// frame). Kept in the scene's images as morphs {"place" | "characters.<n>" | "things.<n>": {…}}.
const MORPH_FIELDS = {   // key: [min, max, default, label, place only]
  brightness: [-80, 80, 0, "Brighten / darken"], blur: [0, 20, 0, "Soften"], saturation: [-100, 100, 0, "Colour"], contrast: [-60, 60, 0, "Contrast"],
  grayscale: [0, 100, 0, "Black & white"], tint_amount: [0, 100, 0, "Tint"], vignette: [0, 100, 0, "Dark edges", true], focus_x: [0, 100, 50, "Focus across", true], focus_y: [0, 100, 50, "Focus up / down", true] };
const MORPH_PRESETS = { none: ["None", {}], readable: ["Readable background", { brightness: -35, blur: 3 }], calm: ["Calm", { saturation: -40, contrast: -10, brightness: -8 }],
  pop: ["Pop", { saturation: 35, contrast: 18 }], tinted: ["Tinted", { tint: "#4a6cf7", tint_amount: 35, grayscale: 30 }], bw: ["Black & white", { grayscale: 100, contrast: 10 }] };
const morphOn = (m) => !!m && Object.entries(m).some(([k, v]) => k === "flip" ? v === true : MORPH_FIELDS[k] ? Number(v) !== MORPH_FIELDS[k][2] : false);
const hueOf = (hex) => { const n = parseInt(String(hex || "#4a6cf7").slice(1), 16), r = (n >> 16) / 255, g = ((n >> 8) & 255) / 255, b = (n & 255) / 255, mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
  if (!d) return 0; const h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; return Math.round(h * 60 + 360) % 360; };
// Its CSS filter. tintAsFilter: the tint made with filters (a character or thing: it keeps its outline); the place has
// a coloured layer on top instead (morphLayers).
function morphFilter(m, tintAsFilter = true) {
  if (!morphOn(m)) return "";
  const f = [], v = (k) => Number(m[k]) || 0;
  if (v("brightness")) f.push(`brightness(${(1 + v("brightness") / 100).toFixed(2)})`);
  if (v("contrast")) f.push(`contrast(${(1 + v("contrast") / 100).toFixed(2)})`);
  if (v("saturation")) f.push(`saturate(${Math.max(0, 1 + v("saturation") / 100).toFixed(2)})`);
  if (v("grayscale")) f.push(`grayscale(${v("grayscale")}%)`);
  if (tintAsFilter && v("tint_amount")) { const a = v("tint_amount") / 100; f.push(`sepia(${a.toFixed(2)}) saturate(${(1 + a).toFixed(2)}) hue-rotate(${hueOf(m.tint) - 38}deg)`); }
  if (v("blur")) f.push(`blur(${(v("blur") / 6).toFixed(2)}cqh)`);
  return f.join(" ");
}
// The place's tint and dark edges, as layers over it.
function morphLayers(m) {
  if (!morphOn(m)) return "";
  const a = Number(m.tint_amount) || 0, vg = Number(m.vignette) || 0;
  return (a ? `<div class="mo" style="background:${esc(m.tint || "#4a6cf7")};opacity:${(a / 100).toFixed(2)};mix-blend-mode:color"></div>` : "")
    + (vg ? `<div class="mo" style="background:radial-gradient(ellipse at center, transparent ${Math.round(70 - vg * 0.35)}%, rgba(0,0,0,${(0.25 + vg / 140).toFixed(2)}) 100%)"></div>` : "");
}
// A few words for what a morph does, for its badge (or its preset's name).
function morphBadge(m) {
  if (!morphOn(m)) return "";
  if (m.preset && MORPH_PRESETS[m.preset] && m.preset !== "none") return MORPH_PRESETS[m.preset][0].toLowerCase();
  const v = (k) => Number(m[k]) || 0, w = [];
  if (v("brightness") < 0) w.push("darkened"); if (v("brightness") > 0) w.push("brightened"); if (v("blur")) w.push("soft");
  if (v("grayscale") >= 80) w.push("black & white"); else if (v("saturation") < 0) w.push("calmer"); else if (v("saturation") > 0) w.push("vivid");
  if (v("contrast")) w.push(v("contrast") > 0 ? "more contrast" : "less contrast"); if (v("tint_amount")) w.push("tinted"); if (v("vignette")) w.push("dark edges");
  if (m.flip) w.push("flipped"); if (m.focus_x != null && (v("focus_x") !== 50 || v("focus_y") !== 50) && (m.focus_y != null || m.focus_x != null)) w.push("focus moved");
  return w.slice(0, 3).join(" · ");
}
// The scenes around one (left-out ones skipped), and where a background kept from the scene before comes from.
const sceneAt = (r, c, step) => { const l = r.clips || []; let i = l.findIndex((x) => x.id === c.id) + step; while (i >= 0 && i < l.length && l[i].edit?.skip) i += step; return i >= 0 && i < l.length ? l[i] : null; };
function bgClipOf(r, c) {   // BG → Same as the scene before: its picture or video, look and motion (followed back through a chain)
  let x = c, n = 0;
  while (x?.bg?.same && n++ < 60) x = sceneAt(r, x, -1);
  return x;
}
const sceneSecs = (c) => { const words = String(c.narration || "").split(/\s+/).filter(Boolean).length;
  return Number(c.length) || (c.voice?.duration ? Math.round((c.voice.duration + 0.8) * 10) / 10 : words ? Math.min(60, Math.max(3, Math.round((words / 2.5 + 1.2) * 10) / 10)) : 5); };
function sceneParts(r, c, settingsNow = null) {
  const t = tplOf(c.template_effective);
  if (!t) return null;
  const ov = c.overrides || {};
  const slots = { ...t.slots, ...ov };
  const settings = settingsNow || Object.fromEntries(TPL_SLOTS.map((k) => [k, { ...(ov[k] ? {} : t.settings?.[k] || {}), ...(c.template_settings?.[k] || {}) }]));
  const all = [...(reelProject(r)?.images || []), ...(r.images || [])];
  const refs = (c.image_refs || []).map((id) => all.find((x) => x.id === id)).filter(Boolean);
  const bc = c.bg?.same ? bgClipOf(r, c) || c : c, bown = bc.images || {}, bbg = bc.bg?.same ? {} : bc.bg || {};   // where its background comes from
  const own = c.images || {}, img = (id) => picOf(r, id), imgUrl = (id) => { const p = img(id); if (p?.url && p.image?.moves) URL_MOVES[p.url] = p.image.moves; return p?.url || ""; };   // a card (or an older Catalog id); its Movements by its address
  const gen = (id) => !!img(id)?.card?.gen;   // a card generated at Compile (first): not missing
  const places = bown.place ? [{ name: img(bown.place)?.name || "its place", url: imgUrl(bown.place), gen: gen(bown.place) }] : bc !== c ? [] : refs.filter((x) => x.kind === "place").map((x) => ({ name: x.name, url: storyPic(x) }));
  const people = (own.characters || []).length ? own.characters.map((id) => ({ name: img(id)?.name || "a character", url: imgUrl(id), gen: gen(id) }))
    : refs.filter((x) => x.kind === "character").map((x) => ({ name: x.name, url: storyPic(x) }));
  const ownThings = (own.things || []).map((id, k) => ({ u: imgUrl(id), m: own.morphs?.[`things.${k}`] })).filter((x) => x.u);
  const things = ownThings.length ? ownThings.map((x) => x.u) : refs.filter((x) => x.kind === "thing").map(storyPic).filter(Boolean).slice(0, 3);
  const bgv = vidRefOf(r, bbg.video)?.video, bgVideo = bgv ? { url: vidUrl(bgv) + (bbg.start ? `#t=${+Number(bbg.start).toFixed(2)}` : "") } : null;   // its BG tab: a video, or motion over the picture
  const morphs = { place: bown.place || bgVideo ? bown.morphs?.place : null, chars: (own.characters || []).length ? own.characters.map((_, k) => own.morphs?.[`characters.${k}`] || null) : [], things: ownThings.map((x) => x.m || null) };
  const duration = sceneSecs(c);
  let keepBgIn = 0;   // kept from the scene before: its background's movement goes on from where those scenes left it
  if (bc !== c) for (let x = sceneAt(r, c, -1), n = 0; x && n < 60; x = x.id === bc.id ? null : sceneAt(r, x, -1), n++) keepBgIn += sceneSecs(x);
  const nx = sceneAt(r, c, 1), keepBgOut = !!nx?.bg?.same;   // the next scene keeps this background: the transition leaves it in place
  const need = !ov.layout && Number.isFinite(t.needs?.characters) ? t.needs.characters : blockOf(slots.layout)?.needs?.characters ?? 0;   // the template's What it needs (the owner may set it)
  const missing = [...(!bgVideo && !(bbg.video && vidRefOf(r, bbg.video)?.card?.gen) && places.length && !places.some((x) => x.url || x.gen) ? [`a picture of ${places[0].name}`] : []), ...people.slice(0, need).filter((x) => !x.url && !x.gen).map((x) => `a picture of ${x.name}`)];
  return { slots, settings, duration, missing,
    content: { subtitles: r.setup?.subtitles !== false, place: places.map((x) => x.url).find(Boolean) || "", ...(bgVideo ? { bgVideo } : bbg.motion ? { motion: bbg.motion } : {}), ...(keepBgIn ? { keepBgIn } : {}), ...(keepBgOut ? { keepBgOut } : {}), chars: people.slice(0, need).map((x) => x.url).filter(Boolean), things, morphs, ownThings: (own.things || []).length ? things.length : 0, thingSizes: own.thing_sizes || [], text: c.on_screen_text || "", narration: c.narration || "",
      ...(c.voice?.words?.length ? { words: c.voice.words.map((w) => ({ ...w, start: w.start + 0.15, end: w.end + 0.15 })) } : {}) } };
}
// ---- Expressive voices (Voice made → Expressive: new projects start with it; older ones only if chosen). The project's emotion table: each emotion's
// speed (× normal; sent to the voice model), pitch (semitones), volume (dB), reverb (0–1) and pause after a line (s),
// applied by the studio after the model speaks. Starts as the studio's table (S.voice_emotions); changes are the project's.
const EMO_COLS = [["speed", "Speed ×", 0.5, 2, 0.01], ["pitch", "Pitch (semitones)", -6, 6, 0.5], ["volume", "Volume (dB)", -12, 12, 0.5], ["reverb", "Reverb", 0, 1, 0.05], ["pause", "Pause after (s)", 0, 3, 0.05]];
const EMO_EDITED = new Set();
const emotionsOf = (p) => ({ ...(S.voice_emotions || {}), ...(p?.emotions || {}) });
function emotionTable(p) {
  const t = emotionsOf(p), own = Object.keys(p?.emotions || {}).length;
  return `<details class="clip-prompt emo-box"><summary>Emotion table <span class="ep-hint">for expressive voices${own ? " · changed for this project" : ""}</span> ${help("Used only when the voice is made Expressive. Each line of a scene's narration is spoken with an emotion: its speed goes to the voice model, then the studio sets its pitch, volume and reverb and the pause after it. Scenes and lines pick an emotion and an intensity (0 to 1, how strongly). Change any number, add your own emotions, or go back to the studio's table.")}</summary>
    <div class="emo-wrap"><table class="emo"><thead><tr><th>Emotion</th>${EMO_COLS.map(([, l]) => `<th>${l}</th>`).join("")}<th></th></tr></thead><tbody>
    ${Object.entries(t).map(([name, r]) => emoRow(name, r)).join("")}</tbody></table></div>
    <div class="row" style="gap:6px;margin-top:6px"><button type="button" class="ghost small emo-add">＋ Emotion</button>${own ? `<button type="button" class="ghost small emo-reset">↺ The studio's table</button>` : ""}</div></details>`;
}
const emoRow = (name, r = {}) => `<tr><td><input class="emo-name" value="${esc(name)}" maxlength="30" placeholder="e.g. hopeful"></td>${EMO_COLS.map(([k, , lo, hi, st]) => `<td><input type="number" class="emo-v" data-k="${k}" min="${lo}" max="${hi}" step="${st}" value="${r[k] ?? (k === "speed" ? 1 : 0)}"></td>`).join("")}<td><button type="button" class="mini-btn emo-del" aria-label="Remove this emotion">${ICON.cross}</button></td></tr>`;
function readEmotions(root) {
  const out = {};
  $$(".emo tbody tr", root).forEach((tr) => { const n = $(".emo-name", tr).value.trim().toLowerCase(); if (!n) return; out[n] = Object.fromEntries($$(".emo-v", tr).map((f) => [f.dataset.k, Number(f.value)])); });
  return out;
}
function wireEmotionTable(root, p, dirty) {
  const box = $(".emo-box", root);
  if (!box) return;
  const edited = () => { EMO_EDITED.add(p.id); dirty(); };
  box.addEventListener("input", edited);
  box.addEventListener("click", (e) => {
    if (e.target.closest(".emo-del")) { e.target.closest("tr").remove(); edited(); }
    if (e.target.closest(".emo-add")) { $(".emo tbody", box).insertAdjacentHTML("beforeend", emoRow("", {})); edited(); }
    if (e.target.closest(".emo-reset")) { $(".emo tbody", box).innerHTML = Object.entries(S.voice_emotions || {}).map(([n, r]) => emoRow(n, r)).join(""); EMO_EDITED.add(p.id); $$(".emo tbody tr", box).forEach(() => {}); dirty(); }
  });
}
// A scene's voice: made on this Mac by a voice model (POST …/voice), plain or expressive. Expressive scenes have an
// emotion, intensity, speed and pause after, and may be written as lines: "(excited 0.8) Text [pause 0.6] more text".
const LINE_RE = /^\(\s*([a-z][a-z0-9 _-]*?)(?:\s+([0-9]*\.?[0-9]+))?\s*\)\s*(.*)$/i;
const linesText = (lines) => (lines || []).map((l) => `${l.emotion ? `(${l.emotion}${l.intensity != null ? " " + l.intensity : ""}) ` : ""}${l.text}${l.pause_after != null ? ` [pause ${l.pause_after}]` : ""}`).join("\n");
function readLines(t) {
  return t.split("\n").map((x) => x.trim()).filter(Boolean).map((x) => {
    const m = LINE_RE.exec(x), line = m ? { text: m[3], emotion: m[1].toLowerCase(), ...(m[2] ? { intensity: Math.min(1, Number(m[2])) } : {}) } : { text: x };
    const end = /\[\s*pause\s+([0-9]*\.?[0-9]+)\s*s?\s*]\s*$/i.exec(line.text);   // a pause at the very end is the line's pause after
    if (end) { line.text = line.text.slice(0, end.index).trim(); line.pause_after = Math.min(5, Number(end[1])); }
    return line;
  }).filter((l) => l.text);
}
function voiceBox(r, c) {
  const style = (c.voice_style_effective || r.setup?.voice_style || "plain"), exp = style === "expressive";
  const v = c.voice, models = (S.local_models || []).filter((x) => x.role === "voice"), emos = Object.keys(emotionsOf(projectOf(r.project_id)));
  if (!models.length && !v) return "";
  return `<details class="pd-sec vo-box" id="cs-voice"><summary>Voice${v ? ` <span class="ep-hint">${esc(String(v.duration))} s · ${v.style === "expressive" ? `expressive, ${v.lines} line${v.lines === 1 ? "" : "s"}` : "plain"}${v.words ? ` · ${v.words.length} words timed` : ""}</span>` : ` <span class="ep-hint">not made yet</span>`} ${help("Speaks this scene's narration with a voice model on this Mac (Connections → Audio → Locally hosted) and keeps it in Catalog → Audios under its video. With a word-timing model too, the talking character's mouth follows the words. Plain reads the narration in one go; Expressive (new projects start with it; Voice made, in the project's Voice & style or this video's Setup → Voice) speaks it line by line with emotions and pauses.")}</summary>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap">${v ? `<button type="button" class="small vo-play" data-tip="Listen">▶</button><span class="muted" style="font-size:12px">${esc(models.find((x) => x.id === v.model)?.name || v.model)}${v.voice ? ` · ${esc(v.voice)}` : ""} · ${esc(String(v.made || "").slice(0, 16).replace("T", " "))}</span>` : ""}
      <span class="grow"></span><span class="muted" style="font-size:12px">${exp ? "Expressive" : "Plain"} (Setup → Voice)</span>
      <button type="button" class="small vo-make" ${models.length ? "" : "disabled data-tip=\"Add a voice model in Connections → Audio → Locally hosted\""}>${v ? "🎙 Make it again" : "🎙 Make the voice"}</button></div>
    ${exp ? `<div class="ss-grid" style="margin-top:8px">
      <label>Emotion</label><select data-sc="emotion"><option value="">neutral</option>${emos.filter((e) => e !== "neutral").map((e) => `<option ${c.emotion === e ? "selected" : ""}>${esc(e)}</option>`).join("")}</select>
      <label>Intensity</label><span class="row" style="gap:6px"><input type="range" data-sc="intensity" min="0" max="1" step="0.1" value="${c.intensity ?? 1}"><span class="muted vo-int">${c.intensity ?? 1}</span></span>
      <label>Speed</label><span class="row" style="gap:6px"><input type="number" data-sc="speed" min="0.5" max="2" step="0.05" value="${c.speed ?? ""}" placeholder="1" style="width:80px"><span class="muted" style="font-size:12px">× (empty = normal)</span></span>
      <label>Pause after</label><span class="row" style="gap:6px"><input type="number" data-sc="pause_after" min="0" max="5" step="0.1" value="${c.pause_after ?? ""}" placeholder="0" style="width:80px"><span class="muted" style="font-size:12px">seconds after the scene's last line</span></span>
      <label>Lines</label><div><textarea class="vo-lines" rows="4" placeholder="Empty = the narration, one line per sentence. Or one line each, like:\n(excited 0.8) Banana थोड़ा सा radioactive होता है! [pause 0.6]\n(calm) लेकिन डरने की कोई बात नहीं।">${esc(linesText(c.lines))}</textarea>
        <div class="muted" style="font-size:12px">Each line: optional <code>(emotion intensity)</code>, the words, and <code>[pause 0.6]</code> anywhere for a pause. Emotions: ${emos.map(esc).join(", ")}.</div></div>
    </div>` : ""}</details>`;
}
// Pictures in this scene: its place, characters and things, picked from your images (Catalog → Images), for this scene
// only (cards of the video and its project). Their descriptions also go into the prompt copied for a video site.
const SP_MORE = {};   // clip id → how many thing slots its Images tab shows (＋ Thing adds one; not saved)
// One picture's morph: a live preview, the quick presets, a slider for each setting (dark edges and the focus point
// for the place only), a tint colour, flip, Reset and Save. Closed until its ◐ is pressed (MORPH_OPEN).
const MORPH_OPEN = new Set();
// The preview's CSS: the same filters the scene uses (the tint made with filters here too), and the flip.
const morphThumbCss = (m) => { const f = morphFilter(m, true).replace(/blur\(([\d.]+)cqh\)/, (_, v) => `blur(${(v * 0.6).toFixed(1)}px)`); return `${f ? `filter:${f};` : ""}${m?.flip ? "transform:scaleX(-1);" : ""}`; };
function morphEditor(key, im, m0) {
  const m = { ...(m0 || {}) }, place = key === "place", val = (k) => m[k] ?? MORPH_FIELDS[k][2];
  const row = (k) => { const [lo, hi, , label] = MORPH_FIELDS[k]; return `<label class="mp-l">${label}</label><span class="row" style="gap:8px"><input type="range" data-mf="${k}" min="${lo}" max="${hi}" step="1" value="${val(k)}" style="flex:1"><span class="mp-v" data-mv="${k}">${val(k)}</span></span>`; };
  return `<div class="mp" data-mkey="${esc(key)}">
    <div class="mp-prev ${place ? "wide" : ""}"><div class="mp-img" style="background:url('/${esc(im.url)}') ${val("focus_x")}% ${val("focus_y")}%/${place ? "cover" : "contain"} no-repeat"></div><div class="mp-layers"></div></div>
    <div class="mp-body">
      <div class="mp-presets">${Object.entries(MORPH_PRESETS).map(([k, [l]]) => `<button type="button" class="tog small" data-mp="${k}" aria-pressed="${(m.preset || (morphOn(m) ? "" : "none")) === k}">${esc(l)}</button>`).join("")}</div>
      <div class="ss-grid mp-grid">${["brightness", "blur", "saturation", "contrast", "grayscale"].map(row).join("")}
        <label class="mp-l">Tint colour</label><span class="row" style="gap:8px"><input type="color" data-mf="tint" value="${esc(m.tint || "#4a6cf7")}"><input type="range" data-mf="tint_amount" min="0" max="100" step="1" value="${val("tint_amount")}" style="flex:1" aria-label="How much tint"><span class="mp-v" data-mv="tint_amount">${val("tint_amount")}</span></span>
        ${place ? ["vignette", "focus_x", "focus_y"].map(row).join("") : ""}
        <label class="mp-l">Flip</label><label class="check" style="margin:0"><input type="checkbox" data-mf="flip" ${m.flip ? "checked" : ""}> Mirror it left to right</label></div>
      <div class="row" style="gap:8px;margin-top:8px;justify-content:flex-end"><button type="button" class="ghost small mp-reset">Reset</button><button type="button" class="small mp-save" disabled>Save</button></div>
    </div></div>`;
}
// Wires the open morph panels of a scene: the preview follows every change; Save keeps it on the scene.
function wireMorphs(el, r, c, i, base) {
  $$(".mp", el).forEach((box) => {
    const key = box.dataset.mkey, was = JSON.stringify((c.images?.morphs || {})[key] || {});
    let m = { ...((c.images?.morphs || {})[key] || {}) };
    const draw = () => {
      const pic = $(".mp-img", box);
      pic.style.filter = morphFilter(m, true).replace(/blur\(([\d.]+)cqh\)/, (_, v) => `blur(${(v * 1.6).toFixed(1)}px)`) || "none";
      pic.style.transform = m.flip ? "scaleX(-1)" : "none";
      if (key === "place") $(".mp-img", box).style.backgroundPosition = `${m.focus_x ?? 50}% ${m.focus_y ?? 50}%`;
      $(".mp-layers", box).innerHTML = key === "place" ? morphLayers({ ...m, tint_amount: 0 }) : "";
      $$("[data-mf]", box).forEach((f) => { const k = f.dataset.mf; if (f.type === "checkbox") f.checked = !!m.flip; else if (k === "tint") f.value = m.tint || "#4a6cf7"; else f.value = m[k] ?? MORPH_FIELDS[k][2]; });
      $$("[data-mv]", box).forEach((x) => { x.textContent = m[x.dataset.mv] ?? MORPH_FIELDS[x.dataset.mv][2]; });
      $$("[data-mp]", box).forEach((b) => b.setAttribute("aria-pressed", String((m.preset || (morphOn(m) ? "" : "none")) === b.dataset.mp)));
      $(".mp-save", box).disabled = JSON.stringify(clean()) === was;
    };
    const clean = () => Object.fromEntries(Object.entries(m).filter(([k, v]) => k === "preset" ? v && v !== "none" : k === "flip" ? v === true : k === "tint" ? Number(m.tint_amount) > 0 : MORPH_FIELDS[k] ? Number(v) !== MORPH_FIELDS[k][2] : false));
    box.addEventListener("input", (e) => {
      const f = e.target.closest("[data-mf]");
      if (!f) return;
      const k = f.dataset.mf;
      m[k] = f.type === "checkbox" ? f.checked : k === "tint" ? f.value : Number(f.value);
      if (k === "tint" && !Number(m.tint_amount)) m.tint_amount = 35;
      delete m.preset;
      draw();
    });
    $$("[data-mp]", box).forEach((b) => b.onclick = () => { m = { ...(b.dataset.mp === "none" ? {} : { ...MORPH_PRESETS[b.dataset.mp][1], preset: b.dataset.mp }), ...(m.flip ? { flip: true } : {}), ...(key === "place" && m.focus_x != null ? { focus_x: m.focus_x, focus_y: m.focus_y } : {}) }; draw(); });
    $(".mp-reset", box).onclick = () => { m = {}; draw(); };
    $(".mp-save", box).onclick = () => {
      const own = c.images || {}, morphs = { ...(own.morphs || {}) }, now = clean();
      if (Object.keys(now).length) morphs[key] = now; else delete morphs[key];
      editStep(`Changed how a picture looks in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: { ...own, morphs } }, { images: own }, pagePath(), false)
        .then(() => toast("Saved: the scene is made with it next time (Compile makes changed scenes again)")).catch(() => {});
    };
    draw();
  });
}
function scenePictures(r, c) {
  const t = tplOf(c.template_effective), own = c.images || {};
  const baseSlots = t && blockOf({ ...t.slots, ...(c.overrides || {}) }.things)?.motion === "spread" ? 5 : 3;   // Spread evenly starts with 5
  const thingSlots = Math.min(10, Math.max(baseSlots, (own.things || []).length, SP_MORE[c.id] || 0));   // ＋ adds a slot (at most 10; more than the block shows are spread out)
  const need = t ? (blockOf({ ...t.slots, ...(c.overrides || {}) }.layout)?.needs?.characters ?? 0) : 1;
  const img = (id) => { const p = picOf(r, id); return p && { name: p.name, url: (p.url || "").replace(/^\//, ""), rig: p.image?.rig, card: p.card }; };   // a card (or an older Catalog id)
  const mkey = (part, i) => part === "place" ? "place" : `${part}.${i}`;
  const pick = (part, kind, id, i = 0) => { const m = (own.morphs || {})[mkey(part, i)], badge = img(id) ? morphBadge(m) : "";
    return `<button type="button" class="sp-pick" data-pic="${part}" data-i="${i}" data-kind="${kind}" data-val="${esc(id || "")}" data-tip="Choose from your images">
      <span class="sp-thumb">${img(id)?.url ? `<img src="/${esc(img(id).url)}" alt="" style="${esc(morphThumbCss(m))}">` : img(id) ? storyIcon(img(id).card || { kind }) : "—"}</span><span class="sp-name">${img(id) ? `${img(id).rig ? "🦴 " : ""}${esc(img(id).name)}${badge ? `<span class="sp-badge">${esc(badge)}</span>` : ""}` : "None"}</span><span class="muted">▾</span></button>`; };
  const morphBtn = (part, id, i = 0) => img(id)?.url ? `<button type="button" class="ghost small icon-only sp-morph ${morphOn((own.morphs || {})[mkey(part, i)]) ? "on" : ""}" data-mk="${mkey(part, i)}" aria-expanded="${MORPH_OPEN.has(`${c.id}:${mkey(part, i)}`)}" data-tip="Morph: darken, soften, tint, flip… (this scene only)" aria-label="Morph this picture">◐</button>` : "";
  const morphPanel = (part, id, i = 0) => img(id)?.url && MORPH_OPEN.has(`${c.id}:${mkey(part, i)}`) ? `<div class="sp-mpanel">${morphEditor(mkey(part, i), img(id), (own.morphs || {})[mkey(part, i)])}</div>` : "";
  const n = ["characters", "things"].flatMap((k) => [own[k]].flat()).filter(Boolean).length + ((own.thing_sizes || []).some((v) => v !== 100) ? 1 : 0);
  const SIZES = [50, 75, 100, 125, 150, 175, 200];
  const size = (i) => { const v = Number((own.thing_sizes || [])[i]) || 100; return `<select class="sp-size" data-i="${i}" aria-label="Size of thing ${i + 1}" data-tip="Its size in this scene only: 100% = as the template says">${[...new Set([...SIZES, v])].sort((a, b) => a - b).map((k) => `<option value="${k}" ${k === v ? "selected" : ""}>${k}%</option>`).join("")}</select>`; };
  return `<details class="pd-sec sp-box" id="cs-pics"><summary>Images ${help("Pick this scene's characters and things from this video's and its project's cards (Components → Images, or the project's page): their descriptions also go into its prompt. A card can be picked before it has its picture: Compile generates it first (✨ on the card). A rigged SVG character talks, blinks and moves. Its background (place) is in the BG tab.")}</summary>
    <div class="muted" style="font-size:12px;margin-top:6px">From this video's and its project's images ${help("Only this video's and its project's images are offered. For more here, add them first: this video's Components → Images (＋ From your images), or the project's page → Images.")}</div>
    <div class="ss-grid" style="margin-top:6px">
      ${Array.from({ length: Math.max(need, (own.characters || []).length) }, (_, i) => `<label>👤 Character ${i + 1}${i === 0 ? " (speaks)" : ""}</label><span class="sp-row">${pick("characters", "character", (own.characters || [])[i], i)}${morphBtn("characters", (own.characters || [])[i], i)}</span>${morphPanel("characters", (own.characters || [])[i], i)}`).join("")}
      ${[...Array(thingSlots)].map((_, i) => `<label>◆ Thing ${i + 1}</label><span class="sp-thing sp-row">${pick("things", "thing", (own.things || [])[i], i)}${size(i)}${morphBtn("things", (own.things || [])[i], i)}${(own.things || [])[i] ? `<button type="button" class="ghost small icon-only sp-del" data-i="${i}" data-tip="Take this thing out of the scene" aria-label="Take thing ${i + 1} out">✕</button>` : ""}</span>${morphPanel("things", (own.things || [])[i], i)}`).join("")}
      ${thingSlots < 10 ? `<span></span><button type="button" class="ghost small sp-more" data-tip="Another thing in this scene (up to 10). More than its template shows are spread out over the free space, smaller, as best they fit; one that can't fit is left out." style="justify-self:start">＋ Thing</button>` : ""}
    </div>${need === 0 ? `<div class="muted" style="font-size:12px;margin-top:4px">Its template shows no characters.</div>` : ""}
    ${n ? `<button type="button" class="ghost small sp-clear" data-tip="Clear the characters and things chosen for this scene" style="margin-top:6px">✕ Clear pictures</button>` : ""}</details>`;
}
// Who makes this clip: an online site (copy its prompt and open the site), or this Mac (a local renderer, or the
// studio from a template, or a custom scene), where there's no site to paste into.
function clipMaker(c, site) {
  const m = c.maker_effective || "site";
  const s = m.startsWith("site:") ? siteOf(m.slice(5)) : m === "site" ? site : null;
  if (s && !s.local) return { site: s, here: false };
  return { site: s, here: true, by: s ? s.name : m === "custom" ? "a custom scene written by Claude" : "the studio, from its template" };
}
function clipInspector(r, c, i, projSite, scriptOnly) {
  const mk = clipMaker(c, projSite), site = mk.here ? null : mk.site;
  return `<div class="re-sec">
    <div class="row between"><h3 class="re-h"><span class="c-name" data-tip="Double-click to rename">${esc(clipLabel(c, i))}</span></h3>
      <span class="row" style="gap:4px"><button class="ghost small icon-only c-up" ${i ? "" : "disabled"} data-tip="Move earlier" aria-label="Move earlier">←</button><button class="ghost small icon-only c-down" ${i < r.clips.length - 1 ? "" : "disabled"} data-tip="Move later" aria-label="Move later">→</button>
        <span class="badge ${esc(c.status)}">${esc(c.status)}</span></span></div>
    <details class="pd-sec" id="cs-idea"><summary>${clippingView ? "Moment to cut" : "Idea"}<span class="ep-hint">${esc(c.prompt ? short(c.prompt, 40) : "empty")}</span></summary>
    <textarea class="c-prompt" rows="3" aria-label="${clippingView ? "Moment to cut" : "Idea"}">${esc(c.prompt)}</textarea>
    <textarea class="c-desc" rows="1" placeholder="Note for you (not sent to the site), e.g. hook shot" aria-label="Note for you">${esc(c.description || "")}</textarea>
    </details>
    <details class="pd-sec scene-more" id="cs-scene"><summary>Scene<span class="ep-hint">${sceneSummary(c) ? esc(sceneSummary(c)) : "narration, on-screen text, camera, length"}</span></summary>${sceneFields(c, r.setup || SS_DEFAULTS, [...(reelProject(r)?.templates || []), ...(r.templates || [])])}</details>
    ${sceneBg(r, c)}
    ${sceneTransition(r, c)}
    ${scenePictures(r, c)}
    ${voiceBox(r, c)}
    ${scriptOnly || mk.here ? "" : `<details class="pd-sec" id="cs-prompt"><summary>Prompt that's copied</summary><div class="full-prompt">${esc(c.full_prompt)}</div></details>`}
    <div class="row" style="margin-top:10px;gap:6px">
      ${scriptOnly ? "" : c.status === "waiting" ? `<button class="ghost small c-cancel">Stop waiting</button>`
        : mk.here ? ""
        : `<button class="small c-go" ${site ? "" : "disabled"}>Copy prompt &amp; open ${esc(site?.name || "site")}</button>`}
    </div>
    ${mk.here && !scriptOnly ? `<div class="muted c-make-note c-detail" style="font-size:12px;margin-top:4px">🖥 Made on this Mac by ${esc(mk.by)}${c.rendered ? ` · last made ${esc(fmtDate(c.rendered.at))} in ${secs(c.rendered.ms / 1000)} s` : ""}. Pictures and words come from the scene and its template; its voice (🎙 Voice) plays with it here and is mixed in at Build.${c.template_effective ? "" : " <b>Pick a template</b> (Scene → Template) to make it."}</div>` : ""}
    ${site && limitOf(site) && !scriptOnly ? `<div class="muted c-detail ${atLimit(site) ? "err" : ""}" style="font-size:12px;margin-top:4px">${esc(site.name)}: ${esc(limitText(site))}</div>` : ""}
    ${c.original ? `<div class="row c-detail" style="gap:6px;margin-top:6px">${sourceLine(c).replace("margin-top:6px", "margin-top:0")}${help("Its video as downloaded: user-data/" + c.original)}</div>` : ""}
    ${c.error ? `<div class="err">${esc(c.error)}</div>` : ""}
    ${c.status === "waiting" && waitedMinutes(c) >= LONG_WAIT_MIN ? `<div class="alert warn" style="margin-top:8px;font-size:12px">
      <b>Still waiting after ${waitedMinutes(c)} minutes.</b> If ${esc(site?.name || "the site")} asked you to sign in again, sign in there, generate and download the video,
      or add it with 📎. <b>Stop waiting</b> cancels.</div>` : ""}
  </div>
`;
}
// The picked clip's panel as tabs along its top: each of its sections (Idea, Scene, Pictures, Voice, Prompt that's
// copied) becomes a tab, plus Clip details (how it was made and where its video came from). RE.ctab = the one shown.
function clipTabs(html) {
  const t = document.createElement("template"); t.innerHTML = html;
  const sec = t.content.querySelector(".re-sec");
  const secs = sec ? [...sec.querySelectorAll(":scope > details.pd-sec[id^='cs-']")] : [];
  if (!secs.length) return html;
  const panes = secs.map((d) => {
    const sum = d.querySelector(":scope > summary"), helps = [...sum.querySelectorAll(".help-i")];
    sum.querySelectorAll(".ep-hint, .help-i").forEach((x) => x.remove());
    const pane = document.createElement("div");
    pane.className = "cs-pane " + [...d.classList].filter((k) => k !== "pd-sec").join(" "); pane.id = d.id;
    sum.remove();
    if (helps.length) { const h = document.createElement("div"); h.className = "cs-help"; helps.forEach((x) => h.append(x)); pane.append(h); }
    pane.append(...d.childNodes);
    d.replaceWith(pane);
    return [d.id, sum.textContent.replace(/\s+/g, " ").trim()];
  });
  const details = [...sec.querySelectorAll(":scope > .c-detail")];
  if (details.length) {
    const pane = document.createElement("div"); pane.className = "cs-pane"; pane.id = "cs-details";
    details.forEach((x) => pane.append(x));
    [...sec.querySelectorAll(":scope > .cs-pane")].pop().after(pane);
    panes.push(["cs-details", "Clip details"]);
  }
  if (!panes.some(([id]) => id === RE.ctab)) RE.ctab = panes[0][0];
  $$(".cs-pane", sec).forEach((x) => { x.hidden = x.id !== RE.ctab; });
  const nav = document.createElement("nav"); nav.className = "re-tabs cs-tabs"; nav.setAttribute("role", "tablist");
  nav.innerHTML = panes.map(([id, label]) => `<button type="button" role="tab" class="re-tab ${id === RE.ctab ? "on" : ""}" data-ctab="${id}" aria-selected="${id === RE.ctab}">${esc(label)}</button>`).join("");
  sec.firstElementChild.after(nav);
  return t.innerHTML;
}
// ---- Compile: the video joins the build queue (one video is built at a time, in the order asked, while you keep
// working), and the editor goes to the final video, which shows where it is: waiting in line (its place, with Cancel),
// then a progress bar with what it's doing, and under Details each step: every scene (being trimmed, cropped and
// watermarked, or done, or left out), the sound and finishing, and each other format. GET /reels/<id>/progress says.
const COMPILE = { rid: "", p: null, timer: 0, open: false };
const BUSY_BUILD = (st) => st === "queued" || st === "running" || st === "preparing";
// Before it joins the queue, Compile makes what's missing or out of date, on this Mac, for the scenes the studio makes
// (made "from a template"): a voice for a scene with words and no voice, or whose words changed since; then the scene,
// when it isn't made or what it's drawn from changed since (pictures, morphs, template, words, subtitles, length).
// It checks first and asks when something would be missing (no template, pictures missing, a scene from a site not
// downloaded yet). Its steps show on the final video and on the Compiling page.
// The cards a video needs that have no file yet (or whose generate settings changed), generated one by one, the
// studio waiting out a search site's "too many searches". onStep(n, total, card) before each; stops at the first that
// fails. Answers {done: [names], failed: {name, why} | null}. Project cards are read again after (the page's copy).
async function generateDue(rid, due, onStep = () => {}, stopped = () => false) {
  const out = { done: [], failed: null };
  const r = REELS_FULL[rid] || (S.reels || []).find((x) => x.id === rid);
  for (let n = 0; n < due.length; n++) {
    if (stopped()) break;
    const g = due[n], gp = g.owner === "project" ? `projects/${reelProject(r)?.id}` : `reels/${rid}`;
    onStep(n, due.length, g);
    let why = "";
    const d = await call("POST", `${gp}/${g.list}/${g.id}/generate`, {}).catch((e) => { why = e?.message || "it didn't work"; return null; });
    if (!d) { out.failed = { name: g.name, why, n }; break; }
    out.done.push(g.name);
  }
  if (out.done.length && due.some((g) => g.owner === "project")) await refresh(true).catch(() => {});
  return out;
}
async function compileVideo(r0) {
  const rid = r0.id;
  RE.sel = "final";
  COMPILE.stop = false;
  Object.assign(COMPILE, { rid, p: { state: "preparing", percent: 0, now: "Checking the scenes…", steps: [] } });
  render();
  const fresh = async () => { const x = await fetch(`/api/reels/${encodeURIComponent(rid)}`).then((y) => y.json()); keep(REELS_FULL, rid, x); return x; };
  let r = await fresh();
  const genDue = r.gen_due || [];   // cards it needs that have no file yet (or whose generate settings changed)
  if (genDue.length) {
    const gsteps = genDue.map((g) => ({ label: `Generate “${g.name}”`, state: "waiting", detail: `${g.owner === "project" ? "the project's" : "this video's"} ${g.list === "videos" ? "video" : "picture"}` }));
    const res = await generateDue(rid, genDue, (n) => {
      gsteps.forEach((x, m) => { if (x.state !== "failed") x.state = m < n ? "done" : m === n ? "now" : "waiting"; });
      COMPILE.p = { state: "preparing", percent: Math.round(n / (genDue.length + 1) * 30), now: `Generating “${genDue[n].name}” (${n + 1} of ${genDue.length})…`, steps: gsteps.map((x) => ({ ...x })) };
      const box = $("#compile-box"); if (box) box.outerHTML = compileBox(COMPILE.p);
      fetch(`/api/reels/${encodeURIComponent(rid)}/progress`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ state: "preparing", now: COMPILE.p.now, percent: COMPILE.p.percent, steps: COMPILE.p.steps }) }).catch(() => {});
    }, () => COMPILE.stop);
    if (COMPILE.stop) { await stopPreparing("cancelled"); return; }
    if (res.failed) { const g = gsteps[res.failed.n]; g.state = "failed"; g.detail = res.failed.why; COMPILE.p = { ...COMPILE.p, steps: gsteps.map((x) => ({ ...x })) }; await stopPreparing("failed", `Not compiled: generating “${res.failed.name}” failed: ${res.failed.why}`); return; }
    r = await fresh();
  }
  const site = siteOf(reelProject(r)?.site), canSpeak = (S.local_models || []).some((x) => x.role === "voice");
  const problems = [], plan = [];
  r.clips.forEach((c, i) => {
    if (c.edit?.skip) return;
    const label = clipLabel(c, i);
    if (!clipMaker(c, site).here) { if (!c.file) problems.push(`${label}: it's made on ${site?.name || "a video site"} and isn't downloaded yet, so it's left out.`); return; }
    const parts = sceneParts(r, c);
    if (!parts) { problems.push(`${label}: it has no template, so it can't be made${c.file ? ": its last video is used" : ", so it's left out"}.`); return; }
    if (parts.missing.length) problems.push(`${label}: ${parts.missing.join(", ")} ${parts.missing.length === 1 ? "is" : "are"} missing, so it's made without ${parts.missing.length === 1 ? "it" : "them"}.`);
    const voice = canSpeak && (String(c.narration || "").trim() || (c.lines || []).length) && (!c.voice || c.voice_stale);
    const scene = voice || !sceneCurrent(r, c);
    if (voice || scene) plan.push({ id: c.id, i, label, voice, scene, why: !c.file ? "not made yet" : voice && c.voice ? "its words changed" : !c.rendered?.sig ? "made before the studio kept what it was made from" : "it changed since it was made" });
  });
  if (problems.length && !(await compileAsk(problems))) { await stopPreparing("cancelled"); return; }
  const steps = [];
  plan.forEach((x) => { if (x.voice) steps.push({ label: `${x.label}: voice`, state: "waiting", detail: x.why }); if (x.scene) steps.push({ label: `${x.label}: scene`, state: "waiting", detail: x.why }); });
  steps.push({ label: "Join the scenes (in the build queue)", state: "waiting", detail: "voices, music and watermarks, then each other format" });
  const say = (k, now) => {
    steps.forEach((x, n) => { if (x.state === "failed") return; if (n < k) x.state = "done"; else if (n === k) x.state = "now"; });
    COMPILE.p = { state: "preparing", percent: Math.round(k / steps.length * 100), now, steps: steps.map((x) => ({ ...x })) };
    const box = $("#compile-box"); if (box) box.outerHTML = compileBox(COMPILE.p);
    fetch(`/api/reels/${encodeURIComponent(rid)}/progress`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ state: "preparing", now, percent: COMPILE.p.percent, steps }) }).catch(() => {});
  };
  let k = 0;
  const failed = [];
  for (const x of plan) {
    if (COMPILE.stop) { await stopPreparing("cancelled"); return; }
    if (x.voice) {
      say(k, `Making the voice of ${x.label} (${plan.indexOf(x) + 1} of ${plan.length})…`);
      const v = await call("POST", `reels/${rid}/clips/${x.id}/voice`, {}).catch(() => null);
      if (!v) { failed.push(`${x.label}: its voice`); steps[k].state = "failed"; }
      k++;
      r = await fresh();
    }
    if (COMPILE.stop) { await stopPreparing("cancelled"); return; }
    if (x.scene) {
      const c = r.clips.find((y) => y.id === x.id);
      if (c && sceneCurrent(r, c)) { k++; continue; }   // its new voice didn't change it after all
      say(k, `Rendering ${x.label} (${plan.indexOf(x) + 1} of ${plan.length})…`);
      const d = c && await renderScene(r, c, x.i);
      if (!d) { failed.push(`${x.label}: rendering`); steps[k].state = "failed"; }
      k++;
    }
  }
  if (failed.length) { COMPILE.p = { ...COMPILE.p, steps: steps.map((x) => ({ ...x })) }; await stopPreparing("failed", `Not compiled: ${failed.join("; ")} didn't work. Try that scene's ▶ Build this scene for the reason, then Compile again.`); return; }
  say(k, "Waiting for the new scenes to be read…");
  for (let w = 0; w < 90; w++) {   // a just-made scene is still being read for a moment
    r = await fresh();
    if (!r.clips.some((x) => x.rendering || x.status === "processing")) break;
    await new Promise((ok) => setTimeout(ok, 1500));
  }
  COMPILE.p = { state: "queued", percent: 0, now: "Joining the build queue…", steps: [] };
  render();
  const q = await call("POST", `reels/${rid}/build`).catch(() => null);
  if (!q) { await watchBuild(rid, true); return; }   // refused at once: its progress says why
  toast(q.already ? `Already in the build queue (${ordinal(q.position)})` : q.position > 1 ? `In the build queue: ${ordinal(q.position)} in line` : "Compiling");
  watchBuild(rid);
  buildsPoll();
}
// Stops a Compile while it's getting ready (cancelled, or a step failed): the studio and the page say so.
async function stopPreparing(state, error = "") {
  const rid = COMPILE.rid;
  COMPILE.p = { ...(COMPILE.p || {}), state, now: state === "cancelled" ? "Cancelled: the scenes made so far are kept" : error, error: error || undefined };
  await fetch(`/api/reels/${encodeURIComponent(rid)}/progress`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ state, error, steps: COMPILE.p?.steps || [] }) }).catch(() => {});
  if (state === "failed") errorBox(error);
  render(); buildsPoll();
}
// Asks before compiling when something would be missing; resolves true to go on.
function compileAsk(problems) {
  return new Promise((done) => {
    let go = false;
    modal(`<h2>Compile with something missing?</h2><div class="muted">Before compiling, the studio checked every scene:</div>
      <ul class="cp-problems">${problems.map((x) => `<li>${esc(x)}</li>`).join("")}</ul>
      <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="cp-go">Compile anyway</button></div>`, () => {});
    const m = $("#modal");
    $("#modal-body").dataset.nodirty = "1";
    $(".cp-go", m).onclick = () => { go = true; m.close(); };
    m.addEventListener("close", () => done(go), { once: true });
  });
}
const ordinal = (n) => `${n}${n % 100 >= 11 && n % 100 <= 13 ? "th" : ({ 1: "st", 2: "nd", 3: "rd" })[n % 10] || "th"}`;
// Follows a video's build until it's done, failed or cancelled, drawing its progress on the final video.
async function watchBuild(rid, once = false) {
  clearInterval(COMPILE.timer);
  COMPILE.rid = rid;
  const draw = () => { const box = $("#compile-box"); if (box) { box.outerHTML = compileBox(COMPILE.p); wireCompileBox(); } else if (RE.reel === rid && RE.sel === "final") render(); };
  const poll = async () => {
    const p = await fetch(`/api/reels/${encodeURIComponent(rid)}/progress`).then((x) => x.json()).catch(() => null);
    if (!p || COMPILE.rid !== rid) return;
    if (p.state === "idle") { clearInterval(COMPILE.timer); return; }
    const was = COMPILE.p?.state;
    COMPILE.p = p; draw();
    if (!BUSY_BUILD(p.state)) {
      clearInterval(COMPILE.timer);
      if (BUSY_BUILD(was)) { if (p.state === "failed") errorBox(`The video wasn't compiled: ${p.error || "its progress says where it stopped"}`); else toast(p.state === "done" ? (p.stale ? "Compiled, but the video changed meanwhile: compile again for the changes" : "The video is compiled") : "Cancelled: the video is as it was"); }
      if (BUSY_BUILD(was) || once) { refresh(true); render(); }
    }
  };
  await poll();
  if (!once && BUSY_BUILD(COMPILE.p?.state)) COMPILE.timer = setInterval(poll, 700);
}
function compileBox(p) {
  const steps = p.steps || [], icon = { done: "✓", now: "…", waiting: "○", "left out": "–", failed: "✕" };
  const doneN = steps.filter((x) => x.state === "done").length, all = steps.filter((x) => x.state !== "left out").length;
  const title = { preparing: "Getting ready: making scenes", queued: "Waiting in the build queue", running: "Compiling", failed: "Compiling stopped", cancelled: "Cancelled", done: "Compiled" }[p.state] || "Compiled";
  return `<div class="re-sec cp-box" id="compile-box"><div class="row between"><h3 class="re-h">${title}${p.state === "queued" && p.position ? ` <span class="badge waiting">${ordinal(p.position)} in line</span>` : ""}</h3>
      <span class="row" style="gap:8px"><span class="muted">${["queued", "cancelled"].includes(p.state) ? "" : `${Math.round(p.percent || 0)}%`}</span>${BUSY_BUILD(p.state) ? `<button type="button" class="ghost small cp-cancel" data-tip="${p.state === "preparing" ? "Stop after the voice or scene being made now (what's made is kept)" : p.state === "queued" ? "Take it out of the build queue" : "Stop building: the video stays as it was"}">Cancel</button>` : ""}</span></div>
    <div class="cp-bar ${p.state}" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(p.percent || 0)}"><i style="width:${Math.max(2, Math.min(100, p.percent || 0))}%"></i></div>
    <div class="${p.state === "failed" ? "err" : "muted"} cp-now" style="font-size:12px;margin-top:6px">${esc(p.error || p.now || "")}${all ? ` · ${doneN} of ${all} steps done` : ""}</div>
    ${steps.length ? `<details class="cp-details" ${COMPILE.open ? "open" : ""}><summary>Details</summary><ol class="cp-steps">${steps.map((x) => `<li class="cp-${esc(x.state.replace(" ", "-"))}"><span class="cp-ic">${icon[x.state] || "○"}</span><span><b>${esc(x.label)}</b>${x.detail ? `<span class="muted"> · ${esc(x.state === "left out" ? x.detail : x.state === "done" ? "done" : x.detail)}</span>` : ""}</span></li>`).join("")}</ol></details>` : ""}</div>`;
}
function wireCompileBox() {
  const d = $("#compile-box .cp-details");
  if (d) d.addEventListener("toggle", () => { COMPILE.open = d.open; });
}
// Cancel on the final video's progress (however the box was drawn)
document.addEventListener("click", async (e) => {
  const b = e.target.closest("#compile-box .cp-cancel");
  if (!b) return;
  b.disabled = true; b.textContent = "Cancelling…";
  if (COMPILE.p?.state === "preparing") { COMPILE.stop = true; return; }   // stops after the voice or scene being made
  await call("DELETE", `builds/${COMPILE.rid}`).catch(() => null);
  buildsPoll();
});

// ---- The build queue in the top bar: ⏳ with how many are building and waiting, shown only while there are some;
// a click lists them (each with its place, how far it is, a link to it and Cancel).
const BUILDS = { jobs: [], timer: 0 };
async function buildsPoll() {
  const d = await fetch("/api/builds").then((x) => x.json()).catch(() => null);
  if (!d) return;
  BUILDS.jobs = d.jobs || [];
  BUILDS.failed = d.failed || [];
  const b = $("#btn-builds"), n = BUILDS.jobs.length, building = BUILDS.jobs.filter((j) => j.state === "building" || j.state === "preparing").length;
  b.hidden = !n;
  $(".builds-n", b).textContent = n ? `${building ? `Building ${building}` : ""}${building && n - building ? " · " : ""}${n - building ? `${n - building} waiting` : ""}` : "";
  clearTimeout(BUILDS.timer);
  BUILDS.timer = setTimeout(buildsPoll, n || view.page === "compiling" ? 1500 : 8000);
  if ($("#modal").open && $("#modal-body .bq-list")) $("#modal-body .bq-list").outerHTML = buildsList();
  if (view.page === "compiling" && $("#main .cq-list")) {
    $("#main .cq-list").innerHTML = COMPILING_TAB === "failed" ? failedList() : compilingList();
    $$("#main [data-cqtab] .pt-n").forEach((n) => { n.textContent = n.parentElement.dataset.cqtab === "failed" ? (BUILDS.failed || []).length : BUILDS.jobs.length; });
  }
}
function buildsList() {
  const title = (id) => S.reels.find((x) => x.id === id)?.title || id, proj = (id) => S.reels.find((x) => x.id === id)?.project;
  return `<div class="bq-list">${BUILDS.jobs.length ? BUILDS.jobs.map((j) => `<div class="bq-job"><span class="badge ${j.state === "building" ? "ready" : "waiting"}">${j.state === "building" ? `building ${Math.round(j.percent || 0)}%` : `${ordinal(j.position)} in line`}</span>
      <a href="/${esc(proj(j.video) || "")}/${esc(j.video)}" class="grow">${esc(title(j.video))}</a>${j.state === "building" && j.now ? `<span class="muted" style="font-size:12px">${esc(j.now)}</span>` : ""}
      <button type="button" class="ghost small bq-cancel" data-bq="${esc(j.video)}">Cancel</button></div>`).join("") : `<div class="muted">Nothing is building.</div>`}</div>`;
}
$("#btn-builds").addEventListener("click", () => {
  modal(`<h2>Build queue</h2><div class="muted" style="font-size:12px">One video is built at a time, in the order you pressed Compile; you can keep working meanwhile. Cancel takes one out of line, or stops the one building (its video stays as it was).</div>
    ${buildsList()}<div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" formnovalidate>Close</button></div>`, () => {});
  $("#modal-body").dataset.nodirty = "1";
  $("#modal-body").addEventListener("click", async (e) => { const c = e.target.closest(".bq-cancel"); if (!c) return; c.disabled = true; await call("DELETE", `builds/${c.dataset.bq}`).catch(() => null); buildsPoll(); });
});
buildsPoll();

// ---- Export: the whole video as one JSON document (static/video-format.json says what each part is)
async function exportVideo(r) {
  const doc = await call("GET", `reels/${r.id}/export`).catch(() => null);
  if (!doc) return;
  const text = JSON.stringify(doc, null, 2), name = `${(r.title || "video").replace(/[\\/:*?"<>|]+/g, " ").trim().slice(0, 80) || "video"}.json`;
  modal(`<h2>Export “${esc(short(r.title))}”</h2>
    <div class="muted">The whole video as JSON: its title, script, setup, templates, music and audio, captions, crop and watermark, its images and every scene. Import it into another video (⤓), keep it, or give it to an AI agent to change and give back. <a href="/video-format.json" target="_blank" rel="noopener">What each part is ↗</a></div>
    <textarea class="ex-json" rows="16" readonly spellcheck="false" style="margin-top:10px;font-family:ui-monospace,monospace;font-size:12px">${esc(text)}</textarea>
    <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button type="button" class="ghost ex-copy">Copy</button><button type="button" class="ex-dl">Download ${esc(name)}</button><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const root = $("#modal-body");
  root.dataset.nodirty = "1";
  $(".ex-copy", root).onclick = async () => { try { await navigator.clipboard.writeText(text); toast("Copied"); } catch { toast("Couldn't copy"); } };
  $(".ex-dl", root).onclick = () => { const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([text], { type: "application/json" })); a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 2000); };
}

// ---- Import: fill this video from JSON (pasted, a file, another video's export) or a plain script; checked by the
// server first, which lists every problem with a fix to choose (a picture that isn't in your images, a template
// that isn't there, a field it doesn't know…); then imported. Undo puts the video back as it was.
const IMP = { tab: "paste", text: "", mode: "update", extra: false, check: null };
let VIDEO_FORMAT = null;
async function importVideo(r) {
  IMP.check = null;
  const TABS = [["paste", "Paste JSON"], ["file", "JSON file"], ["video", "Another video"], ["script", "Plain script"], ["format", "Format"]];
  const others = S.reels.filter((x) => x.id !== r.id);
  const body = () => {
    if (IMP.tab === "format") return `<div class="imp-format">${VIDEO_FORMAT ? formatTable(VIDEO_FORMAT) : `<div class="muted">Loading…</div>`}</div>
      <div class="row" style="margin-top:10px;gap:8px"><button type="button" class="ghost small imp-copy-format">Copy the format</button><button type="button" class="ghost small imp-copy-example">Copy an example</button><a href="/video-format.json" target="_blank" rel="noopener" class="small">Open it ↗</a></div>`;
    const pre = IMP.tab === "file" ? `<label class="ghost-btn small" style="margin-top:8px">Choose a .json file…<input type="file" class="imp-file" accept=".json,application/json" hidden></label>`
      : IMP.tab === "video" ? `<div class="row" style="gap:8px;margin-top:8px"><select class="imp-from" style="flex:1">${others.map((x) => `<option value="${esc(x.id)}">${esc(x.title)} · ${esc(projectOf(x.project)?.name || "")}</option>`).join("")}</select><button type="button" class="ghost small imp-load" ${others.length ? "" : "disabled"}>Load it</button></div>
          <div class="muted" style="font-size:12px;margin-top:4px">Its setup, images and scenes are loaded below (without its scenes' ids, so they're put into this video's scenes in order).</div>`
      : IMP.tab === "script" ? `<textarea class="imp-script" rows="6" placeholder="Paste a script: each paragraph (a blank line between) becomes a scene, spoken as its narration." style="margin-top:8px"></textarea>
          <div class="row" style="margin-top:6px"><button type="button" class="ghost small imp-make">Make scenes from it</button></div>` : "";
    return `${pre}<textarea class="imp-json" rows="12" spellcheck="false" placeholder='{"title": "…", "scenes": [{"narration": "…"}]}' style="margin-top:8px;font-family:ui-monospace,monospace;font-size:12px">${esc(IMP.text)}</textarea>
      <div class="imp-err err" style="font-size:12px"></div>
      <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><label class="b-range">Scenes <select class="imp-mode"><option value="update" ${IMP.mode === "update" ? "selected" : ""}>Put into this video's scenes, in order (or by id), and add the rest</option><option value="append" ${IMP.mode === "append" ? "selected" : ""}>Add them after this video's scenes</option></select></label>
        <label class="check" ${IMP.mode === "update" ? "" : "hidden"}><input type="checkbox" class="imp-extra" ${IMP.extra ? "checked" : ""}> Remove this video's scenes the JSON doesn't have</label></div>
      <div class="imp-check">${IMP.check ? checkView(IMP.check) : ""}</div>`;
  };
  modal(`<h2>Import into “${esc(short(r.title))}”</h2>
    <nav class="re-tabs imp-tabs" role="tablist" aria-label="Import from">${TABS.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === IMP.tab ? "on" : ""}" data-imp="${k}" aria-selected="${k === IMP.tab}">${l}</button>`).join("")}</nav>
    <div class="imp-body"></div>
    <div class="row" style="margin-top:12px;justify-content:space-between;gap:8px"><span class="muted" style="font-size:12px">Checked first: nothing changes until you press Import.</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost imp-go-check">Check</button><button type="button" class="imp-go" disabled>Import</button></span></div>`, () => {});
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide"); root.dataset.nodirty = "1";
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const parse = () => {
    const t = ($(".imp-json", root)?.value ?? IMP.text).trim();
    IMP.text = t;
    if (!t) { $(".imp-err", root).textContent = "Paste or load some JSON first."; return null; }
    try { const d = JSON.parse(t); if (!d || typeof d !== "object" || Array.isArray(d)) throw new Error("it must be an object, {…}: a video"); $(".imp-err", root).textContent = ""; return d; }
    catch (e) { $(".imp-err", root).textContent = `That isn't valid JSON: ${e.message}`; return null; }
  };
  const draw = () => {
    $(".imp-body", root).innerHTML = body();
    $$("[data-imp]", root).forEach((b) => { b.classList.toggle("on", b.dataset.imp === IMP.tab); b.setAttribute("aria-selected", b.dataset.imp === IMP.tab); });
    $(".imp-go", root).disabled = !IMP.check || IMP.tab === "format";
    $(".imp-go-check", root).hidden = IMP.tab === "format";
    $(".imp-json", root)?.addEventListener("input", () => { IMP.check = null; $(".imp-check", root).innerHTML = ""; $(".imp-go", root).disabled = true; });
    $(".imp-mode", root)?.addEventListener("change", (e) => { IMP.mode = e.target.value; IMP.text = $(".imp-json", root).value; IMP.check = null; draw(); });
    $(".imp-extra", root)?.addEventListener("change", (e) => { IMP.extra = e.target.checked; IMP.check = null; $(".imp-check", root).innerHTML = ""; $(".imp-go", root).disabled = true; });
    $(".imp-file", root)?.addEventListener("change", async (e) => { const f = e.target.files[0]; if (!f) return; if (f.size > 2e6) return toast("That file is over 2 MB"); IMP.text = await f.text(); IMP.check = null; draw(); toast(`Loaded ${f.name}: press Check`); });
    $(".imp-load", root)?.addEventListener("click", async () => {
      const d = await call("GET", `reels/${$(".imp-from", root).value}/export`).catch(() => null);
      if (!d) return;
      (d.scenes || []).forEach((x) => { delete x.id; });   // into this video's scenes in order, not the other video's
      IMP.text = JSON.stringify(d, null, 2); IMP.check = null; draw(); toast("Loaded: press Check");
    });
    $(".imp-make", root)?.addEventListener("click", () => {
      const t = $(".imp-script", root).value.trim();
      if (!t) return toast("Paste a script first.");
      const scenes = t.split(/\n\s*\n/).map((x) => x.trim()).filter(Boolean).map((x) => ({ narration: x }));
      IMP.text = JSON.stringify({ format: "pixel-studios-video", version: 1, script: t, scenes }, null, 2); IMP.check = null; draw();
      toast(`${scenes.length} scene${scenes.length === 1 ? "" : "s"}: press Check`);
    });
    $(".imp-copy-format", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify(VIDEO_FORMAT, null, 2)); toast("Copied the format"); } catch { toast("Couldn't copy"); } });
    $(".imp-copy-example", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify(VIDEO_FORMAT?.examples?.[0] || {}, null, 2)); toast("Copied an example"); } catch { toast("Couldn't copy"); } });
  };
  $$("[data-imp]", root).forEach((b) => b.onclick = async () => {
    if ($(".imp-json", root)) IMP.text = $(".imp-json", root).value;
    IMP.tab = b.dataset.imp; draw();
    if (IMP.tab === "format" && !VIDEO_FORMAT) { VIDEO_FORMAT = await fetch("/video-format.json").then((x) => x.json()).catch(() => ({})); draw(); }
  });
  const choices = () => Object.fromEntries($$("[data-issue]", root).map((x) => [x.dataset.issue, x.value]));
  $(".imp-go-check", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const d = await call("POST", `reels/${r.id}/import`, { doc, apply: false, mode: IMP.mode, remove_extra: IMP.extra }).catch(() => null);
    if (!d) return;
    IMP.check = d;
    $(".imp-check", root).innerHTML = checkView(d);
    $(".imp-go", root).disabled = false;
  };
  $(".imp-go", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const before = await call("GET", `reels/${r.id}/export`).catch(() => null);
    if (!before) return;
    const ch = choices();
    let res = null;
    const done = await act(`Imported into “${short(r.title)}”`, async () => { res = await call("POST", `reels/${r.id}/import`, { doc, apply: true, mode: IMP.mode, remove_extra: IMP.extra, choices: ch }); return res; },
      () => call("POST", `reels/${r.id}/import`, { doc: before, apply: true, mode: "update", remove_extra: true })).catch(() => null);
    if (!done) return;
    const left = (res.issues || []).filter((x) => String(x.id).startsWith("apply:"));
    m.close();
    IMP.text = ""; IMP.check = null;
    toast(left.length ? `Imported, but ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : "Imported");
  };
  draw();
}
// ---- New video → Import from JSON: a whole video (its setup, images, music and every scene) in this project, from one
// video document (static/video-format.json): checked against the project first, then made, and opened.
const VIMP = { tab: "paste", text: "", check: null };
document.addEventListener("click", (e) => { const b = e.target.closest("#modal-body .nv-import"); if (b) { const p = projectOf(b.dataset.pid); $("#modal").close(); if (p) importNewVideo(p); } });
function importNewVideo(p) {
  VIMP.check = null;
  const TABS = [["setup", "Set it up"], ["paste", "Paste JSON"], ["file", "JSON file"], ["video", "Another video"], ["format", "Format"]];
  const others = S.reels;
  const body = () => {
    if (VIMP.tab === "format") return `<div class="imp-format">${VIDEO_FORMAT ? formatTable(VIDEO_FORMAT) : `<div class="muted">Loading…</div>`}</div>
      <div class="row" style="margin-top:10px;gap:8px"><button type="button" class="ghost small vimp-copy-format">Copy the format</button><button type="button" class="ghost small vimp-copy-example">Copy an example</button><a href="/video-format.json" target="_blank" rel="noopener" class="small">Open it ↗</a></div>`;
    const pre = VIMP.tab === "file" ? `<label class="ghost-btn small" style="margin-top:8px">Choose a .json file…<input type="file" class="vimp-file" accept=".json,application/json" hidden></label>`
      : VIMP.tab === "video" ? `<div class="row" style="gap:8px;margin-top:8px"><select class="vimp-from" style="flex:1">${others.map((x) => `<option value="${esc(x.id)}">${esc(x.title)} · ${esc(projectOf(x.project)?.name || "")}</option>`).join("")}</select><button type="button" class="ghost small vimp-load" ${others.length ? "" : "disabled"}>Load it</button></div>
          <div class="muted" style="font-size:12px;margin-top:4px">A copy of its setup, images and scenes, as a new video here.</div>` : "";
    return `${pre}<textarea class="imp-json vimp-json" rows="14" spellcheck="false" placeholder='{"title": "…", "setup": {…}, "images": […], "scenes": [{"narration": "…"}]}' style="margin-top:8px;font-family:ui-monospace,monospace;font-size:12px">${esc(VIMP.text)}</textarea>
      <div class="imp-err err" style="font-size:12px"></div>
      <div class="imp-check">${VIMP.check ? checkView(VIMP.check) : ""}</div>`;
  };
  modal(`<h2>New video in “${esc(p.name)}” from JSON</h2>
    <nav class="re-tabs imp-tabs" role="tablist" aria-label="Import from">${TABS.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === VIMP.tab ? "on" : ""}" data-vimp="${k}" aria-selected="${k === VIMP.tab}">${l}</button>`).join("")}</nav>
    <div class="imp-body"></div>
    <div class="row" style="margin-top:12px;justify-content:space-between;gap:8px"><span class="muted" style="font-size:12px">Checked first: nothing is made until you press Import.</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost vimp-go-check">Check</button><button type="button" class="vimp-go" disabled>Import</button></span></div>`, () => {});
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide"); root.dataset.nodirty = "1";
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const parse = () => {
    const t = ($(".vimp-json", root)?.value ?? VIMP.text).trim();
    VIMP.text = t;
    if (!t) { $(".imp-err", root).textContent = "Paste or load some JSON first."; return null; }
    try { const d = JSON.parse(t); if (!d || typeof d !== "object" || Array.isArray(d)) throw new Error("it must be an object, {…}: a video"); $(".imp-err", root).textContent = ""; return d; }
    catch (e) { $(".imp-err", root).textContent = `That isn't valid JSON: ${e.message}`; return null; }
  };
  const draw = () => {
    $(".imp-body", root).innerHTML = body();
    $$("[data-vimp]", root).forEach((b) => { b.classList.toggle("on", b.dataset.vimp === VIMP.tab); b.setAttribute("aria-selected", b.dataset.vimp === VIMP.tab); });
    $(".vimp-go", root).disabled = !VIMP.check || VIMP.tab === "format";
    $(".vimp-go-check", root).hidden = VIMP.tab === "format";
    $(".vimp-json", root)?.addEventListener("input", () => { VIMP.check = null; $(".imp-check", root).innerHTML = ""; $(".vimp-go", root).disabled = true; });
    $(".vimp-file", root)?.addEventListener("change", async (e) => { const f = e.target.files[0]; if (!f) return; if (f.size > 2e6) return toast("That file is over 2 MB"); VIMP.text = await f.text(); VIMP.check = null; VIMP.tab = "paste"; draw(); toast(`Loaded ${f.name}: press Check`); });
    $(".vimp-load", root)?.addEventListener("click", async () => {
      const d = await call("GET", `reels/${$(".vimp-from", root).value}/export`).catch(() => null);
      if (!d) return;
      (d.scenes || []).forEach((x) => { delete x.id; });
      VIMP.text = JSON.stringify(d, null, 2); VIMP.check = null; VIMP.tab = "paste"; draw(); toast("Loaded: press Check");
    });
    $(".vimp-copy-format", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify(VIDEO_FORMAT, null, 2)); toast("Copied the format"); } catch { toast("Couldn't copy"); } });
    $(".vimp-copy-example", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify(VIDEO_FORMAT?.examples?.[0] || {}, null, 2)); toast("Copied an example"); } catch { toast("Couldn't copy"); } });
  };
  $$("[data-vimp]", root).forEach((b) => b.onclick = async () => {
    if (b.dataset.vimp === "setup") { m.close(); newVideoDialog(p); return; }
    if ($(".vimp-json", root)) VIMP.text = $(".vimp-json", root).value;
    VIMP.tab = b.dataset.vimp; draw();
    if (VIMP.tab === "format" && !VIDEO_FORMAT) { VIDEO_FORMAT = await fetch("/video-format.json").then((x) => x.json()).catch(() => ({})); draw(); }
  });
  const choices = () => Object.fromEntries($$("[data-issue]", root).map((x) => [x.dataset.issue, x.value]));
  $(".vimp-go-check", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const d = await call("POST", "reels/import", { project_id: p.id, doc, apply: false }).catch(() => null);
    if (!d) return;
    VIMP.check = d;
    $(".imp-check", root).innerHTML = checkView(d);
    $(".vimp-go", root).disabled = false;
  };
  $(".vimp-go", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const b = $(".vimp-go", root); b.disabled = true; b.textContent = "Importing…";
    const d = await call("POST", "reels/import", { project_id: p.id, doc, apply: true, choices: choices() }).catch(() => null);
    b.textContent = "Import";
    if (!d) { b.disabled = false; return; }
    m.close();
    VIMP.text = ""; VIMP.check = null;
    const left = d.issues || [];
    toast(`Made “${d.reel?.title}”${left.length ? `; ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : ""}`);
    if (d.reel?.id) go(p.id, d.reel.id);
  };
  draw();
}
// ---- New project → Import from JSON: a whole project (its settings, common images and every video with its scenes)
// from one document (static/project-format.json), checked first like a video's import, then made.
const PIMP = { tab: "paste", text: "", check: null };
let PROJECT_FORMAT = null;
document.addEventListener("click", (e) => { if (e.target.closest("#modal-body .ep-import")) { $("#modal").close(); importProject(); } });
function importProject() {
  PIMP.check = null;
  const TABS = [["setup", "Set it up"], ["paste", "Paste JSON"], ["file", "JSON file"], ["format", "Format"]];
  const body = () => {
    if (PIMP.tab === "format") return `<div class="imp-format">${PROJECT_FORMAT ? formatTable(PROJECT_FORMAT) + `<p class="muted" style="font-size:12px">Each video in <code>videos</code> is in the video format: ${VIDEO_FORMAT ? "" : "(open the video format below)"}</p>${VIDEO_FORMAT ? formatTable(VIDEO_FORMAT) : ""}` : `<div class="muted">Loading…</div>`}</div>
      <div class="row" style="margin-top:10px;gap:8px"><button type="button" class="ghost small pimp-copy-format">Copy the format</button><button type="button" class="ghost small pimp-copy-example">Copy an example</button><a href="/project-format.json" target="_blank" rel="noopener" class="small">Open it ↗</a><a href="/video-format.json" target="_blank" rel="noopener" class="small">The video format ↗</a></div>`;
    return `${PIMP.tab === "file" ? `<label class="ghost-btn small" style="margin-top:8px">Choose a .json file…<input type="file" class="pimp-file" accept=".json,application/json" hidden></label>` : ""}
      <textarea class="imp-json pimp-json" rows="14" spellcheck="false" placeholder='{"project": {"name": "…", "site": "Kling"}, "images": […], "videos": [{"title": "…", "scenes": […]}]}' style="margin-top:8px;font-family:ui-monospace,monospace;font-size:12px">${esc(PIMP.text)}</textarea>
      <div class="imp-err err" style="font-size:12px"></div>
      <div class="imp-check">${PIMP.check ? checkView(PIMP.check) : ""}</div>`;
  };
  modal(`<h2>New project from JSON</h2>
    <nav class="re-tabs imp-tabs" role="tablist" aria-label="Import from">${TABS.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === PIMP.tab ? "on" : ""}" data-pimp="${k}" aria-selected="${k === PIMP.tab}">${l}</button>`).join("")}</nav>
    <div class="imp-body"></div>
    <div class="row" style="margin-top:12px;justify-content:space-between;gap:8px"><span class="muted" style="font-size:12px">Checked first: nothing is made until you press Import.</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost pimp-go-check">Check</button><button type="button" class="pimp-go" disabled>Import</button></span></div>`, () => {});
  const m = $("#modal"), root = $("#modal-body");
  m.classList.add("wide"); root.dataset.nodirty = "1";
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const parse = () => {
    const t = ($(".pimp-json", root)?.value ?? PIMP.text).trim();
    PIMP.text = t;
    if (!t) { $(".imp-err", root).textContent = "Paste or load some JSON first."; return null; }
    try { const d = JSON.parse(t); if (!d || typeof d !== "object" || Array.isArray(d)) throw new Error("it must be an object, {…}: a project"); $(".imp-err", root).textContent = ""; return d; }
    catch (e) { $(".imp-err", root).textContent = `That isn't valid JSON: ${e.message}`; return null; }
  };
  const draw = () => {
    $(".imp-body", root).innerHTML = body();
    $$("[data-pimp]", root).forEach((b) => { b.classList.toggle("on", b.dataset.pimp === PIMP.tab); b.setAttribute("aria-selected", b.dataset.pimp === PIMP.tab); });
    $(".pimp-go", root).disabled = !PIMP.check || PIMP.tab === "format";
    $(".pimp-go-check", root).hidden = PIMP.tab === "format";
    $(".pimp-json", root)?.addEventListener("input", () => { PIMP.check = null; $(".imp-check", root).innerHTML = ""; $(".pimp-go", root).disabled = true; });
    $(".pimp-file", root)?.addEventListener("change", async (e) => { const f = e.target.files[0]; if (!f) return; if (f.size > 8e6) return toast("That file is over 8 MB"); PIMP.text = await f.text(); PIMP.check = null; PIMP.tab = "paste"; draw(); toast(`Loaded ${f.name}: press Check`); });
    $(".pimp-copy-format", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify({ project: PROJECT_FORMAT, video: VIDEO_FORMAT }, null, 2)); toast("Copied the formats (project and video)"); } catch { toast("Couldn't copy"); } });
    $(".pimp-copy-example", root)?.addEventListener("click", async () => { try { await navigator.clipboard.writeText(JSON.stringify(PROJECT_FORMAT?.examples?.[0] || {}, null, 2)); toast("Copied an example"); } catch { toast("Couldn't copy"); } });
  };
  $$("[data-pimp]", root).forEach((b) => b.onclick = async () => {
    if (b.dataset.pimp === "setup") { m.close(); editProject(null); return; }
    if ($(".pimp-json", root)) PIMP.text = $(".pimp-json", root).value;
    PIMP.tab = b.dataset.pimp; draw();
    if (PIMP.tab === "format" && (!PROJECT_FORMAT || !VIDEO_FORMAT)) {
      [PROJECT_FORMAT, VIDEO_FORMAT] = await Promise.all([fetch("/project-format.json").then((x) => x.json()).catch(() => ({})), VIDEO_FORMAT || fetch("/video-format.json").then((x) => x.json()).catch(() => ({}))]);
      draw();
    }
  });
  const choices = () => Object.fromEntries($$("[data-issue]", root).map((x) => [x.dataset.issue, x.value]));
  $(".pimp-go-check", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const d = await call("POST", "projects/import", { doc, apply: false }).catch(() => null);
    if (!d) return;
    PIMP.check = d;
    $(".imp-check", root).innerHTML = checkView(d) + (d.blocked ? `<div class="err" style="font-size:12px">${esc(d.blocked)}</div>` : "");
    $(".pimp-go", root).disabled = !!d.blocked;
  };
  $(".pimp-go", root).onclick = async () => {
    const doc = parse();
    if (!doc) return;
    const b = $(".pimp-go", root); b.disabled = true; b.textContent = "Importing…";
    const d = await call("POST", "projects/import", { doc, apply: true, choices: choices() }).catch(() => null);
    b.textContent = "Import";
    if (!d) { b.disabled = false; return; }
    const left = (d.issues || []).filter((x) => String(x.id).includes("apply"));
    m.close();
    PIMP.text = ""; PIMP.check = null;
    toast(`Made “${d.summary?.project}” with ${(d.summary?.video_ids || []).length} video${(d.summary?.video_ids || []).length === 1 ? "" : "s"}${left.length ? `; ${left.length} part${left.length === 1 ? "" : "s"} couldn't be saved: ${left[0].problem}` : ""}`);
    if (d.project?.id) go(d.project.id);
  };
  draw();
}
// What a check found: what would change, then each problem with its fix (a choice when there's more than one).
function checkView(d) {
  const s = d.summary || {}, n = (k) => Number(s[k]) || 0;
  const bits = s.video != null ? [`a new video “${s.video}”`, `${n("scenes_new")} scene${n("scenes_new") === 1 ? "" : "s"}`, n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"}` : "", (s.settings || []).length ? `its ${s.settings.join(", ")}` : ""].filter(Boolean)
    : s.project != null ? [`a new project “${s.project}”`, n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"}` : "",
    `${n("videos")} video${n("videos") === 1 ? "" : "s"}${n("scenes") ? ` with ${n("scenes")} scene${n("scenes") === 1 ? "" : "s"}` : ""}`].filter(Boolean) : [(s.settings || []).length ? `settings: ${s.settings.join(", ")}` : "", n("images_added") ? `${n("images_added")} image${n("images_added") === 1 ? "" : "s"} added` : "", n("images_updated") ? `${n("images_updated")} changed` : "",
    n("scenes_updated") ? `${n("scenes_updated")} scene${n("scenes_updated") === 1 ? "" : "s"} changed` : "", n("scenes_new") ? `${n("scenes_new")} new` : "", n("scenes_removed") ? `${n("scenes_removed")} removed` : "", n("scenes_kept") ? `${n("scenes_kept")} of this video's kept as they are` : ""].filter(Boolean);
  const issues = d.issues || [];
  return `<div class="imp-sum"><b>${s.project != null || s.video != null ? "It will make:" : bits.length ? "It will change:" : "Nothing to change."}</b> ${esc(bits.join(" · "))}</div>
    ${issues.length ? `<div class="imp-issues"><b>${issues.length} thing${issues.length === 1 ? "" : "s"} to know</b>${issues.map((x) => `<div class="imp-issue"><div><span class="muted">${esc(x.where)}</span> ${esc(x.problem)}</div>
      ${(x.choices || []).length > 1 ? `<select data-issue="${esc(x.id)}">${x.choices.map((c) => `<option value="${esc(c.value)}" ${c.value === x.chosen ? "selected" : ""}>${esc(c.label)}</option>`).join("")}</select>`
        : (x.choices || []).length === 1 ? `<span class="muted" style="font-size:12px">${esc(x.choices[0].label)}</span>` : ""}</div>`).join("")}</div>` : `<div class="tp-ok">✓ No problems found.</div>`}`;
}
// The format as a table: each field's place, its type and what it does (from static/video-format.json).
function formatTable(schema) {
  const rows = [];
  const walk = (node, path) => {
    for (const [k, v] of Object.entries(node.properties || {})) {
      const t = v.enum ? v.enum.filter((x) => x !== "" && x !== null).map((x) => JSON.stringify(x)).join(" | ") : [].concat(v.type || (v.const != null ? "const" : "")).join(" or ");
      rows.push(`<tr><td><code>${esc(path + k)}</code></td><td class="muted">${esc(t)}</td><td>${esc(v.description || "")}</td></tr>`);
      if (v.properties) walk(v, `${path}${k}.`);
      if (v.items?.properties) walk(v.items, `${path}${k}[].`);
    }
  };
  walk(schema, "");
  return `<p class="muted" style="font-size:12px;margin:8px 0">${esc(schema.description || "")}</p><table class="imp-table"><thead><tr><th>Field</th><th>Type</th><th>What it does</th></tr></thead><tbody>${rows.join("")}</tbody></table>`;
}
function finalInfo(r) {
  const cp = COMPILE.rid === r.id && COMPILE.p ? compileBox(COMPILE.p) : "";
  if (cp && (BUSY_BUILD(COMPILE.p.state) || !r.final)) return cp;
  return cp + finalInfoBody(r);
}
function finalInfoBody(r) {
  if (!r.final) return `<div class="re-sec muted">Not built yet. Press <b>Build</b> once your clips are ready: they join in the order on the board.</div>`;
  return `<div class="re-sec"><h3 class="re-h">Final video</h3>
    <div class="muted">${esc(r.final_duration)} s · ${r.final_format === "landscape" ? "1920×1080" : "1080×1920"} · built ${esc(fmtDate(r.final_built))}</div>
    ${(r.final_versions || []).length || (r.versions_missing || []).length ? `<h4 class="re-h4" style="margin-top:12px">Other versions</h4>
      ${(r.final_versions || []).map((v) => `<div class="row" style="margin-top:4px;gap:8px"><b>${esc(v.name)}</b><span class="badge">${esc(SHAPES[v.shape]?.[0] || (v.shape === "custom" ? "custom size" : v.shape))}</span>
        <a href="/${esc(v.file)}?b=${esc(v.built)}" target="_blank" rel="noopener">Open ↗</a>
        <button class="ghost small icon-only" data-export="${esc(v.id)}" data-tip="Export a copy to user-data/work/exports/ (shown in Finder)" aria-label="Export">⬇</button></div>`).join("")}
      ${(r.versions_missing || []).length ? `<div class="muted" style="font-size:12px;margin-top:4px">Not made yet: ${esc(r.versions_missing.join(", "))}. Press <b>Rebuild</b> to make ${r.versions_missing.length === 1 ? "it" : "them"}.</div>` : ""}` : ""}
    <div class="row" style="margin-top:12px"><button class="ghost icon-only" data-export="final" data-tip="Export a copy without posting it: saved to user-data/work/exports/ and shown in Finder" aria-label="Export a copy">⬇</button>
      <button class="ghost icon-only" id="reveal" data-tip="Show in Finder" aria-label="Show in Finder">📂</button></div></div>`;
}
function publishInfo(r) {
  const byHand = `<div class="re-sec pub-hand"><h3 class="re-h">Posted by hand</h3>${r.posted
    ? `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="badge posted">✓ Marked as posted</span><span class="muted" style="font-size:12px">${esc(fmtDate(r.posted.at))}${r.posted.where ? ` · ${esc(r.posted.where)}` : ""}</span>${r.posted.url ? `<a href="${esc(r.posted.url)}" target="_blank" rel="noopener" style="font-size:12px">View ↗</a>` : ""}
        <button type="button" class="ghost small pub-unmark">Mark as not posted</button></div>`
    : `<div class="row" style="gap:8px;flex-wrap:wrap"><span class="muted" style="font-size:12px">Posted it yourself (another app, account or site)? Mark it, so lists and filters count it as posted.</span><button type="button" class="ghost small pub-mark">Mark as posted…</button></div>`}</div>`;
  if (!r.final) return `<div class="re-sec muted">Build the video first; then it can be posted from the dashboards.</div>${byHand}`;
  return `${byHand}<div class="re-sec"><h3 class="re-h">Publish</h3>${PLATFORMS().map((pl) => {
    const recs = recsOf(r, pl);
    if (!recs.length) return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <span class="muted" style="font-size:12px">${PLAT[pl].name}: this project isn't linked to any ${pl === "instagram" ? "account" : "channel"} (Edit project → Publish to).</span></div>`;
    return recs.map(([acc, x]) => `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <b>${esc(accLabel(pl, acc))}</b>${stateBadge(x.state)}
      ${pl === "youtube" ? `<span class="badge">${kindLabel(r)}</span>` : ""}
      <button class="ghost small" data-dash="${pl}" data-acc="${esc(acc)}">Open in dashboard</button>
      ${x.state === "posted" ? `<button class="ghost small" data-mark="0" data-pl="${pl}" data-acc="${esc(acc)}" data-tip="${x.manual ? "It was marked by hand" : "Only if it's gone from there"}">Mark as not posted</button>` : ["uploading", "scheduled"].includes(x.state) ? "" : `<button class="ghost small" data-mark="1" data-pl="${pl}" data-acc="${esc(acc)}" data-tip="Posted it there yourself? Mark it as posted">Mark as posted</button>`}
      ${x.permalink || x.url ? `<a href="${esc(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:12px">View ↗</a>` : ""}</div>
      ${x.why_not ? `<div class="muted" style="font-size:12px">${esc(x.why_not)}</div>` : ""}`).join("");
  }).join("")}</div>`;
}
// A video's or project's images (characters, places and things): a picture each (uploaded, or made on an image site), a name and notes.
// A project keeps common ones (its page → Images); every video shows those (to tick on its clips) and has its own.
// Your images as options, ones tagged with this kind (character, place, thing…) first; rigged SVG characters marked.
function imageOptions(kind) {
  const all = S.images || [], tagged = all.filter((x) => (x.tags || []).includes(kind)), rest = all.filter((x) => !(x.tags || []).includes(kind));
  const opt = (x) => `<option value="${esc(x.id)}">${x.rig ? "🦴 " : x.kind === "lottie" ? "▶ " : x.kind === "svg" ? "✏️ " : ""}${esc(x.name)}</option>`;
  return `<option value="">From your images…</option>${tagged.length ? `<optgroup label="Tagged ${esc(kind)}">${tagged.map(opt).join("")}</optgroup>` : ""}${rest.length ? `<optgroup label="${tagged.length ? "Others" : "Your images"}">${rest.map(opt).join("")}</optgroup>` : ""}`;
}
const storyPic = (x) => x.file ? "/" + x.file : x.image ? "/user-data/" + x.image : "";
const storyIcon = (x) => x.kind === "place" ? "📍" : x.kind === "thing" ? "◆" : "👤";
function storyPanel(items, opts = {}) {
  const imgSites = pageSites("images"), common = opts.common || [];
  return `<div class="re-sec story-ed" ${opts.id ? `id="${opts.id}"` : ""}>
    <div class="row" style="gap:6px"><h3 class="re-h">${opts.project ? "Common to every video in this project" : "Characters, places &amp; things"}</h3>${help(opts.project
      ? "Characters, places and things used in many videos of this project. Every video here can tick them on its clips, next to its own. Give each a picture and a short description of how it looks; 🎨 makes the picture on an image website."
      : "Keep how they look the same in every clip: give each a picture and a short description (hair, clothes, colours, the look of a place). Pick them on a clip (Clip tab → Images, and BG for a place) and their descriptions go into its prompt. 🎨 makes the picture on an image website from Connections: the prompt is copied, the site opens, and the next picture you download from it is used.")}</div>
    ${common.length ? `<div class="muted" style="font-size:12px;margin-top:6px">From the project (change them on <a href="/${esc(opts.projectId)}">the project's page</a>):</div>
      <div class="story-common">${common.map((x) => `<span class="story-chip" data-tip="${esc(x.notes || x.name)}">${storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="">` : storyIcon(x)} ${esc(x.name)}</span>`).join("")}</div>
      <div class="muted" style="font-size:12px;margin-top:8px">This video's own:</div>` : ""}
    <div class="story-grid">${items.map((x) => `<div class="story-card" data-story="${esc(x.id)}">
      <div class="sc-pic">${x.waiting ? `<span class="sc-wait">⏳ waiting for ${esc(siteOf(x.waiting.site)?.name || "the site")}<button type="button" class="ghost small sc-cancel">Stop</button></span>`
        : storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="">` : `<span class="sc-none">${storyIcon(x)}${x.gen ? "<small>✨ generated at Compile</small>" : ""}</span>`}${x.gen ? `<span class="badge sc-genb ${x.gen_due ? "waiting" : "ready"}" data-tip="${esc(`Generated from: ${x.gen.prompt}`)}">✨ ${x.gen_due ? "to generate" : "generated"}</span>` : ""}</div>
      <div class="row" style="gap:4px"><input class="sc-name" maxlength="60" value="${esc(x.name)}" aria-label="Name"><select class="sc-kind" aria-label="Kind">${["character", "place", "thing"].map((k) => `<option ${k === x.kind ? "selected" : ""}>${k}</option>`).join("")}</select></div>
      <textarea class="sc-notes" rows="3" maxlength="1000" placeholder="What it looks like, to keep it the same">${esc(x.notes || "")}</textarea>
      <div class="row" style="gap:4px"><label class="ghost-btn small icon-only" data-tip="Upload its picture from your Mac" aria-label="Upload">📁<input type="file" class="sc-file" accept="image/*,.heic,.svg" hidden></label>
        ${(S.images || []).length ? `<button type="button" class="ghost small icon-only sc-from" data-tip="Choose one of your images (ones tagged “${esc(x.kind)}” first). A rigged SVG character talks, blinks and moves." aria-label="Choose one of your images">🖼</button>` : ""}
        ${imgSites.length ? `<button type="button" class="ghost small icon-only sc-make" data-tip="Make its picture on an image website: its description is copied and the site opens" aria-label="Make on an image website">🎨</button>` : ""}
        <button type="button" class="ghost small icon-only sc-gen ${x.gen ? "on" : ""}" data-tip="${x.gen ? `Generated from “${esc(short(x.gen.prompt, 60))}”: change it or generate now` : "Generate its picture from a prompt (searched or made, scored, its background removed): Compile makes it when it has none"}" aria-label="Generate">✨</button>
        <span class="grow"></span><button type="button" class="mini-btn sc-del" data-tip="Remove it" aria-label="Remove">${ICON.cross}</button></div></div>`).join("")}
      <div class="story-card story-add"><select class="sa-kind"><option value="character">👤 Character</option><option value="place">📍 Place</option><option value="thing">◆ Thing</option></select>
        <input class="sa-name" maxlength="60" placeholder="Name"><button type="button" class="small sa-go">Add</button></div></div></div>`;
}
// ＋ From your images: one of your images (Catalog → Images) becomes one of a video's or project's images, its kind
// from its tags (character, place or thing; else a thing). path: reels/<rid>/images or projects/<pid>/images.
async function addFromImages(path, whose) {
  const id = await pickImage({ title: `Add one of your images to ${whose}` });
  const im = id && (S.images || []).find((x) => x.id === id);
  if (!im) return;
  const kind = ["character", "place", "thing"].find((k) => (im.tags || []).includes(k)) || (im.rig ? "character" : "thing");
  let sid = "";
  act(`Added “${short(im.name)}” to ${whose}`, async () => {
    const x = await call("POST", path, { kind, name: String(im.name || "Image").slice(0, 60), notes: "" }); sid = x.id;
    await call("POST", `${path}/${sid}/image?from_image=${encodeURIComponent(id)}`, {});
  }, () => call("DELETE", `${path}/${sid}`)).then(() => toast(`“${im.name}” added as a ${kind}: change it in its card if that's wrong`)).catch(() => {});
}
function splitPoint(t) {   // the sentence break nearest the middle, else the space nearest it
  const mid = t.length / 2, cuts = [...t.matchAll(/[.!?;]\s+|\n+|,\s+then\s+/g)].map((m) => m.index + m[0].length);
  const pool = cuts.length ? cuts : [...t.matchAll(/\s+/g)].map((m) => m.index);
  return pool.length ? pool.reduce((a, b) => Math.abs(b - mid) < Math.abs(a - mid) ? b : a) : t.length;
}
// The script in parts (blank lines, else sentences), one clip each: added as new clips, or used as the ideas of the clips
// there (more are added if needed). Edit where it splits: a line with only --- between parts.
function scriptParts(t) {
  const paras = t.split(/\n\s*\n/).map((x) => x.trim()).filter(Boolean);
  return paras.length > 1 ? paras : (t.match(/[^.!?\n]+[.!?]*/g) || []).map((x) => x.trim()).filter(Boolean);
}
function splitScript(r) {
  const t = ($("#r-script")?.value ?? r.script ?? "").trim();
  if (!t) return toast("Write the script first.");
  const parts = scriptParts(t), filled = r.clips.filter((c) => (c.prompt || "").trim()).length;
  modal(`<h2>Split the script into clips</h2>
    <div class="row" style="gap:6px"><span class="muted">Each part becomes one clip, with the part as its idea. Put a line with only <b>---</b> where you want a split.</span>
      ${help("It starts split at blank lines (or, with one paragraph, at each sentence). Move or add --- lines to change it. The script itself stays as it is.")}</div>
    <textarea name="parts" rows="12" class="split-parts">${esc(parts.join("\n---\n"))}</textarea>
    <div class="muted split-count" style="font-size:12px"></div>
    <div style="display:grid;gap:4px;margin-top:8px">
      <label class="check" style="margin:0"><input type="radio" name="how" value="add" checked> Add them as new clips after the ${r.clips.length} there</label>
      <label class="check" style="margin:0"><input type="radio" name="how" value="use" ${r.clips.length ? "" : "disabled"}> Use them as the ideas of the clips there, in order${filled ? ` (replaces ${filled} idea${filled === 1 ? "" : "s"})` : ""}; more are added if needed</label></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Split</button></div>`,
  async (fd) => {
    const list = String(fd.get("parts") || "").split(/^\s*---\s*$/m).map((x) => x.trim()).filter(Boolean), use = fd.get("how") === "use";
    if (!list.length) { toast("Nothing to split."); return false; }
    const old = r.clips.map((c) => ({ id: c.id, prompt: c.prompt || "" })), added = [];
    await act(`Split the script of “${short(r.title)}” into ${list.length} clip${list.length === 1 ? "" : "s"}`, async () => {
      for (const [n, part] of list.entries()) {
        if (use && old[n]) await call("POST", `reels/${r.id}/clips/${old[n].id}`, { prompt: part });
        else { const x = await call("POST", `reels/${r.id}/clips`, { prompt: part }); added.push(x.id); }
      }
      RE.sel = use ? old[0]?.id || added[0] : added[0]; RE.btab = "scenes";
    }, async () => {
      for (const id of added.splice(0)) await call("DELETE", `reels/${r.id}/clips/${id}`);
      if (use) for (const c of old.slice(0, list.length)) await call("POST", `reels/${r.id}/clips/${c.id}`, { prompt: c.prompt });
    }).catch(() => {});
  });
  const box = $("#modal-body .split-parts"), cnt = () => { const n = box.value.split(/^\s*---\s*$/m).map((x) => x.trim()).filter(Boolean).length; $("#modal-body .split-count").textContent = `${n} part${n === 1 ? "" : "s"} → ${n} clip${n === 1 ? "" : "s"}`; };
  box.oninput = cnt; cnt();
}
function splitClip(r, c, i) {
  const t = c.prompt || "", at = splitPoint(t);
  modal(`<h2>Split “${esc(clipLabel(c, i))}” into 2 clips</h2>
    <div class="row" style="gap:6px"><span class="muted">Change where it splits by moving text between the boxes.</span>${help("The first box stays in this clip; the second becomes a new clip right after it. Its video (if any) stays with the first clip; make the second one on the site. The characters ticked for this scene are ticked on both.")}</div>
    <label>${clippingView ? "Moment" : "Idea"}: first clip</label><textarea name="a" rows="4">${esc(t.slice(0, at).trim())}</textarea>
    <input name="na" value="${esc(c.description || "")}" placeholder="Note for the first clip">
    <label>${clippingView ? "Moment" : "Idea"}: second clip (new)</label><textarea name="b" rows="4">${esc(t.slice(at).trim())}</textarea>
    <input name="nb" value="" placeholder="Note for the second clip">
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Split</button></div>`,
  async (fd) => {
    const a = String(fd.get("a") || "").trim(), b = String(fd.get("b") || "").trim();
    if (!b) { toast("Put the second clip's idea in the second box."); return false; }
    const base = `reels/${r.id}/clips/${c.id}`, order = r.clips.map((x) => x.id);
    let nid = "";
    await act(`Split clip ${i + 1} of “${short(r.title)}” in two`, async () => {
      await call("POST", base, { prompt: a, description: String(fd.get("na") || "") });
      const n = await call("POST", `reels/${r.id}/clips`, { prompt: b });
      nid = n.id;
      await call("POST", `reels/${r.id}/clips/${nid}`, { description: String(fd.get("nb") || ""), ...((c.image_refs || []).length ? { image_refs: c.image_refs } : {}) });
      const o = [...order]; o.splice(i + 1, 0, nid);
      await call("POST", `reels/${r.id}/order`, { clip_ids: o });
      RE.sel = nid;
    }, async () => {
      await call("DELETE", `reels/${r.id}/clips/${nid}`);
      await call("POST", base, { prompt: c.prompt || "", description: c.description || "" });
    }).catch(() => {});
  });
}

// Draws one scene from its template, pictures and words (sceneParts → sceneDoc) and has this Mac's renderer make it into
// the clip's video. Null when it has no template or the renderer failed (it says why).
// What a scene is drawn from, as a short signature: its template's blocks, their settings, its pictures and their
// morphs, its words and subtitles, and its length. Kept with its render; Compile makes a scene again when it differs.
function sceneSig(parts) {
  const text = JSON.stringify({ blocks: Object.fromEntries(Object.entries(parts.slots).map(([k, v]) => [k, blockOf(v) || v])), settings: parts.settings, content: parts.content, duration: parts.duration });
  let h1 = 0x811c9dc5, h2 = 0;
  for (let k = 0; k < text.length; k++) { const ch = text.charCodeAt(k); h1 = Math.imul(h1 ^ ch, 16777619) >>> 0; h2 = (h2 * 31 + ch) >>> 0; }
  return h1.toString(36) + h2.toString(36);
}
// Made, and made from what the scene is now (else Compile makes it again).
const sceneCurrent = (r, c) => { const parts = sceneParts(r, c); return !!(parts && c.file && c.rendered?.sig && c.rendered.sig === sceneSig(parts)); };
async function renderScene(r, c, i) {
  const parts = sceneParts(r, c);
  if (!parts) return null;
  await fitsReady(parts.content.things);
  const doc = sceneDoc(parts.slots, parts.settings, { ...parts.content, chars: await svgChars(parts.content.chars), things: await svgChars(parts.content.things || []) }, { duration: parts.duration });
  const html = await withLottie(doc.html), duration = doc.duration;
  toast(`Making ${clipLabel(c, i)} on this Mac: about ${Math.ceil(duration * 4 + 10)} s…`);
  return call("POST", `reels/${r.id}/clips/${c.id}/render`, { html, duration, sig: sceneSig(parts) }).catch(() => null);
}
// Making all scenes (for AI agents, through a link; no button): every scene of a video that the studio makes itself (made "from a template"), in order: its voice
// first (when it has words to speak, a voice model is in Connections, and it has no voice yet), then the scene; then
// Build if asked. The same as pressing 🎙 Make the voice and ▶ Generate on this Mac on each one, so any person or agent
// gets the same result. Scenes made on a site, left out, or already made are skipped (again: made anew).
// A link runs it too: /<project>/<video>?make=all (&build=1 to build after, &again=1 to remake, &voices=0 for no voices).
// While it runs <body data-make-all="running">; then "done", and window.pixelStudios.lastMakeAll holds the report.
const MAKE_ALL = { busy: "", step: "" };
async function makeAllScenes(rid, opts = {}) {
  if (MAKE_ALL.busy) { toast("Already making scenes: wait for it to finish."); return null; }
  MAKE_ALL.busy = rid; document.body.dataset.makeAll = "running";
  const report = { video: rid, generated: [], made: [], voiced: [], skipped: [], failed: [], built: false };
  try {
    const fresh = async () => { const res = await fetch(`/api/reels/${encodeURIComponent(rid)}`); if (!res.ok) throw new Error("no such video"); const x = await res.json(); keep(REELS_FULL, rid, x); return x; };   // the video as it is now (not waiting on a load already under way)
    let r = await fresh();
    if (!r) throw new Error("no such video");
    if ((r.gen_due || []).length) {   // the cards its scenes need, generated first (as Compile does); a failure stops here
      const res = await generateDue(rid, r.gen_due, (n, all, g) => { MAKE_ALL.step = `generating “${g.name}” (${n + 1} of ${all})`; render(); toast(`Generating “${g.name}”…`); });
      report.generated = res.done;
      if (res.failed) { report.failed.push(`generating “${res.failed.name}”: ${res.failed.why}`); throw Object.assign(new Error("stopped"), { quiet: true }); }
      r = await fresh();
    }
    const site = siteOf(reelProject(r)?.site), canSpeak = (S.local_models || []).some((x) => x.role === "voice");
    for (let i = 0; i < r.clips.length; i++) {
      let c = r.clips[i];
      const label = clipLabel(c, i);
      if (c.edit?.skip) { report.skipped.push(`${label}: left out`); continue; }
      if (!clipMaker(c, site).here) { report.skipped.push(`${label}: made on a site`); continue; }
      if (c.rendered && c.file && !opts.again && sceneCurrent(r, c) && !c.voice_stale) { report.skipped.push(`${label}: already made`); continue; }
      MAKE_ALL.step = `${label} (${i + 1} of ${r.clips.length})`; render();
      if (opts.voices !== false && canSpeak && (String(c.narration || "").trim() || (c.lines || []).length) && (!c.voice || c.voice_stale || opts.again)) {
        toast(`Making the voice of ${label}…`);
        const v = await call("POST", `reels/${rid}/clips/${c.id}/voice`, {}).catch(() => null);
        if (v) report.voiced.push(label); else report.failed.push(`${label}: its voice`);
        r = await fresh(); c = r.clips.find((x) => x.id === c.id);   // its length now follows the voice
      }
      if (!sceneParts(r, c)) { report.skipped.push(`${label}: no template`); continue; }
      const d = await renderScene(r, c, i);
      if (d) report.made.push(label); else report.failed.push(`${label}: rendering`);
    }
    if (opts.build && !report.failed.length) {   // build only when nothing failed
      MAKE_ALL.step = "building"; render();
      for (let k = 0; k < 60; k++) {   // a just-made scene is still being read for a moment: Build waits for that (up to 2 min)
        const now = await fresh();
        if (!now.clips.some((x) => x.rendering || x.status === "processing")) break;
        await new Promise((ok) => setTimeout(ok, 2000));
      }
      report.built = !!(await call("POST", `reels/${rid}/build?wait=1`).catch(() => null));   // waits its turn in the build queue
    }
  } catch (e) { if (!e.quiet) report.failed.push(String(e.message || e)); }
  finally { MAKE_ALL.busy = ""; MAKE_ALL.step = ""; document.body.dataset.makeAll = "done"; (window.pixelStudios ||= {}).lastMakeAll = report; refresh(true); render(); }
  toast(`${report.generated.length ? `Generated ${report.generated.length} card${report.generated.length === 1 ? "" : "s"} · ` : ""}Made ${report.made.length} scene${report.made.length === 1 ? "" : "s"}${report.voiced.length ? `, ${report.voiced.length} voice${report.voiced.length === 1 ? "" : "s"}` : ""}${report.skipped.length ? ` · ${report.skipped.length} skipped` : ""}${report.failed.length ? ` · ${report.failed.length} failed: ${report.failed.join("; ")}` : ""}${report.built ? " · built" : ""}`);
  return report;
}
(window.pixelStudios ||= {}).makeAllScenes = makeAllScenes;
// A scene's voice played with its clip's video in the editor: in step on play, pause, seek and speed changes. Only one.
const VOICE_SYNC = { video: null, audio: null, stop() { if (this.audio) { this.audio.pause(); this.audio.removeAttribute("src"); this.audio.load(); } this.audio = null; this.video = null; clearTimeout(this.wait); } };
function voiceWith(v, c) {
  if (VOICE_SYNC.video === v && VOICE_SYNC.audio) return VOICE_SYNC.sync();
  VOICE_SYNC.stop();
  const a = new Audio("/user-data/" + c.voice.file.split("/").map(encodeURIComponent).join("/"));
  const from = Math.max(0, Number(c.edit?.start) || 0) + 0.15;   // where in the clip's own video the voice starts
  VOICE_SYNC.video = v; VOICE_SYNC.audio = a;
  const sync = VOICE_SYNC.sync = () => {
    clearTimeout(VOICE_SYNC.wait);
    if (VOICE_SYNC.audio !== a) return;
    const t = v.currentTime - from;
    if (v.paused || v.ended || t >= (Number(c.voice.duration) || a.duration || 1e9)) { a.pause(); return; }
    a.playbackRate = v.playbackRate;
    if (t < 0) { a.pause(); a.currentTime = 0; VOICE_SYNC.wait = setTimeout(sync, -t * 1000 / (v.playbackRate || 1)); return; }
    if (Math.abs(a.currentTime - t) > 0.12) a.currentTime = t;
    a.play().catch(() => {});
  };
  ["play", "pause", "seeked", "ratechange", "ended"].forEach((ev) => v.addEventListener(ev, sync));
  v.addEventListener("timeupdate", () => { if (!v.paused && VOICE_SYNC.audio === a && Math.abs(a.currentTime - (v.currentTime - from)) > 0.25 && v.currentTime >= from) sync(); });
  v.addEventListener("emptied", () => { if (VOICE_SYNC.video === v) VOICE_SYNC.stop(); });
  sync();
}
// ------------------------------------------------------------ The writing desk (Script tab → ⛶): the script full screen
// Tools for writing by hand: insert a scene heading, a VO or on-screen line, a pause or an emotion, a split marker; an
// outline of the scenes (click one to jump to it) with each one's words and speaking time; words, characters and the
// whole script's speaking time as you type; find and replace; text size and spellcheck. What you type is kept on this
// Mac as a draft until it's saved (closing by mistake loses nothing); ⌘S or Save saves it to the video.
const DESK_WPS = 2.5;   // words a second, as scenes are timed
const WD_EMOJIS = [["Faces", "😀 😂 😮 🤯 😱 🥹 😎 🤔 😍 😴"], ["Science", "🔬 🧪 🧬 ⚛️ 🔭 🧠 🦠 💊 🩺 🧲"], ["Nature", "🍌 🌍 🌱 🔥 💧 ⚡ 🌞 🌙 🌊 🐾"],
  ["Signs", "✅ ❌ ⚠️ ❓ ❗ 💯 🎯 ⭐ ✨ 🚀"], ["Pointing", "👉 👇 👆 ➡️ ⬇️ 👍 👏 🙏 💪 🙌"], ["Things", "📱 💡 📈 📉 ⏰ 💰 🎬 🎵 📚 🏆"]];
function writingDesk(r) {
  const key = "desk:" + r.id, saved = $("#r-script")?.value ?? r.script ?? "";
  let draft = null; try { draft = localStorage.getItem(key); } catch { /* private mode */ }
  const hasDraft = draft != null && draft !== saved;
  const size = Number(prefs.deskSize) || 17, spell = prefs.deskSpell !== false;
  const emos = Object.keys({ ...(S.voice_emotions || {}), ...(reelProject(r)?.emotions || {}) });
  modal(`<div class="wd-head"><h2 style="margin:0">Writing desk</h2><span class="muted wd-title">${esc(short(r.title, 70))}</span><span class="grow"></span><span class="muted wd-stats"></span></div>
    ${hasDraft ? `<div class="alert warn wd-draft" style="margin-top:8px;font-size:12px">You have unsaved writing from before. <button type="button" class="small wd-restore">Bring it back</button> <button type="button" class="ghost small wd-discard">Throw it away</button></div>` : ""}
    <div class="wd-bar">
      <button type="button" class="ghost small icon-only wd-undo" data-tip="Undo (⌘Z)" aria-label="Undo">↶</button>
      <button type="button" class="ghost small icon-only wd-redo" data-tip="Redo (⇧⌘Z)" aria-label="Redo">↷</button>
      <span class="wd-sep"></span>
      <button type="button" class="ghost small" data-ins="scene" data-tip="A new scene heading where the cursor is (every scene is numbered again)">＋ Scene</button>
      <button type="button" class="ghost small" data-ins="vo" data-tip="A voiceover line: what's spoken">VO:</button>
      <button type="button" class="ghost small" data-ins="text" data-tip="Words shown big on the video">On-screen:</button>
      <button type="button" class="ghost small" data-ins="visual" data-tip="What's shown in the scene (not spoken)">Visual:</button>
      <button type="button" class="ghost small" data-ins="pause" data-tip="A short pause in the voice (expressive voices)">Pause</button>
      <select class="wd-emo" data-tip="Put an emotion at the start of the line (expressive voices)" aria-label="Emotion"><option value="">Emotion…</option>${emos.map((e) => `<option>${esc(e)}</option>`).join("")}</select>
      <button type="button" class="ghost small" data-ins="split" data-tip="A split marker: ⑂ Split into clips cuts the script here">--- Split</button>
      <span class="wd-emoji-wrap"><button type="button" class="ghost small wd-emoji-btn" data-tip="Put in an emoji (or press ⌃⌘Space for all of them)" aria-label="Emoji">😀</button>
        <div class="wd-emoji" hidden>${WD_EMOJIS.map(([g, xs]) => `<div class="wd-eg"><span class="muted">${g}</span>${xs.split(" ").map((e) => `<button type="button" data-emoji="${e}">${e}</button>`).join("")}</div>`).join("")}
          <div class="muted" style="font-size:11px;margin-top:4px">All emojis: ⌃⌘Space</div></div></span>
      <span class="grow"></span>
      <button type="button" class="ghost small icon-only wd-find-btn" data-tip="Find and replace (⌘F)" aria-label="Find and replace">🔍</button>
      <button type="button" class="ghost small icon-only" data-size="-1" data-tip="Smaller text" aria-label="Smaller text">A−</button>
      <button type="button" class="ghost small icon-only" data-size="1" data-tip="Bigger text" aria-label="Bigger text">A+</button>
      <button type="button" class="ghost small wd-spell ${spell ? "on" : ""}" aria-pressed="${spell}" data-tip="Spellcheck on or off (off is quieter for Hindi and Hinglish)">abc✓</button>
    </div>
    <div class="wd-find" hidden><input class="wd-q" placeholder="Find" aria-label="Find"><input class="wd-r" placeholder="Replace with" aria-label="Replace with">
      <button type="button" class="ghost small wd-next">Next</button><button type="button" class="ghost small wd-rep">Replace</button><button type="button" class="ghost small wd-all">Replace all</button><span class="muted wd-found" style="font-size:12px"></span></div>
    <div class="wd-main">
      <aside class="wd-outline" aria-label="Scenes"><div class="wd-ol-h">Scenes</div><div class="wd-ol"></div></aside>
      <div class="wd-editor" style="font-size:${size}px"><div class="wd-doc" contenteditable="true" spellcheck="${spell}" role="textbox" aria-multiline="true" aria-label="Script" data-ph="Scene 1 (Hook): …"></div>
        <textarea name="script" hidden></textarea></div>
    </div>
    <div class="row" style="margin-top:10px;justify-content:space-between"><span class="muted" style="font-size:12px">⌘S saves · ⌘Z undo, ⇧⌘Z redo · drafts are kept on this Mac until saved</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button></span></div>`,
  (fd) => { const t = String(fd.get("script") ?? "");
    const done = () => { try { localStorage.removeItem(key); } catch { /* */ } const box = $("#r-script"); if (box) box.value = t; return true; };
    if (t === (r.script ?? "")) return done();
    return editStep(`Changed the script of “${short(r.title)}”`, `reels/${r.id}`, { script: t }, { script: r.script ?? "" }).then(done).catch(() => false); });
  const m = $("#modal"), root = $("#modal-body"), doc = $(".wd-doc", root), field = $('textarea[name="script"]', root), ed = $(".wd-editor", root);
  m.classList.add("wide", "script-pop");
  m.addEventListener("close", () => m.classList.remove("wide", "script-pop"), { once: true });

  // ---- the page: one line of the script per block, its parts shown in their own style (the text itself is unchanged)
  const lineHtml = (l) => {
    if (/^\s*(scene\b|#)/i.test(l)) return `<div class="dl dl-scene">${esc(l) || "<br>"}</div>`;
    if (/^\s*---\s*$/.test(l)) return `<div class="dl dl-split">${esc(l)}</div>`;
    const mm = /^(\s*)(vo|voice ?over|on-?screen|visual)(\s*:)/i.exec(l), os = mm && /^o/i.test(mm[2]), vis = mm && /^vi/i.test(mm[2]);
    const head = mm ? `${esc(mm[1])}<span class="tk ${vis ? "tk-vis" : os ? "tk-os" : "tk-vo"}">${esc(mm[2] + mm[3])}</span>` : "";
    const body = esc(mm ? l.slice(mm[0].length) : l)
      .replace(/^(\s*)(\([a-z][a-z0-9 _.-]*\))/i, '$1<span class="tk tk-emo">$2</span>')
      .replace(/\[pause[^\]]*\]/gi, (x) => `<span class="tk tk-pause">${x}</span>`);
    return `<div class="dl${vis ? " dl-vis" : os ? " dl-os" : mm ? " dl-vo" : ""}">${head}${body || (head ? "" : "<br>")}</div>`;
  };
  const getText = () => [...doc.childNodes].map((n) => n.nodeName === "BR" ? "" : n.nodeType === 1 && n.querySelector("div") ? n.innerText.replace(/\n$/, "") : n.textContent).join("\n");
  const lines = () => [...doc.childNodes];
  const offsetOf = (node, off) => {   // a place in the page as a count of characters into the script
    let total = 0;
    if (node === doc) { lines().slice(0, off).forEach((ln) => { total += (ln.textContent || "").length + 1; }); return Math.max(0, total - (off >= lines().length && off ? 1 : 0)); }
    for (const ln of lines()) {
      if (ln === node || ln.contains(node)) { const rg = document.createRange(); rg.setStart(ln, 0); rg.setEnd(node, off); return total + rg.toString().length; }
      total += (ln.textContent || "").length + 1;
    }
    return total;
  };
  const getSel = () => { const sl = getSelection(); if (!sl.rangeCount || !doc.contains(sl.anchorNode)) return lastSel;
    const a = offsetOf(sl.anchorNode, sl.anchorOffset), b = offsetOf(sl.focusNode, sl.focusOffset); return [Math.min(a, b), Math.max(a, b)]; };
  const deep = (el, o) => { const w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT); let n, last = null; while ((n = w.nextNode())) { last = n; if (o <= n.length) return [n, o]; o -= n.length; } return last ? [last, last.length] : [el, 0]; };
  const placeOf = (o) => { let acc = 0; for (const ln of lines()) { const L = (ln.textContent || "").length; if (o <= acc + L) return deep(ln, o - acc); acc += L + 1; } const ln = lines().at(-1); return ln ? deep(ln, (ln.textContent || "").length) : [doc, 0]; };
  const setSel = (a, b = a) => { const [n1, o1] = placeOf(a), [n2, o2] = placeOf(b), rg = document.createRange(); rg.setStart(n1, o1); rg.setEnd(n2, o2); const sl = getSelection(); sl.removeAllRanges(); sl.addRange(rg); lastSel = [a, b]; };
  let lastSel = [0, 0];
  const draw = (text, a, b = a) => { doc.innerHTML = text.split("\n").map(lineHtml).join(""); doc.classList.toggle("empty", !text); field.value = text; if (a != null) setSel(a, b); };
  // ---- undo and redo: the page keeps its own history (typing close together is one step)
  const hist = [{ text: saved, sel: [0, 0] }]; let hi = 0, lastPush = 0;
  const push = (text, sel, merge) => {
    if (hist[hi].text === text) { hist[hi].sel = sel; return; }
    hist.splice(hi + 1);
    if (merge && hi > 0 && Date.now() - lastPush < 900) hist[hi] = { text, sel }; else { hist.push({ text, sel }); hi = hist.length - 1; }
    lastPush = merge ? Date.now() : 0;
    buttons();
  };
  const buttons = () => { $(".wd-undo", root).disabled = hi === 0; $(".wd-redo", root).disabled = hi >= hist.length - 1; };
  const goTo = (k) => { if (k < 0 || k >= hist.length) return; hi = k; doc.focus(); draw(hist[k].text, ...hist[k].sel); lastPush = 0; buttons(); changed(); };
  const undo = () => goTo(hi - 1), redo = () => goTo(hi + 1);
  // ---- changes: typed (redrawn in place, the cursor kept), or made by a button
  const changed = () => { root.dispatchEvent(new Event("input", { bubbles: true })); clearTimeout(doc._t); doc._t = setTimeout(stats, 150); };
  let composing = false;
  const typed = () => { if (composing) return; const text = getText(), sel = getSel(); draw(text, ...sel); push(text, sel, true); changed(); };
  doc.addEventListener("compositionstart", () => { composing = true; });   // Hindi and other input methods: wait until the letter is finished
  doc.addEventListener("compositionend", () => { composing = false; typed(); });
  doc.addEventListener("input", (e) => { if (!e.isComposing) typed(); });
  const edit = (text, a, b = a) => { doc.focus(); draw(text, a, b); push(text, [a, b], false); changed(); };
  doc.addEventListener("paste", (e) => { e.preventDefault(); insert(e.clipboardData.getData("text/plain").replace(/\r\n?/g, "\n")); });
  doc.addEventListener("drop", (e) => e.preventDefault());
  doc.addEventListener("keyup", () => { lastSel = getSel(); }); doc.addEventListener("mouseup", () => { lastSel = getSel(); });
  doc.addEventListener("keydown", (e) => {
    const k = e.key.toLowerCase();
    if ((e.metaKey || e.ctrlKey) && k === "z") { e.preventDefault(); e.stopPropagation(); e.shiftKey ? redo() : undo(); }
    if ((e.metaKey || e.ctrlKey) && k === "y") { e.preventDefault(); e.stopPropagation(); redo(); }
    if (e.key === "Tab") { e.preventDefault(); insert("    "); }
  });
  $(".wd-undo", root).onclick = undo; $(".wd-redo", root).onclick = redo;

  const words = (t) => t.trim().split(/\s+/).filter(Boolean).length;
  // What's spoken: not scene headings, ---, On-screen: or Visual: lines, nor anything under a "# Notes" heading (sources, credits).
  const isNotes = (l) => /^\s*#+\s*notes\b/i.test(l);
  const notNotes = (ls) => { let inNotes = false; return ls.filter((l) => { if (/^\s*(scene\b|#)/i.test(l)) inNotes = isNotes(l); return !inNotes; }); };
  const spoken = (t) => notNotes(t.split("\n")).filter((l) => !/^\s*(scene\b|#|---|on-?screen\s*:|visual\s*:)/i.test(l)).map((l) => l.replace(/^\s*(vo|voice ?over)\s*:\s*/i, "").replace(/\[pause[^\]]*\]|\([a-z][^)]*\)/gi, "")).join(" ");
  const heads = (t) => { const out = []; let at = 0; t.split("\n").forEach((l, n) => { if (/^\s*(scene\b|#)/i.test(l)) out.push({ title: l.trim().replace(/^#+\s*/, ""), line: n, at }); at += l.length + 1; }); return out; };
  const stats = () => {
    const t = getText(), sec = Math.round(words(spoken(t)) / DESK_WPS);
    $(".wd-stats", root).textContent = `${words(t)} words · ${t.length} characters · about ${sec >= 60 ? `${Math.floor(sec / 60)} min ${sec % 60} s` : `${sec} s`} spoken`;
    const hs = heads(t), ls = t.split("\n");
    $(".wd-ol", root).innerHTML = hs.length ? hs.map((h, i) => { const body = ls.slice(h.line + 1, hs[i + 1]?.line ?? ls.length).join("\n");
      if (isNotes(ls[h.line])) return `<button type="button" class="wd-ol-i wd-ol-notes" data-at="${h.at}" data-line="${h.line}"><b>Notes</b><span class="muted">not spoken</span></button>`;
      return `<button type="button" class="wd-ol-i" data-at="${h.at}" data-line="${h.line}"><b>${esc(short(h.title, 34))}</b><span class="muted">${words(spoken(body))} words · ${Math.round(words(spoken(body)) / DESK_WPS)} s</span></button>`; }).join("")
      : `<div class="muted" style="font-size:12px">Start a line with “Scene” (＋ Scene) and the scenes show here.</div>`;
    $$(".wd-ol-i", root).forEach((b) => b.onclick = () => { doc.focus(); setSel(Number(b.dataset.at)); lines()[Number(b.dataset.line)]?.scrollIntoView({ block: "start", behavior: "smooth" }); });
    try { if (t !== saved) localStorage.setItem(key, t); else localStorage.removeItem(key); } catch { /* */ }
  };
  // ---- the toolbar
  const insert = (text, atLineStart = false) => {
    const t = getText(); let [a, b] = getSel();
    if (atLineStart) { a = b = t.lastIndexOf("\n", a - 1) + 1; }
    edit(t.slice(0, a) + text + t.slice(b), a + text.length);
  };
  const newLine = (text) => { const t = getText(), [a] = getSel(), before = t.slice(0, a); insert((before && !before.endsWith("\n") ? "\n" : "") + text); };
  const renumber = () => {   // every "Scene n" heading numbered again from 1, in order (the cursor stays where it was)
    let k = 0; const t = getText(), [a] = getSel(), fix = (x) => x.replace(/^(\s*)scene\s+\d+/gim, (y, sp) => `${sp}Scene ${++k}`);
    const before = fix(t.slice(0, a)), after = fix(t.slice(a));
    if (before + after !== t) { draw(before + after, before.length); hist[hi] = { text: before + after, sel: [before.length, before.length] }; field.value = before + after; changed(); }
  };
  $$("[data-ins]", root).forEach((b) => b.onclick = () => {
    const k = b.dataset.ins;
    if (k === "scene") { newLine(`${getText().trim() ? "\n" : ""}Scene 0: `); renumber(); }
    if (k === "vo") newLine("VO: ");
    if (k === "text") newLine("On-screen: ");
    if (k === "visual") newLine("Visual: ");
    if (k === "pause") insert(" [pause 0.6] ");
    if (k === "split") newLine("---\n");
  });
  $(".wd-emo", root).onchange = (e) => { if (e.target.value) insert(`(${e.target.value}) `, true); e.target.value = ""; };
  const pal = $(".wd-emoji", root);
  $(".wd-emoji-btn", root).onclick = (e) => { e.stopPropagation(); pal.hidden = !pal.hidden; };
  $$("[data-emoji]", pal).forEach((b) => b.onclick = () => { insert(b.dataset.emoji); pal.hidden = true; });
  root.addEventListener("click", (e) => { if (!e.target.closest(".wd-emoji-wrap")) pal.hidden = true; });
  $$("[data-size]", root).forEach((b) => b.onclick = () => { prefs.deskSize = Math.min(28, Math.max(12, (Number(prefs.deskSize) || 17) + Number(b.dataset.size))); savePrefs(); ed.style.fontSize = prefs.deskSize + "px"; });
  $(".wd-spell", root).onclick = (e) => { prefs.deskSpell = !(prefs.deskSpell !== false); savePrefs(); doc.spellcheck = prefs.deskSpell; e.currentTarget.classList.toggle("on", prefs.deskSpell); e.currentTarget.setAttribute("aria-pressed", String(prefs.deskSpell)); };
  // ---- find and replace (not case-sensitive)
  const fb = $(".wd-find", root), q = $(".wd-q", root), rp = $(".wd-r", root);
  const reOf = () => new RegExp(q.value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "gi");
  const found = () => { $(".wd-found", root).textContent = q.value ? `${(getText().match(reOf()) || []).length} found` : ""; };
  const next = () => { if (!q.value) return; const t = getText(), re = reOf(); re.lastIndex = getSel()[1]; let m0 = re.exec(t); if (!m0) { re.lastIndex = 0; m0 = re.exec(t); }
    if (m0) { doc.focus(); setSel(m0.index, m0.index + m0[0].length); getSelection().getRangeAt(0).startContainer.parentElement?.scrollIntoView({ block: "nearest" }); } };
  $(".wd-find-btn", root).onclick = () => { fb.hidden = !fb.hidden; if (!fb.hidden) { const [a, b] = getSel(); q.value = getText().slice(a, b) || q.value; q.focus(); found(); } };
  q.oninput = found; q.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); next(); } };
  $(".wd-next", root).onclick = next;
  $(".wd-rep", root).onclick = () => { const t = getText(), [a, b] = lastSel; if (q.value && t.slice(a, b).toLowerCase() === q.value.toLowerCase()) { edit(t.slice(0, a) + rp.value + t.slice(b), a + rp.value.length); } next(); found(); };
  $(".wd-all", root).onclick = () => { if (!q.value) return; const t = getText(), n = (t.match(reOf()) || []).length; edit(t.replace(reOf(), rp.value), 0); toast(`Replaced ${n}`); found(); };
  root.addEventListener("keydown", (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "f") { e.preventDefault(); $(".wd-find-btn", root).click(); }
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") { e.preventDefault(); e.stopPropagation(); root.querySelector('button[value="save"]').click(); }
  });
  $(".wd-restore", root)?.addEventListener("click", () => { edit(draft, 0); $(".wd-draft", root).remove(); });
  $(".wd-discard", root)?.addEventListener("click", () => { try { localStorage.removeItem(key); } catch { /* */ } $(".wd-draft", root).remove(); });
  draw(saved, null); buttons(); stats();
  setTimeout(() => { doc.focus(); setSel(0); }, 0);
}

function renderReel(light) {
  const r = reelFull(light.id);
  if (!r) { $("#main").innerHTML = `<div class="empty">Loading “${esc(light.title)}”…</div>`; return; }
  const p = reelProject(r) || { id: "", name: "?" };
  const site = siteOf(p.site);
  const scriptOnly = r.stage === "script";
  const ready = r.clips.filter((c) => c.status === "ready" || (!c.edit?.skip && clipMaker(c, site).here && tplOf(c.template_effective))).length;   // Compile can make the studio's own scenes first
  const fmt = r.format;
  clippingView = r.kind === "clipping"; clipReel = r;
  if (RE.reel !== r.id) Object.assign(RE, { reel: r.id, sel: r.clips[0]?.id || "final", btab: scriptOnly ? "script" : "scenes" });
  if (RE.sel !== "final" && !r.clips.some((c) => c.id === RE.sel)) RE.sel = r.clips[0]?.id || "final";
  const tabs = RE_TABS.filter(([k]) => !scriptOnly || ["scenes", "script", "style", "parts"].includes(k));
  if (!tabs.some(([k]) => k === RE.btab)) RE.btab = "scenes";
  const ci = r.clips.findIndex((c) => c.id === RE.sel), c = r.clips[ci];
  const total = r.clips.reduce((n, x) => n + (x.file ? editLength(x) : 0), 0);
  const names = (html) => html.replace(/(<summary>(?:(?!<\/summary>)[\s\S])*?)<span class="ep-hint">(?:(?!<\/summary>)[\s\S])*?<\/span>/g, "$1");   // Components: a section's name only
  const grp = (html, id) => html.replace(new RegExp(`<details class="(?:join-ed|thumb-ed)" id="${id}"`), `<details class="pd-sec" id="${id}"`);   // a section of Branding or Components
  const lookOn = RE.btab === "look" && KEEP_OPEN.has("br-look");   // the crop box is drawn on the video while Crop & watermark is open
  const tabBody = () => {
    if (RE.btab === "look") return `<div class="re-sec"><div class="row" style="gap:6px"><h3 class="re-h">Branding</h3>${help("How the finished video looks to viewers: what's cut off and the watermarks stamped on (Crop & watermark: the video shows the crop box while it's open), the captioned version, and the YouTube thumbnail. Captions and Thumbnail are about the finished video, so opening them shows it.")}</div>
      <details class="pd-sec" id="br-look"><summary>Crop &amp; watermark<span class="ep-hint">${r.crop ? "its own crop" : "the project's crop"} · ${esc(r.brand ? brandSummary(r.brand) : "the project's watermark")}</span></summary>${lookOn ? reelLookCard(r, p, fmt) : ""}</details>
      ${grp(captionSection(r), "cap-ed")}
      ${r.final ? grp(thumbSection(r, p), "thumb-ed") : `<details class="pd-sec" id="thumb-ed"><summary>YouTube thumbnail<span class="ep-hint">build first</span></summary><div class="muted" style="font-size:12px">Build the video first.</div></details>`}</div>`;
    if (RE.btab === "parts") return names(`<div class="re-sec"><div class="row" style="gap:6px"><h3 class="re-h">Components</h3>${help("What goes into the video besides its clips: the templates its scenes can use, the videos they can play behind them (BG tab), the audio (background music, music and voiceovers mixed in when you compile it), and its images (characters, places and things, from your images or made for it).")}</div>
      <details class="pd-sec" id="cmp-tpl"><summary>Templates</summary><div class="cmp-tpl" data-nodirty>
        <div class="muted" style="font-size:12px;margin-top:8px">The templates this video's scenes can use, next to the project's (${esc((p.templates || []).map(tplOf).filter(Boolean).map((t) => t.name).join(", ") || "none")}). A scene's template list shows only these and the project's.</div>
        ${tplChosen("data-vtpl", r.templates || [], "Templates this video uses")}
        <div class="row" style="margin-top:10px"><button type="button" class="cmp-tpl-save" disabled>Save</button></div></div></details>
      <details class="pd-sec" id="cmp-vid"><summary>Videos</summary>${videoCardsPanel(r.videos || [], { id: "vcards-ed", common: p.videos || [], projectId: p.id })}</details>
      ${scriptOnly ? "" : bgmSection(r)}
      ${scriptOnly ? "" : grp(soundSection(r), "snd-ed") || `<details class="pd-sec" id="snd-ed"><summary>Audio<span class="ep-hint">once clips have videos</span></summary><div class="muted" style="font-size:12px">Audio can be added once clips have videos.</div></details>`}
      <details class="pd-sec" id="cmp-story"><summary>Images</summary>
        <div class="row" style="gap:6px;margin-top:8px"><button type="button" class="ghost small cmp-from-img" data-tip="Add one of your images (Catalog → Images) to this video: a scene's Images tab can then use it">＋ From your images</button>
          <span class="muted" style="font-size:12px">A scene's Images tab offers only these and the project's.</span></div>
        ${storyPanel(r.images || [], { id: "story-ed", common: p.images || [], projectId: p.id })}</details></div>`);
    if (RE.btab === "publish") return publishInfo(r);
    if (RE.btab === "style") {
      const f = styleFields(r, projectSS(p), "the project", [...(p.templates || []), ...(r.templates || [])], true);
      const own = (ks) => ks.filter((k) => r[k] != null && r[k] !== "").length, hint = (ks) => own(ks) ? `${own(ks)} of its own` : "the project's";
      return `<div class="re-sec" id="video-style"><div class="row" style="gap:6px"><h3 class="re-h">Setup</h3>${help("How the studio makes this video: the narration's language and voice, words on the video, the template, how its scenes are made and their camera move, and the music. Empty = the project's (its page → Default settings → Voice & style). A scene can still choose its own maker and camera (Clip tab → Scene).")}</div>
      <details class="pd-sec" id="su-voice"><summary>Voice<span class="ep-hint">${hint(["language", "voice", "voice_style", "voice_model"])}</span></summary><div class="ss-grid">${f.language}${f.voice}${f.voice_style}${f.voice_model}</div></details>
      <details class="pd-sec" id="su-words"><summary>Subtitles<span class="ep-hint">${hint(["subtitles"])}</span></summary><div class="ss-grid">${f.subtitles}</div></details>
      <details class="pd-sec" id="su-scenes"><summary>Visuals<span class="ep-hint">${hint(["template", "camera", "maker", "music_mood", "sound"])}</span></summary><div class="ss-grid">${setupTemplate(r, p)}${f.camera}${f.maker}${f.music_mood}<label>Music (sound)</label><select data-vsound><option value="">${esc(`The template's`)}</option>${TPL().blocks.filter((b) => b.kind === "sound").map((b) => `<option value="${esc(b.id)}" ${r.sound === b.id ? "selected" : ""}>${esc(b.name)}${b.builtin ? "" : " (yours)"}</option>`).join("")}</select></div></details>
      <div class="row" style="margin-top:10px"><button type="button" id="vs-save" data-save disabled>Save</button></div></div>`;
    }
    return "";
  };
  // the player's own buttons, beside its crop (✂) and export (⬇): build this scene, copy its instructions, import a video, split it, trim, speed & sound
  const here = c && clipMaker(c, site).here, busyAll = MAKE_ALL.busy === r.id;
  const monIcons = !c ? "" : [
    here && !scriptOnly ? `<button type="button" class="ghost small icon-only c-make" ${c.rendering || busyAll ? "disabled" : ""} data-tip="${c.rendering ? "Building this scene on this Mac…" : "Build this scene: draw it from its template, pictures and words, and make it on this Mac"}" aria-label="Build this scene">${c.rendering ? "⏳" : "▶"}</button>` : "",
    here && !scriptOnly ? `<button type="button" class="ghost small icon-only c-spec" data-tip="Copy scene instructions: everything needed to make this scene (frame, words, pictures, template and its settings), to give to an AI model or agent" aria-label="Copy scene instructions">📋</button>` : "",
    scriptOnly ? "" : `<label class="ghost-btn small icon-only" data-tip="Import this clip's video from a file on your Mac" aria-label="Import a video file">📎<input type="file" accept="video/*" class="c-file" hidden></label>`,
    `<button type="button" class="ghost small icon-only c-split" data-tip="Split this scene into 2 clips" aria-label="Split this scene">⑂</button>`,
    `<button type="button" class="ghost small icon-only danger c-del" data-tip="Delete this clip" aria-label="Delete this clip">🗑</button>`,
    c.file && !scriptOnly ? `<button type="button" class="ghost small icon-only re-trim-btn ${RE.trim ? "on" : ""}" aria-pressed="${!!RE.trim}" data-tip="Trim, speed &amp; sound${editSummary(c) ? ": " + esc(editSummary(c)) : ""}" aria-label="Trim, speed and sound">⏱</button>` : ""].join("");
  const trimPanel = !scriptOnly && c?.file && RE.trim && !lookOn ? `<div class="clip-edit re-trim"><div class="row between"><b style="font-size:13px">Trim, speed &amp; sound</b><span class="muted" style="font-size:12px">${esc(editSummary(c))}</span></div>${editFields(c, true)}</div>` : "";
  const stage = () => {
    if (lookOn) return lookStage(r, p, fmt, c);
    if (c) return c.file && c.status !== "processing" ? clipView(c, p, fmt).replace('<span class="row" style="gap:4px"><button type="button" class="ghost small icon-only c-cropedit"', `<span class="row" style="gap:4px">${monIcons}<button type="button" class="ghost small icon-only c-cropedit"`) + trimPanel
      : `<div class="placeholder re-ph" style="aspect-ratio:${fmt === "landscape" ? "16/9" : "9/16"}">${c.status === "waiting" ? `Waiting for a new video in your downloads…${waitedMinutes(c) >= 1 ? ` (${waitedMinutes(c)} min)` : ""}` : c.status === "processing" ? "Reading the video…" : scriptOnly ? "Script only: no video yet" : "No video yet: press “Copy prompt & open”"}</div>` + (monIcons.trim() ? `<div class="clip-crop-bar re-mon-bar"><span></span><span class="row" style="gap:4px">${monIcons}</span></div>` : "");
    return r.final ? `<div class="final">${videoBox(`/${r.final_file}?b=${r.final_built}`, r.final_format === "landscape" ? "aspect-ratio:16/9" : "aspect-ratio:9/16")}</div>`
      : `<div class="placeholder re-ph" style="aspect-ratio:${fmt === "landscape" ? "16/9" : "9/16"}">Not built yet</div>`;
  };
  $("#main").innerHTML = `<div class="reel-ed ${fmt === "landscape" ? "wide" : ""}">
    <div class="re-top">
      <a href="/${esc(p.id)}" class="re-back" data-tip="Back to ${esc(p.name)}">←</a>${avatar(p, 22)}
      <input id="r-title" class="re-title" value="${esc(r.title)}" aria-label="Title">
      ${phaseBadge(r)}
      <span class="grow"></span>
      ${scriptOnly ? "" : `<button class="ghost small icon-only" id="open-dl" data-tip="Open this video's downloads folder in Finder" aria-label="Downloads folder">📥</button>`}
      <button class="ghost small icon-only" id="open-reel" data-tip="Open this video's folder in Finder" aria-label="Video folder">📂</button>
      <button class="ghost small icon-only" id="re-import" data-tip="Import: fill this video from JSON (made by an AI agent, or exported from another video), a JSON file, another video or a plain script" aria-label="Import">⤓</button>
      <button class="ghost small icon-only" id="re-export" data-tip="Export: this whole video as JSON (its setup, images, components and every scene), to keep, share or give an AI agent" aria-label="Export">⤒</button>
      ${scriptOnly ? `<button id="start-making">Start making clips</button>`
        : `<button class="ghost small icon-only" id="back-to-script" data-tip="Back to script only (nothing is deleted)" aria-label="Back to script only">📝</button>
          <button id="build" ${ready ? "" : "disabled"} data-tip="Join the ready scenes, in the board's order, with their voices, music, crop and watermarks, into the finished video${r.final ? " (again)" : ""}. It joins the build queue: one video is built at a time, and you can keep working meanwhile">🎬 Compile</button>`}
    </div>
    ${r.final_stale ? `<div class="err re-stale">Clips changed since the last build. Rebuild before posting.</div>` : ""}
    <div class="re-grid">
      <div class="re-clip ${lookOn ? "crop-ed" : ""}" ${c ? `data-clip="${esc(c.id)}"` : ""} ${lookOn ? `data-project="${esc(p.id)}" data-main data-shape="${esc(fmt)}" data-ratio="${SHAPES[fmt][1]}" data-src="${esc(shapeOfRatio(((c?.file && c) || r.clips.find((x) => x.file))?.width / ((c?.file && c) || r.clips.find((x) => x.file))?.height || SHAPES[fmt][1]))}"` : ""}>
        <section class="re-stage ${prefs.reBare ? "bare" : ""}">${stage()}
          <button type="button" class="tog re-eye" aria-pressed="${!prefs.reBare}" data-tip="${prefs.reBare ? "Show the crop box and watermarks on the video" : "Hide the crop box and watermarks, to see the video as it is"}" aria-label="Show or hide the crop and watermarks">👁</button></section>
        <section class="re-insp">
          <div class="re-insp-h">${c ? `${clippingView ? "Moment" : "Scene"} ${ci + 1} of ${r.clips.length}` : "Final video"}</div>
          <div class="re-body">${c ? clipTabs(clipInspector(r, c, ci, site, scriptOnly)) : finalInfo(r)}</div>
        </section>
      </div>
    </div>
    <div class="re-board">
      <nav class="re-tabs re-btabs" role="tablist" aria-label="The video">${tabs.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === RE.btab ? "on" : ""}" data-btab="${k}" aria-selected="${k === RE.btab}">${l}${k === "scenes" ? ` <span class="muted">${r.clips.length}</span>` : ""}</button>`).join("")}</nav>
      <div class="re-bpane" ${RE.btab === "scenes" ? "" : "hidden"}>
      <div class="re-pane-h">${clippingView ? "Moments" : "Scenes"} <span class="muted">${r.clips.length} · ${esc(FORMATS[fmt])}${total ? ` · about ${secs(total)} s` : ""}</span>
        ${scriptOnly ? "" : site?.local ? help(`Click a scene to work on it; drag to change the order (the video is joined in this order). This project's scenes are made on this Mac by ${site.name}, so there's no site to paste into: “Copy scene instructions” copies what's needed to make one, and 📎 adds a video you made. A scene can still be made on an online site (Scene → Made → Another video site or model…).`) : help(`Click a scene to work on it; drag to change the order (the video is joined in this order). Press “Copy prompt & open”, paste into ${site?.name || "the site"}, generate${fmt === "landscape" ? " in 16:9" : " in 9:16"}, then download: the studio picks up the new video by itself.`)}</div>
      <div class="rb-strip">${r.clips.map((x, i) => sceneCard(x, i, r)).join("")}
        <button type="button" class="rb-card rb-add" id="add-clip" data-tip="Add a clip at the end"><span class="rb-empty">＋</span><span class="rb-name">Add clip</span></button>
        ${scriptOnly ? "" : `<button type="button" class="rb-card rb-final ${RE.sel === "final" ? "on" : ""}" data-pick="final" data-tip="The finished video"><span class="rb-empty">🎬</span><span class="rb-name">Final video</span><span class="rb-sub">${r.final ? `${esc(r.final_duration)} s` : "not built"}</span></button>`}</div>
      </div>
      <div class="re-bpane re-script" ${RE.btab === "script" ? "" : "hidden"}>

        <div class="re-pane-h">Script ${help("Voiceover, on-screen text and notes, as plain text. Saved as script.md in the video's folder. ⑂ splits it into parts, one clip each.")}
          <span class="grow"></span><button type="button" class="ghost small" id="split-script" data-tip="Split the script into parts, one clip for each">⑂ Split into clips</button><button type="button" class="ghost small icon-only" id="script-full" data-tip="Writing desk: the script full screen, with tools for writing it" aria-label="Writing desk">⛶</button></div>
        ${r.kind === "clipping" ? `<input id="r-source" type="url" value="${esc(r.source_url || "")}" placeholder="Long video to clip: https://…" aria-label="Long video to clip">
          <input id="r-credit" value="${esc(r.credit || "")}" placeholder="Credit line${reelProject(r)?.credit ? ": " + esc(reelProject(r).credit) : ""}" aria-label="Credit line">` : ""}
        <textarea id="r-script" class="re-paper" placeholder="Hook, voiceover, on-screen text…">${esc(r.script)}</textarea>
        <button class="danger small" id="del-reel" style="margin-top:8px">Delete video</button>
      </div>
      ${["style", "look", "parts", "publish"].includes(RE.btab) ? `<div class="re-bpane re-body re-vbody">${tabBody()}</div>` : ""}
    </div></div>`;

  const field = (key, what) => (e) => editStep(`Changed the ${what} of “${short(r.title)}”`, `reels/${r.id}`,
    { [key]: key === "script" ? e.target.value : e.target.value.trim() }, { [key]: r[key] ?? "" }).catch(() => {});
  $("#r-title").onchange = (e) => editStep(`Renamed “${short(r.title)}” to “${short(e.target.value)}”`, `reels/${r.id}`, { title: e.target.value }, { title: r.title }).catch(() => {});
  $("#r-source")?.addEventListener("change", field("source_url", "long video's link"));
  $("#r-credit")?.addEventListener("change", field("credit", "credit line"));
  $("#r-script").onchange = field("script", "script");
  $("#start-making")?.addEventListener("click", () => editStep(`Started making “${short(r.title)}”`, `reels/${r.id}`, { stage: "making", script: $("#r-script").value },
    { stage: "script", script: r.script ?? "" }, pagePath(), false).catch(() => {}));
  $("#back-to-script")?.addEventListener("click", () => editStep(`Moved “${short(r.title)}” back to script`, `reels/${r.id}`, { stage: "script" }, { stage: r.stage || "making" }, pagePath(), false).catch(() => {}));
  $("#open-dl")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "downloads" }));
  $("#open-reel").onclick = () => call("POST", `reels/${r.id}/reveal`, { what: "reel" });
  $("#add-clip").onclick = () => { let cid = ""; act(`Added a clip to “${short(r.title)}”`, async () => { const x = await edit(`reels/${r.id}/clips`, { prompt: "" }); cid = x.id; RE.sel = cid; },
    () => call("DELETE", `reels/${r.id}/clips/${cid}`)).catch(() => {}); };
  $(".re-trim-btn")?.addEventListener("click", () => { RE.trim = !RE.trim; render(); });
  const ask = new URLSearchParams(location.search);
  if (ask.get("make") === "all" && !MAKE_ALL.busy) {   // the link form (for agents): run once, then drop it from the address
    history.replaceState(null, "", location.pathname);
    setTimeout(() => makeAllScenes(r.id, { build: ask.get("build") === "1", again: ask.get("again") === "1", voices: ask.get("voices") !== "0" }), 0);
  }
  $("#build")?.addEventListener("click", (e) => { e.target.disabled = true; e.target.textContent = "Compiling…"; compileVideo(r); });
  $("#re-import")?.addEventListener("click", () => importVideo(r));
  if (BUSY_BUILD(r.build?.state) && !(COMPILE.rid === r.id && COMPILE.timer)) { COMPILE.p = { ...r.build, steps: [] }; watchBuild(r.id); }
  $("#re-export")?.addEventListener("click", () => exportVideo(r));
  $("#reveal")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "final" }));
  $$("[data-export]").forEach((b) => b.onclick = () => exportCopy(r, b.dataset.export, b));
  $("#del-reel").onclick = async () => {
    if (confirm(`Delete "${r.title}"? Its folder and its downloads folder go with it, to Recently deleted (⚙ ▾), where you can restore it. Posts already on Instagram/YouTube stay there.`)) { await call("DELETE", `reels/${r.id}`); go(p.id); }
  };
  $(".re-eye").onclick = (e) => {   // what's drawn over the video: on or off (remembered)
    prefs.reBare = !prefs.reBare; savePrefs();
    $(".re-stage").classList.toggle("bare", prefs.reBare);
    e.currentTarget.setAttribute("aria-pressed", String(!prefs.reBare));
    e.currentTarget.dataset.tip = prefs.reBare ? "Show the crop box and watermarks on the video" : "Hide the crop box and watermarks, to see the video as it is";
  };
  $("#split-script")?.addEventListener("click", () => splitScript(r));
  $("#script-full")?.addEventListener("click", () => writingDesk(r));
  // tabs and the scene board
  $$("[data-btab]").forEach((b) => b.onclick = () => { RE.btab = b.dataset.btab; render(); });   // the video's tabs below
  $$(".cs-tabs [data-ctab]").forEach((b) => b.onclick = () => {   // the clip's tabs: shown at once (what you typed stays)
    RE.ctab = b.dataset.ctab;
    $$(".re-insp .cs-pane").forEach((x) => { x.hidden = x.id !== RE.ctab; });
    $$(".cs-tabs [data-ctab]").forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); });
  });
  const strip = $(".rb-strip");
  strip.addEventListener("click", (e) => {
    const b = e.target.closest("[data-pick]");
    if (!b) return;
    RE.sel = b.dataset.pick;
    render();
  });
  const order = r.clips.map((x) => x.id);
  const reorder = (o, label) => editStep(label, `reels/${r.id}/order`, { clip_ids: o }, { clip_ids: [...order] }).catch(() => {});
  strip.addEventListener("dragstart", (e) => { const b = e.target.closest?.(".rb-card[data-pick]:not(.rb-final)"); if (!b) return; e.dataTransfer.setData("text/x-clip", b.dataset.pick); e.dataTransfer.effectAllowed = "move"; b.classList.add("dragging"); hideTip(); });
  strip.addEventListener("dragend", () => $$(".rb-card.dragging, .rb-card.drop-before, .rb-card.drop-after").forEach((x) => x.classList.remove("dragging", "drop-before", "drop-after")));
  const spot = (e) => { const b = e.target.closest(".rb-card[data-pick]:not(.rb-final)"); if (!b) return null; const rr = b.getBoundingClientRect(); return { b, after: e.clientX > rr.left + rr.width / 2 }; };
  strip.addEventListener("dragover", (e) => {
    if (!e.dataTransfer.types.includes("text/x-clip")) return;
    e.preventDefault();
    $$(".drop-before, .drop-after").forEach((x) => x.classList.remove("drop-before", "drop-after"));
    const s = spot(e); if (s) s.b.classList.add(s.after ? "drop-after" : "drop-before");
  });
  strip.addEventListener("drop", (e) => {
    const id = e.dataTransfer.getData("text/x-clip"), s = spot(e);
    if (!id || !s || s.b.dataset.pick === id) return;
    e.preventDefault();
    const o = order.filter((x) => x !== id);
    o.splice(o.indexOf(s.b.dataset.pick) + (s.after ? 1 : 0), 0, id);
    if (o.join() !== order.join()) reorder(o, `Moved ${clipLabel(r.clips[order.indexOf(id)], order.indexOf(id))} in “${short(r.title)}”`);
  });
  // the sections: opening one is remembered; Crop & watermark draws (or takes away) the crop box on the video, and
  // Captions and Thumbnail show the finished video
  const seen = new Set(KEEP_OPEN);   // open as drawn: opening those again (keepOpen) isn't a change
  $$(".re-body details.pd-sec[id]").forEach((d) => d.addEventListener("toggle", () => {
    if (d.open === seen.has(d.id)) return;
    if (d.open) { seen.add(d.id); KEEP_OPEN.add(d.id); } else { seen.delete(d.id); KEEP_OPEN.delete(d.id); }
    if (d.id === "br-look") setTimeout(render, 0);
    else if (d.open && ["cap-ed", "thumb-ed"].includes(d.id) && r.final && RE.sel !== "final") { RE.sel = "final"; setTimeout(render, 0); }
  }));
  // the scene's voice plays with its clip's video (as Build mixes it: 0.15 s after the clip's start), pausing and
  // jumping with it
  VOICE_SYNC.stop();
  if (c?.voice?.file && c.file && !lookOn) $(".re-stage")?.addEventListener("play", (e) => { if (e.target.tagName === "VIDEO") voiceWith(e.target, c); }, true);
  wireReelLook(r, p);
  const vs = $("#video-style");
  if (vs) {
    const tp = $(".su-tpl-pick", vs);
    tp?.addEventListener("change", async (e) => {   // ＋ Add custom template…: pick one in a pop-up
      if (tp.value !== "__pick") { tp.dataset.prev = tp.value; return; }
      e.stopImmediatePropagation();
      tp.value = tp.dataset.prev || "";
      const id = await pickTemplate(`A template for “${short(r.title)}”`);
      if (!id) return;
      if (![...tp.options].some((o) => o.value === id)) { const o = new Option(tplOf(id)?.name || id, id); tp.querySelector('optgroup[label="Others"]').prepend(o); }
      tp.value = id; tp.dataset.prev = id;
      $("#vs-save").disabled = false; vs.classList.add("dirty");
    });
    vs.addEventListener("input", () => { $("#vs-save").disabled = false; vs.classList.add("dirty"); });
    vs.addEventListener("change", () => { $("#vs-save").disabled = false; vs.classList.add("dirty"); });
    $("#vs-save").onclick = () => { vs.classList.remove("dirty");
      editStep(`Changed the setup of “${short(r.title)}”`, `reels/${r.id}`, { ...readStyle(vs), sound: $("[data-vsound]", vs).value || null },
        { ...Object.fromEntries(SS_KEYS.map((k) => [k, r[k] ?? null])), sound: r.sound ?? null }, pagePath(), false).then(() => toast("Saved")).catch(() => vs.classList.add("dirty")); };
  }
  wireSound(r);
  wireBgm(r);
  wireCaptions(r);
  wireThumb(r);
  wireStory($("#story-ed"), `reels/${r.id}/images`, r.images || [], `“${short(r.title)}”`);
  const ct = $(".cmp-tpl");
  if (ct) {
    wireTplChosen(ct);
    const was = JSON.stringify(r.templates || []), now = () => $$("[data-vtpl]", ct).map((x) => x.value);
    ct.addEventListener("change", () => { const d = JSON.stringify(now()) !== was; $(".cmp-tpl-save", ct).disabled = !d; ct.closest("details").classList.toggle("dirty", d); });
    $(".cmp-tpl-save", ct).onclick = () => { ct.closest("details").classList.remove("dirty");
      editStep(`Changed the templates of “${short(r.title)}”`, `reels/${r.id}`, { templates: now() }, { templates: r.templates || [] }, pagePath(), false).then(() => toast("Saved")).catch(() => {}); };
  }
  wireVideoCards($("#vcards-ed"), `reels/${r.id}/videos`, r.videos || [], `“${short(r.title)}”`);
  $(".cmp-from-img")?.addEventListener("click", () => addFromImages(`reels/${r.id}/images`, `“${short(r.title)}”`));
  $$("[data-dash]").forEach((b) => b.onclick = () => { prefs["dash" + b.dataset.dash + "filter"] = "all"; openDash(b.dataset.dash, b.dataset.acc, r.id); });
  $$("[data-mark]").forEach((b) => b.onclick = () => markPosted(r, b.dataset.pl, b.dataset.acc, b.dataset.mark === "1"));
  $(".pub-mark")?.addEventListener("click", () => markPosted(r, "", "", true));
  $(".pub-unmark")?.addEventListener("click", () => markPosted(r, "", "", false));
  const el = $(".re-clip[data-clip]");
  if (!el || !c) return;
  const i = ci, base = `reels/${r.id}/clips/${c.id}`;
  const move = (d) => { const o = [...order]; [o[i], o[i + d]] = [o[i + d], o[i]]; reorder(o, `Moved ${clipLabel(c, i)} of “${short(r.title)}” ${d < 0 ? "earlier" : "later"}`); };
  $(".c-up", el) && ($(".c-up", el).onclick = () => move(-1));
  $(".c-down", el) && ($(".c-down", el).onclick = () => move(1));
  $(".c-prompt", el) && ($(".c-prompt", el).onchange = (e) => editStep(`Changed clip ${i + 1}'s ${r.kind === "clipping" ? "moment" : "idea"} in “${short(r.title)}”`, base, { prompt: e.target.value }, { prompt: c.prompt || "" }).catch(() => {}));
  wireEditFields($(".clip-edit .edit-fields", el), r, c, i);
  $(".c-desc", el) && ($(".c-desc", el).onchange = (e) => editStep(`Changed clip ${i + 1}'s note in “${short(r.title)}”`, base, { description: e.target.value }, { description: c.description || "" }).catch(() => {}));
  $(".c-split", el)?.addEventListener("click", () => splitClip(r, c, i));
  $$("[data-sc]", el).forEach((f) => f.addEventListener("change", () => {   // a scene's own narration, text, camera, length, maker
    const k = f.dataset.sc, v = readScene(el)[k];
    editStep(`Changed the ${k.replace(/_/g, " ")} of ${clipLabel(c, i)} in “${short(r.title)}”`, base, { [k]: v }, { [k]: c[k] ?? null }, pagePath(), false).catch(() => {});
  }));
  const ctRoot = $(".ct-box", el), ctT = tplOf(c.template_effective);
  if (ctRoot && ctT) {   // the template's settings changed for this scene only
    const ov = c.overrides || {};
    const blockAt = (k) => blockOf(ov[k] || ctT.slots[k]);
    const baseOf = (k) => ({ ...Object.fromEntries((blockAt(k)?.settings || []).map((x) => [x.key, x.default])), ...(ov[k] ? {} : ctT.settings?.[k] || {}) });
    const read = () => Object.fromEntries(TPL_SLOTS.filter((k) => $(`[data-ct-${k}]`, ctRoot)).map((k) => {
      const base = baseOf(k), cur = readBlockFields(ctRoot, blockAt(k), `ct-${k}`);
      return [k, Object.fromEntries(Object.entries(cur).filter(([kk, v]) => v !== base[kk]))];
    }).filter(([, d]) => Object.keys(d).length));
    const merged = () => { const r = read(); return Object.fromEntries(TPL_SLOTS.map((k) => [k, { ...(ov[k] ? {} : ctT.settings?.[k] || {}), ...(r[k] || {}) }])); };
    const pv = wirePreviewBox($(".tp-pv", ctRoot), () => { const pp = sceneParts(r, c, merged()); return [{ ...ctT.slots, ...ov }, merged(), pp.content.place || pp.content.text || pp.content.narration ? pp.content : null, pp.duration]; });
    ctRoot.addEventListener("input", (e) => {
      const sv = e.target.parentElement?.querySelector(".bs-v"); if (sv) sv.textContent = e.target.value + (sv.textContent.match(/\s.*$/)?.[0] || "");
      $(".ct-save", ctRoot).disabled = false; ctRoot.classList.add("dirty"); pv.refresh();
    });
    ctRoot.addEventListener("change", () => { $(".ct-save", ctRoot).disabled = false; ctRoot.classList.add("dirty"); pv.refresh(); });
    $(".ct-save", ctRoot).onclick = () => { ctRoot.classList.remove("dirty");
      editStep(`Changed the template's settings in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { template_settings: read() }, { template_settings: c.template_settings || {} }, pagePath(), false).then(() => toast("Saved for this scene")).catch(() => ctRoot.classList.add("dirty")); };
    $(".ct-reset", ctRoot)?.addEventListener("click", () => editStep(`Gave ${clipLabel(c, i)} the template's own settings again`, base, { template_settings: {} }, { template_settings: c.template_settings || {} }, pagePath(), false).catch(() => {}));
    $(".ct-spec-box", ctRoot).addEventListener("toggle", async (e) => {
      if (!e.target.open) return;
      const d = await fetch(`/api/${base}/template-spec`).then((x) => x.json()).catch(() => null);
      $(".ct-spec", ctRoot).textContent = d ? d.instructions : "Couldn't load the instructions.";
    });
  }
  $$("[data-ov]", el).forEach((f) => f.addEventListener("change", () => {   // a part of its template, for this scene only
    const ov = Object.fromEntries($$("[data-ov]", el).filter((x) => x.value).map((x) => [x.dataset.ov, x.value]));
    editStep(`Changed a part of the template in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { overrides: ov }, { overrides: c.overrides || {} }, pagePath(), false).catch(() => {});
  }));
  $(".c-name", el)?.addEventListener("dblclick", (e) => {   // rename: Enter or leaving the box keeps it, Esc doesn't; empty = "Clip <n>"
    e.preventDefault(); e.stopPropagation(); hideTip();
    const span = e.currentTarget, box = document.createElement("input");
    box.className = "c-name-in"; box.maxLength = 60; box.value = c.name || ""; box.placeholder = `Clip ${i + 1}`;
    span.replaceWith(box); box.focus(); box.select();
    let done = false;
    const finish = (keep) => {
      if (done) return; done = true;
      const name = box.value.trim();
      box.replaceWith(span);
      if (!keep || name === (c.name || "")) return;
      span.textContent = name || `Clip ${i + 1}`;
      editStep(`Renamed clip ${i + 1} of “${short(r.title)}”`, base, { name }, { name: c.name || "" }).catch(() => {});
    };
    box.addEventListener("keydown", (k) => { if (k.key === "Enter") { k.preventDefault(); finish(true); } if (k.key === "Escape") finish(false); k.stopPropagation(); });
    box.addEventListener("blur", () => finish(true));
    box.addEventListener("click", (k) => k.stopPropagation());
  });
  $(".c-make", el)?.addEventListener("click", async (e) => {   // draw the scene and have this Mac's renderer make it
    const parts = sceneParts(r, c);
    if (!parts) return toast("Pick a template for this scene first (Scene → Template).");
    if (parts.missing.length && !confirm(`This scene has no ${parts.missing.join(" or ")}, so that part will be left empty. Make it anyway?`)) return;
    const b = e.currentTarget; b.disabled = true; b.textContent = "⏳";
    const d = await renderScene(r, c, i);
    if (d) toast(`${clipLabel(c, i)} is made`);
    else { b.disabled = false; b.textContent = "▶"; }
  });
  $(".sp-more", el)?.addEventListener("click", () => { SP_MORE[c.id] = Math.min(10, $$('[data-pic="things"]', el).length + 1); KEEP_OPEN.add("cs-pics"); render(); });
  $$(".sp-morph", el).forEach((b) => b.onclick = () => { const k = `${c.id}:${b.dataset.mk}`; if (MORPH_OPEN.has(k)) MORPH_OPEN.delete(k); else MORPH_OPEN.add(k); KEEP_OPEN.add(b.dataset.mk === "place" ? "cs-bg" : "cs-pics"); render(); });
  wireMorphs(el, r, c, i, base);
  wireSceneBg(el, r, c, i, base);
  wireSceneTransition(el, r, c, i, base);
  $$(".sp-del", el).forEach((b) => b.onclick = () => { const n = Number(b.dataset.i), now = dropThing(c, n);
    editStep(`Took thing ${n + 1} out of ${clipLabel(c, i)}`, base, now, { images: c.images || {} }, pagePath(), false).catch(() => {}); });
  $$("[data-pic]", el).forEach((btn) => btn.addEventListener("click", async () => {   // this scene's own pictures, chosen in the picker
    const label = { place: "The place", characters: `Character ${Number(btn.dataset.i) + 1}`, things: `Thing ${Number(btn.dataset.i) + 1}` }[btn.dataset.pic];
    const v = await pickCard(r, { title: `${label} in ${clipLabel(c, i)}`, kind: btn.dataset.kind, noneLabel: "None" });   // the video's and project's cards
    if (v === null) return;
    btn.dataset.val = v;
    const now = { place: $('[data-pic="place"]', el) ? "" : c.images?.place || "", characters: [], things: [] };   // the place is in the BG tab (not drawn while it shows a video)
    $$("[data-pic]", el).forEach((f) => { const val = f.dataset.val; if (!val) return; if (f.dataset.pic === "place") now.place = val; else now[f.dataset.pic][Number(f.dataset.i)] = val; });
    const keptC = now.characters.map((v, k) => v ? k : -1).filter((k) => k >= 0);
    now.characters = now.characters.filter(Boolean);
    const sizes = $$(".sp-size", el).map((s) => Number(s.value)), kept = now.things.map((v, k) => v ? k : -1).filter((k) => k >= 0);
    now.things = now.things.filter(Boolean);
    now.thing_sizes = now.things.length ? kept.map((k) => sizes[k]) : sizes;   // each size stays with its thing
    const om = c.images?.morphs || {}, morphs = {};   // and each morph with its picture (a picture swapped keeps its slot's morph)
    if (now.place && om.place) morphs.place = om.place;
    keptC.forEach((k, n) => { if (om[`characters.${k}`]) morphs[`characters.${n}`] = om[`characters.${k}`]; });
    kept.forEach((k, n) => { if (om[`things.${k}`]) morphs[`things.${n}`] = om[`things.${k}`]; });
    if (Object.keys(morphs).length) now.morphs = morphs;
    editStep(`Changed the pictures in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: now }, { images: c.images || {} }, pagePath(), false).catch(() => {});
  }));
  $$(".sp-size", el).forEach((sel) => sel.addEventListener("change", () => {   // a thing's own size in this scene (50–200%)
    const own = c.images || {}, sizes = $$(".sp-size", el).map((s) => Number(s.value));
    editStep(`Changed a thing's size in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { images: { ...own, thing_sizes: sizes } }, { images: own }, pagePath(), false).catch(() => {});   // (its morphs stay: ...own)
  }));
  $(".vo-make", el)?.addEventListener("click", async (e) => {
    const b = e.currentTarget; b.disabled = true; b.textContent = "Speaking…";
    toast(`Making the voice of ${clipLabel(c, i)} on this Mac…`);
    const d = await call("POST", `${base}/voice`, {}).catch(() => null);
    b.disabled = false; b.textContent = d ? "🎙 Make it again" : (c.voice ? "🎙 Make it again" : "🎙 Make the voice");
    if (d) toast(`${clipLabel(c, i)} has its voice: ${d.voice?.duration} s${d.voice?.words ? `, ${d.voice.words.length} words timed` : ""}`);
  });
  $(".vo-play", el)?.addEventListener("click", (e) => {
    const b = e.currentTarget;
    if (auPlaying && auPlaying.dataset.id === "vo-" + c.id && !auPlaying.paused) { auPlaying.pause(); return; }
    dropAudio(auPlaying);
    auPlaying = new Audio("/user-data/" + c.voice.file.split("/").map(encodeURIComponent).join("/")); auPlaying.dataset.id = "vo-" + c.id;
    auPlaying.onplay = () => { b.textContent = "⏸"; }; auPlaying.onpause = () => { b.textContent = "▶"; };
    auPlaying.onended = () => { b.textContent = "▶"; const done = auPlaying; auPlaying = null; dropAudio(done); };
    auPlaying.play().catch(() => toast("Couldn't play it"));
  });
  $(".vo-lines", el)?.addEventListener("change", (e) => {
    const lines = readLines(e.target.value);
    editStep(`Changed the voice lines of ${clipLabel(c, i)}`, base, { lines: lines.length ? lines : null }, { lines: c.lines || null }, pagePath(), false).catch(() => {});
  });
  $(".vo-box [data-sc=intensity]", el)?.addEventListener("input", (e) => { $(".vo-int", el).textContent = e.target.value; });
  $(".sp-clear", el)?.addEventListener("click", () => {   // characters and things only: the background (BG tab) stays
    const own = c.images || {}, keep = own.place ? { place: own.place, ...(own.morphs?.place ? { morphs: { place: own.morphs.place } } : {}) } : {};
    editStep(`Cleared the images chosen for ${clipLabel(c, i)}`, base, { images: keep }, { images: own }, pagePath(), false).catch(() => {});
  });
  $(".c-spec", el)?.addEventListener("click", async () => {
    const spec = await call("GET", `${base}/template-spec`).catch(() => null);
    if (!spec) return;
    const sc = spec.scene || {}, f = spec.frame || {};
    const items = ["characters", "places", "things"].flatMap((k) => (sc[k] || []).map((x) => `- ${k.slice(0, -1)}: ${x.name}${x.notes ? ` (${x.notes})` : ""}${x.picture ? ` [picture: ${x.picture}]` : ""}`));
    const text = [`Scene for “${r.title}”: ${f.width}×${f.height}, ${f.fps} fps${sc.length_hint ? `, about ${sc.length_hint} s` : ""}`,
      sc.visual && `Visual: ${sc.visual}`, sc.narration && `Narration (${sc.language || "language not set"}${sc.voice ? `, voice ${sc.voice}` : ""}): ${sc.narration}`,
      sc.on_screen_text && `On-screen text: ${sc.on_screen_text}`, sc.camera_words && `Camera: ${sc.camera_words}`,
      items.length && `In it:\n${items.join("\n")}`, "", spec.instructions || ""].filter((x) => x !== false && x !== undefined && x !== null && x !== 0).join("\n");
    try { await navigator.clipboard.writeText(text.trim()); toast("Scene instructions copied"); }
    catch { toast("Couldn't copy. Open Scene → Change the template… → Instructions for this scene, and copy it from there."); }
  });
  $(".c-go", el)?.addEventListener("click", async () => {
    const site = clipMaker(c, siteOf(reelProject(r)?.site)).site;
    if (atLimit(site) && !confirm(`${site.name}: ${limitText(site)}, which is its limit. Make another anyway?`)) return;
    const latest = await call("POST", base, { prompt: $(".c-prompt", el).value });
    try { await navigator.clipboard.writeText(latest.full_prompt); toast("Prompt copied. Paste it into " + site.name); }
    catch { toast("Couldn't copy. Select the grey prompt text and copy it."); }
    window.open(site.url, "pixelstudios-" + site.id);
    await call("POST", `${base}/await`);
  });
  $(".c-cancel", el)?.addEventListener("click", () => call("POST", `${base}/cancel`));
  const ced = $(".clip-ed", el);
  if (ced) {
    const editing = (on) => {
      ced.classList.toggle("editing", on);
      $(".c-cropsave", ced).hidden = $(".c-cropcancel", ced).hidden = !on;
      $(".c-cropedit", ced).hidden = on;
    };
    let cropDirty = false, brandDirty = false;
    wireCrop(ced, () => { cropDirty = true; });
    const panel = $(".clip-brand .brand-panel", ced);
    const inherited = brandOf(reelProject(r), r, null);
    drawBrand(ced, brandOf(reelProject(r), r, c), false);
    const now = () => Object.fromEntries(EDGES.map((k) => [k, Number($(`[data-edge=${k}]`, ced).value) || 0]));
    $(".c-cropedit", ced).onclick = () => {
      editing(true);
      $(".clip-brand", ced).hidden = false;
      wireBrandPanel(panel, ced, c.brand, inherited, () => { brandDirty = true; });
    };
    $(".c-cropcancel", ced).onclick = () => { editing(false); render(); };
    $(".c-cropsave", ced).onclick = () => {
      editing(false);
      const body = {}, was = {};
      if (cropDirty) { body.crop = now(); was.crop = c.crop || null; }
      if (brandDirty) { body.brand = panel.value() ?? null; was.brand = c.brand ?? null; }
      if (!Object.keys(body).length) return render();
      editStep(`Changed clip ${i + 1}'s ${Object.keys(body).map((k) => k === "crop" ? "crop" : "watermark").join(" and ")} in “${short(r.title)}”`, base, body, was, pagePath(), false)
        .then(() => toast("Saved. Rebuild to use it.")).catch(() => {});
    };
    $(".c-cropreset", ced)?.addEventListener("click", () => editStep(`Gave clip ${i + 1} of “${short(r.title)}” the video's crop and watermark again`, base,
      { crop: null, brand: null }, { crop: c.crop ?? null, brand: c.brand ?? null }, pagePath(), false).catch(() => {}));
    $(".c-export", ced).onclick = (e) => exportCopy(r, "clip:" + c.id, e.target);
  }
  $(".c-del", el)?.addEventListener("click", () => modal(`<h2>Delete “${esc(clipLabel(c, i))}”?</h2>
    <p class="muted" style="margin:8px 0 0">${c.file ? "This clip and its video files" : "This clip"} move to <b>Recently deleted</b> (⚙ ▾), where you can restore ${c.file ? "them" : "it"}.</p>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" class="danger">🗑 Delete</button></div>`,
    () => call("DELETE", base).then(() => { toast(`Deleted ${clipLabel(c, i)}: it's in Recently deleted`); return true; }).catch(() => false)));
  $(".c-file", el)?.addEventListener("change", async (e) => {
    const f = e.target.files[0]; if (!f) return;
    toast("Adding " + f.name + "…");
    await call("POST", `${base}/upload`, f, { "X-Filename": encodeURIComponent(f.name) });
  });
}
// box: a storyPanel; path: reels/<rid>/images or projects/<pid>/images; whose: "the project “…”" or "“<video>”", for undo notes.
function wireStory(box, path, items, whose) {
  if (!box) return;
  $(".sa-go", box).onclick = () => {
    const name = $(".sa-name", box).value.trim(), kind = $(".sa-kind", box).value;
    if (!name) return toast("Give it a name.");
    let id = "";
    act(`Added “${name}” to the images of ${whose}`, async () => { const x = await call("POST", path, { kind, name, notes: "" }); id = x.id; }, () => call("DELETE", `${path}/${id}`)).catch(() => {});
  };
  $$(".story-card[data-story]", box).forEach((card) => {
    const x = items.find((y) => y.id === card.dataset.story), sp = `${path}/${x.id}`;
    const save = (k, v, label) => editStep(label, path, { id: x.id, [k]: v }, { id: x.id, [k]: x[k] }, pagePath(), false).catch(() => {});
    $(".sc-name", card).onchange = (e) => save("name", e.target.value, `Renamed “${x.name}” in the images of ${whose}`);
    $(".sc-kind", card).onchange = (e) => save("kind", e.target.value, `Changed what “${x.name}” is`);
    $(".sc-notes", card).onchange = (e) => save("notes", e.target.value, `Changed the description of “${x.name}”`);
    $(".sc-from", card)?.addEventListener("click", async () => {
      const id = await pickImage({ title: `A picture of “${x.name}”`, kind: x.kind });
      if (id) call("POST", `${sp}/image?from_image=${encodeURIComponent(id)}`, {}).then(() => toast(`“${x.name}” has its picture`)).catch(() => {});
    });
    $(".sc-file", card).onchange = async (e) => { const f = e.target.files[0]; if (f) await call("POST", `${sp}/image`, f, { "X-Filename": encodeURIComponent(f.name) }).catch(() => {}); };
    $(".sc-cancel", card)?.addEventListener("click", () => call("POST", `${sp}/cancel`).catch(() => {}));
    $(".sc-gen", card)?.addEventListener("click", () => cardGenDialog(path, x, "image"));
    $(".sc-del", card).onclick = () => confirm(`Remove “${x.name}” and its picture from these images? This can't be undone.`) && call("DELETE", sp).catch(() => {});
    $(".sc-make", card)?.addEventListener("click", () => {
      const sites = pageSites("images");
      modal(`<h2>Make a picture of “${esc(x.name)}”</h2>
        <div class="muted">The prompt (from its name and description) is copied and the site opens. Make the picture there and download it: the next picture downloaded from that site is used.</div>
        <label>Site</label><select name="site">${byPlace(sites, (s) => `<option value="${esc(s.id)}">${esc(s.name)}${limitOf(s) ? ` (${esc(limitText(s))})` : ""}</option>`)}</select>
        <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Copy prompt &amp; open the site</button></div>`,
      async (fd) => {
        const s = siteOf(fd.get("site"));
        if (atLimit(s) && !confirm(`${s.name}: ${limitText(s)}, which is its limit. Make another anyway?`)) return false;
        const d = await call("POST", `${sp}/await`, { site: s.id }).catch(() => null);
        if (!d) return false;
        try { await navigator.clipboard.writeText(d.prompt); toast(`Prompt copied: paste it into ${s.name}, then download the picture`); } catch { toast("Couldn't copy the prompt"); }
        window.open(s.url, "pixelstudios-" + s.id);
      });
    });
  });
}

// ------------------------------------------------------------ Resources → Templates: blocks and the templates made of them
// A block is a style and motion preset of one kind (layout, background, characters, big text, captions, camera,
// transition, sound); a template picks one per slot and may set their settings for itself. Built-in ones are part of the
// app (templates/); yours are copies in user-data/catalog/. The previews below play them with sample pictures.
const TPL = () => S.templates || { kinds: [], blocks: [], templates: [] };
const TPL_SLOTS = ["layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound"];
const DRAFT_BLOCKS = {};   // a block being made or changed, played in its preview before it's saved
const blockOf = (id) => DRAFT_BLOCKS[id] || TPL().blocks.find((b) => b.id === id);
const tplOf = (id) => TPL().templates.find((t) => t.id === id);
const kindName = (k) => (TPL().kinds.find(([x]) => x === k) || [k, k])[1];
const kindNote = (k) => (TPL().kinds.find(([x]) => x === k) || [])[2] || "";
const KIND_ICON = { layout: "▦", background: "🏞", character: "🧍", things: "◆", big_text: "T", captions: "💬", camera: "🎥", transition: "⇄", sound: "♪" };
const needsText = (n) => !n ? "" : [n.characters ? `${n.characters} character${n.characters === 1 ? "" : "s"}` : "no characters", n.place === "required" ? "a place picture" : n.place === "optional" ? "a place picture (optional)" : "",
  n.text === "required" ? "on-screen text" : n.text === "optional" ? "on-screen text (optional)" : ""].filter(Boolean).join(" · ");
const SAMPLE = { place: "/template-samples/place.svg", chars: ["/template-samples/character-a.svg", "/template-samples/character-b.svg"],
  things: ["/template-samples/thing-bird.svg", "/template-samples/thing-lotus.svg", "/template-samples/thing-pot.svg"],
  text: "The flute that stopped time", narration: "When the flute played, all of Vrindavan stood still to listen." };
const tpUsedBy = (id) => S.projects.filter((p) => p.template === id || (p.templates || []).includes(id));

// The menu along the top of Resources → Catalog (it was called Templates): templates, each kind of block, and your own audio and pictures.
const tpTabs = (tab) => TP_TABS.filter((k) => k !== "motion" && k !== "movements").map((k) => `<a href="${addr("templates", k)}" class="pt-tab ${k === tab || (k === "templates" && (tab === "motion" || tab === "movements")) ? "on" : ""}">${k === "templates" ? "▤ Templates" : k === "motion" ? "🎞 Template blocks" : k === "audios" ? "🎵 Audios" : k === "videos" ? "📹 Videos" : "🖼 Images"}
  <span class="pt-n">${k === "templates" ? TPL().templates.length : k === "motion" ? TPL().blocks.length : k === "audios" ? (S.audio || []).length : k === "videos" ? (S.videos || []).length : (S.images || []).length}</span></a>`).join("");
// Catalog → Audios / Images: the same files as Catalog → Audios / Images (one library), with adding,
// and Openverse for audio. Sound blocks pick a track from here; background blocks a picture.
function renderTemplateMedia(tab) {
  const audio = tab === "audios";
  if (tab === "videos") {
    $("#main").innerHTML = `
    <nav class="page-tabs" aria-label="Catalog"><span class="pt-title">${appIcon("templates", 22)} Catalog</span>${tpTabs(tab)}</nav>
    <div class="card"><div class="row" style="gap:6px"><h2>Videos</h2>
      ${help("Short videos to play behind a scene (a scene's BG tab → Video): uploaded, or free ones from Wikimedia Commons. Each is kept at the quality you choose, without sound, only the part you keep. A project or video picks the ones it uses (the project's Default settings → Videos, a video's Components → Videos); a scene offers only those.")}</div></div>
    ${videoLibrary()}`;
    wireVideoLibrary(); foldCards(); lazyMedia();
    return;
  }
  $("#main").innerHTML = `
    <nav class="page-tabs" aria-label="Catalog"><span class="pt-title">${appIcon("templates", 22)} Catalog</span>${tpTabs(tab)}</nav>
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${audio ? "Audios" : "Images"}</h2>
      ${help(audio ? "Your music, sound effects and voiceovers (the sites and models that make audio are in Connections → Audio). A template's Sound block can play one of them (its Track setting); otherwise one is picked by its mood. Find free ones with Openverse below."
        : "Your pictures: the same as Catalog → Images (adding one here adds it there too). A template's background block can show one of them (its Picture setting) instead of the scene's place, e.g. a logo backdrop for a title card.")}</div>
      <a href="${addr(audio ? "audio" : "images")}" class="small">Open in Connections → ${audio ? "Audio" : "Images"}</a></div></div>
    ${audio ? audioLibrary() : imageLibrary()}`;
  if (audio) wireAudioLibrary(); else wireImageLibrary();
  foldCards(); lazyMedia();
}
// ------------------------------------------------------------ ✎ Edit: one pop-up for a picture, a sound or a video
// Catalog → Images, Audios and Videos: each card has one ✎ Edit button. Its pop-up has tabs along the top: Details
// (name, description, source, aliases, tags; for audio its kind and note; licence and credit; Delete), Remove background
// (pictures) and Accuracy score. Where something came from is its source, not a tag; aliases are other names to find it
// by (a search it was saved from adds one by itself).
const MEDIA_KINDS = { images: ["picture", () => S.images || []], audio: ["sound", () => S.audio || []], videos: ["video", () => S.videos || []] };
const mediaOf = (kind, id) => MEDIA_KINDS[kind][1]().find((x) => x.id === id);
const SOURCE_NAMES = { commons: "Wikimedia Commons", openverse: "Openverse", lottiefiles: "LottieFiles", upload: "Uploaded", code: "SVG code", thumbnail: "Kept thumbnail", "background removal": "Background removal" };
const sourceName = (x) => SOURCE_NAMES[x.source] || x.source || "";
const mediaText = (x) => [x.name, x.description, ...(x.aliases || []), sourceName(x), x.credit, x.creator, ...(x.tags || [])].filter(Boolean).join(" ");   // what a search looks through
// The tab Edit opens on, per kind, so a second Edit opens where you were.
const ME_TAB = {};
function mediaEdit(kind, id, tab) {
  const x = mediaOf(kind, id);
  if (!x) return;
  const what = MEDIA_KINDS[kind][0], img = kind === "images";
  const canCut = img && !x.parent && x.kind === "picture";
  const tabs = [["details", "Details"], ...(img && (x.rig || []).length ? [["moves", "Movements"]] : []), ...(canCut ? [["cutout", "Remove background"]] : []), ["score", "Accuracy score"]];
  let on = tab || ME_TAB[kind] || "details";
  if (!tabs.some(([k]) => k === on)) on = "details";
  const pic = img ? `<img class="me-pic ${x.kind === "svg" ? "is-svg" : ""}" src="/${esc(x.url)}" alt="">` : kind === "videos" && x.poster_url ? `<img class="me-pic" src="${esc(vidPoster(x))}" alt="">` : "";
  const info = [kind === "audio" ? `${audKind(x)[0]} ${audKind(x)[1]} · ${secs(x.duration)} s` : "", kind === "videos" ? `${secs(x.duration)} s · ${vqName(x.quality)} · ${mbOf(x.size)}` : "",
    x.license ? `Licence: ${esc(x.license_name || String(x.license).toUpperCase())}` : "", x.parent ? `No background, cut from “${esc(mediaOf("images", x.parent)?.name || "its picture")}”` : ""].filter(Boolean);
  modal(`<div class="me-head">${pic}<div><h2 style="margin:0">${esc(x.name)}</h2><div class="muted" style="font-size:12px">${info.join(" · ") || esc(what)}</div></div></div>
    <nav class="re-tabs imp-tabs" role="tablist" aria-label="Edit">${tabs.map(([k, l]) => `<button type="button" role="tab" class="re-tab ${k === on ? "on" : ""}" data-me="${k}" aria-selected="${k === on}">${l}</button>`).join("")}</nav>
    <div class="me-pane" data-mp="details" ${on === "details" ? "" : "hidden"}>
      <label>Name</label><input name="name" maxlength="80" required value="${esc(x.name)}">
      <label>Description <span class="muted" style="font-weight:400">what it shows; sent with it for an accuracy score</span></label><textarea name="description" rows="3" maxlength="2000" placeholder="e.g. A red horseshoe magnet with N and S on its ends, drawn in a bold glossy style">${esc(x.description || "")}</textarea>
      <div class="me-two"><div><label>Source <span class="muted" style="font-weight:400">where it came from</span></label><input name="source" maxlength="120" value="${esc(x.source || "")}" placeholder="e.g. upload, commons, openverse, a site's name">${x.landing ? `<a href="${esc(x.landing)}" target="_blank" rel="noopener" class="small">Its page ↗</a>` : ""}</div>
        ${kind === "audio" ? `<div><label>Kind</label><select name="kind">${[["music", "🎵 Music"], ["effect", "🔊 Sound effect"], ["voice", "🎙 Voiceover"]].map(([k, l]) => `<option value="${k}" ${(x.kind || "music") === k ? "selected" : ""}>${l}</option>`).join("")}</select></div>` : ""}</div>
      <label>Aliases <span class="muted" style="font-weight:400">other names to find it by, one per line (what it was searched as is added by itself)</span></label><textarea name="aliases" rows="2" placeholder="e.g. horseshoe magnet">${esc((x.aliases || []).join("\n"))}</textarea>
      <label>Tags</label>${tagEditor("tags", (x.tags || []).join(", "))}
      <label class="check" style="margin-top:10px" data-tip="Hidden: left out of lists and pickers (Show hidden shows it). What already uses it keeps it."><input type="checkbox" name="hidden" ${x.hidden ? "checked" : ""}> Hidden${x.parent ? ` <span class="muted" style="font-weight:400">(a copy without its background: picked through “${esc(mediaOf("images", x.parent)?.name || "its picture")}”)</span>` : ""}</label>
      ${kind === "audio" ? `<label>Note</label><input name="note" maxlength="200" value="${esc(x.note || "")}" placeholder="e.g. licence: Pixabay, no credit needed">` : ""}
      ${x.credit ? `<label>Credit line</label><div class="row" style="gap:8px;align-items:flex-start"><div class="muted grow" style="font-size:12px">${esc(x.credit)}</div><button type="button" class="ghost small me-credit">Copy</button></div>` : ""}
      <div class="row between" style="margin-top:16px"><button type="button" class="ghost danger me-del">Delete</button><span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" data-save>Save</button></span></div>
    </div>
    ${img && (x.rig || []).length ? `<div class="me-pane" data-mp="moves" ${on === "moves" ? "" : "hidden"}>${movesPanel(x)}</div>` : ""}
    ${canCut ? `<div class="me-pane" data-mp="cutout" ${on === "cutout" ? "" : "hidden"}>${cutoutPanel(x)}</div>` : ""}
    <div class="me-pane" data-mp="score" ${on === "score" ? "" : "hidden"}>${scorePanel(kind, x)}</div>`,
  async (fd) => {
    const body = { name: String(fd.get("name") || "").trim() || x.name, description: String(fd.get("description") || ""), source: String(fd.get("source") || "").trim(),
      aliases: String(fd.get("aliases") || "").split("\n").map((t) => t.trim()).filter(Boolean), tags: String(fd.get("tags") || ""), hidden: fd.get("hidden") === "on",
      ...(kind === "audio" ? { kind: String(fd.get("kind")), note: String(fd.get("note") || "") } : {}) };
    const was = { name: x.name, description: x.description || "", source: x.source || "", aliases: x.aliases || [], tags: x.tags || [], hidden: !!x.hidden, ...(kind === "audio" ? { kind: x.kind || "music", note: x.note || "" } : {}) };
    return editStep(`Changed the ${what} “${x.name}”`, `${kind}/${id}`, body, was, location.pathname, false).then(() => true).catch(() => false);
  });
  const root = $("#modal-body"), m = $("#modal");
  m.classList.add("wide");
  m.addEventListener("close", () => m.classList.toggle("wide", false), { once: true });
  wireTagEditors(root);
  $$("[data-me]", root).forEach((b) => b.onclick = () => {
    on = ME_TAB[kind] = b.dataset.me;
    $$("[data-me]", root).forEach((t) => { t.classList.toggle("on", t === b); t.setAttribute("aria-selected", String(t === b)); });
    $$(".me-pane", root).forEach((p) => { p.hidden = p.dataset.mp !== on; });
  });
  if ($(".mv-box", root)) wireMovesPanel(root, x);
  $(".me-credit", root)?.addEventListener("click", () => navigator.clipboard.writeText(x.credit).then(() => toast("Credit copied"), () => toast("Couldn't copy")));
  $(".me-del", root).onclick = async () => {
    if (!confirm(`Delete “${x.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    const r = await fetch(`/api/${kind}/${id}`, { method: "DELETE" }), d = await r.json().catch(() => ({}));
    if (r.status === 409 && confirm(d.error)) await call("DELETE", `${kind}/${id}?force=1`).catch(() => {});
    else if (!r.ok && r.status !== 409) return showError(d.error || "Couldn't delete it");
    await refresh(true);
    MODAL.dirty = false; m.close();
  };
  if (canCut) wireCutoutPanel($(".me-pane[data-mp=cutout]", root), x, () => {});
  wireScorePanel($(".me-pane[data-mp=score]", root), kind, x);
}

// ---- Remove background: with a connection from Connections → Background removal. A model on this Mac does it at once;
// a website or open API is opened, and the next picture downloaded from it (or one added by hand) is kept.
const siteMedia = (x) => x?.media?.length ? x.media : ["image"];   // what a scorer or remover works on
const removers = (medium = "image") => sitesOfKind("background-removal").filter((s) => siteMedia(s).includes(medium));
const scorersFor = (kind) => sitesOfKind("scoring").filter((s) => siteMedia(s).includes(kind === "images" ? "image" : kind === "audio" ? "audio" : "video"));
// What a connection picked in a list is (2026-11-29): where it runs, its plan, its note, its limit, its last Test or
// whether it's running, and a link to it in Connections. Shown under each tool list (Remove background, Accuracy score,
// Generate).
function connInfo(id) {
  const x = siteOf(id);
  if (!x) return "";
  const lm = x.local ? (S.local_models || []).find((m) => m.id === x.id) : null, t = lm ? lm.last_test : x.last_test;
  const where = x.local ? "On this Mac" : x.type === "api" ? "Open API" : "Website";
  const state = lm ? `<span class="badge ${lm.status === "running" ? "ready" : lm.status === "error" ? "error" : ""}">${esc(lm.status || "stopped")}</span>` : "";
  const test = t ? `<span class="${t.ok ? "" : "err"}">${t.ok ? "✓" : "✕"} last Test ${esc(fmtDate(t.at))}${t.ms != null ? ` (${Math.round(t.ms)} ms)` : ""}${!t.ok && (t.error || t.message) ? `: ${esc(short(t.error || t.message, 90))}` : ""}</span>` : `<span class="muted">${x.local || x.type === "api" ? "not tested yet" : ""}</span>`;
  return `<div class="conn-info"><div class="row" style="gap:6px;flex-wrap:wrap"><b>${esc(x.name)}</b><span class="badge">${where}</span>${x.plan ? `<span class="badge">${esc(x.plan)}</span>` : ""}${state}
      ${limitOf(x) ? `<span class="muted">${esc(limitText(x))}</span>` : ""}<span class="grow"></span><a class="small" href="${addr(connPageOf(x))}" data-tip="Open it in Connections (its card has Test, settings and more)">In Connections ↗</a>${!x.local && x.url ? `<a class="small" href="${esc(x.url)}" target="_blank" rel="noopener">Its page ↗</a>` : ""}</div>
    ${x.note ? `<div class="muted">${esc(short(x.note, 300))}</div>` : ""}${test ? `<div style="margin-top:2px">${test}</div>` : ""}</div>`;
}
const connOptions = (list) => {   // on this Mac first, then open APIs, then websites
  const g = [["On this Mac", list.filter((s) => s.local)], ["Open APIs", list.filter((s) => !s.local && s.type === "api")], ["Websites", list.filter((s) => !s.local && s.type !== "api")]].filter(([, xs]) => xs.length);
  return g.map(([l, xs]) => `<optgroup label="${l}">${xs.map((s) => `<option value="${esc(s.id)}">${esc(s.name)}</option>`).join("")}</optgroup>`).join("");
};
function cutoutPanel(x) {
  const have = (S.images || []).filter((y) => y.parent === x.id), list = removers(), wait = x.cutout_wait;
  return `<div class="muted" style="font-size:13px;margin:8px 0">Cuts “${esc(x.name)}” out of its background, so it can be a prop (a scene's thing or character). The result is kept as a new picture with the same name, tagged <b>no background</b> and with the connection's name, and <b>hidden</b>: lists show only this picture, and choosing it “without its background” uses the cut-out.</div>
    ${have.length ? `<div class="cut-have">${have.map((y) => `<figure><img src="/${esc(y.url)}" alt=""><figcaption>Cut out ${esc(fmtDate(y.created))}${y.tags?.[1] ? ` by ${esc(y.tags[1])}` : ""}</figcaption></figure>`).join("")}</div>` : ""}
    ${wait ? `<div class="alert warn cut-wait" style="margin:8px 0">Waiting for the picture from <b>${esc(siteOf(wait.site)?.name || wait.site)}</b>: remove the background there and download the result; it's picked up from your Downloads. <button type="button" class="ghost small cut-stop">Stop waiting</button></div>` : ""}
    ${list.length ? `<label>Remove it with</label><select class="cut-via" name="cut-via"><option value="">Choose a background remover…</option>${connOptions(list)}</select>
      <div class="muted cut-about" style="font-size:12px;margin-top:4px"></div>
      <div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><button type="button" class="cut-go" disabled>Remove background</button>
        <label class="ghost-btn small" style="cursor:pointer">Add the result by hand…<input type="file" class="cut-file" accept="image/png,image/webp,image/gif" hidden></label><span class="muted cut-note" style="font-size:12px"></span></div>`
    : `<div class="empty">No background removers for pictures yet: add one in <a href="/connections/image/background-removal">Connections → Image based → Background removal</a> (Apple Vision runs on this Mac).</div>`}`;
}
function wireCutoutPanel(box, x, onDone) {
  if (!box) return;
  const go = $(".cut-go", box), note = $(".cut-note", box);
  box.addEventListener("change", (e) => {
    if (e.target.name !== "cut-via") return;
    const s = siteOf(e.target.value);
    go.disabled = !s;
    if ($(".cut-about", box)) $(".cut-about", box).innerHTML = s ? `<div class="muted" style="margin-bottom:4px">${s.local ? "Done at once, on this Mac." : "It opens in a new tab: remove the background there and download the result."}</div>${connInfo(s.id)}` : "";
  });
  $(".cut-stop", box)?.addEventListener("click", () => call("POST", `images/${x.id}/cutout/cancel`).then(() => { $(".cut-wait", box)?.remove(); }).catch(() => {}));
  const done = (im) => { toast(`Saved “${im.name}” without its background (hidden)`); onDone(im); };
  go?.addEventListener("click", async () => {
    const via = $(".cut-via", box)?.value;
    if (!via) return;
    go.disabled = true; note.textContent = siteOf(via)?.local ? "Removing the background on this Mac…" : "";
    note.classList.remove("err");
    const d = await call("POST", `images/${x.id}/cutout`, { via }).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    go.disabled = false;
    if (!d) return;
    note.textContent = "";
    if (d.image && !d.waiting) return done(d.image);
    window.open(d.url, "_blank", "noopener");
    note.textContent = `${siteOf(via)?.name || "The site"} is open: remove the background there and download the result. It's picked up from your Downloads (or add it by hand).`;
    const t0 = Date.now(), seen = new Set((S.images || []).filter((y) => y.parent === x.id).map((y) => y.id));
    const tick = setInterval(() => {   // the watcher keeps it; the page hears of it on its next refresh
      const im = (S.images || []).find((y) => y.parent === x.id && !seen.has(y.id));
      if (im) { clearInterval(tick); note.textContent = ""; done(im); }
      else if (!document.body.contains(box)) clearInterval(tick);
      else if (Date.now() - t0 > 30 * 60 * 1000) { clearInterval(tick); showError(`No picture came from ${siteOf(via)?.name || "the site"} in 30 minutes: download it there and add it by hand, or try another remover.`); }
    }, 1500);
  });
  $(".cut-file", box)?.addEventListener("change", async (e) => {
    const f = e.target.files[0]; if (!f) return;
    const via = $(".cut-via", box)?.value || x.cutout_wait?.site || "";
    note.textContent = "Adding it…";
    note.classList.remove("err");
    const d = await call("POST", `images/${x.id}/cutout/upload?via=${encodeURIComponent(via)}`, f, { "X-Filename": encodeURIComponent(f.name) }).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    if (d) note.textContent = "";
    if (d?.image) done(d.image);
  });
}
// The picture to use when one is wanted without its background: itself when it has none (an SVG, an animation, a see-through
// PNG), else its cut-out; with none yet, a pop-up offers to remove it (null when that's cancelled or still being made).
function noBgOf(id) {
  const x = mediaOf("images", id);
  if (!x || x.transparent === true || x.kind !== "picture") return Promise.resolve(id);
  const have = (S.images || []).filter((y) => y.parent === id).sort((a, b) => (b.created || "").localeCompare(a.created || ""))[0];
  if (have) return Promise.resolve(have.id);
  return new Promise((resolve) => {
    let got = null;
    modal(`<h2>Remove the background of “${esc(x.name)}”?</h2><div class="muted" style="font-size:13px">It has a background, and there's no copy of it without one yet. Pick how to remove it: the copy is kept (hidden) and used here.</div>
      <div class="cut-pop">${cutoutPanel(x)}</div>
      <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button type="button" class="ghost cut-anyway">Use it with its background</button></div>`, () => {});
    const m = $("#modal"), root = $("#modal-body");
    root.dataset.nodirty = "1"; m.classList.add("wide");
    m.addEventListener("close", () => { m.classList.toggle("wide", false); resolve(got); }, { once: true });
    $(".cut-anyway", root).onclick = () => { got = id; m.close(); };
    wireCutoutPanel($(".cut-pop", root), x, (im) => { got = im.id; m.close(); });
  });
}

// ---- Accuracy score: how well it matches its name and description, judged by a connection from Connections → Scoring.
// A scorer on this Mac is asked at once; a website or open API is opened with the name and description copied, and what
// it said is pasted back and kept.
function scorePanel(kind, x) {
  const list = scorersFor(kind), past = x.accuracy || [], what = MEDIA_KINDS[kind][0];
  return `<div class="muted" style="font-size:13px;margin:8px 0">Sends its name${x.description ? " and description" : ""} with the ${MEDIA_KINDS[kind][0]} to a scorer, and keeps what it says.${x.description ? "" : " <b>Add a description in Details first</b> for a fairer score."}</div>
    ${past.length ? `<div class="sc-past">${past.map((s) => `<details class="clip-prompt sc-row"><summary><b>${s.score != null ? esc(String(+Number(s.score).toFixed(3))) : "—"}</b> by ${esc(s.by_name || s.by)} · ${esc(fmtDate(s.at))}</summary><pre class="sc-out">${esc(s.output)}</pre></details>`).join("")}</div>` : ""}
    ${list.length ? `<label>Score with <span class="muted" style="font-weight:400">scorers for ${what}s</span></label><select class="sc-via"><option value="">Choose a scorer…</option>${connOptions(list)}</select>
      <div class="sc-about"></div>
      <div class="sc-site" hidden><div class="row" style="gap:8px;margin-top:8px"><button type="button" class="ghost small sc-open">Copy name &amp; description, open it ↗</button></div>
        <label>What it said</label><textarea class="sc-out-in" rows="3" placeholder="Paste its score or answer, e.g. 0.82"></textarea></div>
      <div class="row" style="gap:8px;margin-top:10px"><button type="button" class="sc-go" disabled>Score it</button><span class="muted sc-note" style="font-size:12px"></span></div>`
    : `<div class="empty">No scorers for ${what}s yet: see <a href="/connections/${kind === "images" ? "image" : kind === "audio" ? "audio" : "video"}/scoring">Connections → ${kind === "images" ? "Image" : kind === "audio" ? "Audio" : "Video"} based → Scoring</a>.</div>`}`;
}
function wireScorePanel(box, kind, x) {
  const via = $(".sc-via", box);
  if (!via) return;
  const go = $(".sc-go", box), note = $(".sc-note", box), text = `${x.name}${x.description ? ". " + x.description : ""}`;
  via.onchange = () => { const s = siteOf(via.value); $(".sc-site", box).hidden = !s || !!s.local; go.disabled = !s; go.textContent = s?.local ? "Score it now" : "Keep this score"; $(".sc-about", box).innerHTML = s ? connInfo(s.id) : ""; };
  $(".sc-open", box).onclick = () => { navigator.clipboard.writeText(text).catch(() => {}); window.open(siteOf(via.value)?.url, "_blank", "noopener"); toast("Name and description copied: upload the file there and paste it"); };
  go.onclick = async () => {
    const s = siteOf(via.value);
    if (!s.local && !$(".sc-out-in", box).value.trim()) return toast("Paste what it said first");
    go.disabled = true; note.textContent = s.local ? `Asking ${s.name}…` : "";
    note.classList.remove("err");
    const d = await call("POST", `${kind}/${x.id}/score`, { via: s.id, ...(s.local ? {} : { output: $(".sc-out-in", box).value }) }).catch((e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; });
    go.disabled = false;
    if (!d) return;
    note.textContent = "";
    toast(`Score kept${d.score.score != null ? `: ${+Number(d.score.score).toFixed(3)}` : ""}`);
    const fresh = mediaOf(kind, x.id) || { ...x, accuracy: d.accuracy };
    box.innerHTML = scorePanel(kind, { ...fresh, accuracy: d.accuracy });
    wireScorePanel(box, kind, { ...fresh, accuracy: d.accuracy });
  };
}
// ------------------------------------------------------------ Catalog → Videos
// Short videos kept to play behind a scene (its BG tab). Each comes in at the quality chosen (a darkened or blurred
// background needs only 480 or 720), as MP4 without sound, only the part wanted (start, length). From Wikimedia Commons
// the smallest of its own copies that's still good enough is downloaded. Projects and videos list the ones they use
// (Default settings → Videos; Components → Videos); a scene's BG tab offers only those.
const VQ_LABEL = { original: "Original (largest file)", 1080: "1080p", 720: "720p (good for most)", 480: "480p (enough for a dark or blurred background)", 360: "360p (smallest)" };
const VQ = { quality: "720", start: "", length: "" };   // how new videos come in (uploads and Commons)
const vidOf = (id) => (S.videos || []).find((x) => x.id === id);
const vidUrl = (v) => "/" + String(v.url).split("/").map(encodeURIComponent).join("/");
const vidPoster = (v) => v.poster_url ? "/" + String(v.poster_url).split("/").map(encodeURIComponent).join("/") : "";
const mbOf = (n) => n >= 1e6 ? `${(n / 1e6).toFixed(n >= 1e7 ? 0 : 1)} MB` : `${Math.max(1, Math.round((n || 0) / 1e3))} KB`;
const vqName = (q) => q === "original" ? "original" : `${q}p`;
const vidTagsOf = (x) => ["video", x.source === "commons" ? "wikimedia commons" : x.source === "upload" ? "uploaded" : sourceName(x).toLowerCase(), ...(x.tags || [])].filter(Boolean);
const qualitySelect = (cls, val, tip) => `<select class="${cls}" style="width:auto" data-tip="${esc(tip)}">${(S.video_qualities || Object.keys(VQ_LABEL)).map((k) => `<option value="${k}" ${String(val) === String(k) ? "selected" : ""}>${esc(VQ_LABEL[k] || k)}</option>`).join("")}</select>`;
const spanFields = (cls) => `<span class="row" style="gap:4px;font-size:12px" data-tip="Keep only part of it (empty = from the start, all of it). Shorter is smaller: a scene's background loops anyway."><span class="muted">From</span><input type="number" class="${cls}-start" min="0" step="0.5" value="${esc(VQ.start)}" placeholder="0" style="width:64px"><span class="muted">s, keep</span><input type="number" class="${cls}-len" min="0" max="600" step="0.5" value="${esc(VQ.length)}" placeholder="all" style="width:64px"><span class="muted">s</span></span>`;
const SOURCES_VIDEO = { commonsv: ["Wikimedia Commons", "Free videos (time-lapses, nature, space, cities)", () => commonsVideoBox(), () => wireCommonsVideo()] };
function videoLibrary() {
  const vtab = mTab("videos"), every = (S.videos || []).filter((x) => inMTab("videos", vtab, x)), hiddenN = every.filter((x) => x.hidden).length, all = SHOW_HIDDEN_VID ? every : every.filter((x) => !x.hidden), tf = tagFilter("vid", all, vidTagsOf);
  const shown = tf.list.filter((x) => matches("vid", [mediaText(x), ...vidTagsOf(x)].join(" ")));
  const item = (x) => `<figure class="img-item vid-item ${x.hidden ? "is-hidden" : ""}" data-vid="${esc(x.id)}"><div class="vid-pic">${vidPoster(x) ? `<img data-src="${esc(vidPoster(x))}" alt="">` : ""}<span class="vid-len">${secs(x.duration)} s</span></div>
      <figcaption><span class="im-nm" data-tip="${esc(x.name)}">${esc(x.name)}</span>
        <button type="button" class="ghost small im-edit" data-tip="Edit: details, accuracy score" aria-label="Edit ${esc(x.name)}">✎ Edit</button>
        ${x.hidden ? `<span class="badge im-hid">hidden</span>` : ""}
        <span class="im-tagline">${(x.tags || []).map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("") || `<span class="muted">no tags of yours</span>`}</span>
        <span class="muted im-src">${esc(vqName(x.quality))}${x.width ? ` · ${x.width}×${x.height}` : ""} · ${esc(mbOf(x.size))} · ${x.source === "commons" ? `<a href="${esc(x.landing || "#")}" target="_blank" rel="noopener" data-tip="${esc(x.credit || "")}">Commons ${esc(x.license === "cc0" ? "CC0" : x.license === "pd" ? "public domain" : x.license_name || "")}</a>` : "uploaded"}</span></figcaption></figure>`;
  const pg = pageOf("vid", shown), bar = pageBar("vid", pg, shown.length);
  return `<div class="card nofold" id="vid-lib">${mTabsBar("videos")}<div class="row between" style="margin-top:10px"><h3>${vtab ? esc(vtab.name) : "Your videos"}</h3><span class="muted" style="font-size:12px">${all.length} video${all.length === 1 ? "" : "s"} · ${esc(mbOf(all.reduce((a, x) => a + (x.size || 0), 0)))}</span></div>
    <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><button type="button" class="small" id="vid-add" data-tip="Upload video files, or find free ones on Wikimedia Commons">＋ Add videos</button>
      <span class="grow"></span><label class="check" style="margin:0" data-tip="Also show the hidden videos"><input type="checkbox" id="vid-hidden" ${SHOW_HIDDEN_VID ? "checked" : ""}> Show hidden${hiddenN ? ` (${hiddenN})` : ""}</label>${searchBox("vid", "Search names, descriptions, aliases, tags…")}</div>
    <span class="muted" id="vid-note" style="font-size:12px"></span>
    ${tf.html}
    <div data-pg-anchor="vid"></div>${bar}<div class="img-grid">${pg.items.map(item).join("") || `<div class="empty">${all.length ? "Nothing matches." : "No videos yet: add some, or find free ones on Wikimedia Commons."}</div>`}</div>${bar}</div>`;
}
const readSpan = (root, cls) => { VQ.start = $(`.${cls}-start`, root)?.value.trim() ?? VQ.start; VQ.length = $(`.${cls}-len`, root)?.value.trim() ?? VQ.length; return { ...(VQ.start ? { start: VQ.start } : {}), ...(VQ.length ? { length: VQ.length } : {}) }; };
function wireVideoLibrary() {
  const lib = $("#vid-lib");
  if (!lib) return;
  $("#vid-add").onclick = () => addDialog("videos");
  wireMTabs("videos", () => { renderPage(); lazyMedia(); });
  const again = () => { delete PG.vid; renderPage(); lazyMedia(); };
  wireTagFilter("vid", again);
  wireSearch("vid", again);
  $("#vid-hidden")?.addEventListener("change", (e) => { SHOW_HIDDEN_VID = e.target.checked; again(); });
  wirePageBars(lib, () => { renderPage(); lazyMedia(); });
  $$(".vid-item", lib).forEach((fig) => {
    const id = fig.dataset.vid, x = vidOf(id);
    const pic = $(".vid-pic", fig);   // it plays while the pointer is on it
    pic.addEventListener("mouseenter", () => { if ($("video", pic)) return; const v = Object.assign(document.createElement("video"), { src: vidUrl(x), muted: true, loop: true, playsInline: true, autoplay: true }); v.className = "vid-hover"; pic.prepend(v); });
    pic.addEventListener("mouseleave", () => { const v = $("video", pic); if (v) { v.pause(); v.removeAttribute("src"); v.load(); v.remove(); } });
    $(".im-edit", fig).onclick = () => mediaEdit("videos", id);
  });
}
// Wikimedia Commons videos (a pop-up from Catalog → Videos): search, then Save at the quality chosen.
const VC = { q: "", license: "free", shape: "any", tags: "", offsets: [0], next: null, results: null, hidden: 0, busy: false, error: "" };
function commonsVideoBox() {
  return `<div class="card" id="cv-box"><div class="row between"><div class="row" style="gap:6px"><h3>🔎 Wikimedia Commons: free videos</h3>${help("Free videos from Wikimedia Commons (time-lapses, clouds, the sea, space, cities, old films), with their licence, author and credit line kept. Only free-to-use licences are shown (CC0, public domain, CC BY; share-alike when you choose it, and saving one asks first). Each is saved at the quality chosen: Commons' own smaller copy is downloaded when it's enough, so a 480p background never downloads a 4K file. Saved videos are tagged “wikimedia commons” and play without sound.")}</div>
      <a href="https://commons.wikimedia.org/wiki/Category:Videos" target="_blank" rel="noopener" class="small">commons.wikimedia.org ↗</a></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap">
      <input type="search" class="cv-q" value="${esc(VC.q)}" placeholder="e.g. clouds timelapse, ocean waves, night sky, city traffic" style="flex:1;min-width:200px" data-nodirty>
      <select class="cv-shape" style="width:auto" data-tip="Its shape: most are wide; a scene crops it to fill">${[["any", "Any shape"], ["tall", "Tall (for 9:16)"], ["wide", "Wide"]].map(([k, l]) => `<option value="${k}" ${VC.shape === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <select class="cv-lic" style="width:auto">${[["free", "Free to use (CC0, public domain, CC BY)"], ["nocredit", "No credit needed (CC0, public domain)"], ["all", "All free, with share-alike"]].map(([k, l]) => `<option value="${k}" ${VC.license === k ? "selected" : ""}>${l}</option>`).join("")}</select>
      <button type="button" class="cv-go">Search</button></div>
    <div class="row" style="gap:8px;margin-top:8px;flex-wrap:wrap"><span class="muted" style="font-size:12px">Save at</span>${qualitySelect("cv-quality", VQ.quality, "Its short side at most this: 480 or 720 is plenty for a background")}${spanFields("cv")}</div>
    <div class="row" style="gap:8px;margin-top:8px;align-items:flex-start"><span class="muted" style="font-size:12px;padding-top:6px;white-space:nowrap">Tags for what you save</span><div class="grow cv-tags">${tagEditor("cv_tags", VC.tags)}</div></div>
    <div class="cv-res">${cvResults()}</div></div>`;
}
function cvResults() {
  if (VC.busy) return `<div class="muted" style="margin-top:10px">Searching Wikimedia Commons…</div>`;
  if (VC.error) return `<div class="err" style="margin-top:10px">${esc(VC.error)}</div>`;
  if (!VC.results) return `<div class="muted" style="font-size:12px;margin-top:8px">Search to see results here.</div>`;
  const saved = new Set((S.videos || []).map((x) => x.commons_title).filter(Boolean));
  return `<div class="muted" style="font-size:12px;margin:8px 0">${VC.results.length} shown${VC.hidden ? ` · ${VC.hidden} left out (licence or shape)` : ""}</div>
    ${VC.results.length ? `<div class="cm-grid">${VC.results.map((x) => `<div class="cm-card" data-cv="${esc(x.title)}">
      <a href="${esc(x.landing)}" target="_blank" rel="noopener" class="cm-pic" data-tip="Open its page on Commons"><img src="${esc(x.thumb)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>
      <div class="cm-body"><div class="cm-name" data-tip="${esc([x.name, x.description].filter(Boolean).join(" · "))}">${esc(x.name)}</div>
        <div class="muted cm-sub">${secs(x.duration)} s · ${x.width}×${x.height} · ${esc(mbOf(x.size))} original${x.creator ? ` · ${esc(x.creator)}` : ""}</div>
        <div class="muted cm-sub" data-tip="The sizes Commons has ready (short side): the smallest one that's at least the quality chosen is downloaded">ready at ${esc((x.sizes || []).map((s) => s + "p").join(", ") || "its own size")}</div>
        <div class="row" style="gap:4px;margin-top:auto"><a class="badge ${x.safe ? "ready" : "waiting"}" href="${esc(x.license_url || x.landing)}" target="_blank" rel="noopener" data-tip="${esc(x.safe ? (x.license === "by" ? "Free to use; credit the author (the credit line is kept)" : "Free to use, no credit needed") : x.warning)}">${esc(cmLicence(x))}</a>
          <span class="grow"></span>${saved.has(x.title) ? `<span class="badge ready" data-tip="Saved before (Save again keeps another copy at another quality or part)">saved</span>` : ""}<button type="button" class="small cv-save">Save</button></div></div></div>`).join("")}</div>`
      : `<div class="empty">Nothing found. Try other words${VC.license === "nocredit" ? ", or another licence" : ""}.</div>`}
    <div class="row" style="gap:6px;margin-top:8px">${VC.offsets.length > 1 ? `<button type="button" class="ghost small cv-prev">← Previous</button>` : ""}${VC.next != null ? `<button type="button" class="ghost small cv-next">More →</button>` : ""}</div>`;
}
function wireCommonsVideo() {
  const box = $("#cv-box");
  if (!box) return;
  wireTagEditors($(".cv-tags", box));
  $("[name=cv_tags]", box).addEventListener("input", (e) => { VC.tags = e.target.value; });
  $(".cv-quality", box).onchange = (e) => { VQ.quality = e.target.value; };
  const redraw = () => { $(".cv-res", box).innerHTML = cvResults(); wireRows(); };
  const search = async (offset) => {
    VC.q = $(".cv-q", box).value.trim(); VC.shape = $(".cv-shape", box).value; VC.license = $(".cv-lic", box).value;
    if (!VC.q) return toast("Type what to search for.");
    Object.assign(VC, { busy: true, error: "" }); redraw();
    try {
      const r = await fetch("/api/commons/search?" + new URLSearchParams({ q: VC.q, type: "video", shape: VC.shape, license: VC.license, offset: String(offset) })), d = await r.json();
      if (!r.ok) throw new Error(d.error || "Search failed");
      Object.assign(VC, { results: d.results, hidden: d.hidden, next: d.next });
    } catch (e) { VC.error = e.message; VC.results = null; }
    VC.busy = false; redraw();
  };
  $(".cv-go", box).onclick = () => { VC.offsets = [0]; search(0); };
  $(".cv-q", box).onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); VC.offsets = [0]; search(0); } };
  const wireRows = () => {
    $(".cv-next", box)?.addEventListener("click", () => { VC.offsets.push(VC.next); search(VC.next); });
    $(".cv-prev", box)?.addEventListener("click", () => { VC.offsets.pop(); search(VC.offsets.at(-1)); });
    $$("[data-cv]", box).forEach((card) => {
      const x = VC.results.find((y) => y.title === card.dataset.cv);
      $(".cv-save", card).addEventListener("click", async (e) => {
        if (!x.safe && !confirm(`“${x.name}” is ${cmLicence(x)}: ${x.warning}\n\nSave it anyway? Only if that's fine for how you'll use it.`)) return;
        const b = e.currentTarget, span = readSpan(box, "cv");
        b.disabled = true; b.textContent = `Saving at ${vqName(VQ.quality)}…`;
        const d = await call("POST", "videos/commons", { title: x.title, quality: VQ.quality, q: VC.q, ...Object.fromEntries(Object.entries(span).map(([k, v]) => [k, Number(v)])), tags: VC.tags, ...(x.safe ? {} : { allow: true }) }).catch(() => null);
        b.disabled = false; b.textContent = "Save";
        if (!d) return;
        toast(d.existing ? "Already in your videos at that quality" : `Saved “${d.video.name}” to your videos at ${vqName(d.video.quality)} (${mbOf(d.video.size)})${x.license === "by" || x.license === "by-sa" ? ", credit line kept" : ""}`);
      });
    });
  };
  wireRows();
}
// The videos a project or video uses (Default settings → Videos; Components → Videos): chips with ✕, and
// ＋ Add videos (a pop-up of Catalog → Videos with a tick each). A scene's BG tab offers only these.
function vidChosen(attr, ids = [], title = "Videos this project uses") {
  const item = (v) => `<span class="tpl-chip vid-chip" data-vid="${esc(v.id)}"><input type="checkbox" ${attr} value="${esc(v.id)}" checked hidden>${vidPoster(v) ? `<img src="${esc(vidPoster(v))}" alt="">` : ""}${esc(v.name)}<button type="button" class="mini-btn tpl-x" data-tip="Take it off" aria-label="Take ${esc(v.name)} off">✕</button></span>`;
  return `<div class="vid-chosen" data-attr="${attr}" data-title="${esc(title)}">${ids.map(vidOf).filter(Boolean).map(item).join("") || `<span class="muted tpl-none" style="font-size:12px">None chosen yet.</span>`}
    <button type="button" class="ghost small vid-add">＋ Add videos</button></div>`;
}
function wireVidChosen(root) {
  $$(".vid-chosen", root).forEach((box) => {
    const attr = box.dataset.attr, ids = () => $$(`[${attr}]`, box).map((x) => x.value);
    const draw = (list) => { const fresh = document.createElement("div"); fresh.innerHTML = vidChosen(attr, list, box.dataset.title); const nb = fresh.firstElementChild; box.replaceWith(nb); wireVidChosen(nb.parentElement); nb.dispatchEvent(new Event("change", { bubbles: true })); };
    box.addEventListener("click", async (e) => {
      const x = e.target.closest(".tpl-x");
      if (x) { draw(ids().filter((id) => id !== x.closest(".vid-chip").dataset.vid)); return; }
      if (e.target.closest(".vid-add")) { const got = await pickVideos(box.dataset.title, ids()); if (got) draw(got); }
    });
  });
}
function pickVideos(title, ids = []) {
  return new Promise((done) => {
    let result = null;
    const all = (S.videos || []).filter((v) => !v.hidden || ids.includes(v.id));
    modal(`<h2>${esc(title)}</h2>
      ${all.length ? `<div class="tp-pick-grid">${all.map((v) => `<label class="tp-pick tp-tick vid-tick"><span class="row" style="gap:8px"><input type="checkbox" value="${esc(v.id)}" ${ids.includes(v.id) ? "checked" : ""}><b>${esc(v.name)}</b></span>
        ${vidPoster(v) ? `<img src="${esc(vidPoster(v))}" alt="">` : ""}<span class="muted" style="font-size:11px">${secs(v.duration)} s · ${esc(vqName(v.quality))} · ${esc(mbOf(v.size))}</span></label>`).join("")}</div>`
        : `<div class="empty">No videos yet: add some in <a href="/catalog/videos">Catalog → Videos</a> (uploads, or free ones from Wikimedia Commons).</div>`}
      <div class="row" style="margin-top:12px;justify-content:flex-end;gap:8px"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Done</button></div>`,
    () => { result = $$("#modal-body .vid-tick input:checked").map((x) => x.value); return true; });
    const m = $("#modal"); m.classList.add("wide"); $("#modal-body").dataset.nodirty = "";
    m.addEventListener("close", () => { m.classList.remove("wide"); done(result); }, { once: true });
  });
}
// A video's and its project's videos (what a scene's BG tab offers).
const videosFor = (r) => [...new Set([...(reelProject(r)?.videos || []), ...(r.videos || [])])].map(vidOf).filter(Boolean);
// Images → ✕ on a thing: take it out of the scene (its size, morph and generate settings go with it; the ones after move up).
function dropThing(c, n) {
  const own = c.images || {}, things = [...(own.things || [])], sizes = [...(own.thing_sizes || [])];
  things.splice(n, 1); if (sizes.length > n) sizes.splice(n, 1);
  const shift = (obj) => { const out = {}; Object.entries(obj || {}).forEach(([k, v]) => { const m = /^things\.(\d+)$/.exec(k); if (!m) out[k] = v; else if (Number(m[1]) < n) out[k] = v; else if (Number(m[1]) > n) out[`things.${Number(m[1]) - 1}`] = v; }); return out; };
  const morphs = shift(own.morphs);
  const images = { ...own, things, ...(sizes.length ? { thing_sizes: sizes } : {}), morphs };
  if (!things.length) { delete images.things; delete images.thing_sizes; }
  if (!Object.keys(morphs).length) delete images.morphs;
  return { images };
}
// ---- Cards (2026-11-29): a project's and a video's characters, places and things (their Images) and their videos
// (their Videos). A scene names cards, so it can name one before it has its file; a card's file can be picked, uploaded
// or generated from a prompt (✨), and every scene and video that names it then uses it.
const Cards_videos = (o) => (o?.videos || []).filter((x) => x && typeof x === "object");   // a project's or video's video cards
const cardsOf = (r) => ({ images: [...(r?.images || []), ...(reelProject(r)?.images || [])], videos: [...(r?.videos || []), ...(reelProject(r)?.videos || [])] });
const cardById = (r, id) => cardsOf(r).images.find((x) => x.id === id);
const vcardById = (r, id) => cardsOf(r).videos.find((x) => x.id === id);
// A scene's picture, by a card's id or (older) a Catalog id: {name, url ("" when the card has none yet), card?, image?}
function picOf(r, id) {
  if (!id) return null;
  const c = cardById(r, id);
  if (c) return { name: c.name, url: storyPic(c), card: c, image: mediaOf("images", c.library) };
  const im = mediaOf("images", id);
  return im ? { name: im.name, url: "/" + im.url, image: im } : null;
}
// A scene's background video, by a video card's id or a Catalog id: {name, video (null when the card has none yet), card?}
function vidRefOf(r, id) {
  if (!id) return null;
  const c = vcardById(r, id);
  if (c) return { name: c.name, video: vidOf(c.video) || null, card: c };
  const v = vidOf(id);
  return v ? { name: v.name, video: v } : null;
}
// Pick one of the video's or project's picture cards for a scene (the kind asked for first). Resolves its id, "" for
// "None", or null. "Without its background" makes the card use its picture's copy without one.
function pickCard(r, { title = "Choose a card", kind = "", noneLabel = "" } = {}) {
  return new Promise((resolve) => {
    let done = false;
    const finish = (v) => { if (done) return; done = true; resolve(v); if ($("#modal").open) $("#modal").close(); };
    const own = r.images || [], common = reelProject(r)?.images || [];
    const sorted = (xs) => [...xs.filter((x) => x.kind === kind), ...xs.filter((x) => x.kind !== kind)];
    const card = (x, from) => `<button type="button" class="ip-card pc-card" data-pc="${esc(x.id)}" data-tip="${esc(`${x.name} (${x.kind}, ${from})${x.notes ? ": " + x.notes : ""}`)}">${storyPic(x) ? `<img src="${esc(storyPic(x))}" alt="" loading="lazy">` : `<span class="pc-none">${storyIcon(x)}<small>${x.gen ? "✨ generated at Compile" : "no picture yet"}</small></span>`}<span class="ip-name">${esc(x.name)}</span></button>`;
    modal(`<h2>${esc(title)}</h2>
      <div class="row" style="gap:8px;margin-top:6px;flex-wrap:wrap"><span class="muted" style="font-size:12px">This video's and its project's cards: add more (and generate their pictures) in Components → Images or on the project's page.</span><span class="grow"></span>
        <label class="check" style="margin:0" data-tip="Use its picture without its background (a prop): the card is switched to the copy without one, made now if needed"><input type="checkbox" id="pc-nobg" ${kind === "thing" || kind === "character" ? "checked" : ""}> Without its background</label>
        ${noneLabel ? `<button type="button" class="ghost small" id="pc-none">${esc(noneLabel)}</button>` : ""}</div>
      ${own.length ? `<div class="im-sec">This video's</div><div class="ip-grid">${sorted(own).map((x) => card(x, "this video")).join("")}</div>` : ""}
      ${common.length ? `<div class="im-sec">The project's</div><div class="ip-grid">${sorted(common).map((x) => card(x, "the project")).join("")}</div>` : ""}
      ${own.length || common.length ? "" : `<div class="empty">No cards yet: add characters, places and things in Components → Images (or on the project's page), then pick them here.</div>`}
      <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
    const m = $("#modal"), root = $("#modal-body");
    root.dataset.nodirty = "1"; m.classList.add("wide");
    m.addEventListener("close", () => { m.classList.toggle("wide", false); finish(null); }, { once: true });
    $("#pc-none", root)?.addEventListener("click", () => finish(""));
    root.addEventListener("click", (e) => {
      const b = e.target.closest("[data-pc]");
      if (!b) return;
      const x = cardById(r, b.dataset.pc);
      const lib = x && mediaOf("images", x.library);
      if (!$("#pc-nobg", root).checked || !lib || lib.transparent === true || lib.kind !== "picture") return finish(b.dataset.pc);
      done = true;   // its picture without its background: made (if needed) once this pop-up has closed, then the card uses it
      m.addEventListener("close", async () => {
        const cut = await noBgOf(lib.id);
        if (cut && cut !== lib.id) {
          const path = (r.images || []).some((y) => y.id === x.id) ? `reels/${r.id}/images` : `projects/${reelProject(r)?.id}/images`;
          await call("POST", `${path}/${x.id}/image?from_image=${encodeURIComponent(cut)}`, {}).catch(() => null);
        }
        resolve(cut ? b.dataset.pc : null);
      }, { once: true });
      m.close();
    });
  });
}
// ✨ on a card: its generate settings in a pop-up. path: reels/<rid>/images, projects/<pid>/videos…; medium image | video.
const localOf = (role, medium) => (S.local_models || []).filter((m) => m.role === role && (!medium || (m.media?.length ? m.media : ["image"]).includes(medium)));
function genFields(s, medium, prop) {
  const gens = (S.generators || []).filter((g) => g.medium === medium && (prop || !g.things_only)), scorers = localOf("score", medium), cutters = localOf("cutout", "image");
  const opt = (list, v) => list.map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${esc(x.name)}${x.kind === "model" ? " (on this Mac)" : ""}</option>`).join("");
  return `<label>Prompt <span class="muted" style="font-weight:400">what to get; it becomes the file's description</span></label><textarea class="gen-prompt" rows="2" maxlength="500">${esc(s.prompt || "")}</textarea>
    <div class="gen-grid">
      <div><label>Get it with</label><select class="gen-via" data-about="gen-via-about"><option value="">Choose…</option>${opt(gens, s.via)}</select></div>
      <div><label>Tries ${help("How many to try when one doesn't pass its score (or its background can't be removed): a search tries its next result, a model on this Mac makes another. 2 to start, at most 5.")}</label><input type="number" class="gen-tries" min="1" max="5" value="${s.tries || 2}" style="width:70px"></div>
      <div><label>If none passes</label><select class="gen-fail"><option value="last" ${s.on_fail !== "fail" ? "selected" : ""}>Use the last one</option><option value="fail" ${s.on_fail === "fail" ? "selected" : ""}>Stop the compile</option></select></div></div>
    <div class="gen-opts">${genOptions(s.via, s.options)}</div>
    <div class="gen-via-about">${s.via ? connInfo(s.via) : ""}</div>
    <label class="check" style="margin-top:8px"><input type="checkbox" class="gen-score-on" ${s.score ? "checked" : ""} ${scorers.length ? "" : "disabled"}> Score it, and keep it only at or above
      <input type="number" class="gen-thr" step="any" value="${s.score?.threshold ?? 0.25}" style="width:80px"> with <select class="gen-scorer" style="width:auto" data-about="gen-scorer-about">${opt(scorers, s.score?.via)}</select></label>
    <div class="gen-scorer-about">${s.score?.via ? connInfo(s.score.via) : ""}</div>
    ${scorers.length ? "" : `<div class="muted" style="font-size:12px">Scoring needs a scorer on this Mac for ${medium === "video" ? "videos" : "pictures"} (Connections → ${medium === "video" ? "Video" : "Image"} based → Scoring → Locally hosted).</div>`}
    ${prop ? `<label class="check" style="margin-top:6px"><input type="checkbox" class="gen-cut-on" ${s.cutout ? "checked" : ""} ${cutters.length ? "" : "disabled"}> Remove its background with <select class="gen-cutter" style="width:auto" data-about="gen-cutter-about">${opt(cutters, s.cutout?.via)}</select></label><div class="gen-cutter-about">${s.cutout?.via ? connInfo(s.cutout.via) : ""}</div>` : ""}`;
}
// A source's own options (as its search pop-up has them: Commons' kind of file, shape, licence, quality…), from /state.
function genOptions(via, vals = {}) {
  const defs = (S.generators || []).find((g) => g.id === via)?.options || [];
  if (!defs.length) return "";
  const v = (d) => vals?.[d.key] ?? d.default ?? "";
  return `<div class="gen-opt-grid">${defs.map((d) => d.type === "check"
    ? `<label class="check gen-opt-check" ${d.tip ? `data-tip="${esc(d.tip)}"` : ""}><input type="checkbox" data-opt="${esc(d.key)}" ${v(d) === true ? "checked" : ""}> ${esc(d.label)}</label>`
    : `<div ${d.tip ? `data-tip="${esc(d.tip)}"` : ""}><label>${esc(d.label)}</label>${d.type === "select"
      ? `<select data-opt="${esc(d.key)}">${d.choices.map(([k, l]) => `<option value="${esc(k)}" ${String(v(d)) === String(k) ? "selected" : ""}>${esc(l)}</option>`).join("")}</select>`
      : `<input type="number" data-opt="${esc(d.key)}" min="0" step="any" value="${esc(v(d))}" style="width:110px">`}</div>`).join("")}</div>`;
}
function readGen(box) {
  const s = { prompt: $(".gen-prompt", box).value.trim(), via: $(".gen-via", box).value, tries: Math.max(1, Math.min(5, Number($(".gen-tries", box).value) || 2)), on_fail: $(".gen-fail", box).value };
  const opts = {};
  $$("[data-opt]", box).forEach((f) => { opts[f.dataset.opt] = f.type === "checkbox" ? f.checked : f.value.trim(); });
  if (Object.keys(opts).length) s.options = opts;
  if ($(".gen-score-on", box).checked && $(".gen-scorer", box).value) s.score = { via: $(".gen-scorer", box).value, threshold: Number($(".gen-thr", box).value) || 0 };
  if ($(".gen-cut-on", box)?.checked && $(".gen-cutter", box).value) s.cutout = { via: $(".gen-cutter", box).value };
  return s;
}
function cardGenDialog(path, x, medium) {
  const prop = medium === "image" && ["character", "thing"].includes(x.kind), res = x.gen?.result;
  const made = res && (medium === "video" ? vidOf(res.id) : mediaOf("images", res.id));
  modal(`<h2>✨ Generate “${esc(x.name)}”</h2>
    <div class="muted" style="font-size:13px">Its ${medium === "video" ? "video" : "picture"} from a prompt: searched or made, ${prop ? "cut out, " : ""}scored if you like, then linked to this card, so every scene that names it uses it. Compile makes it only when the card has no ${medium === "video" ? "video" : "picture"} (one you picked or uploaded yourself is kept), or when these settings changed since it made the current one.</div>
    <div class="gen-ed">${genFields(x.gen || { prompt: [x.name, x.notes].filter(Boolean).join(", ") }, medium, prop)}
      ${res ? `<div class="gen-res ${x.gen_due ? "due" : ""}">${x.gen_due ? "Settings changed since: made again at the next Compile (or Generate now). " : ""}Last made ${esc(fmtDate(res.at))}: <b>${esc(made?.name || "(removed)")}</b>${res.passed === false ? " (none passed: the last one kept)" : ""}${(res.attempts || []).length ? ` · tries: ${res.attempts.map((a) => `${esc(short(a.name || "?", 24))}${a.score != null ? ` ${+Number(a.score).toFixed(3)}` : ""}${a.ok ? " ✓" : " ✕"}${a.note ? ` (${esc(a.note)})` : ""}`).join(", ")}` : ""}</div>` : ""}
      <span class="muted gen-note" style="font-size:12px;display:block;margin-top:6px"></span></div>
    <div class="row between" style="margin-top:14px"><span>${x.gen ? `<button type="button" class="ghost small gen-off">✕ Don't generate</button>` : ""}</span>
      <span class="row" style="gap:8px"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="ghost gen-save">Save</button><button type="button" class="gen-now">Save &amp; generate now</button></span></div>`, () => {});
  const root = $("#modal-body"), box = $(".gen-ed", root), note = $(".gen-note", root);
  box.addEventListener("change", (e) => {
    const sel = e.target.closest("[data-about]");
    if (!sel) return;
    $(`.${sel.dataset.about}`, box).innerHTML = sel.value ? connInfo(sel.value) : "";
    if (sel.classList.contains("gen-via")) $(".gen-opts", box).innerHTML = genOptions(sel.value, sel.value === x.gen?.via ? x.gen?.options : {});   // that source's own options
  });
  const fail = (e) => { note.textContent = "✕ " + (e?.message || "It didn't work"); note.classList.add("err"); return null; };
  const save = async () => {
    const s = readGen(box);
    if (!s.prompt || !s.via) return fail({ message: "Write a prompt and choose what gets it" });
    note.classList.toggle("err", false);
    return editStep(`Changed how “${x.name}” is generated`, path, { id: x.id, gen: s }, { id: x.id, gen: x.gen || null }, pagePath(), false).then(() => true).catch(fail);
  };
  $(".gen-save", root).onclick = async () => { if (await save()) { MODAL.dirty = false; $("#modal").close(); toast("Saved: it's made at the next Compile (or press Generate now)"); } };
  $(".gen-now", root).onclick = async (e) => {
    const b = e.currentTarget;
    if (!(await save())) return;
    b.disabled = true; note.textContent = "Getting it, trying each in turn…";
    const d = await call("POST", `${path}/${x.id}/generate`, {}).catch(fail);
    b.disabled = false;
    if (!d) return;
    MODAL.dirty = false; $("#modal").close();
    toast(`“${x.name}” now has ${d.name}${d.passed ? "" : " (none passed its score: the last one kept)"}`);
  };
  $(".gen-off", root)?.addEventListener("click", () => editStep(`Stopped generating “${x.name}”`, path, { id: x.id, gen: null }, { id: x.id, gen: x.gen }, pagePath(), false).then(() => { MODAL.dirty = false; $("#modal").close(); }).catch(() => {}));
}
// A project's or video's video cards: each a name, notes and its video (from Catalog → Videos, or generated with ✨).
function videoCardsPanel(items, opts = {}) {
  const common = opts.common || [];
  const poster = (x) => { const v = vidOf(x.video); return v && vidPoster(v) ? `<img src="${esc(vidPoster(v))}" alt="">` : `<span class="sc-none">🎞<small>${x.gen ? "✨ generated at Compile" : "no video yet"}</small></span>`; };
  return `<div class="re-sec vcards" ${opts.id ? `id="${opts.id}"` : ""}>
    <div class="row" style="gap:6px"><h3 class="re-h">${opts.project ? "Videos for every video in this project" : "Videos"}</h3>${help("Videos its scenes can play behind them (a scene's BG tab → Video names a card). Each card has a name and a description, and its video: one from Catalog → Videos (🎬), or generated from a prompt (✨: a search such as Wikimedia Commons videos, kept small and short). A scene can name a card before it has its video: Compile generates it first.")}</div>
    ${common.length ? `<div class="muted" style="font-size:12px;margin-top:6px">From the project (change them on <a href="/${esc(opts.projectId)}">the project's page</a>):</div><div class="story-common">${common.map((x) => `<span class="story-chip">🎞 ${esc(x.name)}${vidOf(x.video) ? "" : " (no video yet)"}</span>`).join("")}</div>
      <div class="muted" style="font-size:12px;margin-top:8px">This video's own:</div>` : ""}
    <div class="story-grid">${items.map((x) => `<div class="story-card vcard" data-vcard="${esc(x.id)}">
      <div class="sc-pic">${poster(x)}${x.gen ? `<span class="badge sc-genb ${x.gen_due ? "waiting" : "ready"}" data-tip="${esc(`Generated from: ${x.gen.prompt}`)}">✨ ${x.gen_due ? "to generate" : "generated"}</span>` : ""}</div>
      <input class="vc-name" maxlength="60" value="${esc(x.name)}" aria-label="Name">
      <textarea class="vc-notes" rows="2" maxlength="1000" placeholder="What it shows">${esc(x.notes || "")}</textarea>
      <div class="row" style="gap:4px"><button type="button" class="ghost small icon-only vc-pick" data-tip="Link one of your videos (Catalog → Videos)" aria-label="Link a video">🎬</button>
        <button type="button" class="ghost small icon-only vc-gen" data-tip="Generate its video from a prompt" aria-label="Generate">✨</button>
        <span class="grow"></span><button type="button" class="mini-btn vc-del" data-tip="Remove the card (its video stays in the Catalog)" aria-label="Remove">${ICON.cross}</button></div></div>`).join("")}
      <div class="story-card story-add"><input class="va-name" maxlength="60" placeholder="Name, e.g. Clouds over the sea"><button type="button" class="small va-go">Add</button>
        <span class="muted" style="font-size:11px">then 🎬 link a video or ✨ generate one</span></div></div></div>`;
}
function wireVideoCards(box, path, items, whose) {
  if (!box) return;
  $(".va-go", box).onclick = () => {
    const name = $(".va-name", box).value.trim();
    if (!name) return toast("Give it a name.");
    let id = "";
    act(`Added the video card “${name}” to ${whose}`, async () => { const x = await call("POST", path, { name }); id = x.id; }, () => call("DELETE", `${path}/${id}`)).catch(() => {});
  };
  $$(".vcard[data-vcard]", box).forEach((card) => {
    const x = items.find((y) => y.id === card.dataset.vcard);
    const save = (k, v, label) => editStep(label, path, { id: x.id, [k]: v }, { id: x.id, [k]: x[k] ?? "" }, pagePath(), false).catch(() => {});
    $(".vc-name", card).onchange = (e) => save("name", e.target.value, `Renamed the video card “${x.name}”`);
    $(".vc-notes", card).onchange = (e) => save("notes", e.target.value, `Changed the description of “${x.name}”`);
    $(".vc-pick", card).onclick = async () => {
      const got = await pickVideos(`A video for “${x.name}”`, x.video ? [x.video] : []);
      if (!got) return;
      const v = got.find((id) => id !== x.video) || got[0] || "";
      save("video", v, `Linked a video to “${x.name}”`);
    };
    $(".vc-gen", card).onclick = () => cardGenDialog(path, x, "video");
    $(".vc-del", card).onclick = () => confirm(`Remove the card “${x.name}”? Its video stays in Catalog → Videos; scenes that name it lose their background video.`) && act(`Removed the video card “${x.name}”`, () => call("DELETE", `${path}/${x.id}`), () => call("POST", path, { ...x, id: undefined })).catch(() => {});
  });
}
// The Compiling page's two parts: what's compiling now, and what stopped with an error (where, and why).
let COMPILING_TAB = "ongoing";
function failedList() {
  const f = BUILDS.failed || [];
  if (!f.length) return `<div class="empty">Nothing has failed since the studio started.</div>`;
  return f.map((x) => { const p = projectOf(x.project); return `<div class="cq-job failed">${avatar(p, 32)}
    <div class="grow"><div class="row" style="gap:8px"><a href="/${esc(x.project || "")}/${esc(x.video)}"><b>${esc(x.title || x.video)}</b></a><span class="badge error">failed</span><span class="muted" style="font-size:12px">${x.at ? esc(fmtDate(x.at)) : ""}</span></div>
      ${x.step ? `<div style="font-size:13px;margin-top:4px">Stopped at: <b>${esc(x.step)}</b></div>` : ""}
      <div class="muted err" style="font-size:12px;margin-top:2px">${esc(x.error || "No reason was given.")}</div></div>
    <span class="row" style="gap:6px"><a class="ghost-btn small" href="/${esc(x.project || "")}/${esc(x.video)}">Open</a><button type="button" class="ghost small cq-forget" data-cq="${esc(x.video)}" data-tip="Take it off this list">✕</button></span></div>`; }).join("");
}
document.addEventListener("click", async (e) => {   // ✕ on a failed compile, and the two parts' tabs
  const f = e.target.closest(".cq-forget");
  if (f) { f.disabled = true; await call("DELETE", `builds/failed/${f.dataset.cq}`).catch(() => null); buildsPoll(); return; }
  const t = e.target.closest("[data-cqtab]");
  if (t) { COMPILING_TAB = t.dataset.cqtab; renderCompiling(); }
});
// ---- A scene's BG tab: its background, a picture (its place, with a morph and, if wanted, subtle motion on top:
// drifting light particles, slow clouds or a parallax drift, all CSS, nothing to download) or a video (from the
// video's and project's videos, from a start point, looped, muted, with a morph).
const BG_KIND = {};   // clip id → "image" | "video" shown before anything is saved
function sceneBg(r, c) {
  const own = c.images || {}, bg = c.bg || {}, kind = bg.same ? "same" : BG_KIND[c.id] || (bg.video ? "video" : "image");
  const img = (id) => { const p = picOf(r, id); return p && { name: p.name, url: (p.url || "").replace(/^\//, "") }; }, m = (own.morphs || {}).place, open = MORPH_OPEN.has(`${c.id}:place`);
  const vids = cardsOf(r).videos, vref = vidRefOf(r, bg.video), v = vref?.video;
  const morphB = (has) => has ? `<button type="button" class="ghost small icon-only sp-morph ${morphOn(m) ? "on" : ""}" data-mk="place" aria-expanded="${open}" data-tip="Morph: darken, soften, tint, flip… (this scene only)" aria-label="Morph the background">◐</button>` : "";
  const mo = motionList(bg.motion);
  const prev = sceneAt(r, c, -1), from = bg.same ? bgClipOf(r, c) : null;
  const hint = bg.same ? "same as the scene before" : vref ? `video · ${short(vref.name, 24)}` : own.place ? `picture${mo.length ? ` · ${mo.length === 1 ? BG_MOTIONS.find(([k]) => k === mo[0])[1].toLowerCase() : mo.length + " motions"}` : ""}` : "none";
  const imagePart = `<div class="ss-grid" style="margin-top:8px">
      <label>Picture</label><span class="sp-row"><button type="button" class="sp-pick" data-pic="place" data-i="0" data-kind="place" data-val="${esc(own.place || "")}" data-tip="Choose a place card (this video's or the project's)">
        <span class="sp-thumb">${img(own.place)?.url ? `<img src="/${esc(img(own.place).url)}" alt="" style="${esc(morphThumbCss(m))}">` : img(own.place) ? "📍" : "—"}</span><span class="sp-name">${img(own.place) ? `${esc(img(own.place).name)}${morphBadge(m) ? `<span class="sp-badge">${esc(morphBadge(m))}</span>` : ""}` : "None"}</span><span class="muted">▾</span></button>${morphB(img(own.place)?.url)}</span>
      ${img(own.place)?.url && open && !vref ? `<div class="sp-mpanel">${morphEditor("place", img(own.place), m)}</div>` : ""}
      <label>Motion on top</label><div><div class="bg-motions" role="group" aria-label="Motion on top">${BG_MOTIONS.map(([k, l]) => `<button type="button" class="tog small bg-mo" data-mo="${k}" aria-pressed="${mo.includes(k)}">${esc(l)}</button>`).join("")}</div>
        <div class="muted" style="font-size:12px;margin-top:4px">Pick one or more (up to 6) ${help("Subtle movement drawn over the picture with CSS, nothing to download and nothing on disk: light particles, clouds, snow, rain, fireflies, bokeh, stars, dust in a beam, sun rays, mist, leaves, bubbles, sparkles, a warm light leak, or a parallax drift (the picture drifts while the people and things move a little the other way). Several can be on at once. It's made into the scene when it's built.")}${mo.length ? ` · <button type="button" class="ghost small bg-mo-none">None</button>` : ""}</div></div></div>`;
  const videoPart = `<div style="margin-top:8px">${vids.length ? `<div class="bg-vids">${vids.map((x) => { const vv = vidOf(x.video); return `<button type="button" class="bg-vid ${x.id === bg.video ? "on" : ""}" data-vid="${esc(x.id)}" aria-pressed="${x.id === bg.video}" data-tip="${esc(vv ? `${x.name} · ${secs(vv.duration)} s · ${vqName(vv.quality)}` : `${x.name}: no video yet${x.gen ? " (generated at Compile)" : ""}`)}">${vv && vidPoster(vv) ? `<img src="${esc(vidPoster(vv))}" alt="">` : `<span class="bg-none">🎞 ${x.gen ? "✨" : "no video yet"}</span>`}<span>${esc(short(x.name, 22))}</span></button>`; }).join("")}</div>`
      : `<div class="muted" style="font-size:12px">This video and its project have no video cards yet: add them in Components → Videos, or on the project's page → Components → Videos (link one from Catalog → Videos, or generate one).</div>`}
    ${vref ? `<div class="ss-grid" style="margin-top:8px">${v ? `<label>Starts at</label><span class="row" style="gap:6px"><input type="number" class="bg-start" min="0" max="${Math.max(0, Math.floor(v.duration - 0.5))}" step="0.5" value="${secs(bg.start || 0)}" style="width:80px"><span class="muted" style="font-size:12px">s into it (of ${secs(v.duration)} s); it loops for the scene's length, muted</span></span>` : `<label>Video</label><span class="muted" style="font-size:12px">“${esc(vref.name)}” has no video yet${vref.card?.gen ? ": Compile generates it first" : ": link or generate one on its card"}.</span>`}
      <label>Look</label><span class="sp-row">${morphB(true)}<span class="muted" style="font-size:12px">${esc(morphBadge(m) || "as it is")}</span><button type="button" class="ghost small bg-novid" data-tip="Back to the picture">✕ No video</button></span>
      ${open && v ? `<div class="sp-mpanel">${morphEditor("place", { url: (v.poster_url || v.url) }, m)}</div>` : ""}</div>` : ""}</div>`;
  return `<details class="pd-sec bg-box" id="cs-bg"><summary>BG <span class="ep-hint">${esc(hint)}</span> ${help("This scene's background: a picture (its place) or a video. Only this video's and its project's images and videos are offered: add more in Components → Images / Videos, or on the project's page. A video plays muted and loops for the scene's length; its morph darkens or softens it like a picture's.")}</summary>
    <div class="row" style="gap:6px;margin-top:6px" role="group" aria-label="Kind of background"><button type="button" class="tog small bg-kind" data-k="image" aria-pressed="${kind === "image"}">Picture</button><button type="button" class="tog small bg-kind" data-k="video" aria-pressed="${kind === "video"}">Video</button>
      <button type="button" class="tog small bg-kind" data-k="same" aria-pressed="${kind === "same"}" ${prev ? "" : "disabled"} data-tip="${prev ? "Keep the scene before's background (its picture or video, look and motion), with no transition on it" : "The first scene has no scene before it"}">Same as the scene before</button></div>
    ${kind === "same" ? `<div class="muted" style="font-size:12px;margin-top:8px">It keeps the background of ${from ? `<b>${esc(clipLabel(from, (r.clips || []).indexOf(from)))}</b>` : "the scene before"}: its picture or video, look and motion go on from where they were, and the transition between the two scenes moves only the people, things and words. Change it there.</div>` : kind === "video" ? videoPart : imagePart}</details>`;
}
// Transition (clip editor): how this scene goes into the next one: the template's, or any Transition block (cut,
// crossfade, dip to black, flash, whip, or one of yours), with its own settings, for this scene only. When the next scene
// keeps this background (BG → Same as the scene before), only the people, things and words take part.
function sceneTransition(r, c) {
  const t = tplOf(c.template_effective);
  if (!t) return "";
  const ov = c.overrides || {}, cur = ov.transition || t.slots.transition, b = blockOf(cur), nx = sceneAt(r, c, 1);
  const vals = { ...(ov.transition ? {} : t.settings?.transition || {}), ...(c.template_settings?.transition || {}) };
  const list = TPL().blocks.filter((x) => x.kind === "transition");
  return `<details class="pd-sec" id="cs-tr"><summary>Transition <span class="ep-hint">${esc(b?.name || "?")}${ov.transition ? "" : " (the template's)"}</span> ${help("How this scene goes into the next one. The template sets one for every scene; pick another here for this scene only. Make your own in Catalog → Templates → Template blocks → Transitions.")}</summary>
    <div class="tr-picks">${[["", `The template's: ${blockOf(t.slots.transition)?.name || "?"}`]].concat(list.map((x) => [x.id, x.name + (x.builtin ? "" : " (yours)")])).map(([id, l]) => `<button type="button" class="tog small tr-pick" data-tr="${esc(id)}" aria-pressed="${(ov.transition || "") === id}" ${id ? `data-tip="${esc(blockOf(id)?.note || "")}"` : ""}>${esc(l)}</button>`).join("")}</div>
    ${b && (b.settings || []).length ? `<div style="margin-top:8px">${blockSettingsFields(b, vals, "data-trs")}</div>` : ""}
    <div class="muted" style="font-size:12px;margin-top:6px">${!nx ? "The last scene: its transition ends the video." : nx.bg?.same ? "The next scene keeps this background, so the transition moves only the people, things and words." : `Into ${esc(clipLabel(nx, (r.clips || []).indexOf(nx)))}.`}</div></details>`;
}
function wireSceneTransition(el, r, c, i, base) {
  const box = $("#cs-tr", el);
  if (!box) return;
  const ov = c.overrides || {}, ts = c.template_settings || {};
  $$(".tr-pick", box).forEach((b) => b.onclick = () => {
    const id = b.dataset.tr, now = { ...ov }, nts = { ...ts };
    if (id) now.transition = id; else delete now.transition;
    delete nts.transition;
    KEEP_OPEN.add("cs-tr");
    editStep(`Changed the transition after ${clipLabel(c, i)}`, base, { overrides: now, template_settings: nts }, { overrides: ov, template_settings: ts }, pagePath(), false).catch(() => {});
  });
  let wait = null;
  box.addEventListener("input", (e) => {
    const f = e.target.closest("[data-trs]");
    if (!f) return;
    const b = blockOf(ov.transition || tplOf(c.template_effective)?.slots.transition), s = (b?.settings || []).find((x) => x.key === f.dataset.trs);
    if (!s) return;
    const sv = f.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = f.value + (s.unit ? " " + s.unit : "");
    clearTimeout(wait);
    wait = setTimeout(() => {
      const nts = { ...ts, transition: { ...(ts.transition || {}), [s.key]: s.type === "number" ? Number(f.value) : f.value } };
      KEEP_OPEN.add("cs-tr");
      editStep(`Changed the transition after ${clipLabel(c, i)}`, base, { template_settings: nts }, { template_settings: ts }, pagePath(), false).catch(() => {});
    }, 500);
  });
}
function wireSceneBg(el, r, c, i, base) {
  const bg = c.bg || {}, save = (now, what) => editStep(`${what} in ${clipLabel(c, i)} of “${short(r.title)}”`, base, { bg: now }, { bg: c.bg || {} }, pagePath(), false).catch(() => {});
  $$(".bg-kind", el).forEach((b) => b.onclick = () => {
    if (b.dataset.k === "same") { if (!bg.same) { KEEP_OPEN.add("cs-bg"); save({ same: true }, "Kept the scene before's background"); } return; }
    if (bg.same) { BG_KIND[c.id] = b.dataset.k; KEEP_OPEN.add("cs-bg"); save({}, "Gave the scene its own background"); return; }
    BG_KIND[c.id] = b.dataset.k; KEEP_OPEN.add("cs-bg");
    if (b.dataset.k === "image" && bg.video) { const { video, start, ...rest } = bg; save(rest, "Changed the background to a picture"); } else render();
  });
  $$(".bg-vid", el).forEach((b) => b.onclick = () => { if (b.dataset.vid !== bg.video) save({ ...(bg.motion ? { motion: bg.motion } : {}), video: b.dataset.vid }, "Changed the background video"); });
  $(".bg-start", el)?.addEventListener("change", (e) => save({ ...bg, start: Math.max(0, Number(e.target.value) || 0) }, "Changed where the background video starts"));
  const setMotions = (list) => { const { motion, ...rest } = bg; save({ ...rest, ...(list.length ? { motion: list } : {}) }, "Changed the motion over the background"); };
  $$(".bg-mo", el).forEach((b) => b.onclick = () => {
    const now = motionList(bg.motion), k = b.dataset.mo;
    if (now.includes(k)) return setMotions(now.filter((x) => x !== k));
    if (now.length >= 6) return toast("Up to 6 at once: take one off first");
    setMotions([...now, k]);
  });
  $(".bg-mo-none", el)?.addEventListener("click", () => setMotions([]));
  $(".bg-novid", el)?.addEventListener("click", () => { BG_KIND[c.id] = "image"; const { video, start, ...rest } = bg; save(rest, "Took the background video off"); });
}
// The motion drawn over a picture background (sceneDoc): CSS only, the same every time (a fixed seed, no randomness), so
// a scene is drawn the same way on every frame and every render. Several can be on at once (bg.motion is a list).
const BG_MOTIONS = [["particles", "Drifting light particles"], ["clouds", "Slow-moving clouds"], ["parallax", "Parallax drift"], ["snow", "Falling snow"], ["rain", "Gentle rain"],
  ["fireflies", "Fireflies"], ["bokeh", "Soft bokeh lights"], ["stars", "Twinkling stars"], ["dust", "Dust in a light beam"], ["rays", "Sun rays"], ["fog", "Drifting mist"],
  ["leaves", "Falling leaves"], ["bubbles", "Rising bubbles"], ["sparkles", "Sparkles"], ["glow", "Warm light leak"]];
const motionList = (m) => (Array.isArray(m) ? m : m ? [m] : []).filter((k) => BG_MOTIONS.some(([x]) => x === k));
function bgMotionHtml(kinds, id, D) {
  const out = { css: [], html: [] };
  motionList(kinds).forEach((kind, n) => {
    let seed = 7 + n * 101 + kind.length * 13; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    const f = (v, d = 2) => (+v).toFixed(d), sel = `#${id} .bgm-${kind}`, kf = [], els = [];
    const add = (css, html) => { out.css.push(css, ...kf); out.html.push(`<div class="bgm bgm-${kind}">${html}</div>`); };
    const loop = (name, dur, i) => `${id}-${kind}${name} ${f(dur)}s linear -${f(rnd() * dur)}s infinite`;
    if (kind === "particles") {
      for (let k = 0; k < 26; k++) {
        const x = f(rnd() * 100, 1), y = f(30 + rnd() * 70, 1), s = f(0.7 + rnd() * 1.2), dur = 6 + rnd() * 6, dx = f((rnd() - 0.5) * 10, 1), rise = f(25 + rnd() * 35, 1), a = f(0.55 + rnd() * 0.4);
        kf.push(`@keyframes ${id}-${kind}${k}{0%{transform:translate(0,0);opacity:0}15%{opacity:${a}}80%{opacity:${a}}100%{transform:translate(${dx}cqw,-${rise}cqh);opacity:0}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;background:radial-gradient(circle,rgba(255,252,235,1) 0,rgba(255,244,210,.85) 30%,rgba(255,240,200,0) 70%);box-shadow:0 0 1.2cqh .2cqh rgba(255,236,190,.35)}`, els.join(""));
    }
    if (kind === "clouds") {
      [[14, 80, 0.42, 40], [4, 60, 0.3, 52], [28, 95, 0.26, 46], [40, 70, 0.2, 58]].forEach(([top, w, a, dur]) =>
        els.push(`<i style="top:${top}%;width:${w}cqw;height:${f(w * 0.45, 1)}cqw;opacity:${a};animation:${id}-${kind} ${dur}s linear -${f(rnd() * dur)}s infinite"></i>`));
      kf.push(`@keyframes ${id}-${kind}{from{transform:translateX(-80cqw)}to{transform:translateX(110cqw)}}`);
      return add(`${sel} i{position:absolute;left:0;border-radius:50%;background:radial-gradient(ellipse at center,rgba(255,255,255,.95) 0%,rgba(255,255,255,.55) 40%,rgba(255,255,255,0) 70%);filter:blur(1.2cqh)}`, els.join(""));
    }
    if (kind === "snow") {
      for (let k = 0; k < 42; k++) {
        const x = f(rnd() * 100, 1), s = f(0.4 + rnd() * 0.8), dur = 8 + rnd() * 8, sway = f((rnd() - 0.5) * 12, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-10cqh)}50%{transform:translate(${sway}cqw,50cqh)}to{transform:translate(0,110cqh)}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${s}cqh;opacity:${f(0.6 + rnd() * 0.4)};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;border-radius:50%;background:#fff;filter:blur(.05cqh)}`, els.join(""));
    }
    if (kind === "rain") {
      for (let k = 0; k < 46; k++) {
        const x = f(rnd() * 110 - 5, 1), h = f(4 + rnd() * 3), dur = 0.8 + rnd() * 0.6;
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-10cqh) rotate(12deg)}to{transform:translate(-22cqh,115cqh) rotate(12deg)}}`);
        els.push(`<i style="left:${x}%;height:${h}cqh;opacity:${f(0.22 + rnd() * 0.25)};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;width:.12cqw;background:linear-gradient(transparent,rgba(220,235,255,.95))}`, els.join(""));
    }
    if (kind === "fireflies") {
      for (let k = 0; k < 16; k++) {
        const x = f(5 + rnd() * 90, 1), y = f(30 + rnd() * 65, 1), dur = 6 + rnd() * 5, p = () => `${f((rnd() - 0.5) * 16, 1)}cqw,${f((rnd() - 0.5) * 10, 1)}cqh`;
        kf.push(`@keyframes ${id}-${kind}${k}{0%{transform:translate(0,0);opacity:.1}25%{transform:translate(${p()});opacity:1}50%{transform:translate(${p()});opacity:.25}75%{transform:translate(${p()});opacity:.9}100%{transform:translate(0,0);opacity:.1}}`);
        els.push(`<i style="left:${x}%;top:${y}%;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;width:.8cqh;height:.8cqh;border-radius:50%;background:#f5ff9a;box-shadow:0 0 1.4cqh .5cqh rgba(220,255,120,.55)}`, els.join(""));
    }
    if (kind === "bokeh") {
      const cols = ["255,214,150", "255,170,190", "170,210,255", "255,240,200"];
      for (let k = 0; k < 11; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 100, 1), s = f(6 + rnd() * 9, 1), dur = 14 + rnd() * 10, dy = f(4 + rnd() * 8, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{0%,100%{transform:translate(0,0) scale(1)}50%{transform:translate(${f((rnd() - 0.5) * 6, 1)}cqw,-${dy}cqh) scale(1.15)}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;background:radial-gradient(circle,rgba(${cols[k % cols.length]},.55),rgba(${cols[k % cols.length]},.12) 60%,transparent 72%);opacity:${f(0.5 + rnd() * 0.4)};animation:${id}-${kind}${k} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;filter:blur(.4cqh);mix-blend-mode:screen;margin:-4cqh 0 0 -4cqh}`, els.join(""));
    }
    if (kind === "stars") {
      for (let k = 0; k < 55; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 60, 1), s = f(0.2 + rnd() * 0.45), dur = 1.8 + rnd() * 3;
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite alternate"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.15}to{opacity:1}}`);
      return add(`${sel} i{position:absolute;border-radius:50%;background:#fff;box-shadow:0 0 .6cqh .1cqh rgba(255,255,255,.6)}`, els.join(""));
    }
    if (kind === "dust") {
      els.push(`<b class="beam"></b>`);
      for (let k = 0; k < 34; k++) {
        const x = f(10 + rnd() * 60, 1), y = f(rnd() * 80, 1), s = f(0.2 + rnd() * 0.35), dur = 10 + rnd() * 10, p = () => `${f((rnd() - 0.5) * 8, 1)}cqw,${f((rnd() - 0.3) * 8, 1)}cqh`;
        kf.push(`@keyframes ${id}-${kind}${k}{0%,100%{transform:translate(0,0)}33%{transform:translate(${p()})}66%{transform:translate(${p()})}}`);
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;opacity:${f(0.35 + rnd() * 0.5)};animation:${id}-${kind}${k} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      return add(`${sel} i{position:absolute;border-radius:50%;background:#fff6dc}
${sel} .beam{position:absolute;left:-10%;top:-20%;width:70%;height:140%;transform:rotate(-24deg);background:linear-gradient(90deg,transparent,rgba(255,240,200,.16),transparent);filter:blur(1.5cqh)}`, els.join(""));
    }
    if (kind === "rays") {
      for (let k = 0; k < 4; k++) {
        const left = f(-10 + k * 18 + rnd() * 8, 1), w = f(10 + rnd() * 12, 1), dur = 10 + rnd() * 6;
        els.push(`<i style="left:${left}%;width:${w}%;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite alternate"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.25;transform:rotate(-28deg) translateX(-2cqw)}to{opacity:.7;transform:rotate(-24deg) translateX(2cqw)}}`);
      return add(`${sel} i{position:absolute;top:-30%;height:160%;transform-origin:top center;background:linear-gradient(180deg,rgba(255,236,190,.5),rgba(255,236,190,0) 80%);filter:blur(1.2cqh);mix-blend-mode:screen}`, els.join(""));
    }
    if (kind === "fog") {
      [[62, 0.32, 38], [74, 0.4, 50], [84, 0.3, 44]].forEach(([top, a, dur], k) =>
        els.push(`<i style="top:${top}%;opacity:${a};animation:${id}-${kind}${k % 2} ${dur}s linear -${f(rnd() * dur)}s infinite"></i>`));
      kf.push(`@keyframes ${id}-${kind}0{from{transform:translateX(-50%)}to{transform:translateX(0)}}`, `@keyframes ${id}-${kind}1{from{transform:translateX(0)}to{transform:translateX(-50%)}}`);
      return add(`${sel} i{position:absolute;left:0;width:200%;height:22%;background:radial-gradient(ellipse 25% 60% at 25% 50%,rgba(235,240,245,.9),transparent 70%),radial-gradient(ellipse 25% 60% at 75% 50%,rgba(235,240,245,.9),transparent 70%);filter:blur(2cqh)}`, els.join(""));
    }
    if (kind === "leaves") {
      const cols = ["#d9822b", "#b5541f", "#e0a43a", "#8a9a3a", "#c0392b"];
      for (let k = 0; k < 13; k++) {
        const x = f(rnd() * 100, 1), s = f(1.2 + rnd() * 1.4, 2), dur = 9 + rnd() * 7, sway = f((rnd() - 0.5) * 20, 1), turn = Math.round(360 + rnd() * 540);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,-8cqh) rotate(0)}50%{transform:translate(${sway}cqw,50cqh) rotate(${turn / 2}deg)}to{transform:translate(0,112cqh) rotate(${turn}deg)}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${f(s * 0.6)}cqh;background:${cols[k % cols.length]};animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;top:0;border-radius:0 80% 0 80%;opacity:.9;box-shadow:inset -.1cqh -.1cqh 0 rgba(0,0,0,.2)}`, els.join(""));
    }
    if (kind === "bubbles") {
      for (let k = 0; k < 18; k++) {
        const x = f(rnd() * 100, 1), s = f(0.8 + rnd() * 2, 2), dur = 7 + rnd() * 6, wob = f((rnd() - 0.5) * 6, 1);
        kf.push(`@keyframes ${id}-${kind}${k}{from{transform:translate(0,10cqh);opacity:0}10%{opacity:.8}50%{transform:translate(${wob}cqw,-50cqh)}90%{opacity:.7}to{transform:translate(0,-110cqh);opacity:0}}`);
        els.push(`<i style="left:${x}%;width:${s}cqh;height:${s}cqh;animation:${loop(k, dur)}"></i>`);
      }
      return add(`${sel} i{position:absolute;bottom:0;border-radius:50%;border:.15cqh solid rgba(255,255,255,.7);background:radial-gradient(circle at 30% 30%,rgba(255,255,255,.45),transparent 45%)}`, els.join(""));
    }
    if (kind === "sparkles") {
      for (let k = 0; k < 20; k++) {
        const x = f(rnd() * 100, 1), y = f(rnd() * 90, 1), s = f(0.8 + rnd() * 1.4, 2), dur = 2 + rnd() * 2.5;
        els.push(`<i style="left:${x}%;top:${y}%;width:${s}cqh;height:${s}cqh;animation:${id}-${kind} ${f(dur)}s ease-in-out -${f(rnd() * dur)}s infinite"></i>`);
      }
      kf.push(`@keyframes ${id}-${kind}{0%,100%{transform:scale(0) rotate(0);opacity:0}50%{transform:scale(1) rotate(45deg);opacity:1}}`);
      return add(`${sel} i{position:absolute;background:#fffbe8;clip-path:polygon(50% 0,61% 39%,100% 50%,61% 61%,50% 100%,39% 61%,0 50%,39% 39%);filter:drop-shadow(0 0 .5cqh rgba(255,240,180,.9))}`, els.join(""));
    }
    if (kind === "glow") {
      els.push(`<i class="g1"></i><i class="g2"></i>`);
      kf.push(`@keyframes ${id}-${kind}{from{opacity:.25;transform:translate(0,0) scale(1)}to{opacity:.6;transform:translate(6cqw,4cqh) scale(1.15)}}`);
      return add(`${sel} i{position:absolute;width:90cqw;height:90cqw;border-radius:50%;mix-blend-mode:screen;filter:blur(4cqh);animation:${id}-${kind} 9s ease-in-out infinite alternate}
${sel} .g1{left:-35cqw;top:-25cqw;background:radial-gradient(circle,rgba(255,150,70,.7),transparent 65%)}
${sel} .g2{right:-40cqw;bottom:-20cqw;background:radial-gradient(circle,rgba(255,90,140,.5),transparent 65%);animation-delay:-4.5s}`, els.join(""));
    }
  });
  return { css: out.css.join("\n"), html: out.html.join("") };
}
// ------------------------------------------------------------ A scene as HTML and CSS (what a renderer is given)
// One self-contained piece of HTML that fills its frame (position:absolute; inset:0), with every movement as a CSS
// animation timed from 0 s. Nothing runs scripts, so any renderer can draw frame N the same way every time. The ▶
// previews show this same piece, so a preview is what gets rendered. content: {place, chars: [picture], text,
// narration, words?: [{word, start, end}]} (pictures as addresses; the studio puts them inside when it renders).
// opts: {duration (s), preview (show the sound label)}. Returns {html, duration}.
function sceneDoc(slots, settings = {}, content = {}, opts = {}) {
  const D = Math.max(1, Number(opts.duration) || 5.6), id = "ps" + Math.random().toString(36).slice(2, 9), S_ = `#${id}`;
  const B = (k) => blockOf(slots[k]) || (k === "things" && blockOf("things-corners")) || { motion: "none", settings: [] };   // a template from before the Things slot: small in the corners
  const val = (k, key) => { const s = (B(k).settings || []).find((x) => x.key === key); return settings[k]?.[key] ?? s?.default; };
  const num = (k, key, d) => { const v = Number(val(k, key)); return Number.isFinite(v) && val(k, key) !== "" && val(k, key) != null ? v : d; };
  const layout = B("layout"), bg = B("background"), ch = B("character"), th = B("things"), bt = B("big_text"), cap = B("captions"), cam = B("camera"), tr = B("transition"), snd = B("sound");
  const n = layout.needs?.characters ?? 0, fontCss = (k) => { const f = fontOf(val(k, "font")); return `font-family:'${f.css}';font-weight:${f.weight}`; };
  const textAt = layout.motion === "one-left" ? "right" : val("layout", "text_at") || "top";
  const xs = n === 1 ? [layout.motion === "one-left" ? 28 : 50] : n === 2 ? [50 - num("layout", "gap", 30) / 2 - 10, 50 + num("layout", "gap", 30) / 2 + 10] : [];
  const size = num("layout", "size", 55);
  const kf = [];   // @keyframes, named after this scene so two scenes on one page never mix
  const A = (name, frames, dur, delay = 0, o = {}) => { const nm = `${id}-${name}`; kf.push(`@keyframes ${nm}{${frames}}`); return `${nm} ${Math.max(0.01, dur).toFixed(3)}s ${o.easing || "ease-in-out"} ${(o.neg ? delay : Math.max(0, delay)).toFixed(3)}s ${o.iter || 1} ${o.fill || "both"}`; };
  const anims = (list) => list.filter(Boolean).length ? `animation:${list.filter(Boolean).join(",")};` : "";
  const CU = (k, name) => {   // a block's movement of its own (a block you made): its keyframes on its layer
    const c = B(k).custom;
    if (!c?.keyframes) return "";
    const dur = Number(c.duration) || 1, at = c.at === "end" || (k === "transition" && c.at !== "start") ? Math.max(0, D - dur) : Number(c.delay) || 0;
    return A(`cu${name}`, c.keyframes, dur, at, { easing: c.easing || "ease-in-out", iter: c.loop ? "infinite" : 1, fill: c.loop ? "none" : "both" });
  };
  // background: a picture of the place (or the block's own picture or colours)
  const libPic = (S.images || []).find((x) => x.id === val("background", "picture"));
  const bgVid = !libPic && bg.motion !== "colour" ? content.bgVideo : null;   // a video behind the scene (its BG tab), with the block's blur and the morph
  const place = libPic ? "/" + libPic.url : content.place || "";
  const bgLook = bgVid ? (() => {
      const pm = content.morphs?.place, fl = [bg.motion === "blur" ? `blur(${num("background", "blur", 6) / 3}cqh) brightness(${1 - num("background", "dim", 30) / 100})` : "", morphFilter(pm, false)].filter(Boolean).join(" ");
      return `background:#000;${fl ? `filter:${fl}` : ""}`;
    })()
    : bg.motion === "colour" ? `background:linear-gradient(160deg, ${val("background", "colour")}, ${val("background", "colour2")})`
    : place ? (() => {   // the place, with its own morph (focus point, filters) on top of the block's blur
      const pm = libPic ? null : content.morphs?.place, fx = pm?.focus_x ?? 50, fy = pm?.focus_y ?? 50;
      const fl = [bg.motion === "blur" ? `blur(${num("background", "blur", 6) / 3}cqh) brightness(${1 - num("background", "dim", 30) / 100})` : "", morphFilter(pm, false)].filter(Boolean).join(" ");
      return `background:url('${String(place).replace(/'/g, "%27")}') ${fx}% ${fy}%/cover;${fl ? `filter:${fl}` : ""}`;
    })()
    : "background:radial-gradient(120% 80% at 50% 20%, #2a2f45, #0b0c10)";
  const placeMorph = (place || bgVid) && bg.motion !== "colour" && !libPic ? content.morphs?.place : null;
  const bgVidHtml = bgVid ? `<video class="bgv" data-start="0" data-duration="${D}" muted playsinline ${opts.preview ? "autoplay loop" : ""} src="${esc(bgVid.url)}" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:${placeMorph?.focus_x ?? 50}% ${placeMorph?.focus_y ?? 50}%"></video>` : "";
  const over = !bgVid && place && bg.motion !== "colour" && !libPic ? motionList(content.motion) : [];   // subtle motion over a picture (several at once), and a parallax drift
  const bgm = bgMotionHtml(over, id, D);
  const pxBg = over.includes("parallax") ? A("px", "from{transform:scale(1.12) translate(-2.6%,-1%)}to{transform:scale(1.12) translate(2.6%,1%)}", D, 0, { easing: "ease-in-out" }) : "";
  const pxFg = over.includes("parallax") ? A("pxf", "from{transform:translateX(.8%)}to{transform:translateX(-.8%)}", D, 0, { easing: "ease-in-out" }) : "";
  const goOn = -(Number(content.keepBgIn) || 0);   // the scene before's background goes on from where it was
  const bgAnim = bg.motion === "zoom" ? A("bg", `from{transform:scale(${num("background", "from", 100) / 100})}to{transform:scale(${num("background", "to", 112) / 100})}`, num("background", "duration", 6), goOn, { neg: true })
    : bg.motion === "pan" ? (() => { const d = (val("background", "direction") === "right" ? 1 : -1) * num("background", "distance", 10); return A("bg", `from{transform:scale(1.25) translateX(${-d / 2}%)}to{transform:scale(1.25) translateX(${d / 2}%)}`, num("background", "duration", 6), goOn, { neg: true }); })() : "";
  // the words, and when each is said: from a timing model (content.words), else spread evenly over the scene
  const said = content.words?.length ? content.words.map((w) => ({ ...w })) : (() => {
    const ws = String(content.narration || "").split(/\s+/).filter(Boolean), s0 = Math.min(0.4, D / 4), s1 = Math.max(s0 + 0.5, D - 0.6), dt = (s1 - s0) / Math.max(1, ws.length);
    return ws.map((w, i) => ({ word: w, start: s0 + i * dt, end: s0 + (i + 1) * dt }));
  })();
  // characters: a picture moves as one piece; a rigged SVG character (parts ps-head, ps-eyes, ps-mouth-open, ps-arm-l…)
  // also blinks, talks with the words (the first character speaks), nods, waves and walks
  const partCss = [];
  const chars = xs.map((x, i) => content.chars?.[i] ? [x, content.chars[i], i] : null).filter(Boolean);
  const charHtml = chars.map(([x, pic, i]) => {
    const rig = typeof pic === "object" && pic?.svg ? rigSvg(pic.svg, `${id}c${i}`) : null, url = typeof pic === "object" ? pic?.url : pic;
    const mv = movesOf(pic), on = (a) => mv.moves?.[a]?.on !== false, sp = (a) => Number(mv.moves?.[a]?.speed) || 1, am = (a) => mv.moves?.[a]?.amount ?? 1;   // ✎ Edit → Movements
    const walk = ch.motion === "walk-in", side = walk ? (val("character", "from") === "right" ? 1 : -1) : 0;
    const delay = num("character", "delay", 0) + i * 0.25, enter = walk ? num("character", "walk", 1.8) : num("character", "enter", 0.7);
    const from = ch.motion === "slide-left" || (walk && side < 0) ? "translateX(-180%)" : ch.motion === "slide-right" || (walk && side > 0) ? "translateX(180%)" : "";
    const PA = {}, P = (part, list) => { if (rig?.parts.includes(part)) (PA[part] ||= []).push(...list); };   // a part's moves, written once at the end
    if (rig) {
      const every = num("character", "blink", 3.6) / sp("blink");
      if (on("blink")) {
        P("eyes", [A(`bl${i}`, "0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", every, 0.8 + i * 0.7, { easing: "linear", iter: "infinite", fill: "none" })]);
        ["eye-l", "eye-r"].forEach((e) => P(e, [A(`bl${i}`, "0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", every, 0.8 + i * 0.7, { easing: "linear", iter: "infinite", fill: "none" })]));
      }
      const talks = i === 0 && said.length && ["talk", "wave", "walk-in"].includes(ch.motion);
      if (talks && on("talk")) {   // the mouth opens and closes through each word; the head nods a little while speaking
        const flap = 0.22 / sp("talk"), op = [], cl = [];
        kf.push(`@keyframes ${id}-mo{0%,55%{opacity:1}56%,100%{opacity:0}}`, `@keyframes ${id}-mc{0%,55%{opacity:0}56%,100%{opacity:1}}`);
        said.forEach((w) => { const n = Math.max(1, Math.round((w.end - w.start) / flap)), d = (w.end - w.start) / n;
          op.push(`${id}-mo ${d.toFixed(3)}s linear ${w.start.toFixed(3)}s ${n} none`); cl.push(`${id}-mc ${d.toFixed(3)}s linear ${w.start.toFixed(3)}s ${n} none`); });
        if (rig.parts.includes("mouth-open")) partCss.push(`${S_} .c${i} .p-mouth-open{opacity:0;animation:${op.join(",")}}`);
        if (rig.parts.includes("mouth-closed")) partCss.push(`${S_} .c${i} .p-mouth-closed{animation:${cl.join(",")}}`);
      }
      if (talks && on("nod")) {
        const nod = num("character", "nod", 3) * am("nod"), t0 = said[0].start, t1 = said.at(-1).end, nd = 1.4 / sp("nod");
        if (nod) P("head", [A(`nd${i}`, `0%,100%{transform:rotate(0)}25%{transform:rotate(${nod.toFixed(2)}deg)}75%{transform:rotate(-${nod.toFixed(2)}deg)}`, nd, t0, { iter: Math.max(1, Math.floor((t1 - t0) / nd)), fill: "none" })]);
      }
      if (ch.motion === "wave" && on("wave")) {   // the arm on the outside of the picture waves, then comes down
        const arm = mv.moves?.wave?.part && rig.parts.includes(mv.moves.wave.part) ? mv.moves.wave.part : (x > 50) !== (i === 1) ? "arm-r" : "arm-l", s = (arm === "arm-l" ? 1 : -1) * Math.min(1.15, am("wave")), d0 = delay + enter;   // the second character is drawn mirrored
        P(arm, [A(`wv${i}`, `0%,100%{transform:rotate(0)}18%{transform:rotate(${s * 150}deg)}32%{transform:rotate(${s * 122}deg)}46%{transform:rotate(${s * 155}deg)}60%{transform:rotate(${s * 122}deg)}74%{transform:rotate(${s * 150}deg)}88%{transform:rotate(${s * 40}deg)}`, num("character", "wave_for", 2.2) / sp("wave"), d0)]);
      }
      if (walk && on("walk")) {   // legs and arms swing while it comes in, then it stands
        const step = 0.5 / sp("walk"), n = Math.max(1, Math.round(enter / step)), deg = 22 * am("walk");
        const swing = (part, sign) => P(part, [A(`wk${part}${i}`, `0%,100%{transform:rotate(${(sign * deg).toFixed(1)}deg)}50%{transform:rotate(${(-sign * deg).toFixed(1)}deg)}`, step, delay, { iter: n, fill: "none" })]);
        swing("leg-l", 1); swing("leg-r", -1); swing("arm-l", -0.7); swing("arm-r", 0.7);
      }
      if (on("idle")) Object.entries(THING_PARTS).forEach(([part, [frames, dur, easing]]) => {   // its own parts' loops (a tail wags…), beyond the ones above
        if (["eyes", "eye-l", "eye-r", "head", "leg-l", "leg-r"].includes(part) || PA[part]) return;
        P(part, [A(`ip${part}${i}`, frames, dur / sp("idle"), delay + enter, { iter: "infinite", fill: "none", easing: easing || "ease-in-out" })]);
      });
      ownMoves(mv, rig.parts, `c${i}`, delay + enter, said, P, A);   // moves of its own
      Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .c${i} .p-${part}{${anims(list)}}`));
    }
    const outer = ch.motion === "fade" || (ch.motion === "wave" || ch.motion === "talk") ? A(`c${i}`, "from{opacity:0}to{opacity:1}", ch.motion === "fade" ? enter : 0.5, delay)
      : ch.motion === "pop" ? A(`c${i}`, "0%{transform:translateX(-50%) scale(0)}70%{transform:translateX(-50%) scale(1.1)}100%{transform:translateX(-50%) scale(1)}", enter, delay)
      : from ? A(`c${i}`, `from{transform:translateX(-50%) ${from}}to{transform:translateX(-50%)}`, enter, delay, { easing: walk ? "linear" : "cubic-bezier(.2,.8,.3,1)" }) : "";
    const walkBob = walk ? A(`wb${i}`, "0%,100%{translate:0 0}50%{translate:0 -1.5%}", 0.25, delay, { iter: Math.max(1, Math.round(enter / 0.25)), fill: "none" }) : "";
    const bob = num("character", "bob", 0);
    const inner = [bob ? A(`b${i}`, `0%,100%{translate:0 0}50%{translate:0 -${bob}%}`, 1.6, delay + enter, { iter: "infinite", fill: "none" }) : "",
      ch.motion === "breathe" ? A(`r${i}`, `0%,100%{scale:1}50%{scale:${1 + num("character", "amount", 2) / 100}}`, 2.4, 0, { iter: "infinite", fill: "none" }) : ""];
    const cm = content.morphs?.chars?.[i], flipped = (i === 1) !== !!cm?.flip, cf = morphFilter(cm);   // its own morph: flip (the second faces the first unless flipped), filters
    if (rig) return `<div class="c c${i}" style="left:${x}%;height:${size}%;${anims([outer, CU("character", "ch")])}"><div class="rig" style="${flipped ? "transform:scaleX(-1);" : ""}${cf ? `filter:${cf};` : ""}${anims([...inner, walkBob])}">${rig.html}</div></div>`;
    return `<div class="c c${i}" style="left:${x}%;height:${size}%;${anims([outer, CU("character", "ch")])}"><img src="${esc(url)}" alt="" style="${flipped ? "transform:scaleX(-1);" : ""}${cf ? `filter:${cf};` : ""}${anims([...inner, walkBob])}"></div>`;
  }).join("");
  // things: the scene's props and objects, placed by the Things block: small in the corners, one big in the centre
  // (behind the characters), beside the character, or a row by the text. Sizes are % of the frame's width.
  // Once in, a thing keeps moving (Moves: auto gives each thing a different gentle one), and a thing drawn as an SVG with
  // named parts (ps-tail, ps-wing-l, ps-eyes…, see THING_PARTS) moves those parts too: a tail wags, wings flap.
  const thingMove = (i, d) => {
    const old = num("things", "bob", 0), m0 = val("things", "move") || (old ? "float" : "still"), a = num("things", "amount", old || 4) / 4;
    const m = m0 === "auto" ? ["sway", "float", "breathe"][i % 3] : m0, t = d + 0.7, o = { iter: "infinite", fill: "none" }, k = 1 + i * 0.13;   // each thing a little out of step
    return m === "float" ? A(`tf${i}`, `0%,100%{translate:0 0}50%{translate:0 -${(3 * a).toFixed(2)}%}`, 2.2 * k, t, o)
      : m === "sway" ? A(`tf${i}`, `0%,100%{rotate:-${(3 * a).toFixed(2)}deg}50%{rotate:${(3 * a).toFixed(2)}deg}`, 2.6 * k, t, o)
      : m === "wiggle" ? A(`tf${i}`, `0%,36%,100%{rotate:0deg}6%,18%,30%{rotate:${(5 * a).toFixed(2)}deg}12%,24%{rotate:-${(5 * a).toFixed(2)}deg}`, 2.4 * k, t, o)
      : m === "breathe" ? A(`tf${i}`, `0%,100%{scale:1}50%{scale:${(1 + 0.03 * a).toFixed(3)}}`, 2.6 * k, t, o)
      : m === "spin" ? A(`tf${i}`, "from{rotate:0deg}to{rotate:360deg}", 10 / a, t, { ...o, easing: "linear" })
      : m === "tilt" ? A(`tf${i}`, `0%,100%{rotate:0deg}50%{rotate:${(7 * a).toFixed(2)}deg}`, 0.5 * k, t, o)
      : m === "pulse" ? A(`tf${i}`, `0%,40%,100%{scale:1}10%{scale:${(1 + 0.06 * a).toFixed(3)}}20%{scale:1}30%{scale:${(1 + 0.04 * a).toFixed(3)}}`, 1.3 * k, t, o) : "";
  };
  const moveOrigin = (m, f) => {   // around the drawing itself (its foot for sway and wiggle, a back corner for tilt), not the picture's margins
    const ox = (k) => ((f ? f.x + f.w * k : k) * 100).toFixed(1), oy = (k) => ((f ? f.y + f.h * k : k) * 100).toFixed(1);
    return m === "tilt" ? `transform-origin:${ox(0.15)}% ${oy(0.9)}%;` : m === "sway" || m === "wiggle" || m === "auto" ? `transform-origin:${ox(0.5)}% ${oy(0.9)}%;`
      : f ? `transform-origin:${ox(0.5)}% ${oy(0.5)}%;` : "";
  };
  // Where the picture goes in its square box so its drawing (fit) fills the box, whatever empty margins it has.
  const fitPlace = (f) => {
    if (!f) return "";
    const m = Math.max(f.w * f.ar, f.h), W = f.ar / m * 100, H = 100 / m;
    return `position:absolute;width:${W.toFixed(2)}%;height:${H.toFixed(2)}%;left:${(50 - (f.x + f.w / 2) * W).toFixed(2)}%;top:${(50 - (f.y + f.h / 2) * H).toFixed(2)}%;`;
  };
  const thingParts = (rig, i, d, mv = {}) => {   // the named parts of a drawn thing, each with its own small loop (✎ Edit → Movements: idle, moves of its own)
    const t = d + 0.6, o = { iter: "infinite", fill: "none" }, k = (1 + i * 0.11) / (Number(mv.moves?.idle?.speed) || 1), PA = {}, P = (part, list) => { if (rig.parts.includes(part)) (PA[part] ||= []).push(...list); };
    if (mv.moves?.idle?.on !== false) Object.entries(THING_PARTS).forEach(([part, [frames, dur, easing]]) => P(part, [A(`tp${part}${i}`, frames, dur * k, t, { ...o, easing: easing || "ease-in-out" })]));
    ownMoves(mv, rig.parts, `t${i}`, t, said, P, A);
    Object.entries(PA).forEach(([part, list]) => partCss.push(`${S_} .t${i} .p-${part}{${anims(list)}}`));
  };
  const thingBox = (u, i, w, x, y, behind) => {
    w = w * Math.min(200, Math.max(50, Number(content.thingSizes?.[i]) || 100)) / 100;   // this scene's own size for it
    const enter = val("things", "enter") || "pop", d = num("things", "delay", 0.9) + i * 0.3;
    const a = enter === "fade" ? A(`th${i}`, "from{opacity:0}to{opacity:1}", 0.7, d)
      : enter === "slide" ? A(`th${i}`, "from{opacity:0;transform:translateY(35%)}to{opacity:1;transform:none}", 0.7, d, { easing: "cubic-bezier(.2,.8,.3,1)" })
      : A(`th${i}`, "0%{transform:scale(0)}70%{transform:scale(1.12)}100%{transform:scale(1)}", 0.5, d, { easing: "cubic-bezier(.2,.8,.3,1)" });
    const ft = fitOf(u), at = fitPlace(ft);
    const f = thingMove(i, d), mv = at + moveOrigin(val("things", "move") === "auto" ? ["sway", "float", "breathe"][i % 3] : val("things", "move"), ft);
    const rig = typeof u === "object" && u?.svg ? rigSvg(u.svg, `${id}t${i}`, "xMidYMid meet") : null, url = typeof u === "object" ? u?.url : u;
    if (rig) thingParts(rig, i, d, movesOf(u));
    const lt = rig ? "" : lottieOf(url);   // a saved LottieFiles animation: played by lottie-web (its still shows until it starts)
    const plays = val("things", "plays") || "loop";
    const tm = content.morphs?.things?.[i], tf = morphFilter(tm), fl = tf ? `filter:${tf} drop-shadow(0 .4cqh .8cqh rgba(0,0,0,.35));` : "";   // its own morph
    const look0 = rig ? `<div class="rig${rig.parts.length ? "" : " plain"}" style="${mv}${fl}${anims([f])}">${rig.html}</div>`
      : lt ? `<div class="lt" data-lottie="${esc(lt)}" data-plays="${esc(plays)}" data-best="${ft?.best ?? 0.5}" style="${mv}${fl}${anims([f])}"><img src="${esc(url)}" alt=""></div>` : `<img src="${esc(url)}" alt="" style="${mv}${fl}${anims([f])}">`;
    const look = tm?.flip ? `<div class="fx">${look0}</div>` : look0;
    // a backing behind it (opt-in): a soft light, or a rounded card, round the drawing itself
    const bk = val("things", "backing") || "none", bc = val("things", "backing_colour") || "#ffffff";
    let back = "";
    if (bk !== "none") {
      const m = ft ? Math.max(ft.w * ft.ar, ft.h) : 1, dw = ft ? ft.w * ft.ar / m * 100 : 100, dh = ft ? ft.h / m * 100 : 100;
      const pad = bk === "card" ? 8 : 22, bw = dw + pad * 2, bh = dh + pad * 2;
      back = `<div class="tb" style="left:${(50 - bw / 2).toFixed(1)}%;top:${(50 - bh / 2).toFixed(1)}%;width:${bw.toFixed(1)}%;height:${bh.toFixed(1)}%;${bk === "card"
        ? `background:${bc};opacity:.9;border-radius:12%;box-shadow:0 .6cqh 1.6cqh rgba(0,0,0,.35)` : `background:radial-gradient(closest-side, ${bc}cc, ${bc}55 55%, transparent)`}"></div>`;
    }
    return { behind, html: `<div class="th t${i}" style="width:${w.toFixed(1)}cqw;left:${x.toFixed(1)}%;top:${y.toFixed(1)}%;${anims([a, CU("things", "th")])}">${back}${look}</div>` };
  };
  // Spread evenly shows up to 10; another Things block shows its 1 to 3, but a scene that picked more of its own
  // than that has them all spread out instead (as best they fit: smaller, and left out only when there's no room)
  const fixedN = Math.max(1, Math.min(3, num("things", "count", th.motion === "row" ? 3 : th.motion === "corners" ? 2 : 1)));
  const ownN = (content.ownThings ?? 0);
  const spread = th.motion === "spread" || (th.motion !== "none" && ownN > fixedN);
  const thPics = th.motion === "none" ? [] : (content.things || []).slice(0, spread ? Math.min(10, Math.max(th.motion === "spread" ? num("things", "count", 5) : 0, ownN, 1)) : fixedN);
  const many = thPics.length > 5;   // more than 5: they may be smaller than usual
  const tw = num("things", "size", 20), ts = num("things", "support", 24), H = 9 / 16;   // a width in cqw is this much of the frame's height (9:16)
  const clampX = (x, w) => Math.min(100 - w / 2 - 2, Math.max(w / 2 + 2, x));
  const ownSize = (i) => Math.min(200, Math.max(50, Number(content.thingSizes?.[i]) || 100)) / 100;   // thingBox applies it again
  // How much of a thing's square box its drawing fills (auto-trim): [width, height] as parts of the box.
  const drawn = (u) => { const f = fitOf(u); if (!f) return [1, 1]; const m = Math.max(f.w * f.ar, f.h); return [f.w * f.ar / m, f.h / m]; };
  // Spread evenly: the frame's free areas (clear of the big text, the characters, the subtitles and a safe margin) shared
  // over the top, middle and bottom; each picture goes as near as it can to its even spot and shrinks until it fits.
  const spreadPlaces = () => {
    const pad = 2, M = 4, rect = (x0, y0, x1, y1) => ({ x0, y0, x1, y1 });
    // how tall a piece of text really is (% of the frame's height), set in the scene's own font at its own size, in a
    // 9:16 frame; null away from a page (then a rough guess is used)
    const FW = 360, FH = 640;
    const measure = (txt, look, widthPct, lh, align = "center") => {   // {h, lines: [{x0, x1, y0, y1}]} in % of the frame, from the text's top-left
      if (typeof document === "undefined" || !txt) return null;
      const el = document.createElement("div"), sp = document.createElement("span");
      el.style.cssText = `position:fixed;left:-9999px;top:0;visibility:hidden;width:${FW * widthPct / 100}px;line-height:${lh};text-align:${align};${look}`;
      el.style.fontSize = (FH * look.size / 100) + "px";
      sp.textContent = txt; el.append(sp); document.body.append(el);
      const r0 = el.getBoundingClientRect(), lines = [];
      [...sp.getClientRects()].forEach((q) => {   // one box per line (a line can come as pieces: join those on the same line)
        const l = { x0: (q.left - r0.left) / FW * 100, x1: (q.right - r0.left) / FW * 100, y0: (q.top - r0.top) / FH * 100, y1: (q.bottom - r0.top) / FH * 100 };
        const same = lines.find((m) => Math.abs(m.y0 - l.y0) < 0.5);
        if (same) { same.x0 = Math.min(same.x0, l.x0); same.x1 = Math.max(same.x1, l.x1); } else lines.push(l);
      });
      el.remove();
      return { h: r0.height / FH * 100, lines };
    };
    const tall = (txt, look, widthPct, lh) => measure(txt, look, widthPct, lh)?.h ?? null;
    const blocked = [], wide = [];   // wide: bands across the whole frame (the big text, the subtitles), which split it
    if (bt.motion !== "none" && content.text) {   // the big text, measured
      const sz = num("big_text", "size", 6), look = Object.assign(`${fontCss("big_text")};`, { size: sz });
      const w = textAt === "right" ? 44 : bt.motion === "lower-third" ? 84 : 88, m = measure(content.text, look, w, 1.1);
      const h = (m?.h ?? sz * 1.1 * Math.ceil(String(content.text).length / Math.max(6, 90 / sz))) + 2;
      if (textAt === "right") blocked.push(rect(50, 28, 98, 32 + h));
      else if (bt.motion === "lower-third") wide.push([74 - h, 78]);
      else {
        const top = textAt === "middle" ? 42 : textAt === "bottom" ? 74 - h + 2 : 8;
        // each line on its own: a wide one splits the frame; a short one (an emoji on its own line) only blocks its box
        if (m?.lines.length) m.lines.forEach((l) => {
          const x0 = 6 + l.x0 - 1.5, x1 = 6 + l.x1 + 1.5, y0 = top + l.y0 - 1.5, y1 = top + l.y1 + 1.5;
          if (x1 - x0 > 55) wide.push([y0, y1]); else blocked.push(rect(x0, y0, x1, y1));
        });
        else wide.push([top - 2, top + h]);
      }
    }
    if (cap.motion !== "none" && content.subtitles !== false && said.length) {   // the subtitles, measured at their tallest group of words
      const per = cap.motion === "karaoke" ? 5 : 6, sz = num("captions", "size", 4), look = Object.assign(`${fontCss("captions")};`, { size: sz });
      let h = 0;
      for (let i = 0; i < said.length; i += per) h = Math.max(h, tall(said.slice(i, i + per).map((x) => x.word).join(" "), look, 88, 1.25) ?? sz * 1.25 * 2);
      h += 2;
      const at = cap.motion === "karaoke" ? "bottom" : cap.motion === "subtitles" ? "subs" : val("captions", "position") || "bottom";
      wide.push(at === "top" ? [5, 9 + h] : at === "middle" ? [44, 48 + h] : at === "subs" ? [92 - h, 96] : [91 - h, 95]);
    }
    wide.forEach(([y0, y1]) => blocked.push(rect(0, y0, 100, y1)));
    xs.slice(0, n).forEach((cx) => { const w = size / 2 * 16 / 9; blocked.push(rect(cx - w / 2 - 1, 97 - size - 2, cx + w / 2 + 1, 100)); });   // each character, head to feet
    const hit = (p, q) => p.x0 < q.x1 && q.x0 < p.x1 && p.y0 < q.y1 && q.y0 < p.y1;
    // the free bands between the wide ones; a tall one is split, so pictures share the top, middle and bottom
    let bands = [[M, 100 - M]];
    wide.forEach(([y0, y1]) => { bands = bands.flatMap(([a, b]) => y1 <= a || y0 >= b ? [[a, b]] : [[a, Math.max(a, y0)], [Math.min(b, y1), b]]); });
    bands = bands.filter(([a, b]) => b - a >= 10).flatMap(([a, b]) => { const k = Math.max(1, Math.round((b - a) / 34)); return [...Array(k)].map((_, j) => [a + (b - a) * j / k, a + (b - a) * (j + 1) / k, a, b]); });
    if (!bands.length) bands = [[M, 100 - M, M, 100 - M]];
    const region = (z) => [z[2], z[3]];   // the whole free space a band is part of
    const free = (z) => { let k = 0; for (let x = M + 2; x < 100 - M; x += 4) for (let y = z[0] + 2; y < z[1]; y += 4) if (!blocked.some((q) => hit(rect(x - 2, y - 2, x + 2, y + 2), q))) k++; return k; };
    const room = bands.map(free);
    // the main one to the roomiest band; then each to the band with the fewest pictures for its room
    const count = bands.map(() => 0), bandOf = [];
    thPics.forEach((_, i) => {
      let best = 0;
      if (i === 0) room.forEach((r, j) => { if (r > room[best]) best = j; });
      else { best = -1; bands.forEach((_, j) => { if (room[j] < 20) return; if (best < 0 || count[j] < count[best] || (count[j] === count[best] && room[j] > room[best])) best = j; }); if (best < 0) best = bandOf[0]; }   // the band with the fewest pictures (a roomy one first), so they share out evenly
      bandOf.push(best); count[best]++;
    });
    const placed = [];
    const tryPlace = (u, i, z, wFrom, wTo, tx, ty) => {   // as near its spot as it can, from size wFrom down to wTo
      const [dw, dh] = drawn(u), amt = num("things", "amount", 4) / 4;
      const mv = val("things", "move") === "auto" ? ["sway", "float", "breathe"][i % 3] : val("things", "move") || "still", turns = ["sway", "wiggle", "tilt", "spin"].includes(mv);
      for (let w = wFrom; w >= wTo - 0.01; w = w > wTo ? Math.max(wTo, w * 0.92) : -1) {
        const roomFor = pad + w * Math.max(dw, H * dh) * (turns ? 0.06 : 0.03) * amt;   // its own movement needs room too (a turn of a few degrees, a 3% swell)
        const hw = w * dw / 2 + roomFor, hh = w * H * dh / 2 + roomFor + (mv === "float" ? w * H * 0.03 * amt : 0);
        let best = null;
        for (let x = M + hw; x <= 100 - M - hw; x += 1.5) for (let y = Math.max(z[0], M) + hh; y <= Math.min(z[1], 100 - M) - hh; y += 1.5) {
          if (y - hh < M || y + hh > 100 - M) continue;
          const r = rect(x - hw, y - hh, x + hw, y + hh);
          if (blocked.some((q) => hit(r, q)) || placed.some((q) => hit(r, q))) continue;
          const dist = Math.hypot(x - tx, (y - ty) * 1.6);
          if (!best || dist < best.dist) best = { x, y, r, dist };
        }
        if (best) { placed.push(best.r); return { x: best.x, y: best.y, w }; }
      }
      return null;
    };
    // each band's pictures at even spots along its middle line (the main one at the spot nearest the centre)
    const txOf = [];
    bands.forEach((_, j) => {
      const mine = thPics.map((_, i) => i).filter((i) => bandOf[i] === j), pos = mine.map((_, q) => (q + 1) / (mine.length + 1) * 100);
      if (mine[0] === 0) { mine.shift(); txOf[0] = 50; pos.splice(0, pos.length, ...(mine.length <= 4 ? [22, 78, 10, 90].slice(0, mine.length) : mine.map((_, q) => { const k = (q >> 1) + 1, sp = 40 / (Math.ceil(mine.length / 2) + 1); return q % 2 ? 50 + k * sp : 50 - k * sp; }))); }   // the main one in the middle, the others either side
      mine.forEach((i, q) => { txOf[i] = pos[q]; });
    });
    // placed in turn; if one finds no room, all again with the others a little smaller (never under the floor), and the
    // try that places the most is kept
    const attempt = (shrink) => {
    placed.length = 0;
    let mainW = tw;
    return thPics.map((u, i) => {
      const sc = ownSize(i), j = bandOf[i], z = bands[j];
      // even spots along the band's middle line; the main one in its middle
      const tx = txOf[i], ty = (z[0] + z[1]) / 2;
      if (i === 0) { const got = tryPlace(u, 0, region(z), tw * sc, Math.max(16, tw * 0.6) * sc, tx, ty) || tryPlace(u, 0, [M, 100 - M], tw * sc, 12, 50, 50); if (got) mainW = got.w / sc; return got && { ...got, w: got.w / sc }; }
      const floor = (many ? Math.max(10, ts * 0.4) : Math.max(16, ts * 0.6)) * sc, want = Math.max(floor, Math.min(ts, mainW * 0.8) * sc * shrink);   // never tiny; never as big as the main one
      let got = tryPlace(u, i, region(z), want, floor, tx, ty);
      for (let q = 0; !got && q < bands.length; q++) if (q !== j) got = tryPlace(u, i, region(bands[q]), want, floor, 50, (bands[q][0] + bands[q][1]) / 2);   // another band
      return got && { ...got, w: got.w / sc };   // no room anywhere at a fair size: left out (the last resort)
    });
    };
    let best = null;
    for (const shrink of many ? [1, 0.88, 0.76, 0.64, 0.52] : [1, 0.88, 0.76]) {
      const got = attempt(shrink), n0 = got.filter(Boolean).length;
      if (!best || n0 > best.filter(Boolean).length) best = got;
      if (n0 === thPics.length) break;
    }
    return best;
  };
  const spots = spread ? spreadPlaces() : [];
  const thBoxes = thPics.map((u, i) => {
    if (spread) { const p0 = spots[i]; return p0 ? thingBox(u, i, p0.w, p0.x, p0.y, false) : null; }
    if (th.motion === "hero") {
      const at = val("things", "at") || "auto";
      let hw = tw, hy = at === "top" ? 30 : at === "bottom" ? 64 : at === "middle" ? 50 : textAt === "middle" ? 26 : textAt === "bottom" ? 40 : 52;
      if (at === "auto" && n) {   // with characters: in the gap between the text and their heads, made smaller to fit
        const top = textAt === "top" ? 24 : 6, bottom = 100 - 3 - size + 8;
        hw = Math.max(12, Math.min(tw, (bottom - top) / H)); hy = (top + bottom) / 2;
      }
      if (i === 0) return thingBox(u, 0, hw, 50, hy, true);
      // the others beside the hero, clear of its drawing (measured), made smaller until they fit beside it; with no
      // room at its sides, under it
      const hd = drawn(thPics[0]), heroHalf = hw * ownSize(0) * hd[0] / 2, sd = drawn(u), side = i === 1 ? -1 : 1, gap = 3;
      let sw = Math.min(ts, hw) * ownSize(i);
      const room = 50 - 2 - heroHalf - gap;   // from the hero's edge to the frame's edge (2% margin)
      if (sw * sd[0] > room) sw = room / sd[0];
      if (sw >= 8) return thingBox(u, i, sw / ownSize(i), 50 + side * (heroHalf + gap + sw * sd[0] / 2), hy + hw * H * 0.12, false);
      sw = Math.min(ts, hw) * ownSize(i);
      const heroBottom = hy + hw * ownSize(0) * H * hd[1] / 2, y = Math.min(100 - 4 - sw * H * sd[1] / 2, heroBottom + gap + sw * H * sd[1] / 2);
      return thingBox(u, i, sw / ownSize(i), clampX(50 + side * (sw * sd[0] / 2 + gap), sw * sd[0]), y, false);
    }
    if (th.motion === "beside") {
      const open = n === 1 && xs[0] < 50 ? 1 : n === 1 && xs[0] > 50 ? -1 : 1;   // the side away from the character
      const w = i ? ts : tw, side = i ? -open : open, cx = n === 2 ? 50 : (xs[0] ?? 50) + side * 30, cy = n ? 100 - 3 - size * 0.55 : 55;
      return thingBox(u, i, w, clampX(cx + side * w * 0.15, w), n === 2 ? 100 - 3 - size - w * H / 2 + 4 : cy, false);
    }
    if (th.motion === "row") {
      const k = thPics.length, gap = 4, x = 50 + (i - (k - 1) / 2) * (tw + gap);
      const y = textAt === "bottom" ? 52 : textAt === "middle" ? 64 : textAt === "right" ? 70 : 34;
      return thingBox(u, i, tw, clampX(x, tw), y, false);
    }
    const x = i === 1 ? 100 - 5 - tw / 2 : i === 2 ? 100 - 5 - tw / 2 : 5 + tw / 2;   // corners: low left, low right, high right
    return thingBox(u, i, tw, x, i === 2 ? 30 : 80 - tw * H / 2, false);
  });
  const thingBack = thBoxes.filter((x) => x?.behind).map((x) => x.html).join(""), thingHtml = thBoxes.filter((x) => x && !x.behind).map((x) => x.html).join("");
  // big text
  const text = content.text || "";
  let textHtml = "";
  if (bt.motion !== "none" && text) {
    const d = num("big_text", "delay", 0.3), look = `${fontCss("big_text")};color:${val("big_text", "colour")};font-size:${num("big_text", "size", 6)}cqh;`;
    if (bt.motion === "lower-third") textHtml = `<div class="t lower" style="${look}background:${val("big_text", "bar")};${anims([A("t", "from{transform:translateX(-110%)}to{transform:none}", 0.6, 0.4, { easing: "cubic-bezier(.2,.8,.3,1)" })])}">${esc(text)}</div>`;
    else {
      const a = bt.motion === "fade" ? A("t", "from{opacity:0;transform:translateY(10%)}to{opacity:1;transform:none}", 0.8, d)
        : bt.motion === "punch" ? A("t", "0%{transform:scale(2.4);opacity:0}60%{transform:scale(.92);opacity:1}100%{transform:scale(1);opacity:1}", 0.6, 0.2) : "";
      // typewriter: letter by letter (whole letters, so a Hindi letter keeps its vowel signs), so text over several
      // lines comes in line by line instead of being cut at one edge
      let inner = esc(text);
      if (bt.motion === "type") {
        const letters = typeof Intl !== "undefined" && Intl.Segmenter ? [...new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(text)].map((x) => x.segment) : Array.from(text);
        const step = 1 / num("big_text", "speed", 18);
        kf.push(`@keyframes ${id}-ty{from{opacity:0}to{opacity:1}}`);
        inner = letters.map((ch, i) => /\s/.test(ch) ? esc(ch) : `<i style="animation:${id}-ty .01s linear ${(0.3 + i * step).toFixed(3)}s both">${esc(ch)}</i>`).join("");
      }
      textHtml = `<div class="t at-${textAt}" style="${look}${bt.motion === "punch" ? `-webkit-text-stroke:0.06em ${val("big_text", "outline")};paint-order:stroke fill;` : "text-shadow:0 0.06em 0.2em rgba(0,0,0,.55);"}${anims([a, CU("big_text", "bt")])}"><span>${inner}</span></div>`;
    }
  }
  // captions: the narration in short groups of words, each shown while it's said (spread evenly over the scene
  // until word timings from a timing model are given in content.words)
  let capHtml = "";
  // Setup → Subtitles off: no subtitles drawn (the words are still timed, so a talking character's mouth follows them)
  if (cap.motion !== "none" && content.subtitles !== false && said.length) {
    const per = cap.motion === "karaoke" ? 5 : 6, groups = [];
    for (let i = 0; i < said.length; i += per) groups.push(said.slice(i, i + per));
    const look = `${fontCss("captions")};color:${val("captions", "colour")};font-size:${num("captions", "size", 4)}cqh;`;
    const at = cap.motion === "karaoke" ? "kara" : cap.motion === "subtitles" ? "subs" : `at-${val("captions", "position") || "bottom"}`;
    capHtml = `<div class="cap ${at}" style="${look}">${groups.map((g, gi) => {
      const st = g[0].start, en = gi + 1 < groups.length ? groups[gi + 1][0].start : D;
      const show = A(`g${gi}`, "0%,100%{opacity:1}", en - st, st, { easing: "linear", fill: "none" });
      const inner = cap.motion === "words" ? g.map((w, wi) => `<span style="${anims([A(`w${gi}-${wi}`, `0%,100%{color:${val("captions", "highlight") || val("captions", "colour")}}`, w.end - w.start, w.start, { easing: "linear", fill: "none" })])}">${esc(w.word)}</span>`).join(" ")
        : cap.motion === "karaoke" ? `<span class="k" style="--fill:${val("captions", "fill")};${anims([A(`k${gi}`, "from{background-size:0% 100%}to{background-size:100% 100%}", g.at(-1).end - st, st, { easing: "linear" })])}">${esc(g.map((w) => w.word).join(" "))}</span>`
        : esc(g.map((w) => w.word).join(" "));
      return `<div class="g" style="${anims([show])}">${inner}</div>`;
    }).join("")}</div>`;
  }
  // camera and transition (on the whole picture)
  const camAnims = [CU("camera", "cam")].filter(Boolean);
  let camOrigin = "";
  if (cam.motion === "push" || cam.motion === "pull") { const a = 1 + num("camera", "amount", 8) / 100; camAnims.push(A("cam", `from{transform:scale(${cam.motion === "push" ? 1 : a})}to{transform:scale(${cam.motion === "push" ? a : 1})}`, num("camera", "duration", 5))); }
  if (cam.motion === "pan") { const d = (val("camera", "direction") === "right" ? 1 : -1) * num("camera", "distance", 8); camAnims.push(A("cam", `from{transform:scale(1.15) translateX(0)}to{transform:scale(1.15) translateX(${d}%)}`, num("camera", "duration", 5))); }
  if (cam.motion === "face") { camOrigin = `transform-origin:${xs[0] ?? 50}% ${100 - size * 0.78}%;`; camAnims.push(A("cam", `from{transform:scale(1)}to{transform:scale(${1 + num("camera", "amount", 30) / 100})}`, num("camera", "duration", 1.2), num("camera", "delay", 1))); }
  if (cam.motion === "shake") { const s = num("camera", "strength", 2); camAnims.push(A("cam", [0, 1, -1, 1, -1, 0].map((k, i) => `${i * 20}%{transform:translate(${k * s}%, ${(i % 2 ? -1 : 1) * k * s / 2}%)}`).join(""), num("camera", "duration", 0.6), num("camera", "delay", 0.6), { easing: "linear", fill: "none" })); }
  const td = Math.min(num("transition", "duration", 0.5), D / 2), tat = D - td, trAnims = [], outAnims = [];   // outAnims: the picture and its title leave together
  if (tr.custom) outAnims.push(CU("transition", "tr"));
  if (tr.motion === "fade") outAnims.push(A("out", "from{opacity:1}to{opacity:0}", td, tat, { fill: "forwards" }));
  if (tr.motion === "whip") outAnims.push(A("out", `from{translate:0 0;filter:blur(0)}to{translate:${val("transition", "direction") === "right" ? "" : "-"}120% 0;filter:blur(6px)}`, td, tat, { easing: "ease-in", fill: "forwards" }));
  if (tr.motion === "black") trAnims.push(A("tr", "from{background:#000;opacity:0}to{background:#000;opacity:1}", td, tat, { fill: "forwards" }));
  if (tr.motion === "flash") { const c = val("transition", "colour"); trAnims.push(A("tr", `0%{background:${c};opacity:0}50%{background:${c};opacity:1}100%{background:${c};opacity:0}`, td, tat, { fill: "forwards" })); }
  const sndHtml = !opts.preview ? "" : snd.motion === "music" ? `<div class="snd">♪ ${esc((S.audio || []).find((x) => x.id === val("sound", "track"))?.name || snd.name)} · ${val("sound", "volume")}%</div>` : snd.id ? `<div class="snd">♪ ${esc(snd.name)}</div>` : "";
  const css = `${S_}{position:absolute;inset:0;overflow:hidden;background:#0b0c0e;container-type:size}
${S_} *{box-sizing:border-box}
${S_} .cam{position:absolute;inset:0}
${S_} .ov{position:absolute;inset:0;pointer-events:none}
${S_} .bg{position:absolute;inset:-2%}
${S_} .mf{position:absolute;inset:0;transform:scaleX(-1)} ${S_} .mo{position:absolute;inset:0;pointer-events:none}
${S_} .px{position:absolute;inset:0} ${S_} .bgm{position:absolute;inset:0;overflow:hidden;pointer-events:none}
${bgm.css}
${S_} .fx{width:100%;height:100%;transform:scaleX(-1)}
${S_} .c{position:absolute;bottom:3%;transform:translateX(-50%);aspect-ratio:1/2}
${S_} .c img{height:100%;width:100%;display:block;object-fit:contain;object-position:bottom}
${S_} .c .rig{height:100%;width:100%}
${S_} .th{position:absolute;aspect-ratio:1;translate:-50% -50%}
${S_} .th img,${S_} .th .rig,${S_} .th .lt{width:100%;height:100%;object-fit:contain;filter:drop-shadow(0 .4cqh .8cqh rgba(0,0,0,.35))}
${S_} .th .lt img{filter:none}
${S_} .th .lt svg{overflow:hidden!important}
${S_} .th .tb{position:absolute;pointer-events:none}
${S_} .th .rig svg{width:100%;height:100%;display:block;overflow:visible}
${S_} .th .rig.plain svg{overflow:hidden}
${S_} .c .rig svg{height:100%;width:100%;display:block;overflow:visible}
${partCss.join("\n")}
${S_} .t{position:absolute;left:6%;right:6%;text-align:center;line-height:1.1}
${S_} .t.at-top{top:8%} ${S_} .t.at-middle{top:42%} ${S_} .t.at-bottom{bottom:26%} ${S_} .t.at-right{left:52%;right:4%;top:30%;text-align:left}
${S_} .t.lower{left:0;right:auto;bottom:24%;padding:.4em 1em .4em 6%;text-align:left;border-radius:0 .3em .3em 0;max-width:90%}
${S_} .t i{font-style:normal}
${S_} .cap{position:absolute;left:6%;right:6%;text-align:center;line-height:1.25;text-shadow:0 .08em .25em rgba(0,0,0,.7)}
${S_} .cap.at-bottom,${S_} .cap.kara{bottom:7%} ${S_} .cap.at-middle{top:46%} ${S_} .cap.at-top{top:7%} ${S_} .cap.subs{bottom:6%}
${S_} .cap .g{position:absolute;left:0;right:0;bottom:0;opacity:0}
${S_} .cap.at-top .g,${S_} .cap.at-middle .g{top:0;bottom:auto}
${S_} .cap.subs .g{background:rgba(0,0,0,.45);padding:.2em .4em;border-radius:.2em;text-shadow:none;left:50%;right:auto;transform:translateX(-50%);width:max-content;max-width:100%}
${S_} .cap .k{background:linear-gradient(var(--fill),var(--fill)) no-repeat 0 0/0% 100%;background-color:rgba(0,0,0,.55);padding:.1em .3em;border-radius:.2em;-webkit-box-decoration-break:clone;box-decoration-break:clone}
${S_} .tr{position:absolute;inset:0;pointer-events:none;opacity:0}
${S_} .snd{position:absolute;top:3%;left:4%;font-size:3.2cqh;color:#fff;background:rgba(0,0,0,.45);padding:.15em .5em;border-radius:99px;font-family:-apple-system,sans-serif}
${kf.join("\n")}`;
  const html = `<div id="${id}" class="ps-scene"><style>${css}</style>
<div class="cam" style="${camOrigin}${anims([...camAnims, ...(content.keepBgOut ? [] : outAnims)])}">${pxBg ? `<div class="px" style="${anims([pxBg])}">` : ""}${placeMorph?.flip ? `<div class="mf">` : ""}<div class="bg" style="${bgLook};${anims([bgAnim, CU("background", "bg")])}">${bgVidHtml}</div>${placeMorph?.flip ? "</div>" : ""}${pxBg ? "</div>" : ""}${bgm.html}${morphLayers(placeMorph)}${pxFg ? `<div class="px" style="${anims([pxFg])}">` : ""}${content.keepBgOut ? `<div style="position:absolute;inset:0;${anims(outAnims)}">` : ""}${thingBack}${charHtml}${thingHtml}${content.keepBgOut ? "</div>" : ""}${pxFg ? "</div>" : ""}</div>
<div class="ov" style="${anims(outAnims)}">${textHtml}</div>
${capHtml}<div class="tr" style="${anims(content.keepBgOut ? [] : trAnims)}"></div>${sndHtml}</div>`;
  return { html, duration: D };
}
// A rigged SVG character made ready to sit inside a scene: its ids get a prefix (so two characters, or the same one
// twice, never mix), each part named ps-<part> gets the class p-<part> and its pivot (data-pivot="x y" in the SVG's
// own units, else: arms and legs at their top, the head at its bottom, the eyes and mouth at their centre), and it
// fills its box standing on the bottom. Anything that could run is dropped again, to be safe. {html, parts}.
function rigSvg(code, prefix, align = "xMidYMax meet") {
  const doc = new DOMParser().parseFromString(code, "image/svg+xml"), svg = doc.documentElement;
  if (svg.nodeName !== "svg" || doc.querySelector("parsererror")) return null;
  doc.querySelectorAll("script, foreignObject, iframe, object, embed").forEach((n) => n.remove());
  const parts = [], ids = new Map();
  doc.querySelectorAll("*").forEach((el) => {
    [...el.attributes].forEach((a) => { if (/^on/i.test(a.name) || /javascript:/i.test(a.value)) el.removeAttribute(a.name); });
    if (el.id) { const nid = `${prefix}-${el.id}`; ids.set(el.id, nid); el.id = nid; }
  });
  doc.querySelectorAll("*").forEach((el) => [...el.attributes].forEach((a) => {   // url(#x) and href="#x" follow the new ids
    let v = a.value.replace(/url\(\s*#([^)\s]+)\s*\)/g, (m, k) => ids.has(k) ? `url(#${ids.get(k)})` : m);
    if (/(^|:)href$/.test(a.name) && v.startsWith("#") && ids.has(v.slice(1))) v = "#" + ids.get(v.slice(1));
    if (v !== a.value) el.setAttribute(a.name, v);
  }));
  doc.querySelectorAll(`[id^="${prefix}-ps-"]`).forEach((el) => {
    const part = el.id.slice(prefix.length + 4);
    parts.push(part);
    el.classList.add(`p-${part}`);
    const pv = (el.getAttribute("data-pivot") || "").trim().split(/[\s,]+/).map(Number);
    const origin = pv.length === 2 && pv.every(Number.isFinite) ? `transform-box:view-box;transform-origin:${pv[0]}px ${pv[1]}px`
      : `transform-box:fill-box;transform-origin:${PART_ORIGIN[part] || (/^(arm|leg)/.test(part) ? "50% 0%" : "50% 50%")}`;
    el.setAttribute("style", `${el.getAttribute("style") || ""};${origin}`);
  });
  svg.removeAttribute("width"); svg.removeAttribute("height");
  svg.setAttribute("preserveAspectRatio", align);
  return { html: new XMLSerializer().serializeToString(svg), parts };
}
// A picture's own Movements (✎ Edit → Movements), by its address: {moves: {talk|blink|nod|wave|walk|idle: {on, speed, amount, part, note}}, custom: [...]}.
const URL_MOVES = {};   // a scene picture's address → its picture's Movements (a card's picture is a copy of a library one)
function movesOf(pic) {
  if (pic && typeof pic === "object" && pic.moves) return pic.moves;
  const u = typeof pic === "object" ? pic?.url : pic;
  if (!u) return {};
  if (URL_MOVES[u]) return URL_MOVES[u];
  const x = (S.images || []).find((y) => u === "/" + y.url || u === y.url || u.endsWith("/" + y.url));
  return x?.moves || {};
}
// Moves of its own (✎ Edit → Movements): a part swings, nods, bobs, pulses, spins, blinks, glows or shakes, always, only
// while the narration is spoken, or only when it isn't.
// A picture's move (image.moves.custom[n]) as steps: a movement from Catalog → Templates → Movements, steps of its own
// (a movement being made), or an older single part + kind.
const movementOf = (id) => (S.movements || []).find((m) => m.id === id);
function moveSteps(c) {
  if (c.movement) { const m = movementOf(c.movement); return m?.steps ? { steps: m.steps, when: c.when || m.when } : null; }
  if (c.steps) return { steps: c.steps, when: c.when };
  if (c.part && c.kind) return { steps: [{ part: c.part, kind: c.kind }], when: c.when };
  return null;
}
// Moves of its own: each step moves one named part (swing, nod, bob, pulse, spin, blink, glow, shake), so a movement can
// move several parts, and a part can do two at once (each move animates its own property: rotate, translate, scale,
// opacity). Always, only while the words are spoken, or only when they aren't.
function ownMoves(mv, parts, key, t0, said, P, A) {
  (mv.custom || []).forEach((c, n) => {
    if (c.on === false) return;
    const ms = moveSteps(c);
    if (!ms) return;
    const s0 = said[0]?.start ?? 0, s1 = said.at(-1)?.end ?? 0, when = ms.when || "always";
    ms.steps.forEach((st, k) => {
      const f = OWN_MOVES[st.kind];
      if (!f || !parts.includes(st.part)) return;
      const a = Number(st.amount ?? 1) * Number(c.amount ?? 1) * (st.mirror ? -1 : 1), v = Number(st.speed || 1) * Number(c.speed || 1);
      const [frames, dur, easing] = f(a), d = dur / v, nm = `om${key}${n}x${k}`, o = { fill: "none", easing: easing || "ease-in-out" };
      if (when === "talking") { if (said.length) P(st.part, [A(nm, frames, d, s0, { ...o, iter: Math.max(1, Math.floor((s1 - s0) / d)) })]); }
      else P(st.part, [A(nm, frames, d, when === "still" && said.length ? s1 : t0, { ...o, iter: "infinite" })]);
    });
  });
}
// The kinds of move of your own: keyframes for an amount a (1 = as built), seconds, easing.
const OWN_MOVES = {
  swing: (a) => [`0%,100%{rotate:${(-12 * a).toFixed(1)}deg}50%{rotate:${(12 * a).toFixed(1)}deg}`, 1.2],
  nod: (a) => [`0%,100%{rotate:0deg}30%{rotate:${(8 * a).toFixed(1)}deg}60%{rotate:${(-3 * a).toFixed(1)}deg}`, 1.4],
  bob: (a) => [`0%,100%{translate:0 0}50%{translate:0 ${(-4 * a).toFixed(1)}%}`, 1.6],
  pulse: (a) => [`0%,100%{scale:1}50%{scale:${(1 + 0.08 * Math.abs(a)).toFixed(3)}}`, 1.2],
  spin: (a) => [`from{rotate:0deg}to{rotate:${a < 0 ? -360 : 360}deg}`, 3, "linear"],
  blink: () => ["0%,94%,100%{scale:1 1}97%{scale:1 .1}", 3.4, "linear"],
  glow: (a) => [`0%,100%{opacity:${Math.max(0, 1 - 0.45 * Math.abs(a)).toFixed(2)}}50%{opacity:1}`, 1.6],
  shake: (a) => [`0%,100%{translate:0 0}25%{translate:${(2 * a).toFixed(1)}% 0}75%{translate:${(-2 * a).toFixed(1)}% 0}`, 0.3],
};
// Where a part turns from when its drawing gives no data-pivot="x y" (in the SVG's own units, which is best).
const PART_ORIGIN = { head: "50% 100%", tail: "0% 50%", "wing-l": "100% 60%", "wing-r": "0% 60%", "ear-l": "50% 100%", "ear-r": "50% 100%", fin: "0% 50%", petals: "50% 100%", leaves: "50% 100%" };
// The parts a drawn thing can name (id="ps-<part>"), and their loop: keyframes, seconds, easing. Pairs (-l, -r) are
// mirrored: wings flap together, legs take turns, eyes blink together.
const THING_PARTS = {
  tail: ["0%,100%{transform:rotate(-14deg)}50%{transform:rotate(14deg)}", 0.55],
  "wing-l": ["0%,100%{transform:rotate(0)}50%{transform:rotate(-28deg)}", 0.45],
  "wing-r": ["0%,100%{transform:rotate(0)}50%{transform:rotate(28deg)}", 0.45],
  head: ["0%,100%{transform:rotate(0)}30%{transform:rotate(-6deg)}70%{transform:rotate(5deg)}", 3.2],
  eyes: ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "eye-l": ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "eye-r": ["0%,94%,100%{transform:scaleY(1)}97%{transform:scaleY(.1)}", 3.4, "linear"],
  "ear-l": ["0%,80%,100%{transform:rotate(0)}86%{transform:rotate(-14deg)}92%{transform:rotate(4deg)}", 2.6],
  "ear-r": ["0%,80%,100%{transform:rotate(0)}86%{transform:rotate(14deg)}92%{transform:rotate(-4deg)}", 3.4],
  "leg-l": ["0%,100%{transform:rotate(-10deg)}50%{transform:rotate(10deg)}", 0.8],
  "leg-r": ["0%,100%{transform:rotate(10deg)}50%{transform:rotate(-10deg)}", 0.8],
  fin: ["0%,100%{transform:rotate(-10deg)}50%{transform:rotate(10deg)}", 1.1],
  petals: ["0%,100%{transform:scale(1)}50%{transform:scale(1.06)}", 2.8],
  leaves: ["0%,100%{transform:rotate(-4deg)}50%{transform:rotate(4deg)}", 2.4],
  spin: ["from{transform:rotate(0)}to{transform:rotate(360deg)}", 3, "linear"],
  glow: ["0%,100%{opacity:.55}50%{opacity:1}", 1.6],
  flame: ["0%,100%{transform:scale(1,1)}25%{transform:scale(.94,1.08)}50%{transform:scale(1.05,.95)}75%{transform:scale(.97,1.05)}", 0.7],
};
// SVG characters' code, fetched once (scenes are drawn without waiting: a character not loaded yet shows as a picture).
const SVG_TEXT = {};
function svgChar(url) {
  if (!url || !/\.svg(\?|$)/i.test(url)) return url;
  if (typeof SVG_TEXT[url] === "string") return { url, svg: SVG_TEXT[url] };
  if (!SVG_TEXT[url]) SVG_TEXT[url] = fetch(url).then((r) => r.ok ? r.text() : "").then((t) => { SVG_TEXT[url] = /<svg[\s>]/i.test(t) ? t : ""; return SVG_TEXT[url]; }).catch(() => (SVG_TEXT[url] = ""));
  return url;
}
setTimeout(() => [...SAMPLE.chars, ...SAMPLE.things].forEach(svgChar), 0);   // the preview characters, loaded once
const svgChars = async (urls) => { await Promise.all(urls.map((u) => (svgChar(u), SVG_TEXT[u]))); return urls.map(svgChar); };
// Plays a scene made of these blocks on a stage element, with sample pictures: the same HTML a renderer gets, looping.
// play = false draws it still (as it looks a moment before it ends). Calling it again on the same stage replaces it.
function tplPreview(stage, slots, settings = {}, play = true, content = null, duration = 5.6) {
  stage._stop?.();
  const nChars = (blockOf(slots.layout)?.needs?.characters) ?? 0;
  const draw = () => {
    if (!stage.isConnected) return stage._stop?.();   // its page was left
    const c0 = content || { place: SAMPLE.place, chars: SAMPLE.chars.slice(0, Math.max(nChars, 0)), things: SAMPLE.things, text: SAMPLE.text, narration: SAMPLE.narration };
    const { html } = sceneDoc(slots, settings, { ...c0, chars: (c0.chars || []).map(svgChar), things: (c0.things || []).map(svgChar) }, { duration, preview: true });
    stage._lt?.(); stage._lt = null;
    stage.innerHTML = html;
    playLotties(stage, play).then((stop) => { stage._lt = stop; });
    if (!play) stage.querySelectorAll("*").forEach((el) => { el.style.animationPlayState = "paused"; el.style.animationDelay = "-4.5s"; });
  };
  draw();
  const loading = [...Object.values(SVG_TEXT).filter((v) => v instanceof Promise),   // an SVG character still loading, or a thing being measured: draw again once it's here
    ...(content || { things: SAMPLE.things }).things?.map((u) => FIT[fitKey(u)]).filter((v) => v instanceof Promise) || []];
  if (loading.length) Promise.all(loading).then(() => { if (stage.isConnected && (stage._stop || !play)) draw(); });
  if (!play) return;
  const timer = setInterval(draw, duration * 1000 + 350);
  stage._stop = () => { clearInterval(timer); stage._lt?.(); stage._lt = null; stage._stop = null; };
}
// A preview stage that plays while the pointer is on its card (cards on a page don't all play at once).
// A preview spot: empty until ▶ is pressed (nothing is built or animated before that), ⏹ stops it and empties it
// again. get() gives [slots, settings] at the moment it plays, so changed settings show on the next ▶ (or refresh()).
const previewBox = (cls) => `<div class="tp-pv ${cls}"><div class="tp-stage"></div><button type="button" class="tp-pv-play" data-tip="Play a preview with sample pictures" aria-label="Play the preview">▶</button><span class="tp-pv-note">Preview</span></div>`;
function wirePreviewBox(box, get) {
  const stage = $(".tp-stage", box), btn = $(".tp-pv-play", box);
  const stop = () => { stage._stop?.(); stage.innerHTML = ""; box.classList.remove("on"); btn.textContent = "▶"; btn.dataset.tip = "Play a preview with sample pictures"; };
  const play = () => { const [slots, settings, content, duration] = get(); tplPreview(stage, slots, settings, true, content, duration); box.classList.add("on"); btn.textContent = "⏹"; btn.dataset.tip = "Stop the preview"; };
  btn.onclick = (e) => { e.preventDefault(); e.stopPropagation(); hideTip(); if (box.classList.contains("on")) stop(); else play(); };
  return { refresh: () => { if (box.classList.contains("on")) play(); }, stop };
}
// A block's or template's instruction with values filled in (as the server does it), for showing what a renderer follows.
function fillInstr(b, values = {}) {
  let t = b?.instruction || "";
  for (const s of b?.settings || []) {
    let v = values[s.key] ?? s.default;
    if (s.type === "image") v = v ? `${v} (${(S.images || []).find((x) => x.id === v)?.name || "?"})` : "(none: use the place)";
    if (s.type === "audio") v = v ? `${v} (${(S.audio || []).find((x) => x.id === v)?.name || "?"})` : "(none: choose by mood)";
    if (s.type === "font") v = fontOf(v).name;
    t = t.replaceAll(`{${s.key}}`, String(v));
  }
  return t;
}
const tplInstr = (slots, settings = {}) => TPL_SLOTS.map((k) => fillInstr(blockOf(slots[k]), { ...(settings[k] || {}) })).filter(Boolean).join("\n");
// A block shown on its own: the "Story card" template with this block in its slot.
const soloSlots = (b) => ({ ...(tplOf("story-card")?.slots || {}), ...(b.kind === "layout" && b.needs?.characters === 0 ? { character: "still-character" } : {}), [b.kind]: b.id });

// Resources → Templates: Templates, Template blocks (every block, in a folder per kind: layouts, backgrounds,
// characters, big text, captions, camera, transitions, sound), Audios and Images.
// /templates/<kind> (older links) opens Template blocks with that folder open.
const TP_TABS = ["templates", "motion", "movements", "audios", "images", "videos"];
let TP_PLAYING = "";
let MI_KIND = "";   // the kind of block Template blocks shows (a tab along the top); TP_PLAYING: what the play area plays ("tpl:<id>" or "blk:<id>"), so it carries on when the page is drawn again
const tplTagsOf = (t) => { const n = Number(t.needs?.characters || 0);
  return [t.builtin ? "built in" : "yours", n ? `${n} character${n === 1 ? "" : "s"}` : "no characters", ...(t.needs?.place === "required" ? ["needs a place"] : []), ...(t.needs?.text === "required" ? ["needs words"] : []), ...(t.tags || [])]; };
const blkTagsOf = (b) => [b.builtin ? "built in" : "yours", ...(b.tags || [])];
const tagLine = (x) => (x.tags || []).length ? `<div class="tp-tags">${x.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : "";
// Catalog → Templates' own tabs: Templates, Template blocks, Movements.
const tplSubNav = (tab) => `<nav class="re-tabs sub-nav" aria-label="Templates">${[["templates", "▤", "Templates", TPL().templates.length], ["motion", "🧩", "Template blocks", TPL().blocks.length], ["movements", "🦴", "Movements", (S.movements || []).length]].map(([k, ic, l, n]) => `<a href="${addr("templates", k)}" class="re-tab ${k === tab ? "on" : ""}" ${k === tab ? 'aria-current="page"' : ""}>${ic} ${l} <span class="muted">${n}</span></a>`).join("")}</nav>`;
// Catalog → Templates → Movements: every movement as a card (yours first), the player and the chosen one on the right.
const MVC = { sel: "", draft: null, on: "" };
function renderMovements() {
  const all = S.movements || [], sk = "mvc", tagsOf = (m) => [m.builtin ? "built in" : "yours", ...(m.action ? ["drawn by the studio"] : (m.steps || []).length > 1 ? ["complex"] : []), ...(m.tags || [])];
  const tf = tagFilter(sk, all, tagsOf), list = tf.list.filter((m) => matches(sk, [m.name, m.description, ...tagsOf(m)].join(" ")));
  const rigged = (S.images || []).filter((x) => (x.rig || []).length && !x.hidden);
  const cur = MVC.draft || all.find((m) => m.id === MVC.sel) || null;
  $("#main").innerHTML = `
    <nav class="page-tabs" aria-label="Catalog"><span class="pt-title">${appIcon("templates", 22)} Catalog</span>${tpTabs("movements")}</nav>
    ${tplSubNav("movements")}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>Movements</h2>${help("One shared set of movements for rigged pictures (SVG drawings with named parts: ps-head, ps-arm-l, ps-tail…). The first six are drawn by the studio itself (talking with the words, blinking, nodding, waving, walking in, the idle loops of tails and wings). The rest are made of steps: a named part and a move (swing, nod, bob, pulse, spin, blink, glow, shake); several steps make a complex movement, and one part can do two moves at once. A picture's ✎ Edit → Movements picks from here only. Agents read the descriptions.")}</div>
      <button type="button" class="icon-only mvc-new" data-tip="New movement" aria-label="New movement">＋</button></div></div>
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search"><span class="grow"></span>${searchBox(sk, "Search movements…")}</div>${tf.html}
      <div class="card-grid tp-grid">${list.map((m) => `<div class="tp-card ${cur?.id === m.id ? "on" : ""}" data-mvc="${esc(m.id)}" tabindex="0" role="button"><div class="tp-card-body"><b class="tp-name">${esc(m.name)}</b>
        <div class="muted tp-note">${esc(m.description || "")}</div>${(m.tags || []).length ? `<div class="tag-line">${m.tags.map((t) => `<span class="tag-chip small">${esc(t)}</span>`).join("")}</div>` : ""}
        <div class="muted" style="font-size:11px">${m.action ? "drawn by the studio" : esc(moveParts(m).join(", "))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${m.builtin ? "" : "ready"}">${m.builtin ? "built in" : "yours"}</span>${(m.steps || []).length > 1 ? `<span class="badge">${m.steps.length} steps</span>` : ""}</div></div></div>`).join("") || `<div class="empty">Nothing matches.</div>`}</div></div>
    <div class="tp-play card mvc-side" role="region" aria-label="Play area"><div class="row between" style="gap:6px;flex-wrap:wrap"><b>${cur ? esc(cur.name || "A new movement") : "Play area"}</b>
        <span class="row" style="gap:6px"><select class="mvc-on" style="width:auto" aria-label="Played on"><option value="">Sample character</option>${rigged.map((x) => `<option value="${esc(x.id)}" ${MVC.on === x.id ? "selected" : ""}>${esc(short(x.name, 30))}</option>`).join("")}</select>${tryWith(cur?.action === "wave" ? "wave" : cur?.action === "walk" ? "walk-in" : "talk")}</span></div>
      <div class="mvc-stage tp-stage"></div>
      <div class="mvc-form">${cur ? (cur.action ? `<div class="muted" style="font-size:13px;margin-top:8px">${esc(cur.description)}</div><div class="muted" style="font-size:12px;margin-top:6px">Drawn by the studio itself: a picture's ✎ Edit → Movements sets how fast and how big.</div>`
        : `${movementForm(cur, cur.builtin)}<div class="row" style="justify-content:flex-end;gap:8px;margin-top:10px">${cur.builtin ? `<button type="button" class="small mvc-dup">⧉ Duplicate to change</button>`
          : `${MVC.draft ? "" : `<button type="button" class="ghost danger small mvc-del">Delete</button>`}<button type="button" class="ghost small mvc-cancel">${MVC.draft ? "Cancel" : "Close"}</button><button type="button" class="small mvc-save">${MVC.draft ? "Add to the catalog" : "Save"}</button>`}</div>`)
        : `<div class="muted" style="font-size:13px;margin-top:8px">Click a movement to play it here and see its steps, or ＋ to make one.</div>`}</div></div></div>`;
  const side = $(".mvc-side"), stage = $(".mvc-stage", side);
  const pic = () => { const im = rigged.find((x) => x.id === $(".mvc-on", side).value); return im ? { url: "/" + im.url } : { url: SAMPLE.chars[0] }; };
  const play = () => {
    if (!cur) return;
    const f = !cur.action && $(".mf", side) ? readMovementForm(side) : cur;
    playMoves(stage, pic(), cur.action ? {} : { custom: [{ steps: f.steps, when: f.when }] }, $(".mv-with", side).value, f.name);
  };
  if (cur && !cur.action && !cur.builtin) wireMovementForm(side, () => { clearTimeout(play.t); play.t = setTimeout(play, 400); });
  $(".mvc-on", side).onchange = (e) => { MVC.on = e.target.value; play(); };
  $(".mv-with", side).onchange = play;
  wireTagFilter(sk, renderMovements); wireSearch(sk, renderMovements);
  $$("[data-mvc]").forEach((el) => { el.onclick = () => { MVC.sel = el.dataset.mvc; MVC.draft = null; renderMovements(); }; el.onkeydown = (e) => { if (e.key === "Enter") el.click(); }; });
  $(".mvc-new").onclick = () => { MVC.draft = { name: "", description: "", tags: [], when: "always", steps: [{ part: "head", kind: "bob" }] }; renderMovements(); };
  $(".mvc-dup", side)?.addEventListener("click", () => { MVC.draft = { ...JSON.parse(JSON.stringify(cur)), id: undefined, builtin: false, name: cur.name + " (mine)" }; renderMovements(); });
  $(".mvc-cancel", side)?.addEventListener("click", () => { MVC.draft = null; MVC.sel = ""; renderMovements(); });
  $(".mvc-del", side)?.addEventListener("click", async () => {
    if (!confirm(`Delete the movement “${cur.name}”? It moves to Recently deleted (⚙ ▾).`)) return;
    if (await call("DELETE", `movements/${cur.id}`).catch(() => null)) { S.movements = (S.movements || []).filter((m) => m.id !== cur.id); MVC.sel = ""; renderMovements(); toast("Deleted"); }
  });
  $(".mvc-save", side)?.addEventListener("click", async () => {
    const f = readMovementForm(side);
    if (!f.name) return toast("Give the movement a name.");
    const d = await call("POST", "movements", MVC.draft ? f : { id: cur.id, ...f }).catch(() => null);
    if (!d) return;
    S.movements = [d, ...(S.movements || []).filter((m) => m.id !== d.id)];
    MVC.draft = null; MVC.sel = d.id; toast(`Saved “${d.name}”`); renderMovements();
  });
  if (cur) play();
}
function renderTemplates() {
  const kindOpen = TPL_SLOTS.includes(view.reelId) ? view.reelId : "";
  const tab = kindOpen ? "motion" : TP_TABS.includes(view.reelId) ? view.reelId : "templates";
  if (tab === "audios" || tab === "images" || tab === "videos") return renderTemplateMedia(tab);
  if (tab === "movements") return renderMovements();
  if (renderTemplates.tab !== tab) TP_PLAYING = "";   // another tab: nothing carries on
  renderTemplates.tab = tab;
  if (kindOpen) MI_KIND = kindOpen;
  if (!TPL_SLOTS.includes(MI_KIND)) MI_KIND = TPL_SLOTS[0];
  const sk = tab === "templates" ? "tp-templates" : "mi-" + MI_KIND, tagsOf = tab === "templates" ? tplTagsOf : blkTagsOf;
  const here = tab === "templates" ? TPL().templates : TPL().blocks.filter((b) => b.kind === MI_KIND);
  const tf = tagFilter(sk, [...here.filter((x) => !x.builtin), ...here.filter((x) => x.builtin)], tagsOf);   // yours first
  const list = tf.list.filter((x) => matches(sk, [x.name, x.note, ...tagsOf(x)].join(" ")));
  const playBtn = `<span class="tp-card-play" aria-hidden="true">▶</span>`;   // shows ▶, or ⏹ while it plays
  const tplCard = (t) => `<div class="tp-card" data-tpl="${esc(t.id)}" tabindex="0" role="button">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${playBtn}<b class="tp-name grow">${esc(t.name)}</b>
        ${kebab(t.builtin ? [["open", "👁 Open"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"]] : [["open", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note">${esc(t.note || "")}</div>${tagLine(t)}
        <div class="tp-needs">Needs: ${esc(needsText(t.needs))}</div>
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${t.builtin ? "" : "ready"}">${t.builtin ? "built in" : "yours"}</span>${tpUsedBy(t.id).length ? `<span class="badge">${tpUsedBy(t.id).length} project${tpUsedBy(t.id).length === 1 ? "" : "s"}</span>` : ""}</div></div></div>`;
  const blkCard = (b) => `<div class="tp-card" data-blk="${esc(b.id)}" tabindex="0" role="button">
      <div class="tp-card-body"><div class="row between" style="gap:4px;align-items:flex-start">${playBtn}<b class="tp-name grow">${esc(b.name)}</b>
        ${kebab(b.builtin ? [["edit", "👁 Open"], ["dup", "⧉ Duplicate to change"], ["tags", "🏷 Tags"]] : [["edit", "✎ Edit"], ["dup", "⧉ Duplicate"], ["tags", "🏷 Tags"], ["del", "🗑 Delete", "danger"]])}</div>
        <div class="muted tp-note">${esc(b.note || "")}</div>${tagLine(b)}
        <div class="row" style="gap:4px;margin-top:auto"><span class="badge ${b.builtin ? "" : "ready"}">${b.builtin ? "built in" : `yours · like ${esc(blockOf(b.base)?.name || b.base)}`}</span></div></div></div>`;
  const card = tab === "templates" ? tplCard : blkCard;
  const pg = pageOf(sk, list), bar = pageBar(sk, pg, list.length);
  const grid = `<div data-pg-anchor="${esc(sk)}"></div>${bar}<div class="card-grid tp-grid">${pg.items.map(card).join("") || `<div class="empty">Nothing matches.</div>`}</div>${bar}`;
  // Template blocks: a tab along the top for each kind of block
  const tplSub = tplSubNav(tab);
  const miTabs = tab === "motion" ? `<nav class="re-tabs sub-nav mi-nav" aria-label="Kinds of block">${TPL_SLOTS.map((k) => `<a href="${addr("templates", k)}" class="re-tab ${k === MI_KIND ? "on" : ""}" ${k === MI_KIND ? 'aria-current="page"' : ""} data-tip="${esc(kindNote(k))}"><span class="mi-ic">${KIND_ICON[k]}</span> ${esc(kindName(k))} <span class="muted">${TPL().blocks.filter((b) => b.kind === k).length}</span></a>`).join("")}</nav>` : "";
  $("#main").innerHTML = `
    <nav class="page-tabs" aria-label="Catalog"><span class="pt-title">${appIcon("templates", 22)} Catalog</span>
      ${tpTabs(tab)}</nav>
    ${tplSub}
    <div class="card"><div class="row between"><div class="row" style="gap:6px"><h2>${tab === "templates" ? "Templates" : "Template blocks"}</h2>
      ${help(tab === "templates" ? "A template is how a scene made by the studio looks and moves: one block from each folder of Template blocks (layout, background, characters, big text, captions, camera, transition, sound), with its own settings. Every project can use any of them: a project picks the ones it uses and its default; a video and a scene can choose another; a scene can change one part. The pictures come from the scene's characters, places and things. Click a card to play it in the play area on the right; its ⋮ opens it to see or change it. Built-in templates can't be changed: duplicate one to make it yours."
        : "The building blocks of templates: how the picture is laid out, how the background, characters, big text and captions move, the camera, the transition to the next scene, and the sound. One folder per kind. Blocks are styles and moves, never pictures. Built-in ones can't be changed: duplicate one to make your own, with its own settings. Click a card to play it in a sample scene, in the play area on the right; its ⋮ opens it.")}</div>
      ${tab === "templates" ? `<button type="button" class="icon-only" id="tp-new" data-tip="New template (starts as a copy of Story card)" aria-label="New template">＋</button>` : `<button type="button" class="icon-only" id="blk-new" data-tip="A new ${esc(kindName(MI_KIND).replace(/s$/, "").toLowerCase())} block of your own" aria-label="New block">＋</button>`}</div></div>
    ${miTabs}
    <div class="tp-layout"><div class="tp-list"><div class="row tp-search">${tab === "motion" ? `<span class="muted" style="font-size:12px">${esc(kindNote(MI_KIND))}</span>` : ""}<span class="grow"></span>${searchBox(sk, tab === "templates" ? "Search templates…" : `Search ${kindName(MI_KIND)}…`)}</div>
    ${tf.html}${grid}</div>
    <div class="tp-play card" role="region" aria-label="Play area"><div class="row between" style="gap:6px"><b class="tp-play-name">Play area</b>
      <button type="button" class="ghost small tp-play-stop" hidden data-tip="Stop it">⏹ Stop</button></div>
      <div class="tp-pv tp-play-pv"><div class="tp-stage"></div><span class="tp-pv-note">Press ▶ on a card to play it here</span></div>
      <div class="muted tp-play-note" style="font-size:12px">With sample pictures. Only one plays at a time.</div></div></div>`;
  wirePageBars($("#main"), () => renderPage());
  wireSearch(sk, () => { delete PG[sk]; renderPage(); });
  wireTagFilter(sk, () => { delete PG[sk]; renderPage(); });
  $("#tp-new")?.addEventListener("click", () => go("template", "new"));
  $("#blk-new")?.addEventListener("click", () => newBlockDialog(MI_KIND));
  // the play area: one stage on the right; ▶ on a card plays that card there (again: stops it). It carries on after the
  // page is drawn again (TP_PLAYING), and stops when another page is opened.
  const pa = $(".tp-play"), paStage = $(".tp-stage", pa), paStop = () => {
    paStage._stop?.(); paStage.innerHTML = ""; $(".tp-play-pv", pa).classList.remove("on"); $(".tp-play-stop", pa).hidden = true;
    $(".tp-play-name", pa).textContent = "Play area"; $$(".tp-card.playing").forEach((c) => { c.classList.remove("playing"); $(".tp-card-play", c).textContent = "▶"; });
    TP_PLAYING = "";
  };
  const paPlay = (el, name, get) => {
    paStop();
    const [slots, settings] = get();
    tplPreview(paStage, slots, settings, true);
    $(".tp-play-pv", pa).classList.add("on"); $(".tp-play-stop", pa).hidden = false; $(".tp-play-name", pa).textContent = "▶ " + name;
    el.classList.add("playing"); $(".tp-card-play", el).textContent = "⏹";
    TP_PLAYING = el.dataset.tpl ? "tpl:" + el.dataset.tpl : "blk:" + el.dataset.blk;
  };
  $(".tp-play-stop", pa).onclick = paStop;
  const wirePlay = (el, name, get) => {   // clicking the card (not its ⋮) plays it in the play area; again stops it
    const toggle = () => { hideTip(); if (el.classList.contains("playing")) paStop(); else paPlay(el, name, get); };
    el.onclick = (e) => { if (!e.target.closest(".kebab")) toggle(); };
    el.onkeydown = (e) => { if (e.target === el && (e.key === "Enter" || e.key === " ")) { e.preventDefault(); toggle(); } };
    if (TP_PLAYING === (el.dataset.tpl ? "tpl:" + el.dataset.tpl : "blk:" + el.dataset.blk)) paPlay(el, name, get);
  };
  $$("[data-tpl]").forEach((el) => {
    const t = tplOf(el.dataset.tpl);
    wirePlay(el, t.name, () => [t.slots, t.settings]);
    const open = () => go("template", t.id);
    el.addEventListener("kebab", (e) => {
      if (e.detail === "open") open();
      if (e.detail === "dup") { TPED.id = ""; go("template", "new~" + t.id); }
      if (e.detail === "tags") editTags(t.name, t.tags, (x) => editStep(`Changed the tags of “${t.name}”`, "templates/tags", { id: t.id, tags: x }, { id: t.id, tags: t.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete the template “${t.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `templates/${t.id}`).then(() => toast(`Deleted “${t.name}”`)).catch(() => {});
    });
  });
  $$("[data-blk]").forEach((el) => {
    const b = blockOf(el.dataset.blk);
    wirePlay(el, b.name, () => [soloSlots(b), {}]);
    el.addEventListener("kebab", (e) => {
      if (e.detail === "edit") blockDialog(b, !b.builtin);
      if (e.detail === "dup") blockDialog(b, false);
      if (e.detail === "tags") editTags(b.name, b.tags, (x) => editStep(`Changed the tags of “${b.name}”`, "templates/tags", { id: b.id, tags: x }, { id: b.id, tags: b.tags || [] }, pagePath(), false));
      if (e.detail === "del" && confirm(`Delete the block “${b.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) call("DELETE", `templates/blocks/${b.id}`).then(() => toast(`Deleted “${b.name}”`)).catch(() => {});
    });
  });
}
// The fields for a block's settings (numbers with sliders, colours, choices, fonts); values = what's set now.
function blockSettingsFields(b, values = {}, attr = "data-bs", disabled = false) {
  if (!(b.settings || []).length) return `<div class="muted" style="font-size:12px">This block has no settings.</div>`;
  return `<div class="ss-grid">${b.settings.map((s) => {
    const v = values[s.key] ?? s.default, a = `${attr}="${esc(s.key)}" ${disabled ? "disabled" : ""}`;
    const input = s.type === "number" ? `<span class="row" style="gap:8px"><input type="range" ${a} min="${s.min}" max="${s.max}" step="${s.step}" value="${v}" style="flex:1"><span class="bs-v">${v}${esc(s.unit ? " " + s.unit : "")}</span></span>`
      : s.type === "colour" ? `<input type="color" ${a} value="${esc(v)}" style="width:52px;height:30px;padding:2px">`
      : s.type === "select" ? `<select ${a}>${s.options.map((o) => `<option ${o === v ? "selected" : ""}>${esc(o)}</option>`).join("")}</select>`
      : s.type === "image" ? `<select ${a}><option value="">The scene's place</option>${(S.images || []).map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${esc(x.name)}</option>`).join("")}</select>`
      : s.type === "audio" ? `<select ${a}><option value="">Picked by the mood</option>${(S.audio || []).filter((x) => x.kind !== "voice").map((x) => `<option value="${esc(x.id)}" ${x.id === v ? "selected" : ""}>${x.kind === "effect" ? "🔊" : "🎵"} ${esc(x.name)}${x.license ? ` (${esc(ovLicence(x))})` : ""}</option>`).join("")}</select>`
      : s.type === "font" ? `<select ${a}>${(S.watermark_fonts || []).map((f) => `<option value="${esc(f.id)}" ${f.id === v ? "selected" : ""} style="font-family:'${esc(f.css)}';font-weight:${f.weight}">${esc(f.name)}</option>`).join("")}</select>` : "";
    return `<label>${esc(s.label)}</label>${input}`;
  }).join("")}</div>`;
}
const readBlockFields = (root, b, attr = "bs") => Object.fromEntries((b.settings || []).map((s) => { const f = root.querySelector(`[data-${attr}="${CSS.escape(s.key)}"]`); return [s.key, s.type === "number" ? Number(f.value) : f.value]; }));
// A block of your own can have a movement of its own (2026-11-30): CSS keyframes on its layer (the background, each
// character, each thing, the big text, the camera, or the scene's end for a transition), on top of what it does already.
const CUSTOM_KINDS = ["background", "character", "things", "big_text", "camera", "transition"];
const CU_PRESETS = { rise: ["Rise in", "from{opacity:0;translate:0 12%}to{opacity:1;translate:0 0}"], pop: ["Pop", "0%{scale:0}70%{scale:1.15}100%{scale:1}"],
  swing: ["Swing", "0%,100%{rotate:-4deg}50%{rotate:4deg}"], float: ["Float", "0%,100%{translate:0 0}50%{translate:0 -3%}"], pulse: ["Pulse", "0%,100%{scale:1}50%{scale:1.06}"],
  spinin: ["Spin in", "from{rotate:-180deg;scale:0}to{rotate:0deg;scale:1}"], blurin: ["Blur in", "from{filter:blur(12px);opacity:0}to{filter:blur(0);opacity:1}"], fadeout: ["Fade out", "from{opacity:1}to{opacity:0}"],
  zoomout: ["Zoom out", "from{scale:1.2}to{scale:1}"], shake: ["Shake", "0%,100%{translate:0 0}25%{translate:1% 0}75%{translate:-1% 0}"] };
function customFields(c) {
  return `<div class="cu-box ${c ? "on" : ""}"><label class="check" style="margin-top:12px"><input type="checkbox" class="cu-on" ${c ? "checked" : ""}> <b style="font-size:13px">A movement of its own</b> <span class="muted" style="font-weight:400">on top of what it does</span></label>
    <div class="cu-fields"><div class="row" style="gap:4px;flex-wrap:wrap;margin:6px 0">${Object.entries(CU_PRESETS).map(([k, [l]]) => `<button type="button" class="ghost small" data-cu-preset="${k}">${esc(l)}</button>`).join("")}</div>
      <label>Keyframes <span class="muted" style="font-weight:400">CSS, changing only transform, translate, rotate, scale, opacity and filter</span></label><textarea class="cu-kf" rows="3" maxlength="3000" spellcheck="false" placeholder="from{opacity:0;translate:0 10%}to{opacity:1;translate:0 0}">${esc(c?.keyframes || "")}</textarea>
      <div class="ss-grid"><label>Lasts</label><span class="row" style="gap:6px"><input type="number" class="cu-dur" min="0.1" max="60" step="0.1" value="${c?.duration ?? 1}" style="width:80px"> s</span>
        <label>Starts</label><span class="row" style="gap:6px"><select class="cu-at" style="width:auto"><option value="start" ${c?.at !== "end" ? "selected" : ""}>after</option><option value="end" ${c?.at === "end" ? "selected" : ""}>to end with the scene</option></select><input type="number" class="cu-delay" min="0" max="60" step="0.1" value="${c?.delay ?? 0}" style="width:70px"> s</span>
        <label>Easing</label><select class="cu-ease">${["ease-in-out", "ease", "ease-in", "ease-out", "linear"].map((x) => `<option ${(c?.easing || "ease-in-out") === x ? "selected" : ""}>${x}</option>`).join("")}</select>
        <label>Repeats</label><label class="check" style="margin:0"><input type="checkbox" class="cu-loop" ${c?.loop ? "checked" : ""}> Loops all through the scene</label></div></div></div>`;
}
function readCustom(root) {
  const box = $(".cu-box", root);
  if (!box || !$(".cu-on", box).checked || !$(".cu-kf", box).value.trim()) return null;
  return { keyframes: $(".cu-kf", box).value.trim().toLowerCase(), duration: Math.min(60, Math.max(0.1, Number($(".cu-dur", box).value) || 1)), ...(Number($(".cu-delay", box).value) > 0 ? { delay: Number($(".cu-delay", box).value) } : {}),
    easing: $(".cu-ease", box).value, ...($(".cu-loop", box).checked ? { loop: true } : {}), ...($(".cu-at", box).value === "end" ? { at: "end" } : {}) };
}
// ＋ on Template blocks: a new block of your own, of this kind, starting from one of the blocks there.
function newBlockDialog(kind) {
  const list = TPL().blocks.filter((b) => b.kind === kind);
  modal(`<h2>A new ${esc(kindName(kind).replace(/s$/, "").toLowerCase())} block</h2><div class="muted" style="font-size:13px">It starts from one of these and is yours to change: its name, note, settings${CUSTOM_KINDS.includes(kind) ? " and a movement of its own" : ""}.</div>
    <div class="nb-list">${list.map((b) => `<button type="button" class="mv-card" data-nb="${esc(b.id)}"><b>${esc(b.name)}</b><span class="muted">${esc(b.note || "")}</span><span class="badge ${b.builtin ? "" : "ready"}">${b.builtin ? "built in" : "yours"}</span></button>`).join("")}</div>
    <div class="row" style="margin-top:12px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button></div>`, () => {});
  $$("[data-nb]", $("#modal-body")).forEach((x) => x.onclick = () => blockDialog(blockOf(x.dataset.nb), false));
}
// Make your own block (a copy) or change one of yours: name, note, settings, with the preview playing beside them.
function blockDialog(b, editing) {
  const m = $("#modal");
  modal(`<h2>${editing ? `Edit “${esc(b.name)}”` : `New ${esc(kindName(b.kind).replace(/s$/, "").toLowerCase())} block, from “${esc(b.name)}”`}</h2>
    <div class="bk-ed"><div>
      <label>Name</label><input name="name" maxlength="60" required value="${esc(editing ? b.name : b.name + " (mine)")}">
      <label>Note</label><input name="note" maxlength="200" value="${esc(b.note || "")}">
      <div style="margin-top:10px"><b style="font-size:13px">Settings</b> <span class="muted" style="font-size:12px">(templates can still change them for themselves)</span></div>
      ${blockSettingsFields(b)}
      ${CUSTOM_KINDS.includes(b.kind) ? customFields(b.custom) : ""}</div>
      <div>${previewBox("tp-mid")}<details class="clip-prompt" style="margin-top:8px"><summary>Instruction</summary><pre class="tp-instr bk-instr"></pre></details></div></div>
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${editing ? "Save" : "Make my block"}</button></div>`,
  async (fd) => {
    const body = { name: String(fd.get("name") || "").trim(), note: String(fd.get("note") || "").trim(), values: readBlockFields($("#modal-body"), b), ...(CUSTOM_KINDS.includes(b.kind) ? { custom: readCustom($("#modal-body")) } : {}) };
    const d = await call("POST", "templates/blocks", editing ? { id: b.id, ...body } : { from: b.id, ...body }).catch(() => null);
    if (!d) return false;
    toast(editing ? "Saved" : `“${d.name}” is in Template blocks → ${kindName(b.kind)}, first in the folder`);
  });
  m.classList.add("wide");
  m.addEventListener("close", () => { m.classList.remove("wide"); $("#modal-body .tp-stage")?._stop?.(); delete DRAFT_BLOCKS["draft-block"]; }, { once: true });
  const root = $("#modal-body");
  const draft = () => { DRAFT_BLOCKS["draft-block"] = { ...b, id: "draft-block", custom: CUSTOM_KINDS.includes(b.kind) ? readCustom(root) : null }; return { ...soloSlots(b), [b.kind]: "draft-block" }; };   // played as it is now, before it's saved
  const pv = wirePreviewBox($(".tp-pv", root), () => [draft(), { [b.kind]: readBlockFields(root, b) }]);
  const play = () => { $(".bk-instr", root).textContent = fillInstr(b, readBlockFields(root, b)); pv.refresh(); };
  root.addEventListener("input", (e) => { if (e.target.matches("[data-bs]")) { const sv = e.target.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = e.target.value + (sv.textContent.match(/\s.*$/)?.[0] || ""); play(); }
    if (e.target.closest(".cu-box")) { clearTimeout(play.t); play.t = setTimeout(play, 500); } });
  root.addEventListener("change", (e) => { if (e.target.matches("[data-bs]") || e.target.closest(".cu-box")) play(); });
  root.addEventListener("click", (e) => { const p = e.target.closest("[data-cu-preset]"); if (!p) return; const box = $(".cu-box", root); $(".cu-on", box).checked = true; $(".cu-kf", box).value = CU_PRESETS[p.dataset.cuPreset][1]; box.classList.add("on"); play(); });
  $(".cu-on", root)?.addEventListener("change", (e) => $(".cu-box", root).classList.toggle("on", e.target.checked));
  play();
}

// ---- One template, on a page of its own (/template/<id>; /template/new, or new~<id> to start from a copy):
// the slots and their settings on the left, the preview in the middle, what it needs on the right.
const TPED = { id: "", st: null, dirty: false, slot: "layout", tab: "part", solo: false };
// The block that turns a part off (no text, no captions, no camera move, a cut, no sound…), if its kind has one.
const offBlock = (k) => TPL().blocks.find((b) => b.kind === k && b.builtin && ["none", "still", "cut", "off", "silent", "silence"].includes(b.motion)) || null;
const NEED_WORD = { required: "needed", optional: "optional", none: "not used" };
function renderTemplatePage(key) {
  const fromId = key.startsWith("new~") ? key.slice(4) : key === "new" ? "story-card" : "";
  const t = fromId ? null : tplOf(key);
  if (!fromId && !t) { $("#main").innerHTML = `<div class="empty">That template isn't here any more. <a href="/catalog">Back to the templates</a></div>`; return; }
  const src = t || tplOf(fromId) || TPL().templates[0];
  if (TPED.id !== key || !TPED.st) Object.assign(TPED, { id: key, dirty: !!fromId,
    st: { name: t ? t.name : `${src.name} (mine)`, note: src.note || "", slots: { ...src.slots }, settings: JSON.parse(JSON.stringify(src.settings || {})), needs_own: { ...(src.needs_own || {}) } } });
  const st = TPED.st, ro = !!t?.builtin;
  const needs = (() => { const l = blockOf(st.slots.layout), b = blockOf(st.slots.background), x = blockOf(st.slots.big_text); const textOnly = !!l?.needs?.text;
    return { characters: l?.needs?.characters ?? 0, place: b?.needs?.place === false ? "none" : textOnly ? "optional" : "required", text: x?.motion === "none" ? "none" : textOnly ? "required" : "optional" }; })();
  // the parts (slots) on the left, the stage in the middle, the chosen part's block and settings on the right (2026-11-30)
  if (!TPL_SLOTS.includes(TPED.slot)) TPED.slot = "layout";
  TPED.tab ||= "part";
  const k0 = TPED.slot, b0 = blockOf(st.slots[k0]), off = offBlock(k0);
  const own = (k) => Object.keys(st.settings[k] || {}).length;
  const part = (k) => { const b = blockOf(st.slots[k]); return `<button type="button" class="tpe-part ${k === k0 ? "on" : ""}" data-part="${k}" aria-pressed="${k === k0}">
      <span class="tpe-ic">${KIND_ICON[k]}</span><span class="tpe-txt"><span class="tpe-k">${esc(kindName(k))}</span><b>${esc(b?.name || "?")}</b></span>
      <span class="tpe-badges">${own(k) ? `<span class="badge" data-tip="Its settings changed for this template">own</span>` : ""}${b && !b.builtin ? `<span class="badge ready" data-tip="A block of yours">yours</span>` : ""}${b?.custom ? `<span class="badge" data-tip="It has a movement of its own">move</span>` : ""}</span></button>`; };
  const blocksOf = TPL().blocks.filter((x) => x.kind === k0);
  $("#main").innerHTML = `<div class="wm-page tpl-page tpe ${TPED.dirty ? "dirty" : ""}">
    <div class="re-top">
      <a href="/catalog" class="re-back" data-tip="Back to the templates">←</a>
      <input class="re-title tp-title" maxlength="60" value="${esc(st.name)}" ${ro ? "disabled" : ""} aria-label="Name">
      <span class="badge ${ro ? "" : "ready"}">${ro ? "built in" : t ? "yours" : "new"}</span><span class="grow"></span>
      <span class="muted tp-state" style="font-size:12px">${TPED.dirty && !ro ? "not saved yet" : ""}</span>
      ${ro ? `<button type="button" class="tp-dup">⧉ Duplicate to change</button>` : `
        ${t ? `<button type="button" class="danger small icon-only tp-del" data-tip="Delete it" aria-label="Delete">🗑</button>` : ""}
        <button type="button" class="ghost tp-cancel">${TPED.dirty ? "Discard changes" : "Close"}</button><button type="button" class="tp-save" data-save>Save template</button>`}
    </div>
    <div class="tpe-grid">
      <aside class="tpe-parts card"><div class="re-pane-h">Parts ${help("A template is one block for each part of a scene. Click a part to choose its block and change its settings on the right, for this template only (the block itself stays as it is).")}</div>
        ${TPL_SLOTS.map(part).join("")}
        <div class="tpe-needs muted">Needs: ${esc(needsText({ ...needs, ...(st.needs_own || {}) }))}</div></aside>
      <section class="tpe-stage">${previewBox("tp-big")}<div class="row" style="gap:6px;justify-content:center;margin-top:8px" role="group" aria-label="What plays">
          <button type="button" class="tog small tpe-solo" aria-pressed="${!TPED.solo}" data-solo="">The whole template</button><button type="button" class="tog small tpe-solo" aria-pressed="${!!TPED.solo}" data-solo="1">${KIND_ICON[k0]} ${esc(kindName(k0))} only</button></div>
        <div class="re-stage-note">▶ plays it with sample pictures; scenes use their own characters and place.</div></section>
      <aside class="tpe-insp card">
        <nav class="re-tabs imp-tabs" role="tablist" aria-label="Inspector">${[["part", `${KIND_ICON[k0]} ${kindName(k0)}`], ["needs", "What it needs"], ["note", "Note &amp; instructions"]].map(([k, l]) => `<button type="button" role="tab" class="re-tab ${TPED.tab === k ? "on" : ""}" data-tpe-tab="${k}" aria-selected="${TPED.tab === k}">${l}</button>`).join("")}</nav>
        <div class="tpe-pane" data-tpe="part" ${TPED.tab === "part" ? "" : "hidden"}>
          <div class="muted" style="font-size:12px;margin:6px 0">${esc(kindNote(k0))}</div>
          <div class="tpe-blocks">${blocksOf.map((x) => `<button type="button" class="tpe-blk ${x.id === st.slots[k0] ? "on" : ""}" data-blk="${esc(x.id)}" aria-pressed="${x.id === st.slots[k0]}" ${ro ? "disabled" : ""} data-tip="${esc(x.note || "")}"><b>${esc(x.name)}</b><span class="muted">${x.builtin ? "built in" : "yours"}${x.custom ? " · own movement" : ""}${off && x.id === off.id ? " · off" : ""}</span></button>`).join("")}</div>
          <div class="row" style="gap:6px;flex-wrap:wrap;margin-top:8px">
            ${b0 && !b0.builtin ? `<button type="button" class="ghost small tpe-edit-blk" data-tip="Change the block itself (every template that uses it changes)">✎ Edit this block</button>` : ""}
            ${b0 ? `<button type="button" class="ghost small tpe-own-blk" data-tip="A copy of this block, yours to change: settings and a movement of its own">⧉ Make my own block from it</button>` : ""}
            ${off && !ro && st.slots[k0] !== off.id ? `<button type="button" class="ghost small tpe-off" data-tip="Use “${esc(off.name)}”">Turn this part off</button>` : ""}
            ${own(k0) && !ro ? `<button type="button" class="ghost small tp-reset" data-slot="${k0}">↺ The block's own settings</button>` : ""}</div>
          <div class="re-pane-h" style="margin-top:12px">Settings <span class="muted" style="font-weight:400;text-transform:none">for this template</span></div>
          ${b0 ? blockSettingsFields(b0, st.settings[k0] || {}, `data-ts-${k0}`, ro) : ""}
          <details class="clip-prompt" style="margin-top:10px"><summary>This part's instruction</summary><pre class="tp-instr tpe-instr-part"></pre></details></div>
        <div class="tpe-pane" data-tpe="needs" ${TPED.tab === "needs" ? "" : "hidden"}>
          <div class="tp-needs-big tp-needs-ed" style="margin-top:8px">
            <label>🧍 Characters</label><select class="tp-need" data-need="characters" ${ro ? "disabled" : ""}><option value="">Auto: ${needs.characters}</option>${[0, 1, 2, 3].map((n) => `<option value="${n}" ${st.needs_own?.characters === n ? "selected" : ""}>${n || "None"}</option>`).join("")}</select>
            ${[["place", "🏞 A place picture"], ["text", "T On-screen text"]].map(([k, l]) => `<label>${l}</label><select class="tp-need" data-need="${k}" ${ro ? "disabled" : ""}><option value="">Auto: ${NEED_WORD[needs[k]]}</option>${["required", "optional", "none"].map((v) => `<option value="${v}" ${st.needs_own?.[k] === v ? "selected" : ""}>${NEED_WORD[v]}</option>`).join("")}</select>`).join("")}
            <div class="muted" style="font-size:12px">🎙 Narration: optional</div></div>
          <div class="muted" style="font-size:12px;margin-top:6px">${ro ? "Worked out from its blocks (duplicate it to set your own)." : "Auto: worked out from its blocks, unless you set it here."} Scenes are checked against it, and agents read it.</div></div>
        <div class="tpe-pane" data-tpe="note" ${TPED.tab === "note" ? "" : "hidden"}>
          <label style="margin-top:8px">Note</label><textarea class="tp-note-in" rows="3" maxlength="300" ${ro ? "disabled" : ""}>${esc(st.note)}</textarea>
          <label style="margin-top:10px">Instructions ${help("Exactly what a renderer (or an AI model) follows to make a scene with this template: each block's instruction with this template's values. Scenes add their own pictures, words and timings.")}</label><pre class="tp-instr tp-instr-all"></pre>
          ${t ? `<div class="muted" style="font-size:12px;margin-top:8px">${tpUsedBy(t.id).length ? `Used by ${tpUsedBy(t.id).map((p) => `<a href="/${esc(p.id)}">${esc(p.name)}</a>`).join(", ")}` : "Not used by a project yet."}</div>` : ""}</div>
      </aside>
    </div></div>`;
  const root = $("#main .tpl-page"), stage = $(".tp-big .tp-stage", root);
  const pv = wirePreviewBox($(".tp-big", root), () => TPED.solo && blockOf(st.slots[TPED.slot]) ? [soloSlots(blockOf(st.slots[TPED.slot])), { [TPED.slot]: st.settings[TPED.slot] || {} }] : [st.slots, st.settings]);
  const play = () => { $(".tp-instr-all", root).textContent = tplInstr(st.slots, st.settings); const b = blockOf(st.slots[TPED.slot]); if (b) $(".tpe-instr-part", root).textContent = fillInstr(b, { ...Object.fromEntries((b.settings || []).map((x) => [x.key, x.default])), ...(st.settings[TPED.slot] || {}) }); pv.refresh(); };
  $$(".tpe-part", root).forEach((b) => b.onclick = () => { TPED.slot = b.dataset.part; TPED.tab = "part"; renderTemplatePage(key); });
  $$("[data-tpe-tab]", root).forEach((b) => b.onclick = () => { TPED.tab = b.dataset.tpeTab; $$("[data-tpe-tab]", root).forEach((x) => { x.classList.toggle("on", x === b); x.setAttribute("aria-selected", String(x === b)); }); $$(".tpe-pane", root).forEach((p) => { p.hidden = p.dataset.tpe !== TPED.tab; }); });
  $$(".tpe-solo", root).forEach((b) => b.onclick = () => { TPED.solo = !!b.dataset.solo; $$(".tpe-solo", root).forEach((x) => x.setAttribute("aria-pressed", String(x === b))); if (!$(".tp-big", root).classList.contains("on")) $(".tp-big .tp-pv-play", root).click(); else pv.refresh(); });
  $(".tpe-own-blk", root)?.addEventListener("click", () => blockDialog(blockOf(st.slots[TPED.slot]), false));
  $(".tpe-edit-blk", root)?.addEventListener("click", () => blockDialog(blockOf(st.slots[TPED.slot]), true));
  const dirty = () => { if (!TPED.dirty) { TPED.dirty = true; root.classList.add("dirty"); $(".tp-state", root) && ($(".tp-state", root).textContent = "not saved yet"); $(".tp-cancel", root) && ($(".tp-cancel", root).textContent = "Discard changes"); } };
  play();
  if (ro) { $(".tp-dup", root).onclick = () => { TPED.id = ""; go("template", "new~" + t.id); }; return; }
  $(".tp-title", root).oninput = (e) => { st.name = e.target.value; dirty(); };
  $(".tp-note-in", root).oninput = (e) => { st.note = e.target.value; dirty(); };
  $$(".tp-need", root).forEach((sel) => sel.onchange = () => {   // What it needs, set by the owner ("" = from its blocks)
    const k = sel.dataset.need, v = sel.value;
    st.needs_own = { ...(st.needs_own || {}) };
    if (v === "") delete st.needs_own[k]; else st.needs_own[k] = k === "characters" ? Number(v) : v;
    dirty();
  });
  $$(".tpe-blk", root).forEach((b) => b.onclick = () => { if (st.slots[TPED.slot] === b.dataset.blk) return; st.slots[TPED.slot] = b.dataset.blk; delete st.settings[TPED.slot]; dirty(); renderTemplatePage(key); });
  $(".tpe-off", root)?.addEventListener("click", () => { st.slots[TPED.slot] = offBlock(TPED.slot).id; delete st.settings[TPED.slot]; dirty(); renderTemplatePage(key); });
  root.addEventListener("input", (e) => {
    const k = TPL_SLOTS.find((x) => e.target.hasAttribute(`data-ts-${x}`));
    if (!k) return;
    const b = blockOf(st.slots[k]), s = b.settings.find((x) => x.key === e.target.getAttribute(`data-ts-${k}`));
    const v = s.type === "number" ? Number(e.target.value) : e.target.value;
    (st.settings[k] ||= {})[s.key] = v;
    if (v === s.default) { delete st.settings[k][s.key]; if (!Object.keys(st.settings[k]).length) delete st.settings[k]; }
    const sv = e.target.parentElement.querySelector(".bs-v"); if (sv) sv.textContent = v + (s.unit ? " " + s.unit : "");
    dirty(); play();
  });
  $$(".tp-reset", root).forEach((b) => b.onclick = () => { delete st.settings[b.dataset.slot]; dirty(); renderTemplatePage(key); });
  const close = () => { pv.stop(); Object.assign(TPED, { id: "", st: null, dirty: false }); go("templates"); };
  $(".tp-cancel", root).onclick = () => { if (!TPED.dirty || confirm("Discard your changes to this template?")) close(); };
  $(".tp-del", root)?.addEventListener("click", async () => {
    if (!confirm(`Delete the template “${t.name}”? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    if (await call("DELETE", `templates/${t.id}`).catch(() => null)) { toast(`Deleted “${t.name}”`); close(); }
  });
  $(".tp-save", root).onclick = async () => {
    const body = { name: st.name.trim(), note: st.note.trim(), slots: st.slots, settings: st.settings, needs_own: st.needs_own || {} };
    if (!body.name) return toast("Give the template a name.");
    const d = await (t ? editStep(`Changed the template “${body.name}”`, "templates", { id: t.id, ...body }, { id: t.id, name: t.name, note: t.note || "", slots: t.slots, settings: t.settings || {}, needs_own: t.needs_own || {} }, "/templates", false)
      : (() => { let nid = ""; return act(`Made the template “${body.name}”`, async () => { const x = await call("POST", "templates", body); nid = x.id; return x; }, () => call("DELETE", `templates/${nid}`), "/templates"); })()).catch(() => null);
    if (!d) return;
    toast(`Template “${body.name}” saved. Projects can now use it.`);
    close();
  };
}

// ------------------------------------------------------------ Instructions (README.md for people, agents/ for agents)
const DOCS = {};          // kind -> {text, updated}
let docsShown = "";       // what #main currently shows, so the 2-second refresh doesn't reset scroll or search
const docQuery = { human: "", agents: "", instagram: "", ideas: "", inbox: "", clipping: "" };
// Each Instructions page: its title, a line about it, and where its text comes from (a whole file, or one "## " part of README.md).
const DOC_PAGES = {
  human: { title: "How to use Pixel Studios", file: "human", blurb: "The full guide, the same as <code>README.md</code> in the app folder." },
  agents: { title: "Instructions for AI agents", file: "agents",
    blurb: "What an AI agent (for example Claude Code) needs to run the studio for you: what it may and may not do, the API, and a recipe. The same as the <code>agents</code> folder in the app folder (start at <code>agents/main.md</code>)." },
  instagram: { title: "Connect Instagram", file: "instagram",
    blurb: "Every step, from switching to a Creator account to pasting the token, plus what to do when something goes wrong. The same as <code>docs/CONNECT-INSTAGRAM.md</code>." },
  ideas: { title: "Idea Board", file: "human", section: "Idea Board", blurb: "How to keep ideas, notes and pictures for later, and turn one into a video. Part of <code>README.md</code>." },
  clipping: { title: "Clipping projects", file: "human", section: "Clipping projects",
    blurb: "How to make shorts from long videos with the clipping sites, and which videos you're allowed to clip. Part of <code>README.md</code>." },
  inbox: { title: "AI Scripts", file: "human", section: "AI Scripts", blurb: "How AI agents hand you scripts, and how you review them and make videos. Part of <code>README.md</code>." },
  catalog: { title: "Connections", file: "human", section: ["Connections", "settings.txt", "Sound: music and voiceovers", "Openverse", "Captions: a captioned version"],
    blurb: "Connections' pages: video, clipping and caption sites, your audio and images, Openverse, and models on your own Mac. Part of <code>README.md</code>." },
  local: { title: "Local models", file: "human", section: "Local models", blurb: "Add tools and models that run on your own Mac: roles, the folder each model lives in, pixel-host.json, testing, and step-by-step setups for the ones on this Mac. Part of <code>README.md</code>." },
  templates: { title: "Catalog: templates", file: "human", section: "Templates", blurb: "The Catalog section: how scenes the studio makes look and move: blocks, templates, what they need, and using them on projects, videos and scenes. Part of <code>README.md</code>." },
};
// The guides, in the order of the row at the top of the page: [page, DOC_PAGES key, label, logo]
const GUIDES = [["help", "human", "How to use", appIcon("how-to-use", 20)], ["help-instagram", "instagram", "Connect Instagram", platformIcon("instagram", 20)],
  ["help-clipping", "clipping", "Clipping projects", appIcon("video-clipping", 20)], ["help-ideas", "ideas", "Idea Board", appIcon("idea-board", 20)],
  ["help-inbox", "inbox", "AI Scripts", appIcon("script-inbox", 20)], ["help-templates", "templates", "Catalog", appIcon("templates", 20)], ["help-catalog", "catalog", "Connections", appIcon("catalog", 20)], ["help-local", "local", "Local models", appIcon("local-models", 20)], ["help-agents", "agents", "For AI agents", appIcon("ai-agents", 20)]];
// One "## <name>…" part of a guide, up to the next "## ".
function docSection(text, name) {
  if (Array.isArray(name)) return name.map((n) => docSection(text, n)).join("\n\n");   // several sections, in this order
  const lines = text.split("\n"), start = lines.findIndex((l) => l.startsWith("## " + name));
  if (start < 0) return text;
  let end = lines.findIndex((l, i) => i > start && l.startsWith("## "));
  if (end < 0) end = lines.length;
  return lines.slice(start, end).join("\n");
}

function inlineMd(t) {
  const codes = [];
  t = esc(t).replace(/`([^`]+)`/g, (_, c) => `\u0000${codes.push(c) - 1}\u0000`);
  t = t.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (_, txt, url) => `<a href="${url}" ${/^https?:/.test(url) ? 'target="_blank" rel="noopener"' : ""}>${txt}</a>`)
    .replace(/&lt;(https?:\/\/[^\s&]+)&gt;/g, '<a href="$1" target="_blank" rel="noopener">$1</a>')
    .replace(/\*\*([^*]+)\*\*/g, "<b>$1</b>")
    .replace(/(^|[\s(])\*([^*\s][^*]*)\*/g, "$1<i>$2</i>")
    .replace(/(^|[\s(])_([^_\s][^_]*)_(?=[\s).,;:!?]|$)/g, "$1<i>$2</i>");
  return t.replace(/\u0000(\d+)\u0000/g, (_, i) => `<code>${codes[i]}</code>`);
}

const headingId = (t) => "h-" + t.toLowerCase().replace(/<[^>]+>/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

function mdToHtml(md) {
  const lines = md.replace(/\r/g, "").split("\n");
  const out = [];
  let i = 0;
  const listStack = [];   // [{type, indent}]
  const closeLists = (indent = -1) => { while (listStack.length && listStack[listStack.length - 1].indent > indent) out.push(`</li></${listStack.pop().type}>`); };
  while (i < lines.length) {
    const line = lines[i];
    if (/^```/.test(line)) {
      closeLists();
      const buf = [];
      for (i++; i < lines.length && !/^```/.test(lines[i]); i++) buf.push(lines[i]);
      out.push(`<pre class="md-code"><code>${esc(buf.join("\n"))}</code></pre>`);
      i++; continue;
    }
    const h = line.match(/^(#{1,4})\s+(.*)$/);
    if (h) { closeLists(); const html = inlineMd(h[2]); out.push(`<h${h[1].length} id="${headingId(html)}">${html}</h${h[1].length}>`); i++; continue; }
    if (/^---+\s*$/.test(line)) { closeLists(); out.push("<hr>"); i++; continue; }
    const img = line.match(/^!\[([^\]]*)\]\(([^)\s]+)\)\s*$/);
    if (img) {   // a picture, or a short screen recording (.mp4: plays only when you press play, like every video here)
      closeLists();
      const src = esc(img[2]), cap = img[1] ? `<figcaption>${inlineMd(img[1])}</figcaption>` : "";
      out.push(/\.mp4$/i.test(img[2])
        ? `<figure class="md-fig md-rec"><video src="${src}" poster="${src.replace(/\.mp4$/i, "-poster.jpg")}" controls muted playsinline preload="none"></video>${cap}</figure>`
        : `<figure class="md-fig"><a href="${src}" target="_blank" rel="noopener"><img src="${src}" alt="${esc(img[1])}" loading="lazy"></a>${cap}</figure>`);
      i++; continue;
    }
    if (/^\|/.test(line) && /^\|[\s:|-]+\|\s*$/.test(lines[i + 1] || "")) {
      closeLists();
      const cells = (l) => l.replace(/^\||\|\s*$/g, "").split(/(?<!\\)\|/).map((c) => inlineMd(c.trim().replace(/\\\|/g, "|")));
      const head = cells(line);
      i += 2;
      const rows = [];
      while (i < lines.length && /^\|/.test(lines[i])) rows.push(cells(lines[i++]));
      out.push(`<table class="md-table"><thead><tr>${head.map((c) => `<th>${c}</th>`).join("")}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${c}</td>`).join("")}</tr>`).join("")}</tbody></table>`);
      continue;
    }
    if (/^>\s?/.test(line)) {
      closeLists();
      const buf = [];
      while (i < lines.length && /^>\s?/.test(lines[i])) buf.push(lines[i++].replace(/^>\s?/, ""));
      out.push(`<blockquote>${inlineMd(buf.join(" "))}</blockquote>`);
      continue;
    }
    const li = line.match(/^(\s*)([-*]|\d+\.)\s+(.*)$/);
    if (li) {
      const indent = li[1].length, type = /\d/.test(li[2]) ? "ol" : "ul";
      const top = listStack[listStack.length - 1];
      if (!top || indent > top.indent) { out.push(`<${type}>`); listStack.push({ type, indent }); }
      else { closeLists(indent); out.push("</li>"); }
      let text = li[3];
      while (i + 1 < lines.length && /^\s{2,}\S/.test(lines[i + 1]) && !/^\s*([-*]|\d+\.)\s/.test(lines[i + 1])) text += " " + lines[++i].trim();
      out.push(`<li>${inlineMd(text)}`);
      i++; continue;
    }
    if (!line.trim()) { if (listStack.length && /^\s+([-*]|\d+\.)\s/.test(lines[i + 1] || "")) { i++; continue; } closeLists(); i++; continue; }
    closeLists();
    const buf = [line];
    while (i + 1 < lines.length && lines[i + 1].trim() && !/^(#{1,4}\s|```|\||>|---|\s*([-*]|\d+\.)\s)/.test(lines[i + 1])) buf.push(lines[++i]);
    const para = inlineMd(buf.join(" ")), topic = para.match(/^<b>([^<]{1,70}?):<\/b>\s*([\s\S]*)$/);
    out.push(topic ? `<div class="md-topic"><div class="md-topic-h">${topic[1]}</div><p>${topic[2].replace(/^[a-z]/, (c) => c.toUpperCase())}</p></div>` : `<p>${para}</p>`);
    i++;
  }
  closeLists();
  return out.join("\n");
}

async function renderDocs(kind) {
  const page = DOC_PAGES[kind];
  if (!DOCS[page.file] || docsShown === "") {
    try { DOCS[page.file] = await (await fetch(`/api/docs/${page.file}`)).json(); }
    catch { $("#main").innerHTML = `<div class="empty">Couldn't load the guide.</div>`; return; }
  }
  if (docsShown === kind) return;   // already on screen: keep scroll position and search
  docsShown = kind;
  const whole = DOCS[page.file];
  const doc = { ...whole, text: page.section ? docSection(whole.text, page.section) : whole.text };
  const agentPath = `${S.config.app_dir || ""}/agents/main.md`;
  const handoff = `Read ${agentPath} and follow it, and my own instructions in ${S.config.app_dir || ""}/user-data/work/user-instructions.md (follow every one there). Pixel Studios runs at http://127.0.0.1:${location.port || 80}. Never post anything unless I ask for that specific video and platform.`;
  const icon = (GUIDES.find(([, k]) => k === kind) || [])[3] || "";
  $("#main").innerHTML = `
    <nav class="guide-tabs" aria-label="Guides"><a href="/home" class="guide-tab guide-home" data-tip="Back to the studio's home page"><img src="/logo.svg" alt="" width="20" height="20"><span>Home</span></a>${GUIDES.map(([pg, k, label, ic]) =>
      `<a href="/${pg}" class="guide-tab ${k === kind ? "on" : ""}" ${k === kind ? 'aria-current="page"' : ""}>${ic}<span>${esc(label)}</span></a>`).join("")}</nav>
    <div class="doc-hero">
      <div class="doc-hero-ic">${icon.replace(/width="20" height="20"/g, 'width="34" height="34"')}</div>
      <div class="doc-hero-t"><h2>${esc(page.title)}</h2><div class="doc-hero-blurb">${page.blurb}</div>
      ${kind === "agents" ? `
        <label class="doc-hand-l">Paste this to your AI agent to hand it the job</label>
        <div class="full-prompt doc-hand" id="handoff">${esc(handoff)}</div>
        <div class="row" style="margin-top:10px;gap:8px"><button class="small" id="copy-handoff">Copy this message</button>
          <button class="ghost small" id="copy-guide">Copy the whole guide</button></div>`
      : `<div class="doc-search-row"><span class="doc-search-ic" aria-hidden="true">⌕</span><input id="doc-search" type="search" placeholder="Search this guide…" value="${esc(docQuery[kind])}" data-nodirty>
        <span class="muted" style="font-size:12px" id="doc-count"></span></div>`}</div>
    </div>
    ${kind === "agents" ? "" : `<div class="docs-layout">
      <nav class="doc-toc" id="doc-toc"></nav>
      <article class="md doc-article" id="doc-body">${mdToHtml(doc.text)}</article>
    </div>`}`;
  $("#copy-handoff")?.addEventListener("click", () => navigator.clipboard.writeText(handoff).then(() => toast("Copied: paste it to your agent"), () => toast("Couldn't copy")));
  $("#copy-guide")?.addEventListener("click", () => navigator.clipboard.writeText(doc.text).then(() => toast("Whole guide copied"), () => toast("Couldn't copy")));
  if (kind === "agents") return;   // the agents' guide is for agents: the page only hands it over
  const body = $("#doc-body");
  // group the article into sections at each h2, so search can show only the matching ones
  const sections = [];
  let cur = null;
  // every part from an h2 on folds (closed at first); the opening lines before the first h2 stay as they are
  let num = 0;
  [...body.childNodes].forEach((n) => {
    if (n.nodeName === "H2") {   // a chapter: a card with its number, title and the start of its first paragraph
      cur = document.createElement("details"); cur.className = "doc-sec";
      const sum = document.createElement("summary"), t = document.createElement("span"), sub = document.createElement("span");
      sum.innerHTML = `<span class="ds-n">${++num}</span>`; t.className = "ds-t"; sub.className = "ds-sub";
      body.insertBefore(cur, n); t.append(n, sub); sum.append(t); sum.insertAdjacentHTML("beforeend", `<span class="ds-chev" aria-hidden="true">›</span>`);
      cur.appendChild(sum);
      const inner = document.createElement("div"); inner.className = "ds-body"; cur.appendChild(inner); cur._inner = inner;
      sections.push(cur);
      return;
    }
    if (!cur) { cur = document.createElement("section"); cur.className = "doc-lead"; body.insertBefore(cur, n); sections.push(cur); }
    (cur._inner || cur).appendChild(n);
  });
  sections.forEach((s) => {   // the preview line under each chapter's title
    const p = s._inner && [...s._inner.querySelectorAll("p, li")].find((x) => x.textContent.trim().length > 30);
    if (p) { const tx = p.textContent.replace(/\s+/g, " ").trim(); $(".ds-sub", s).textContent = tx.length > 150 ? tx.slice(0, 148).replace(/\s+\S*$/, "") + "…" : tx; }
  });
  let n2 = 0;
  $("#doc-toc").innerHTML = `<div class="doc-toc-h">Contents</div>` + [...body.querySelectorAll("h2, h3")]
    .map((h) => `<a href="#" data-to="${h.id}" class="${h.tagName === "H3" ? "sub" : ""}">${h.tagName === "H2" ? `<span class="toc-n">${++n2}</span>` : ""}<span>${h.textContent}</span></a>`).join("");
  const markToc = () => $$("#doc-toc a").forEach((a) => { const d = document.getElementById(a.dataset.to)?.closest("details"); a.classList.toggle("open", !!d?.open && !a.classList.contains("sub")); });
  sections.forEach((s) => s.tagName === "DETAILS" && s.addEventListener("toggle", markToc));
  $$("[data-to]").forEach((a) => a.onclick = (e) => {   // open the part it's in, then go to it
    e.preventDefault();
    const h = document.getElementById(a.dataset.to), d = h?.closest("details");
    if (d) d.open = true;
    h?.scrollIntoView({ behavior: "smooth", block: "start" });
  });
  const search = () => {
    const q = $("#doc-search").value.trim().toLowerCase();
    docQuery[kind] = q;
    body.querySelectorAll("mark").forEach((m) => m.replaceWith(m.textContent));
    body.normalize();
    let shown = 0;
    sections.forEach((s) => {
      const hit = !q || s.textContent.toLowerCase().includes(q);
      s.hidden = !hit;
      if (s.tagName === "DETAILS") s.open = !!(hit && q);   // a search opens the parts it found; clearing it closes them again
      if (hit) shown++;
      if (hit && q) {
        const walker = document.createTreeWalker(s, NodeFilter.SHOW_TEXT);
        const nodes = [];
        while (walker.nextNode()) nodes.push(walker.currentNode);
        nodes.forEach((t) => {
          const idx = t.textContent.toLowerCase().indexOf(q);
          if (idx < 0) return;
          const mid = t.splitText(idx); mid.splitText(q.length);
          const m = document.createElement("mark"); m.textContent = mid.textContent; mid.replaceWith(m);
        });
      }
    });
    $("#doc-count").textContent = q ? `${shown} section${shown === 1 ? "" : "s"} match` : "";
  };
  $("#doc-search").oninput = search;
  if (docQuery[kind]) search();
}

// ------------------------------------------------------------ modals
// Every pop-up has × at the top right. Closing one with changes not saved (×, Esc, Cancel) asks first:
// Save, Don't save, or Keep editing. "Changes" = anything typed or picked in it, or a part of it marked .dirty.
const MODAL = { dirty: false };
const modalDirty = () => MODAL.dirty || !!$("#modal-body .dirty");
// The button that saves this pop-up: one marked data-save (in the changed part first), else its Save / main button.
function modalSaveButton() {
  const b = $("#modal-body");
  return $(".dirty [data-save]:not(:disabled)", b) || $("[data-save]:not(:disabled)", b) || $("button[value=save]:not(:disabled), button[value=making]:not(:disabled)", b)
    || $$("button[value]:not([value=cancel]):not(:disabled)", b).at(-1) || null;
}
// Ask what to do with changes that aren't saved: resolves "save", "discard" or "cancel".
function askSave(canSave, what = "This pop-up") {
  return new Promise((res) => {
    const d = $("#ask-save");
    $(".as-what", d).textContent = what;
    $(".as-save", d).hidden = !canSave;
    // answered by its buttons (or Esc = keep editing); not by the "close" event, which some browsers send late
    const done = (v) => { d.onclick = d.oncancel = null; if (d.open) d.close(); res(v); };
    d.onclick = (e) => { const b = e.target.closest("button[value]"); if (b) { e.preventDefault(); done(b.value); } };
    d.oncancel = (e) => { e.preventDefault(); done("cancel"); };
    if (!d.open) d.showModal();
    $(canSave ? ".as-save" : ".as-discard", d).focus();
  });
}
async function closeModal() {
  const m = $("#modal");
  if (!m.open) return;
  if (modalDirty()) {
    const btn = modalSaveButton(), a = await askSave(!!btn);
    if (a === "cancel") return;
    if (a === "save") return btn.type === "submit" ? $("#modal-body").requestSubmit(btn) : btn.click();
  }
  MODAL.dirty = false;
  m.close();
}
$("#modal").addEventListener("cancel", (e) => { e.preventDefault(); closeModal(); });   // Esc
$("#modal .modal-x").addEventListener("click", closeModal);
["input", "change"].forEach((ev) => $("#modal-body").addEventListener(ev, (e) => {
  if (!e.target.closest("[data-nodirty], [type=search], [readonly], .we-tabs, .list-bar")) MODAL.dirty = true;
}));
$("#modal").addEventListener("close", () => { MODAL.dirty = false; });
function modal(html, onSubmit) {
  const m = $("#modal");
  if (!m.open) MODAL.dirty = false;   // drawn again while open: keep what's changed
  $("#modal-body").removeAttribute("data-nodirty");   // a pop-up whose choices aren't changes to save sets it
  $("#modal-body").innerHTML = html;
  $("#modal-body").onsubmit = async (e) => {
    if (e.submitter?.value === "cancel") { if (modalDirty()) { e.preventDefault(); closeModal(); } return; }
    e.preventDefault();
    $("#modal-body").dataset.submitter = e.submitter?.value || "";
    if (await onSubmit(new FormData($("#modal-body"))) !== false) m.close();
  };
  if (!m.open) m.showModal();   // already open: its contents are replaced (a pop-up drawn again)
  libButtons($("#modal-body"));
}
$("#modal").addEventListener("close", () => { if (refresh.pending) { refresh.pending = false; render(); } });

function editProject(p, siteId = "") {
  const st = p || { name: "", topic: "", site: siteId || S.sites[0]?.id, format: "vertical", prompt_prefix: "", prompt_suffix: "vertical 9:16 framing",
    caption_template: "{title}\n\n#aivideo", color: "#6aa8ff", crop: {},
    yt_title_template: "{title}", yt_description_template: "{title}\n\n{script}\n\n#aivideo", yt_tags: "ai video", yt_privacy: "public", yt_category: "22", yt_synthetic: true, yt_made_for_kids: false };
  const cr = st.crop || {};
  const kind0 = p || siteId ? siteKind(siteOf(st.site)) : "";   // a new project chooses its task first, then its site
  const cats = { 1: "Film & Animation", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
  modal(`
    <h2>${p ? "Edit project" : "New project"}</h2>
    ${p ? "" : `<nav class="re-tabs imp-tabs" role="tablist" aria-label="How to make it"><button type="button" role="tab" class="re-tab on" aria-selected="true">Set it up</button><button type="button" role="tab" class="re-tab ep-import" aria-selected="false" data-tip="A whole project from JSON: its settings, its images and all its videos with their scenes (made by an AI agent, or written by hand)">Import from JSON</button></nav>`}
    <div class="ep-step"><div class="row" style="gap:6px"><b>${p ? "Task and site" : "1. What will it do?"}</b>${help("One site and one shape per project, so every video in it looks the same. Point at a task or a site to read about it.")}</div>
      <select id="ep-task" required hidden>
        <option value="" ${kind0 ? "" : "selected"}></option><option value="video" ${kind0 === "video" ? "selected" : ""}>Video generation</option><option value="clipping" ${kind0 === "clipping" ? "selected" : ""}>Video clipping</option></select>
      <div class="ep-tasks">${[["video", "🎬", "Video generation", "AI sites make video from your words: write an idea per clip, the studio copies the prompt and picks up each download."],
        ["clipping", "✂", "Video clipping", "Cut shorts out of long videos: a clipping site finds the moments, reframes and captions them."]].map(([k, ic, t, d]) =>
        `<button type="button" class="ep-task-b ${kind0 === k ? "on" : ""}" data-task="${k}" data-tip="${esc(d)}"><span class="ep-task-ic">${ic}</span>${t}</button>`).join("")}</div>
      <div id="ep-site-row" ${kind0 ? "" : "hidden"}><label>Site</label><select name="site" required id="ep-site" hidden></select><div class="ep-sites" id="ep-sites"></div></div>
    </div>
    <div id="ep-rest" ${kind0 ? "" : "hidden"}>
    ${p ? `<details class="ep-sec"><summary>Basics<span class="ep-hint">name, folder, description, picture</span></summary><div class="ep-body">` : `<div class="ep-basics"><b>2. Basics</b>`}
    <label>Name</label><input name="name" required value="${esc(st.name)}">
    <label>Topic</label><input name="topic" value="${esc(st.topic)}">
    <label>Folder <span class="muted" style="font-weight:400">(groups projects in the left menu)</span></label>
    <select name="folder" id="ep-folder"><option value="">None: keep it at the top of the menu</option>
      ${[...new Set([...projectFolders(), ...(st.folder ? [st.folder] : [])])].map((f) => `<option value="${esc(f)}" ${f === (st.folder || "") ? "selected" : ""}>📁 ${esc(folderLabel(f))}</option>`).join("")}
      <option value="__new">+ New folder…</option></select>
    <input name="folder_new" id="ep-folder-new" maxlength="60" placeholder="Name of the new folder" hidden>
    <label>Description (for you: what this project is about, its audience, ideas for it)</label>
    <textarea name="description" rows="3" placeholder="e.g. 30-second wildlife facts with a calm voiceover, posted twice a week">${esc(st.description || "")}</textarea>
    <label>Picture (shown in the left column instead of the dot)</label>
    <div class="row" style="gap:12px"><span id="pic-preview">${avatar(st.name ? st : { ...st, name: "?" }, 56)}</span>
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">Choose a picture…<input type="file" id="pic-file" accept="image/*,.heic,.heif" hidden></label>
      ${st.picture ? `<button type="button" class="ghost small" id="pic-remove">Remove picture</button>` : ""}
      <span class="muted" style="font-size:12px" id="pic-note"></span></div>
    ${p ? `</div></details>` : `</div><div class="muted" style="font-size:12px;margin-top:10px">Shape, prompt words, crop, watermarks and publishing can be set after it's made, in <b>Edit project</b>. It starts vertical (9:16).</div>`}
    <div class="ep-more" ${p ? "" : "hidden"}>
    <details class="ep-sec"><summary>Shape, colour &amp; prompt words<span class="ep-hint" id="ep-site-sum">${kind0 ? esc((kind0 === "clipping" ? "Clipping" : "Generation") + " · " + (siteOf(st.site)?.name || "")) : ""}</span></summary><div class="ep-body">
    <label>Shape</label>
    <select name="format">${Object.entries(FORMATS).map(([k, v]) => `<option value="${k}" ${k === (st.format || "vertical") ? "selected" : ""}>${v} ${k === "vertical" ? "(Reels, Shorts)" : "(normal YouTube videos)"}</option>`).join("")}</select>
    ${p ? `<div class="muted" style="font-size:12px">Changes here are for new videos: the videos already made keep the settings they have (change one on its own page).</div>` : ""}
    <label>Colour</label><input type="color" name="color" value="${esc(st.color)}" style="height:34px;width:90px;padding:2px">
    <div class="ep-gen">
      <label>Style words before every prompt</label><textarea name="prompt_prefix" rows="2">${esc(st.prompt_prefix)}</textarea>
      <label>Style words after every prompt</label><textarea name="prompt_suffix" rows="2">${esc(st.prompt_suffix)}</textarea>
    </div>
    <div class="ep-clip">
      <div class="muted" style="font-size:12px;margin-top:8px">A clipping project cuts shorts out of long videos. Only clip videos you made or may reuse
        (public domain, Creative Commons that allows changes, or with the owner's permission), and credit them.</div>
      <label>Where the long videos come from (a channel, playlist or collection link)</label>
      <input name="source_url" type="url" value="${esc(st.source_url || "")}" placeholder="https://…">
      <label>Credit line <span class="muted" style="font-weight:400">(use {credit} in the caption and description templates)</span></label>
      <input name="credit" value="${esc(st.credit || "")}" placeholder="e.g. Footage: NASA (public domain)">
      <label>Target length of each short, seconds</label>
      <input name="clip_length" type="number" min="5" max="180" step="1" value="${esc(st.clip_length || 30)}">
    </div>
    </div></details>
    <details class="ep-sec" id="ep-crop-sec"><summary>Branding<span class="ep-hint" id="ep-crop-sum">${esc(cropsSummary(cr, st.crops))}</span></summary><div class="ep-body">
    ${cropVersions(cr, st.crops || [], st.format || "vertical", p?.id || "")}
    ${brandPanel(st.brand)}
    </div></details>
    <details class="ep-sec"><summary>Publish to<span class="ep-hint">${PLATFORMS().reduce((n, pl) => n + (st.accounts?.[pl] || []).length, 0) || "no"} accounts</span></summary><div class="ep-body">
    <div class="muted" style="font-size:12px">This project's videos can be uploaded only to the accounts ticked here.</div>
    ${PLATFORMS().map((pl) => `<div class="row" style="gap:6px;margin-top:6px">${platformIcon(pl, 16)} <b style="width:70px">${PLAT[pl].name}</b>
      ${accountsOf(pl).length ? accountsOf(pl).map((a) => `<label class="check proj-link" style="margin:0"><input type="checkbox" name="acc_${pl}" value="${esc(a.id)}"
        ${(st.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${esc(a.label)}</label>`).join("")
        : `<span class="muted" style="font-size:12px">No ${pl === "instagram" ? "accounts" : "channels"} yet (Dashboards → ${PLAT[pl].name} → Add)</span>`}</div>`).join("")}
    </div></details>
    <details class="ep-sec"><summary>${platformIcon("instagram", 16)} Instagram<span class="ep-hint">caption template</span></summary><div class="ep-body">
    <label>Caption template ({title} = video title, {script} = its script)</label><textarea name="caption_template" data-lib rows="3">${esc(st.caption_template)}</textarea>
    </div></details>
    <details class="ep-sec"><summary>${platformIcon("youtube", 16)} YouTube<span class="ep-hint">title, description, tags, visibility</span></summary><div class="ep-body">
    <label>Title template</label><input name="yt_title_template" value="${esc(st.yt_title_template || "{title}")}">
    <label>Description template</label><textarea name="yt_description_template" data-lib rows="3">${esc(st.yt_description_template ?? "")}</textarea>
    <label>Tags, comma-separated</label><input name="yt_tags" data-lib value="${esc(st.yt_tags ?? "")}">
    <label>Thumbnail template <span class="muted" style="font-weight:400">(a picture; each video's title is written over it)</span></label>
    <div class="row" style="gap:10px">${st.yt_thumb?.image ? `<img class="thumb-pre small" src="/user-data/${esc(st.yt_thumb.image)}" alt="">` : ""}
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">${st.yt_thumb?.image ? "Change picture…" : "Choose a picture…"}<input type="file" id="tt-file" accept="image/png,image/jpeg,image/webp,image/heic" hidden></label>
      ${st.yt_thumb?.image ? `<button type="button" class="ghost small" id="tt-del">Remove</button>` : ""}
      ${(S.images || []).length ? `<select name="tt_from" style="width:auto"><option value="">or one from your images…</option>${(S.images || []).map((x) => `<option value="${esc(x.id)}">${esc(x.name)}</option>`).join("")}</select>` : ""}
      <span class="muted" id="tt-note" style="font-size:12px"></span></div>
    <div class="row" style="gap:12px;margin-top:6px">
      <label class="b-range">Title colour <input type="color" name="tt_color" value="${esc(st.yt_thumb?.color || "#ffffff")}" style="width:44px;height:28px;padding:2px"></label>
      <label class="b-range">Title at <select name="tt_place">${["top", "middle", "bottom"].map((x) => `<option ${x === (st.yt_thumb?.place || "bottom") ? "selected" : ""}>${x}</option>`).join("")}</select></label>
      <label class="check" style="margin:0"><input type="checkbox" name="tt_auto" ${st.yt_thumb?.auto !== false ? "checked" : ""}> Use it for every video that has no thumbnail of its own</label></div>
    <div class="row">
      <div><label>Visibility</label><select name="yt_privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === (st.yt_privacy || "public") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select name="yt_category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(st.yt_category || "22") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" name="yt_synthetic" ${st.yt_synthetic !== false ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" name="yt_made_for_kids" ${st.yt_made_for_kids ? "checked" : ""}> Made for kids</label>
    </div></details>
    </div>
    </div>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${p ? `<button type="button" class="danger" id="project-del">Delete project</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save" id="ep-save" ${kind0 ? "" : "hidden"}>Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries([...fd].filter(([k, v]) => !k.startsWith("crop_") && !(v instanceof File)));
    if (body.clip_length !== undefined) body.clip_length = Number(body.clip_length) || 0;
    if (body.folder === "__new") body.folder = String(body.folder_new || "").trim();
    delete body.folder_new;
    Object.assign(body, collectCrops($("#modal-body .crop-versions")));
    body.brand = $("#modal-body .brand-panel").value?.() ?? null;
    body.yt_thumb_style = { color: body.tt_color, place: body.tt_place, auto: fd.get("tt_auto") === "on" };
    const ttFrom = body.tt_from;
    ["tt_color", "tt_place", "tt_auto", "tt_from"].forEach((k) => delete body[k]);
    body.yt_synthetic = fd.get("yt_synthetic") === "on";
    body.yt_made_for_kids = fd.get("yt_made_for_kids") === "on";
    body.accounts = Object.fromEntries(PLATFORMS().map((pl) => [pl, fd.getAll("acc_" + pl)]));
    PLATFORMS().forEach((pl) => delete body["acc_" + pl]);
    if (p) body.id = p.id;
    let pid = p?.id;
    const was = p && Object.fromEntries(Object.keys(body).map((k) => [k, p[k] ?? (k === "folder" ? "" : k === "crops" ? [] : null)]).filter(([, v]) => v !== null));
    const saved = await act(p ? `Edited the project “${p.name}”` : `Made the project “${body.name}”`,
      async () => { const d = await call("POST", "projects", pid ? { ...body, id: pid } : body); pid = d.id; return d; },
      () => p ? call("POST", "projects", was) : call("DELETE", `projects/${pid}`), p ? "/" + p.id : "").catch(() => null);
    if (!saved) return false;
    if (pic.file) await call("POST", `projects/${saved.id}/picture`, pic.file, { "X-Filename": encodeURIComponent(pic.file.name) }).catch(() => {});
    if (tt.file) await call("POST", `projects/${saved.id}/thumbnail`, tt.file, { "X-Filename": encodeURIComponent(tt.file.name) }).catch(() => {});
    else if (ttFrom) await call("POST", `projects/${saved.id}/thumbnail-from`, { image: ttFrom }).catch(() => {});
    else if (tt.remove) await call("DELETE", `projects/${saved.id}/thumbnail`).catch(() => {});
    else if (pic.remove) await call("DELETE", `projects/${saved.id}/picture`).catch(() => {});
    if (p && saved.videos_kept) toast(`Saved. New videos get these settings; the ${saved.videos_kept} existing video${saved.videos_kept === 1 ? "" : "s"} kept what ${saved.videos_kept === 1 ? "it" : "they"} had (change one on its own page).`);
    go(saved.id);
  });
  const pic = { file: null, remove: false }, tt = { file: null, remove: false };
  $("#tt-file").onchange = (e) => { tt.file = e.target.files[0] || null; tt.remove = false; $("#tt-note").textContent = tt.file ? tt.file.name + " (saved when you press Save)" : ""; };
  $("#tt-del")?.addEventListener("click", () => { tt.remove = true; tt.file = null; $("#tt-note").textContent = "Removed when you press Save"; });
  const showKind = () => {   // clipping projects ask for a source and a credit instead of style words
    const task = $("#ep-task").value;
    $$(".ep-gen").forEach((x) => x.hidden = task !== "video");
    $$(".ep-clip").forEach((x) => x.hidden = task !== "clipping");
    $("#ep-site-sum").textContent = task ? `${task === "clipping" ? "Clipping" : "Generation"} · ${siteOf($("#ep-site").value)?.name || ""}` : "";
    $$("#ep-sites .ep-site-b").forEach((b) => b.classList.toggle("on", b.dataset.site === $("#ep-site").value));
  };
  const fillSites = () => {   // only the sites for the chosen task
    const task = $("#ep-task").value, was = $("#ep-site").value || st.site;
    $("#ep-site-row").hidden = !task;
    const list = task ? sitesOfKind(task) : [];
    $("#ep-site").innerHTML = list.map((x) => `<option value="${esc(x.id)}" ${x.id === was ? "selected" : ""}>${esc(x.name)}</option>`).join("");
    const tile = (x) => `<button type="button" class="ep-site-b" data-site="${esc(x.id)}" data-tip="${esc([x.plan, x.note, limitOf(x) ? "Limit: " + limitText(x) : ""].filter(Boolean).join(" · "))}">${siteIcon(x, 28)}<span>${esc(x.name)}</span></button>`;
    const online = list.filter((x) => !x.local), here = list.filter((x) => x.local);
    $("#ep-sites").innerHTML = online.map(tile).join("")
      + (task === "video" ? `<div class="ep-sites-sub">On this Mac ${help("Renderers you added in Connections → Video → Locally hosted. A project on one has its videos made by the studio on your Mac instead of on a site.")}</div>
        ${here.length ? here.map(tile).join("") : `<span class="muted ep-sites-none">None yet: add one in Connections → Video → Locally hosted.</span>`}` : here.map(tile).join(""));
    $("#ep-rest").hidden = $("#ep-save").hidden = !task;
    showKind();
  };
  $("#ep-task").onchange = fillSites;
  $$(".ep-task-b").forEach((b) => b.onclick = () => {
    $("#ep-task").value = b.dataset.task;
    $$(".ep-task-b").forEach((x) => x.classList.toggle("on", x === b));
    fillSites();
    $("#ep-site").dispatchEvent(new Event("change"));
  });
  $("#ep-sites").addEventListener("click", (e) => {
    const b = e.target.closest(".ep-site-b");
    if (!b) return;
    $("#ep-site").value = b.dataset.site;
    $("#ep-site").dispatchEvent(new Event("change"));
  });
  $("#ep-site").onchange = showKind;
  fillSites();
  $("#ep-folder").onchange = () => {
    const isNew = $("#ep-folder").value === "__new";
    $("#ep-folder-new").hidden = !isNew;
    $("#ep-folder-new").required = isNew;
    if (isNew) $("#ep-folder-new").focus();
  };
  const cropArea = $("#modal-body .crop-versions");
  wireBrandPanel($("#modal-body .brand-panel"), $(".crop-ed[data-main]", cropArea), st.brand, null);
  wireCropVersions(cropArea, (x) => $("#ep-crop-sum").textContent = cropsSummary(x.crop, x.crops));
  $("#ep-site").addEventListener("change", () => {   // the watermark areas of the chosen site; a new project's crop starts by cutting them away
    fillMarks(cropArea, $("#ep-site").value);
    if (!p) $(".crop-ed[data-main] .crop-site", cropArea)?.click();
  });
  fillMarks(cropArea, $("#ep-site").value);
  const fmtNow = () => $("#modal-body [name=format]")?.value || "vertical";   // the pop-up may have been replaced by then
  $("#modal-body [name=format]").addEventListener("change", () => cropArea.setSource(fmtNow()));   // the frame and the main crop follow the shape
  $("#ep-crop-sec").addEventListener("toggle", (e) => { if (e.target.open) cropArea.setSource(fmtNow()); });   // laid out only once opened
  // a required field in a closed section: open it so the browser can point at it
  $$("#modal-body input, #modal-body select, #modal-body textarea").forEach((x) => x.addEventListener("invalid", () => { const d = x.closest("details"); if (d) d.open = true; }));
  $("#pic-file").onchange = (e) => {
    const f = e.target.files[0]; if (!f) return;
    pic.file = f; pic.remove = false;
    const url = URL.createObjectURL(f);
    $("#pic-preview").innerHTML = /\.(heic|heif)$/i.test(f.name) ? avatar({ ...st, name: st.name || "?" }, 56) : `<img class="avatar" src="${url}" alt="" style="width:56px;height:56px">`;
    $("#pic-note").textContent = f.name + " (saved when you press Save)";
  };
  $("#pic-remove")?.addEventListener("click", () => {
    pic.file = null; pic.remove = true;
    $("#pic-preview").innerHTML = avatar({ ...st, picture: "" }, 56);
    $("#pic-note").textContent = "Removed when you press Save";
  });
  $("#project-del")?.addEventListener("click", async () => {
    if (!confirm(`Delete project "${p.name}"? It moves to Recently deleted (⚙ ▾), where you can restore it.`)) return;
    await call("DELETE", `projects/${p.id}`).then(() => { $("#modal").close(); go(""); }).catch(() => {});
  });
}

function openSettings() {
  const c = S.config;
  modal(`
    <h2>Storage</h2>
    <div class="muted">Where Pixel Studios keeps your work, and where it picks up downloaded videos.</div>
    <label>Your data folder (everything you make is kept only here)</label>
    <div class="row"><code class="grow" style="font-size:12px">${esc(c.user_data)}</code><button type="button" class="ghost small" id="open-ud">Open</button></div>
    <label>Where to download your videos</label>
    <div class="row"><code class="grow" style="font-size:12px">${esc(c.inbox)}</code><button type="button" class="ghost small" id="copy-inbox">Copy path</button></div>
    <div class="muted" style="font-size:12px">Set your browser to save downloads here (or to ask each time, and pick this folder). The studio files each video into <code>downloads/&lt;site&gt;/&lt;video&gt;/</code>.</div>
    <label>Other folders to pick up downloads from (optional, one per line)</label>
    <textarea name="watch_folders" rows="2" placeholder="e.g. ~/Downloads">${esc((c.watch_folders || []).join("\n"))}</textarea>
    <label class="check"><input type="checkbox" name="accept_unknown_source" ${c.accept_unknown_source ? "checked" : ""}>
      Take videos whose source my Mac didn't record (given to the oldest waiting clip)</label>
    <div class="muted" style="font-size:12px;margin-top:14px">Instagram and YouTube are connected in <b>Dashboards</b>.</div>
    <div class="row" style="margin-top:16px;justify-content:flex-end">
      <button value="cancel" class="ghost" formnovalidate>Close</button><button value="save">Save</button>
    </div>`, async (fd) => {
    const b = Object.fromEntries(fd);
    b.watch_folders = String(b.watch_folders || "").split("\n").map((x) => x.trim()).filter(Boolean);
    b.accept_unknown_source = fd.get("accept_unknown_source") === "on";
    await call("POST", "settings", b);
    toast("Saved");
  });
  $("#open-ud").onclick = () => call("POST", "reveal-data");
  $("#copy-inbox").onclick = () => navigator.clipboard.writeText(c.inbox).then(() => toast("Path copied"), () => toast("Couldn't copy"));
}
// ------------------------------------------------------------ Settings menu (top right): Storage, Appearance, How to use
const settingsMenu = $("#settings-menu"), settingsBtn = $("#btn-settings");
function setMenu(open) {
  settingsMenu.hidden = !open;
  if (!open) $$("details", settingsMenu).forEach((d) => { d.open = false; });
  settingsBtn.setAttribute("aria-expanded", String(open));
  if (open) (settingsMenu.querySelector(".on") || settingsMenu.querySelector("button"))?.focus();
}
settingsBtn.onclick = (e) => { e.stopPropagation(); setMenu(settingsMenu.hidden); };
document.addEventListener("click", (e) => { if (!settingsMenu.hidden && !e.target.closest(".menu-wrap")) setMenu(false); });
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && !settingsMenu.hidden) { setMenu(false); settingsBtn.focus(); }
  if (!settingsMenu.hidden && ["ArrowDown", "ArrowUp"].includes(e.key)) {   // move between the menu's items
    e.preventDefault();
    const items = $$("button, summary", settingsMenu).filter((x) => x.matches("summary") || !x.closest("details:not([open])")), i = items.indexOf(document.activeElement);   // only what's showing
    items[(i + (e.key === "ArrowDown" ? 1 : -1) + items.length) % items.length].focus();
  }
});
$$("[data-menu]").forEach((b) => b.onclick = () => {
  setMenu(false);
  if (b.dataset.menu === "storage") openSettings();
  if (b.dataset.menu === "site") siteSettings();
  if (b.dataset.menu === "backup") backupDialog();
  if (b.dataset.menu === "bin") binDialog();
  if (b.dataset.menu === "help") go("help");
});

// ------------------------------------------------------------ Recently deleted (⚙ ▾): what was deleted, to restore or delete for good
// Deleting in the studio moves the files into user-data/work/bin/; they stay there until deleted for good here.
const BIN_KIND = { project: ["📁", "Project"], video: ["🎬", "Video"], clip: ["🎞", "Scene"], image: ["🖼", "Image"], "catalog-video": ["📹", "Catalog video"], audio: ["🎵", "Audio"], idea: ["💡", "Idea"],
  instruction: ["📋", "Instruction"], watermark: ["💧", "Watermark"], template: ["▤", "Template"], block: ["🧩", "Motion block"] };
const fmtBytes = (n) => n >= 1e9 ? `${(n / 1e9).toFixed(1)} GB` : n >= 1e6 ? `${(n / 1e6).toFixed(1)} MB` : n >= 1e3 ? `${Math.round(n / 1e3)} KB` : `${n} B`;
async function binDialog(keep = {}) {
  const d = await call("GET", "bin").catch(() => null);
  if (!d) return;
  const m = $("#modal"), kinds = [...new Set(d.items.map((x) => x.kind))], picked = new Set((keep.picked || []).filter((id) => d.items.some((x) => x.id === id)));
  let kind = kinds.includes(keep.kind) ? keep.kind : "", q = keep.q || "", last = null;
  modal(`<div class="row between"><div class="row" style="gap:6px"><h2 style="margin:0">🗑 Recently deleted</h2>${help(`What you delete in the studio (projects, videos, scenes, images, audio, ideas, instructions, watermarks, your templates and blocks) comes here first, with its files, instead of being removed from your Mac. Restore puts it back where it was. Delete for good removes its files from this Mac, and can't be undone. Nothing leaves here by itself. Tick several (Shift-click ticks a run) to restore or delete them together. The files are kept in user-data/${d.folder}/.`)}</div>
      <span class="muted" style="font-size:12px">${d.items.length} item${d.items.length === 1 ? "" : "s"} · ${fmtBytes(d.bytes)}</span></div>
    ${d.items.length ? `<div class="row bin-bar">
      <label class="check" style="margin:0"><input type="checkbox" class="bin-all"> All</label>
      <input type="search" class="bin-q" placeholder="Search names" value="${esc(q)}" aria-label="Search deleted items">
      <select class="bin-kind" aria-label="Kind"><option value="">Every kind</option>${kinds.map((k) => `<option value="${k}" ${k === kind ? "selected" : ""}>${(BIN_KIND[k] || ["•", k]).join(" ")}</option>`).join("")}</select>
      <span class="bin-n muted"></span>
      <button type="button" class="ghost small bin-restore" disabled>↺ Restore</button>
      <button type="button" class="ghost small danger bin-delete" disabled>✕ Delete for good</button></div>
    <div class="bin-list" role="list" data-pg-anchor="bin"></div>` : `<div class="empty" style="margin:16px 0">Nothing here. What you delete comes here first, so you can restore it.</div>`}
    <div class="bin-fail"></div>
    <div class="row" style="margin-top:14px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  m.classList.add("wide");
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const root = $("#modal-body");
  root.dataset.nodirty = "";   // ticking isn't a change to save
  if (keep.failed?.length) $(".bin-fail", root).innerHTML = `<div class="alert warn" style="font-size:12px">${keep.failed.map((f) => `<div><b>${esc(f.name)}:</b> ${esc(f.error)}</div>`).join("")}</div>`;
  if (!d.items.length) return;
  const shown = () => d.items.filter((x) => (!kind || x.kind === kind) && (!q || x.name.toLowerCase().includes(q.toLowerCase())));
  const row = (x) => { const [ic, label] = BIN_KIND[x.kind] || ["•", x.kind];
    return `<div class="bin-card ${picked.has(x.id) ? "on" : ""}" role="listitem" data-id="${esc(x.id)}" data-tip="${esc(x.name)}">
      <div class="bin-top"><input type="checkbox" class="bin-tick" ${picked.has(x.id) ? "checked" : ""} aria-label="Tick ${esc(x.name)}"><span class="bin-ic" aria-hidden="true">${ic}</span>
        <span class="badge">${esc(label)}</span><span class="grow"></span>${kebab([["restore", "↺ Restore"], ["delete", "✕ Delete for good", "danger"]])}</div>
      <b class="bin-title">${esc(x.name)}</b>
      <span class="muted bin-meta">Deleted ${esc(fmtDate(x.deleted))} ${esc(new Date(x.deleted).toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" }))}<br>${fmtBytes(x.bytes)} · ${x.files.length} file${x.files.length === 1 ? "" : "s"}</span></div>`; };
  const draw = () => {
    const xs = shown(), pg = pageOf("bin", xs), bar = pageBar("bin", pg, xs.length);
    $(".bin-list", root).innerHTML = xs.length ? `${bar}<div class="bin-grid">${pg.items.map(row).join("")}</div>${bar}` : `<div class="empty">No deleted item matches.</div>`;
    wirePageBars($(".bin-list", root), draw);
    $$(".bin-card", root).forEach((el) => el.addEventListener("kebab", (e) => act(e.detail, [el.dataset.id])));
    const n = xs.filter((x) => picked.has(x.id)).length;
    $(".bin-n", root).textContent = n ? `${n} ticked` : "";
    $(".bin-restore", root).disabled = $(".bin-delete", root).disabled = !n;
    $(".bin-restore", root).textContent = n > 1 ? `↺ Restore ${n}` : "↺ Restore";
    $(".bin-delete", root).textContent = n > 1 ? `✕ Delete ${n} for good` : "✕ Delete for good";
    $(".bin-all", root).checked = !!xs.length && n === xs.length;
    $(".bin-all", root).indeterminate = n > 0 && n < xs.length;
  };
  const act = async (what, ids) => {
    if (!ids.length) return;
    const names = d.items.filter((x) => ids.includes(x.id)).map((x) => `“${x.name}”`);
    if (what === "delete" && !confirm(`Delete ${ids.length === 1 ? names[0] : `these ${ids.length} items`} for good? Their files are removed from this Mac and can't be restored.`)) return;
    const r = await call("POST", `bin/${what}`, { ids }).catch(() => null);
    if (!r) return;
    toast(`${what === "restore" ? "Restored" : "Deleted for good"}: ${r.done.length} item${r.done.length === 1 ? "" : "s"}${r.failed.length ? ` · ${r.failed.length} couldn't be` : ""}`);
    if (what === "restore" && r.done.length) refresh(true);
    binDialog({ kind, q, picked: [...picked].filter((id) => !r.done.includes(id)), failed: r.failed });
  };
  $(".bin-list", root).addEventListener("click", (e) => {
    const r = e.target.closest(".bin-card"); if (!r || e.target.closest(".kebab")) return;
    const ids = shown().map((x) => x.id), i = ids.indexOf(r.dataset.id), on = !picked.has(r.dataset.id);
    if (e.shiftKey && last != null && ids.includes(last)) {   // Shift-click: the whole run from the last one ticked
      const j = ids.indexOf(last); ids.slice(Math.min(i, j), Math.max(i, j) + 1).forEach((id) => on ? picked.add(id) : picked.delete(id));
    } else on ? picked.add(r.dataset.id) : picked.delete(r.dataset.id);
    last = r.dataset.id;
    draw();
  });
  $(".bin-all", root).onchange = (e) => { shown().forEach((x) => e.target.checked ? picked.add(x.id) : picked.delete(x.id)); draw(); };
  $(".bin-q", root).oninput = (e) => { q = e.target.value; delete PG.bin; draw(); };
  $(".bin-kind", root).onchange = (e) => { kind = e.target.value; delete PG.bin; draw(); };
  $(".bin-restore", root).onclick = () => act("restore", shown().filter((x) => picked.has(x.id)).map((x) => x.id));
  $(".bin-delete", root).onclick = () => act("delete", shown().filter((x) => picked.has(x.id)).map((x) => x.id));
  draw();
}

// ------------------------------------------------------------ Export & import (⚙ ▾): a backup zip in user-data/work/exports/
// Projects with their videos, the extras they use, and (only if ticked, with a passphrase) the sign-ins of every
// Instagram account and YouTube channel, sealed so the zip alone can't be read. Importing only adds; nothing is replaced.
function backupDialog(tab = "export") {
  const m = $("#modal"), folders = [...new Set(S.projects.map((x) => x.folder || ""))];
  const nAcc = PLATFORMS().reduce((n, pl) => n + accountsOf(pl).length, 0);
  const projBox = (x) => `<label class="check" style="margin:0"><input type="checkbox" name="bk-p" value="${esc(x.id)}" checked> ${avatar(x, 16)} ${esc(x.name)} <span class="muted">${reelsOf(x.id).length} videos</span></label>`;
  modal(`<h2>Export &amp; import</h2>
    <div class="we-tabs">${[["export", "⬇ Export"], ["import", "⬆ Import"]].map(([k, l]) => `<button type="button" class="ghost small bk-tab ${k === tab ? "on" : ""}" data-bk="${k}">${l}</button>`).join("")}</div>
    <div class="bk-export" ${tab === "export" ? "" : "hidden"}>
      <div class="row" style="gap:6px"><b>Projects</b><label class="check" style="margin:0 0 0 auto"><input type="checkbox" class="bk-all" checked> All</label></div>
      <div class="bk-projects">${folders.map((f) => `${f ? `<div class="muted" style="font-size:12px;margin-top:6px">📁 ${esc(f)}</div>` : ""}${S.projects.filter((x) => (x.folder || "") === f).map(projBox).join("")}`).join("") || `<span class="muted">No projects yet.</span>`}</div>
      <label class="check"><input type="checkbox" name="bk-media" checked> Videos and pictures too <span class="muted">(off = only the settings, scripts and texts: a small file)</span></label>
      <label class="check"><input type="checkbox" name="bk-extras" checked> The watermarks they use, your own sites, Captions &amp; hashtags, your templates and blocks, and your settings</label>
      <label class="check"><input type="checkbox" name="bk-conn" ${nAcc ? "" : "disabled"}> Sign-ins of every connection <span class="muted">(${nAcc} account${nAcc === 1 ? "" : "s"}${S.youtube_client?.has_client ? " and the Google app" : ""})</span></label>
      <div class="bk-pass" hidden>
        <div class="alert warn" style="font-size:12px">The sign-ins let anyone with them post as you. They're sealed in the zip with a passphrase you choose (at least 8 characters). Without it they can't be read, and the studio can't get it back if you forget it.</div>
        <label>Passphrase</label><input type="password" name="bk-pw" autocomplete="new-password" minlength="8">
        <label>The same again</label><input type="password" name="bk-pw2" autocomplete="new-password" minlength="8"></div>
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button><button type="button" class="bk-go" data-save>Export</button></div>
    </div>
    <div class="bk-import" ${tab === "import" ? "" : "hidden"}>
      <div class="muted" style="font-size:13px">Pick a backup made by Pixel Studios. You see what's in it before anything is added. Importing only <b>adds</b>: projects, videos, watermarks, sites and sign-ins already here are skipped, never replaced.</div>
      <label class="ghost-btn" style="cursor:pointer;margin-top:10px;display:inline-block">Choose a backup (.zip)…<input type="file" class="bk-file" accept=".zip,application/zip" hidden></label>
      <div class="bk-what"></div>
      <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>
    </div>`, () => {});
  m.classList.add("wide");
  m.addEventListener("close", () => m.classList.remove("wide"), { once: true });
  const root = $("#modal-body");
  root.dataset.nodirty = "";   // ticking what to export isn't a change to save
  $$(".bk-tab", root).forEach((b) => b.onclick = () => backupDialog(b.dataset.bk));
  $(".bk-all", root)?.addEventListener("change", (e) => $$("[name=bk-p]", root).forEach((x) => { x.checked = e.target.checked; }));
  $("[name=bk-conn]", root).onchange = (e) => { $(".bk-pass", root).hidden = !e.target.checked; };
  $(".bk-go", root).onclick = async (e) => {
    const ids = $$("[name=bk-p]:checked", root).map((x) => x.value), conn = $("[name=bk-conn]", root).checked;
    if (!ids.length && !conn) return toast("Tick at least one project (or the sign-ins).");
    const pw = $("[name=bk-pw]", root).value;
    if (conn && pw.length < 8) return toast("The passphrase needs at least 8 characters.");
    if (conn && pw !== $("[name=bk-pw2]", root).value) return toast("The two passphrases aren't the same.");
    e.target.disabled = true; e.target.textContent = "Exporting…";
    const d = await call("POST", "backup/export", { projects: ids.length === S.projects.length ? "all" : ids, media: $("[name=bk-media]", root).checked,
      extras: $("[name=bk-extras]", root).checked, connections: conn, ...(conn ? { passphrase: pw } : {}), reveal: true }).catch(() => null);
    e.target.disabled = false; e.target.textContent = "Export";
    if (!d) return;
    m.close();
    toast(`Saved ${d.name}: ${d.projects} project${d.projects === 1 ? "" : "s"}, ${d.videos} video${d.videos === 1 ? "" : "s"}${d.connections ? `, ${d.connections} sign-in${d.connections === 1 ? "" : "s"} (sealed)` : ""} (shown in Finder)`);
  };
  $(".bk-file", root).onchange = async (e) => {
    const f = e.target.files[0]; if (!f) return;
    $(".bk-what", root).innerHTML = `<div class="muted" style="margin-top:8px">Reading ${esc(f.name)}…</div>`;
    const d = await call("POST", "backup/inspect", f, { "X-Filename": encodeURIComponent(f.name) }).catch(() => null);
    if (!d) { $(".bk-what", root).innerHTML = ""; return; }
    const cc = d.connections_count || {};
    $(".bk-what", root).innerHTML = `<div class="sp-sec"><div class="muted" style="font-size:12px">Made ${esc(fmtDate(d.made))} · ${d.videos} video${d.videos === 1 ? "" : "s"} · ${d.media ? "with videos and pictures" : "settings and texts only"}</div>
      <b style="display:block;margin-top:8px">Projects</b>
      ${(d.projects || []).map((x) => `<label class="check" style="margin:0"><input type="checkbox" name="bi-p" value="${esc(x.id)}" ${x.exists ? "disabled" : "checked"}> ${esc(x.name || x.id)}${x.exists ? ` <span class="muted">(already here: skipped)</span>` : ""}</label>`).join("") || `<span class="muted">none</span>`}
      ${d.connections ? `<label class="check" style="margin-top:8px"><input type="checkbox" name="bi-conn"> Sign-ins: ${cc.instagram || 0} Instagram, ${cc.youtube || 0} YouTube${cc.google_app ? ", the Google app" : ""} <span class="muted">(only ones not here are added)</span></label>
        <div class="bi-pass" hidden><label>Its passphrase</label><input type="password" name="bi-pw" autocomplete="current-password"></div>` : ""}
      <div class="row" style="margin-top:12px;justify-content:flex-end"><button type="button" class="bi-go">Import</button></div></div>`;
    $("[name=bi-conn]", root)?.addEventListener("change", (ev) => { $(".bi-pass", root).hidden = !ev.target.checked; });
    $(".bi-go", root).onclick = async (ev) => {
      const conn = !!$("[name=bi-conn]", root)?.checked, ids = $$("[name=bi-p]:checked", root).map((x) => x.value);
      if (!ids.length && !conn) return toast("Nothing ticked to import.");
      ev.target.disabled = true; ev.target.textContent = "Importing…";
      const r = await call("POST", "backup/import", { token: d.token, projects: ids, connections: conn, ...(conn ? { passphrase: $("[name=bi-pw]", root).value } : {}) }).catch(() => null);
      ev.target.disabled = false; ev.target.textContent = "Import";
      if (!r) return;
      m.close();
      const a = r.added || {};
      toast(`Imported ${a.projects || 0} project${a.projects === 1 ? "" : "s"}, ${a.videos || 0} video${a.videos === 1 ? "" : "s"}${a.connections ? `, ${a.connections} sign-in${a.connections === 1 ? "" : "s"}` : ""}${(r.skipped || []).length ? ` · ${r.skipped.length} already here, skipped` : ""}`);
      refresh(true);
    };
  };
}

// ------------------------------------------------------------ ⚙ ▾ → Site Settings: appearance, autosave, time precision (a pop-up)
function siteSettings() {
  const row = (title, tip, items) => `<div class="ss-row"><div><b>${title}</b><div class="muted" style="font-size:12px">${tip}</div></div><div class="seg">${items}</div></div>`;
  const b = (attr, v, label, tip) => `<button type="button" class="seg-b" ${attr}="${v}" data-tip="${esc(tip)}">${label}</button>`;
  modal(`<h2>⚙ Site Settings</h2>
    ${row("Appearance", "Light, dark, or the same as your Mac.", b("data-theme-set", "auto", "◐ Auto", "The same as your Mac (changes with it)") + b("data-theme-set", "light", "☀ Light", "Always light") + b("data-theme-set", "dark", "☾ Dark", "Always dark"))}
    ${row("Autosave", "Save your changes by themselves after a while, or only when you press Save (⌘S).", b("data-autosave", 0, "Off", "Only when you press Save") + b("data-autosave", 30, "30 s", "30 seconds after your last change") + b("data-autosave", 60, "1 min", "A minute after your last change") + b("data-autosave", 300, "5 min", "5 minutes after your last change"))}
    ${row("Time precision", "How many decimals the time boxes (start, end, cuts) show and step by.", b("data-tplaces", 1, "0.1 s", "Times like 12.3 s") + b("data-tplaces", 2, "0.01 s", "Times like 12.34 s") + b("data-tplaces", 3, "0.001 s", "Times like 12.345 s, to the millisecond"))}
    <div class="row" style="margin-top:16px;justify-content:flex-end"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {});
  const root = $("#modal-body");
  root.dataset.nodirty = "";
  const shown = () => { applyTheme(prefs.theme); tplacesNow(); const as = Number(S.config?.autosave ?? 60); $$("[data-autosave]", root).forEach((x) => x.classList.toggle("on", Number(x.dataset.autosave) === as)); };
  $$("[data-theme-set]", root).forEach((x) => x.onclick = () => { prefs.theme = x.dataset.themeSet; savePrefs(); shown(); });
  $$("[data-tplaces]", root).forEach((x) => x.onclick = () => { prefs.timePlaces = Number(x.dataset.tplaces); savePrefs(); shown(); render(); toast(`Times now to ${tstep()} s`); });
  $$("[data-autosave]", root).forEach((x) => x.onclick = async () => {
    const sec = Number(x.dataset.autosave);
    await call("POST", "settings", { autosave: sec }).catch(() => null);
    shown(); toast(sec ? `Autosave after ${autosaveLabel(sec)}` : "Autosave is off: press Save (⌘S) to save");
  });
  shown();
}

// ------------------------------------------------------------ theme: auto (follow the Mac), light or dark
function applyTheme(mode) {
  const root = document.documentElement;
  if (mode === "light" || mode === "dark") root.dataset.theme = mode;
  else root.removeAttribute("data-theme");
  $$("[data-theme-set]").forEach((b) => {
    const on = b.dataset.themeSet === (mode || "auto");
    b.classList.toggle("on", on);
    b.setAttribute("aria-checked", String(on));
  });
  const tn = $("#theme-now"); if (tn) tn.textContent = { auto: "Auto", light: "Light", dark: "Dark" }[mode || "auto"] || "Auto";
}
$$("[data-theme-set]").forEach((b) => b.onclick = () => { prefs.theme = b.dataset.themeSet; savePrefs(); applyTheme(prefs.theme); });
applyTheme(prefs.theme);

// ------------------------------------------------------------ Save (⌘S) and autosave
$("#btn-save").onclick = saveNow;
// ⊟ / ⊞ in the top bar: close every section on the page (or open them all, when all are closed). The left menu is left alone.
function pageFolds() {
  const cards = $$("#main .card.fold, #main .clip.fold");
  const dets = $$("#main details").filter((d) => !d.closest(".size-menu, .pp-menu"));
  return { cards, dets, anyOpen: cards.some((c) => !c.classList.contains("folded")) || dets.some((d) => d.open) };
}
function foldsButton() {
  const b = $("#btn-folds"), f = pageFolds();
  b.hidden = !f.cards.length && !f.dets.length;
  b.textContent = f.anyOpen ? "⊟" : "⊞";
  b.dataset.tip = f.anyOpen ? "Close every section on this page" : "Open every section on this page";
  b.setAttribute("aria-label", b.dataset.tip);
}
$("#btn-folds").onclick = () => {
  const { cards, dets, anyOpen } = pageFolds();
  cards.forEach((c) => { if (c.classList.contains("folded") === anyOpen) return; $(".fold-head", c)?.click(); });
  dets.forEach((d) => { d.open = !anyOpen; });
  foldsButton();
};
document.addEventListener("click", (e) => { if (e.target.closest("#main .fold-head, #main summary")) setTimeout(foldsButton, 0); });
$("#btn-undo").onclick = () => stepHistory("undo");
$("#btn-redo").onclick = () => stepHistory("redo");
undoButtons();
document.addEventListener("keydown", (e) => {   // ⌘Z / ⇧⌘Z: inside a text box they undo the typing there, as usual
  if (!(e.metaKey || e.ctrlKey) || e.key.toLowerCase() !== "z" || e.altKey) return;
  const t = document.activeElement;
  if (t && (["INPUT", "TEXTAREA"].includes(t.tagName) && !["checkbox", "radio", "button"].includes(t.type) || t.isContentEditable)) return;
  if ($("#modal").open) return;
  e.preventDefault();
  stepHistory(e.shiftKey ? "redo" : "undo");
});
document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") {   // finish the field being typed in (it sends on change), then save
    e.preventDefault();
    document.activeElement?.blur?.();
    setTimeout(saveNow, 150);
  }
});
const tplacesNow = () => { const tp = $("#tplaces-now"); if (tp) tp.textContent = tstep() + " s"; $$("[data-tplaces]").forEach((b) => b.classList.toggle("on", Number(b.dataset.tplaces) === timePlaces())); };
$$("[data-tplaces]").forEach((b) => b.onclick = () => {
  setMenu(false);
  prefs.timePlaces = Number(b.dataset.tplaces); savePrefs();
  tplacesNow(); render();
  toast(`Times now to ${tstep()} s`);
});
tplacesNow();
$$("[data-autosave]").forEach((b) => b.onclick = async () => {
  setMenu(false);
  const sec = Number(b.dataset.autosave);
  await call("POST", "settings", { autosave: sec }).catch(() => null);
  toast(sec ? `Autosave after ${autosaveLabel(sec)}` : "Autosave is off: press Save (⌘S) to save");
});

// ------------------------------------------------------------ the left menu can be folded away (☰ or ⌘\)
// Wide windows remember whether the menu is shown. In narrow windows it floats over the page,
// so it always starts hidden there and closes again after you pick a page or tap outside it.
const narrow = () => window.innerWidth < 760;
let sideOpenNarrow = false;
function applySide() {
  const hidden = narrow() ? !sideOpenNarrow : !!prefs.sideHidden;
  document.body.classList.toggle("side-hidden", hidden);
  $("#side-toggle").setAttribute("aria-expanded", String(!hidden));
}
function toggleSide() {
  if (narrow()) sideOpenNarrow = !sideOpenNarrow;
  else { prefs.sideHidden = !document.body.classList.contains("side-hidden"); savePrefs(); }
  applySide();
}
$("#sidebar").addEventListener("click", (e) => {
  if (narrow() && e.target.closest("[data-nav], #new-project")) { sideOpenNarrow = false; applySide(); }
});
document.addEventListener("click", (e) => {
  if (narrow() && sideOpenNarrow && !e.target.closest("#sidebar, #side-toggle")) { sideOpenNarrow = false; applySide(); }
});
window.addEventListener("resize", applySide);
$("#side-toggle").onclick = toggleSide;
document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key === "\\") { e.preventDefault(); toggleSide(); }
});
applySide();

refresh(true);
