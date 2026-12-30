// ---- undo and redo (↶ ↷ next to Save, ⌘Z and ⇧⌘Z), for the whole studio
// Each change you make here is kept as a step: what it was called, how to do it again, how to take it back, and the page
// it shows on. Undo never changes something out of sight: if the step is on another page, the first press takes you
// there and says what it would do; the next press does it. Every undo and redo says what it did, bottom left.
// Deleting (videos, clips, projects, ideas, pictures) removes files, so it can't be undone; uploads and posts neither.
const HIST = [], FUTURE = [];
const pagePath = () => location.pathname;
async function act(label, run, back, where = pagePath()) {
  const out = await run();   // a failed change throws, and leaves no step
  if (typeof back !== "function") return out;   // nothing can take it back: no step, so ↶ goes past it (code review 2026-12-02 #5)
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
    const [, a = "", ...rest] = e.where.split("/").map((x) => decodeURIComponent(x));   // (code review 2026-12-08 #38) the whole address
    go(a, rest.join("/"));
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
  const u = $("#btn-undo"), r = $("#btn-redo");   // (the buttons were taken out of the top bar 2026-12-17: this does nothing now, ⌘Z and ⇧⌘Z remain)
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
  $(".save-txt", b).textContent = n ? "Save" : "Saved";   // same size either way; the count is in the hover label
  // The hover label (2026-12-17): the state in words, when it saved last, what autosave does, and the shortcut.
  const auto = S.config?.autosave ? `Autosave saves ${autosaveLabel(S.config.autosave)} after your last change.` : "Autosave is off: press ⌘S to save.";
  b.dataset.tip = n ? `${n} change${n === 1 ? "" : "s"} not saved yet. ${auto} Click or press ⌘S to save now.`
    : `Saved: everything is up to date${S.config?.saved_at ? ` (last saved ${new Date(S.config.saved_at).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })})` : ""}. ${auto}`;
  b.setAttribute("aria-label", b.dataset.tip);
  $(".rail-ic", b).innerHTML = lineIcon(n ? "unsaved" : "saved", 22);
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

const projectOf = (id) => (S.projects || []).find((x) => x.id === id);   // the things in /state, by id
const reelOf = (id) => (S.reels || []).find((x) => x.id === id);
const audioOf = (id) => (S.audio || []).find((x) => x.id === id);
const imageOf = (id) => (S.images || []).find((x) => x.id === id);
const siteOf = (id) => S.sites.find((s) => s.id === id);
const reelsOf = (id) => S.reels.filter((r) => r.project_id === id);
const siteName = (p) => siteOf(p.site)?.name || `missing site “${p.site}”`;
const fmtDate = (iso) => iso ? new Date(iso).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" }) : "";
const num = (v) => v == null ? "–" : Number(v).toLocaleString();
const fmtWhen = (at) => new Date(at).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" });   // a date with its time
const FORMATS = { vertical: "Vertical 9:16", landscape: "Landscape 16:9" };

// The platforms videos can be posted to: their names. Everything else about them is the publishing add-on's.
const PLAT = { instagram: { name: "Instagram" }, youtube: { name: "YouTube" } };
const STATE_CLASS = { "ready": "ready", "posted": "posted", "uploading": "uploading", "failed": "error", "not suitable": "", "not ready": "", "scheduled": "waiting" };
const stateBadge = (st, label) => `<span class="badge ${STATE_CLASS[st] ?? ""}">${esc(label || st)}</span>`;
const phaseBadge = (r) => `<span class="badge ${r.phase === "ready" ? "ready" : r.phase === "in progress" ? "waiting" : ""}">${esc(r.phase === "ready" ? "built" : r.phase)}</span>`;
const sumStat = (r, k) => PLATFORMS().reduce((n, pl) => n + Object.values((r.publish || {})[pl] || {}).reduce((m, x) => m + (Number(x.stats?.[k]) || 0), 0), 0);
const totalViews = (r) => sumStat(r, "views");
const totalLikes = (r) => sumStat(r, "likes");
// A platform's mark, drawn by its add-on; its first letter without it.
const platformIcon = (pl, size = 18) => addOn("publishing-" + pl)?.icon(size)
  || `<span class="avatar letter pf-icon" style="width:${size}px;height:${size}px;background:var(--no-face);font-size:${Math.round(size * 0.55)}px" aria-hidden="true">${esc(PLAT[pl].name[0])}</span>`;

