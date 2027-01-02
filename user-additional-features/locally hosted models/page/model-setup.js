// ---- Quick setup (2026-12-30): the models that come with the app and aren't in Connections yet, on the Agents tab of
// Connections → ＋ Create (owner: "add a separate tab in this pop up … for them here 'quick setup'"). A list first; pressing one says
// exactly what would be downloaded before anything is, in the same window, with a way back to the list. Your own
// model is on the same tab (2027-01-01): a row under them, which opens its form in the same way.
// The studio runs the app's own setup program (user-accessible-models/setup.py) and adds the model when it is done.
let LM_SETUPS = null;   // {models, job} as last read
let LM_SETUP_POP = "";   // the one whose page is open in the window ("" = the list)
let LM_OWN = false;   // your own model's form is open in the window
let LM_SETUP_TIMER = 0;
// The line icon of what a model does, for one with no logo of its own
const LM_PIC = Object.fromEntries(lmRoleList().filter((r) => r.picture).map((r) => [r.id, r.picture]));   // each role's picture (model-roles.json)
if (!LM_PIC.other) LM_PIC.other = "chip";
// On its page: a scorer or a remover only where it works on that kind of file (its pixel-host.json's "media"; pictures when it doesn't say)
const setupHere = (m, kind) => m.show_in === kind && (!CONN_MEDIUM || !["score", "cutout"].includes(m.role) || (m.media?.length ? m.media : ["image"]).includes(CONN_MEDIUM));
const setupsLeft = (kind) => (LM_SETUPS?.models || []).filter((m) => !m.added && setupHere(m, kind));
const setupWorking = (name) => LM_SETUPS?.job?.name === name && LM_SETUPS.job.state === "working";
// "goonj voice (Hindi, Indian English, Hinglish)" → its name, and what is in the brackets as a line under it
const setupName = (m) => { const at = m.title.indexOf(" ("); return at < 0 ? [m.title, ""] : [m.title.slice(0, at), m.title.slice(at + 2).replace(/\)$/, "")]; };
function setupRow(m) {
  const role = (LM_ROLES[m.role] || LM_ROLES.other)[1], size = m.there ? "already in its folder" : m.from.length ? `${m.disk_gb} GB` : "nothing to download", [name, sort] = setupName(m);
  const state = setupWorking(m.name) ? "Setting up…" : m.cannot ? "Not on this computer" : m.there ? "Add" : "Set up";
  return `<div class="lm-q">${modelPic(m, LM_PIC[m.role] || LM_PIC.other)}
    <span class="lm-q-text"><span><b>${esc(name)}</b> ${help(m.use, { label: `About ${name}` })}</span><span class="lm-q-facts muted">${esc([sort || role, size].join(" · "))}</span></span>
    <button type="button" class="small ${m.cannot ? "ghost" : ""}" data-lm-setup="${esc(m.name)}" aria-label="${state} ${esc(name)}">${state}</button></div>`;
}
const noneLeft = (kind) => localList(kind).length ? "Every ready model for this page is already set up." : "No ready model for this page yet.";
const ownRow = () => `<h3 class="lm-part">Your own model</h3><div class="lm-q"><span class="lm-q-ic" aria-hidden="true">${lineIcon("folder", 24)}</span>
    <span class="lm-q-text"><b>Any other tool or model</b><span class="lm-q-facts muted">in a folder on this Mac</span></span><button type="button" class="small lm-own-go" aria-label="Add your own model">Add</button></div>${onlineOwnRow()}`;
function setupList(kind) {
  const end = `${onlineAddPart(kind)}${ownRow()}<div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, top = `<h3 class="lm-part">Quick setup</h3>`;
  if (!LM_SETUPS) return `${top}<p class="muted lm-none">Loading…</p>${end}`;
  const here = setupsLeft(kind), others = LM_SETUPS.models.filter((m) => !m.added && !here.includes(m));
  return `${top}${here.length ? `<div class="lm-qs">${here.map(setupRow).join("")}</div>` : `<p class="muted lm-none">${noneLeft(kind)}</p>`}
    ${others.length ? `<details class="ep-sec cn-more lm-others"><summary>For other pages</summary><div class="ep-body lm-qs">${others.map(setupRow).join("")}</div></details>` : ""}
    ${end}`;
}
// On the page only while one is being set up, so closing the window doesn't lose sight of it
function setupNow() {
  const j = LM_SETUPS?.job, m = j?.state === "working" && LM_SETUPS.models.find((x) => x.name === j.name);
  return m ? `<button type="button" class="ghost lm-now" data-lm-now="${esc(m.name)}"><b>Setting up “${esc(m.title)}”</b> <span class="muted">${esc(j.step || "Starting…")}</span></button>` : "";
}
async function readSetups() {
  const d = await fetch("/api/local-models/setup").then((r) => r.ok ? r.json() : null).catch(() => null);
  if (!d) return;
  const was = LM_SETUPS?.job?.state;
  LM_SETUPS = d;
  drawSetupNow(); drawSetup();
  clearTimeout(LM_SETUP_TIMER);
  if (d.job?.state === "working") LM_SETUP_TIMER = setTimeout(readSetups, 1500);
  else if (was === "working" && d.job?.state === "done") { toast(d.job.said || "Set up and added: press Test on its card to try it"); refresh(true); }
}
function drawSetupNow() {
  const spot = $("#lm-setups"); if (!spot) return;
  spot.innerHTML = setupNow();
  const b = $("[data-lm-now]", spot); if (b) b.onclick = () => { addConnection(spot.dataset.roleKind, CONN_MEDIUM, "local"); LM_SETUP_POP = b.dataset.lmNow; drawSetup(); };
}
function wireSetups() {
  drawSetupNow();
  if (!LM_SETUPS || Date.now() - (wireSetups.at || 0) > 20000) { wireSetups.at = Date.now(); readSetups(); }
}
// What it needs, in view; the exact version, licence and where it comes from, folded
function setupFacts(m, open) {
  const row = (k, v) => v ? `<dt>${k}</dt><dd>${v}</dd>` : "";
  return `<dl class="lm-facts">${row("Download", m.there ? "None: it is already in its folder" : m.from.length ? `About ${m.disk_gb} GB (${m.free_gb} GB free)` : "None")}${row("Memory while it works", m.needs_gb ? `About ${m.needs_gb} GB` : "")}</dl>
    <details class="ep-sec cn-more lm-exact" ${open ? "open" : ""}><summary>Version, licence and source</summary><div class="ep-body"><dl class="lm-facts">${row("Exact version", esc(m.version))}${row("Licence", esc(m.licence))}
    ${row("Downloaded from", m.from.length ? esc(m.from.join(", ")) : "")}${row("Goes into", `<code>${esc(m.folder)}</code>`)}</dl></div></details>`;
}
// Your own model's form and back to the list; what is typed stays
function openOwn(on) {
  LM_OWN = on; drawSetup(); $("#modal").scrollTop = 0;
  $(on ? "#modal-body .lm-own [name=folder]" : "#modal-body .lm-own-go")?.focus();
}
function drawSetup() {
  const root = $("#modal-body .lm-setup"), m = LM_SETUP_POP && (LM_SETUPS?.models || []).find((x) => x.name === LM_SETUP_POP);
  if (!root) return;
  const own = $("#modal-body .lm-own"); own.hidden = own.disabled = !LM_OWN; root.hidden = LM_OWN;   // closed, its boxes don't count
  if (!m) {
    const open = $(".lm-others", root)?.open, online = $(".om-others", root)?.open;
    root.innerHTML = setupList(root.dataset.kind); if (open) $(".lm-others", root).open = true; if (online) $(".om-others", root).open = true;
    $$("[data-lm-setup]", root).forEach((b) => { b.onclick = () => { LM_SETUP_POP = b.dataset.lmSetup; drawSetup(); $("#modal").scrollTop = 0; }; });
    $(".lm-own-go", root).onclick = () => openOwn(true);
    onlineAddWire(root, root.dataset.kind);   // the studio's Online models part between the two (2027-01-01)
    onlineOwnWire(root, root.dataset.kind);   // and its "Any other online model" under Your own model
    return;
  }
  const j = LM_SETUPS.job?.name === m.name ? LM_SETUPS.job : null, working = j?.state === "working", done = m.added;
  const stop = m.cannot || (m.missing.length ? "" : !m.there && m.free_gb < m.disk_gb + 1 ? "There isn't enough room on the disk: it needs 1 GB more than the model itself." : "");
  const yes = m.there ? "Add to Connections" : m.from.length ? `Download ${m.disk_gb} GB and set up` : "Set up";
  const logOpen = $(".lm-did", root)?.open, exactOpen = $(".lm-exact", root)?.open;
  root.innerHTML = `<button type="button" class="ghost small lm-all">‹ All models</button>
    <h3 class="lm-one">${modelPic(m, LM_PIC[m.role] || LM_PIC.other, 36)} ${esc(setupName(m)[0])} ${help(m.use, { label: "About it" })}</h3>
    ${setupName(m)[1] ? `<p class="muted lm-sort">${esc(setupName(m)[1])}</p>` : ""}${setupFacts(m, exactOpen)}
    ${m.missing.length ? `<div class="alert warn">Install this first, then open this again:<ul>${m.missing.map((x) => `<li>${esc(x.name)}: <code>${esc(x.how)}</code></li>`).join("")}</ul></div>` : ""}
    ${stop ? `<div class="alert warn">${esc(stop)}</div>` : ""}
    ${j ? `<div class="lm-setup-now" aria-live="polite">${working ? `<b>${esc(j.step || "Starting…")}</b><div class="muted">You can close this window: it goes on by itself.</div>`
      : j.state === "done" ? esc(j.said || "It is set up and in Connections.") : j.state === "stopped" ? "Stopped. What was downloaded is kept, and setting it up again goes on from there." : `<span class="err">It didn't finish. The last lines below say why; what was downloaded is kept.</span>`}</div>
      <details class="lm-did" ${logOpen || j.state === "failed" ? "open" : ""}><summary>${working ? "What it is doing" : "What it did"}</summary><pre class="tp-instr lm-setup-log">${esc(j.log)}</pre></details>` : ""}
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button>
      ${working ? `<button type="button" class="ghost lm-setup-stop">Stop</button>` : done ? "" : `<button type="button" class="lm-setup-go" ${stop || m.missing.length ? "disabled" : ""}>${yes}</button>`}</div>`;
  const log = $(".lm-setup-log", root); if (log) log.scrollTop = log.scrollHeight;
  $(".lm-all", root).onclick = () => { LM_SETUP_POP = ""; drawSetup(); };
  const send = async (path, body, e) => { e.target.disabled = true; await call("POST", path, body).catch(() => null); readSetups(); };
  $(".lm-setup-go", root)?.addEventListener("click", (e) => send("local-models/setup", { name: m.name, agreed: true }, e));
  $(".lm-setup-stop", root)?.addEventListener("click", (e) => send("local-models/setup/stop", {}, e));
}
