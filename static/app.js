// Pixel Studios front end: plain JS, no build step.
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
let S = { sites: [], projects: [], reels: [], connections: {}, config: {} };
let view = parseHash();
// Page choices only (sorting, filters, folded groups, theme). Carried over from the app's old name once.
const prefs = JSON.parse(localStorage.getItem("pixelstudios-prefs") || localStorage.getItem("reelstudio-prefs") || "{}");
const savePrefs = () => localStorage.setItem("pixelstudios-prefs", JSON.stringify(prefs));
const openDetails = new Set();   // which "Edit details" boxes are open, kept across re-renders

function parseHash() {
  const [, a = "", b = ""] = location.hash.split("/");
  return { page: a, reelId: b };
}
function go(a, b = "") { location.hash = `#/${a}${b ? "/" + b : ""}`; }
window.addEventListener("hashchange", () => { view = parseHash(); render(); });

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

function toast(msg) {
  const t = $("#toast");
  t.textContent = msg; t.classList.add("show");
  clearTimeout(toast.t); toast.t = setTimeout(() => t.classList.remove("show"), 3200);
}

const typing = () => ["INPUT", "TEXTAREA", "SELECT"].includes(document.activeElement?.tagName) || $("#modal").open;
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
const STATE_CLASS = { "ready": "ready", "posted": "posted", "uploading": "uploading", "failed": "error", "not suitable": "", "not ready": "" };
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
const PAGES = ["home", "all", "ideas", "inbox", "sites", "dash-instagram", "dash-youtube", "help", "help-agents"];
function render() {
  renderPage();
  foldCards();
  lazyMedia();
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
  docsShown = "";
  if (view.page === "home") return renderHome();
  if (view.page === "all") return renderAll();
  if (view.page === "ideas") return renderIdeas();
  if (view.page === "inbox") return renderInbox();
  if (view.page === "sites") return renderSites();
  if (view.page === "dash-instagram") return renderDash("instagram");
  if (view.page === "dash-youtube") return renderDash("youtube");
  const reel = S.reels.find((r) => r.id === view.reelId);
  if (reel) renderReel(reel);
  else if (projectOf(view.page)) renderProject(projectOf(view.page));
  else $("#main").innerHTML = `<div class="empty">Create a project to start: pick a site from <a href="#/sites">the catalog</a>.</div>`;
}

// ------------------------------------------------------------ Home: the front page (kept short on purpose)
function renderHome() {
  const built = S.reels.filter((r) => r.final_file).length;
  const posted = S.reels.filter((r) => PLATFORMS().some((p) => recsOf(r, p).some(([, x]) => x.state === "posted"))).length;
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
        <li>Pick a site in <a href="#/sites">Video sites</a> and make a project for it.</li>
        <li>Add a video, copy each clip's prompt to the site, and download the result. It's picked up by itself.</li>
        <li>Build the video, then post it from the <a href="#/dash-instagram">Instagram</a> or <a href="#/dash-youtube">YouTube</a> dashboard.</li>
      </ol>
      <p class="muted">More help: <a href="#/help">How to use</a>.</p>
    </div>`;
  $$("[data-go]", $("#main")).forEach((b) => b.onclick = () => go(b.dataset.go));
  $("#home-new").onclick = () => first ? go(first.id) : editProject(null);
}

// ------------------------------------------------------------ Folding cards
// Every card on a page whose header is an h3 becomes a dropdown: click its header to fold it.
// Page-heading cards (h2) stay open, except a project's own card. Open/closed is remembered per page kind and heading.
const FOLD_CLOSED_BY_DEFAULT = new Set(["sites"]);   // long lists start folded
function foldKind() {
  if (view.reelId && S.reels.some((r) => r.id === view.reelId)) return "reel";
  if (projectOf(view.page)) return "project";
  return view.page;
}
function foldCards() {
  const kind = foldKind();
  const store = prefs.folded || {};
  $$("#main .card").forEach((card) => {
    if (card.closest(".home-grid") || card.classList.contains("fold")) return;
    const head = card.firstElementChild;
    // a project's own card folds too (its name and buttons stay in view); other page-heading cards don't
    const h3 = head?.matches("h3") ? head : head?.matches(".row") ? $("h3", head) || (kind === "project" ? $("h2", head) : null) : null;
    if (!h3 || card.children.length < 2) return;
    const key = card.dataset.idea ? "idea:" + card.dataset.idea : kind + ":" + h3.textContent.replace(/\s+/g, " ").trim().slice(0, 60);
    const closed = key in store ? store[key] : FOLD_CLOSED_BY_DEFAULT.has(kind);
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
      prefs.folded = { ...(prefs.folded || {}), [key]: !now };
      savePrefs();
    };
    head.addEventListener("click", (e) => {
      if (e.target.closest("button, a, input, select, textarea, label, [contenteditable], #proj-avatar")) return;
      flip();
    });
    head.addEventListener("keydown", (e) => {
      if (e.target !== head || (e.key !== "Enter" && e.key !== " ")) return;
      e.preventDefault();
      flip();
    });
  });
}

// RULE: every entry in the left menu has a logo. Pass one: appIcon("<name>") for the app's own pages
// (a file in static/icons/, part of the website, never user data), avatar(project) for projects
// (the only pictures the user sets), platformIcon(platform) for dashboards.
// ------------------------------------------------------------ Script inbox: scripts AI agents wrote, for you to review
// Files in user-data/agent-scripts/. Fetched only while this page is open; your changes stay in the form (inboxDraft)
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
  return k === "prompts" ? (x.prompts || []).join("\n") : x[k] || "";
}
function handoffText() {
  const pid = prefs.inboxProject || S.projects[0]?.id || "";
  const n = prefs.inboxCount || 5;
  const p = projectOf(pid);
  return `Read AGENTS.md in "${S.config?.app_dir || "the Pixel Studios folder"}", the part "Writing scripts for the owner to review". `
    + `Then write ${n} video script${n === 1 ? "" : "s"} for my "${p ? p.name : "…"}" project${p ? ` (id ${p.id}: ${p.topic || ""})` : ""} into the script inbox. `
    + `Give each a title, a short voiceover script, 3 to 6 clip ideas, an Instagram caption and YouTube text. `
    + `Only write to the inbox: don't create videos, change anything else or upload.`;
}

function renderInbox() {
  if (inbox.rev !== REV) loadInbox();
  const list = inbox.list;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>📥 Script inbox</h2><span class="muted">${list ? `${list.length} to review` : "Loading…"}</span></div>
      <div class="muted">AI agents (Claude Code and others) write video scripts here. Read each one, change what you like, pick a project, then make it a video.
        Nothing is created until you press a Create button. Files live in <code>user-data/agent-scripts/</code>.</div>
    </div>
    <div class="card">
      <h3>Ask an AI agent for scripts</h3>
      <div class="row" style="margin-top:6px">
        <label style="margin:0">Project</label>${projectSelect("ib-project", prefs.inboxProject || S.projects[0]?.id, "Choose a project…")}
        <label style="margin:0 0 0 12px">How many</label><input id="ib-count" type="number" min="1" max="20" value="${esc(prefs.inboxCount || 5)}" style="width:70px">
      </div>
      <textarea id="ib-handoff" rows="4" readonly style="margin-top:8px">${esc(handoffText())}</textarea>
      <div class="row" style="margin-top:8px"><button id="ib-copy">Copy message</button>
        <span class="muted" style="font-size:12px">Paste it to your agent. Its scripts show up here by themselves.</span></div>
    </div>
    ${list === null ? `<div class="empty">Loading…</div>` : list.length ? list.map(inboxCard).join("")
      : `<div class="empty">No scripts waiting. Ask an agent with the message above.</div>`}`;

  $("#ib-project").onchange = (e) => { prefs.inboxProject = e.target.value; savePrefs(); $("#ib-handoff").value = handoffText(); };
  $("#ib-count").onchange = (e) => { prefs.inboxCount = Math.max(1, Math.min(20, Number(e.target.value) || 5)); savePrefs(); $("#ib-handoff").value = handoffText(); };
  $("#ib-copy").onclick = () => navigator.clipboard.writeText(handoffText()).then(() => toast("Copied: paste it to your agent"), () => toast("Couldn't copy"));
  $$("[data-script]").forEach((card) => {
    const x = list.find((y) => y.name === card.dataset.script);
    $$("[data-f]", card).forEach((f) => f.oninput = f.onchange = () => { (inboxDraft[x.name] ||= {})[f.dataset.f] = f.value; });
    const body = () => {
      const b = {};
      INBOX_FIELDS.forEach((k) => { b[k] = inboxValue(x, k); });
      b.prompts = b.prompts.split("\n").map((t) => t.trim()).filter(Boolean);
      return b;
    };
    $(".ib-save", card)?.addEventListener("click", async () => {
      const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}`, body()).catch(() => null);
      if (r) { delete inboxDraft[x.name]; toast("Changes kept in the script file"); loadInbox(); }
    });
    $$(".ib-create", card).forEach((btn) => btn.addEventListener("click", async () => {
      const b = body();
      if (!b.project) return toast("Pick a project first.");
      btn.disabled = true;
      const r = await call("POST", `agent-scripts/${encodeURIComponent(x.name)}/create`, { ...b, project_id: b.project, stage: btn.dataset.stage }).catch(() => null);
      btn.disabled = false;
      if (!r) return;
      delete inboxDraft[x.name];
      toast(btn.dataset.stage === "making" ? "Video created: start making its clips" : "Saved as a script-only video");
      go(r.project_id, r.id);
    }));
    $(".ib-discard", card).onclick = async () => {
      if (!confirm(`Set "${x.title || x.name}" aside? It moves to agent-scripts/discarded/ (not deleted).`)) return;
      await call("DELETE", `agent-scripts/${encodeURIComponent(x.name)}`).catch(() => null);
      delete inboxDraft[x.name];
      loadInbox();
    };
  });
  foldCards();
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
      <select data-f="project" style="width:auto"><option value="">Choose a project…</option>${S.projects.map((p) => `<option value="${esc(p.id)}" ${p.id === pid ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</select></div>
    <label>Title</label><input data-f="title" value="${v("title")}">
    <label>Script: voiceover, on-screen text, notes</label><textarea data-f="script" rows="6">${v("script")}</textarea>
    <label>Clip ideas, one per line (each becomes one generation on the project's site)</label><textarea data-f="prompts" rows="4">${v("prompts")}</textarea>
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
      <button class="ghost ib-save">Save changes</button>
      <span class="grow"></span>
      <button class="danger small ib-discard">Set aside</button>
    </div>
    <div class="muted" style="font-size:11px;margin-top:6px">File: <code>${esc(x.name)}</code></div>
  </div>`;
}

function navItem(id, label, meta, active, logo) {
  if (!logo) console.error(`Left menu entry "${label}" has no logo. Every entry needs one (see navItem).`);
  return `<div class="style-item ${active ? "active" : ""}" data-nav="${esc(id)}">
    ${logo || avatar(null)}<div><div>${esc(label)}</div><div class="meta">${esc(meta)}</div></div></div>`;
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

// A collapsible group in the left column. Open/closed is remembered per group (prefs.sideClosed).
function sideGroup(id, title, count, inner, holdsActive) {
  const closed = !!(prefs.sideClosed || {})[id];
  return `<details class="side-group" data-group="${id}" ${closed ? "" : "open"}>
    <summary class="side-title"><span class="chev">▸</span>${esc(title)}
      <span class="side-count">${esc(count)}</span>${closed && holdsActive ? `<span class="side-here" title="The page you're on is in here"></span>` : ""}</summary>
    <div class="side-body">${inner}</div></details>`;
}

function renderSidebar() {
  const posted = S.reels.filter((r) => PLATFORMS().some((p) => recsOf(r, p).some(([, x]) => x.state === "posted"))).length;
  const toPost = PLATFORMS().reduce((n, p) => n + S.reels.reduce((m, r) => m + recsOf(r, p).filter(([, x]) => ["ready", "failed"].includes(x.state)).length, 0), 0);
  const pg = view.page;
  $("#sidebar").innerHTML = `
    ${navItem("home", "Home", "start here", pg === "home", appIcon("logo"))}
    ${navItem("all", "All generations", `${S.reels.length} videos · ${posted} posted`, pg === "all", appIcon("all-generations"))}
    ${navItem("ideas", "Idea Board", `${(S.ideas || []).length} ideas${(S.ideas || []).some((i) => i.pinned) ? ` · ${(S.ideas || []).filter((i) => i.pinned).length} pinned` : ""}`, pg === "ideas", appIcon("idea-board"))}
    ${navItem("inbox", "Script inbox", S.config?.agent_scripts ? `${S.config.agent_scripts} to review` : "scripts from AI agents", pg === "inbox", appIcon("script-inbox"))}
    ${sideGroup("projects", "Projects", S.projects.length,
      S.projects.map((p) => navItem(p.id, p.name, `${siteName(p)} · ${reelsOf(p.id).length} videos`, p.id === pg, avatar(p))).join("")
        + `<button class="ghost small" id="new-project" style="margin:6px 10px">+ New project</button>`,
      !!projectOf(pg))}
    ${sideGroup("catalog", "Catalog", S.sites.length,
      navItem("sites", "Video sites", `${S.sites.length} sites`, pg === "sites", appIcon("video-sites")), pg === "sites")}
    ${sideGroup("dashboards", "Dashboards", toPost ? `${toPost} to post` : "",
      PLATFORMS().map((p) => navItem("dash-" + p, PLAT[p].name, dashMeta(p), pg === "dash-" + p, platformIcon(p, 26))).join(""), pg.startsWith("dash-"))}
    ${sideGroup("instructions", "Instructions", "",
      navItem("help", "How to use", "step-by-step guide for you", pg === "help", appIcon("how-to-use"))
        + navItem("help-agents", "For AI agents", "rules and API for Claude Code & co.", pg === "help-agents", appIcon("ai-agents")), pg.startsWith("help"))}`;
  $$("[data-nav]").forEach((el) => el.onclick = () => go(el.dataset.nav));
  $("#new-project").onclick = () => editProject(null);
  $$(".side-group").forEach((d) => d.addEventListener("toggle", () => {
    const closed = !d.open;
    if (!!(prefs.sideClosed || {})[d.dataset.group] === closed) return;   // the initial render, not a click
    prefs.sideClosed = { ...(prefs.sideClosed || {}), [d.dataset.group]: closed };
    savePrefs();
    renderSidebar();   // update the "you are here" dot
  }));
}
const PLATFORMS = () => Object.keys(PLAT);

function thumb(r, w = 90) {
  return r.final_file ? `<video data-src="/${esc(r.final_file)}#t=0.5" muted playsinline preload="none" style="width:${w}px;aspect-ratio:${r.final_format === "landscape" ? "16/9" : "9/16"}"></video>`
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
const postedAnywhere = (r) => PLATFORMS().some((p) => recsOf(r, p).some(([, x]) => x.state === "posted"));
const FILTERS = {
  all: ["All", () => true], script: ["Scripts", (r) => r.phase === "script"], progress: ["In progress", (r) => r.phase === "in progress"],
  built: ["Built", (r) => r.phase === "ready"], posted: ["Posted somewhere", postedAnywhere], notposted: ["Not posted yet", (r) => !postedAnywhere(r)],
};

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
      <select class="f-project" style="width:auto"><option value="">All projects</option>${S.projects.map((p) => `<option value="${esc(p.id)}" ${p.id === proj ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</select>
      <label style="margin:0 0 0 12px">Sort</label>
      <select class="f-sort" style="width:auto">${Object.entries(sorts).map(([k, [label]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${label}</option>`).join("")}</select>
    </div>`;
  const all = list.filter(filters[filter][1]).filter((r) => !proj || r.project_id === proj).sort(sorts[sort][1]);
  const { shown, more } = page(key, all, prefs[key + "focus"]);
  const wire = () => {
    wireMore();
    $$("[data-filter]").forEach((b) => b.onclick = () => { prefs[key + "filter"] = b.dataset.filter; savePrefs(); render(); });
    $(".f-project").onchange = (e) => { prefs[key + "project"] = e.target.value; savePrefs(); render(); };
    $(".f-sort").onchange = (e) => { prefs[key + "sort"] = e.target.value; savePrefs(); render(); };
  };
  return { html, shown, more, wire };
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

/** One small button per account a video goes to: "Instagram · @pixel: posted". */
function publishChips(r) {
  return PLATFORMS().map((pl) => {
    const recs = recsOf(r, pl);
    if (!recs.length) return `<span class="muted" style="font-size:12px">${PLAT[pl].name}: no account linked</span>`;
    return recs.map(([acc, x]) => {
      const extra = pl === "youtube" && r.phase === "ready" ? ` · ${kindLabel(r)}` : "";
      const views = x.stats?.views != null ? ` · ${num(x.stats.views)} views` : "";
      return `<button class="ghost small" data-dash="${pl}" data-acc="${esc(acc)}" title="Open this account in the ${PLAT[pl].name} dashboard">
        ${platformIcon(pl, 14)} ${esc(accLabel(pl, acc))}: ${stateBadge(x.state)}${esc(extra + views)}</button>`;
    }).join("");
  }).join("");
}

function renderAll() {
  const c = listControls("all", SORTS, FILTERS, S.reels);
  $("#main").innerHTML = `
    <div class="card"><h2>All generations</h2>
      <div class="muted">Every video from every project. Uploading, captions and stats live in <b>Dashboards</b>: click an account below to go there.</div></div>
    ${c.html}
    ${c.shown.length ? c.shown.map((r) => {
      const p = projectOf(r.project_id);
      return `<div class="card gen" data-gen="${esc(r.id)}">${thumb(r)}
        <div class="grow">
          <div class="row between"><h3 class="g-title" style="cursor:pointer">${esc(r.title)}</h3>${phaseBadge(r)}</div>
          <div class="muted" style="font-size:12px;margin-top:2px">${avatar(p, 16)}
            ${esc(p?.name || "?")} · ${esc(FORMATS[r.format])} · made ${esc(fmtDate(r.created))} · ${r.clips.length} clips${r.final_duration ? ` · ${esc(r.final_duration)} s` : ""}</div>
          <div class="row" style="margin-top:8px">${publishChips(r)}<button class="ghost small g-open">Open</button></div>
        </div></div>`;
    }).join("") + c.more : `<div class="empty">Nothing here.</div>`}`;
  c.wire();
  $$("[data-gen]").forEach((row) => {
    const r = S.reels.find((x) => x.id === row.dataset.gen);
    $(".g-open", row).onclick = $(".g-title", row).onclick = () => go(r.project_id, r.id);
    $$("[data-dash]", row).forEach((b) => b.onclick = () => openDash(b.dataset.dash, b.dataset.acc, r.id));
  });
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
    <details ${needsWork ? "open" : ""}><summary class="muted" style="cursor:pointer;margin-top:10px">${ig ? "Name, token, test or remove" : "Name, sign in again, test or remove"}</summary>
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
    await edit("projects", { id: p.id, accounts: links }).then(() => toast(`${p.name} ${cb.checked ? "now publishes to" : "no longer publishes to"} ${a.label}`)).catch(() => {});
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
  if (pl === "instagram") return `<label>Caption</label><textarea class="d-field" data-k="caption" rows="4">${esc(d.caption)}</textarea>`;
  const cats = { 1: "Film & Animation", 2: "Autos & Vehicles", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 25: "News & Politics", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
  return `
    <label>Title (max 100 characters)</label><input class="d-field" data-k="title" maxlength="100" value="${esc(d.title)}">
    <label>Description</label><textarea class="d-field" data-k="description" rows="4">${esc(d.description)}</textarea>
    <label>Tags, comma-separated</label><input class="d-field" data-k="tags" value="${esc(d.tags)}">
    <div class="row">
      <div><label>Visibility</label><select class="d-field" data-k="privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === d.privacy ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select class="d-field" data-k="category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(d.category) ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" class="d-field" data-k="synthetic" ${d.synthetic ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" class="d-field" data-k="made_for_kids" ${d.made_for_kids ? "checked" : ""}> Made for kids</label>`;
}

function dashRow(pl, acc, r) {
  const x = r._x, p = projectOf(r.project_id), a = accountOf(pl, acc);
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
      ${statsLine(pl, x)}
      ${canEdit && x.state !== "not linked" ? `<details class="d-box" ${openDetails.has(key) ? "open" : ""}><summary style="cursor:pointer;font-size:12px;margin-top:8px">Edit ${pl === "instagram" ? "caption" : "title, description and settings"} for this ${pl === "instagram" ? "account" : "channel"}</summary>
        ${detailsEditor(pl, r)}<button class="ghost small d-reset" style="margin-top:8px">Reset to the project's template</button></details>` : ""}
      <div class="row" style="margin-top:8px">
        ${["ready", "failed"].includes(x.state) ? `<button class="small d-upload">${x.state === "failed" ? "Try again" : `Upload to ${esc(a?.label || PLAT[pl].name)}`}</button>` : ""}
        ${x.state === "not ready" && r.phase !== "script" && ready ? `<button class="ghost small d-build">Build</button>` : ""}
        ${x.state === "posted" ? `<button class="ghost small d-stats">Stats</button>` : ""}
        ${x.permalink || x.url ? `<a href="${esc(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:12px">View on ${PLAT[pl].name} ↗</a>` : ""}
        <button class="ghost small d-open">Open video</button>
        ${x.state === "posted" ? `<button class="ghost small d-forget" title="If you deleted it on ${PLAT[pl].name}">Deleted there? Allow posting again</button>` : ""}
      </div>
    </div></div>`;
}

function wireDashRow(pl, acc, r, row) {
  const base = `reels/${r.id}/publish/${pl}/${acc}`;
  const a = accountOf(pl, acc);
  $(".d-open", row).onclick = () => go(r.project_id, r.id);
  $(".d-reconnect", row)?.addEventListener("click", (e) => { e.preventDefault(); reconnect(pl, acc); });
  $(".d-build", row)?.addEventListener("click", () => call("POST", `reels/${r.id}/build`).then(() => toast("Built")).catch(() => {}));
  $(".d-stats", row)?.addEventListener("click", () => call("POST", `${base}/stats`).then(() => toast("Stats updated")).catch(() => {}));
  $(".d-forget", row)?.addEventListener("click", () => confirm(`Only do this if the post is gone from ${a?.label || PLAT[pl].name}. Forget it here so it can be posted again?`) && call("POST", `${base}/forget`));
  const box = $(".d-box", row);
  box?.addEventListener("toggle", () => {
    if (box.open) { openDetails.add(pl + acc + r.id); if (!REELS_FULL.has(r.id)) loadFull("reels", r.id, REELS_FULL); }
    else openDetails.delete(pl + acc + r.id);
  });
  $$(".d-field", row).forEach((f) => f.onchange = () => edit(base, { [f.dataset.k]: f.type === "checkbox" ? f.checked : f.value }));
  $(".d-reset", row)?.addEventListener("click", () => edit(base, { reset: true }));
  $(".d-upload", row)?.addEventListener("click", async () => {
    const d = r._x.details;
    const what = pl === "youtube" ? `${kindLabel(r)}, ${d.privacy}` : "public Reel";
    if (!confirm(`Upload "${r.title}" to ${a?.label || PLAT[pl].name} now (${what})?`)) return;
    await call("POST", `${base}/upload`).then(() => toast("Uploading…")).catch(() => {});
  });
}

// ------------------------------------------------------------ Alerts: error boxes that stay until closed
// Expired sign-ins, the studio not answering, and anything that failed. Shown under the top bar on every page.
const errorsList = [];   // [{id, msg, n, at}]
let errorSeq = 0;
const LONG_WAIT_MIN = 15;   // a clip waiting this long: the site may have signed the user out
const waitedMinutes = (c) => c.waiting_since ? Math.floor((Date.now() / 1000 - c.waiting_since) / 60) : 0;

function showError(msg) {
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

function renderAlerts() {
  const box = $("#alerts");
  if (!box) return;
  const hidden = hiddenAlerts();
  const items = [];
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
  $$("[data-alert]", box).forEach((el) => {
    const i = shown[Number(el.dataset.alert)];
    $$("[data-act]", el).forEach((b) => b.onclick = () => b.dataset.act === "reconnect" ? reconnect(i.pl, i.acc) : checkConnections());
    $(".alert-x", el)?.addEventListener("click", () => {
      if (i.err) { const at = errorsList.findIndex((e) => e.id === i.err); if (at >= 0) errorsList.splice(at, 1); }
      else sessionStorage.setItem("pixelstudios-hidden-alerts", JSON.stringify([...hidden, i.key]));
      renderAlerts();
    });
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

function projectSelect(id, current, blank = "No project") {
  return `<select id="${id}" style="width:auto"><option value="">${blank}</option>${S.projects.map((p) => `<option value="${esc(p.id)}" ${p.id === current ? "selected" : ""}>${esc(p.name)}</option>`).join("")}</select>`;
}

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
  const filter = IDEA_FILTERS[prefs.ideaFilter] ? prefs.ideaFilter : "all";
  const sort = IDEA_SORTS[prefs.ideaSort] ? prefs.ideaSort : "changed";
  const proj = prefs.ideaProject || "";
  const q = (prefs.ideaQuery || "").toLowerCase();
  if (q && ideaHits?.q !== q && !loading.has("find" + q)) {   // search the full notes on the server, then show again
    loading.add("find" + q);
    fetch("/api/ideas?q=" + encodeURIComponent(q)).then((r) => r.json()).then((d) => { ideaHits = { q, ids: d.ids || [] }; })
      .catch(() => {}).finally(() => { loading.delete("find" + q); if ((prefs.ideaQuery || "").toLowerCase() === q && view.page === "ideas" && !typing()) renderIdeas(); });
  }
  const shown = ideas.filter(IDEA_FILTERS[filter][1]).filter((i) => !proj || i.project_id === proj)
    .filter((i) => !q || (ideaHits?.q === q ? ideaHits.ids.includes(i.id)
      : `${i.title} ${i.text} ${(i.images || []).map((x) => x.caption).join(" ")}`.toLowerCase().includes(q)))
    .sort(IDEA_SORTS[sort][1]).sort((a, b) => (b.pinned ? 1 : 0) - (a.pinned ? 1 : 0));
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>💡 Idea Board</h2><span class="muted">${ideas.length} idea${ideas.length === 1 ? "" : "s"}</span></div>
      <div class="muted">Keep anything for later: a title, notes, links and pictures. Pin the important ones, and turn one into a video when you're ready.</div>
    </div>
    <div class="card">
      <h3>✏️ New idea</h3>
      <div class="new-idea" id="new-idea">
        <input id="ni-title" placeholder="Title (optional)" value="${esc(ideaDraft.title)}">
        ${richEditor("ni-text", ideaDraft.html || plainToHtml(ideaDraft.text), "Write the idea… (you can paste or drop pictures here too)")}
        <div class="row" id="ni-pics">${ideaDraft.files.map((f, i) => `<span class="draft-pic"><img src="${f.url}" alt=""><button type="button" class="ghost small" data-unpick="${i}" title="Remove">✕</button></span>`).join("")}</div>
        <div class="row" style="margin-top:8px">
          ${colorPicker("ni-color", ideaDraft.color)}
          <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">＋ Add pictures…<input type="file" id="ni-file" accept="image/*,.heic,.heif" multiple hidden></label>
          ${projectSelect("ni-project", ideaDraft.project, "For any project")}
          <span class="grow"></span>
          <button id="ni-save">Save idea</button>
        </div>
      </div>
    </div>
    <div class="row" style="margin-bottom:10px">
      <input id="idea-search" placeholder="Search ideas…" value="${esc(prefs.ideaQuery || "")}" style="max-width:260px">
      ${Object.entries(IDEA_FILTERS).map(([k, [label, f]]) => `<button class="small ${k === filter ? "" : "ghost"}" data-ifilter="${k}">${label} <span style="opacity:.7">${ideas.filter(f).length}</span></button>`).join("")}
    </div>
    <div class="row" style="margin-bottom:12px">
      <label style="margin:0">Project</label>${projectSelect("idea-proj", proj, "All projects")}
      <label style="margin:0 0 0 12px">Sort</label>
      <select id="idea-sort" style="width:auto">${Object.entries(IDEA_SORTS).map(([k, [l]]) => `<option value="${k}" ${k === sort ? "selected" : ""}>${l}</option>`).join("")}</select>
      <span class="muted" style="font-size:12px">Pinned ideas stay on top.</span>
    </div>
    ${shown.length ? `<div class="idea-grid">${shown.map(ideaCard).join("")}</div>` : `<div class="empty">${ideas.length ? "No ideas match." : "No ideas yet. Write the first one above."}</div>`}`;

  // ---- the "new idea" box
  const box = $("#new-idea");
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
  $$("[data-unpick]").forEach((b) => b.onclick = () => { ideaDraft.files.splice(Number(b.dataset.unpick), 1); renderIdeas(); });
  $("#ni-save").onclick = async (e) => {
    const files = ideaDraft.files.map((x) => x.file);
    if (!ideaDraft.title.trim() && !ideaDraft.text.trim() && !files.length) return toast("Write something or add a picture first.");
    e.target.disabled = true;
    const idea = await call("POST", "ideas", { title: ideaDraft.title, text: ideaDraft.text, html: ideaDraft.html, color: ideaDraft.color,
      project_id: ideaDraft.project, expect_pictures: files.length > 0 }).catch(() => null);
    if (!idea) { e.target.disabled = false; return; }
    Object.assign(ideaDraft, { title: "", text: "", html: "", color: "", project: "", files: [] });
    if (files.length) await uploadIdeaPictures(idea.id, files);
    toast("Idea saved");
    renderIdeas();
  };

  foldCards();
  lazyMedia();

  // ---- the list
  $("#idea-search").oninput = (e) => { prefs.ideaQuery = e.target.value; savePrefs(); clearTimeout(renderIdeas.t); renderIdeas.t = setTimeout(() => { renderIdeas(); $("#idea-search").focus(); const v = $("#idea-search").value; $("#idea-search").setSelectionRange(v.length, v.length); }, 250); };
  $$("[data-ifilter]").forEach((b) => b.onclick = () => { prefs.ideaFilter = b.dataset.ifilter; savePrefs(); renderIdeas(); });
  $("#idea-proj").onchange = (e) => { prefs.ideaProject = e.target.value; savePrefs(); renderIdeas(); };
  $("#idea-sort").onchange = (e) => { prefs.ideaSort = e.target.value; savePrefs(); renderIdeas(); };
  $$("[data-idea]").forEach((card) => {
    const idea = ideas.find((i) => i.id === card.dataset.idea);
    $(".i-pin", card).onclick = () => edit(`ideas/${idea.id}`, { pinned: !idea.pinned });
    $(".i-edit", card).onclick = async () => editIdea(ideaFull(idea.id, false) || await fetchFull("ideas", idea.id, IDEAS_FULL) || idea);
    $(".i-more", card)?.addEventListener("click", (e) => { e.preventDefault(); ideaFull(idea.id); });
    $(".i-video", card).onclick = () => ideaToVideo(idea);
    $(".i-del", card).onclick = () => confirm(`Delete this idea${idea.images?.length ? ` and its ${idea.images.length} picture(s)` : ""}?`) && call("DELETE", `ideas/${idea.id}`);
    $$("[data-view]", card).forEach((img) => img.onclick = () => viewPictures(idea, Number(img.dataset.view)));
  });
}

function ideaCard(i) {
  const p = projectOf(i.project_id);
  const pics = i.images || [];
  const vids = (i.videos || []).map((id) => S.reels.find((r) => r.id === id)).filter(Boolean);
  return `<div class="card idea-card" data-idea="${esc(i.id)}" style="${i.color ? `border-top:4px solid ${esc(i.color)}` : ""}">
    <div class="row between" style="align-items:flex-start">
      <h3 style="flex:1">${esc(i.title) || `<span class="muted">Untitled</span>`}</h3>
      <button class="ghost small i-pin ${i.pinned ? "pinned" : ""}" title="${i.pinned ? "Unpin" : "Pin to the top"}">${i.pinned ? "★" : "☆"}</button>
    </div>
    ${pics.length ? `<div class="idea-pics n${Math.min(pics.length, 4)}">${pics.slice(0, 4).map((x, n) => `<img src="${imgUrl(x.file)}" alt="${esc(x.caption)}" title="${esc(x.caption)}" data-view="${n}" loading="lazy">`).join("")}
      ${pics.length > 4 ? `<span class="more" data-view="4">+${pics.length - 4}</span>` : ""}</div>` : ""}
    ${ideaNote(i)}
    <div class="muted" style="font-size:11px;margin-top:8px">${p ? `${avatar(p, 14)} ${esc(p.name)} · ` : ""}${esc(fmtDate(i.updated || i.created))}
      ${vids.length ? ` · videos: ${vids.map((r) => `<a href="#/${esc(r.project_id)}/${esc(r.id)}">${esc(r.title)}</a>`).join(", ")}` : ""}</div>
    <div class="row" style="margin-top:8px">
      <button class="ghost small i-edit">Edit</button>
      <button class="ghost small i-video">Make a video</button>
      <span class="grow"></span>
      <button class="danger small i-del">Delete</button>
    </div>
  </div>`;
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
    $$("[data-cap]").forEach((c) => c.onchange = () => edit(`ideas/${idea.id}/images/${c.dataset.cap}`, { caption: c.value }));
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
    const saved = await call("POST", `ideas/${idea.id}`, { title: fd.get("title"), text: note.text, html: note.html, color: fd.get("color") || "",
      pinned: fd.get("pinned") === "on", project_id: $("#ei-project").value }).catch(() => null);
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
function siteCard(x) {
  const used = S.projects.filter((s) => s.site === x.id);
  return `<div class="card">
    <div class="row between"><h3>${esc(x.name)} <span class="badge ${x.plan === "paid" ? "waiting" : x.plan === "free" ? "ready" : ""}">${esc(x.plan || "free + paid")}</span> ${x.custom ? `<span class="badge">yours</span>` : ""}</h3>
      <div class="row"><a href="${esc(x.url)}" target="_blank" rel="noopener">Open ↗</a>
      ${x.custom ? `<button class="ghost small" data-edit-site="${esc(x.id)}">Edit</button>` : ""}
      <button class="small" data-make="${esc(x.id)}">Make a project</button></div></div>
    ${x.note ? `<div class="muted" style="margin-top:4px">${esc(x.note)}</div>` : ""}
    <div class="muted" style="font-size:12px;margin-top:6px">Downloads recognised from: ${x.match_domains.map(esc).join(", ")}</div>
    ${used.length ? `<div style="font-size:12px;margin-top:4px">Used by: ${used.map((s) => `<a href="#/${esc(s.id)}">${esc(s.name)}</a>`).join(", ")}</div>` : ""}
  </div>`;
}

function renderSites() {
  const mine = S.sites.filter((x) => x.custom), builtIn = S.sites.filter((x) => !x.custom);
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>Video sites</h2><button id="add-site">+ Add your own site</button></div>
      <div class="muted">The sites you can build a project on, free or paid. Free plans change often, so check each one.
        Each download is matched to its site by where your Mac says it came from.</div>
    </div>
    ${mine.length ? `<div class="side-title">Your sites</div>${mine.map(siteCard).join("")}` : ""}
    <div class="side-title">Built in <span style="text-transform:none;letter-spacing:0">(from settings.txt)</span></div>
    ${builtIn.map(siteCard).join("")}`;
  $("#add-site").onclick = () => editSite(null);
  $$("[data-make]").forEach((b) => b.onclick = () => editProject(null, b.dataset.make));
  $$("[data-edit-site]").forEach((b) => b.onclick = () => editSite(siteOf(b.dataset.editSite)));
}

function editSite(x) {
  const st = x || { name: "", url: "https://", note: "", domains: [], plan: "free + paid" };
  modal(`
    <h2>${x ? "Edit your site" : "Add your own site"}</h2>
    <div class="muted">Any website that makes videos you can download, free or paid. It's kept in <code>user-data/sites/</code>.</div>
    <label>Name</label><input name="name" required value="${esc(st.name)}" ${x ? "readonly" : ""} placeholder="e.g. My favourite generator">
    <label>Address the studio opens (the page where you make a video)</label><input name="url" required type="url" pattern="https?://.+" value="${esc(st.url)}">
    <label>Plan</label>
    <select name="plan">${["free", "free + paid", "paid"].map((p) => `<option ${p === (st.plan || "free + paid") ? "selected" : ""}>${p}</option>`).join("")}</select>
    <label>Notes (price, credits, watermark, what it's good at)</label><textarea name="note" rows="2">${esc(st.note)}</textarea>
    <label>Extra download domains (optional, comma-separated)</label><input name="domains" value="${esc((st.domains || []).join(", "))}" placeholder="e.g. cdn.example-video.com">
    <div class="muted" style="font-size:12px">Only needed if the site's videos come from a different domain than its address, and downloads stay <i>waiting</i>. Open the video in Finder → Get Info → "Where from" shows it.</div>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${x ? `<button type="button" class="danger" id="site-del">Remove site</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries(fd);
    if (x) body.id = x.id;
    const saved = await call("POST", "sites", body).catch(() => null);
    if (!saved) return false;
    toast(`${saved.name} saved`);
    go("sites");
  });
  $("#site-del")?.addEventListener("click", async () => {
    if (!confirm(`Remove "${x.name}"?`)) return;
    await call("DELETE", `sites/${x.id}`).then(() => $("#modal").close()).catch(() => {});
  });
}

// ------------------------------------------------------------ Project
function cropBox(c = {}, fmt = "vertical") {
  const v = (k) => Number(c[k] || 0);
  return `<div class="crop-preview" title="Red = cut off" style="${fmt === "landscape" ? "width:140px;aspect-ratio:16/9" : ""}">
    <div style="left:0;right:0;top:0;height:${v("top")}%"></div>
    <div style="left:0;right:0;bottom:0;height:${v("bottom")}%"></div>
    <div style="top:0;bottom:0;left:0;width:${v("left")}%"></div>
    <div style="top:0;bottom:0;right:0;width:${v("right")}%"></div></div>`;
}

function renderProject(p) {
  const reels = reelsOf(p.id);
  const site = siteOf(p.site);
  const fmt = p.format === "landscape" ? "landscape" : "vertical";
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between">
        <div class="row" style="gap:14px"><span id="proj-avatar" style="cursor:pointer" title="Change the project's picture">${avatar(p, 52)}</span>
          <div><h2>${esc(p.name)}</h2><div class="muted">${esc(p.topic)}</div></div></div>
        <div class="row">${site ? `<a href="${esc(site.url)}" target="_blank" rel="noopener">Open ${esc(site.name)} ↗</a>` : `<span class="err">Site “${esc(p.site)}” is missing</span>`}
          <button class="ghost small" id="edit-project">Edit project</button></div>
      </div>
      ${site ? `<div class="muted" style="font-size:12px;margin-top:6px">${esc(site.plan || "")}${site.note ? ": " + esc(site.note) : ""}</div>` : ""}
      <div class="row" style="margin-top:12px;align-items:flex-start">
        ${cropBox(p.crop, fmt)}
        <div class="grow">
          <label>Shape</label>
          <div>${esc(FORMATS[fmt])} <span class="muted" style="font-size:12px">${fmt === "vertical" ? "→ Instagram Reels, and YouTube Shorts (up to 3 min) or videos" : "→ normal YouTube videos"}</span></div>
          <label>Publishes to</label>
          <div class="row" style="gap:6px">${PLATFORMS().flatMap((pl) => (p.accounts?.[pl] || []).filter((id) => accountOf(pl, id)).map((id) =>
            `<button class="ghost small" data-pdash="${pl}" data-acc="${esc(id)}">${platformIcon(pl, 14)} ${esc(accLabel(pl, id))}</button>`)).join("")
            || `<span class="muted" style="font-size:12px">No accounts yet: choose them in <b>Edit project → Publish to</b>.</span>`}</div>
          <label>Every prompt becomes</label>
          <div class="full-prompt"><b>${esc(p.prompt_prefix)}</b>, <i>your idea</i>, <b>${esc(p.prompt_suffix)}</b></div>
          <label>Watermark crop</label>
          <div class="muted">top ${p.crop?.top || 0}% · bottom ${p.crop?.bottom || 0}% · left ${p.crop?.left || 0}% · right ${p.crop?.right || 0}%</div>
        </div>
      </div>
    </div>
    <div class="card">
      <h3>New video</h3>
      <label>Title / idea</label><input id="nr-title" placeholder="e.g. Snow leopard hunting at dawn">
      <label>Script (optional): voiceover, on-screen text, notes</label>
      <textarea id="nr-script" rows="4" placeholder="Hook: Did you know snow leopards can't roar?&#10;…"></textarea>
      <label>Clip ideas, one per line (each becomes one ${esc(site?.name || "site")} generation)</label>
      <textarea id="nr-prompts" rows="4" placeholder="snow leopard stalking across a ridge&#10;close-up of its eyes&#10;leap towards camera"></textarea>
      <div class="row" style="margin-top:10px">
        <button id="nr-create">Create &amp; start making clips</button>
        <button class="ghost" id="nr-script-only">Save script for later</button>
      </div>
      <div class="muted" style="font-size:12px;margin-top:6px">"Save script for later" keeps the title, script and clip ideas without starting any videos.</div>
    </div>
    <div class="card">
      <h3>Videos in this project</h3>
      ${reels.length ? page("proj" + p.id, reels).shown.map((r) => `
        <div class="reel-link" data-reel="${esc(r.id)}">
          <div><div>${esc(r.title)}</div><div class="muted" style="font-size:12px">${r.clips.length} clips · ${r.clips.filter((c) => c.status === "ready").length} ready</div></div>
          <span class="row">${PLATFORMS().flatMap((pl) => recsOf(r, pl).filter(([, x]) => x.state === "posted").map(([acc]) => `<span class="badge posted">${PLAT[pl].name} · ${esc(accLabel(pl, acc))}</span>`)).join("")}${phaseBadge(r)}</span>
        </div>`).join("") + page("proj" + p.id, reels).more : `<div class="empty">No videos yet.</div>`}
    </div>`;
  wireMore();
  $("#edit-project").onclick = $("#proj-avatar").onclick = () => editProject(p);
  $$("[data-pdash]").forEach((b) => b.onclick = () => openDash(b.dataset.pdash, b.dataset.acc));
  $$("[data-reel]").forEach((el) => el.onclick = () => go(p.id, el.dataset.reel));
  const create = async (stage) => {
    const prompts = $("#nr-prompts").value.split("\n").map((x) => x.trim()).filter(Boolean);
    const r = await call("POST", "reels", { project_id: p.id, title: $("#nr-title").value, script: $("#nr-script").value, prompts, stage });
    if (stage === "script") toast("Script saved");
    go(p.id, r.id);
  };
  $("#nr-create").onclick = () => create("making");
  $("#nr-script-only").onclick = () => create("script");
}

// ------------------------------------------------------------ Reel
function sourceLine(c) {
  const host = (u) => { try { return new URL(u.replace(/^blob:/, "")).hostname; } catch { return ""; } };
  if (c.source_manual) return `<div class="muted" style="font-size:12px;margin-top:6px">Source: added by hand</div>`;
  if (c.source_site) return `<div style="font-size:12px;margin-top:6px;color:var(--ok)">✓ Downloaded from ${esc(siteOf(c.source_site)?.name || c.source_site)} (${esc(host(c.source_page || c.source_url))})</div>`;
  return `<div class="err">Source unknown: your Mac didn't record where this came from. Check it's the right video.</div>`;
}

function clipHTML(c, i, n, site, scriptOnly, fmt) {
  const ar = fmt === "landscape" ? "aspect-ratio:16/9;width:220px" : "";
  const video = c.file ? `<video src="/${esc(c.file)}?d=${esc(c.duration)}" controls muted playsinline preload="metadata" style="${ar}"></video>`
    : `<div class="placeholder" style="${ar}">${c.status === "waiting" ? `Waiting for a new video in your downloads…${waitedMinutes(c) >= 1 ? ` (${waitedMinutes(c)} min)` : ""}` : c.status === "processing" ? "Cropping…" : "No video yet"}</div>`;
  return `
    <div class="clip" data-clip="${esc(c.id)}" style="${fmt === "landscape" ? "grid-template-columns:1fr 220px" : ""}">
      <div>
        <div class="row between"><h3>Clip ${i + 1}</h3>
          <span class="row"><button class="ghost small c-up" ${i ? "" : "disabled"} title="Move up">↑</button><button class="ghost small c-down" ${i < n - 1 ? "" : "disabled"} title="Move down">↓</button>
          <span class="badge ${esc(c.status)}">${esc(c.status)}</span></span></div>
        <label>Idea</label>
        <textarea class="c-prompt" rows="2">${esc(c.prompt)}</textarea>
        <div class="full-prompt" title="This exact text is copied">${esc(c.full_prompt)}</div>
        <div class="row" style="margin-top:10px">
          ${scriptOnly ? "" : c.status === "waiting" ? `<button class="ghost small c-cancel">Stop waiting</button>`
            : `<button class="small c-go" ${site ? "" : "disabled"}>Copy prompt &amp; open ${esc(site?.name || "site")}</button>`}
          ${scriptOnly ? "" : `<label class="small" style="margin:0;cursor:pointer;color:var(--accent)">or add a file…<input type="file" accept="video/*" class="c-file" hidden></label>`}
          ${c.original ? `<button class="ghost small c-redo">Re-crop</button>` : ""}
          <button class="danger small c-del">Delete</button>
        </div>
        ${c.original ? sourceLine(c) + `<div class="muted" style="font-size:12px">Original: ${esc(c.original)}</div>` : ""}
        ${c.error ? `<div class="err">${esc(c.error)}</div>` : ""}
        ${c.status === "waiting" && waitedMinutes(c) >= LONG_WAIT_MIN ? `<div class="alert warn" style="margin-top:8px;font-size:12px">
          <b>Still waiting after ${waitedMinutes(c)} minutes.</b> If ${esc(site?.name || "the site")} asked you to sign in again (logins expire),
          sign in there, generate and download the video. Make sure your browser saves into the studio's downloads folder (Settings),
          or use <b>or add a file…</b>. <b>Stop waiting</b> cancels.</div>` : ""}
      </div>
      <div>${video}</div>
    </div>`;
}

function renderReel(light) {
  const r = reelFull(light.id);
  if (!r) { $("#main").innerHTML = `<div class="empty">Loading “${esc(light.title)}”…</div>`; return; }
  const p = projectOf(r.project_id) || { id: "", name: "?" };
  const site = siteOf(p.site);
  const scriptOnly = r.stage === "script";
  const ready = r.clips.filter((c) => c.status === "ready").length;
  const fmt = r.format;
  $("#main").innerHTML = `
    <div class="row between" style="margin-bottom:12px"><a href="#/${esc(p.id)}">← ${esc(p.name)}</a>${phaseBadge(r)}</div>
    ${scriptOnly ? `<div class="card" style="border-color:var(--accent)">
      <div class="row between"><div><h3>Script only</h3><div class="muted" style="font-size:12px">Nothing is being generated yet. Edit the script and clip ideas, then start when you're ready.</div></div>
      <button id="start-making">Start making clips</button></div></div>` : ""}
    <div class="card">
      <h3>Details</h3>
      <label>Title</label><input id="r-title" value="${esc(r.title)}">
      <label>Script: voiceover, on-screen text, notes (saved as <code>script.md</code>)</label>
      <textarea id="r-script" rows="${scriptOnly ? 8 : 4}">${esc(r.script)}</textarea>
      <div class="row" style="margin-top:10px">
        ${scriptOnly ? "" : `<button class="ghost small" id="open-dl">Open this video's downloads folder</button>`}
        <button class="ghost small" id="open-reel">Open this video's folder</button>
        ${scriptOnly ? "" : `<button class="ghost small" id="back-to-script">Back to script only</button>`}
      </div>
    </div>
    <div class="card">
      <div class="row between"><h3>${scriptOnly ? "Clip ideas" : "Clips"} <span class="muted" style="font-weight:400;font-size:12px">${esc(FORMATS[fmt])}</span></h3><button class="ghost small" id="add-clip">+ Add clip</button></div>
      ${scriptOnly ? "" : `<div class="muted" style="font-size:12px;margin:4px 0 6px">Click <b>Copy prompt &amp; open</b>, paste into ${esc(site?.name || "the site")}, generate${fmt === "landscape" ? " in 16:9" : " in 9:16"}, then download. The studio picks up the new video by itself and files it in <code>user-data/${esc(r.downloads_folder)}/</code>.</div>`}
      ${r.clips.map((c, i) => clipHTML(c, i, r.clips.length, site, scriptOnly, fmt)).join("") || `<div class="empty">No clips. Add one.</div>`}
    </div>
    ${scriptOnly ? "" : `<div class="card">
      <div class="row between"><h3>Final video</h3>
        <button id="build" ${ready ? "" : "disabled"}>${r.final ? "Rebuild" : "Build"} from ${ready} ready clip${ready === 1 ? "" : "s"}</button></div>
      ${r.final_stale ? `<div class="err">Clips changed since the last build. Rebuild before posting.</div>` : ""}
      ${r.final ? `
        <div class="final" style="margin-top:12px;${r.final_format === "landscape" ? "grid-template-columns:360px 1fr" : ""}">
          <video src="/${esc(r.final_file)}?b=${esc(r.final_built)}" controls playsinline preload="metadata" style="${r.final_format === "landscape" ? "width:360px;aspect-ratio:16/9" : ""}"></video>
          <div>
            <div class="muted">${esc(r.final_duration)} s · ${r.final_format === "landscape" ? "1920×1080" : "1080×1920"}</div>
            <h3 style="margin-top:12px">Publish</h3>
            ${PLATFORMS().map((pl) => {
              const recs = recsOf(r, pl);
              if (!recs.length) return `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <span class="muted" style="font-size:12px">${PLAT[pl].name}: this project isn't linked to any ${pl === "instagram" ? "account" : "channel"} (Edit project → Publish to).</span></div>`;
              return recs.map(([acc, x]) => `<div class="row" style="margin-top:6px">${platformIcon(pl, 16)} <b>${esc(accLabel(pl, acc))}</b>${stateBadge(x.state)}
                ${pl === "youtube" ? `<span class="badge">${kindLabel(r)}</span>` : ""}
                <button class="ghost small" data-dash="${pl}" data-acc="${esc(acc)}">Open in dashboard</button>
                ${x.permalink || x.url ? `<a href="${esc(x.permalink || x.url)}" target="_blank" rel="noopener" style="font-size:12px">View ↗</a>` : ""}</div>
                ${x.why_not ? `<div class="muted" style="font-size:12px">${esc(x.why_not)}</div>` : ""}`).join("");
            }).join("")}
            <div class="row" style="margin-top:12px"><button class="ghost" id="reveal">Show in Finder</button></div>
          </div>
        </div>` : `<div class="muted" style="margin-top:8px">Build once your clips are ready. Clips join in the order shown.</div>`}
    </div>`}
    <button class="danger" id="del-reel">Delete video</button>`;

  $("#r-title").onchange = (e) => edit(`reels/${r.id}`, { title: e.target.value });
  $("#r-script").onchange = (e) => edit(`reels/${r.id}`, { script: e.target.value });
  $("#start-making")?.addEventListener("click", () => call("POST", `reels/${r.id}`, { stage: "making", script: $("#r-script").value }));
  $("#back-to-script")?.addEventListener("click", () => call("POST", `reels/${r.id}`, { stage: "script" }));
  $("#open-dl")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "downloads" }));
  $("#open-reel").onclick = () => call("POST", `reels/${r.id}/reveal`, { what: "reel" });
  $("#add-clip").onclick = () => edit(`reels/${r.id}/clips`, { prompt: "" });
  $("#build")?.addEventListener("click", async (e) => { e.target.disabled = true; e.target.textContent = "Building…"; await call("POST", `reels/${r.id}/build`).catch(() => {}); });
  $("#reveal")?.addEventListener("click", () => call("POST", `reels/${r.id}/reveal`, { what: "final" }));
  $$("[data-dash]").forEach((b) => b.onclick = () => { prefs["dash" + b.dataset.dash + "filter"] = "all"; openDash(b.dataset.dash, b.dataset.acc, r.id); });
  $("#del-reel").onclick = async () => {
    if (confirm(`Delete "${r.title}"? Its folder and its downloads folder are deleted too (posts already on Instagram/YouTube stay there).`)) { await call("DELETE", `reels/${r.id}`); go(p.id); }
  };
  const order = r.clips.map((c) => c.id);
  const move = (i, d) => { const o = [...order]; [o[i], o[i + d]] = [o[i + d], o[i]]; edit(`reels/${r.id}/order`, { clip_ids: o }); };
  $$("[data-clip]").forEach((el, i) => {
    const c = r.clips[i];
    const base = `reels/${r.id}/clips/${c.id}`;
    $(".c-up", el).onclick = () => move(i, -1);
    $(".c-down", el).onclick = () => move(i, 1);
    $(".c-prompt", el).onchange = (e) => edit(base, { prompt: e.target.value });
    $(".c-go", el)?.addEventListener("click", async () => {
      const latest = await call("POST", base, { prompt: $(".c-prompt", el).value });
      try { await navigator.clipboard.writeText(latest.full_prompt); toast("Prompt copied. Paste it into " + site.name); }
      catch { toast("Couldn't copy. Select the grey prompt text and copy it."); }
      window.open(site.url, "pixelstudios-" + site.id);
      await call("POST", `${base}/await`);
    });
    $(".c-cancel", el)?.addEventListener("click", () => call("POST", `${base}/cancel`));
    $(".c-redo", el)?.addEventListener("click", () => call("POST", `${base}/reprocess`));
    $(".c-del", el).onclick = () => confirm("Delete this clip and its video files?") && call("DELETE", base);
    $(".c-file", el)?.addEventListener("change", async (e) => {
      const f = e.target.files[0]; if (!f) return;
      toast("Adding " + f.name + "…");
      await call("POST", `${base}/upload`, f, { "X-Filename": encodeURIComponent(f.name) });
    });
  });
}

// ------------------------------------------------------------ Instructions (README.md for people, AGENTS.md for agents)
const DOCS = {};          // kind -> {text, updated}
let docsShown = "";       // what #main currently shows, so the 2-second refresh doesn't reset scroll or search
const docQuery = { human: "", agents: "" };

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
    out.push(`<p>${inlineMd(buf.join(" "))}</p>`);
    i++;
  }
  closeLists();
  return out.join("\n");
}

async function renderDocs(kind) {
  if (!DOCS[kind] || docsShown === "") {
    try { DOCS[kind] = await (await fetch(`/api/docs/${kind}`)).json(); }
    catch { $("#main").innerHTML = `<div class="empty">Couldn't load the guide.</div>`; return; }
  }
  if (docsShown === kind) return;   // already on screen: keep scroll position and search
  docsShown = kind;
  const doc = DOCS[kind];
  const agentPath = `${S.config.app_dir || ""}/AGENTS.md`;
  const handoff = `Read ${agentPath} and follow it. Pixel Studios runs at http://127.0.0.1:${location.port || 80}. Never post anything unless I ask for that specific video and platform.`;
  $("#main").innerHTML = `
    <div class="card">
      <div class="row between"><h2>${kind === "human" ? "How to use Pixel Studios" : "Instructions for AI agents"}</h2>
        <span class="muted" style="font-size:12px">${esc(doc.name)} · updated ${esc(fmtDate(doc.updated))}</span></div>
      <div class="muted" style="margin-top:4px">${kind === "human"
        ? "The full guide, the same as <code>README.md</code> in the app folder."
        : "What an AI agent (for example Claude Code) needs to run the studio for you: what it may and may not do, the API, and a recipe. The same as <code>AGENTS.md</code> in the app folder."}</div>
      ${kind === "agents" ? `
        <label>Paste this to your AI agent to hand it the job</label>
        <div class="full-prompt" id="handoff">${esc(handoff)}</div>
        <div class="row" style="margin-top:8px"><button class="small" id="copy-handoff">Copy this message</button>
          <button class="ghost small" id="copy-guide">Copy the whole guide</button></div>` : ""}
      <div class="row" style="margin-top:12px"><input id="doc-search" placeholder="Search this guide…" value="${esc(docQuery[kind])}" style="max-width:320px">
        <span class="muted" style="font-size:12px" id="doc-count"></span></div>
    </div>
    <div class="docs-layout">
      <nav class="card doc-toc" id="doc-toc"></nav>
      <article class="card md" id="doc-body">${mdToHtml(doc.text)}</article>
    </div>`;
  const body = $("#doc-body");
  // group the article into sections at each h2, so search can show only the matching ones
  const sections = [];
  let cur = null;
  [...body.childNodes].forEach((n) => {
    if (n.nodeName === "H2" || !cur) { cur = document.createElement("section"); body.insertBefore(cur, n); sections.push(cur); }
    cur.appendChild(n);
  });
  $("#doc-toc").innerHTML = `<div class="side-title">Contents</div>` + [...body.querySelectorAll("h2, h3")]
    .map((h) => `<a href="#" data-to="${h.id}" class="${h.tagName === "H3" ? "sub" : ""}">${h.textContent}</a>`).join("");
  $$("[data-to]").forEach((a) => a.onclick = (e) => { e.preventDefault(); document.getElementById(a.dataset.to)?.scrollIntoView({ behavior: "smooth", block: "start" }); });
  const search = () => {
    const q = $("#doc-search").value.trim().toLowerCase();
    docQuery[kind] = q;
    body.querySelectorAll("mark").forEach((m) => m.replaceWith(m.textContent));
    body.normalize();
    let shown = 0;
    sections.forEach((s) => {
      const hit = !q || s.textContent.toLowerCase().includes(q);
      s.hidden = !hit;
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
  $("#copy-handoff")?.addEventListener("click", () => navigator.clipboard.writeText(handoff).then(() => toast("Copied: paste it to your agent"), () => toast("Couldn't copy")));
  $("#copy-guide")?.addEventListener("click", () => navigator.clipboard.writeText(doc.text).then(() => toast("Whole guide copied"), () => toast("Couldn't copy")));
}

// ------------------------------------------------------------ modals
function modal(html, onSubmit) {
  const m = $("#modal");
  $("#modal-body").innerHTML = html;
  $("#modal-body").onsubmit = async (e) => {
    if (e.submitter?.value === "cancel") return;
    e.preventDefault();
    if (await onSubmit(new FormData($("#modal-body"))) !== false) m.close();
  };
  m.showModal();
}
$("#modal").addEventListener("close", () => { if (refresh.pending) { refresh.pending = false; render(); } });

function editProject(p, siteId = "") {
  const st = p || { name: "", topic: "", site: siteId || S.sites[0]?.id, format: "vertical", prompt_prefix: "", prompt_suffix: "vertical 9:16 framing",
    caption_template: "{title}\n\n#aivideo", color: "#6aa8ff", crop: {},
    yt_title_template: "{title}", yt_description_template: "{title}\n\n{script}\n\n#aivideo", yt_tags: "ai video", yt_privacy: "public", yt_category: "22", yt_synthetic: true, yt_made_for_kids: false };
  const cr = st.crop || {};
  const cats = { 1: "Film & Animation", 10: "Music", 15: "Pets & Animals", 17: "Sports", 19: "Travel & Events", 20: "Gaming", 22: "People & Blogs", 23: "Comedy", 24: "Entertainment", 26: "Howto & Style", 27: "Education", 28: "Science & Technology" };
  modal(`
    <h2>${p ? "Edit project" : "New project"}</h2>
    <div class="muted">One site and one shape per project, so every video in it looks the same.</div>
    <label>Name</label><input name="name" required value="${esc(st.name)}">
    <label>Topic</label><input name="topic" value="${esc(st.topic)}">
    <label>Picture (shown in the left column instead of the dot)</label>
    <div class="row" style="gap:12px"><span id="pic-preview">${avatar(st.name ? st : { ...st, name: "?" }, 56)}</span>
      <label class="small" style="margin:0;cursor:pointer;color:var(--accent)">Choose a picture…<input type="file" id="pic-file" accept="image/*,.heic,.heif" hidden></label>
      ${st.picture ? `<button type="button" class="ghost small" id="pic-remove">Remove picture</button>` : ""}
      <span class="muted" style="font-size:12px" id="pic-note"></span></div>
    <div class="row"><div class="grow"><label>Video site</label>
      <select name="site" required>${S.sites.map((x) => `<option value="${esc(x.id)}" ${x.id === st.site ? "selected" : ""}>${esc(x.name)}${x.custom ? " (yours)" : ""} · ${esc(x.plan || "")}</option>`).join("")}</select></div>
      <div style="width:90px"><label>Colour</label><input type="color" name="color" value="${esc(st.color)}" style="height:34px;padding:2px"></div></div>
    <label>Shape</label>
    <select name="format">${Object.entries(FORMATS).map(([k, v]) => `<option value="${k}" ${k === (st.format || "vertical") ? "selected" : ""}>${v} ${k === "vertical" ? "(Reels, Shorts)" : "(normal YouTube videos)"}</option>`).join("")}</select>
    ${p ? `<div class="muted" style="font-size:12px">Changing the shape re-crops every clip in this project.</div>` : ""}
    <label>Style words before every prompt</label><textarea name="prompt_prefix" rows="2">${esc(st.prompt_prefix)}</textarea>
    <label>Style words after every prompt</label><textarea name="prompt_suffix" rows="2">${esc(st.prompt_suffix)}</textarea>
    <label>Watermark crop, % cut from each edge</label>
    <div class="crop-grid">${["top", "bottom", "left", "right"].map((k) => `<div><span class="muted" style="font-size:11px">${k}</span><input type="number" min="0" max="40" step="1" name="crop_${k}" value="${Number(cr[k] || 0)}"></div>`).join("")}</div>
    <h3 style="margin-top:16px">Publish to</h3>
    <div class="muted" style="font-size:12px">This project's videos can be uploaded only to the accounts ticked here.</div>
    ${PLATFORMS().map((pl) => `<div class="row" style="gap:6px;margin-top:6px">${platformIcon(pl, 16)} <b style="width:70px">${PLAT[pl].name}</b>
      ${accountsOf(pl).length ? accountsOf(pl).map((a) => `<label class="check proj-link" style="margin:0"><input type="checkbox" name="acc_${pl}" value="${esc(a.id)}"
        ${(st.accounts?.[pl] || []).includes(a.id) ? "checked" : ""}> ${esc(a.label)}</label>`).join("")
        : `<span class="muted" style="font-size:12px">No ${pl === "instagram" ? "accounts" : "channels"} yet (Dashboards → ${PLAT[pl].name} → Add)</span>`}</div>`).join("")}
    <h3 style="margin-top:16px">Instagram</h3>
    <label>Caption template ({title} = video title, {script} = its script)</label><textarea name="caption_template" rows="3">${esc(st.caption_template)}</textarea>
    <h3 style="margin-top:16px">YouTube</h3>
    <label>Title template</label><input name="yt_title_template" value="${esc(st.yt_title_template || "{title}")}">
    <label>Description template</label><textarea name="yt_description_template" rows="3">${esc(st.yt_description_template ?? "")}</textarea>
    <label>Tags, comma-separated</label><input name="yt_tags" value="${esc(st.yt_tags ?? "")}">
    <div class="row">
      <div><label>Visibility</label><select name="yt_privacy">${["public", "unlisted", "private"].map((v) => `<option ${v === (st.yt_privacy || "public") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
      <div><label>Category</label><select name="yt_category">${Object.entries(cats).map(([k, v]) => `<option value="${k}" ${String(k) === String(st.yt_category || "22") ? "selected" : ""}>${v}</option>`).join("")}</select></div>
    </div>
    <label class="check"><input type="checkbox" name="yt_synthetic" ${st.yt_synthetic !== false ? "checked" : ""}> Disclose as altered or synthetic (realistic AI) content</label>
    <label class="check"><input type="checkbox" name="yt_made_for_kids" ${st.yt_made_for_kids ? "checked" : ""}> Made for kids</label>
    <div class="row" style="margin-top:16px;justify-content:space-between">
      <span>${p ? `<button type="button" class="danger" id="project-del">Delete project</button>` : ""}</span>
      <span class="row"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Save</button></span>
    </div>`, async (fd) => {
    const body = Object.fromEntries([...fd].filter(([k, v]) => !k.startsWith("crop_") && !(v instanceof File)));
    body.crop = Object.fromEntries(["top", "bottom", "left", "right"].map((k) => [k, Number(fd.get("crop_" + k) || 0)]));
    body.yt_synthetic = fd.get("yt_synthetic") === "on";
    body.yt_made_for_kids = fd.get("yt_made_for_kids") === "on";
    body.accounts = Object.fromEntries(PLATFORMS().map((pl) => [pl, fd.getAll("acc_" + pl)]));
    PLATFORMS().forEach((pl) => delete body["acc_" + pl]);
    if (p) body.id = p.id;
    const saved = await call("POST", "projects", body).catch(() => null);
    if (!saved) return false;
    if (pic.file) await call("POST", `projects/${saved.id}/picture`, pic.file, { "X-Filename": encodeURIComponent(pic.file.name) }).catch(() => {});
    else if (pic.remove) await call("DELETE", `projects/${saved.id}/picture`).catch(() => {});
    if (saved.recropping) toast("New shape: re-cropping every clip in this project…");
    else if (saved.crop_changed && p) toast("Crop changed: press Re-crop on clips to apply it.");
    go(saved.id);
  });
  const pic = { file: null, remove: false };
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
    if (!confirm(`Delete project "${p.name}"?`)) return;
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
  settingsBtn.setAttribute("aria-expanded", String(open));
  if (open) (settingsMenu.querySelector(".on") || settingsMenu.querySelector("button"))?.focus();
}
settingsBtn.onclick = (e) => { e.stopPropagation(); setMenu(settingsMenu.hidden); };
document.addEventListener("click", (e) => { if (!settingsMenu.hidden && !e.target.closest(".menu-wrap")) setMenu(false); });
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && !settingsMenu.hidden) { setMenu(false); settingsBtn.focus(); }
  if (!settingsMenu.hidden && ["ArrowDown", "ArrowUp"].includes(e.key)) {   // move between the menu's items
    e.preventDefault();
    const items = $$("button", settingsMenu), i = items.indexOf(document.activeElement);
    items[(i + (e.key === "ArrowDown" ? 1 : -1) + items.length) % items.length].focus();
  }
});
$$("[data-menu]").forEach((b) => b.onclick = () => {
  setMenu(false);
  if (b.dataset.menu === "storage") openSettings();
  if (b.dataset.menu === "help") go("help");
});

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
}
$$("[data-theme-set]").forEach((b) => b.onclick = () => { prefs.theme = b.dataset.themeSet; savePrefs(); applyTheme(prefs.theme); });
applyTheme(prefs.theme);

// ------------------------------------------------------------ Save (⌘S) and autosave
$("#btn-save").onclick = saveNow;
document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "s") {   // finish the field being typed in (it sends on change), then save
    e.preventDefault();
    document.activeElement?.blur?.();
    setTimeout(saveNow, 150);
  }
});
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
