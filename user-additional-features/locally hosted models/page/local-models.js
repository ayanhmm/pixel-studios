// ---- The locally hosted models add-on's page part (2026-12-13): Connections → Locally hosted, the tools and models
// running on this Mac (127.0.0.1), added by you. The studio knows no particular model, only roles and the endpoints each
// role answers (How to use → Local models). Models live in their own folders (user-data/models/<name>/ by default) with a
// small host and a pixel-host.json describing them. The studio's own static/js/connections/local-models.js draws the
// section through ADDONS["locally-hosted-models"] (below), and says the add-on can't connect when this isn't loaded.
const LM_ROLES = { voice: ["🎙", "Voice"], timing: ["⏱", "Word timing"], render: ["🎬", "Renderer"], image: ["🖼", "Image maker"], music: ["🎵", "Music maker"], score: ["⭐", "Scorer"], cutout: ["✂", "Background remover"], embedder: ["🧭", "Embedder"], other: ["⚙", "Other"] };
const LM_SECTION = (role) => ({ voice: "audio", music: "audio", timing: "captions", image: "images", score: "scoring", cutout: "background-removal", embedder: "semantic-index" })[role] || "video";   // the role decides where it's shown
const LM_STATUS = { running: ["ready", "running"], starting: ["waiting", "starting…"], busy: ["waiting", "working…"], stopped: ["", "stopped"], error: ["error", "problem"] };
const localList = (kind) => (S.local_models || []).filter((x) => x.show_in === kind && (!CONN_MEDIUM || (x.media?.length ? x.media : ["image"]).includes(CONN_MEDIUM)));
function localSection(kind, plus = "") {
  const list = localList(kind);
  return `<div class="side-title row" style="gap:8px;align-items:center">Locally hosted <span style="text-transform:none;letter-spacing:0">(on this Mac)</span>
      ${help("Tools and models running on your own Mac, at 127.0.0.1. A service (a voice, word timings, a renderer…) answers the studio's endpoints for its role; a page is a tool with its own web page. Put each model in its own folder (user-data/models/<name>/ is the place for them) with a small host and a pixel-host.json, then add it here: the studio starts it when needed, stops it when idle, and Test tries it. How to use → Local models explains it all, with the ones set up on this Mac as examples.")}
      ${guideLink("help-local", "How to set up and add local models")} ${plus}</div>
    ${list.length ? `<div class="site-grid">${list.map(localTile).join("")}</div>` : `<div class="muted" style="font-size:var(--size-small);margin:6px 0 14px">None here yet. ${plus ? "＋" : "＋ Create"} → Quick setup adds one.</div>`}
    <div id="lm-setups" data-role-kind="${esc(kind)}">${setupNow()}</div>`;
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
const LM_MEM = {};   // each model's memory line as last read
// "Needs about 1.9 GB of free memory. 2.4 GB is free now." (nothing for a model that doesn't say what it needs)
function localMemory(x) {
  fetch(`/api/local-models/${x.id}/memory`).then((r) => r.json()).then((d) => {
    LM_MEM[x.id] = !d.needs_gb ? "" : `Needs about ${d.needs_gb} GB of free memory.${d.free_gb ? ` ${d.free_gb} GB is free now${d.free_gb < d.needs_gb && !["running", "busy"].includes(x.status) ? ": close other apps or stop other models first" : ""}.` : ""}`;
    const el = LM_POP === x.id && $("#modal-body .lm-mem"); if (el) el.textContent = LM_MEM[x.id];
  }).catch(() => {});
}
const LM_LOG = {};   // each model's log as last read (kept when the pop-up is drawn again)
function localCard(x) {
  const [ic, role] = LM_ROLES[x.role] || LM_ROLES.other, [cls, word] = LM_STATUS[x.status] || LM_STATUS.stopped, t = x.last_test;
  const up = ["running", "busy"].includes(x.status);
  const tabs = [["overview", "Overview"], ["notes", "Usage notes"], ["test", "Test"], ["log", "Log"], ["settings", "Settings"], ["remove", "Remove"]];
  if (!tabs.some(([k]) => k === LM_TAB)) LM_TAB = "overview";
  const pane = (k, html) => `<div class="lm-pane" data-lmpane="${k}" ${k === LM_TAB ? "" : "hidden"}>${html}</div>`;
  return `<div class="lm-card" data-lm="${esc(x.id)}">
    <div class="row lm-head" style="gap:10px;align-items:flex-start"><span class="lm-ic">${ic}</span>
      <div class="grow" style="min-width:0"><div class="lm-name">${esc(x.name)}</div>
        <div class="muted lm-sub">${role} · ${x.type === "page" ? "web page" : "service"} · <code>127.0.0.1:${x.port}</code></div></div>
      <span class="badge ${cls}">${word}</span></div>
    ${tabBar(tabs, LM_TAB, { attr: "lmtab", cls: "lm-tabs" })}
    ${pane("overview", `${x.error ? `<div class="err lm-err">${esc(x.error)}</div>` : ""}
      ${x.folder ? `<div class="muted lm-sub" data-tip="${esc(x.folder_path)}">Folder: ${esc(x.folder)}${x.folder_missing ? ` <span class="err">(missing)</span>` : ""}</div>` : ""}
      ${(x.languages || []).length || (x.voices || []).length ? `<div class="muted lm-sub">${(x.languages || []).length ? `Languages: ${esc(x.languages.join(", "))}` : ""}${(x.voices || []).length ? `${(x.languages || []).length ? " · " : ""}${x.voices.length} voices` : ""}</div>` : ""}
      <div class="muted lm-sub lm-mem" aria-live="polite">${esc(LM_MEM[x.id] || "")}</div>
      <div class="row" style="gap:6px;margin-top:10px">
      ${up ? `<button type="button" class="ghost small lm-stop" ${x.started_here ? "" : `disabled data-tip="Started outside the studio: stop it where it was started"`}>⏹ Stop</button>` : `<button type="button" class="ghost small lm-start" ${x.start ? "" : `data-tip="No start command: start it yourself, then press Check"`}>${x.start ? "▶ Start" : "↻ Check"}</button>`}
      ${x.type === "page" ? `<button type="button" class="ghost small lm-open">Open ↗</button>` : ""}
      </div>
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">${x.idle_minutes ? `Stops by itself after ${x.idle_minutes} minutes idle.` : "Never stopped when idle."}</div>`)}
    ${pane("notes", usageNotesBox(x))}
    ${pane("test", `<div class="row" style="gap:6px">
      <button type="button" class="small lm-test" data-tip="${x.type === "page" ? "Check its page answers" : `Try it with a tiny sample (${x.role === "voice" ? "speaks a line" : x.role === "timing" ? "times the words of a short recording" : x.role === "render" ? "renders a 2-second scene" : x.role === "embedder" ? "reads three short texts and checks the two alike ones come out closest" : "checks it answers"})`}">Test</button>
      </div>
    ${t ? `<div class="lm-test-res ${t.ok ? "" : "bad"}"><div style="font-size:var(--size-small)">${t.ok ? "✓" : "✗"} ${esc(t.message || "")} <span class="muted">· ${(t.ms / 1000).toFixed(1)} s</span></div>
      ${t.kind === "audio" && t.file ? `<audio controls preload="none" src="/user-data/${esc(t.file)}?t=${esc(t.at)}"></audio>` : ""}
      ${t.kind === "video" && t.file ? `<video controls preload="none" muted playsinline src="/user-data/${esc(t.file)}?t=${esc(t.at)}" style="max-height:220px"></video>` : ""}
      ${t.kind === "image" && t.file ? `<div class="lm-cut"><img src="/user-data/${esc(t.file)}?t=${esc(t.at)}" alt="The cut-out sample"></div>` : ""}
      ${t.kind === "words" ? `<div class="lm-words">${(t.words || []).slice(0, 14).map((w) => `<span>${esc(w.word)}<i>${Number(w.start).toFixed(2)}–${Number(w.end).toFixed(2)}</i></span>`).join("")}</div>` : ""}</div>` : ""}
`)}
    ${pane("log", `<pre class="tp-instr lm-log" style="max-height:50vh;margin-top:6px">${esc(LM_LOG[x.id] ?? "Loading…")}</pre>`)}
    ${pane("settings", `${(x.own_settings || []).map((s) => `<label>${esc(s.name || s.key)} ${s.help ? help(s.help) : ""}</label>
        <select class="lm-own" data-own="${esc(s.key)}">${s.choices.map((c) => `<option value="${esc(c.value)}" ${c.value === s.value ? "selected" : ""}>${esc(c.name || c.value)}</option>`).join("")}</select>`).join("")}
      ${(x.own_settings || []).length ? `<div class="muted" style="font-size:var(--size-small);margin:4px 0 12px">Saved as you pick. A model that is running takes it up the next time it is used, once it has been quiet for a few seconds.</div>` : ""}
      <div class="row" style="gap:6px;flex-wrap:wrap">
        <button type="button" class="small lm-edit">Edit its settings…</button>
        <button type="button" class="ghost small lm-folder" ${x.folder_path ? "" : "disabled"}>Copy its folder's path</button>
        ${x.role === "render" ? `<button type="button" class="ghost small lm-marks">Watermark areas &amp; times…</button>` : ""}</div>
      <div class="muted" style="font-size:var(--size-small);margin-top:8px">Its name, role, port, folder, start command, health check and idle time.</div>`)}
    ${pane("remove", `<div class="muted" style="font-size:var(--size-note)">Take it out of Connections. It's stopped if the studio started it; its folder and model files stay where they are.</div>
      <button type="button" class="danger small lm-del" style="margin-top:10px">Remove from Connections</button>`)}
  </div>`;
}
function wireLocal(kind) {
  wireSetups(kind);
  $$("[data-lm-tile]").forEach((b) => b.onclick = () => openLocal(b.dataset.lmTile, kind));
  // the open pop-up drawn again with the page's new state (running, stopped, tested)
  const pop = $("#modal-body .lm-pop"), x = LM_POP && (S.local_models || []).find((y) => y.id === LM_POP);
  if (pop && $("#modal").open && x && !usageNotesTyping(pop)) { pop.innerHTML = localCard(x); wireLocalCard($(".lm-card", pop), x, kind); }
}
function openLocal(id, kind) {
  const x = (S.local_models || []).find((y) => y.id === id);
  if (!x) return;
  LM_POP = id; LM_TAB = "overview";   // a model opens on its Overview
  modal(`<div class="lm-pop">${localCard(x)}</div><div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Close</button></div>`, () => {}, { cls: "wide", nodirty: true, onClose: () => { LM_POP = ""; } });
  wireLocalCard($("#modal-body .lm-card"), x, kind);
  localMemory(x);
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
    $(".lm-open", card)?.addEventListener("click", async (e) => { const tab = tabNow("pixelstudios-local-" + x.id); const d = await run("start", e.target); if (d) tab.go(d.address); else tab.close(); });
    $(".lm-test", card).addEventListener("click", (e) => x.role === "voice" && x.type !== "page" ? voiceTestDialog(x, (body) => run("test", e.target, body)) : run("test", e.target));
    usageNotesWire($("[data-lmpane=notes]", card), x, (text) => call("POST", "local-models", { id: x.id, usage_notes: text }));
    const show = (t) => { LM_LOG[x.id] = t; const el = $("#modal-body .lm-log"); if (el) el.textContent = t; };   // the pop-up may have been drawn again meanwhile
    const log = () => fetch(`/api/local-models/${x.id}/log`).then((r) => r.json()).then((d) => show(d.log || "Nothing yet.")).catch(() => show("Couldn't read its log."));
    wireTabBar(card, "lmtab", (k) => { LM_TAB = k; if (k === "log") log(); }, { panes: ["[data-lmpane]", "data-lmpane"] });
    if (LM_TAB === "log" && !card._logged) { card._logged = true; log(); }
    $(".lm-edit", card)?.addEventListener("click", () => localDialog(x));
    $$(".lm-own", card).forEach((s) => s.addEventListener("change", () => call("POST", "local-models", { id: x.id, settings: { [s.dataset.own]: s.value } }).then(() => { toast("Saved"); localMemory(x); }).catch(() => refresh(true))));
    $(".lm-marks", card)?.addEventListener("click", () => { const site = siteOf(x.id); if (site) siteModal(site); else toast("Reload the page, then try again."); });   // the same editor as a video site's
    $(".lm-folder", card)?.addEventListener("click", () => copyToast(x.folder_path, `Copied its folder: ${x.folder_path}`));
    $(".lm-del", card)?.addEventListener("click", () => { if (confirm(`Remove “${x.name}” from Connections? It's stopped if the studio started it. Its folder and model files stay where they are.`)) call("DELETE", `local-models/${x.id}`).then(() => $("#modal").open && $("#modal").close()).catch(() => {}); });
}
// Try a voice: a line in a language and a voice of your choice.
function voiceTestDialog(x, go) {
  const langs = (x.languages || []).length ? x.languages : ["en"];
  modal(`<h2>Try “${esc(x.name)}”</h2>
    <label>Text</label><textarea name="text" rows="3" placeholder="Leave empty for a sample line">${esc(prefs.lmLine || "")}</textarea>
    <div class="muted" style="font-size:var(--size-small)">Hindi in Devanagari, English in English letters.</div>
    <div class="row" style="gap:10px"><div><label>Language</label><select name="language">${langs.map((l) => `<option value="${esc(l)}">${esc(langName(l) || l)}</option>`).join("")}</select></div>
      <div><label>Voice</label><select name="voice"><option value="">Its default</option>${(x.voices || []).map((v) => `<option>${esc(v)}</option>`).join("")}</select></div></div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">Speak</button></div>`,
  (fd) => { prefs.lmLine = String(fd.get("text") || ""); savePrefs(); go({ text: prefs.lmLine, language: String(fd.get("language")), voice: String(fd.get("voice") || "") }); });
}
// The form of a locally hosted entry (2026-12-30, owner: "improve the ui"): the folder first, which fills in the rest from its
// pixel-host.json; what seldom changes is folded at the end. Its boxes are the studio's (cnField, connections/add-connection.js).
function localForm(st, x) {
  const inp = (name, label, more = "") => `<input name="${name}" aria-label="${label}" value="${esc(Array.isArray(st[name]) ? st[name].join(", ") : st[name] ?? "")}" ${more}>`;
  const speaks = ["voice", "timing"].includes(st.role), works = ["score", "cutout"].includes(st.role);
  return `<div class="cn-sec"><h3>Its folder ${help("A folder with a pixel-host.json fills in everything below by itself. A name alone means a folder in user-data/models/.", { label: "About its folder" })}</h3>
      <div class="lm-folder-row">${inp("folder", "Folder", `placeholder="Choose a folder, or type its path"`)}<button type="button" class="small lm-pick">Choose folder…</button><button type="button" class="ghost small lm-read" data-tip="Read pixel-host.json in this folder and fill in everything below">Fill in</button></div>
      <div class="muted lm-read-note" aria-live="polite"></div></div>
    <div class="cn-sec"><h3>About it</h3><div class="cn-two">
      ${cnField("Name", inp("name", "Name", `maxlength="60" required`))}
      ${cnField("What it does", `<select name="role" aria-label="What it does">${Object.entries(LM_ROLES).map(([k, [, l]]) => `<option value="${k}" ${k === st.role ? "selected" : ""}>${l} · in ${esc(KIND_INFO[LM_SECTION(k)][0])}</option>`).join("")}</select>`, "It also decides which Connections page it is on.")}
      <div class="lm-media cn-f" ${works ? "" : "hidden"}><label>Works on ${help("What it scores or removes the background of: it's offered for those files.", { label: "About Works on" })}</label><select name="media" aria-label="Works on">${Object.entries(MEDIUM_WORD).map(([k, l]) => `<option value="${k}" ${((st.media || [])[0] || (works ? CONN_MEDIUM || "image" : "image")) === k ? "selected" : ""}>${l[0].toUpperCase() + l.slice(1)}</option>`).join("")}</select></div>
      <div class="lm-speaks cn-f" ${speaks ? "" : "hidden"}><label>Languages</label>${inp("languages", "Languages", `placeholder="hi, en, hinglish"`)}</div>
      <div class="lm-speaks cn-f" ${speaks ? "" : "hidden"}><label>Voices</label>${inp("voices", "Voices", `placeholder="hi_meera, en_priya"`)}</div>
      ${cnField("Note", inp("note", "Note", `maxlength="500"`))}</div></div>
    <div class="cn-sec"><h3>How it starts</h3>
      ${cnField("Start command", inp("start", "Start command", `class="cn-code" placeholder="./.venv/bin/python serve.py --port {port}"`), "Run in its folder; the studio fills in {port}. Leave it empty if you start it yourself. The studio runs this on your computer, so only add a command you trust.")}
      ${cnField("Port", inp("port", "Port", `type="number" min="1024" max="65535" required class="cn-short"`), "A number of its own. The studio only ever connects to this computer (127.0.0.1).")}
      <div class="lm-trust">${lineIcon("warn", 16)} Only add commands you trust.</div></div>
    <details class="ep-sec cn-more"><summary>More settings</summary><div class="ep-body cn-two">
      ${cnField("Kind", `<select name="type" aria-label="Kind"><option value="service" ${st.type === "service" ? "selected" : ""}>Service</option><option value="page" ${st.type === "page" ? "selected" : ""}>Web page</option></select>`, "A service answers the studio. A web page is a tool you open in the browser.")}
      ${cnField("Health check", inp("health", "Health check"), "The address that says it is ready.")}
      <div class="lm-pagepath cn-f" ${st.type === "page" ? "" : "hidden"}><label>Page</label>${inp("page_path", "Page")}</div>
      ${cnField("Stop when idle (minutes)", inp("idle_minutes", "Stop when idle, in minutes", `type="number" min="0" max="1440" class="cn-short"`), "0 keeps it running.")}
      ${cnField("Start time limit (seconds)", inp("start_timeout", "Start time limit, in seconds", `type="number" min="5" max="900" class="cn-short"`), "How long to wait until its health check answers. Big models take a while to load.")}</div></details>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add"}</button></div>`;
}
const LM_ROLE_OF = { audio: "voice", captions: "timing", images: "image", scoring: "score", "background-removal": "cutout", "semantic-index": "embedder" };
const localStart = (kind) => ({ name: "", role: LM_ROLE_OF[kind] || "render", type: "service", folder: "", port: "", start: "", health: "/health", page_path: "/", idle_minutes: 10, start_timeout: 120, languages: [], voices: [], note: "" });
async function saveLocal(fd, x) {
  const b = Object.fromEntries([...fd]);
  ["port", "idle_minutes", "start_timeout"].forEach((k) => { b[k] = Number(b[k]); });
  if (["score", "cutout"].includes(b.role)) b.media = [b.media]; else delete b.media;
  const d = await call("POST", "local-models", x ? { id: x.id, ...b } : b).catch(() => null);
  if (!d) return false;
  toast(x ? "Saved" : `Added “${d.name}”: press Test to try it`);
  const pg = connPageOf({ kind: d.show_in, media: d.media });
  if (pg !== view.page) go(pg);
}
// Change one of yours
function localDialog(x) {
  modal(`<h2>Edit “${esc(x.name)}”</h2>${localForm({ page_path: "/", ...x }, x)}`, (fd) => saveLocal(fd, x), { cls: "wide" });
  wireLocalForm($("#modal-body")); showFoldedFault($("#modal-body"));
}
function wireLocalForm(root) {
  const role = $("[name=role]", root), type = $("[name=type]", root), note = $(".lm-read-note", root), folder = $("[name=folder]", root);
  const now = () => { $(".lm-pagepath", root).hidden = type.value !== "page"; $(".lm-media", root).hidden = !["score", "cutout"].includes(role.value); $$(".lm-speaks", root).forEach((el) => { el.hidden = !["voice", "timing"].includes(role.value); }); };
  role.addEventListener("change", now); type.addEventListener("change", now);
  $(".lm-pick", root).onclick = async (e) => {   // the Mac's own folder window; then fill in from its pixel-host.json
    e.target.disabled = true;
    note.textContent = "A folder window is open: choose the model's folder there.";
    const d = await call("POST", "local-models/pick-folder", { folder: folder.value }).catch(() => null);
    e.target.disabled = false;
    note.textContent = "";
    if (!d || d.cancelled) return;
    folder.value = d.folder;
    MODAL.dirty = true;
    if (d.has_manifest) $(".lm-read", root).click();
    else note.textContent = "No pixel-host.json in that folder: fill in the boxes yourself.";
  };
  $(".lm-read", root).onclick = async () => {
    const d = await call("POST", "local-models/read-folder", { folder: folder.value }).catch(() => null);
    if (!d) return;
    for (const [k, v] of Object.entries(d)) { const f = $(`[name=${k}]`, root); if (f && k !== "folder") f.value = Array.isArray(v) ? v.join(", ") : v; }
    now();
    note.textContent = "Filled in from its pixel-host.json.";
    MODAL.dirty = true;
  };
}
// The two tabs of Connections → ＋ Create that are this add-on's
const localAdds = (kind) => [
  { key: "quick", icon: "effects", label: "Quick setup", html: `<div class="lm-setup" data-kind="${esc(kind)}"></div>`, wire: () => { drawSetup(); readSetups(); }, closed: () => { LM_SETUP_POP = ""; } },
  { key: "own", icon: "folder", label: "Your own model", html: localForm(localStart(kind)), wire: wireLocalForm, save: (fd) => saveLocal(fd) }];
// What the studio's page asks of this add-on (its Connections pages draw the section and wire it through these).
ADDONS["locally-hosted-models"] = { section: localSection, wire: wireLocal, addTabs: localAdds };
