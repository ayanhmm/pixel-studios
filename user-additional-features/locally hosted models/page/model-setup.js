// ---- Setting up a model that comes with the app (2026-12-30): under a Connections page's Locally hosted cards, the ones that
// aren't in Connections yet, each with what it is and a pop-up that says exactly what would be downloaded before anything is.
// The studio runs the app's own setup program (user-accessible-models/setup.py) and adds the model when it is done.
let LM_SETUPS = null;   // {models, job} as last read
let LM_SETUP_POP = "";   // the one whose pop-up is open
let LM_SETUP_TIMER = 0;
const setupsFor = (kind) => (LM_SETUPS?.models || []).filter((m) => !m.added && m.show_in === kind && (!CONN_MEDIUM || CONN_MEDIUM === "image" || !["score", "cutout"].includes(m.role)));
const setupWorking = (name) => LM_SETUPS?.job?.name === name && LM_SETUPS.job.state === "working";
function setupTiles(kind) {
  const list = setupsFor(kind);
  if (!list.length) return "";
  return `<div class="muted lm-setups-title">Comes with the app, not in use yet</div>
    <div class="site-grid">${list.map((m) => { const [ic, role] = LM_ROLES[m.role] || LM_ROLES.other; return `<button type="button" class="site-tile lm-tile lm-new" data-lm-setup="${esc(m.name)}">
      <span class="lm-tile-ic" aria-hidden="true">${ic}</span><span class="st-name">${esc(m.title)}</span>
      <span class="badge ${setupWorking(m.name) ? "waiting" : ""}">${setupWorking(m.name) ? "setting up…" : m.cannot ? "not on this computer" : m.there ? "ready to add" : "Set up"}</span>
      <span class="st-used">${esc(role)}${m.there || !m.from.length ? "" : ` · about ${m.disk_gb} GB`}</span></button>`; }).join("")}</div>`;
}
async function readSetups() {
  const d = await fetch("/api/local-models/setup").then((r) => r.ok ? r.json() : null).catch(() => null);
  if (!d) return;
  const was = LM_SETUPS?.job?.state;
  LM_SETUPS = d;
  const spot = $("#lm-setups");
  if (spot) { spot.innerHTML = setupTiles(spot.dataset.roleKind); wireSetupTiles(); }
  drawSetup();
  clearTimeout(LM_SETUP_TIMER);
  if (d.job?.state === "working") LM_SETUP_TIMER = setTimeout(readSetups, 1500);
  else if (was === "working" && d.job?.state === "done") { toast(d.job.said || "Set up and added: press Test on its card to try it"); refresh(true); }
}
function wireSetupTiles() { $$("[data-lm-setup]").forEach((b) => { b.onclick = () => openSetup(b.dataset.lmSetup); }); }
function wireSetups() {
  wireSetupTiles();
  if (!LM_SETUPS || Date.now() - (wireSetups.at || 0) > 20000) { wireSetups.at = Date.now(); readSetups(); }
}
function openSetup(name) {
  LM_SETUP_POP = name;
  modal(`<div class="lm-setup"></div>`, () => {}, { cls: "wide", nodirty: true, onClose: () => { LM_SETUP_POP = ""; } });
  drawSetup();
}
function setupFacts(m) {
  const row = (k, v) => v ? `<dt>${k}</dt><dd>${v}</dd>` : "";
  return `<dl class="lm-facts">${row("Exact version", esc(m.version))}${row("Licence", esc(m.licence))}
    ${row("Downloaded from", m.there ? "Nothing: it is already in its folder" : m.from.length ? esc(m.from.join(", ")) : "Nothing to download")}
    ${row("Room on the disk", `About ${m.disk_gb} GB. ${m.free_gb} GB is free.`)}${row("Memory while it works", m.needs_gb ? `About ${m.needs_gb} GB` : "")}
    ${row("Goes into", `<code>${esc(m.folder)}</code>`)}</dl>`;
}
function drawSetup() {
  const root = $("#modal-body .lm-setup"), m = LM_SETUP_POP && (LM_SETUPS?.models || []).find((x) => x.name === LM_SETUP_POP);
  if (!root || !m) return;
  const j = LM_SETUPS.job?.name === m.name ? LM_SETUPS.job : null, working = j?.state === "working", done = m.added;
  const stop = m.cannot || (m.missing.length ? "" : !m.there && m.free_gb < m.disk_gb + 1 ? "There isn't enough room on the disk: it needs 1 GB more than the model itself." : "");
  const yes = m.there ? "Add to Connections" : m.from.length ? "Download and set up" : "Set up";
  const logOpen = $("details", root)?.open;
  root.innerHTML = `<h2>${working ? "Setting up" : "Set up"} “${esc(m.title)}”</h2>
    <p class="muted">${esc(m.use)}</p>${setupFacts(m)}
    ${m.missing.length ? `<div class="alert warn">Install this first, then open this again:<ul>${m.missing.map((x) => `<li>${esc(x.name)}: <code>${esc(x.how)}</code></li>`).join("")}</ul></div>` : ""}
    ${stop ? `<div class="alert warn">${esc(stop)}</div>` : ""}
    ${j ? `<div class="lm-setup-now" aria-live="polite">${working ? `<b>${esc(j.step || "Starting…")}</b><div class="muted">You can close this window: it goes on by itself.</div>`
      : j.state === "done" ? esc(j.said || "It is set up and in Connections.") : j.state === "stopped" ? "Stopped. What was downloaded is kept, and setting it up again goes on from there." : `<span class="err">It didn't finish. The last lines below say why; what was downloaded is kept.</span>`}</div>
      <details ${logOpen || j.state === "failed" ? "open" : ""}><summary>${working ? "What it is doing" : "What it did"}</summary><pre class="tp-instr lm-setup-log">${esc(j.log)}</pre></details>` : ""}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button>
      ${working ? `<button type="button" class="ghost lm-setup-stop">Stop</button>` : done ? "" : `<button type="button" class="lm-setup-go" ${stop || m.missing.length ? "disabled" : ""}>${yes}</button>`}</div>`;
  const log = $(".lm-setup-log", root); if (log) log.scrollTop = log.scrollHeight;
  const send = async (path, body, e) => { e.target.disabled = true; await call("POST", path, body).catch(() => null); readSetups(); };
  $(".lm-setup-go", root)?.addEventListener("click", (e) => send("local-models/setup", { name: m.name, agreed: true }, e));
  $(".lm-setup-stop", root)?.addEventListener("click", (e) => send("local-models/setup/stop", {}, e));
}
