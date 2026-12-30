// ---- The locally hosted models add-on's page part (2026-12-13): Connections → Locally hosted, the tools and models
// running on this Mac (127.0.0.1), added by you. The studio knows no particular model, only roles and the endpoints each
// role answers (How to use → Local models). Models live in their own folders (user-data/models/<name>/ by default) with a
// small host and a pixel-host.json describing them. The studio's own static/js/connections/local-models.js draws the
// section through ADDONS["locally-hosted-models"] (below), and says the add-on can't connect when this isn't loaded.
const LM_ROLES = { voice: ["🎙", "Voice"], timing: ["⏱", "Word timing"], render: ["🎬", "Renderer"], image: ["🖼", "Image maker"], music: ["🎵", "Music maker"], score: ["⭐", "Scorer"], cutout: ["✂", "Background remover"], embedder: ["🧭", "Embedder"], other: ["⚙", "Other"] };
const LM_SECTION = (role) => ({ voice: "audio", music: "audio", timing: "captions", image: "images", score: "scoring", cutout: "background-removal", embedder: "semantic-index" })[role] || "video";   // the role decides where it's shown
const LM_STATUS = { running: ["ready", "running"], starting: ["waiting", "starting…"], busy: ["waiting", "working…"], stopped: ["", "stopped"], error: ["error", "problem"] };
const localList = (kind) => (S.local_models || []).filter((x) => x.show_in === kind && (!CONN_MEDIUM || (x.media?.length ? x.media : ["image"]).includes(CONN_MEDIUM)));
function localSection(kind) {
  const list = localList(kind);
  return `<div class="side-title row" style="gap:8px;align-items:center">Locally hosted <span style="text-transform:none;letter-spacing:0">(on this Mac)</span>
      ${help("Tools and models running on your own Mac, at 127.0.0.1. A service (a voice, word timings, a renderer…) answers the studio's endpoints for its role; a page is a tool with its own web page. Put each model in its own folder (user-data/models/<name>/ is the place for them) with a small host and a pixel-host.json, then add it here: the studio starts it when needed, stops it when idle, and Test tries it. How to use → Local models explains it all, with the ones set up on this Mac as examples.")}
      ${guideLink("help-local", "How to set up and add local models")}
      <button type="button" class="icon-only" id="add-local" data-tip="Add a locally hosted tool or model" aria-label="Add a locally hosted tool or model">＋</button></div>
    ${list.length ? `<div class="site-grid">${list.map(localTile).join("")}</div>` : `<div class="muted" style="font-size:var(--size-small);margin:6px 0 14px">None here yet. Press ＋ to add one (models go in <code>user-data/models/</code>).</div>`}
    <div id="lm-setups" data-role-kind="${esc(kind)}">${setupTiles(kind)}</div>`;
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
  $("#add-local")?.addEventListener("click", () => localDialog(null, kind));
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
    $(".lm-edit", card)?.addEventListener("click", () => localDialog(x, kind));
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
// Add or change a locally hosted entry. "Read pixel-host.json" fills the fields from the model's folder.
function localDialog(x, kind) {
  const st = x || { name: "", role: kind === "audio" ? "voice" : kind === "captions" ? "timing" : kind === "images" ? "image" : kind === "scoring" ? "score" : kind === "background-removal" ? "cutout" : kind === "semantic-index" ? "embedder" : "render", type: "service", folder: "", port: "", start: "", health: "/health", page_path: "/", idle_minutes: 10, start_timeout: 120, languages: [], voices: [], note: "" };
  const m = $("#modal");
  modal(`<h2>${x ? `Edit “${esc(x.name)}”` : "Add a locally hosted tool or model"}</h2>
    <label>Folder <span class="muted" style="font-weight:400">(its own folder: a path, or a name inside user-data/models/)</span></label>
    <div class="row" style="gap:6px"><input name="folder" value="${esc(st.folder || "")}" placeholder="e.g. goonj-voice  or  ~/my-models/piper" style="flex:1"><button type="button" class="ghost small lm-pick" data-tip="Choose the folder in a Finder window">📂 Choose…</button><button type="button" class="ghost small lm-read" data-tip="Read pixel-host.json in this folder and fill in the fields below">Autofill</button></div>
    <div class="muted lm-read-note" style="font-size:var(--size-small)"></div>
    <label>Name</label><input name="name" maxlength="60" required value="${esc(st.name)}">
    <div class="row" style="gap:10px;flex-wrap:wrap">
      <div><label>Role ${help("What it does. This also decides where it's shown in Connections: voices and music in Audio, word timing in Captions, image makers in Images, scorers in Scoring, embedders in AI agents → Semantic index, renderers and others in Video.")}</label><select name="role">${Object.entries(LM_ROLES).map(([k, [ic, l]]) => `<option value="${k}" ${k === st.role ? "selected" : ""}>${ic} ${l} · in ${esc(KIND_INFO[LM_SECTION(k)][0])}</option>`).join("")}</select></div>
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
    <div class="alert warn" style="font-size:var(--size-small);margin-top:10px">Only add commands you trust: the studio runs the start command on your Mac. It only ever connects to 127.0.0.1.</div>
    <div class="row window-buttons"><button value="cancel" class="ghost" formnovalidate>Cancel</button><button value="save">${x ? "Save" : "Add"}</button></div>`,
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
// What the studio's page asks of this add-on (its Connections pages draw the section and wire it through these).
ADDONS["locally-hosted-models"] = { section: localSection, wire: wireLocal };
